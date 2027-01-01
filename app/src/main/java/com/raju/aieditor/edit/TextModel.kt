package com.raju.aieditor.edit

/*
 * Everything about a text layer, in plain Kotlin (no Android) so it can be unit tested.
 */

const val WHITE = -1 // 0xFFFFFFFF
const val BLACK = -16777216 // 0xFF000000

/** Quick places on screen. y is 1 at the top edge and -1 at the bottom edge. */
enum class TextPosition(val label: String, val y: Float) {
    TOP("Top", 0.65f),
    MIDDLE("Middle", 0f),
    BOTTOM("Bottom", -0.65f),
}

/**
 * file is a font inside the app's assets; weight is only for fonts that come in many weights.
 * Every font listed here can write both Hindi and English.
 */
enum class TextFont(val label: String, val file: String? = null, val weight: Int = 0) {
    DEFAULT("Default"),
    POPPINS("Poppins", "fonts/Poppins-ExtraBold.ttf"),
    BALOO("Round", "fonts/Baloo2.ttf", 800),
    TEKO("Tall", "fonts/Teko.ttf", 600),
    KHAND("Khand", "fonts/Khand-Bold.ttf"),
    KALAM("Marker", "fonts/Kalam-Bold.ttf"),
    AMITA("Script", "fonts/Amita-Bold.ttf"),
    ROZHA("Classic", "fonts/RozhaOne-Regular.ttf"),
    YATRA("Desi", "fonts/YatraOne-Regular.ttf"),
    MODAK("Bubble", "fonts/Modak-Regular.ttf"),
}

/** How the letters are drawn. "Effect colour" is the outline, box, glow or shadow colour. */
enum class TextStyle(val label: String) {
    PLAIN("Plain"),
    OUTLINE("Outline"),
    DOUBLE("Sticker"),
    SHADOW("Shadow"),
    BOX("Box"),
    LINES("Label"),
    NEON("Neon"),
    GRADIENT("Gradient"),
    THREE_D("3D"),
}

enum class TextIn(val label: String) {
    NONE("None"),
    FADE("Fade"),
    SLIDE_UP("Slide up"),
    POP("Pop"),
    SLIDE_LEFT("Slide left"),
    SLIDE_RIGHT("Slide right"),
    ZOOM("Zoom"),
    TYPEWRITER("Typewriter"),
    BOUNCE("Bounce"),
    SPIN("Spin"),
}

enum class TextOut(val label: String) {
    NONE("None"),
    FADE("Fade"),
    DROP("Drop"),
    SLIDE_LEFT("Slide left"),
    SHRINK("Shrink"),
    GROW("Grow"),
}

/** Movement that repeats for as long as the text is on screen. */
enum class TextLoop(val label: String) {
    NONE("None"),
    PULSE("Pulse"),
    SHAKE("Shake"),
    FLOAT("Float"),
    SWING("Swing"),
    BLINK("Blink"),
}

/** Letter size compared with the video width. */
const val MIN_TEXT_SIZE = 0.03f
const val MAX_TEXT_SIZE = 0.3f
const val DEFAULT_TEXT_SIZE = 0.075f

/** The centre of a text is kept this far inside the frame (1 is the edge). */
const val MAX_TEXT_PLACE = 0.95f

/** Text drawn over the video between two times on the timeline. */
data class TextLayer(
    val id: Long,
    val text: String,
    val startMs: Long,
    val endMs: Long,
    /** Centre of the text: -1 is the left / bottom edge, 1 the right / top edge. */
    val x: Float = 0f,
    val y: Float = TextPosition.BOTTOM.y,
    val size: Float = DEFAULT_TEXT_SIZE,
    /** Degrees, clockwise. */
    val rotation: Float = 0f,
    val font: TextFont = TextFont.DEFAULT,
    val style: TextStyle = TextStyle.OUTLINE,
    val color: Int = WHITE,
    val effectColor: Int = BLACK,
    val animIn: TextIn = TextIn.FADE,
    val animOut: TextOut = TextOut.FADE,
    val loop: TextLoop = TextLoop.NONE,
)

/** A ready-made look: one tap sets font, style, colours, size and animation. */
data class TextTemplate(
    val label: String,
    val font: TextFont,
    val style: TextStyle,
    val color: Int,
    val effectColor: Int,
    val size: Float,
    val animIn: TextIn,
    val animOut: TextOut = TextOut.FADE,
    val loop: TextLoop = TextLoop.NONE,
)

private fun rgb(value: Long): Int = (0xFF000000L or value).toInt()

