package com.raju.aieditor

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.raju.aieditor.edit.CanvasRatio
import com.raju.aieditor.edit.Clip
import com.raju.aieditor.edit.Music
import com.raju.aieditor.edit.TextLayer
import com.raju.aieditor.edit.TEXT_TEMPLATES
import com.raju.aieditor.edit.TextFont
import com.raju.aieditor.edit.TextIn
import com.raju.aieditor.edit.TextLoop
import com.raju.aieditor.edit.TextOut
import com.raju.aieditor.edit.TextStyle
import com.raju.aieditor.edit.renderText
import com.raju.aieditor.edit.using
import com.raju.aieditor.edit.withStyle
import com.raju.aieditor.edit.Transition
import com.raju.aieditor.edit.Project
import com.raju.aieditor.edit.ProjectStore
import com.raju.aieditor.edit.VideoExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

/** Makes real videos with the device encoder and checks the finished files. */
@RunWith(AndroidJUnit4::class)
class ExportTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun asset(name: String): String {
        val file = File(context.cacheDir, name)
        instrumentation.context.assets.open(name).use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        return Uri.fromFile(file).toString()
    }

    private fun clip(id: Long, name: String, length: Long, start: Long, end: Long) =
        Clip(id, asset(name), name, length, start, end)

    private fun grey(id: Long, transition: Transition = Transition.NONE) =
        clip(id, "clip_grey.mp4", 2000, 0, 2000).copy(transition = transition)

    private fun frameAt(file: File, ms: Long): Bitmap {
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(file.path)
        val frame = retriever.getFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST)
        retriever.release()
        return frame!!
    }

    /** Brightness (0-255) of sample points in a horizontal band of the picture. */
    private fun band(frame: Bitmap, from: Float, to: Float): List<Int> {
        val values = mutableListOf<Int>()
        for (y in (frame.height * from).toInt() until (frame.height * to).toInt() step 4) {
            for (x in 0 until frame.width step 4) {
                val p = frame.getPixel(x, y)
                values += (Color.red(p) + Color.green(p) + Color.blue(p)) / 3
            }
        }
        return values
    }

    private fun brightness(file: File, ms: Long) = band(frameAt(file, ms), 0.4f, 0.6f).average()

    /** How many near-white points there are in a band; the grey video itself has none. */
    private fun white(frame: Bitmap, from: Float, to: Float) = band(frame, from, to).count { it > 225 }

    /** Average loudness of the file's sound, from a given time to the end. */
    private fun loudness(file: File, fromMs: Long = 0): Double {
        val extractor = MediaExtractor()
        extractor.setDataSource(file.path)
        val track = (0 until extractor.trackCount).first {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/")
        }
        val format = extractor.getTrackFormat(track)
        extractor.selectTrack(track)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var sum = 0.0
        var count = 0L
        while (true) {
            if (!inputDone) {
                val i = codec.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    val size = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(i, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val o = codec.dequeueOutputBuffer(info, 10_000)
            if (o >= 0) {
                if (info.size > 0 && info.presentationTimeUs >= fromMs * 1000) {
                    val buffer = codec.getOutputBuffer(o)!!
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    val samples = buffer.slice().order(ByteOrder.nativeOrder()).asShortBuffer()
                    while (samples.hasRemaining()) {
                        val v = samples.get().toDouble()
                        sum += v * v
                        count++
                    }
                }
                val finished = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                codec.releaseOutputBuffer(o, false)
                if (finished) break
            }
        }
        codec.stop()
        codec.release()
        extractor.release()
        return if (count == 0L) 0.0 else sqrt(sum / count)
    }

    private fun duration(file: File): Long {
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(file.path)
        val value = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
        retriever.release()
        return value
    }

    @Test
    fun transitionsAndTextAppearAtTheRightTime() {
        val project = Project(
            clips = listOf(grey(1, Transition.FADE_BLACK), grey(2, Transition.FADE_WHITE)),
            texts = listOf(
                still(1, "RAJU", 0, 1500, y = -0.65f),
                still(2, "नमस्ते", 2500, 3500, y = 0.65f),
            ),
        )
        val output = export(project)
        check(output, 1080, 1920, 4000)

        val normal = brightness(output, 1000)
        assertTrue("grey middle: $normal", normal in 90.0..170.0)
        assertTrue("black between clips", brightness(output, 2000) < 60)
        assertTrue("white flash at the end", brightness(output, 3950) > 200)

        val first = frameAt(output, 700)
        assertTrue("first text at the bottom", white(first, 0.7f, 0.95f) > 100)
        assertTrue("nothing at the top yet", white(first, 0.05f, 0.3f) < 10)
        val second = frameAt(output, 3000)
        assertTrue("second text at the top", white(second, 0.05f, 0.3f) > 100)
        assertTrue("first text has gone", white(second, 0.7f, 0.95f) < 10)
    }

    private fun still(id: Long, words: String, from: Long, to: Long, y: Float) = TextLayer(
        id, words, from, to, y = y, size = 0.11f, animIn = TextIn.NONE, animOut = TextOut.NONE
    )

    private val app get() = instrumentation.targetContext

    private fun ink(picture: Bitmap): Int {
        var count = 0
        for (y in 0 until picture.height) {
            for (x in 0 until picture.width) if (Color.alpha(picture.getPixel(x, y)) > 40) count++
        }
        return count
    }

    private fun allDifferent(names: List<String>, pictures: List<Bitmap>) {
        for (i in pictures.indices) {
            for (j in i + 1 until pictures.size) {
                assertFalse("${names[i]} looks like ${names[j]}", pictures[i].sameAs(pictures[j]))
            }
        }
    }

    @Test
    fun everyFontAndStyleDrawsDifferently() {
        val base = TextLayer(1, "नमस्ते", 0, 1000, size = 0.12f)
        allDifferent(
            TextFont.entries.map { it.name },
            TextFont.entries.map { renderText(app, base.copy(font = it), 720) }
        )
        val red = base.copy(effectColor = Color.RED)
        allDifferent(
            TextStyle.entries.map { it.name },
            TextStyle.entries.map { renderText(app, red.withStyle(it), 720) }
        )
    }

    @Test
    fun typingShowsLettersWithoutMovingThem() {
        val layer = TextLayer(1, "नमस्ते Raju", 0, 1000, size = 0.12f, style = TextStyle.PLAIN)
        val none = renderText(app, layer, 720, letters = 0)
        val some = renderText(app, layer, 720, letters = 2)
        val all = renderText(app, layer, 720)
        assertEquals(0, ink(none))
        assertTrue("two letters", ink(some) > 0 && ink(some) < ink(all) / 2)
        assertEquals(all.width, some.width)
        assertEquals(all.height, some.height)
        val turned = renderText(app, layer.copy(rotation = 90f), 720)
        assertTrue("turned text is tall", turned.height > turned.width)
    }

    /** Points of one colour inside a part of the picture, given as fractions. */
    private fun count(
        frame: Bitmap, left: Float, top: Float, right: Float, bottom: Float, match: (Int) -> Boolean,
    ): Int {
        var found = 0
        for (y in (frame.height * top).toInt() until (frame.height * bottom).toInt() step 3) {
            for (x in (frame.width * left).toInt() until (frame.width * right).toInt() step 3) {
                if (match(frame.getPixel(x, y))) found++
            }
        }
        return found
    }

    @Test
    fun styledTextIsExportedWhereItWasPut() {
        val boxed = TextLayer(
            1, "RAJU", 0, 2000, x = 0.4f, y = 0.5f, size = 0.08f, style = TextStyle.BOX,
            effectColor = Color.RED, animIn = TextIn.NONE, animOut = TextOut.NONE
        )
        val typed = TextLayer(
            2, "नमस्ते दोस्तों", 0, 2000, y = -0.5f, size = 0.1f, font = TextFont.KALAM,
            style = TextStyle.PLAIN, animIn = TextIn.TYPEWRITER, animOut = TextOut.NONE
        )
        val output = export(Project(clips = listOf(grey(1)), texts = listOf(boxed, typed)))
        check(output, 1080, 1920, 2000)
        val frame = frameAt(output, 1500)
        val red = { p: Int -> Color.red(p) > 180 && Color.green(p) < 90 && Color.blue(p) < 90 }
        val bright = { p: Int -> Color.red(p) > 220 && Color.green(p) > 220 && Color.blue(p) > 220 }
        assertTrue("red box top right", count(frame, 0.55f, 0.2f, 0.85f, 0.3f, red) > 200)
        assertEquals("no box on the left", 0, count(frame, 0f, 0.2f, 0.4f, 0.3f, red))
        val late = count(frame, 0f, 0.65f, 1f, 0.85f, bright)
        val early = count(frameAt(output, 100), 0f, 0.65f, 1f, 0.85f, bright)
        assertTrue("typed later: $early then $late", late > 100 && early < late * 2 / 3)
    }

    @Test
    fun movingTextExports() {
        val texts = listOf(
            TextLayer(
                1, "Spin", 0, 2000, y = 0f, size = 0.15f, style = TextStyle.NEON,
                effectColor = Color.MAGENTA, animIn = TextIn.SPIN, animOut = TextOut.GROW,
                loop = TextLoop.SWING
            ),
            TextLayer(
                2, "उछलो", 0, 2000, y = -0.6f, size = 0.12f, rotation = -20f,
                animIn = TextIn.BOUNCE, animOut = TextOut.SHRINK, loop = TextLoop.SHAKE
            ),
        )
        val output = export(Project(clips = listOf(grey(1)), texts = texts))
        check(output, 1080, 1920, 2000)
        val bright = { p: Int -> Color.red(p) > 220 && Color.green(p) > 220 && Color.blue(p) > 220 }
        assertTrue(count(frameAt(output, 1000), 0f, 0.4f, 1f, 0.6f, bright) > 100)
    }

    @Test
    fun textFromTheLastVersionKeepsItsLook() {
        val folder = File(context.cacheDir, "old_text").apply { mkdirs() }
        File(folder, "project.json").writeText(
            """{"ratio":"PORTRAIT","fill":false,"clips":[],"texts":[{"id":1,"text":"hi",""" +
                """"start":0,"end":900,"position":"TOP","size":"LARGE","color":-16777216,""" +
                """"animation":"NONE"}]}"""
        )
        val text = ProjectStore(folder).load().texts.single()
        assertEquals(0.65f, text.y, 0f)
        assertEquals(0.11f, text.size, 0f)
        assertEquals(TextStyle.OUTLINE, text.style)
        assertEquals(Color.WHITE, text.effectColor)
        assertEquals(TextIn.NONE, text.animIn)
        assertEquals(TextOut.NONE, text.animOut)
    }

    /** One picture with every ready-made look, font and style, to check them by eye. */
    @Test
    fun pictureOfAllTextLooks() {
        val words = TextLayer(1, "नमस्ते Raju", 0, 1000, size = 0.11f)
        val looks = TEXT_TEMPLATES.map { "T: ${it.label}" to words.using(it) } +
            TextFont.entries.map { "F: ${it.label}" to words.copy(font = it) } +
            TextStyle.entries.map {
                "S: ${it.label}" to words.copy(effectColor = Color.RED).withStyle(it)
            }
        val cell = 360
        val row = 96
        val sheet = Bitmap.createBitmap(
            cell * 2, row * ((looks.size + 1) / 2), Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.rgb(96, 96, 112))
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.LTGRAY
            textSize = 16f
        }
        looks.forEachIndexed { index, (name, layer) ->
            val left = (index % 2) * cell
            val top = (index / 2) * row
            val picture = renderText(app, layer, cell)
            canvas.drawBitmap(
                picture, left + (cell - picture.width) / 2f, top + (row - picture.height) / 2f, null
            )
            canvas.drawText(name, left + 6f, top + 18f, label)
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "7-looks.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/RajuShots")
        }
        val uri = app.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        )!!
        app.contentResolver.openOutputStream(uri)!!.use {
            sheet.compress(Bitmap.CompressFormat.JPEG, 75, it)
        }
    }

    @Test
    fun zoomAndSlideExport() {
        val project = Project(
            clips = listOf(grey(1, Transition.SLIDE), grey(2, Transition.ZOOM)),
        )
        val output = export(project)
        check(output, 1080, 1920, 4000)
        // While sliding out, part of the screen is uncovered and therefore black.
        val sliding = band(frameAt(output, 1900), 0.4f, 0.6f)
        assertTrue("slide leaves black", sliding.count { it < 40 } > sliding.size / 3)
        assertTrue("picture back after sliding in", brightness(output, 3000) in 90.0..170.0)
    }

    @Test
    fun shortSongRepeatsWhenVideoSoundIsOff() {
        val project = Project(
            clips = listOf(grey(1), grey(2)),
            videoVolume = 0f,
            music = Music(asset("song_short.m4a"), "short", 1000, volume = 1f),
        )
        val output = export(project)
        check(output, 1080, 1920, 4000)
        val late = loudness(output, fromMs = 3000)
        assertTrue("song still playing near the end: $late", late > 500)
    }

    @Test
    fun longSongIsCutToTheVideo() {
        val project = Project(
            clips = listOf(grey(1)),
            music = Music(asset("song_long.m4a"), "long", 6000, startMs = 1000, volume = 0.5f),
        )
        val output = export(project)
        assertTrue("duration ${duration(output)}", duration(output) in 1700L..2400L)
        assertTrue(loudness(output) > 300)
    }

    @Test
    fun mutedVideoWithoutMusicIsSilent() {
        val output = export(Project(clips = listOf(grey(1)), videoVolume = 0f))
        val level = loudness(output)
        assertTrue("should be silent: $level", level < 50)
    }

    @Test
    fun projectFromTheOldVersionStillOpens() {
        val folder = File(context.cacheDir, "old").apply { mkdirs() }
        File(folder, "project.json").writeText(
            """{"ratio":"SQUARE","fill":false,"clips":[{"id":1,"uri":"content://x",""" +
                """"name":"n","source":5000,"start":0,"end":5000}]}"""
        )
        val loaded = ProjectStore(folder).load()
        assertEquals(1, loaded.clips.size)
        assertEquals(CanvasRatio.SQUARE, loaded.ratio)
        assertEquals(1f, loaded.videoVolume, 0f)
        assertNull(loaded.music)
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
            clips = listOf(Clip(7, "content://x", "name", 5000, 100, 900, Transition.SLIDE)),
            ratio = CanvasRatio.FEED,
            fill = true,
            texts = listOf(
                TextLayer(
                    2, "नमस्ते", 0, 500, x = -0.25f, y = 0.5f, size = 0.2f, rotation = 15f,
                    font = TextFont.MODAK, style = TextStyle.GRADIENT, color = -256,
                    effectColor = -65536, animIn = TextIn.SPIN, animOut = TextOut.DROP,
                    loop = TextLoop.BLINK
                )
            ),
            music = Music("content://song", "song", 9000, 250, 0.5f),
            videoVolume = 0.25f,
        )
        ProjectStore(folder).save(project)
        assertEquals(project, ProjectStore(folder).load())
    }
}
