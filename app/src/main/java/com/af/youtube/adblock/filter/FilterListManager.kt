package com.af.youtube.adblock.filter

import android.content.Context
import com.af.youtube.adblock.engine.AdBlockEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.Properties
import java.util.concurrent.TimeUnit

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

    private val _statusFlow = MutableStateFlow<List<FilterListStatus>>(emptyList())
    override val statusFlow: StateFlow<List<FilterListStatus>> = _statusFlow.asStateFlow()

    suspend fun loadAllFilters() = withContext(Dispatchers.IO) {
        engine.clearRules()
        val statuses = mutableListOf<FilterListStatus>()

        val ytRulesCount = loadBundledFilterList("filters/easylist_youtube.txt")
        statuses.add(
            FilterListStatus(
                name = "A/F YouTube Core Filters",
                ruleCount = ytRulesCount,
                lastUpdated = 0L,
                isBundled = true
            )
        )

        val trackerRulesCount = loadBundledFilterList("filters/easyprivacy_trackers.txt")
        statuses.add(
            FilterListStatus(
                name = "EasyPrivacy Trackers",
                ruleCount = trackerRulesCount,
                lastUpdated = 0L,
                isBundled = true
            )
        )

        val extraFile = File(filtersDir, COMMUNITY_EXTRA_FILE)
        if (extraFile.exists() && extraFile.length() > 0) {
            val checksum = calculateSha256(extraFile)
            val extraCount = loadFileFilterList(extraFile)
            statuses.add(
                FilterListStatus(
                    name = "EasyList Community Extension",
                    ruleCount = extraCount,
                    lastUpdated = extraFile.lastModified(),
                    isBundled = false,
                    sha256Checksum = checksum
                )
            )
        }

        _statusFlow.value = statuses
    }

    private fun loadBundledFilterList(assetPath: String): Int {
        val rules = context.assets.open(assetPath).use { stream ->
            FilterListParser.parse(stream)
        }
        rules.forEach(engine::addRule)
        return rules.size
    }

    private fun loadFileFilterList(file: File): Int {
        val rules = FileInputStream(file).use { stream ->
            FilterListParser.parse(stream)
        }
        rules.forEach(engine::addRule)
        return rules.size
    }

    override suspend fun updateFiltersOnline(): Result<Int> = withContext(Dispatchers.IO) {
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
                            tempFile.outputStream().use { out -> body.copyTo(out) }

                            if (tempFile.length() > 1000 && isValidFilterFile(tempFile)) {
                                if (destFile.exists()) destFile.delete()
                                tempFile.renameTo(destFile)
                                response.header("ETag")?.let { metaProps.setProperty(KEY_ETAG, it) }
                                response.header("Last-Modified")?.let { metaProps.setProperty(KEY_LAST_MODIFIED, it) }
                                metaFile.outputStream().use { out -> metaProps.store(out, null) }
                                remoteSucceeded = true
                            } else {
                                tempFile.delete()
                                errorCause = IllegalArgumentException("Downloaded filter list failed validation")
                            }
                        }
                    }
                    else -> {
                        errorCause = IllegalStateException("HTTP ${response.code}")
                    }
                }
            }
        } catch (e: Exception) {
            errorCause = e
        }

        loadAllFilters()
        val totalRules = _statusFlow.value.sumOf { it.ruleCount }
        return@withContext if (remoteSucceeded) {
            Result.success(totalRules)
        } else {
            Result.failure(errorCause ?: IllegalStateException("Filter update failed"))
        }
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
    }
}
