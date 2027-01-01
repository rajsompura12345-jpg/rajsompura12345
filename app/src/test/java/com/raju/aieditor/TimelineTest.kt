package com.raju.aieditor

import com.raju.aieditor.edit.CanvasRatio
import com.raju.aieditor.edit.Clip
import com.raju.aieditor.edit.History
import com.raju.aieditor.edit.Look
import com.raju.aieditor.edit.TextAnimation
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
        val layer = TextLayer(1, "hi", 1000, 3000, animation = TextAnimation.FADE)
        assertEquals(0f, textLook(layer, 999).alpha, 0f)
        assertEquals(0f, textLook(layer, 3000).alpha, 0f)
        assertEquals(0.5f, textLook(layer, 1150).alpha, 0.001f)
        assertEquals(1f, textLook(layer, 2000).alpha, 0f)
        assertEquals(1f, textLook(layer.copy(animation = TextAnimation.POP), 2000).scale, 0.001f)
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
