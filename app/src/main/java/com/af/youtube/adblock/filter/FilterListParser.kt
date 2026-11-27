package com.af.youtube.adblock.filter

import com.af.youtube.adblock.engine.UrlPatternMatcher
import com.af.youtube.adblock.model.AdBlockRule
import com.af.youtube.adblock.model.ResourceType
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.Locale

object FilterListParser {

    fun parse(inputStream: InputStream): List<AdBlockRule> {
        val rules = ArrayList<AdBlockRule>()
        val reader = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8))
        reader.useLines { lines ->
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("!") || trimmed.startsWith("[")) {
                    continue
                }

                val rule = parseLine(trimmed)
                if (rule != null) {
                    rules.add(rule)
                }
            }
        }
        return rules
    }

    fun parseLine(line: String): AdBlockRule? {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("!") || trimmed.startsWith("[")) {
            return null
        }

        // Cosmetic / Element Hiding rule (e.g. example.com##.ad-banner or ##.ad-slot)
        // Skip exception rules (#@#, #@?#), procedural filters (#?#), snippets (#$#, #$?), or scriptlets (+js)
        if (trimmed.contains("#@#") || trimmed.contains("#?#") || trimmed.contains("#@?#") ||
            trimmed.contains("#$#") || trimmed.contains("#$?") || trimmed.contains("#@$") ||
            trimmed.contains("##+js") || trimmed.contains("#@#+js")
        ) {
            return null
        }

        if (trimmed.contains("##")) {
            val parts = trimmed.split("##", limit = 2)
            val domainsPart = parts[0].trim()
            val selector = parts[1].trim()
            if (selector.isEmpty() || selector.startsWith("+js(")) return null

            val domains = if (domainsPart.isEmpty()) {
                emptySet()
            } else {
                domainsPart.split(',')
                    .map { it.trim().lowercase(Locale.ROOT) }
                    .filter { it.isNotEmpty() && !it.startsWith("~") }
                    .toSet()
            }
            // If domainsPart was non-empty (e.g. only negated domains) and nothing remains, skip
            if (domainsPart.isNotEmpty() && domains.isEmpty()) return null

            return AdBlockRule.CosmeticRule(
                raw = trimmed,
                domains = domains,
                selector = selector
            )
        }

        // Network Rules
        var working = trimmed
        val isException = working.startsWith("@@")
        if (isException) {
            working = working.substring(2)
        }

        // Check for ABP options ($script,image,domain=...)
        val optionIndex = working.indexOf('$')
        var optionsString: String? = null
        if (optionIndex != -1) {
            optionsString = working.substring(optionIndex + 1)
            working = working.substring(0, optionIndex)
        }

        var allowedResourceTypes: MutableSet<ResourceType>? = null
        var prohibitedDomains: MutableSet<String>? = null
        var applicableDomains: MutableSet<String>? = null

        if (!optionsString.isNullOrEmpty()) {
            val opts = optionsString.split(',')
            for (opt in opts) {
                val cleanOpt = opt.trim().lowercase(Locale.ROOT)
                if (cleanOpt.isEmpty()) continue
                if (cleanOpt.startsWith("domain=")) {
                    val domainList = cleanOpt.substring(7).split('|')
                    for (d in domainList) {
                        if (d.startsWith("~")) {
                            if (prohibitedDomains == null) prohibitedDomains = HashSet()
                            prohibitedDomains.add(d.substring(1))
                        } else {
                            if (applicableDomains == null) applicableDomains = HashSet()
                            applicableDomains.add(d)
                        }
                    }
                } else {
                    val type = ResourceType.fromAbpOption(cleanOpt)
                    if (type != null) {
                        if (allowedResourceTypes == null) allowedResourceTypes = HashSet()
                        allowedResourceTypes.add(type)
                    } else if (UNSUPPORTED_BLOCKING_OPTIONS.any { cleanOpt == it || cleanOpt.startsWith("$it=") } || cleanOpt.startsWith("~")) {
                        // Skip rules containing unsupported behavioral modifiers (popup, badfilter, csp, redirect, ~third-party, etc.)
                        // so we don't drop their scope and create false-positive blocks.
                        return null
                    }
                }
            }
        }

        val isDomainAnchor = working.startsWith("||")
        var domainTarget: String? = null
        if (isDomainAnchor) {
            val rawTarget = working.substring(2)
            // A domainTarget for Trie-level whole-domain blocking is ONLY valid if there is NO path component!
            val slashIdx = rawTarget.indexOf('/')
            if (slashIdx == -1) {
                val endIdx = rawTarget.indexOfAny(charArrayOf('^', ':', '?'))
                domainTarget = if (endIdx != -1) {
                    rawTarget.substring(0, endIdx).lowercase(Locale.ROOT)
                } else {
                    rawTarget.lowercase(Locale.ROOT)
                }
            }
        }

        val compiledRegex = UrlPatternMatcher.compileAbpPattern(working)

        return AdBlockRule.NetworkRule(
            raw = trimmed,
            pattern = working,
            isException = isException,
            isDomainAnchor = isDomainAnchor,
            domainTarget = domainTarget,
            compiledRegex = compiledRegex,
            allowedResourceTypes = allowedResourceTypes,
            prohibitedDomains = prohibitedDomains,
            applicableDomains = applicableDomains
        )
    }

    private val UNSUPPORTED_BLOCKING_OPTIONS = setOf(
        "popup",
        "popunder",
        "elemhide",
        "generichide",
        "genericblock",
        "third-party",
        "3p",
        "first-party",
        "1p",
        "csp",
        "redirect",
        "redirect-rule",
        "rewrite",
        "replace",
        "removeparam",
        "badfilter",
        "webrtc",
        "websocket",
        "header",
        "denyallow",
        "method",
        "permissions",
        "to"
    )
}
