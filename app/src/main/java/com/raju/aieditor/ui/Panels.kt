package com.raju.aieditor.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.raju.aieditor.edit.BLACK
import com.raju.aieditor.edit.Clip
import com.raju.aieditor.edit.MAX_TEXT_SIZE
import com.raju.aieditor.edit.MIN_TEXT_SIZE
import com.raju.aieditor.edit.Music
import com.raju.aieditor.edit.TEXT_TEMPLATES
import com.raju.aieditor.edit.TextFont
import com.raju.aieditor.edit.TextIn
import com.raju.aieditor.edit.TextLayer
import com.raju.aieditor.edit.TextLoop
import com.raju.aieditor.edit.TextOut
import com.raju.aieditor.edit.TextPosition
import com.raju.aieditor.edit.TextStyle
import com.raju.aieditor.edit.Transition
import com.raju.aieditor.edit.WHITE
import com.raju.aieditor.edit.renderText
import com.raju.aieditor.edit.using
import com.raju.aieditor.edit.withColor
import com.raju.aieditor.edit.withStyle
import kotlin.math.roundToInt

private val textColors = listOf(
    "White" to WHITE,
    "Black" to BLACK,
    "Yellow" to 0xFFFFD60A.toInt(),
    "Gold" to 0xFFD4A017.toInt(),
    "Orange" to 0xFFFF9F0A.toInt(),
    "Red" to 0xFFFF453A.toInt(),
    "Pink" to 0xFFFF2D95.toInt(),
    "Purple" to 0xFFBF5AF2.toInt(),
    "Blue" to 0xFF0A84FF.toInt(),
    "Sky" to 0xFF64D2FF.toInt(),
    "Green" to 0xFF32D74B.toInt(),
)
private val effectColors = textColors + ("Shade" to 0xA6000000.toInt())

/** Text in the small preview tiles: English and Hindi, to show the font on both. */
private const val SAMPLE_TEXT = "Aa अ"
private const val SAMPLE_WIDTH = 400
private val sampleLayer = TextLayer(0, SAMPLE_TEXT, 0, 1, y = 0f, size = 0.22f)

