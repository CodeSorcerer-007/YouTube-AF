package com.af.youtube.adblock

import com.af.youtube.adblock.engine.DomainTrie
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DomainTrieTest {

    private lateinit var trie: DomainTrie

    @Before
    fun setUp() {
        trie = DomainTrie()
    }

    @Test
    fun testInsertAndMatchExactDomain() {
        trie.insert("doubleclick.net")
        assertTrue(trie.matches("doubleclick.net"))
        assertTrue(trie.matches("ad.doubleclick.net"))
        assertTrue(trie.matches("googleads.g.doubleclick.net"))
        assertFalse(trie.matches("notdoubleclick.net"))
        assertFalse(trie.matches("google.com"))
    }

    @Test
    fun testMultipleDomainsAndSubdomains() {
        trie.insert("scorecardresearch.com")
        trie.insert("pagead2.googlesyndication.com")

        assertTrue(trie.matches("b.scorecardresearch.com"))
        assertTrue(trie.matches("pagead2.googlesyndication.com"))
        assertFalse(trie.matches("googlesyndication.com")) // Only pagead2 was inserted
    }

    @Test
    fun testClearTrie() {
        trie.insert("doubleclick.net")
        assertTrue(trie.matches("doubleclick.net"))
        trie.clear()
        assertFalse(trie.matches("doubleclick.net"))
    }
}
