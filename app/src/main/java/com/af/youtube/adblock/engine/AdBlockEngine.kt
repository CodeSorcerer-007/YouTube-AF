package com.af.youtube.adblock.engine

import com.af.youtube.adblock.model.AdBlockRule
import com.af.youtube.adblock.model.BlockCategory
import com.af.youtube.adblock.model.DomainMatcher
import com.af.youtube.adblock.model.EvaluationResult
import com.af.youtube.adblock.model.PartyScope
import com.af.youtube.adblock.model.ResourceType
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

class AdBlockEngine(
    private val statsRepository: AdBlockStatsRepository
) {
    private val ruleLock = ReentrantReadWriteLock()
    private val blockedDomainTrie = DomainTrie()
    private val allowedDomainTrie = DomainTrie()

    private val blockRules = CopyOnWriteArrayList<AdBlockRule.NetworkRule>()
    private val allowRules = CopyOnWriteArrayList<AdBlockRule.NetworkRule>()
    private val badFilterKeys = ConcurrentHashMap.newKeySet<String>()
    val cosmeticManager = CosmeticFilterManager()

    private val tokenBucketIndex = ConcurrentHashMap<String, MutableList<AdBlockRule.NetworkRule>>()
    private val universalBlockRules = CopyOnWriteArrayList<AdBlockRule.NetworkRule>()
    private val removeParamRules = CopyOnWriteArrayList<AdBlockRule.NetworkRule>()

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
            "fonts.googleapis.com",
            "youtubei.googleapis.com",
            "www.googleapis.com",
            "ajax.googleapis.com",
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

    private fun clearRulesUnlocked() {
        blockedDomainTrie.clear()
        allowedDomainTrie.clear()
        blockRules.clear()
        allowRules.clear()
        badFilterKeys.clear()
        tokenBucketIndex.clear()
        universalBlockRules.clear()
        removeParamRules.clear()
        cosmeticManager.clear()
        initDefaultAllowlists()
    }

    fun replaceRules(rules: Collection<AdBlockRule>) {
        ruleLock.write {
            clearRulesUnlocked()
            for (rule in rules) {
                addRuleUnlocked(rule)
            }
        }
    }

    fun addRule(rule: AdBlockRule) {
        ruleLock.write {
            addRuleUnlocked(rule)
        }
    }

    private fun addRuleUnlocked(rule: AdBlockRule) {
        when (rule) {
            is AdBlockRule.NetworkRule -> {
                if (rule.isBadFilter) {
                    badFilterKeys.add(rule.badFilterKey())
                    return
                }
                if (rule.isException) {
                    if (rule.isDomainAnchor && rule.domainTarget != null &&
                        rule.allowedResourceTypes == null &&
                        rule.prohibitedDomains == null && rule.applicableDomains == null &&
                        rule.partyScope == PartyScope.ANY
                    ) {
                        allowedDomainTrie.insert(rule.domainTarget, rule)
                    }
                    allowRules.add(rule)
                } else {
                    // $removeparam rules only rewrite tracking query params; never cancel entire network requests
                    if (rule.removeParams != null) {
                        blockRules.add(rule)
                        removeParamRules.add(rule)
                        return
                    }
                    if (rule.isDomainAnchor && rule.domainTarget != null &&
                        rule.allowedResourceTypes == null &&
                        rule.prohibitedDomains == null && rule.applicableDomains == null &&
                        rule.partyScope == PartyScope.ANY &&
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

        val parts = clean.split(TOKEN_SPLIT_REGEX)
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
        val parts = url.split(TOKEN_SPLIT_REGEX)
        for (p in parts) {
            val token = p.lowercase(Locale.ROOT)
            if (token.length >= 3 && !STOP_TOKENS.contains(token)) {
                tokens.add(token)
            }
        }
        return tokens
    }

    private fun isEssentialDomain(domain: String): Boolean {
        return DomainMatcher.matchesBoundary(domain, "youtube.com") ||
            DomainMatcher.matchesBoundary(domain, "youtu.be") ||
            DomainMatcher.matchesBoundary(domain, "googlevideo.com") ||
            DomainMatcher.matchesBoundary(domain, "google.com") ||
            DomainMatcher.matchesBoundary(domain, "gstatic.com") ||
            DomainMatcher.matchesBoundary(domain, "ytimg.com")
    }

    fun evaluate(
        url: String,
        headers: Map<String, String>?,
        isForMainFrame: Boolean,
        pageOriginHost: String = DEFAULT_ORIGIN_HOST
    ): EvaluationResult {
        statsRepository.recordRequestEvaluated()

        if (!isEnabled || isForMainFrame) {
            return EvaluationResult.ALLOWED
        }

        val host = UrlPatternMatcher.extractDomainFromUrl(url)
        val effectiveOrigin = extractRefererHost(headers) ?: pageOriginHost.ifBlank { host }
        val resourceType = ResourceType.inferFromUrlAndHeaders(url, headers, isForMainFrame)

        return ruleLock.read {
            if (allowedDomainTrie.matches(host) && !isExplicitAdUrl(url)) {
                return@read EvaluationResult.ALLOWED
            }

            for (allowRule in allowRules) {
                if (!badFilterKeys.contains(allowRule.raw) &&
                    matchesRule(allowRule, url, host, effectiveOrigin, resourceType)
                ) {
                    return@read EvaluationResult.ALLOWED
                }
            }

            if (blockedDomainTrie.matches(host)) {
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
                if (!badFilterKeys.contains(matchedRule.raw)) {
                    val category = categorizeBlockedUrl(url, host)
                    statsRepository.recordBlockedRequest(url, host, resourceType, matchedRule.raw, category)
                    return@read EvaluationResult.blocked(matchedRule, category, "Domain matches blocklist: $host")
                }
            }

            val urlTokens = extractUrlTokens(url)
            val testedRules = HashSet<AdBlockRule.NetworkRule>()

            for (token in urlTokens) {
                val bucket = tokenBucketIndex[token] ?: continue
                val snapshot = synchronized(bucket) { ArrayList(bucket) }
                for (rule in snapshot) {
                    if (testedRules.add(rule) && !badFilterKeys.contains(rule.raw)) {
                        if (matchesRule(rule, url, host, effectiveOrigin, resourceType)) {
                            val category = categorizeBlockedUrl(url, host)
                            statsRepository.recordBlockedRequest(url, host, resourceType, rule.raw, category)
                            return@read EvaluationResult.blocked(rule, category, "URL matches filter rule: ${rule.raw}")
                        }
                    }
                }
            }

            for (rule in universalBlockRules) {
                if (testedRules.add(rule) && !badFilterKeys.contains(rule.raw)) {
                    if (matchesRule(rule, url, host, effectiveOrigin, resourceType)) {
                        val category = categorizeBlockedUrl(url, host)
                        statsRepository.recordBlockedRequest(url, host, resourceType, rule.raw, category)
                        return@read EvaluationResult.blocked(rule, category, "URL matches generic rule: ${rule.raw}")
                    }
                }
            }

            EvaluationResult.ALLOWED
        }
    }

    /**
     * Applies any active `$removeparam` rules to strip tracking query parameters from [url]
     * without aborting the request.
     */
    fun sanitizeUrl(
        url: String,
        headers: Map<String, String>? = null,
        isForMainFrame: Boolean = true,
        pageOriginHost: String = DEFAULT_ORIGIN_HOST
    ): String {
        if (!isEnabled || removeParamRules.isEmpty()) return url
        val qIdx = url.indexOf('?')
        if (qIdx == -1) return url

        val host = UrlPatternMatcher.extractDomainFromUrl(url)
        val effectiveOrigin = extractRefererHost(headers) ?: pageOriginHost.ifBlank { host }
        val resourceType = ResourceType.inferFromUrlAndHeaders(url, headers, isForMainFrame)

        val paramsToStrip = ruleLock.read {
            var collected: MutableSet<String>? = null
            for (rule in removeParamRules) {
                if (badFilterKeys.contains(rule.raw)) continue
                val targets = rule.removeParams ?: continue
                if (matchesRule(rule, url, host, effectiveOrigin, resourceType)) {
                    (collected ?: HashSet<String>().also { collected = it }).addAll(targets)
                }
            }
            collected
        } ?: return url

        val parsed = runCatching { URI(url) }.getOrNull() ?: return url
        val rawQuery = parsed.rawQuery ?: return url
        val kept = rawQuery.split('&').filter { param ->
            if (param.isEmpty()) return@filter false
            val eq = param.indexOf('=')
            val rawKey = if (eq >= 0) param.substring(0, eq) else param
            val decodedKey = runCatching {
                URLDecoder.decode(rawKey, StandardCharsets.UTF_8.name())
            }.getOrDefault(rawKey)
            !paramsToStrip.contains(decodedKey)
        }
        val base = url.substring(0, qIdx)
        val fragment = parsed.rawFragment?.let { "#$it" }.orEmpty()
        return if (kept.isEmpty()) {
            "$base$fragment"
        } else {
            "$base?${kept.joinToString("&")}$fragment"
        }
    }

    private fun extractRefererHost(headers: Map<String, String>?): String? {
        val referer = headers?.entries
            ?.firstOrNull { it.key.equals("Referer", ignoreCase = true) }
            ?.value ?: return null
        return UrlPatternMatcher.extractDomainFromUrl(referer).takeIf { it.isNotEmpty() }
    }

    private fun matchesRule(
        rule: AdBlockRule.NetworkRule,
        url: String,
        host: String,
        originDomain: String,
        resourceType: ResourceType
    ): Boolean {
        if (!rule.matchesResourceType(resourceType)) return false
        if (!rule.matchesParty(host, originDomain)) return false
        if (!rule.matchesOriginDomain(originDomain)) return false

        val regex = rule.compiledRegex
        if (regex != null) {
            return regex.matcher(url).find()
        }

        if (rule.domainTarget != null) {
            return DomainMatcher.matchesBoundary(host, rule.domainTarget)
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
        private const val DEFAULT_ORIGIN_HOST = "m.youtube.com"
        private val TOKEN_SPLIT_REGEX = Regex("[^a-zA-Z0-9_]")
        private val STOP_TOKENS = setOf("http", "https", "com", "net", "org", "www", "html", "json")
    }
}
