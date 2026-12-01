package com.af.youtube.download

import android.app.Application
import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Unit tests for [MediaDownloadWorker] using WorkManager's test harness.
 *
 * Run as local JVM tests via Robolectric — no device required.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class MediaDownloadWorkerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        @Suppress("DEPRECATION")
        context = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
    }

    @Test
    fun `worker returns failure when job_id or video_url is missing`() = runBlocking {
        // Missing KEY_JOB_ID
        val noJobWorker = TestListenableWorkerBuilder<MediaDownloadWorker>(context)
            .setInputData(workDataOf(
                MediaDownloadWorker.KEY_VIDEO_URL to "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
            ))
            .build()
        assertEquals(
            "Worker must fail fast when job_id is absent",
            ListenableWorker.Result.failure(),
            noJobWorker.startWork().get()
        )

        // Missing KEY_VIDEO_URL
        val noUrlWorker = TestListenableWorkerBuilder<MediaDownloadWorker>(context)
            .setInputData(workDataOf(
                MediaDownloadWorker.KEY_JOB_ID to "dl_test_1"
            ))
            .build()
        assertEquals(
            "Worker must fail fast when video_url is absent",
            ListenableWorker.Result.failure(),
            noUrlWorker.startWork().get()
        )
    }

    @Test
    fun `worker returns failure cleanly when app container is unavailable`() = runBlocking {
        val worker = TestListenableWorkerBuilder<MediaDownloadWorker>(context)
            .setInputData(workDataOf(
                MediaDownloadWorker.KEY_JOB_ID to "dl_test_2",
                MediaDownloadWorker.KEY_VIDEO_URL to "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                MediaDownloadWorker.KEY_MEDIA_TYPE to "UNSUPPORTED_TYPE"
            ))
            .build()

        val result = worker.startWork().get()
        assertEquals(
            "Worker must return failure cleanly without crashing when ContainerProvider is absent",
            ListenableWorker.Result.failure(),
            result
        )
    }

    @Test
    fun `work request can be enqueued and cancelled without throwing`() {
        val wm = WorkManager.getInstance(context)
        val request: WorkRequest = OneTimeWorkRequestBuilder<MediaDownloadWorker>()
            .setInputData(workDataOf(
                MediaDownloadWorker.KEY_VIDEO_URL to "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                MediaDownloadWorker.KEY_MEDIA_TYPE to DownloadMediaType.VIDEO_MP4.name
            ))
            .build()

        wm.enqueue(request)
        wm.cancelWorkById(request.id)

        val info = wm.getWorkInfoById(request.id).get()
        // After cancellation the work must NOT have SUCCEEDED
        assertNotEquals(
            "Cancelled work should not be SUCCEEDED",
            androidx.work.WorkInfo.State.SUCCEEDED,
            info?.state
        )
    }
}
