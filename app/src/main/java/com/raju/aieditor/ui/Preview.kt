package com.raju.aieditor.ui

import android.view.LayoutInflater
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.raju.aieditor.EditorViewModel
import com.raju.aieditor.R
import com.raju.aieditor.edit.Look
import com.raju.aieditor.edit.Project
import com.raju.aieditor.edit.TextLayer
import com.raju.aieditor.edit.TextLook
import com.raju.aieditor.edit.Transition
import com.raju.aieditor.edit.letterEnds
import com.raju.aieditor.edit.locate
import com.raju.aieditor.edit.lookAt
import com.raju.aieditor.edit.moved
import com.raju.aieditor.edit.renderText
import com.raju.aieditor.edit.stillLook
import com.raju.aieditor.edit.textLook
import kotlin.math.ceil
import kotlin.math.roundToInt

private fun previewLook(project: Project, positionMs: Long): Look {
    val (index, local) = project.clips.locate(positionMs) ?: return Look()
    val clip = project.clips[index]
    val incoming = project.clips.getOrNull(index - 1)?.transition ?: Transition.NONE
    return lookAt(local, clip.durationMs, incoming, clip.transition)
}

/** The video frame with its transitions and texts, laid out the way the export will be. */
@Composable
fun Preview(
    vm: EditorViewModel,
    player: ExoPlayer,
    playing: Boolean,
    onAdd: () -> Unit,
    modifier: Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        BoxWithConstraints(
            Modifier.aspectRatio(vm.project.ratio.value).background(Color.Black).clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            if (vm.project.clips.isEmpty()) {
                Button(onClick = onAdd) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Add videos")
                }
                return@BoxWithConstraints
            }
            val frameWidth = constraints.maxWidth
            val frameHeight = constraints.maxHeight
            val look = previewLook(vm.project, vm.positionMs)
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
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = look.scale
                    scaleY = look.scale
                    translationX = look.shiftX / 2f * size.width
                }
            )
            if (look.black > 0f) {
                Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = look.black)))
            }
            if (look.white > 0f) {
                Box(Modifier.matchParentSize().background(Color.White.copy(alpha = look.white)))
            }

            val draft = vm.draftText
            val texts = vm.project.texts.filter { it.id != draft?.id } + listOfNotNull(draft)
            texts.forEach { layer ->
                key(layer.id) {
                    // While paused, the text being edited stays still so its look can be seen.
                    val still = layer.id == draft?.id && !playing
                    val state = if (still) stillLook(layer) else textLook(layer, vm.positionMs)
                    if (state.alpha > 0f) PreviewText(layer, state, frameWidth, frameHeight)
                }
            }
            if (draft != null) {
                // One finger moves the text being edited; two fingers resize and turn it.
                Box(
                    Modifier.matchParentSize().testTag("text-gestures").pointerInput(draft.id) {
                        detectTransformGestures { _, pan, zoom, turn ->
                            val now = vm.draftText ?: return@detectTransformGestures
                            vm.draftText = now.moved(
                                pan.x * 2f / size.width, -pan.y * 2f / size.height, zoom, turn
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun BoxScope.PreviewText(layer: TextLayer, state: TextLook, frameWidth: Int, frameHeight: Int) {
    val context = LocalContext.current
    val letters = remember(layer.text) { letterEnds(layer.text).size }
    val typed = ceil(state.typed * letters).toInt()
    // Moving a text does not redraw it; changing how it looks does.
    val look = layer.copy(x = 0f, y = 0f, startMs = 0, endMs = 0)
    val picture = remember(look, typed, frameWidth) {
        renderText(context, layer, frameWidth, typed).asImageBitmap()
    }
    val density = LocalDensity.current
    Image(
        picture,
        contentDescription = layer.text,
        modifier = Modifier
            .align(Alignment.Center)
            .offset {
                IntOffset(
                    (state.x / 2f * frameWidth).roundToInt(),
                    (-state.y / 2f * frameHeight).roundToInt()
                )
            }
            .requiredSize(
                with(density) { picture.width.toDp() },
                with(density) { picture.height.toDp() }
            )
            .graphicsLayer {
                alpha = state.alpha
                scaleX = state.scale
                scaleY = state.scale
                rotationZ = state.rotation
            }
    )
}
