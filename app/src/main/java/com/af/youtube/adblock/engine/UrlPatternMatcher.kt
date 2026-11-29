package com.af.youtube.adblock.engine

import java.util.Locale
import java.util.regex.Pattern

object UrlPatternMatcher {

    fun compileAbpPattern(rawPattern: String): Pattern? {
        var pattern = rawPattern.trim()
        if (pattern.isEmpty()) return null

        // If regex literal like /pattern/
        if (pattern.startsWith("/") && pattern.endsWith("/") && pattern.length > 2) {
            return try {
                Pattern.compile(pattern.substring(1, pattern.length - 1), Pattern.CASE_INSENSITIVE)
            } catch (e: Exception) {
                null
            }
        }

        val sb = StringBuilder()

        var i = 0
        val len = pattern.length

        // Check beginning anchor
        if (pattern.startsWith("||")) {
            // Domain anchor: matches protocol and subdomains
            sb.append("^(?:https?://)?(?:[^/:]*\\.)?")
            i = 2
        } else if (pattern.startsWith("|")) {
            // Exact start anchor
            sb.append("^")
            i = 1
        }

        var endsWithAnchor = false
        var effectiveLen = len
        if (pattern.endsWith("|") && !pattern.endsWith("||")) {
            endsWithAnchor = true
            effectiveLen = len - 1
        }

        while (i < effectiveLen) {
            val c = pattern[i]
            when (c) {
                '*' -> sb.append(".*")
                '^' -> {
                    // Separator: matches anything that is not a letter, number, or _-.%
                    sb.append("(?:[^a-zA-Z0-9_\\-.%]|$)")
                }
                '.', '(', ')', '[', ']', '{', '}', '+', '?', '\\', '$', '|' -> {
                    sb.append('\\').append(c)
                }
                else -> sb.append(c)
            }
            i++
        }

        if (endsWithAnchor) {
            sb.append("$")
        }

        return try {
            Pattern.compile(sb.toString(), Pattern.CASE_INSENSITIVE)
        } catch (e: Exception) {
            null
        }
    }

    fun extractDomainFromUrl(url: String): String {
        val clean = url.trim().lowercase(Locale.ROOT)
        val afterScheme = when {
            clean.startsWith("https://") -> clean.substring(8)
            clean.startsWith("http://") -> clean.substring(7)
            clean.startsWith("//") -> clean.substring(2)
            else -> clean
        }
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        return host
    }
}
