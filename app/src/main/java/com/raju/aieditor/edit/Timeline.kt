package com.raju.aieditor.edit

/*
 * Timeline rules in plain Kotlin (no Android), so they can be unit tested.
 * A clip only remembers which part of the original video to use.
 * The original file is never changed.
 */

const val MIN_CLIP_MS = 200L

/** Effect used where a clip ends and the next one begins. */
enum class Transition(val label: String) {
    NONE("None"),
    FADE_BLACK("Fade black"),
    FADE_WHITE("Flash white"),
    ZOOM("Zoom"),
    SLIDE("Slide"),
}

/** y is the height on screen: 1 is the top edge, -1 the bottom edge. */
enum class TextPosition(val label: String, val y: Float) {
    TOP("Top", 0.65f),
    MIDDLE("Middle", 0f),
    BOTTOM("Bottom", -0.65f),
}

/** fraction is the letter size compared with the video width. */
enum class TextSize(val label: String, val fraction: Float) {
    SMALL("Small", 0.05f),
    MEDIUM("Medium", 0.075f),
    LARGE("Large", 0.11f),
}

enum class TextAnimation(val label: String) {
    NONE("None"),
    FADE("Fade"),
    SLIDE_UP("Slide up"),
    POP("Pop"),
}

const val WHITE = -1 // 0xFFFFFFFF

/** Text drawn over the video between two times on the timeline. */
data class TextLayer(
    val id: Long,
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val position: TextPosition = TextPosition.BOTTOM,
    val size: TextSize = TextSize.MEDIUM,
    val color: Int = WHITE,
    val animation: TextAnimation = TextAnimation.FADE,
)

/** One background song for the whole video. It repeats if the video is longer. */
data class Music(
    val uri: String,
    val name: String,
    val durationMs: Long,
    val startMs: Long = 0L,
    val volume: Float = 0.8f,
)

data class Clip(
    val id: Long,
    val uri: String,
    val name: String,
    val sourceDurationMs: Long,
    val startMs: Long = 0L,
    val endMs: Long = sourceDurationMs,
    val transition: Transition = Transition.NONE,
) {
    val durationMs: Long get() = endMs - startMs
}

enum class CanvasRatio(val label: String, private val w: Int, private val h: Int) {
    PORTRAIT("9:16", 9, 16),
    LANDSCAPE("16:9", 16, 9),
    SQUARE("1:1", 1, 1),
    FEED("4:5", 4, 5);

    val value: Float get() = w.toFloat() / h

    /** Width and height in pixels. shortSide is 1080 for 1080p and 2160 for 4K. */
    fun outputSize(shortSide: Int): Pair<Int, Int> =
        if (w <= h) shortSide to shortSide * h / w else shortSide * w / h to shortSide
}

data class Project(
    val clips: List<Clip> = emptyList(),
    val ratio: CanvasRatio = CanvasRatio.PORTRAIT,
    /** true: crop to fill the frame. false: fit inside with black bars. */
    val fill: Boolean = false,
    val texts: List<TextLayer> = emptyList(),
    val music: Music? = null,
    /** Loudness of the sound recorded in the videos, 0 to 1. */
    val videoVolume: Float = 1f,
)

fun List<Clip>.totalMs(): Long = sumOf { it.durationMs }

fun List<Clip>.startOf(index: Int): Long = take(index).sumOf { it.durationMs }

fun List<Clip>.nextId(): Long = (maxOfOrNull { it.id } ?: 0L) + 1

/** Which clip is at this timeline position, and how far inside it. */
fun List<Clip>.locate(positionMs: Long): Pair<Int, Long>? {
    if (isEmpty()) return null
    var remaining = positionMs.coerceIn(0L, totalMs())
    forEachIndexed { index, clip ->
        if (remaining < clip.durationMs) return index to remaining
        remaining -= clip.durationMs
    }
    return lastIndex to last().durationMs
}

/** Cuts the clip under positionMs into two. Does nothing if a piece would be too short. */
fun List<Clip>.splitAt(positionMs: Long): List<Clip> {
    val (index, offset) = locate(positionMs) ?: return this
    val clip = this[index]
    if (offset < MIN_CLIP_MS || clip.durationMs - offset < MIN_CLIP_MS) return this
    val cut = clip.startMs + offset
    return toMutableList().also {
        // The old transition stays at the end, which now belongs to the second piece.
        it[index] = clip.copy(endMs = cut, transition = Transition.NONE)
        it.add(index + 1, clip.copy(id = nextId(), startMs = cut))
    }
}

fun List<Clip>.trim(id: Long, startMs: Long, endMs: Long): List<Clip> = map { clip ->
    if (clip.id != id) {
        clip
    } else {
        val length = clip.sourceDurationMs
        val start = startMs.coerceIn(0L, (length - MIN_CLIP_MS).coerceAtLeast(0L))
        val end = endMs.coerceIn((start + MIN_CLIP_MS).coerceAtMost(length), length)
        clip.copy(startMs = start, endMs = end)
    }
}

fun List<Clip>.without(id: Long): List<Clip> = filterNot { it.id == id }

/** by = -1 moves the clip earlier, +1 later. */
fun List<Clip>.move(id: Long, by: Int): List<Clip> {
    val from = indexOfFirst { it.id == id }
    val to = from + by
    if (from < 0 || to !in indices) return this
    return toMutableList().also { it.add(to, it.removeAt(from)) }
}

fun List<Clip>.duplicate(id: Long): List<Clip> {
    val index = indexOfFirst { it.id == id }
    if (index < 0) return this
    return toMutableList().also { it.add(index + 1, this[index].copy(id = nextId())) }
}

/** Undo and redo. */
class History(private val limit: Int = 50) {
    private val past = ArrayDeque<Project>()
    private val future = ArrayDeque<Project>()

    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    fun record(previous: Project) {
        past.addLast(previous)
        if (past.size > limit) past.removeFirst()
        future.clear()
    }

    fun undo(current: Project): Project? {
        val previous = past.removeLastOrNull() ?: return null
        future.addLast(current)
        return previous
    }

    fun redo(current: Project): Project? {
        val next = future.removeLastOrNull() ?: return null
        past.addLast(current)
        return next
    }
}
