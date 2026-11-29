package com.af.youtube.adblock.stats

import com.af.youtube.adblock.model.BlockCategory
import com.af.youtube.adblock.model.ResourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AdBlockStatsRepositoryTest {

    private lateinit var repository: AdBlockStatsRepository

    @Before
    fun setup() {
        repository = AdBlockStatsRepository()
    }

    @Test
    fun recordBlockedRequest_collapsesConsecutiveDuplicatesAndSeparatesCategories() {
        repository.recordBlockedRequest(
            url = "https://doubleclick.net/a",
            domain = "doubleclick.net",
            resourceType = ResourceType.SCRIPT,
            rule = "||doubleclick.net^",
            category = BlockCategory.ADVERTISEMENT
        )
        repository.recordBlockedRequest(
            url = "https://doubleclick.net/b",
            domain = "doubleclick.net",
            resourceType = ResourceType.XMLHTTPREQUEST,
            rule = "||doubleclick.net^",
            category = BlockCategory.ADVERTISEMENT
        )
        repository.recordBlockedRequest(
            url = "https://analytics.google.com/collect",
            domain = "analytics.google.com",
            resourceType = ResourceType.PING,
            rule = "||analytics.google.com^",
            category = BlockCategory.TRACKER_TELEMETRY
        )

        assertEquals(2L, repository.adsBlockedFlow.value)
        assertEquals(1L, repository.trackersBlockedFlow.value)

        val recent = repository.recentBlockedFlow.value
        assertEquals(2, recent.size)
        assertEquals("analytics.google.com", recent[0].domain)
        assertEquals(1, recent[0].hitCount)
        assertEquals("doubleclick.net", recent[1].domain)
        assertEquals(2, recent[1].hitCount)

        val top = repository.topBlockedDomains(1)
        assertEquals(mapOf("doubleclick.net" to 2), top)
    }

    @Test
    fun recordBlockedRequest_collapsesNonAdjacentDuplicatesAndPromotesLatestToTop() {
        repository.recordBlockedRequest(
            url = "Scriptlet:Blocked XHR: //googleads.g.doubleclick.net/pagead/id?1",
            domain = "youtube.com",
            resourceType = ResourceType.XMLHTTPREQUEST,
            rule = "Scriptlet:Blocked XHR: //googleads.g.doubleclick.net/pagead/id",
            category = BlockCategory.ADVERTISEMENT
        )
        repository.recordBlockedRequest(
            url = "https://static.doubleclick.net/ad.js",
            domain = "static.doubleclick.net",
            resourceType = ResourceType.SCRIPT,
            rule = "||static.doubleclick.net^",
            category = BlockCategory.ADVERTISEMENT
        )
        repository.recordBlockedRequest(
            url = "Scriptlet:Blocked XHR: //googleads.g.doubleclick.net/pagead/id?2",
            domain = "youtube.com",
            resourceType = ResourceType.XMLHTTPREQUEST,
            rule = "Scriptlet:Blocked XHR: //googleads.g.doubleclick.net/pagead/id",
            category = BlockCategory.ADVERTISEMENT
        )

        val recent = repository.recentBlockedFlow.value
        assertEquals(2, recent.size)
        assertEquals("youtube.com", recent[0].domain)
        assertEquals(2, recent[0].hitCount)
        assertEquals("static.doubleclick.net", recent[1].domain)
        assertEquals(1, recent[1].hitCount)
    }

    @Test
    fun recordSponsorSkipped_accumulatesSecondsAndClearResetsAllCounters() {
        repository.recordSponsorSkipped("sponsor", 12.6f)
        repository.recordSponsorSkipped("selfpromo", 5.5f)

        assertEquals(2L, repository.sponsorsSkippedFlow.value)
        assertEquals(18L, repository.sponsorSecondsSavedFlow.value)

        repository.clearStats()
        assertEquals(0L, repository.requestsEvaluatedFlow.value)
        assertEquals(0L, repository.adsBlockedFlow.value)
        assertEquals(0L, repository.trackersBlockedFlow.value)
        assertEquals(0L, repository.sponsorsSkippedFlow.value)
        assertEquals(0L, repository.sponsorSecondsSavedFlow.value)
        assertTrue(repository.recentBlockedFlow.value.isEmpty())
        assertTrue(repository.topBlockedDomains().isEmpty())
    }
}
