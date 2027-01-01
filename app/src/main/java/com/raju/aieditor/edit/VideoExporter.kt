package com.raju.aieditor.edit

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodecList
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.MimeTypes
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import java.io.File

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
        val items = project.clips.map { clip ->
            EditedMediaItem.Builder(clip.toMediaItem())
                .setEffects(
                    Effects(
                        emptyList(),
                        listOf(Presentation.createForWidthAndHeight(width, height, layout))
                    )
                )
                .build()
        }
        val composition = Composition.Builder(EditedMediaItemSequence(items))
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
