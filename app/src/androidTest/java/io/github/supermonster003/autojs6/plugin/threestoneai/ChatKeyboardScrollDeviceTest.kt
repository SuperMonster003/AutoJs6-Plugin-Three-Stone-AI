package io.github.supermonster003.autojs6.plugin.threestoneai

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.ScrollView
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ChatTestEnvironment
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ChatTestEnvironment.Companion.composer
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ChatTestEnvironment.Companion.mic
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ChatTestEnvironment.Companion.views
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ChatTestEnvironment.Companion.waitUntil
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.FakeSpeechEngine
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.SpeechDeviceProbe
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.SpeechDeviceReport
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.SpeechDeviceState
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.VoicePhase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Roadmap P6-3c (R1): the transcript stays at its end when the keyboard, the composer or a sheet over the chat changes
 * its height, and keeps following the reply; a transcript scrolled back to its history does not move. The keyboard is
 * the device's own, the recognizer sheet is the fake one of the test APK, the target is scripted and the engine silent.
 */
class ChatKeyboardScrollDeviceTest {
    private lateinit var environment: ChatTestEnvironment
    private var hardKeyboardSetting: String? = null

    @Before
    fun setUp() {
        environment = ChatTestEnvironment()
        follow(true)
        FakeSpeechEngine.install()
        FakeSpeechEngine.utteranceMillis = 40L
        SpeechDeviceProbe.stateOverride = SpeechDeviceState(
            macawRecognizer = false,
            anyRecognizer = true,
            macawTtsEngine = false,
            anyTtsEngine = true,
        )
        // An emulator has a hardware keyboard; without this its soft keyboard stays hidden.
        val shown = environment.shell("settings get secure $SHOW_IME_WITH_HARD_KEYBOARD").trim()
        if (shown != "1") {
            environment.shell("settings put secure $SHOW_IME_WITH_HARD_KEYBOARD 1")
            hardKeyboardSetting = shown
        }
    }

    @After
    fun tearDown() {
        hardKeyboardSetting?.let { value ->
            environment.shell(
                if (value == "null") {
                    "settings delete secure $SHOW_IME_WITH_HARD_KEYBOARD"
                } else {
                    "settings put secure $SHOW_IME_WITH_HARD_KEYBOARD $value"
                },
            )
        }
        FakeSpeechEngine.uninstall()
        environment.backend.release()
        environment.close()
    }

    @Test
    fun theKeyboardDoesNotCoverTheLastMessage() {
        environment.launchChat().use { scenario ->
            fill(scenario)
            val before = settle(scenario)
            assertEquals("The conversation starts at its end: $before", 0, before.remaining)

            val opening = recordFrames(scenario) { showKeyboard(scenario) }
            val shown = settle(scenario)
            assertKeyboardTakesHeight(before, shown)
            assertTrue("The last message is in view: $before -> $shown", shown.lastMessageInView)
            assertEquals("The list is at its end: $before -> $shown", 0, shown.remaining)
            assertFalse("No button to the end: $shown", shown.button)
            // The list moves together with its height, not after it: no frame leaves the end behind.
            assertEquals("Frames while the keyboard opens: $opening", 0, opening.maxOf { it.remaining })

            val closing = recordFrames(scenario) { hideKeyboard(scenario) }
            val hidden = settle(scenario)
            assertEquals("The list has its height back", before.height, hidden.height)
            assertEquals("The list is still at its end: $shown -> $hidden", 0, hidden.remaining)
            assertTrue("The last message is in view: $hidden", hidden.lastMessageInView)
            assertEquals("Frames while the keyboard closes: $closing", 0, closing.maxOf { it.remaining })
            SpeechDeviceReport.receipt(
                "chat-scroll-keyboard",
                mapOf(
                    "keyboardPixels" to before.height - shown.height,
                    "framesOpening" to opening.size,
                    "framesClosing" to closing.size,
                ),
            )
        }
    }

