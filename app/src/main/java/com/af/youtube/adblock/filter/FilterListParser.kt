package com.af.youtube.adblock.filter

import com.af.youtube.adblock.engine.UrlPatternMatcher
import com.af.youtube.adblock.model.AdBlockRule
import com.af.youtube.adblock.model.PartyScope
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
                parseLine(trimmed)?.let(rules::add)
            }
        }
        return rules
    }

    fun parseLine(line: String): AdBlockRule? {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("!") || trimmed.startsWith("[")) {
            return null
        }

        // Skip procedural/scriptlet/HTML filters that cannot be safely evaluated as pure CSS selectors
        if (trimmed.contains("#?#") || trimmed.contains("#@?#") ||
            trimmed.contains("#$#") || trimmed.contains("#$?") || trimmed.contains("#@$") ||
            trimmed.contains("##+js") || trimmed.contains("#@#+js")
        ) {
            return null
        }

        if (trimmed.contains("#@#")) {
            return parseCosmetic(trimmed, delimiter = "#@#", isException = true)
        }
        if (trimmed.contains("##")) {
            return parseCosmetic(trimmed, delimiter = "##", isException = false)
        }

        return parseNetwork(trimmed)
    }

    private fun parseCosmetic(raw: String, delimiter: String, isException: Boolean): AdBlockRule.CosmeticRule? {
        val parts = raw.split(delimiter, limit = 2)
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
        if (domainsPart.isNotEmpty() && domains.isEmpty()) return null

        return AdBlockRule.CosmeticRule(
            raw = raw,
            domains = domains,
            selector = selector,
            isException = isException
        )
    }

    private fun parseNetwork(trimmed: String): AdBlockRule.NetworkRule? {
        var working = trimmed
        val isException = working.startsWith("@@")
        if (isException) {
            working = working.substring(2)
        }

        val optionIndex = working.indexOf('$')
        var optionsString: String? = null
        if (optionIndex != -1) {
            optionsString = working.substring(optionIndex + 1)
            working = working.substring(0, optionIndex)
        }

        var allowedResourceTypes: MutableSet<ResourceType>? = null
        var prohibitedDomains: MutableSet<String>? = null
        var applicableDomains: MutableSet<String>? = null
        var partyScope = PartyScope.ANY
        var isBadFilter = false
        var removeParams: MutableSet<String>? = null

        if (!optionsString.isNullOrEmpty()) {
            for (opt in optionsString.split(',')) {
                val cleanOpt = opt.trim().lowercase(Locale.ROOT)
                if (cleanOpt.isEmpty()) continue
                when {
                    cleanOpt.startsWith("domain=") -> {
                        for (d in cleanOpt.substring(7).split('|')) {
                            if (d.isBlank()) continue
                            if (d.startsWith("~")) {
                                (prohibitedDomains ?: HashSet<String>().also { prohibitedDomains = it }).add(d.substring(1))
                            } else {
                                (applicableDomains ?: HashSet<String>().also { applicableDomains = it }).add(d)
                            }
                        }
                    }
                    cleanOpt == "third-party" || cleanOpt == "3p" -> {
                        partyScope = PartyScope.THIRD_PARTY
                    }
                    cleanOpt == "~third-party" || cleanOpt == "~3p" || cleanOpt == "first-party" || cleanOpt == "1p" -> {
                        partyScope = PartyScope.FIRST_PARTY
                    }
                    cleanOpt == "badfilter" -> {
                        isBadFilter = true
                    }
                    cleanOpt.startsWith("removeparam=") -> {
                        val param = opt.trim().substringAfter("=", "").trim()
                        if (param.isEmpty() || param.startsWith("/") || param.startsWith("~")) return null
                        (removeParams ?: HashSet<String>().also { removeParams = it }).add(param)
                    }
                    else -> {
                        val type = ResourceType.fromAbpOption(cleanOpt)
                        if (type != null) {
                            (allowedResourceTypes ?: HashSet<ResourceType>().also { allowedResourceTypes = it }).add(type)
                        } else if (UNSUPPORTED_BLOCKING_OPTIONS.any { cleanOpt == it || cleanOpt.startsWith("$it=") } ||
                            cleanOpt.startsWith("~")
                        ) {
                            return null
                        }
                    }
                }
            }
        }

        val isDomainAnchor = working.startsWith("||")
        var domainTarget: String? = null
        if (isDomainAnchor) {
            val rawTarget = working.substring(2)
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
            applicableDomains = applicableDomains,
            partyScope = partyScope,
            isBadFilter = isBadFilter,
            removeParams = removeParams
        )
    }

    private val UNSUPPORTED_BLOCKING_OPTIONS = setOf(
        "popup",
        "popunder",
        "elemhide",
        "generichide",
        "genericblock",
        "csp",
        "redirect",
        "redirect-rule",
        "rewrite",
        "replace",
        "webrtc",
        "websocket",
        "header",
        "denyallow",
        "method",
        "permissions",
        "to"
    )
}
