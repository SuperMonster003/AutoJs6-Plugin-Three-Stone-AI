package io.github.supermonster003.autojs6.plugin.threestoneai

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.ScrollView

/** Where the messages list goes when its height changes (roadmap D231, P6-3c). */
internal object MessagesResizePolicy {
    fun isNearBottom(scrollY: Int, height: Int, content: Int, threshold: Int): Boolean =
        content - height - scrollY <= threshold

    /**
     * The position after the height went from [oldHeight] to [height] with [content] in the list now: its end when
     * [toBottom], otherwise the one that keeps the same line at the lower edge.
     */
    fun position(scrollY: Int, oldHeight: Int, height: Int, content: Int, toBottom: Boolean): Int {
        val maximum = (content - height).coerceAtLeast(0)
        return if (toBottom) maximum else (scrollY + oldHeight - height).coerceIn(0, maximum)
    }
}

/**
 * The messages of a chat. A plain [ScrollView] keeps its top line when its height changes, so the keyboard, a growing
 * composer or the voice status bar cover the end of the conversation, and the chat no longer counts as being at the
 * bottom and stops following the reply. This one keeps its lower edge instead when it was at the bottom or on the way
 * there, in the same layout pass: an animation would show the end covered first. A list scrolled back stays (D231).
 */
@SuppressLint("ViewConstructor")
internal class ChatMessagesScrollView(
    context: Context,
    private val nearBottomPixels: Int,
    /** Whether a height change may move the list; with "follow streaming output" off it never moves on its own. */
    private val keepsBottom: () -> Boolean,
) : ScrollView(context) {
    private class Resize(val scrollY: Int, val oldHeight: Int, val toBottom: Boolean)

    private var resize: Resize? = null
    private var pendingScrolls = 0
    private var bottomOnLayout = false
    private var bottomTarget = NO_TARGET
    private var bottomDeadline = 0L
    private var lastScrollAt = 0L
    private var lastScrollDown = false
    private var placing = false

    /** Whether the end of the conversation is in view, or nearly so. */
    val isNearBottom: Boolean
        get() = isNearBottom(height)

    /** At the bottom or on the way there: what a reply being generated is followed by. */
    val isFollowing: Boolean
        get() = isNearBottom || isScrollingToBottom

    private val isScrollingToBottom: Boolean
        get() = pendingScrolls > 0 || bottomOnLayout ||
            (bottomTarget != NO_TARGET && SystemClock.uptimeMillis() < bottomDeadline)

    /** Moved by a finger, a fling or a smooth scroll just now, not by this class. */
    private val isMoving: Boolean
        get() = SystemClock.uptimeMillis() - lastScrollAt < MOVING_MILLIS

    private val content: View?
        get() = getChildAt(0)

    private fun isNearBottom(height: Int): Boolean {
        val content = content ?: return true
        return MessagesResizePolicy.isNearBottom(scrollY, height, content.height, nearBottomPixels)
    }

    /**
     * Scrolls to the end once the pending layout is done. A layout still pending then belongs to a chat that is not
     * in front (a stopped screen is not laid out) or to a chunk that came right after: the end is only known with it.
     */
    fun scrollToBottom() {
        pendingScrolls++
        post {
            pendingScrolls--
            val content = content ?: return@post
            if (isLayoutRequested) {
                bottomOnLayout = true
                return@post
            }
            val target = (content.height - height).coerceAtLeast(0)
            bottomTarget = target
            bottomDeadline = SystemClock.uptimeMillis() + SMOOTH_SCROLL_MILLIS
            smoothScrollTo(0, target)
            if (scrollY >= target) bottomTarget = NO_TARGET
        }
    }

    /** Goes to [y] at once; a fling or a smooth scroll under way would pull the list back, so it ends there. */
    fun jumpTo(y: Int) {
        val running = isMoving || bottomTarget != NO_TARGET
        bottomTarget = NO_TARGET
        placed {
            scrollTo(0, y)
            if (running) smoothScrollTo(0, y)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // The content still has the height of the last layout here, so this is what was shown before the change.
        val awayFromBottom = isMoving && !lastScrollDown
        if (oldh > 0 && keepsBottom() && (isScrollingToBottom || (isNearBottom(oldh) && !awayFromBottom))) {
            // Another width wraps every message anew: no line of the old layout to keep, only the end.
            resize = Resize(scrollY, oldh, toBottom = isScrollingToBottom || w != oldw)
            // The messages follow the new width in a layout of their own.
            if (w != oldw) scrollToBottom()
        }
        placed { super.onSizeChanged(w, h, oldw, oldh) }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        placed { super.onLayout(changed, l, t, r, b) }
        val pending = resize
        val toBottom = bottomOnLayout || pending?.toBottom == true
        resize = null
        bottomOnLayout = false
        if (pending == null && !toBottom) return
        val content = content ?: return
        jumpTo(
            MessagesResizePolicy.position(
                scrollY = pending?.scrollY ?: scrollY,
                oldHeight = pending?.oldHeight ?: height,
                height = height,
                content = content.height,
                toBottom = toBottom,
            ),
        )
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        if (!placing) {
            lastScrollAt = SystemClock.uptimeMillis()
            lastScrollDown = t > oldt
            // Arrived, or something else moves the list now.
            if (t >= bottomTarget || t < oldt) bottomTarget = NO_TARGET
        }
        super.onScrollChanged(l, t, oldl, oldt)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        // A finger on the list ends the smooth scroll, see ScrollView.
        if (event.actionMasked == MotionEvent.ACTION_DOWN) bottomTarget = NO_TARGET
        return super.dispatchTouchEvent(event)
    }

    private inline fun placed(action: () -> Unit) {
        val outer = placing
        placing = true
        try {
            action()
        } finally {
            placing = outer
        }
    }

    private companion object {
        const val NO_TARGET = -1

        /** ScrollView's smooth scroll takes 250 ms; a few frames more for a slow device. */
        const val SMOOTH_SCROLL_MILLIS = 400L
        const val MOVING_MILLIS = 64L
    }
}