    @Test
    fun aVoiceRoundWithTheKeyboardOpenKeepsTheReplyInView() {
        val backend = environment.backend
        environment.launchChat().use { scenario ->
            fill(scenario)
            // As in the recording of the report: the keyboard is open over a draft.
            scenario.onActivity { activity -> composer(activity).setText("A draft") }
            showKeyboard(scenario)
            settle(scenario)
            backend.reply = paragraphs("Spoken reply", 12)
            backend.chunkDelayMillis = 250L
            // The reply waits until the keyboard is back, however long that takes on a slow emulator.
            backend.pauseBeforeReply = true
            environment.script(
                Activity.RESULT_OK to "first question",
                Activity.RESULT_OK to "second question",
                Activity.RESULT_CANCELED to "",
                sheetMillis = SHEET_MILLIS,
            )
            val returned = ArrayList<Boolean>()
            var hidden = watchKeyboard(scenario)
            scenario.onActivity { activity -> assertTrue(mic(activity).performLongClick()) }
            for (round in 1..VOICE_ROUNDS) {
                waitUntil("the sheet of round $round hides the keyboard", SLOW_MILLIS) { hidden.get() }
                waitUntil("the question of round $round is sent") { backend.prompts.size == FILL_TURNS + round }
                returned += returnKeyboard(scenario)
                val question = settle(scenario)
                assertTrue("The question of round $round is in view: $question", question.remaining <= dp(NEAR_END_DP))
                hidden = watchKeyboard(scenario)
                backend.continueReply()
                followUntil(scenario, "round $round") { backend.completions == FILL_TURNS + round }
            }
            waitUntil("the conversation ends") {
                var phase = VoicePhase.LISTENING
                scenario.onActivity { activity -> phase = activity.currentVoicePhase }
                phase == VoicePhase.IDLE
            }
            returnKeyboard(scenario)
            val end = settle(scenario)
            assertTrue("The list is at its end: $end", end.remaining <= dp(NEAR_END_DP))
            assertFalse("No button to the end: $end", end.button)
            scenario.onActivity { activity ->
                assertEquals("A draft", composer(activity).text.toString())
                composer(activity).setText("")
            }
            SpeechDeviceReport.receipt(
                "chat-scroll-voice",
                mapOf("rounds" to VOICE_ROUNDS, "keyboardReturned" to returned.count { it }),
            )
        }
    }

    @Test
    fun aSheetOverAStreamingReplyDoesNotStopFollowing() {
        val backend = environment.backend
        environment.launchChat().use { scenario ->
            fill(scenario)
            // Longer than the case takes, however slow the device; it ends with the stop button.
            backend.reply = paragraphs("Streamed reply", 400)
            backend.chunkDelayMillis = 250L
            send(scenario, "a long question")
            showKeyboard(scenario)
            followFor(scenario, "the keyboard opened", 1_000L)
            val hidden = watchKeyboard(scenario)
            scenario.onActivity { activity -> environment.cover(activity, SHEET_MILLIS) }
            waitUntil("the sheet hides the keyboard", SLOW_MILLIS) { hidden.get() }
            waitUntil("the chat is in front again", SLOW_MILLIS) { focused(scenario) }
            val returned = returnKeyboard(scenario)
            followFor(scenario, "after the sheet", 3_000L)
            scenario.onActivity { activity ->
                assertTrue("The reply still streams", activity.generatingForTest)
                activity.window.decorView.findViewWithTag<View>(ChatViewTags.COMPOSER_SEND).performClick()
            }
            waitUntil("the reply is stopped") { lastReply(scenario)?.status == ChatMessageStatus.STOPPED }
            val end = settle(scenario)
            assertTrue("The list is at its end: $end", end.remaining <= dp(NEAR_END_DP))
            SpeechDeviceReport.receipt("chat-scroll-sheet", mapOf("keyboardReturned" to returned))
        }
    }

    @Test
    fun aScreenOverAStreamingReplyDoesNotStopFollowing() {
        val backend = environment.backend
        environment.launchChat().use { scenario ->
            fill(scenario)
            backend.reply = paragraphs("Streamed reply", 400)
            backend.chunkDelayMillis = 250L
            send(scenario, "a long question")
            showKeyboard(scenario)
            followFor(scenario, "the keyboard opened", 1_000L)
            // Other than under the sheet the chat is stopped here: it shows what the reply grew by only on its return.
            scenario.moveToState(Lifecycle.State.CREATED)
            val left = state(scenario)
            SystemClock.sleep(AWAY_MILLIS)
            scenario.moveToState(Lifecycle.State.RESUMED)
            waitUntil("the chat is in front again", SLOW_MILLIS) { focused(scenario) }
            val back = state(scenario)
            assertTrue("The reply grew meanwhile: $left -> $back", back.content - left.content > dp(2 * NEAR_END_DP))
            val returned = returnKeyboard(scenario)
            followFor(scenario, "after the other screen", 3_000L)
            scenario.onActivity { activity ->
                assertTrue("The reply still streams", activity.generatingForTest)
                activity.window.decorView.findViewWithTag<View>(ChatViewTags.COMPOSER_SEND).performClick()
            }
            waitUntil("the reply is stopped") { lastReply(scenario)?.status == ChatMessageStatus.STOPPED }
            val end = settle(scenario)
            assertTrue("The list is at its end: $end", end.remaining <= dp(NEAR_END_DP))
            SpeechDeviceReport.receipt("chat-scroll-screen", mapOf("keyboardReturned" to returned))
        }
    }