val TEXT_TEMPLATES = listOf(
    TextTemplate("Title", TextFont.POPPINS, TextStyle.OUTLINE, WHITE, BLACK, 0.11f, TextIn.POP),
    TextTemplate(
        "Subtitle", TextFont.DEFAULT, TextStyle.BOX, WHITE, 0xA6000000.toInt(), 0.06f, TextIn.FADE
    ),
    TextTemplate(
        "Neon", TextFont.BALOO, TextStyle.NEON, WHITE, rgb(0xFF2D95), 0.11f, TextIn.ZOOM,
        loop = TextLoop.PULSE
    ),
    TextTemplate(
        "Vlog", TextFont.KALAM, TextStyle.SHADOW, rgb(0xFFD60A), BLACK, 0.1f, TextIn.SLIDE_LEFT,
        TextOut.SLIDE_LEFT, TextLoop.FLOAT
    ),
    TextTemplate(
        "Shayari", TextFont.AMITA, TextStyle.SHADOW, WHITE, BLACK, 0.09f, TextIn.TYPEWRITER
    ),
    TextTemplate(
        "Desi", TextFont.YATRA, TextStyle.THREE_D, rgb(0xFFD60A), rgb(0xC1121F), 0.11f,
        TextIn.BOUNCE, TextOut.SHRINK
    ),
    TextTemplate(
        "Sticker", TextFont.MODAK, TextStyle.DOUBLE, rgb(0xFF4D8D), WHITE, 0.13f, TextIn.BOUNCE,
        TextOut.GROW, TextLoop.SWING
    ),
    TextTemplate(
        "Gold", TextFont.ROZHA, TextStyle.GRADIENT, rgb(0xFFF3B0), rgb(0xD4A017), 0.11f,
        TextIn.FADE
    ),
    TextTemplate(
        "News", TextFont.KHAND, TextStyle.LINES, WHITE, rgb(0xD00000), 0.085f, TextIn.SLIDE_RIGHT,
        TextOut.SLIDE_LEFT
    ),
    TextTemplate(
        "Shake", TextFont.TEKO, TextStyle.OUTLINE, WHITE, rgb(0xFF3B30), 0.15f, TextIn.POP,
        loop = TextLoop.SHAKE
    ),
)

fun TextLayer.using(template: TextTemplate): TextLayer = copy(
    font = template.font,
    style = template.style,
    color = template.color,
    effectColor = template.effectColor,
    size = template.size,
    animIn = template.animIn,
    animOut = template.animOut,
    loop = template.loop,
)

/** Black or white, whichever stands out against the colour. */
fun contrastOf(color: Int): Int {
    val brightness = (color shr 16 and 255) + (color shr 8 and 255) + (color and 255)
    return if (brightness < 200) WHITE else BLACK
}

/** An effect in the same colour as the letters would be invisible, so it is swapped. */
private fun TextLayer.readable(): TextLayer =
    if (effectColor == color) copy(effectColor = contrastOf(color)) else this

/** Glow and gradient need a lively second colour, so black or white is swapped for pink. */
fun TextLayer.withStyle(style: TextStyle): TextLayer {
    val lively = style == TextStyle.NEON || style == TextStyle.GRADIENT
    val dull = effectColor == BLACK || effectColor == WHITE
    val effect = if (lively && dull) rgb(0xFF2D95) else effectColor
    return copy(style = style, effectColor = effect).readable()
}

fun TextLayer.withColor(color: Int): TextLayer = copy(color = color).readable()

/** The result of dragging (dx, dy), pinching (zoom) and twisting (turn) a text. */
fun TextLayer.moved(dx: Float, dy: Float, zoom: Float, turn: Float): TextLayer = copy(
    x = (x + dx).coerceIn(-MAX_TEXT_PLACE, MAX_TEXT_PLACE),
    y = (y + dy).coerceIn(-MAX_TEXT_PLACE, MAX_TEXT_PLACE),
    size = (size * zoom).coerceIn(MIN_TEXT_SIZE, MAX_TEXT_SIZE),
    rotation = (rotation + turn + 540f) % 360f - 180f,
)

private val marks = listOf(
    Character.NON_SPACING_MARK.toInt(),
    Character.COMBINING_SPACING_MARK.toInt(),
    Character.ENCLOSING_MARK.toInt(),
)

private const val HINDI_VIRAMA = 0x094D
private const val ZERO_WIDTH_JOINER = 0x200D

/** Where each visible letter ends. Joined Hindi letters and emoji count as one. */
fun letterEnds(text: String): List<Int> {
    val ends = mutableListOf<Int>()
    var index = 0
    var previous = 0
    var halfFlag = false
    while (index < text.length) {
        val code = text.codePointAt(index)
        val flag = code in 0x1F1E6..0x1F1FF
        val joins = ends.isNotEmpty() && (
            Character.getType(code) in marks ||
                code == ZERO_WIDTH_JOINER || code == 0x200C ||
                code in 0x1F3FB..0x1F3FF ||
                previous == ZERO_WIDTH_JOINER ||
                (previous == HINDI_VIRAMA && Character.isLetter(code)) ||
                (flag && halfFlag)
            )
        halfFlag = flag && !halfFlag
        index += Character.charCount(code)
        if (joins) ends[ends.lastIndex] = index else ends.add(index)
        previous = code
    }
    return ends
}
