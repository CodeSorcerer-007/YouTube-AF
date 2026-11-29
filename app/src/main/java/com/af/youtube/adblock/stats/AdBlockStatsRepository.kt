package com.af.youtube.adblock.stats

import com.af.youtube.adblock.model.BlockCategory
import com.af.youtube.adblock.model.BlockedRequest
import com.af.youtube.adblock.model.ResourceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class AdBlockStatsRepository {
    private val _totalRequests = AtomicLong(0)
    private val _totalBlockedAds = AtomicLong(0)
    private val _totalBlockedTrackers = AtomicLong(0)
    private val _totalSponsorsSkipped = AtomicLong(0)
    private val sponsorMillisSaved = AtomicLong(0)

    private val _requestsEvaluatedFlow = MutableStateFlow(0L)
    val requestsEvaluatedFlow: StateFlow<Long> = _requestsEvaluatedFlow.asStateFlow()

    private val _adsBlockedFlow = MutableStateFlow(0L)
    val adsBlockedFlow: StateFlow<Long> = _adsBlockedFlow.asStateFlow()

    private val _trackersBlockedFlow = MutableStateFlow(0L)
    val trackersBlockedFlow: StateFlow<Long> = _trackersBlockedFlow.asStateFlow()

    private val _sponsorsSkippedFlow = MutableStateFlow(0L)
    val sponsorsSkippedFlow: StateFlow<Long> = _sponsorsSkippedFlow.asStateFlow()

    private val _sponsorSecondsSavedFlow = MutableStateFlow(0L)
    val sponsorSecondsSavedFlow: StateFlow<Long> = _sponsorSecondsSavedFlow.asStateFlow()

    private val _recentBlockedFlow = MutableStateFlow<List<BlockedRequest>>(emptyList())
    val recentBlockedFlow: StateFlow<List<BlockedRequest>> = _recentBlockedFlow.asStateFlow()

    private val _domainBlockedCounts = ConcurrentHashMap<String, AtomicInteger>()

    fun recordRequestEvaluated() {
        val total = _totalRequests.incrementAndGet()
        _requestsEvaluatedFlow.value = total
    }

    fun recordBlockedRequest(
        url: String,
        domain: String,
        resourceType: ResourceType,
        rule: String,
        category: BlockCategory
    ) {
        when (category) {
            BlockCategory.TRACKER_TELEMETRY -> {
                _trackersBlockedFlow.value = _totalBlockedTrackers.incrementAndGet()
            }
            else -> {
                _adsBlockedFlow.value = _totalBlockedAds.incrementAndGet()
            }
        }

        _domainBlockedCounts.computeIfAbsent(domain) { AtomicInteger(0) }.incrementAndGet()

        val now = System.currentTimeMillis()
        _recentBlockedFlow.update { current ->
            val existingIdx = current.indexOfFirst {
                it.domain == domain && it.matchedRule == rule && it.category == category
            }
            if (existingIdx >= 0) {
                val existing = current[existingIdx]
                buildList(current.size) {
                    add(existing.copy(url = url, hitCount = existing.hitCount + 1, timestamp = now))
                    for (i in current.indices) {
                        if (i != existingIdx) add(current[i])
                    }
                }
            } else {
                val item = BlockedRequest(
                    url = url,
                    domain = domain,
                    resourceType = resourceType,
                    matchedRule = rule,
                    category = category,
                    hitCount = 1,
                    timestamp = now
                )
                buildList(minOf(current.size + 1, MAX_RECENT_HISTORY)) {
                    add(item)
                    val limit = minOf(current.size, MAX_RECENT_HISTORY - 1)
                    for (i in 0 until limit) {
                        add(current[i])
                    }
                }
            }
        }
    }

    fun recordSponsorSkipped(category: String, durationSec: Float) {
        val total = _totalSponsorsSkipped.incrementAndGet()
        _sponsorsSkippedFlow.value = total
        val addedMs = (durationSec.coerceAtLeast(0f) * 1000f).toLong()
        if (addedMs > 0L) {
            val totalMs = sponsorMillisSaved.addAndGet(addedMs)
            _sponsorSecondsSavedFlow.value = (totalMs / 1000L)
        }
    }

    fun topBlockedDomains(limit: Int = 5): Map<String, Int> {
        return _domainBlockedCounts.entries
            .sortedByDescending { it.value.get() }
            .take(limit)
            .associate { it.key to it.value.get() }
    }

    fun clearStats() {
        _totalRequests.set(0)
        _totalBlockedAds.set(0)
        _totalBlockedTrackers.set(0)
        _totalSponsorsSkipped.set(0)
        sponsorMillisSaved.set(0)
        _requestsEvaluatedFlow.value = 0L
        _adsBlockedFlow.value = 0L
        _trackersBlockedFlow.value = 0L
        _sponsorsSkippedFlow.value = 0L
        _sponsorSecondsSavedFlow.value = 0L
        _recentBlockedFlow.value = emptyList()
        _domainBlockedCounts.clear()
    }

    companion object {
        private const val MAX_RECENT_HISTORY = 40
    }
}
