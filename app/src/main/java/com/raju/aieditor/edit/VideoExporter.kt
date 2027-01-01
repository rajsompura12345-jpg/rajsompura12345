package com.raju.aieditor.edit

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaCodecList
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.TextureOverlay
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import java.io.File
import kotlin.math.ceil
import kotlin.math.roundToInt

const val GALLERY_FOLDER = "Movies/RajuAIEditor"

/** Joins the clips into one new MP4 using the phone's own video encoder. Call on the main thread. */
class VideoExporter(private val context: Context) {
    private var transformer: Transformer? = null

    fun start(
        project: Project,
        shortSide: Int,
        output: File,
        onDone: (width: Int, height: Int) -> Unit,
        onError: (String) -> Unit,
    ) {
        val (width, height) = project.ratio.outputSize(shortSide)
        val layout = if (project.fill) {
            Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
        } else {
            Presentation.LAYOUT_SCALE_TO_FIT
        }
        val music = project.music?.takeIf { it.volume > 0f }
        // Sound only needs processing when its loudness changes or it is mixed with music.
        val changeSound = music != null || project.videoVolume < 1f
        val items = project.clips.mapIndexed { index, clip ->
            val clipStart = project.clips.startOf(index)
            val clock = ClipClock()
            val video = mutableListOf<Effect>(
                Presentation.createForWidthAndHeight(width, height, layout)
            )
            val incoming = project.clips.getOrNull(index - 1)?.transition ?: Transition.NONE
            if (incoming != Transition.NONE || clip.transition != Transition.NONE) {
                video += transitionEffects(clip, incoming, clock)
            }
            val visible = project.texts.filter {
                it.startMs < clipStart + clip.durationMs && it.endMs > clipStart
            }
            if (visible.isNotEmpty()) {
                val overlays: List<TextureOverlay> = visible.map {
                    TimedText(context, it, width, clipStart, clock)
                }
                // One effect can only hold a limited number of overlays.
                overlays.chunked(8).forEach { group ->
                    video += OverlayEffect(ImmutableList.copyOf(group))
                }
            }
            val audio = if (changeSound) audioProcessors(project.videoVolume) else emptyList()
            EditedMediaItem.Builder(clip.toMediaItem())
                .setEffects(Effects(audio, video))
                .build()
        }
        val videoSequence = EditedMediaItemSequence(items)
        val builder = if (music == null) {
            Composition.Builder(videoSequence)
        } else {
            Composition.Builder(videoSequence, musicSequence(music))
        }
        val composition = builder
            // Keeps sound working when some clips have audio and others do not.
            .experimentalSetForceAudioTrack(true)
            // HDR phone footage is converted to normal colour so all clips match.
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .build()

        val next = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    transformer = null
                    onDone(exportResult.width, exportResult.height)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException,
                ) {
                    transformer = null
                    onError("${exportException.errorCodeName}: ${exportException.message}")
                }
            })
            .build()
        transformer = next
        next.start(composition, output.absolutePath)
    }

    /** 0..100, or null while the encoder has not reported progress yet. */
    fun progress(): Int? {
        val holder = ProgressHolder()
        val state = transformer?.getProgress(holder) ?: return null
        return if (state == Transformer.PROGRESS_STATE_AVAILABLE) holder.progress else null
    }

    fun cancel() {
        transformer?.cancel()
        transformer = null
    }
}

private const val SAMPLE_RATE = 44_100

/** Converts to one common stereo format and applies the loudness. */
private fun audioProcessors(volume: Float): List<AudioProcessor> {
    val resample = SonicAudioProcessor().apply { setOutputSampleRateHz(SAMPLE_RATE) }
    val mix = ChannelMixingAudioProcessor()
    for (channels in 1..2) {
        mix.putChannelMixingMatrix(ChannelMixingMatrix.create(channels, 2).scaleBy(volume))
    }
    return listOf(resample, mix)
}