    @Test
    fun aListScrolledBackStaysWhereItIs() {
        val backend = environment.backend
        environment.launchChat().use { scenario ->
            fill(scenario)
            val end = settle(scenario)
            drag(scenario)
            val before = settle(scenario)
            assertTrue("Dragged back: $end -> $before", before.remaining > dp(NEAR_END_DP))
            assertTrue("The button to the end shows: $before", before.button)

            showKeyboard(scenario)
            val shown = settle(scenario)
            assertKeyboardTakesHeight(before, shown)
            assertEquals("The list does not move: $before -> $shown", before.scrollY, shown.scrollY)
            assertTrue("The button to the end shows: $shown", shown.button)
            hideKeyboard(scenario)
            val hidden = settle(scenario)
            assertEquals("The list does not move: $before -> $hidden", before.scrollY, hidden.scrollY)

            // Nor does a reply streaming under it, keyboard or not.
            backend.reply = paragraphs("Streamed reply", 8)
            // The drag fits between two chunks; one arriving in its first 96 dp would still scroll to the end.
            backend.chunkDelayMillis = 1_200L
            send(scenario, "a long question")
            waitUntil("the reply streams") { lastReply(scenario)?.text?.contains("paragraph 2.") == true }
            drag(scenario)
            val reading = settle(scenario, moving = true)
            assertTrue("Dragged back: $reading", reading.remaining > dp(NEAR_END_DP))
            showKeyboard(scenario)
            waitUntil("the reply completes", 20_000L) { backend.completions == FILL_TURNS + 1 }
            val after = settle(scenario)
            assertEquals("The list does not move: $reading -> $after", reading.scrollY, after.scrollY)
            assertTrue("The button to the end shows: $after", after.button)

            scenario.onActivity { activity -> button(activity).performClick() }
            waitUntil("the button goes to the end") { state(scenario).remaining == 0 }
            val bottom = settle(scenario)
            assertEquals("The list is at its end: $bottom", 0, bottom.remaining)
        }
    }

    @Test
    fun aComposerGrowingOverTheListKeepsItsEnd() {
        environment.launchChat().use { scenario ->
            fill(scenario)
            val before = settle(scenario)
            scenario.onActivity { activity -> composer(activity).setText(DRAFT) }
            val grown = settle(scenario)
            assertTrue("The composer takes height: $before -> $grown", grown.height < before.height)
            assertEquals("The list is at its end: $before -> $grown", 0, grown.remaining)
            scenario.onActivity { activity -> composer(activity).setText("") }
            assertEquals(0, settle(scenario).remaining)

            // The same in the middle of the scroll to a message just sent.
            environment.backend.reply = listOf("Answered.")
            send(scenario, "One more question")
            SystemClock.sleep(80L)
            scenario.onActivity { activity -> composer(activity).setText(DRAFT) }
            waitUntil("the reply completes") { lastReply(scenario)?.status == ChatMessageStatus.COMPLETE }
            val sent = settle(scenario)
            assertTrue("The reply is in view: $sent", sent.lastMessageInView)
            scenario.onActivity { activity -> composer(activity).setText("") }
        }
    }

