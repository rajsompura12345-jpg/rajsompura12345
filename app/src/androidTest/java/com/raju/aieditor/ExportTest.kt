package com.raju.aieditor

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.raju.aieditor.edit.CanvasRatio
import com.raju.aieditor.edit.Clip
import com.raju.aieditor.edit.Project
import com.raju.aieditor.edit.ProjectStore
import com.raju.aieditor.edit.VideoExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Makes real videos with the device encoder and checks the finished files. */
@RunWith(AndroidJUnit4::class)
class ExportTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun clip(id: Long, asset: String, length: Long, start: Long, end: Long): Clip {
        val file = File(context.cacheDir, asset)
        instrumentation.context.assets.open(asset).use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        return Clip(id, Uri.fromFile(file).toString(), asset, length, start, end)
    }

    private fun export(project: Project): File {
        val output = File(context.cacheDir, "test-out.mp4").apply { delete() }
        val latch = CountDownLatch(1)
        var failure: String? = null
        instrumentation.runOnMainSync {
            VideoExporter(context).start(
                project, 1080, output,
                onDone = { _, _ -> latch.countDown() },
                onError = { failure = it; latch.countDown() },
            )
        }
        assertTrue("export timed out", latch.await(5, TimeUnit.MINUTES))
        assertNull(failure)
        return output
    }

    private fun check(file: File, width: Int, height: Int, durationMs: Long) {
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(file.path)
        fun number(key: Int) = retriever.extractMetadata(key)?.toLong() ?: 0L
        var w = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
        var h = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
        if (number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0L) {
            w = h.also { h = w }
        }
        val duration = number(MediaMetadataRetriever.METADATA_KEY_DURATION)
        val audio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
        retriever.release()
        assertEquals("width", width, w)
        assertEquals("height", height, h)
        assertTrue("duration was $duration", duration in (durationMs - 300)..(durationMs + 300))
        assertEquals("audio", "yes", audio)
    }

    @Test
    fun trimmedClipThenSilentClipInPortrait() {
        val project = Project(
            clips = listOf(
                clip(1, "clip_sound.mp4", 3000, 500, 2500),
                clip(2, "clip_silent.mp4", 2000, 0, 2000),
            ),
            ratio = CanvasRatio.PORTRAIT,
        )
        check(export(project), 1080, 1920, 4000)
    }

    @Test
    fun silentClipFirstInCroppedSquare() {
        val project = Project(
            clips = listOf(
                clip(1, "clip_silent.mp4", 2000, 0, 1000),
                clip(2, "clip_sound.mp4", 3000, 0, 1500),
            ),
            ratio = CanvasRatio.SQUARE,
            fill = true,
        )
        check(export(project), 1080, 1080, 2500)
    }

    @Test
    fun projectSurvivesSaveAndLoad() {
        val folder = File(context.cacheDir, "store").apply { mkdirs() }
        val project = Project(
            clips = listOf(Clip(7, "content://x", "name", 5000, 100, 900)),
            ratio = CanvasRatio.FEED,
            fill = true,
        )
        ProjectStore(folder).save(project)
        assertEquals(project, ProjectStore(folder).load())
    }
}
