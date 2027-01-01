package com.raju.aieditor.edit

import kotlin.math.PI
import kotlin.math.sin

/*
 * How the picture and the text look at a given moment. The preview and the
 * exporter both use these, so what you see is what gets saved.
 */

/** Length of each half of a transition. */
const val TRANSITION_MS = 400L
private const val TEXT_ANIMATION_MS = 300L

/**
 * scale: zoom, 1 is normal. shiftX: sideways movement, 2 is one full screen.
 * black / white: how strongly the picture is covered, 0 to 1.
 */
data class Look(
    val scale: Float = 1f,
    val shiftX: Float = 0f,
    val black: Float = 0f,
    val white: Float = 0f,
)

/** localMs is the time inside the clip; incoming is the previous clip's transition. */
fun lookAt(localMs: Long, durationMs: Long, incoming: Transition, outgoing: Transition): Look {
    val half = minOf(TRANSITION_MS, durationMs / 2).coerceAtLeast(1L).toFloat()
    val entering = (1f - localMs / half).coerceIn(0f, 1f)
    val leaving = (1f - (durationMs - localMs) / half).coerceIn(0f, 1f)
    var look = Look()
    fun add(kind: Transition, amount: Float, side: Float) {
        if (amount <= 0f) return
        look = when (kind) {
            Transition.NONE -> look
            Transition.FADE_BLACK -> look.copy(black = maxOf(look.black, amount))
            Transition.FADE_WHITE -> look.copy(white = maxOf(look.white, amount))
            Transition.ZOOM -> look.copy(scale = look.scale + 0.35f * amount)
            // Stops just short of a full screen so a frame is always drawn.
            Transition.SLIDE -> look.copy(shiftX = look.shiftX + side * 1.9f * amount)
        }
    }
    add(incoming, entering, 1f)
    add(outgoing, leaving, -1f)
    return look
}

data class TextLook(
    val alpha: Float,
    val scale: Float,
    val x: Float,
    val y: Float,
    /** Extra degrees added by an animation. */
    val rotation: Float = 0f,
    /** How much of the text has been typed in, 0 to 1. */
    val typed: Float = 1f,
)

/** The text as it sits when nothing is moving. */
fun stillLook(layer: TextLayer) = TextLook(1f, 1f, layer.x, layer.y)

private fun wave(seconds: Float, perSecond: Float) = sin(seconds * perSecond * 2f * PI.toFloat())

/** 0 to 1 with two small bounces at the end. */
private fun bounce(t: Float): Float {
    val strength = 7.5625f
    return when {
        t < 1f / 2.75f -> strength * t * t
        t < 2f / 2.75f -> (t - 1.5f / 2.75f).let { strength * it * it + 0.75f }
        t < 2.5f / 2.75f -> (t - 2.25f / 2.75f).let { strength * it * it + 0.9375f }
        else -> (t - 2.625f / 2.75f).let { strength * it * it + 0.984375f }
    }
}

fun textLook(layer: TextLayer, timeMs: Long): TextLook {
    if (timeMs < layer.startMs || timeMs >= layer.endMs) return stillLook(layer).copy(alpha = 0f)
    val duration = layer.endMs - layer.startMs
    fun length(wanted: Long, most: Long) = wanted.coerceAtMost(most).coerceAtLeast(1L).toFloat()
    val inLength = if (layer.animIn == TextIn.TYPEWRITER) {
        val typing = (letterEnds(layer.text).size * 90L).coerceIn(300L, 2500L)
        length(typing, duration * 7 / 10)
    } else {
        length(TEXT_ANIMATION_MS, duration / 2)
    }
    val outLength = length(TEXT_ANIMATION_MS, duration / 2)
    val entering = ((timeMs - layer.startMs) / inLength).coerceIn(0f, 1f)
    // 1 while the text is fully there, falling to 0 as it leaves.
    val staying = ((layer.endMs - timeMs) / outLength).coerceIn(0f, 1f)

    var alpha = 1f
    var scale = 1f
    var x = layer.x
    var y = layer.y
    var rotation = 0f
    var typed = 1f

    val coming = 1f - entering
    when (layer.animIn) {
        TextIn.NONE -> Unit
        TextIn.FADE -> alpha *= entering
        TextIn.SLIDE_UP -> {
            alpha *= entering
            y -= 0.15f * coming
        }
        TextIn.SLIDE_LEFT -> {
            alpha *= entering
            x += 0.4f * coming
        }
        TextIn.SLIDE_RIGHT -> {
            alpha *= entering
            x -= 0.4f * coming
        }
        TextIn.POP -> {
            // Grows past full size, then settles.
            scale *= if (entering < 0.7f) {
                0.5f + entering / 0.7f * 0.65f
            } else {
                1.15f - (entering - 0.7f) / 0.3f * 0.15f
            }
            alpha *= minOf(1f, entering * 2f)
        }
        TextIn.ZOOM -> {
            alpha *= entering
            scale *= 1f + coming
        }
        TextIn.TYPEWRITER -> typed = entering
        TextIn.BOUNCE -> {
            alpha *= minOf(1f, entering * 4f)
            y += 0.3f * (1f - bounce(entering))
        }
        TextIn.SPIN -> {
            alpha *= entering
            scale *= 0.3f + 0.7f * entering
            rotation -= 360f * coming
        }
    }

    val going = 1f - staying
    if (layer.animOut != TextOut.NONE) alpha *= staying
    when (layer.animOut) {
        TextOut.NONE, TextOut.FADE -> Unit
        TextOut.DROP -> y -= 0.15f * going
        TextOut.SLIDE_LEFT -> x -= 0.4f * going
        TextOut.SHRINK -> scale *= 1f - 0.7f * going
        TextOut.GROW -> scale *= 1f + 0.5f * going
    }

    val seconds = (timeMs - layer.startMs) / 1000f
    when (layer.loop) {
        TextLoop.NONE -> Unit
        TextLoop.PULSE -> scale *= 1f + 0.08f * wave(seconds, 1.5f)
        TextLoop.SHAKE -> {
            x += 0.015f * wave(seconds, 7f)
            y += 0.008f * wave(seconds, 11f)
        }
        TextLoop.FLOAT -> y += 0.03f * wave(seconds, 0.8f)
        TextLoop.SWING -> rotation += 7f * wave(seconds, 1f)
        TextLoop.BLINK -> if ((seconds * 4f).toInt() % 2 == 1) alpha *= 0.15f
    }
    // The video overlay only accepts places inside the frame.
    return TextLook(alpha, scale, x.coerceIn(-1f, 1f), y.coerceIn(-1f, 1f), rotation, typed)
}
