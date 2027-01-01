package com.raju.aieditor.edit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan

private val faces = HashMap<TextFont, Typeface>()

@Synchronized
fun typefaceFor(context: Context, font: TextFont): Typeface = faces.getOrPut(font) {
    val file = font.file
    if (file == null) {
        Typeface.DEFAULT_BOLD
    } else {
        val builder = Typeface.Builder(context.assets, file)
        if (font.weight > 0) builder.setFontVariationSettings("'wght' ${font.weight}")
        builder.build() ?: Typeface.DEFAULT_BOLD
    }
}

/**
 * Draws a text layer for a video of the given width. Android's own text engine
 * is used, so Hindi letters are joined correctly. The preview and the exporter
 * both call this.
 *
 * letters: how many letters have been typed in; the rest stay invisible, so nothing jumps.
 * turn: extra rotation from an animation, added to the layer's own.
 */
fun renderText(
    context: Context,
    layer: TextLayer,
    videoWidth: Int,
    letters: Int = Int.MAX_VALUE,
    turn: Float = 0f,
): Bitmap {
    val size = (videoWidth * layer.size).coerceAtLeast(8f)
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        typeface = typefaceFor(context, layer.font)
    }
    val shown = hideUntyped(layer.text, letters)
    val wrap = (videoWidth * 0.9f).toInt().coerceAtLeast(1)
    val layout = StaticLayout.Builder
        .obtain(shown, 0, shown.length, paint, wrap)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .build()
    // The picture is only as big as the words plus room for outlines and glows.
    var widest = 0f
    for (line in 0 until layout.lineCount) widest = maxOf(widest, layout.getLineWidth(line))
    val pad = size * 0.45f
    val width = (widest + pad * 2).toInt().coerceAtLeast(1)
    val height = (layout.height + pad * 2).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    // Lines are centred inside the wrap width; shift so they are centred in the picture.
    canvas.translate(width / 2f - wrap / 2f, pad)
    drawStyled(canvas, layout, paint, layer)
    val degrees = (layer.rotation + turn) % 360f
    if (degrees == 0f) return bitmap
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(bitmap, 0, 0, width, height, matrix, true)
}

private fun hideUntyped(text: String, letters: Int): CharSequence {
    val ends = letterEnds(text)
    if (letters >= ends.size) return text
    val from = if (letters <= 0) 0 else ends[letters - 1]
    return SpannableString(text).apply {
        setSpan(
            ForegroundColorSpan(Color.TRANSPARENT), from, text.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
    }
}

private fun opaque(color: Int) = color or BLACK

private fun drawStyled(canvas: Canvas, layout: StaticLayout, paint: TextPaint, layer: TextLayer) {
    val size = paint.textSize
    val color = layer.color
    val effect = layer.effectColor
    fun fill(value: Int) {
        paint.style = Paint.Style.FILL
        paint.color = value
        layout.draw(canvas)
    }
    fun stroke(value: Int, thickness: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = size * thickness
        paint.color = value
        layout.draw(canvas)
    }
    fun box(rect: RectF) {
        val back = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = effect }
        canvas.drawRoundRect(rect, size * 0.2f, size * 0.2f, back)
    }
    when (layer.style) {
        TextStyle.PLAIN -> fill(color)
        TextStyle.OUTLINE -> {
            stroke(effect, 0.14f)
            fill(color)
        }
        TextStyle.DOUBLE -> {
            stroke(effect, 0.32f)
            stroke(contrastOf(effect), 0.14f)
            fill(color)
        }
        TextStyle.SHADOW -> {
            paint.setShadowLayer(size * 0.08f, size * 0.08f, size * 0.08f, opaque(effect))
            fill(color)
        }
        TextStyle.NEON -> {
            paint.setShadowLayer(size * 0.35f, 0f, 0f, opaque(effect))
            fill(effect)
            fill(effect)
            paint.setShadowLayer(size * 0.12f, 0f, 0f, opaque(effect))
            fill(color)
        }
        TextStyle.GRADIENT -> {
            stroke(contrastOf(color), 0.08f)
            paint.shader = LinearGradient(
                0f, 0f, 0f, layout.height.toFloat(), color, effect, Shader.TileMode.CLAMP
            )
            fill(color)
        }
        TextStyle.THREE_D -> {
            val depth = (size * 0.1f).toInt().coerceAtLeast(2)
            for (step in depth downTo 1) {
                canvas.save()
                canvas.translate(step.toFloat(), step.toFloat())
                fill(effect)
                canvas.restore()
            }
            stroke(effect, 0.03f)
            fill(color)
        }
        TextStyle.BOX -> {
            var left = layout.width.toFloat()
            var right = 0f
            for (line in 0 until layout.lineCount) {
                left = minOf(left, layout.getLineLeft(line))
                right = maxOf(right, layout.getLineRight(line))
            }
            box(RectF(left - size * 0.3f, -size * 0.12f, right + size * 0.3f, layout.height + size * 0.12f))
            fill(color)
        }
        TextStyle.LINES -> {
            for (line in 0 until layout.lineCount) {
                box(
                    RectF(
                        layout.getLineLeft(line) - size * 0.2f, layout.getLineTop(line).toFloat(),
                        layout.getLineRight(line) + size * 0.2f, layout.getLineBottom(line).toFloat()
                    )
                )
            }
            fill(color)
        }
    }
}