    @Test
    fun withFollowingOffTheListDoesNotMove() {
        follow(false)
        val backend = environment.backend
        environment.launchChat().use { scenario ->
            fill(scenario)
            val before = settle(scenario)
            showKeyboard(scenario)
            val shown = settle(scenario)
            assertKeyboardTakesHeight(before, shown)
            assertEquals("The list does not move: $before -> $shown", before.scrollY, shown.scrollY)
            hideKeyboard(scenario)
            val hidden = settle(scenario)
            assertEquals("The list does not move: $before -> $hidden", before.scrollY, hidden.scrollY)

            backend.reply = paragraphs("Streamed reply", 16)
            backend.chunkDelayMillis = 250L
            send(scenario, "a long question")
            waitUntil("the reply streams") { lastReply(scenario)?.text?.contains("paragraph 6.") == true }
            val streaming = settle(scenario, moving = true)
            showKeyboard(scenario)
            waitUntil("the reply completes", 20_000L) { backend.completions == FILL_TURNS + 1 }
            val after = settle(scenario)
            assertEquals("The list does not follow: $streaming -> $after", streaming.scrollY, after.scrollY)
            assertTrue("The button to the end shows: $after", after.button)
        }
    }

    /** Sets "Follow streaming output automatically"; [ChatTestEnvironment.close] restores what the device had. */
    private fun follow(enabled: Boolean) {
        val settings = ChatUiSettingsStore(environment.context)
        settings.save(settings.load().copy(followStreamingOutput = enabled))
    }

    /** What the list shows; [remaining] is how far its end is below the viewport. */
    private data class ListState(
        val height: Int,
        val scrollY: Int,
        val content: Int,
        val lastMessageInView: Boolean,
        val button: Boolean,
    ) {
        val remaining: Int get() = content - height - scrollY
    }

    private fun state(activity: ChatActivity): ListState {
        val scroll = list(activity)
        val column = scroll.getChildAt(0) as ViewGroup
        val last: View? = column.getChildAt(column.childCount - 1)
        val top = (last?.top ?: 0) - scroll.scrollY
        val bottom = (last?.bottom ?: 0) - scroll.scrollY
        return ListState(
            height = scroll.height,
            scrollY = scroll.scrollY,
            content = column.height,
            lastMessageInView = last != null && top >= 0 && bottom <= scroll.height,
            button = button(activity).let { view -> view.isShown && view.alpha > 0f },
        )
    }

    private fun state(scenario: ActivityScenario<ChatActivity>): ListState {
        var state: ListState? = null
        scenario.onActivity { activity -> state = state(activity) }
        return checkNotNull(state)
    }

    private fun assertKeyboardTakesHeight(before: ListState, shown: ListState) = assertTrue(
        "The keyboard takes height: $before -> $shown",
        before.height - shown.height > dp(MINIMUM_KEYBOARD_DP),
    )

    /** The list once nothing moves any more; [moving] for a reply that keeps growing, where only its position counts. */
    private fun settle(scenario: ActivityScenario<ChatActivity>, moving: Boolean = false): ListState {
        var last = state(scenario)
        var since = SystemClock.uptimeMillis()
        val deadline = since + SETTLE_LIMIT_MILLIS
        while (SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(POLL_MILLIS)
            val now = state(scenario)
            val same = now.height == last.height && now.scrollY == last.scrollY && now.button == last.button &&
                (moving || now.content == last.content)
            if (!same) {
                last = now
                since = SystemClock.uptimeMillis()
            } else if (SystemClock.uptimeMillis() - since >= SETTLE_MILLIS) {
                return now
            }
        }
        throw AssertionError("The list keeps moving: $last")
    }

    /** Every frame drawn while [action] runs and the list settles after it. */
    private fun recordFrames(scenario: ActivityScenario<ChatActivity>, action: () -> Unit): List<ListState> {
        val frames = ArrayList<ListState>()
        var listener: ViewTreeObserver.OnPreDrawListener? = null
        scenario.onActivity { activity ->
            listener = ViewTreeObserver.OnPreDrawListener {
                frames += state(activity)
                true
            }.also { added -> list(activity).viewTreeObserver.addOnPreDrawListener(added) }
        }
        action()
        settle(scenario)
        scenario.onActivity { activity -> list(activity).viewTreeObserver.removeOnPreDrawListener(listener) }
        assertTrue("Frames were drawn", frames.isNotEmpty())
        return frames
    }

    /** Until [done], the end of the list never stays out of view for longer than a smooth scroll takes. */
    private fun followUntil(scenario: ActivityScenario<ChatActivity>, what: String, done: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + FOLLOW_LIMIT_MILLIS
        follow(scenario, what) { !done() && SystemClock.uptimeMillis() < deadline }
        assertTrue("$what: the reply completed", done())
    }

