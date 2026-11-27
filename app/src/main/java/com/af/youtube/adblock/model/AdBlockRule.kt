package com.af.youtube.adblock.model

import java.util.regex.Pattern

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
        val applicableDomains: Set<String>?
    ) : AdBlockRule() {
        override val ruleType: RuleType
            get() = if (isException) RuleType.ALLOW else RuleType.BLOCK

        fun matchesResourceType(type: ResourceType): Boolean {
            val allowed = allowedResourceTypes ?: return true
            return allowed.contains(type)
        }

        fun matchesOriginDomain(originDomain: String): Boolean {
            if (prohibitedDomains != null && prohibitedDomains.any { originDomain.endsWith(it) }) {
                return false
            }
            if (applicableDomains != null && applicableDomains.isNotEmpty()) {
                return applicableDomains.any { originDomain.endsWith(it) }
            }
            return true
        }
    }

    data class CosmeticRule(
        override val raw: String,
        val domains: Set<String>,
        val selector: String
    ) : AdBlockRule() {
        override val ruleType: RuleType = RuleType.COSMETIC

        fun appliesTo(domain: String): Boolean {
            if (domains.isEmpty()) return true
            return domains.any { target ->
                domain.endsWith(target) ||
                (target == "m.youtube.com" && (domain == "www.youtube.com" || domain == "youtube.com")) ||
                (target == "youtube.com" && domain.endsWith("youtube.com"))
            }
        }
    }
}
