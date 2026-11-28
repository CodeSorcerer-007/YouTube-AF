package com.af.youtube.adblock.stats

import com.af.youtube.adblock.model.BlockCategory
import com.af.youtube.adblock.model.BlockedRequest
import com.af.youtube.adblock.model.ResourceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

class AdBlockStatsRepository {
    private val _totalRequests = AtomicLong(0)
    private val _totalBlockedAds = AtomicLong(0)
    private val _totalBlockedTrackers = AtomicLong(0)
    private val _totalSponsorsSkipped = AtomicLong(0)

    private val _requestsEvaluatedFlow = MutableStateFlow(0L)
    val requestsEvaluatedFlow: StateFlow<Long> = _requestsEvaluatedFlow.asStateFlow()

    private val _adsBlockedFlow = MutableStateFlow(0L)
    val adsBlockedFlow: StateFlow<Long> = _adsBlockedFlow.asStateFlow()

    private val _trackersBlockedFlow = MutableStateFlow(0L)
    val trackersBlockedFlow: StateFlow<Long> = _trackersBlockedFlow.asStateFlow()

    private val _sponsorsSkippedFlow = MutableStateFlow(0L)
    val sponsorsSkippedFlow: StateFlow<Long> = _sponsorsSkippedFlow.asStateFlow()

    private val _recentBlockedFlow = MutableStateFlow<List<BlockedRequest>>(emptyList())
    val recentBlockedFlow: StateFlow<List<BlockedRequest>> = _recentBlockedFlow.asStateFlow()

    private val _domainBlockedCounts = ConcurrentHashMap<String, Int>()
    private val _domainCountsFlow = MutableStateFlow<Map<String, Int>>(emptyMap())
    val domainCountsFlow: StateFlow<Map<String, Int>> = _domainCountsFlow.asStateFlow()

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
                val count = _totalBlockedTrackers.incrementAndGet()
                _trackersBlockedFlow.value = count
            }
            else -> {
                val count = _totalBlockedAds.incrementAndGet()
                _adsBlockedFlow.value = count
            }
        }

        _domainBlockedCounts.compute(domain) { _, count -> (count ?: 0) + 1 }
        _domainCountsFlow.value = HashMap(_domainBlockedCounts)

        val item = BlockedRequest(
            url = url,
            domain = domain,
            resourceType = resourceType,
            matchedRule = rule,
            category = category
        )

        _recentBlockedFlow.update { current ->
            buildList(minOf(current.size + 1, MAX_RECENT_HISTORY)) {
                add(item)
                val limit = minOf(current.size, MAX_RECENT_HISTORY - 1)
                for (i in 0 until limit) {
                    add(current[i])
                }
            }
        }
    }

    fun recordSponsorSkipped(category: String, durationSec: Float) {
        val total = _totalSponsorsSkipped.incrementAndGet()
        _sponsorsSkippedFlow.value = total
    }

    companion object {
        private const val MAX_RECENT_HISTORY = 40
    }

    fun clearStats() {
        _totalRequests.set(0)
        _totalBlockedAds.set(0)
        _totalBlockedTrackers.set(0)
        _totalSponsorsSkipped.set(0)
        _requestsEvaluatedFlow.value = 0L
        _adsBlockedFlow.value = 0L
        _trackersBlockedFlow.value = 0L
        _sponsorsSkippedFlow.value = 0L
        _recentBlockedFlow.value = emptyList()
        _domainBlockedCounts.clear()
        _domainCountsFlow.value = emptyMap()
    }
}