    private fun followFor(scenario: ActivityScenario<ChatActivity>, what: String, millis: Long) {
        val deadline = SystemClock.uptimeMillis() + millis
        follow(scenario, what) { SystemClock.uptimeMillis() < deadline }
    }

    private fun follow(scenario: ActivityScenario<ChatActivity>, what: String, running: () -> Boolean) {
        var inView = SystemClock.uptimeMillis()
        while (running()) {
            val now = state(scenario)
            val time = SystemClock.uptimeMillis()
            if (now.remaining <= dp(NEAR_END_DP)) inView = time
            assertTrue("$what: the end of the list is out of view: $now", time - inView < FOLLOW_SLACK_MILLIS)
            SystemClock.sleep(POLL_MILLIS)
        }
    }

    /** Several turns and a short last one; the list ends up at its end. */
    private fun fill(scenario: ActivityScenario<ChatActivity>) {
        environment.backend.chunkDelayMillis = 0L
        repeat(FILL_TURNS) { turn ->
            environment.backend.reply =
                if (turn == FILL_TURNS - 1) listOf("The last message.") else paragraphs("Turn ${turn + 1}", 10)
            send(scenario, "Question ${turn + 1}")
            waitUntil("turn ${turn + 1} completes") {
                environment.backend.completions == turn + 1 && lastReply(scenario)?.status == ChatMessageStatus.COMPLETE
            }
        }
        // The end is the starting point of every case, however the turns above left the list.
        settle(scenario)
        scenario.onActivity { activity ->
            val scroll = list(activity)
            scroll.scrollTo(0, scroll.getChildAt(0).height - scroll.height)
        }
        settle(scenario)
    }

    private fun paragraphs(name: String, count: Int): List<String> =
        (1..count).map { index -> "$name, paragraph $index.\n\n" }

    private fun send(scenario: ActivityScenario<ChatActivity>, text: String) {
        val prompts = environment.backend.prompts.size
        scenario.onActivity { activity ->
            composer(activity).setText(text)
            activity.window.decorView.findViewWithTag<View>(ChatViewTags.COMPOSER_SEND).performClick()
        }
        waitUntil("the message is sent") { environment.backend.prompts.size == prompts + 1 }
    }

    private fun lastReply(scenario: ActivityScenario<ChatActivity>): ChatMessage? {
        var reply: ChatMessage? = null
        scenario.onActivity { activity ->
            reply = activity.messagesForTest.lastOrNull { message -> message.role == ChatMessageRole.ASSISTANT }
        }
        return reply
    }

    private fun showKeyboard(scenario: ActivityScenario<ChatActivity>) {
        waitUntil("the chat has the window focus") { focused(scenario) }
        val deadline = SystemClock.uptimeMillis() + KEYBOARD_MILLIS
        while (!keyboardShown(scenario) && SystemClock.uptimeMillis() < deadline) {
            scenario.onActivity { activity ->
                composer(activity).requestFocus()
                inputMethodManager(activity).showSoftInput(composer(activity), 0)
            }
            val retry = SystemClock.uptimeMillis() + KEYBOARD_RETRY_MILLIS
            while (!keyboardShown(scenario) && SystemClock.uptimeMillis() < retry) SystemClock.sleep(POLL_MILLIS)
        }
        assertTrue("The keyboard opens", keyboardShown(scenario))
    }

