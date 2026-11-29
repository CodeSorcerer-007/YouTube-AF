package com.af.youtube.download

import com.yausername.youtubedl_android.mapper.VideoFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadFormatSelectorTest {

    private fun makeFormat(
        id: String,
        height: Int = 0,
        width: Int = 0,
        fps: Int = 30,
        vcodec: String = "none",
        acodec: String = "none",
        ext: String = "mp4",
        fileSize: Long = 0L,
        tbr: Int = 0,
        abr: Int = 0
    ): VideoFormat {
        val fmt = VideoFormat()
        setField(fmt, "formatId", id)
        setField(fmt, "height", height)
        setField(fmt, "width", width)
        setField(fmt, "fps", fps)
        setField(fmt, "vcodec", vcodec)
        setField(fmt, "acodec", acodec)
        setField(fmt, "ext", ext)
        setField(fmt, "fileSize", fileSize)
        setField(fmt, "tbr", tbr)
        setField(fmt, "abr", abr)
        return fmt
    }

    private fun setField(target: Any, fieldName: String, value: Any?) {
        val field = VideoFormat::class.java.getDeclaredField(fieldName)
        field.isAccessible = true
        field.set(target, value)
    }

    @Test
    fun normalizeAndValidateUrls_stripsTrackingAndRejectsUntrusted() {
        val cleaned = DownloadFormatSelector.normalizeYouTubeDownloadUrl(
            "http://youtu.be/aqz-KE-bpKQ?si=secret123&pp=tracking&t=12s"
        )
        assertEquals("https://youtu.be/aqz-KE-bpKQ?t=12s", cleaned)
        assertTrue(DownloadFormatSelector.isDownloadableYouTubePage(cleaned))
        assertTrue(DownloadFormatSelector.isDownloadableYouTubePage("https://m.youtube.com/shorts/abc123"))
        assertFalse(DownloadFormatSelector.isDownloadableYouTubePage("https://m.youtube.com/"))
        assertFalse(DownloadFormatSelector.isDownloadableYouTubePage("https://m.youtube.com/results?search_query=test"))
        assertNull(DownloadFormatSelector.normalizeYouTubeDownloadUrl("https://evil.example/watch?v=123"))
    }

    @Test
    fun resolveVideoOptions_groupsDescendingExcludesStoryboardAndEstimatesMergedSize() {
        val formats = listOf(
            makeFormat("sb0", height = 180, vcodec = "images", ext = "mhtml", fileSize = 500_000L),
            makeFormat("140", height = 0, vcodec = "none", acodec = "mp4a.40.2", ext = "m4a", fileSize = 5_000_000L, abr = 128),
            makeFormat("18", height = 360, vcodec = "avc1.42001E", acodec = "mp4a.40.2", ext = "mp4", fileSize = 15_000_000L),
            makeFormat("137", height = 1080, fps = 60, vcodec = "avc1.64002a", acodec = "none", ext = "mp4", fileSize = 50_000_000L),
            makeFormat("248", height = 1080, fps = 60, vcodec = "vp9", acodec = "none", ext = "webm", fileSize = 42_000_000L),
            makeFormat("315", height = 2160, fps = 60, vcodec = "vp9", acodec = "none", ext = "webm", fileSize = 200_000_000L)
        )

        val resolved = DownloadFormatSelector.resolveVideoOptions(formats, durationSeconds = 120)
        assertEquals(listOf(2160, 1080, 360), resolved.map { it.height })

        val fourK = resolved[0]
        assertEquals("2160p · 4K", fourK.label)
        assertEquals(60, fourK.fps)
        assertEquals(205_000_000L, fourK.estimatedBytes)

        val fullHd = resolved[1]
        assertEquals("MP4 · H.264", fullHd.codecLabel)
        assertEquals(55_000_000L, fullHd.estimatedBytes)

        // Muxed progressive stream should not double-add audio size
        assertEquals(15_000_000L, resolved[2].estimatedBytes)
    }

    @Test
    fun formatSelectorsAndHelpers_produceCleanCrossApiValues() {
        val sel1080 = DownloadFormatSelector.buildVideoFormatSelector(1080)
        assertTrue(sel1080.contains("vcodec^=avc1"))
        assertTrue(sel1080.endsWith("/best"))

        val sel4k = DownloadFormatSelector.buildVideoFormatSelector(2160)
        assertTrue(sel4k.contains("height=2160"))
        assertTrue(sel4k.contains("bestaudio[acodec^=mp4a]"))

        val autoSelector = DownloadFormatSelector.buildBestMaxQualitySelector()
        assertTrue(autoSelector.contains("height<=1080"))
        assertTrue(autoSelector.contains("vcodec^=avc1"))
        assertTrue(autoSelector.endsWith("/best"))

        assertEquals(4, VideoQualityPreset.entries.size)
        assertEquals(1080, VideoQualityPreset.FULL_HD_1080.height)
        assertEquals(720, VideoQualityPreset.HD_720.height)
        assertEquals(480, VideoQualityPreset.SD_480.height)
        assertEquals(360, VideoQualityPreset.COMPACT_360.height)

        assertEquals(
            "Big Buck Bunny 4K",
            DownloadFormatSelector.sanitizeFileName("  Big: Buck/Bunny? *4K*  ")
        )
        assertEquals("AF_YouTube_Media", DownloadFormatSelector.sanitizeFileName("///..."))
        assertEquals("1.5 MB", DownloadFormatSelector.formatByteSize(1_572_864L))
        assertEquals("1:05:09", DownloadFormatSelector.formatDuration(3909))

        val portraitFormats = listOf(
            makeFormat("140", height = 0, vcodec = "none", acodec = "mp4a.40.2", ext = "m4a", fileSize = 1_000_000L),
            makeFormat("616", width = 1080, height = 1920, fps = 60, vcodec = "avc1.64002a", ext = "mp4", fileSize = 12_000_000L)
        )
        val portrait = DownloadFormatSelector.resolveVideoOptions(portraitFormats, 30).single()
        assertTrue(portrait.isVertical)
        assertEquals(1080, portrait.displayResolution)
        assertEquals(1920, portrait.height)
        assertEquals("1080p · Full HD · Portrait", portrait.label)
        assertEquals("MP4 · H.264", portrait.codecLabel)
    }
}
