package com.af.youtube.adblock.model

import java.util.Locale
import java.util.regex.Pattern

enum class PartyScope {
    ANY,
    FIRST_PARTY,
    THIRD_PARTY
}

object DomainMatcher {

    /**
     * Checks boundary-safe domain match (exact match or subdomain of [target]).
     * Prevents false positives like `notyoutube.com` matching `youtube.com`.
     */
    fun matchesBoundary(domain: String, target: String): Boolean {
        val d = domain.trim().lowercase(Locale.ROOT)
        val t = target.trim().lowercase(Locale.ROOT)
        if (d.isEmpty() || t.isEmpty()) return false
        return d == t || d.endsWith(".$t")
    }

    /**
     * Extracts approximate eTLD+1 registrable domain to distinguish first-party vs third-party requests.
     */
    fun registrableDomain(host: String): String {
        val clean = host.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return ""
        val parts = clean.split('.').filter { it.isNotEmpty() }
        if (parts.size <= 2) return clean
        val secondLast = parts[parts.size - 2]
        val last = parts.last()
        val takeCount = if (last.length == 2 && secondLast in MULTI_PART_SLDS && parts.size >= 3) 3 else 2
        return parts.takeLast(takeCount).joinToString(".")
    }

    fun isSameSite(hostA: String, hostB: String): Boolean {
        val a = registrableDomain(hostA)
        val b = registrableDomain(hostB)
        return a.isNotEmpty() && a == b
    }

    private val MULTI_PART_SLDS = setOf("co", "com", "org", "net", "edu", "gov", "ac", "ne", "or")
}

sealed class AdBlockRule {
    abstract val raw: String
    abstract val ruleType: RuleType

    data class NetworkRule(
        override val raw: String,
        val pattern: String,
        val isException: Boolean,
        val isDomainAnchor: Boolean,
        val domainTarget: String?,
        val compiledRegex: Pattern?,
        val allowedResourceTypes: Set<ResourceType>?,
        val prohibitedDomains: Set<String>?,
        val applicableDomains: Set<String>?,
        val partyScope: PartyScope = PartyScope.ANY,
        val isBadFilter: Boolean = false,
        val removeParams: Set<String>? = null
    ) : AdBlockRule() {
        override val ruleType: RuleType
            get() = if (isException) RuleType.ALLOW else RuleType.BLOCK

        /** Raw pattern + non-badfilter options signature used for `$badfilter` matching. */
        fun badFilterKey(): String = raw.replace(",badfilter", "").replace("\$badfilter,", "$").replace("\$badfilter", "")

        fun matchesResourceType(type: ResourceType): Boolean {
            val allowed = allowedResourceTypes ?: return true
            return allowed.contains(type)
        }

        fun matchesParty(requestHost: String, originDomain: String): Boolean {
            return when (partyScope) {
                PartyScope.ANY -> true
                PartyScope.FIRST_PARTY -> DomainMatcher.isSameSite(requestHost, originDomain)
                PartyScope.THIRD_PARTY -> !DomainMatcher.isSameSite(requestHost, originDomain)
            }
        }

        fun matchesOriginDomain(originDomain: String): Boolean {
            if (prohibitedDomains != null && prohibitedDomains.any { DomainMatcher.matchesBoundary(originDomain, it) }) {
                return false
            }
            if (applicableDomains != null && applicableDomains.isNotEmpty()) {
                return applicableDomains.any { DomainMatcher.matchesBoundary(originDomain, it) }
            }
            return true
        }
    }

    data class CosmeticRule(
        override val raw: String,
        val domains: Set<String>,
        val selector: String,
        val isException: Boolean = false
    ) : AdBlockRule() {
        override val ruleType: RuleType = RuleType.COSMETIC

        fun appliesTo(domain: String): Boolean {
            if (domains.isEmpty()) return true
            return domains.any { target ->
                DomainMatcher.matchesBoundary(domain, target) ||
                    (target == "m.youtube.com" && (domain == "www.youtube.com" || domain == "youtube.com"))
            }
        }
    }
}
