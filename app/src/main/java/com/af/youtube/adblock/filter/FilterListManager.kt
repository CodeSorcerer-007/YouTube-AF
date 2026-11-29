package com.af.youtube.adblock.filter

import android.content.Context
import com.af.youtube.adblock.engine.AdBlockEngine
import com.af.youtube.adblock.model.AdBlockRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Properties
import java.util.concurrent.TimeUnit

class RetryableFilterHttpException(val statusCode: Int) : IOException("Transient HTTP $statusCode")

data class FilterListStatus(
    val name: String,
    val ruleCount: Int,
    val lastUpdated: Long,
    val isBundled: Boolean,
    val isUpdating: Boolean = false,
    val sha256Checksum: String? = null
)

interface FilterListProvider {
    val statusFlow: StateFlow<List<FilterListStatus>>
    suspend fun updateFiltersOnline(): Result<Int>
}

class FilterListManager(
    private val context: Context,
    private val engine: AdBlockEngine,
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) : FilterListProvider {

    private val filtersDir = File(context.filesDir, "filters").apply { mkdirs() }
    private val filterMutex = Mutex()

    private val _statusFlow = MutableStateFlow<List<FilterListStatus>>(emptyList())
    override val statusFlow: StateFlow<List<FilterListStatus>> = _statusFlow.asStateFlow()

    suspend fun loadAllFilters() = withContext(Dispatchers.IO) {
        filterMutex.withLock {
            loadAllFiltersUnlocked()
        }
    }

    private fun loadAllFiltersUnlocked() {
        val allRules = ArrayList<AdBlockRule>()
        val statuses = mutableListOf<FilterListStatus>()

        val ytRules = parseBundledFilterList("filters/easylist_youtube.txt")
        allRules.addAll(ytRules)
        statuses.add(
            FilterListStatus(
                name = "A/F YouTube Core Filters",
                ruleCount = ytRules.size,
                lastUpdated = 0L,
                isBundled = true
            )
        )

        val trackerRules = parseBundledFilterList("filters/easyprivacy_trackers.txt")
        allRules.addAll(trackerRules)
        statuses.add(
            FilterListStatus(
                name = "EasyPrivacy Trackers",
                ruleCount = trackerRules.size,
                lastUpdated = 0L,
                isBundled = true
            )
        )

        val extraFile = File(filtersDir, COMMUNITY_EXTRA_FILE)
        if (extraFile.exists() && extraFile.length() > 0) {
            val checksum = calculateSha256(extraFile)
            val extraRules = parseFileFilterList(extraFile)
            allRules.addAll(extraRules)
            statuses.add(
                FilterListStatus(
                    name = "EasyList Community Extension",
                    ruleCount = extraRules.size,
                    lastUpdated = extraFile.lastModified(),
                    isBundled = false,
                    sha256Checksum = checksum
                )
            )
        }

        engine.replaceRules(allRules)
        _statusFlow.value = statuses
    }

    private fun parseBundledFilterList(assetPath: String): List<AdBlockRule> {
        return context.assets.open(assetPath).use { stream ->
            FilterListParser.parse(stream)
        }
    }

    private fun parseFileFilterList(file: File): List<AdBlockRule> {
        return FileInputStream(file).use { stream ->
            FilterListParser.parse(stream)
        }
    }

    override suspend fun updateFiltersOnline(): Result<Int> = withContext(Dispatchers.IO) {
        filterMutex.withLock {
            val current = _statusFlow.value.toMutableList()
            _statusFlow.value = current.map { it.copy(isUpdating = true) }

            val destFile = File(filtersDir, COMMUNITY_EXTRA_FILE)
            val metaFile = File(filtersDir, COMMUNITY_META_FILE)
            val metaProps = Properties().apply {
                if (metaFile.exists()) {
                    runCatching { metaFile.inputStream().use(::load) }
                }
            }

            var remoteSucceeded = false
            var errorCause: Throwable? = null
            try {
                val requestBuilder = Request.Builder()
                    .url(COMMUNITY_FILTER_URL)
                    .addHeader("User-Agent", "AFYouTube-Android/2.0")

                if (destFile.exists() && destFile.length() > 0) {
                    metaProps.getProperty(KEY_ETAG)?.takeIf { it.isNotBlank() }?.let {
                        requestBuilder.addHeader("If-None-Match", it)
                    }
                    metaProps.getProperty(KEY_LAST_MODIFIED)?.takeIf { it.isNotBlank() }?.let {
                        requestBuilder.addHeader("If-Modified-Since", it)
                    }
                }

                okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                    when {
                        response.code == 304 -> {
                            destFile.setLastModified(System.currentTimeMillis())
                            remoteSucceeded = true
                        }
                        response.isSuccessful -> {
                            val body = response.body?.byteStream()
                            if (body != null) {
                                val tempFile = File(filtersDir, "easylist_download.tmp")
                                val withinCap = copyBounded(body, tempFile, MAX_DOWNLOAD_BYTES)
                                if (withinCap && tempFile.length() > 1000 && isValidFilterFile(tempFile)) {
                                    Files.move(
                                        tempFile.toPath(),
                                        destFile.toPath(),
                                        StandardCopyOption.REPLACE_EXISTING
                                    )
                                    val etag = response.header("ETag")
                                    if (etag != null) metaProps.setProperty(KEY_ETAG, etag) else metaProps.remove(KEY_ETAG)
                                    val lastMod = response.header("Last-Modified")
                                    if (lastMod != null) metaProps.setProperty(KEY_LAST_MODIFIED, lastMod) else metaProps.remove(KEY_LAST_MODIFIED)
                                    metaFile.outputStream().use { out -> metaProps.store(out, null) }
                                    remoteSucceeded = true
                                } else {
                                    tempFile.delete()
                                    errorCause = IllegalArgumentException("Downloaded filter list failed validation or size limit")
                                }
                            }
                        }
                        response.code == 429 || response.code >= 500 -> {
                            errorCause = RetryableFilterHttpException(response.code)
                        }
                        else -> {
                            errorCause = IllegalStateException("HTTP ${response.code}")
                        }
                    }
                }
            } catch (e: Exception) {
                errorCause = e
            }

            try {
                loadAllFiltersUnlocked()
            } catch (e: Exception) {
                if (errorCause == null) errorCause = e
                _statusFlow.value = _statusFlow.value.map { it.copy(isUpdating = false) }
            }
            val totalRules = _statusFlow.value.sumOf { it.ruleCount }
            if (remoteSucceeded) {
                Result.success(totalRules)
            } else {
                Result.failure(errorCause ?: IllegalStateException("Filter update failed"))
            }
        }
    }

    private fun copyBounded(input: java.io.InputStream, dest: File, maxBytes: Long): Boolean {
        var total = 0L
        val buffer = ByteArray(8192)
        dest.outputStream().use { out ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) return false
                out.write(buffer, 0, read)
            }
        }
        return true
    }

    private fun isValidFilterFile(file: File): Boolean {
        return try {
            val rules = FileInputStream(file).use { stream ->
                FilterListParser.parse(stream)
            }
            rules.size >= MIN_VALID_RULES
        } catch (_: Exception) {
            false
        }
    }

    private fun calculateSha256(file: File): String {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8192)
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    digest.update(buffer, 0, bytesRead)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            ""
        }
    }

    companion object {
        private const val COMMUNITY_FILTER_URL =
            "https://raw.githubusercontent.com/easylist/easylist/master/easylist/easylist_general_block.txt"
        private const val COMMUNITY_EXTRA_FILE = "easylist_community_extra.txt"
        private const val COMMUNITY_META_FILE = "easylist_community_extra.meta"
        private const val KEY_ETAG = "etag"
        private const val KEY_LAST_MODIFIED = "last_modified"
        private const val MIN_VALID_RULES = 20
        private const val MAX_DOWNLOAD_BYTES = 10L * 1024 * 1024
    }
}
