package com.raju.aieditor.ui

import android.view.LayoutInflater
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.raju.aieditor.EditorViewModel
import com.raju.aieditor.R
import com.raju.aieditor.edit.CanvasRatio
import com.raju.aieditor.edit.Clip
import com.raju.aieditor.edit.loadThumbnail
import com.raju.aieditor.edit.locate
import com.raju.aieditor.edit.startOf
import com.raju.aieditor.edit.toMediaItem
import com.raju.aieditor.edit.totalMs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun EditorScreen(vm: EditorViewModel) {
    val clips = vm.project.clips
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> vm.addVideos(uris) }
    val addVideos = { picker.launch(arrayOf("video/*")) }
    var trimId by rememberSaveable { mutableStateOf<Long?>(null) }
    var chooseExport by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build() }
    var playing by remember { mutableStateOf(false) }
    DisposableEffect(player) { onDispose { player.release() } }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }

    // Rebuild the preview playlist whenever the timeline changes.
    LaunchedEffect(player, clips) {
        player.pause()
        val spot = clips.locate(vm.positionMs)
        if (spot == null) {
            player.clearMediaItems()
        } else {
            player.setMediaItems(clips.map { it.toMediaItem() }, spot.first, spot.second)
            player.prepare()
        }
    }
    LaunchedEffect(playing, clips) {
        while (playing) {
            vm.positionMs = (clips.startOf(player.currentMediaItemIndex) + player.currentPosition)
                .coerceIn(0L, clips.totalMs())
            delay(50)
        }
        if (player.playbackState == Player.STATE_ENDED) vm.positionMs = clips.totalMs()
    }

    val seek: (Long) -> Unit = { ms ->
        vm.selectedId = null
        vm.positionMs = ms
        clips.locate(ms)?.let { player.seekTo(it.first, it.second) }
    }
    val togglePlay = {
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0, 0L)
            player.play()
        }
    }

    val topBar: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "RAJU AI EDITOR", color = Color.White,
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { vm.undo() }, enabled = vm.canUndo) {
                Icon(Icons.AutoMirrored.Filled.Undo, "Undo")
            }
            IconButton(onClick = { vm.redo() }, enabled = vm.canRedo) {
                Icon(Icons.AutoMirrored.Filled.Redo, "Redo")
            }
            Button(onClick = { player.pause(); chooseExport = true }, enabled = clips.isNotEmpty()) {
                Text("Export")
            }
        }
    }
    val transport: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = togglePlay, enabled = clips.isNotEmpty()) {
                Icon(
                    if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    if (playing) "Pause" else "Play"
                )
            }
            val total = clips.totalMs()
            Slider(
                value = vm.positionMs.toFloat().coerceIn(0f, total.toFloat()),
                onValueChange = { seek(it.toLong()) },
                valueRange = 0f..total.coerceAtLeast(1L).toFloat(),
                enabled = clips.isNotEmpty(),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "${formatTime(vm.positionMs)} / ${formatTime(total)}",
                color = Color.LightGray, style = MaterialTheme.typography.labelSmall
            )
        }
    }
    val controls: @Composable () -> Unit = {
        TimelineStrip(vm, onPick = { index ->
            seek(clips.startOf(index))
            vm.selectedId = clips[index].id
        }, onAdd = addVideos)

        val active = vm.activeClip
        val trimming = clips.firstOrNull { it.id == trimId }
        if (trimming != null) {
            TrimPanel(
                trimming,
                onApply = { start, end -> vm.trim(trimming.id, start, end); trimId = null },
                onCancel = { trimId = null }
            )
        } else {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val has = active != null
                ToolButton(Icons.Default.ContentCut, "Split", has) { vm.split() }
                ToolButton(Icons.Default.Straighten, "Trim", has) {
                    player.pause()
                    trimId = active?.id
                }
                ToolButton(Icons.Default.ContentCopy, "Copy", has) { vm.duplicateActive() }
                ToolButton(Icons.Default.Delete, "Delete", has) { vm.deleteActive() }
                ToolButton(Icons.AutoMirrored.Filled.ArrowBack, "Left", has) { vm.moveActive(-1) }
                ToolButton(Icons.AutoMirrored.Filled.ArrowForward, "Right", has) { vm.moveActive(1) }
            }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CanvasRatio.entries.forEach { ratio ->
                FilterChip(
                    selected = vm.project.ratio == ratio,
                    onClick = { vm.setRatio(ratio) },
                    label = { Text(ratio.label) }
                )
            }
            FilterChip(
                selected = vm.project.fill,
                onClick = { vm.setFill(!vm.project.fill) },
                label = { Text("Fill (crop)") }
            )
        }
    }
    val preview: @Composable (Modifier) -> Unit = { modifier ->
        Preview(vm, player, addVideos, modifier)
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        if (maxWidth > maxHeight) {
            // Tablet or phone held sideways.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    topBar()
                    preview(Modifier.weight(1f).fillMaxWidth())
                    transport()
                }
                Column(
                    Modifier.width(360.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) { controls() }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                topBar()
                preview(Modifier.weight(1f).fillMaxWidth())
                transport()
                controls()
            }
        }
    }

    ExportDialogs(vm, chooseExport) { chooseExport = false }
}