/** The song, repeated or cut so that it ends with the video. */
private fun musicSequence(music: Music): EditedMediaItemSequence {
    val song = MediaItem.Builder()
        .setUri(Uri.parse(music.uri))
        .setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder().setStartPositionMs(music.startMs).build()
        )
        .build()
    val item = EditedMediaItem.Builder(song)
        .setRemoveVideo(true)
        .setEffects(Effects(audioProcessors(music.volume), emptyList()))
        .build()
    return EditedMediaItemSequence(listOf(item), /* isLooping= */ true)
}

/** Time since the first frame of one clip. */
private class ClipClock {
    private var firstUs = Long.MIN_VALUE

    fun ms(timeUs: Long): Long {
        if (firstUs == Long.MIN_VALUE || timeUs < firstUs) firstUs = timeUs
        return (timeUs - firstUs) / 1000
    }
}

private fun transitionEffects(clip: Clip, incoming: Transition, clock: ClipClock): List<Effect> {
    fun look(timeUs: Long) = lookAt(clock.ms(timeUs), clip.durationMs, incoming, clip.transition)
    val movement = MatrixTransformation { timeUs ->
        val now = look(timeUs)
        Matrix().apply {
            postScale(now.scale, now.scale)
            postTranslate(now.shiftX, 0f)
        }
    }
    val colour = RgbMatrix { timeUs, _ ->
        val now = look(timeUs)
        val keep = (1f - now.black) * (1f - now.white)
        // 4x4 colour matrix in column order; the last column adds white.
        floatArrayOf(
            keep, 0f, 0f, 0f,
            0f, keep, 0f, 0f,
            0f, 0f, keep, 0f,
            now.white, now.white, now.white, 1f,
        )
    }
    return listOf(movement, colour)
}

private class TimedText(
    private val context: Context,
    private val layer: TextLayer,
    private val videoWidth: Int,
    private val clipStartMs: Long,
    private val clock: ClipClock,
) : BitmapOverlay() {
    private val letters = letterEnds(layer.text).size
    private var picture: Bitmap? = null
    private var drawn: Pair<Int, Int>? = null

    private fun look(timeUs: Long) = textLook(layer, clipStartMs + clock.ms(timeUs))

    /** Drawn again only when typing or turning has changed the picture. */
    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val now = look(presentationTimeUs)
        val wanted = ceil(now.typed * letters).toInt() to now.rotation.roundToInt()
        picture?.let { if (drawn == wanted) return it }
        return renderText(context, layer, videoWidth, wanted.first, wanted.second.toFloat()).also {
            picture = it
            drawn = wanted
        }
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        val now = look(presentationTimeUs)
        return OverlaySettings.Builder()
            .setAlphaScale(now.alpha)
            .setScale(now.scale, now.scale)
            .setBackgroundFrameAnchor(now.x, now.y)
            .build()
    }
}

/** Copies the finished file into the phone's gallery and returns its address. */
fun saveToGallery(context: Context, file: File, name: String): Uri {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, name)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, GALLERY_FOLDER)
        put(MediaStore.Video.Media.IS_PENDING, 1)
    }
    val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val uri = resolver.insert(collection, values) ?: error("Could not create the gallery file")
    try {
        val stream = resolver.openOutputStream(uri) ?: error("Could not open the gallery file")
        stream.use { out -> file.inputStream().use { it.copyTo(out) } }
        resolver.update(
            uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null
        )
    } catch (e: Exception) {
        // Removes only the unfinished new file, never an original video.
        resolver.delete(uri, null, null)
        throw e
    }
    return uri
}

/** Whether this phone's H.264 encoder says it can produce the given size. */
fun deviceCanEncode(width: Int, height: Int): Boolean = runCatching {
    MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        .filter { info -> info.isEncoder && info.supportedTypes.any { it.equals("video/avc", true) } }
        .any { info ->
            val video = info.getCapabilitiesForType("video/avc").videoCapabilities
            video.isSizeSupported(width, height) || video.isSizeSupported(height, width)
        }
}.getOrDefault(false)
