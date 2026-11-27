package com.af.youtube.adblock.engine

import java.util.Locale

class DomainTrie {
    private class Node {
        val children = HashMap<String, Node>()
        var isTerminal: Boolean = false
        var ruleReference: Any? = null
    }

    private val root = Node()

    fun insert(domain: String, rule: Any? = null) {
        val parts = splitDomain(domain)
        if (parts.isEmpty()) return

        var current = root
        // Insert parts in reverse order (e.g. com -> doubleclick -> googleads)
        for (i in parts.indices.reversed()) {
            val part = parts[i]
            current = current.children.getOrPut(part) { Node() }
        }
        current.isTerminal = true
        current.ruleReference = rule
    }

    fun matches(host: String): Boolean {
        val parts = splitDomain(host)
        if (parts.isEmpty()) return false

        var current = root
        for (i in parts.indices.reversed()) {
            val part = parts[i]
            current = current.children[part] ?: return false
            if (current.isTerminal) {
                return true
            }
        }
        return false
    }

    fun findTerminalRule(host: String): Any? {
        val parts = splitDomain(host)
        if (parts.isEmpty()) return null

        var current = root
        var lastFoundRule: Any? = null
        for (i in parts.indices.reversed()) {
            val part = parts[i]
            current = current.children[part] ?: break
            if (current.isTerminal) {
                lastFoundRule = current.ruleReference ?: true
            }
        }
        return lastFoundRule
    }

    fun clear() {
        root.children.clear()
        root.isTerminal = false
        root.ruleReference = null
    }

    private fun splitDomain(domain: String): List<String> {
        val clean = domain.trim().lowercase(Locale.ROOT)
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore('/')
            .substringBefore(':')
        if (clean.isEmpty()) return emptyList()
        return clean.split('.')
    }
}
