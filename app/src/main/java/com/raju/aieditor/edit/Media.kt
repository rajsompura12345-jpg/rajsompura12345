package com.raju.aieditor.edit

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.media3.common.MediaItem

/** The part of the original file that this clip uses, for preview and export. */
fun Clip.toMediaItem(): MediaItem = MediaItem.Builder()
    .setUri(Uri.parse(uri))
    .setClippingConfiguration(
        MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(startMs)
            .setEndPositionMs(endMs)
            .build()
    )
    .build()

/** Returns null when the file cannot be read as a video. */
fun readClip(context: Context, uri: Uri, id: Long): Clip? = runCatching {
    val retriever = MediaMetadataRetriever()
    val duration = try {
        retriever.setDataSource(context, uri)
        val isVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
        if (isVideo) {
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } else {
            null
        }
    } finally {
        retriever.release()
    }
    if (duration == null || duration < MIN_CLIP_MS) {
        null
    } else {
        Clip(id = id, uri = uri.toString(), name = displayName(context, uri), sourceDurationMs = duration)
    }
}.getOrNull()

private fun displayName(context: Context, uri: Uri): String {
    val fromProvider = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()
    return fromProvider ?: uri.lastPathSegment ?: "Video"
}

fun loadThumbnail(context: Context, uri: String, atMs: Long): Bitmap? = runCatching {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, Uri.parse(uri))
        retriever.getScaledFrameAtTime(
            atMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 192, 192
        )
    } finally {
        retriever.release()
    }
}.getOrNull()

/** Returns null when the file has no sound that can be read. */
fun readMusic(context: Context, uri: Uri): Music? = runCatching {
    val retriever = MediaMetadataRetriever()
    val duration = try {
        retriever.setDataSource(context, uri)
        val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
        if (hasAudio) {
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } else {
            null
        }
    } finally {
        retriever.release()
    }
    if (duration == null || duration < MIN_CLIP_MS) {
        null
    } else {
        Music(uri = uri.toString(), name = displayName(context, uri), durationMs = duration)
    }
}.getOrNull()
