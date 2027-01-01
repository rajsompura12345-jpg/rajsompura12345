package com.raju.aieditor.edit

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

data class TextLook(val alpha: Float, val scale: Float, val y: Float)

fun textLook(layer: TextLayer, timeMs: Long): TextLook {
    val base = layer.position.y
    if (timeMs < layer.startMs || timeMs >= layer.endMs) return TextLook(0f, 1f, base)
    val length = minOf(TEXT_ANIMATION_MS, (layer.endMs - layer.startMs) / 2)
        .coerceAtLeast(1L).toFloat()
    val entering = ((timeMs - layer.startMs) / length).coerceIn(0f, 1f)
    val leaving = ((layer.endMs - timeMs) / length).coerceIn(0f, 1f)
    return when (layer.animation) {
        TextAnimation.NONE -> TextLook(1f, 1f, base)
        TextAnimation.FADE -> TextLook(minOf(entering, leaving), 1f, base)
        TextAnimation.SLIDE_UP ->
            TextLook(minOf(entering, leaving), 1f, base - 0.15f * (1f - entering))
        TextAnimation.POP -> {
            // Grows past full size, then settles.
            val scale = if (entering < 0.7f) {
                0.5f + entering / 0.7f * 0.65f
            } else {
                1.15f - (entering - 0.7f) / 0.3f * 0.15f
            }
            TextLook(minOf(1f, entering * 2f, leaving), scale, base)
        }
    }
}
