package com.af.youtube.adblock.engine

import android.net.Uri
import com.af.youtube.adblock.model.AdBlockRule
import com.af.youtube.adblock.model.BlockCategory
import com.af.youtube.adblock.model.EvaluationResult
import com.af.youtube.adblock.model.ResourceType
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

class AdBlockEngine(
    private val statsRepository: AdBlockStatsRepository
) {
    private val blockedDomainTrie = DomainTrie()
    private val allowedDomainTrie = DomainTrie()

    private val blockRules = CopyOnWriteArrayList<AdBlockRule.NetworkRule>()
    private val allowRules = CopyOnWriteArrayList<AdBlockRule.NetworkRule>()
    val cosmeticManager = CosmeticFilterManager()

    // High-performance token bucket index for sub-millisecond pattern & regex matching
    private val tokenBucketIndex = ConcurrentHashMap<String, MutableList<AdBlockRule.NetworkRule>>()
    private val universalBlockRules = CopyOnWriteArrayList<AdBlockRule.NetworkRule>()

    private val _isEnabledFlow = MutableStateFlow(true)
    val isEnabledFlow: StateFlow<Boolean> = _isEnabledFlow.asStateFlow()

    private val _isCosmeticEnabledFlow = MutableStateFlow(true)
    val isCosmeticEnabledFlow: StateFlow<Boolean> = _isCosmeticEnabledFlow.asStateFlow()

    @Volatile
    var isEnabled: Boolean = true
        set(value) {
            field = value
            _isEnabledFlow.value = value
        }

    @Volatile
    var isCosmeticEnabled: Boolean = true
        set(value) {
            field = value
            _isCosmeticEnabledFlow.value = value
        }

    init {
        // Critical default whitelist to safeguard video streams and Google Auth
        initDefaultAllowlists()
    }

    private fun initDefaultAllowlists() {
        val essentialAllowedHosts = listOf(
            "googlevideo.com",
            "ytimg.com",
            "i.ytimg.com",
            "accounts.google.com",
            "accounts.youtube.com",
            "myaccount.google.com",
            "apis.google.com",
            "googleapis.com",
            "ssl.gstatic.com",
            "fonts.gstatic.com",
            "fonts.googleapis.com",
            "gstatic.com",
            "sponsor.ajay.app"
        )
        for (host in essentialAllowedHosts) {
            allowedDomainTrie.insert(host)
        }
    }

    fun clearRules() {
        blockedDomainTrie.clear()
        allowedDomainTrie.clear()
        blockRules.clear()
        allowRules.clear()
        tokenBucketIndex.clear()
        universalBlockRules.clear()
        cosmeticManager.clear()
        initDefaultAllowlists()
    }

    fun addRule(rule: AdBlockRule) {
        when (rule) {
            is AdBlockRule.NetworkRule -> {
                if (rule.isException) {
                    if (rule.isDomainAnchor && rule.domainTarget != null && rule.allowedResourceTypes == null) {
                        allowedDomainTrie.insert(rule.domainTarget, rule)
                    }
                    allowRules.add(rule)
                } else {
                    if (rule.isDomainAnchor && rule.domainTarget != null && rule.allowedResourceTypes == null &&
                        rule.prohibitedDomains == null && rule.applicableDomains == null &&
                        !isEssentialDomain(rule.domainTarget)
                    ) {
                        blockedDomainTrie.insert(rule.domainTarget, rule)
                    }
                    blockRules.add(rule)
                    indexBlockRule(rule)
                }
            }
            is AdBlockRule.CosmeticRule -> {
                cosmeticManager.addRule(rule)
            }
        }
    }

    private fun indexBlockRule(rule: AdBlockRule.NetworkRule) {
        val tokens = extractRuleTokens(rule.pattern)
        if (tokens.isEmpty()) {
            universalBlockRules.add(rule)
        } else {
            for (token in tokens) {
                tokenBucketIndex.compute(token) { _, list ->
                    val bucket = list ?: Collections.synchronizedList(ArrayList())
                    bucket.add(rule)
                    bucket
                }
            }
        }
    }

    private fun extractRuleTokens(pattern: String): Set<String> {
        val tokens = HashSet<String>()
        val clean = pattern
            .removePrefix("||")
            .removePrefix("|")
            .removePrefix("@@")
            .removeSuffix("|")
            .removeSuffix("^")

        val parts = clean.split(Regex("[^a-zA-Z0-9_]"))
        for (p in parts) {
            val token = p.lowercase(Locale.ROOT)
            if (token.length >= 3 && !STOP_TOKENS.contains(token)) {
                tokens.add(token)
            }
        }
        return tokens
    }

    private fun extractUrlTokens(url: String): Set<String> {
        val tokens = HashSet<String>()
        val parts = url.split(Regex("[^a-zA-Z0-9_]"))
        for (p in parts) {
            val token = p.lowercase(Locale.ROOT)
            if (token.length >= 3 && !STOP_TOKENS.contains(token)) {
                tokens.add(token)
            }
        }
        return tokens
    }

    private fun isEssentialDomain(domain: String): Boolean {
        val d = domain.lowercase(Locale.ROOT)
        return d == "youtube.com" || d.endsWith(".youtube.com") ||
                d == "youtu.be" || d.endsWith(".youtu.be") ||
                d == "googlevideo.com" || d.endsWith(".googlevideo.com") ||
                d == "google.com" || d.endsWith(".google.com") ||
                d == "gstatic.com" || d.endsWith(".gstatic.com") ||
                d == "ytimg.com" || d.endsWith(".ytimg.com")
    }

    fun evaluate(
        url: String,
        headers: Map<String, String>?,
        isForMainFrame: Boolean
    ): EvaluationResult {
        statsRepository.recordRequestEvaluated()

        if (!isEnabled) {
            return EvaluationResult.ALLOWED
        }

        // Never block main frame document navigations on YouTube or Auth
        if (isForMainFrame) {
            return EvaluationResult.ALLOWED
        }

        val host = UrlPatternMatcher.extractDomainFromUrl(url)
        val resourceType = ResourceType.inferFromUrlAndHeaders(url, headers, isForMainFrame)

        // 1. Whitelist Check (Exception rules have total priority)
        // Check allowed domain Trie first
        if (allowedDomainTrie.matches(host)) {
            // Even if the domain is googlevideo.com or ytimg.com, verify if it's an explicit ad endpoint
            if (!isExplicitAdUrl(url)) {
                return EvaluationResult.ALLOWED
            }
        }

        // Check general allow rules
        for (allowRule in allowRules) {
            if (matchesRule(allowRule, url, host, resourceType)) {
                return EvaluationResult.ALLOWED
            }
        }

        // 2. High-speed Domain Blocklist Check (Trie)
        if (blockedDomainTrie.matches(host)) {
            val category = categorizeBlockedUrl(url, host)
            val matchedRule = (blockedDomainTrie.findTerminalRule(host) as? AdBlockRule.NetworkRule)
                ?: AdBlockRule.NetworkRule(
                    raw = "||$host^",
                    pattern = host,
                    isException = false,
                    isDomainAnchor = true,
                    domainTarget = host,
                    compiledRegex = null,
                    allowedResourceTypes = null,
                    prohibitedDomains = null,
                    applicableDomains = null
                )
            statsRepository.recordBlockedRequest(url, host, resourceType, matchedRule.raw, category)
            return EvaluationResult.blocked(matchedRule, category, "Domain matches blocklist: $host")
        }

        // 3. High-Speed Token-Bucket Pattern & Regex Rules Check
        val urlTokens = extractUrlTokens(url)
        val testedRules = HashSet<AdBlockRule.NetworkRule>()

        for (token in urlTokens) {
            val bucket = tokenBucketIndex[token] ?: continue
            // Iterate snapshot of the bucket
            val snapshot = synchronized(bucket) { ArrayList(bucket) }
            for (rule in snapshot) {
                if (testedRules.add(rule)) {
                    if (matchesRule(rule, url, host, resourceType)) {
                        val category = categorizeBlockedUrl(url, host)
                        statsRepository.recordBlockedRequest(url, host, resourceType, rule.raw, category)
                        return EvaluationResult.blocked(rule, category, "URL matches indexed filter rule: ${rule.raw}")
                    }
                }
            }
        }

        // Check universal rules that don't have searchable tokens
        for (rule in universalBlockRules) {
            if (testedRules.add(rule)) {
                if (matchesRule(rule, url, host, resourceType)) {
                    val category = categorizeBlockedUrl(url, host)
                    statsRepository.recordBlockedRequest(url, host, resourceType, rule.raw, category)
                    return EvaluationResult.blocked(rule, category, "URL matches generic filter rule: ${rule.raw}")
                }
            }
        }

        return EvaluationResult.ALLOWED
    }

    private fun matchesRule(
        rule: AdBlockRule.NetworkRule,
        url: String,
        host: String,
        resourceType: ResourceType
    ): Boolean {
        if (!rule.matchesResourceType(resourceType)) {
            return false
        }
        if (!rule.matchesOriginDomain(host)) {
            return false
        }

        val regex = rule.compiledRegex
        if (regex != null) {
            return regex.matcher(url).find()
        }

        if (rule.domainTarget != null) {
            return host == rule.domainTarget || host.endsWith(".${rule.domainTarget}")
        }

        return url.contains(rule.pattern, ignoreCase = true)
    }

    private fun isExplicitAdUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        return lower.contains("/api/stats/ads") ||
                lower.contains("/pagead/") ||
                lower.contains("/ptracking") ||
                lower.contains("/get_midroll_info") ||
                lower.contains("adformat=") ||
                lower.contains("ad_format=") ||
                lower.contains("ad_type=") ||
                lower.contains("googleads") ||
                lower.contains("doubleclick") ||
                lower.contains("googlesyndication") ||
                lower.contains("googleadservices") ||
                (lower.contains("/youtubei/v1/log_event") && (lower.contains("adformat") || lower.contains("ad_type")))
    }

    private fun categorizeBlockedUrl(url: String, host: String): BlockCategory {
        val lowerUrl = url.lowercase(Locale.ROOT)
        val lowerHost = host.lowercase(Locale.ROOT)

        return when {
            lowerHost.contains("doubleclick") || lowerHost.contains("googlead") || lowerHost.contains("pagead") ||
                    lowerUrl.contains("/pagead/") || lowerUrl.contains("/api/stats/ads") -> BlockCategory.ADVERTISEMENT
            lowerHost.contains("analytics") || lowerHost.contains("telemetry") || lowerUrl.contains("/log_event") ||
                    lowerHost.contains("crashlytics") || lowerHost.contains("scorecardresearch") -> BlockCategory.TRACKER_TELEMETRY
            lowerUrl.endsWith(".js") -> BlockCategory.MALICIOUS_SCRIPT
            else -> BlockCategory.ADVERTISEMENT
        }
    }

    companion object {
        private val STOP_TOKENS = setOf("http", "https", "com", "net", "org", "www", "html", "json")
    }
}
