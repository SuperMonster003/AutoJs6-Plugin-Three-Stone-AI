package io.github.supermonster003.autojs6.plugin.threestoneai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagesResizePolicyTest {
    @Test
    fun nearBottomIsMeasuredWithTheHeightBeforeTheChange() {
        assertTrue(MessagesResizePolicy.isNearBottom(scrollY = 4_000, height = 1_900, content = 5_900, threshold = 250))
        assertTrue(MessagesResizePolicy.isNearBottom(scrollY = 3_750, height = 1_900, content = 5_900, threshold = 250))
        assertFalse(MessagesResizePolicy.isNearBottom(scrollY = 3_749, height = 1_900, content = 5_900, threshold = 250))
        // The keyboard takes far more than the threshold: with the new height the same place is not near the bottom.
        assertFalse(MessagesResizePolicy.isNearBottom(scrollY = 4_000, height = 900, content = 5_900, threshold = 250))
    }

    @Test
    fun theLineAtTheLowerEdgeStaysThere() {
        // The keyboard opens over the end, then closes.
        assertEquals(5_000, position(scrollY = 4_000, oldHeight = 1_900, height = 900, content = 5_900))
        assertEquals(4_000, position(scrollY = 5_000, oldHeight = 900, height = 1_900, content = 5_900))
        // Not quite at the end: the distance to it stays the same.
        assertEquals(4_900, position(scrollY = 3_900, oldHeight = 1_900, height = 900, content = 5_900))
    }

    @Test
    fun aConversationShorterThanTheListStaysAtItsTop() {
        assertEquals(0, position(scrollY = 0, oldHeight = 1_900, height = 900, content = 900))
        // It no longer fits once the keyboard is open: its end is shown.
        assertEquals(300, position(scrollY = 0, oldHeight = 1_900, height = 900, content = 1_200))
        assertEquals(0, position(scrollY = 300, oldHeight = 900, height = 1_900, content = 1_900))
    }

    @Test
    fun aScrollToTheBottomUnderWayEndsAtTheNewBottom() {
        assertEquals(5_500, position(scrollY = 3_000, oldHeight = 1_900, height = 900, content = 6_400, toBottom = true))
        assertEquals(0, position(scrollY = 0, oldHeight = 900, height = 1_900, content = 1_900, toBottom = true))
    }

    private fun position(scrollY: Int, oldHeight: Int, height: Int, content: Int, toBottom: Boolean = false): Int =
        MessagesResizePolicy.position(scrollY, oldHeight, height, content, toBottom)
}