    /**
     * Waits for the keyboard to come back on its own once the chat is in front again and says whether it did. Systems
     * that leave it closed get it opened, so that the rest of the case has a keyboard.
     */
    private fun returnKeyboard(scenario: ActivityScenario<ChatActivity>): Boolean {
        val deadline = SystemClock.uptimeMillis() + KEYBOARD_RETURN_MILLIS
        while (!keyboardShown(scenario) && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(POLL_MILLIS)
        val returned = keyboardShown(scenario)
        if (!returned) showKeyboard(scenario)
        Log.i(TAG, "keyboard came back on its own: $returned")
        return returned
    }

    private fun hideKeyboard(scenario: ActivityScenario<ChatActivity>) {
        scenario.onActivity { activity ->
            inputMethodManager(activity).hideSoftInputFromWindow(composer(activity).windowToken, 0)
        }
        waitUntil("the keyboard closes") { !keyboardShown(scenario) }
    }

    /**
     * Set once the keyboard is closed, from the frames of the chat itself: while a reply streams, a slow emulator can
     * take longer for one poll than a sheet stays.
     */
    private fun watchKeyboard(scenario: ActivityScenario<ChatActivity>): AtomicBoolean {
        val hidden = AtomicBoolean()
        scenario.onActivity { activity ->
            val observer = list(activity).viewTreeObserver
            observer.addOnPreDrawListener {
                if (!keyboardShown(activity)) hidden.set(true)
                true
            }
        }
        return hidden
    }

    private fun keyboardShown(scenario: ActivityScenario<ChatActivity>): Boolean {
        var shown = false
        scenario.onActivity { activity -> shown = keyboardShown(activity) }
        return shown
    }

    @Suppress("DEPRECATION")
    private fun keyboardShown(activity: ChatActivity): Boolean {
        val insets = activity.window.decorView.rootWindowInsets ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            insets.isVisible(WindowInsets.Type.ime())
        } else {
            insets.systemWindowInsetBottom - insets.stableInsetBottom > dp(MINIMUM_KEYBOARD_DP)
        }
    }

    private fun focused(scenario: ActivityScenario<ChatActivity>): Boolean {
        var focused = false
        scenario.onActivity { activity -> focused = activity.hasWindowFocus() }
        return focused
    }

    /** Drags the list down with a finger, towards its history, and stops before lifting it so that nothing flings. */
    private fun drag(scenario: ActivityScenario<ChatActivity>) {
        var x = 0f
        var y = 0f
        scenario.onActivity { activity ->
            val location = IntArray(2)
            val scroll = list(activity)
            scroll.getLocationOnScreen(location)
            x = location[0] + scroll.width / 2f
            y = location[1] + dp(DRAG_START_DP).toFloat()
        }
        val distance = dp(DRAG_DP).toFloat()
        val down = SystemClock.uptimeMillis()
        fun touch(action: Int, offset: Float) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y + offset, 0)
            environment.instrumentation.sendPointerSync(event)
            event.recycle()
        }
        touch(MotionEvent.ACTION_DOWN, 0f)
        for (step in 1..DRAG_STEPS) {
            SystemClock.sleep(16L)
            touch(MotionEvent.ACTION_MOVE, distance * step / DRAG_STEPS)
        }
        repeat(DRAG_HOLD_STEPS) {
            SystemClock.sleep(30L)
            touch(MotionEvent.ACTION_MOVE, distance)
        }
        touch(MotionEvent.ACTION_UP, distance)
    }

    private fun list(activity: ChatActivity): ScrollView =
        (button(activity).parent as ViewGroup).getChildAt(0) as ScrollView

    private fun button(activity: ChatActivity): View {
        val description = activity.getString(R.string.chat_scroll_to_bottom)
        return views(activity.window.decorView).first { view -> view.contentDescription?.toString() == description }
    }

    private fun inputMethodManager(activity: ChatActivity) =
        activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

    private fun dp(value: Int): Int = Math.round(value * environment.context.resources.displayMetrics.density)

    private companion object {
        const val TAG = "ChatKeyboardScroll"
        const val SHOW_IME_WITH_HARD_KEYBOARD = "show_ime_with_hard_keyboard"
        const val FILL_TURNS = 5
        const val VOICE_ROUNDS = 2
        const val AWAY_MILLIS = 4_000L
        const val MINIMUM_KEYBOARD_DP = 120
        /** The chat's own threshold (NEAR_BOTTOM_DP). */
        const val NEAR_END_DP = 96
        const val DRAG_START_DP = 60
        const val DRAG_DP = 240
        const val DRAG_STEPS = 20
        const val DRAG_HOLD_STEPS = 6
        const val POLL_MILLIS = 50L
        const val SLOW_MILLIS = 30_000L
        const val SETTLE_MILLIS = 500L
        const val SETTLE_LIMIT_MILLIS = 15_000L
        const val FOLLOW_SLACK_MILLIS = 1_200L
        const val FOLLOW_LIMIT_MILLIS = 30_000L
        const val SHEET_MILLIS = 2_500L
        const val KEYBOARD_MILLIS = 10_000L
        const val KEYBOARD_RETRY_MILLIS = 2_000L
        const val KEYBOARD_RETURN_MILLIS = 1_500L
        const val DRAFT = "one\ntwo\nthree\nfour\nfive"
    }
}