@Composable
private fun Preview(vm: EditorViewModel, player: ExoPlayer, onAdd: () -> Unit, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier.aspectRatio(vm.project.ratio.value).background(Color.Black).clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            if (vm.project.clips.isEmpty()) {
                Button(onClick = onAdd) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Add videos")
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        val view = LayoutInflater.from(ctx)
                            .inflate(R.layout.preview_player, null) as PlayerView
                        view.player = player
                        view
                    },
                    update = {
                        it.player = player
                        it.resizeMode = if (vm.project.fill) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        } else {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun TimelineStrip(vm: EditorViewModel, onPick: (Int) -> Unit, onAdd: () -> Unit) {
    val clips = vm.project.clips
    val activeId = vm.activeClip?.id
    val listState = rememberLazyListState()
    val activeIndex = clips.indexOfFirst { it.id == activeId }
    LaunchedEffect(activeIndex) {
        val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == activeIndex }
        if (activeIndex >= 0 && !visible) listState.scrollToItem(activeIndex)
    }
    LazyRow(
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.fillMaxWidth().height(72.dp)
    ) {
        items(clips, key = { it.id }) { clip ->
            ClipBlock(clip, clip.id == activeId) { onPick(clips.indexOf(clip)) }
        }
        item {
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)).background(Panel)
                    .clickable(onClick = onAdd),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.Add, "Add clip", tint = Accent) }
        }
    }
}

@Composable
private fun ClipBlock(item: Clip, selected: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val thumbnail by produceState<android.graphics.Bitmap?>(null, item.uri, item.startMs) {
        value = withContext(Dispatchers.IO) { loadThumbnail(context, item.uri, item.startMs) }
    }
    // Longer clips are drawn wider, within limits that keep them easy to tap.
    val width = (item.durationMs / 1000f * 24f).coerceIn(72f, 240f).dp
    Box(
        Modifier.width(width).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(Panel)
            .border(2.dp, if (selected) Accent else Color.Transparent, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        thumbnail?.let {
            Image(
                it.asImageBitmap(), contentDescription = item.name,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
            )
        }
        Text(
            formatTime(item.durationMs), color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.BottomStart).padding(3.dp)
                .background(Color(0xAA000000), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val tint = if (enabled) Color.White else Color.DarkGray
    Column(
        Modifier.width(64.dp).clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = tint)
        Text(label, color = tint, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun TrimPanel(item: Clip, onApply: (Long, Long) -> Unit, onCancel: () -> Unit) {
    var range by remember(item.id, item.startMs, item.endMs) {
        mutableStateOf(item.startMs.toFloat()..item.endMs.toFloat())
    }
    Column {
        Text(
            "Keep ${formatTime(range.start.toLong())} to ${formatTime(range.endInclusive.toLong())}" +
                " of ${formatTime(item.sourceDurationMs)}",
            color = Color.LightGray, style = MaterialTheme.typography.labelMedium
        )
        RangeSlider(
            value = range,
            onValueChange = { range = it },
            valueRange = 0f..item.sourceDurationMs.toFloat()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onApply(range.start.toLong(), range.endInclusive.toLong()) }) {
                Text("Apply trim")
            }
            OutlinedButton(onClick = onCancel) { Text("Cancel") }
        }
    }
}

fun formatTime(ms: Long): String =
    String.format(Locale.US, "%d:%02d.%d", ms / 60000, ms / 1000 % 60, ms % 1000 / 100)
