package com.raju.aieditor

import android.content.ContentValues
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.raju.aieditor.edit.Transition
import com.raju.aieditor.edit.totalMs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Uses the real screen the way a person would: add, split, undo, delete, export. */
@RunWith(AndroidJUnit4::class)
class EditorUiTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun asset(name: String): Uri {
        val file = File(instrumentation.targetContext.cacheDir, "ui_$name")
        instrumentation.context.assets.open(name).use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        return Uri.fromFile(file)
    }

    /** Pictures of the screen, kept in the gallery so the workflow can collect them. */
    private fun screenshot(name: String) {
        rule.waitForIdle()
        Thread.sleep(2500)
        val full = instrumentation.uiAutomation.takeScreenshot() ?: return
        // A small JPEG is enough to review the layout.
        val scale = 480f / maxOf(full.width, full.height)
        val bitmap = Bitmap.createScaledBitmap(
            full, (full.width * scale).toInt(), (full.height * scale).toInt(), true
        )
        val resolver = instrumentation.targetContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$name.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/RajuShots")
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
        resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 60, it) }
    }

    @Test
    fun editAndExport() {
        val vm = ViewModelProvider(rule.activity)[EditorViewModel::class.java]
        rule.runOnUiThread {
            vm.addVideos(listOf(asset("clip_sound.mp4"), asset("clip_silent.mp4")))
        }
        rule.waitUntil(30_000) { vm.project.clips.size == 2 }
        screenshot("1-editor")

        rule.runOnUiThread { vm.positionMs = 1500 }
        rule.onNodeWithText("Split").performClick()
        rule.waitUntil(5_000) { vm.project.clips.size == 3 }

        rule.onNodeWithContentDescription("Undo").performClick()
        rule.waitUntil(5_000) { vm.project.clips.size == 2 }

        rule.onNodeWithText("Delete").performClick()
        rule.waitUntil(5_000) { vm.project.clips.size == 1 }
        rule.onNodeWithContentDescription("Undo").performClick()
        rule.waitUntil(5_000) { vm.project.clips.size == 2 }

        rule.onNodeWithText("Trim").performClick()
        screenshot("2-trim")
        rule.onNodeWithText("Cancel").performClick()

        // Text, typed in Hindi and English.
        rule.onNodeWithText("Text").performClick()
        rule.onNodeWithTag("words").performTextInput("नमस्ते Raju")
        rule.onNodeWithText("Add").performClick()
        rule.onNodeWithText("Large").performClick()
        rule.onNodeWithText("Pop").performClick()
        screenshot("3a-text")
        rule.onNodeWithText("Save text").performClick()
        rule.waitUntil(5_000) { vm.project.texts.size == 1 }

        rule.onNodeWithText("Transition").performClick()
        rule.onNodeWithText("Fade black").performClick()
        rule.waitUntil(5_000) {
            vm.project.clips.any { it.transition == Transition.FADE_BLACK }
        }
        screenshot("3b-transition")
        rule.onNodeWithText("Done").performClick()

        rule.runOnUiThread { vm.setMusic(asset("song_long.m4a")) }
        rule.waitUntil(10_000) { vm.project.music != null }
        rule.onNodeWithText("Music").performClick()
        screenshot("3c-music")
        rule.onNodeWithText("Done").performClick()

        // Playing the preview with text and music must not crash.
        rule.onNodeWithContentDescription("Play").performClick()
        Thread.sleep(1500)
        screenshot("3d-playing")
        // The screen is never idle while playing, so wait for playback to reach the end.
        rule.waitUntil(30_000) { vm.positionMs >= vm.project.clips.totalMs() }

        rule.onNodeWithText("Export").performClick()
        screenshot("3e-export-dialog")
        rule.onNodeWithText("Start export").performClick()
        rule.waitUntil(300_000) {
            vm.export is ExportState.Done || vm.export is ExportState.Failed
        }
        screenshot("4-export-done")
        val state = vm.export
        assertTrue("export state: $state", state is ExportState.Done)
        assertTrue("portrait size expected: $state", state.toString().contains("1080×1920"))
        val size = instrumentation.targetContext.contentResolver
            .openInputStream((state as ExportState.Done).uri)!!.use { it.readBytes().size }
        assertTrue("gallery file is empty", size > 1000)

        rule.onNodeWithText("Close").performClick()

        // The wide layout used on tablets and sideways phones.
        rule.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        Thread.sleep(2000)
        screenshot("6-landscape")
        rule.onNodeWithText("Right").assertIsDisplayed()
        rule.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        Thread.sleep(2000)
        rule.onNodeWithText("Features").performClick()
        screenshot("5-features")
    }
}
