package com.af.youtube

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.af.youtube.download.db.DownloadDatabase
import com.af.youtube.download.db.DownloadEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Integration test for Room database download persistence.
 * Tests CRUD operations, Flow reactivity, and transaction atomicity.
 */
@RunWith(AndroidJUnit4::class)
class DownloadDatabaseTest {

    private lateinit var database: DownloadDatabase
    private lateinit var downloadDao: com.af.youtube.download.db.DownloadDao

    @Before
    fun setup() {
        // Use in-memory database for testing
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            DownloadDatabase::class.java
        ).build()
        
        downloadDao = database.downloadDao()
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun testInsertAndRetrieveDownload() = runBlocking {
        val entity = DownloadEntity(
            id = "test_123",
            videoUrl = "https://www.youtube.com/watch?v=test",
            title = "Test Video",
            author = "Test Author",
            mediaType = "VIDEO_MP4",
            qualityLabel = "1080p",
            targetHeight = 1080,
            audioKbps = 0,
            status = "QUEUED",
            progressPercent = 0,
            statusDetail = "Queued"
        )

        downloadDao.upsertDownload(entity)

        val retrieved = downloadDao.getDownloadById("test_123")
        assertNotNull("Download should be retrieved", retrieved)
        assertEquals("Title should match", "Test Video", retrieved?.title)
        assertEquals("Status should match", "QUEUED", retrieved?.status)
    }

    @Test
    fun testUpdateDownloadProgress() = runBlocking {
        val entity = DownloadEntity(
            id = "test_456",
            videoUrl = "https://www.youtube.com/watch?v=test456",
            title = "Test Video 2",
            author = "Test Author",
            mediaType = "VIDEO_MP4",
            qualityLabel = "720p",
            targetHeight = 720,
            audioKbps = 0,
            status = "QUEUED",
            progressPercent = 0,
            statusDetail = "Queued"
        )

        downloadDao.upsertDownload(entity)

        // Update progress
        downloadDao.updateProgress(
            id = "test_456",
            status = "DOWNLOADING",
            progressPercent = 50,
            etaSeconds = 120,
            statusDetail = "Downloading... 50%"
        )

        val updated = downloadDao.getDownloadById("test_456")
        assertEquals("Status should be updated", "DOWNLOADING", updated?.status)
        assertEquals("Progress should be 50", 50, updated?.progressPercent)
        assertEquals("ETA should be 120", 120L, updated?.etaSeconds)
    }

    @Test
    fun testMarkDownloadCompleted() = runBlocking {
        val entity = DownloadEntity(
            id = "test_789",
            videoUrl = "https://www.youtube.com/watch?v=test789",
            title = "Test Video 3",
            author = "Test Author",
            mediaType = "AUDIO_MP3",
            qualityLabel = "320kbps",
            targetHeight = 0,
            audioKbps = 320,
            status = "DOWNLOADING",
            progressPercent = 80,
            statusDetail = "Downloading..."
        )

        downloadDao.upsertDownload(entity)

        // Mark completed
        downloadDao.markCompleted(
            id = "test_789",
            statusDetail = "Saved to Music",
            outputUriString = "content://media/audio/12345",
            fileName = "test_video_3.mp3",
            displayLocation = "Music",
            fileSizeBytes = 5242880
        )

        val completed = downloadDao.getDownloadById("test_789")
        assertEquals("Status should be COMPLETED", "COMPLETED", completed?.status)
        assertEquals("Progress should be 100", 100, completed?.progressPercent)
        assertEquals("File name should be set", "test_video_3.mp3", completed?.fileName)
        assertEquals("File size should be set", 5242880L, completed?.fileSizeBytes)
    }

    @Test
    fun testMarkDownloadFailed() = runBlocking {
        val entity = DownloadEntity(
            id = "test_fail",
            videoUrl = "https://www.youtube.com/watch?v=fail",
            title = "Failing Video",
            author = "Test Author",
            mediaType = "VIDEO_MP4",
            qualityLabel = "1080p",
            targetHeight = 1080,
            audioKbps = 0,
            status = "DOWNLOADING",
            progressPercent = 30,
            statusDetail = "Downloading..."
        )

        downloadDao.upsertDownload(entity)

        // Mark failed
        downloadDao.markFailed("test_fail", "Network error")

        val failed = downloadDao.getDownloadById("test_fail")
        assertEquals("Status should be FAILED", "FAILED", failed?.status)
        assertEquals("Error message should be set", "Network error", failed?.errorMessage)
    }

    @Test
    fun testDeleteDownload() = runBlocking {
        val entity = DownloadEntity(
            id = "test_delete",
            videoUrl = "https://www.youtube.com/watch?v=delete",
            title = "To Be Deleted",
            author = "Test Author",
            mediaType = "VIDEO_MP4",
            qualityLabel = "480p",
            targetHeight = 480,
            audioKbps = 0,
            status = "COMPLETED",
            progressPercent = 100,
            statusDetail = "Completed"
        )

        downloadDao.upsertDownload(entity)

        val beforeDelete = downloadDao.getDownloadById("test_delete")
        assertNotNull("Download should exist before deletion", beforeDelete)

        downloadDao.deleteDownload("test_delete")

        val afterDelete = downloadDao.getDownloadById("test_delete")
        assertNull("Download should not exist after deletion", afterDelete)
    }

