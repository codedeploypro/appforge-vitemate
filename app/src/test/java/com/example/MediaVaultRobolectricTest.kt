package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DownloadItemEntity
import com.example.data.local.MediaVaultDatabase
import com.example.data.model.DownloadStatus
import com.example.data.model.MediaType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaVaultRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `navigates across all primary screens and opens direct link sheet`() {
        composeRule.waitForIdle()

        // Browser home screen elements
        composeRule.onNodeWithTag("browser_url_field").assertIsDisplayed()
        composeRule.onNodeWithTag("ad_block_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("home_paste_link_button").assertIsDisplayed()

        // Open direct URL modal sheet
        composeRule.onNodeWithTag("home_paste_link_button").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("direct_url_input"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("direct_url_input").assertIsDisplayed()
        composeRule.onNodeWithTag("type_video_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("type_audio_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("close_paste_sheet_button").performClick()
        composeRule.waitForIdle()

        // Switch through Queue, Library, and Settings tabs
        composeRule.onNodeWithTag("nav_queue").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("queue_add_url_button").assertIsDisplayed()
        composeRule.onNodeWithTag("fast_engine_switch").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_library").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("filter_all_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_video_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_audio_chip").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").performScrollToIndex(2)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_fast_mode_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToIndex(3)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_adblock_switch").assertIsDisplayed()
    }

    @Test
    fun `room database persists video and audio downloads`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MediaVaultDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val dao = db.downloadDao()
        val videoId = dao.insert(
            DownloadItemEntity(
                title = "Sample Clip",
                fileName = "sample_clip.mp4",
                sourceUrl = "https://example.com/sample_clip.mp4",
                mimeType = "video/mp4",
                mediaType = MediaType.VIDEO.name,
                formatExtension = "mp4",
                totalBytes = 10_000L,
                downloadedBytes = 10_000L,
                status = DownloadStatus.COMPLETED.name
            )
        )
        val audioId = dao.insert(
            DownloadItemEntity(
                title = "Podcast Episode",
                fileName = "podcast.mp3",
                sourceUrl = "https://example.com/podcast.mp3",
                mimeType = "audio/mpeg",
                mediaType = MediaType.AUDIO.name,
                formatExtension = "mp3",
                totalBytes = 5_000L,
                downloadedBytes = 2_500L,
                status = DownloadStatus.PAUSED.name
            )
        )

        val completed = dao.observeCompleted().first()
        val queued = dao.observeQueue().first()

        assertEquals(1, completed.size)
        assertEquals(videoId, completed.first().id)
        assertEquals(1, queued.size)
        assertEquals(audioId, queued.first().id)

        db.close()
    }
}
