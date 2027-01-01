package com.raju.aieditor

import com.raju.aieditor.edit.CanvasRatio
import com.raju.aieditor.edit.Clip
import com.raju.aieditor.edit.History
import com.raju.aieditor.edit.Look
import com.raju.aieditor.edit.BLACK
import com.raju.aieditor.edit.MAX_TEXT_PLACE
import com.raju.aieditor.edit.MAX_TEXT_SIZE
import com.raju.aieditor.edit.TEXT_TEMPLATES
import com.raju.aieditor.edit.TextIn
import com.raju.aieditor.edit.TextLoop
import com.raju.aieditor.edit.TextStyle
import com.raju.aieditor.edit.WHITE
import com.raju.aieditor.edit.letterEnds
import com.raju.aieditor.edit.moved
import com.raju.aieditor.edit.withColor
import com.raju.aieditor.edit.withStyle
import com.raju.aieditor.edit.TextLayer
import com.raju.aieditor.edit.Transition
import com.raju.aieditor.edit.lookAt
import com.raju.aieditor.edit.textLook
import com.raju.aieditor.edit.Project
import com.raju.aieditor.edit.duplicate
import com.raju.aieditor.edit.locate
import com.raju.aieditor.edit.move
import com.raju.aieditor.edit.splitAt
import com.raju.aieditor.edit.totalMs
import com.raju.aieditor.edit.trim
import com.raju.aieditor.edit.without
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class TimelineTest {
    private val a = Clip(1, "a", "a", 3000)
    private val b = Clip(2, "b", "b", 2000)
    private val clips = listOf(a, b)

    @Test
    fun splitKeepsTotalLengthAndUsesSourceTimes() {
        val result = clips.splitAt(1000)
        assertEquals(3, result.size)
        assertEquals(5000L, result.totalMs())
        assertEquals(0L to 1000L, result[0].startMs to result[0].endMs)
        assertEquals(1000L to 3000L, result[1].startMs to result[1].endMs)
        assertEquals(3L, result[1].id)
    }

    @Test
    fun splitNearAnEdgeDoesNothing() {
        assertEquals(clips, clips.splitAt(0))
        assertEquals(clips, clips.splitAt(2950))
        assertEquals(clips, clips.splitAt(5000))
    }

    @Test
    fun locateFindsTheClipAtTheBoundary() {
        assertEquals(1 to 0L, clips.locate(3000))
        assertEquals(1 to 2000L, clips.locate(99999))
        assertNull(emptyList<Clip>().locate(0))
    }

    @Test
    fun trimStaysInsideTheSourceVideo() {
        val result = clips.trim(1, -500, 9999)
        assertEquals(0L to 3000L, result[0].startMs to result[0].endMs)
        val tiny = clips.trim(1, 2990, 2990)
        assertEquals(2800L to 3000L, tiny[0].startMs to tiny[0].endMs)
    }

    @Test
    fun moveDuplicateDelete() {
        assertEquals(listOf(b, a), clips.move(2, -1))
        assertEquals(clips, clips.move(1, -1))
        assertEquals(listOf(1L, 3L, 2L), clips.duplicate(1).map { it.id })
        assertEquals(listOf(b), clips.without(1))
    }

    @Test
    fun undoAndRedo() {
        val history = History()
        val empty = Project()
        val full = Project(clips = clips)
        history.record(empty)
        assertEquals(empty, history.undo(full))
        assertEquals(full, history.redo(empty))
        assertNull(history.redo(full))
    }

    @Test
    fun splitKeepsTheTransitionAtTheEnd() {
        val faded = listOf(a.copy(transition = Transition.ZOOM))
        val result = faded.splitAt(1000)
        assertEquals(Transition.NONE, result[0].transition)
        assertEquals(Transition.ZOOM, result[1].transition)
    }

    @Test
    fun transitionsOnlyActNearTheEdges() {
        val middle = lookAt(1000, 2000, Transition.FADE_BLACK, Transition.SLIDE)
        assertEquals(Look(), middle)
        assertEquals(1f, lookAt(0, 2000, Transition.FADE_BLACK, Transition.NONE).black, 0.001f)
        assertEquals(1f, lookAt(2000, 2000, Transition.NONE, Transition.FADE_WHITE).white, 0.001f)
        assertEquals(1.35f, lookAt(0, 2000, Transition.ZOOM, Transition.NONE).scale, 0.001f)
        assertEquals(-1.9f, lookAt(2000, 2000, Transition.NONE, Transition.SLIDE).shiftX, 0.001f)
    }

    @Test
    fun textShowsOnlyInItsTime() {
        val layer = TextLayer(1, "hi", 1000, 3000)
        assertEquals(0f, textLook(layer, 999).alpha, 0f)
        assertEquals(0f, textLook(layer, 3000).alpha, 0f)
        assertEquals(0.5f, textLook(layer, 1150).alpha, 0.001f)
        assertEquals(1f, textLook(layer, 2000).alpha, 0f)
        assertEquals(1f, textLook(layer.copy(animIn = TextIn.POP), 2000).scale, 0.001f)
    }

    @Test
    fun joinedHindiLettersCountAsOne() {
        assertEquals(3, letterEnds("नमस्ते").size)
        assertEquals(2, letterEnds("क्षमा").size)
        assertEquals(4, letterEnds("Hi \uD83D\uDC4D\uD83C\uDFFD").size)
        assertEquals(0, letterEnds("").size)
        assertEquals("नमस्ते".length, letterEnds("नमस्ते").last())
    }

    @Test
    fun textAnimationsEndWhereTheTextWasPlaced() {
        TextIn.entries.forEach { kind ->
            val layer = TextLayer(1, "Raju", 0, 5000, x = 0.2f, y = 0.1f, animIn = kind)
            val settled = textLook(layer, 3000)
            assertEquals("$kind", 0.2f, settled.x, 0.001f)
            assertEquals("$kind", 0.1f, settled.y, 0.001f)
            assertEquals("$kind", 1f, settled.scale, 0.001f)
            assertEquals("$kind", 1f, settled.alpha, 0.001f)
            assertEquals("$kind", 1f, settled.typed, 0.001f)
            assertEquals("$kind", 0f, settled.rotation, 0.001f)
        }
        val typing = TextLayer(1, "abcdefghij", 0, 5000, animIn = TextIn.TYPEWRITER)
        assertEquals(0f, textLook(typing, 0).typed, 0.001f)
        assertEquals(0.5f, textLook(typing, 450).typed, 0.001f)
        val sliding = TextLayer(1, "a", 0, 5000, x = 0.9f, animIn = TextIn.SLIDE_LEFT)
        assertEquals("stays inside the frame", 1f, textLook(sliding, 0).x, 0.001f)
    }

    @Test
    fun repeatingMovementKeepsMoving() {
        val swing = TextLayer(1, "a", 0, 5000, loop = TextLoop.SWING)
        assertEquals(7f, textLook(swing, 1250).rotation, 0.01f)
        val pulse = TextLayer(1, "a", 0, 5000, loop = TextLoop.PULSE)
        assertTrue(textLook(pulse, 1167).scale > 1.07f)
    }

    @Test
    fun draggingAndPinchingStayWithinLimits() {
        val layer = TextLayer(1, "a", 0, 1000, x = 0f, y = 0f, size = 0.1f)
        val far = layer.moved(5f, -5f, 10f, 200f)
        assertEquals(MAX_TEXT_PLACE, far.x, 0f)
        assertEquals(-MAX_TEXT_PLACE, far.y, 0f)
        assertEquals(MAX_TEXT_SIZE, far.size, 0f)
        assertEquals(-160f, far.rotation, 0.001f)
        assertEquals(0f, layer.moved(0.1f, 0f, 1f, 0f).rotation, 0f)
    }

    @Test
    fun effectNeverHasTheSameColourAsTheLetters() {
        val black = TextLayer(1, "a", 0, 1000).withColor(BLACK)
        assertEquals(WHITE, black.effectColor)
        val neon = TextLayer(1, "a", 0, 1000).withStyle(TextStyle.NEON)
        assertTrue(neon.effectColor != neon.color && neon.effectColor != BLACK)
        TEXT_TEMPLATES.forEach { assertTrue(it.label, it.color != it.effectColor) }
    }

    @Test
    fun exportSizes() {
        assertEquals(1080 to 1920, CanvasRatio.PORTRAIT.outputSize(1080))
        assertEquals(1920 to 1080, CanvasRatio.LANDSCAPE.outputSize(1080))
        assertEquals(1080 to 1080, CanvasRatio.SQUARE.outputSize(1080))
        assertEquals(1080 to 1350, CanvasRatio.FEED.outputSize(1080))
        assertEquals(2160 to 3840, CanvasRatio.PORTRAIT.outputSize(2160))
    }
}
