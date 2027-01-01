package com.raju.aieditor.edit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

/**
 * Draws a text layer for a video of the given width. Android's own text engine
 * is used, so Hindi letters are joined correctly.
 */
fun renderText(layer: TextLayer, videoWidth: Int): Bitmap {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = (videoWidth * layer.size.fraction).coerceAtLeast(8f)
        typeface = Typeface.DEFAULT_BOLD
    }
    val width = (videoWidth * 0.9f).toInt().coerceAtLeast(1)
    val layout = StaticLayout.Builder
        .obtain(layer.text, 0, layer.text.length, paint, width)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .build()
    val padding = (paint.textSize * 0.2f).toInt()
    val bitmap = Bitmap.createBitmap(
        width, (layout.height + padding * 2).coerceAtLeast(1), Bitmap.Config.ARGB_8888
    )
    val canvas = Canvas(bitmap)
    canvas.translate(0f, padding.toFloat())
    // An outline in the opposite shade keeps the text readable on any video.
    val dark = Color.red(layer.color) + Color.green(layer.color) + Color.blue(layer.color) < 200
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = paint.textSize * 0.12f
    paint.strokeJoin = Paint.Join.ROUND
    paint.color = if (dark) Color.WHITE else Color.BLACK
    layout.draw(canvas)
    paint.style = Paint.Style.FILL
    paint.color = layer.color
    layout.draw(canvas)
    return bitmap
}
