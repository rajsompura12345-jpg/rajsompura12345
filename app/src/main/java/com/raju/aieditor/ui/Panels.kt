package com.raju.aieditor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.raju.aieditor.edit.Clip
import com.raju.aieditor.edit.Music
import com.raju.aieditor.edit.TextAnimation
import com.raju.aieditor.edit.TextLayer
import com.raju.aieditor.edit.TextPosition
import com.raju.aieditor.edit.TextSize
import com.raju.aieditor.edit.Transition
import com.raju.aieditor.edit.WHITE

private val textColors = listOf(
    "White" to WHITE,
    "Yellow" to 0xFFFFD60A.toInt(),
    "Red" to 0xFFFF453A.toInt(),
    "Green" to 0xFF32D74B.toInt(),
    "Blue" to 0xFF0A84FF.toInt(),
    "Black" to 0xFF000000.toInt(),
)

@Composable
private fun ScrollRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content
    )
}

@Composable
private fun Label(text: String) {
    Text(text, color = Color.LightGray, style = MaterialTheme.typography.labelMedium)
}

@Composable
fun TrimPanel(item: Clip, onApply: (Long, Long) -> Unit, onCancel: () -> Unit) {
    var range by remember(item.id, item.startMs, item.endMs) {
        mutableStateOf(item.startMs.toFloat()..item.endMs.toFloat())
    }
    Column {
        Label(
            "Keep ${formatTime(range.start.toLong())} to ${formatTime(range.endInclusive.toLong())}" +
                " of ${formatTime(item.sourceDurationMs)}"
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

@Composable
fun WordsDialog(start: String, onDone: (String) -> Unit, onCancel: () -> Unit) {
    var words by remember { mutableStateOf(start) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Type your text") },
        text = {
            OutlinedTextField(
                value = words,
                onValueChange = { words = it.take(200) },
                label = { Text("Your text") },
                maxLines = 4,
                modifier = Modifier.testTag("words")
            )
        },
        confirmButton = {
            TextButton(onClick = { onDone(words.trim()) }, enabled = words.isNotBlank()) {
                Text("Add")
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } }
    )
}

@Composable
fun TextPanel(
    layer: TextLayer,
    totalMs: Long,
    saved: Boolean,
    onChange: (TextLayer) -> Unit,
    onEditWords: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ScrollRow {
            Button(onClick = onSave) { Text("Save text") }
            OutlinedButton(onClick = onEditWords) { Text("Edit words") }
            TextButton(onClick = onCancel) { Text("Cancel") }
            if (saved) TextButton(onClick = onDelete) { Text("Delete text") }
        }
        ScrollRow {
            TextPosition.entries.forEach {
                FilterChip(layer.position == it, { onChange(layer.copy(position = it)) }, { Text(it.label) })
            }
        }
        ScrollRow {
            TextSize.entries.forEach {
                FilterChip(layer.size == it, { onChange(layer.copy(size = it)) }, { Text(it.label) })
            }
        }
        ScrollRow {
            TextAnimation.entries.forEach {
                FilterChip(layer.animation == it, { onChange(layer.copy(animation = it)) }, { Text(it.label) })
            }
        }
        ScrollRow {
            textColors.forEach { (name, value) ->
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Color(value))
                        .border(
                            if (layer.color == value) 3.dp else 1.dp,
                            if (layer.color == value) Accent else Color.Gray,
                            CircleShape
                        )
                        .clickable { onChange(layer.copy(color = value)) }
                        .semantics { contentDescription = name }
                )
            }
        }
        Label("Shows from ${formatTime(layer.startMs)} to ${formatTime(layer.endMs)}")
        RangeSlider(
            value = layer.startMs.toFloat()..layer.endMs.toFloat(),
            onValueChange = {
                onChange(layer.copy(startMs = it.start.toLong(), endMs = it.endInclusive.toLong()))
            },
            valueRange = 0f..totalMs.coerceAtLeast(1L).toFloat()
        )
    }
}

/** A slider that reports its value when the finger is lifted, so undo gets one step. */
@Composable
private fun ReleaseSlider(value: Float, max: Float, label: (Float) -> String, onDone: (Float) -> Unit) {
    var current by remember(value, max) { mutableFloatStateOf(value) }
    Label(label(current))
    Slider(
        value = current,
        onValueChange = { current = it },
        onValueChangeFinished = { onDone(current) },
        valueRange = 0f..max
    )
}

@Composable
fun MusicPanel(
    music: Music?,
    videoVolume: Float,
    onVideoVolume: (Float) -> Unit,
    onMusicVolume: (Float) -> Unit,
    onMusicStart: (Long) -> Unit,
    onChoose: () -> Unit,
    onRemove: () -> Unit,
    onDone: () -> Unit,
) {
    Column {
        ScrollRow {
            Button(onClick = onDone) { Text("Done") }
            OutlinedButton(onClick = onChoose) {
                Text(if (music == null) "Choose song" else "Change song")
            }
            if (music != null) TextButton(onClick = onRemove) { Text("Remove music") }
        }
        if (music != null) {
            Label("♪ ${music.name}")
            ReleaseSlider(music.volume, 1f, { "Music volume ${(it * 100).toInt()}%" }, onMusicVolume)
        }
        ReleaseSlider(videoVolume, 1f, { "Video sound ${(it * 100).toInt()}%" }, onVideoVolume)
        if (music != null) {
            ReleaseSlider(
                music.startMs.toFloat(),
                (music.durationMs - 1000L).coerceAtLeast(0L).toFloat(),
                { "Song starts at ${formatTime(it.toLong())}" },
                { onMusicStart(it.toLong()) }
            )
        }
    }
}

@Composable
fun TransitionPanel(
    current: Transition,
    isLast: Boolean,
    onPick: (Transition) -> Unit,
    onEverywhere: () -> Unit,
    onPreview: () -> Unit,
    onDone: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label(if (isLast) "At the end of the video" else "Between this clip and the next")
        ScrollRow {
            Transition.entries.forEach {
                FilterChip(current == it, { onPick(it) }, { Text(it.label) })
            }
        }
        ScrollRow {
            Button(onClick = onDone) { Text("Done") }
            OutlinedButton(onClick = onPreview, enabled = current != Transition.NONE) {
                Text("Preview")
            }
            if (!isLast) TextButton(onClick = onEverywhere) { Text("Use between all clips") }
        }
    }
}
