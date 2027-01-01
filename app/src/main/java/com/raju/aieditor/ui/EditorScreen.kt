package com.raju.aieditor.ui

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.raju.aieditor.EditorViewModel
import com.raju.aieditor.edit.CanvasRatio
import com.raju.aieditor.edit.Clip
import com.raju.aieditor.edit.TextLayer
import com.raju.aieditor.edit.Transition
import com.raju.aieditor.edit.loadThumbnail
import com.raju.aieditor.edit.locate
import com.raju.aieditor.edit.startOf
import com.raju.aieditor.edit.textLook
import com.raju.aieditor.edit.toMediaItem
import com.raju.aieditor.edit.totalMs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

/** What the lower part of the editor is showing. */
private enum class OpenPanel { NONE, TRIM, TEXT, MUSIC, TRANSITION }

@Composable
fun EditorScreen(vm: EditorViewModel) {
    val clips = vm.project.clips
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> vm.addVideos(uris) }
    val addVideos = { picker.launch(arrayOf("video/*")) }
    val songPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.setMusic(uri) }
    val chooseSong = { songPicker.launch(arrayOf("audio/*")) }

    var panel by rememberSaveable { mutableStateOf(OpenPanel.NONE) }
    var panelClipId by rememberSaveable { mutableStateOf<Long?>(null) }
    var typing by rememberSaveable { mutableStateOf(false) }
    var chooseExport by rememberSaveable { mutableStateOf(false) }
    // An unsaved text must not stay on the preview once its panel is gone.
    LaunchedEffect(panel) { if (panel != OpenPanel.TEXT) vm.draftText = null }

    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build() }
    // Set while only a part of the video is being played to show a text animation.
    var previewUntil by remember { mutableStateOf<Long?>(null) }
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
    PreviewMusic(vm, playing)
    LaunchedEffect(player, vm.project.videoVolume) { player.volume = vm.project.videoVolume }

    // Rebuild the preview playlist only when the video pieces change.
    val pieces = clips.map { Triple(it.uri, it.startMs, it.endMs) }
    LaunchedEffect(player, pieces) {
        player.pause()
        val spot = clips.locate(vm.positionMs)
        if (spot == null) {
            player.clearMediaItems()
        } else {
            player.setMediaItems(clips.map { it.toMediaItem() }, spot.first, spot.second)
            player.prepare()
        }
    }
    LaunchedEffect(playing, pieces) {
        while (playing) {
            vm.positionMs = (clips.startOf(player.currentMediaItemIndex) + player.currentPosition)
                .coerceIn(0L, clips.totalMs())
            previewUntil?.let {
                if (vm.positionMs >= it) {
                    previewUntil = null
                    player.pause()
                }
            }
            delay(33)
        }
        if (player.playbackState == Player.STATE_ENDED) {
            previewUntil = null
            vm.positionMs = clips.totalMs()
        }
    }

    val seek: (Long) -> Unit = { ms ->
        vm.selectedId = null
        vm.positionMs = ms
        clips.locate(ms)?.let { player.seekTo(it.first, it.second) }
    }
    val togglePlay = {
        previewUntil = null
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0, 0L)
            player.play()
        }
    }
    val closePanel = {
        previewUntil = null
        vm.draftText = null
        panel = OpenPanel.NONE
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
            Button(
                onClick = {
                    // A text that is still open goes into the video too.
                    vm.draftText?.let { vm.saveText(it) }
                    closePanel()
                    player.pause()
                    chooseExport = true
                },
                enabled = clips.isNotEmpty()
            ) { Text("Export") }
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
        val draft = vm.draftText
        val panelClip = clips.firstOrNull { it.id == panelClipId }
        // A panel whose subject has gone (for example after undo) falls back to the tools.
        val shown = when {
            clips.isEmpty() -> OpenPanel.NONE
            panel == OpenPanel.TEXT && draft == null -> OpenPanel.NONE
            (panel == OpenPanel.TRIM || panel == OpenPanel.TRANSITION) && panelClip == null ->
                OpenPanel.NONE
            else -> panel
        }

        if (shown != OpenPanel.TEXT) {
            TimelineStrip(vm, onPick = { index ->
                seek(clips.startOf(index))
                vm.selectedId = clips[index].id
                if (panel == OpenPanel.TRANSITION || panel == OpenPanel.TRIM) {
                    panelClipId = clips[index].id
                }
            }, onAdd = addVideos)
        }

        when (shown) {
            OpenPanel.NONE -> {
                Layers(
                    vm,
                    onText = { layer ->
                        player.pause()
                        seek(layer.startMs)
                        vm.draftText = layer
                        panel = OpenPanel.TEXT
                    },
                    onMusic = { panel = OpenPanel.MUSIC }
                )
                val active = vm.activeClip
                val has = active != null
                Row(Modifier.fillMaxWidth()) {
                    ToolButton(Icons.Default.ContentCut, "Split", has) { vm.split() }
                    ToolButton(Icons.Default.Straighten, "Trim", has) {
                        player.pause()
                        panelClipId = active?.id
                        panel = OpenPanel.TRIM
                    }
                    ToolButton(Icons.Default.ContentCopy, "Copy", has) { vm.duplicateActive() }
                    ToolButton(Icons.Default.Delete, "Delete", has) { vm.deleteActive() }
                    ToolButton(Icons.AutoMirrored.Filled.ArrowBack, "Left", has) { vm.moveActive(-1) }
                    ToolButton(Icons.AutoMirrored.Filled.ArrowForward, "Right", has) { vm.moveActive(1) }
                }
                Row(Modifier.fillMaxWidth()) {
                    ToolButton(Icons.Default.Title, "Text", has) {
                        player.pause()
                        vm.draftText = null
                        typing = true
                    }
                    ToolButton(Icons.Default.MusicNote, "Music", has) {
                        panel = OpenPanel.MUSIC
                        if (vm.project.music == null) chooseSong()
                    }
                    ToolButton(Icons.Default.SwapHoriz, "Transition", has) {
                        panelClipId = active?.id
                        panel = OpenPanel.TRANSITION
                    }
                }
                ShapeRow(vm)
            }

            OpenPanel.TRIM -> panelClip?.let { item ->
                TrimPanel(
                    item,
                    onApply = { start, end -> vm.trim(item.id, start, end); closePanel() },
                    onCancel = closePanel
                )
            }

            OpenPanel.TEXT -> draft?.let { layer ->
                Column(Modifier.heightIn(max = 290.dp).verticalScroll(rememberScrollState())) {
                    TextPanel(
                        layer,
                        totalMs = clips.totalMs(),
                        saved = vm.project.texts.any { it.id == layer.id },
                        onChange = { vm.draftText = it },
                        onPlay = { next ->
                            previewUntil = next.endMs
                            seek(next.startMs)
                            player.play()
                        },
                        onEditWords = { typing = true },
                        onSave = {
                            vm.saveText(layer)
                            // If the text cannot be seen fully here, go where it can.
                            val now = textLook(layer, vm.positionMs)
                            if (now.alpha < 1f || now.typed < 1f) {
                                player.pause()
                                seek((layer.startMs + layer.endMs) / 2)
                            }
                            closePanel()
                        },
                        onDelete = { vm.deleteText(layer.id); closePanel() },
                        onCancel = closePanel
                    )
                }
            }

            OpenPanel.MUSIC -> Column(
                Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())
            ) {
                MusicPanel(
                    vm.project.music,
                    vm.project.videoVolume,
                    onVideoVolume = { vm.setVideoVolume(it) },
                    onMusicVolume = { vm.setMusicVolume(it) },
                    onMusicStart = { vm.setMusicStart(it) },
                    onChoose = chooseSong,
                    onRemove = { vm.removeMusic() },
                    onDone = closePanel
                )
            }

            OpenPanel.TRANSITION -> panelClip?.let { item ->
                val index = clips.indexOf(item)
                TransitionPanel(
                    item.transition,
                    isLast = index == clips.lastIndex,
                    onPick = { vm.setTransition(item.id, it) },
                    onEverywhere = { vm.setTransitionEverywhere(item.transition) },
                    onPreview = {
                        val end = clips.startOf(index) + item.durationMs
                        seek((end - 800L).coerceAtLeast(0L))
                        player.play()
                    },
                    onDone = closePanel
                )
            }
        }
    }
    val preview: @Composable (Modifier) -> Unit = { modifier ->
        Preview(vm, player, playing, addVideos, modifier)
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
                    Modifier.width(380.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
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

    if (typing) {
        WordsDialog(
            start = vm.draftText?.text ?: "",
            onDone = { words ->
                val current = vm.draftText
                vm.draftText = current?.copy(text = words) ?: vm.newText(words)
                typing = false
                panel = OpenPanel.TEXT
            },
            onCancel = { typing = false }
        )
    }
    ExportDialogs(vm, chooseExport) { chooseExport = false }
}

/** Plays the background song along with the preview. */
@Composable
private fun PreviewMusic(vm: EditorViewModel, playing: Boolean) {
    val context = LocalContext.current
    val songPlayer = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(songPlayer) { onDispose { songPlayer.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { songPlayer.pause() }

    val music = vm.project.music
    LaunchedEffect(songPlayer, music?.uri, music?.startMs) {
        if (music == null) {
            songPlayer.clearMediaItems()
        } else {
            songPlayer.setMediaItem(
                MediaItem.Builder()
                    .setUri(music.uri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(music.startMs)
                            .build()
                    )
                    .build()
            )
            songPlayer.repeatMode = Player.REPEAT_MODE_ONE
            songPlayer.prepare()
        }
    }
    LaunchedEffect(songPlayer, music?.volume) { songPlayer.volume = music?.volume ?: 0f }
    LaunchedEffect(playing, music?.uri, music?.startMs) {
        if (!playing || music == null) {
            songPlayer.pause()
        } else {
            val length = (music.durationMs - music.startMs).coerceAtLeast(1L)
            songPlayer.seekTo(vm.positionMs % length)
            songPlayer.play()
            while (true) {
                delay(500)
                val expected = vm.positionMs % length
                if (abs(songPlayer.currentPosition - expected) > 300) songPlayer.seekTo(expected)
            }
        }
    }
}

@Composable
private fun ShapeRow(vm: EditorViewModel) {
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

/** The text and music "tracks": one chip for each thing on top of the video. */
@Composable
private fun Layers(vm: EditorViewModel, onText: (TextLayer) -> Unit, onMusic: () -> Unit) {
    val texts = vm.project.texts
    val music = vm.project.music
    if (texts.isEmpty() && music == null) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (music != null) {
            AssistChip(
                onClick = onMusic,
                label = {
                    Text(
                        "♪ ${music.name}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 140.dp)
                    )
                }
            )
        }
        texts.forEach { layer ->
            AssistChip(
                onClick = { onText(layer) },
                label = {
                    Text(
                        "T: ${layer.text}  ${formatTime(layer.startMs)}", maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp)
                    )
                }
            )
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
        val tag = Modifier.padding(3.dp)
            .background(Color(0xAA000000), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp)
        Text(
            formatTime(item.durationMs), color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.BottomStart).then(tag)
        )
        if (item.transition != Transition.NONE) {
            Text(
                "⇄ ${item.transition.label}", color = Accent, maxLines = 1,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.TopEnd).then(tag)
            )
        }
    }
}

@Composable
private fun RowScope.ToolButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val tint = if (enabled) Color.White else Color.DarkGray
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = tint)
        Text(label, color = tint, style = MaterialTheme.typography.labelSmall)
    }
}

fun formatTime(ms: Long): String =
    String.format(Locale.US, "%d:%02d.%d", ms / 60000, ms / 1000 % 60, ms % 1000 / 100)