    @Test
    fun testDeleteCompletedDownloads() = runBlocking {
        // Insert multiple downloads with different statuses
        val downloads = listOf(
            DownloadEntity(
                id = "completed_1",
                videoUrl = "https://www.youtube.com/watch?v=c1",
                title = "Completed 1",
                author = "Author",
                mediaType = "VIDEO_MP4",
                qualityLabel = "720p",
                targetHeight = 720,
                audioKbps = 0,
                status = "COMPLETED",
                progressPercent = 100,
                statusDetail = "Done"
            ),
            DownloadEntity(
                id = "downloading_1",
                videoUrl = "https://www.youtube.com/watch?v=d1",
                title = "Downloading 1",
                author = "Author",
                mediaType = "VIDEO_MP4",
                qualityLabel = "720p",
                targetHeight = 720,
                audioKbps = 0,
                status = "DOWNLOADING",
                progressPercent = 50,
                statusDetail = "In progress"
            ),
            DownloadEntity(
                id = "failed_1",
                videoUrl = "https://www.youtube.com/watch?v=f1",
                title = "Failed 1",
                author = "Author",
                mediaType = "VIDEO_MP4",
                qualityLabel = "720p",
                targetHeight = 720,
                audioKbps = 0,
                status = "FAILED",
                progressPercent = 0,
                statusDetail = "Error"
            )
        )

        downloadDao.upsertDownloads(downloads)

        val beforeClean = downloadDao.getAllDownloads()
        assertEquals("Should have 3 downloads", 3, beforeClean.size)

        downloadDao.deleteCompletedDownloads()

        val afterClean = downloadDao.getAllDownloads()
        assertEquals("Should have 1 download (active)", 1, afterClean.size)
        assertEquals("Remaining download should be active", "DOWNLOADING", afterClean[0].status)
    }

    @Test
    fun testObserveDownloadsFlow() = runBlocking {
        // Test Flow reactivity
        val entity = DownloadEntity(
            id = "flow_test",
            videoUrl = "https://www.youtube.com/watch?v=flow",
            title = "Flow Test",
            author = "Author",
            mediaType = "VIDEO_MP4",
            qualityLabel = "1080p",
            targetHeight = 1080,
            audioKbps = 0,
            status = "QUEUED",
            progressPercent = 0,
            statusDetail = "Queued"
        )

        downloadDao.upsertDownload(entity)

        // Collect first emission
        val downloads = downloadDao.observeAllDownloads().first()
        assertEquals("Flow should emit 1 download", 1, downloads.size)
        assertEquals("Download ID should match", "flow_test", downloads[0].id)
    }

    @Test
    fun testTrimToLimit() = runBlocking {
        // Insert 10 downloads
        val downloads = (1..10).map { i ->
            DownloadEntity(
                id = "trim_$i",
                videoUrl = "https://www.youtube.com/watch?v=trim$i",
                title = "Trim Test $i",
                author = "Author",
                mediaType = "VIDEO_MP4",
                qualityLabel = "720p",
                targetHeight = 720,
                audioKbps = 0,
                status = "COMPLETED",
                progressPercent = 100,
                statusDetail = "Done",
                createdAtMs = System.currentTimeMillis() + i * 1000 // Different timestamps
            )
        }

        downloadDao.upsertDownloads(downloads)

        val beforeTrim = downloadDao.getAllDownloads()
        assertEquals("Should have 10 downloads", 10, beforeTrim.size)

        // Trim to 5 most recent
        downloadDao.trimToLimit(5)

        val afterTrim = downloadDao.getAllDownloads()
        assertEquals("Should have 5 downloads after trim", 5, afterTrim.size)
    }

    @Test
    fun testMarkActiveDownloadsCancelledIncludesFetchingAndProcessing() = runBlocking {
        val rows = listOf(
            DownloadEntity("q1", "https://m.youtube.com/watch?v=q1", "Q", "A", "VIDEO_MP4", "720p", 720, 0, "QUEUED", 0, statusDetail = "Queued"),
            DownloadEntity("f1", "https://m.youtube.com/watch?v=f1", "F", "A", "VIDEO_MP4", "720p", 720, 0, "FETCHING", 5, statusDetail = "Fetching"),
            DownloadEntity("d1", "https://m.youtube.com/watch?v=d1", "D", "A", "VIDEO_MP4", "720p", 720, 0, "DOWNLOADING", 45, statusDetail = "Downloading"),
            DownloadEntity("p1", "https://m.youtube.com/watch?v=p1", "P", "A", "VIDEO_MP4", "720p", 720, 0, "PROCESSING", 100, statusDetail = "Muxing"),
            DownloadEntity("c1", "https://m.youtube.com/watch?v=c1", "C", "A", "VIDEO_MP4", "720p", 720, 0, "COMPLETED", 100, statusDetail = "Done")
        )
        downloadDao.upsertDownloads(rows)
        downloadDao.markActiveDownloadsCancelled()

        assertEquals("CANCELLED", downloadDao.getDownloadById("q1")?.status)
        assertEquals("CANCELLED", downloadDao.getDownloadById("f1")?.status)
        assertEquals("CANCELLED", downloadDao.getDownloadById("d1")?.status)
        assertEquals("CANCELLED", downloadDao.getDownloadById("p1")?.status)
        assertEquals("COMPLETED", downloadDao.getDownloadById("c1")?.status)

        // Late progress update must not overwrite completed row
        downloadDao.updateProgress("c1", "PROCESSING", 99, 1L, "Stale update")
        assertEquals("COMPLETED", downloadDao.getDownloadById("c1")?.status)
    }
}