private enum class TextTab(val label: String) {
    TEMPLATES("Templates"),
    FONT("Font"),
    STYLE("Style"),
    COLOUR("Colour"),
    ANIMATION("Animation"),
    PLACE("Size & place"),
    TIME("Time"),
}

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextPanel(
    layer: TextLayer,
    totalMs: Long,
    saved: Boolean,
    onChange: (TextLayer) -> Unit,
    /** Plays the part of the video where this text is, to show its animation. */
    onPlay: (TextLayer) -> Unit,
    onEditWords: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(TextTab.TEMPLATES) }
    val animate = { next: TextLayer ->
        onChange(next)
        onPlay(next)
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ScrollRow {
            Button(onClick = onSave) { Text("Save text") }
            OutlinedButton(onClick = onEditWords) { Text("Edit words") }
            TextButton(onClick = onCancel) { Text("Cancel") }
            if (saved) TextButton(onClick = onDelete) { Text("Delete text") }
        }
        ScrollableTabRow(
            selectedTabIndex = tab.ordinal,
            edgePadding = 0.dp,
            containerColor = Color.Transparent,
        ) {
            TextTab.entries.forEach {
                Tab(
                    selected = tab == it,
                    onClick = { tab = it },
                    text = { Text(it.label) },
                    modifier = Modifier.testTag("tab-${it.name}")
                )
            }
        }
        when (tab) {
            TextTab.TEMPLATES -> {
                ScrollRow {
                    TEXT_TEMPLATES.forEach { template ->
                        val made = layer.using(template)
                        Tile(
                            template.label,
                            sampleLayer.using(template).copy(size = sampleLayer.size),
                            selected = layer == made,
                            tag = "template-${template.label}",
                        ) { animate(made) }
                    }
                }
                Label("Drag the text on the video to move it. Two fingers resize and turn it.")
            }

            TextTab.FONT -> ScrollRow {
                TextFont.entries.forEach { font ->
                    Tile(
                        font.label,
                        sampleLayer.copy(font = font, style = TextStyle.PLAIN),
                        selected = layer.font == font,
                        tag = "font-${font.name}",
                    ) { onChange(layer.copy(font = font)) }
                }
            }

            TextTab.STYLE -> ScrollRow {
                TextStyle.entries.forEach { style ->
                    Tile(
                        style.label,
                        sampleLayer.copy(
                            font = layer.font, color = layer.color, effectColor = layer.effectColor
                        ).withStyle(style),
                        selected = layer.style == style,
                        tag = "style-${style.name}",
                    ) { onChange(layer.withStyle(style)) }
                }
            }

            TextTab.COLOUR -> {
                Label("Letters")
                ColorRow(textColors, layer.color, "Text colour") { onChange(layer.withColor(it)) }
                Label("Outline, box, glow or shadow")
                ColorRow(effectColors, layer.effectColor, "Effect colour") {
                    onChange(layer.copy(effectColor = it))
                }
            }

            TextTab.ANIMATION -> {
                Choices("In", TextIn.entries, layer.animIn, { it.label }, { "in-${it.name}" }) {
                    animate(layer.copy(animIn = it))
                }
                Choices("Out", TextOut.entries, layer.animOut, { it.label }, { "out-${it.name}" }) {
                    animate(layer.copy(animOut = it))
                }
                Choices("Loop", TextLoop.entries, layer.loop, { it.label }, { "loop-${it.name}" }) {
                    animate(layer.copy(loop = it))
                }
            }

            TextTab.PLACE -> {
                Label("Size")
                Slider(
                    value = layer.size,
                    onValueChange = { onChange(layer.copy(size = it)) },
                    valueRange = MIN_TEXT_SIZE..MAX_TEXT_SIZE,
                    modifier = Modifier.testTag("text-size")
                )
                Label("Turn ${layer.rotation.roundToInt()}°")
                Slider(
                    value = layer.rotation,
                    onValueChange = { onChange(layer.copy(rotation = it.roundToInt().toFloat())) },
                    valueRange = -180f..180f
                )
                ScrollRow {
                    TextPosition.entries.forEach {
                        FilterChip(
                            layer.x == 0f && layer.y == it.y,
                            { onChange(layer.copy(x = 0f, y = it.y)) },
                            { Text(it.label) }
                        )
                    }
                    FilterChip(false, { onChange(layer.copy(rotation = 0f)) }, { Text("Straighten") })
                }
            }

            TextTab.TIME -> {
                Label("Shows from ${formatTime(layer.startMs)} to ${formatTime(layer.endMs)}")
                RangeSlider(
                    value = layer.startMs.toFloat()..layer.endMs.toFloat(),
                    onValueChange = {
                        onChange(
                            layer.copy(
                                startMs = it.start.toLong(), endMs = it.endInclusive.toLong()
                            )
                        )
                    },
                    valueRange = 0f..totalMs.coerceAtLeast(1L).toFloat()
                )
            }
        }
    }
}

/** A small picture of what a choice will look like. */
@Composable
private fun Tile(label: String, sample: TextLayer, selected: Boolean, tag: String, onClick: () -> Unit) {
    val context = LocalContext.current
    val picture = remember(sample) { renderText(context, sample, SAMPLE_WIDTH).asImageBitmap() }
    val shape = RoundedCornerShape(8.dp)
    Column(
        Modifier.width(84.dp).clip(shape).background(Color(0xFF4A4A55))
            .border(2.dp, if (selected) Accent else Color.Transparent, shape)
            .clickable(onClick = onClick).testTag(tag).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            picture, contentDescription = null, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().height(40.dp)
        )
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun ColorRow(
    colors: List<Pair<String, Int>>,
    current: Int,
    what: String,
    onPick: (Int) -> Unit,
) {
    ScrollRow {
        colors.forEach { (name, value) ->
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(Color(value))
                    .border(
                        if (current == value) 3.dp else 1.dp,
                        if (current == value) Accent else Color.Gray,
                        CircleShape
                    )
                    .clickable { onPick(value) }
                    .semantics { contentDescription = "$what $name" }
            )
        }
    }
}

@Composable
private fun <T> Choices(
    title: String,
    options: List<T>,
    current: T,
    label: (T) -> String,
    tag: (T) -> String,
    onPick: (T) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title, color = Color.LightGray, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(40.dp)
        )
        ScrollRow {
            options.forEach {
                FilterChip(
                    current == it, { onPick(it) }, { Text(label(it)) },
                    modifier = Modifier.testTag(tag(it))
                )
            }
        }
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
