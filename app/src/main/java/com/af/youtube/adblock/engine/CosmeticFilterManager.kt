package com.af.youtube.adblock.engine

import com.af.youtube.adblock.model.AdBlockRule
import java.util.concurrent.CopyOnWriteArrayList

class CosmeticFilterManager {
    private val hideRules = CopyOnWriteArrayList<AdBlockRule.CosmeticRule>()
    private val exceptionRules = CopyOnWriteArrayList<AdBlockRule.CosmeticRule>()

    fun addRule(rule: AdBlockRule.CosmeticRule) {
        if (rule.isException) {
            exceptionRules.add(rule)
        } else {
            hideRules.add(rule)
        }
    }

    fun addRules(newRules: Collection<AdBlockRule.CosmeticRule>) {
        newRules.forEach(::addRule)
    }

    fun clear() {
        hideRules.clear()
        exceptionRules.clear()
    }

    fun generateStylesheetForDomain(domain: String): String {
        val excludedSelectors = HashSet<String>()
        for (ex in exceptionRules) {
            if (ex.appliesTo(domain)) {
                excludedSelectors.add(ex.selector)
            }
        }

        val applicableSelectors = LinkedHashSet<String>()
        for (rule in hideRules) {
            if (rule.appliesTo(domain) && !excludedSelectors.contains(rule.selector)) {
                applicableSelectors.add(rule.selector)
            }
        }
        if (applicableSelectors.isEmpty()) return ""

        val joined = applicableSelectors.joinToString(",\n")
        return """
            $joined {
                display: none !important;
                visibility: hidden !important;
                opacity: 0 !important;
                height: 0 !important;
                min-height: 0 !important;
                max-height: 0 !important;
                pointer-events: none !important;
            }
        """.trimIndent()
    }

    fun generateInjectionJs(domain: String): String {
        val css = generateStylesheetForDomain(domain)
        if (css.isEmpty()) return ""

        val escapedCss = css.replace("\\", "\\\\")
            .replace("`", "\\`")
            .replace("$", "\\$")

        return """
            (function() {
                try {
                    window.__af_cosmetic_css = `$escapedCss`;
                    if (window.__af_cosmetic_enabled === false) return;
                    var styleId = '__af_youtube_cosmetic_style__';
                    var existing = document.getElementById(styleId);
                    if (!existing) {
                        var style = document.createElement('style');
                        style.id = styleId;
                        style.type = 'text/css';
                        style.textContent = `$escapedCss`;
                        (document.head || document.documentElement).appendChild(style);
                    }
                } catch(e) {}
            })();
        """.trimIndent()
    }

    fun generateRemovalJs(): String {
        return """
            (function() {
                try {
                    var el = document.getElementById('__af_youtube_cosmetic_style__');
                    if (el) el.remove();
                } catch(e) {}
            })();
        """.trimIndent()
    }
}
