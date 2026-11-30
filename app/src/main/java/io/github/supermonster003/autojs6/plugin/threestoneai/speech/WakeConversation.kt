package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import io.github.supermonster003.autojs6.plugin.threestoneai.ConversationTargetSnapshot

/** One wake word and the dictation round that follows it; its text is never logged and never shown in a notification (D205). */
internal class WakeTurn {
    /** The round's text so far. */
    var partial = ""

    /** The round is over; [text] is what was said, or null. */
    var ended = false
    var text: String? = null

    /** The chat was asked to open for this round. */
    var opening = false

    /** The chat shows this round. */
    var shown = false

    /** The user left or stopped it: whatever the round still hears goes nowhere. */
    var cancelled = false
}

/** The chat, between its onStart and onStop (roadmap D211). Main thread. */
internal interface WakeChat {
    /** A wake word, with the round that follows it. False when the chat ignores it. */
    fun onWake(turn: WakeTurn): Boolean

    /** The round's text grew, or the round ended. */
    fun onWakeChanged(turn: WakeTurn)
}

/**
 * Hands wake words from the resident listener's service to the chat inside this process (roadmap D211), like
 * `VoiceCommandInbox` does for voice commands: the chat's own intent only carries "look at the inbox", so another app
 * cannot send through the chat's exported launcher activity. Main thread.
 */
internal object WakeInbox {
    const val EXTRA_CHECK_INBOX = "io.github.supermonster003.autojs6.plugin.threestoneai.speech.CHECK_WAKE"

    /** The started chat, if any. */
    var chat: WakeChat? = null
        set(value) {
            if (field === value) return
            field = value
            onChatChanged?.invoke()
        }

    /** The round the chat was opened for and has not taken yet. */
    var waiting: WakeTurn? = null

    /** The running service: the chat became visible or went (Q101). */
    var onChatChanged: (() -> Unit)? = null

    /** The running service: ends the current round without its text. */
    var discardRound: (() -> Unit)? = null

    /** The target the chat shows as selected (D33); null until a chat was created in this process. */
    var selected: ConversationTargetSnapshot? = null

    val continuity = WakeContinuity()

    /** The chat takes the round it was opened for. */
    fun take(): WakeTurn? = waiting?.takeUnless(WakeTurn::cancelled).also { waiting = null }
}

/** Reads the reply of a conversation without a screen (roadmap D213). */
internal interface WakeReader {
    /** The sentence that sounds and the one that ended a moment ago (D212). */
    fun sounding(): List<String>

    /** Starts reading [messageId]; false when nothing can be read (no engine, no audio focus). */
    fun begin(messageId: Long): Boolean

    /** Hands over the reply so far; false when nothing is being read (any more). */
    fun feed(text: String, final: Boolean): Boolean

    fun stop()

    /** Lets go of the speech engine; the next [begin] starts it again. */
    fun release()
}

/** What [WakeConversation] needs from the service; everything happens on the main thread. */
internal interface WakePort {
    val reader: WakeReader
    fun now(): Long
    fun keywords(): List<String>
    fun route(): WakeRoute

    /** The started chat. */
    fun chat(): WakeChat?

    /** Opens the chat for [turn]; false when it cannot be opened. */
    fun openChat(turn: WakeTurn): Boolean

    /** The chat that was to be opened for [turn] is not needed any more. */
    fun withdraw(turn: WakeTurn)

    fun later(delayMillis: Long, block: () -> Unit)

    /** Ends the current round without its text; spotting continues. */
    fun discardRound()

    /** Appends [text] to a conversation and starts its reply. */
    fun start(text: String, continueId: String?): WakeStart

    /** Watches the replies of the coordinator until [unwatch] or until a chat replaces this service. */
    fun watch()
    fun unwatch()

    /** Whether the reply [messageId] of [conversationId] is being generated. */
    fun generating(conversationId: String, messageId: Long): Boolean

    /** Stops the reply; what it generated so far stays as a stopped turn. */
    fun stopGeneration()

    /** [WakeConversation.phase] or [WakeConversation.note] changed. */
    fun changed()
}

/**
 * What follows a wake word (roadmap P6-5, D29, D33, D205, D206, D211 - D213). Every hit brings one dictation round of
 * the wake session. Its sentence goes to the chat when one is on the screen or can be opened, which goes on as a voice
 * conversation; otherwise (locked, screen off, no permission to open a screen, or a screen that did not come) it is sent
 * here: the sentence is appended to the history, the reply is read aloud, and the listener waits again.
 *
 * A hit while this conversation waits for its reply or reads it interrupts it: the reading stops first, so that it is not
 * taken for what the person says, then the reply, and the new round is the next sentence (D206). A hit during a sentence
 * that contains a wake word is the loudspeaker and is ignored (D212). When a chat attaches, it takes over: the reading
 * stops and the reply goes on there.
 *
 * Pure apart from [port], for unit tests.
 */
internal class WakeConversation(
    private val port: WakePort,
    private val continuity: WakeContinuity,
) : ResidentRoundListener {
    private data class Reply(val conversationId: String, val messageId: Long)

    /** Where the conversation without a screen stands; [VoicePhase.IDLE] while the chat has it. */
    var phase = VoicePhase.IDLE
        private set

    /** Why the last sentence was not answered, until the next hit. */
    var note: WakeNote? = null
        private set

    /** The conversation of the reply in progress, else the one the next wake word continues. */
    val conversationId: String?
        get() = reply?.conversationId ?: continuity.candidate(port.now())

    private var turn: WakeTurn? = null

    /** Its round is over, but the chat that was opened for it has not started yet. */
    private var awaited: WakeTurn? = null

    /** The current round belongs to a hit that was ignored. */
    private var ignoring = false
    private var reply: Reply? = null

    override fun onWake(keyword: String?) {
        turn = null
        ignoring = false
        dropAwaited()
        if (WakeEcho.ignores(port.reader.sounding(), port.keywords())) return ignore()
        note = null
        // A screen may have opened since: the interrupted conversation goes on wherever this hit leads.
        interrupt()
        val next = WakeTurn()
        val route = port.route()
        val chat = port.chat()
        if (route == WakeRoute.CHAT && chat != null) {
            next.shown = true
            if (!chat.onWake(next)) return ignore()
            turn = next
            port.changed()
            return
        }
        turn = next
        if (route == WakeRoute.CHAT) next.opening = port.openChat(next)
        enter(VoicePhase.LISTENING)
    }

    private fun ignore() {
        ignoring = true
        port.discardRound()
        port.changed()
    }

    override fun onPartial(text: String) {
        val current = turn ?: return
        current.partial = text
        if (current.shown && !current.cancelled) port.chat()?.onWakeChanged(current)
    }

    override fun onRound(text: String?) {
        if (ignoring) {
            ignoring = false
            port.changed()
            return
        }
        val current = turn ?: return
        turn = null
        current.ended = true
        current.text = text
        if (phase == VoicePhase.LISTENING) phase = VoicePhase.IDLE
        val chat = port.chat()
        when {
            current.cancelled -> port.withdraw(current)
            current.shown -> chat?.onWakeChanged(current)
            // The chat is there but has not taken the round yet (it just opened, or appeared meanwhile).
            chat != null -> {
                port.withdraw(current)
                current.shown = true
                if (text != null && chat.onWake(current)) chat.onWakeChanged(current)
            }
            // It still opens; a short sentence can be over before it is there.
            current.opening && text != null -> {
                awaited = current
                phase = VoicePhase.LISTENING
                awaitChat(current, port.now() + OPENING_MILLIS)
            }
            else -> {
                port.withdraw(current)
                if (text != null) send(text)
            }
        }
        port.changed()
    }

    /** Some systems drop a screen that is opened from the background without an error; then it is answered here. */
    private fun awaitChat(opened: WakeTurn, deadline: Long) {
        if (awaited !== opened) return
        if (!opened.shown && !opened.cancelled && port.now() < deadline) {
            port.later(OPENING_CHECK_MILLIS) { awaitChat(opened, deadline) }
            return
        }
        awaited = null
        phase = VoicePhase.IDLE
        if (!opened.shown && !opened.cancelled) {
            port.withdraw(opened)
            opened.text?.let(::send)
        }
        port.changed()
    }

    private fun dropAwaited() {
        val opened = awaited ?: return
        awaited = null
        if (phase == VoicePhase.LISTENING) phase = VoicePhase.IDLE
        if (!opened.shown) opened.cancelled = true
        port.withdraw(opened)
    }

    private fun send(text: String) {
        when (val start = port.start(text, continuity.candidate(port.now()))) {
            is WakeStart.Refused -> note = start.note
            is WakeStart.Started -> {
                reply = Reply(start.conversationId, start.replyId)
                continuity.began(start.conversationId)
                phase = VoicePhase.THINKING
                port.watch()
                port.reader.begin(start.replyId)
            }
        }
    }

    /** The reply grew. */
    fun onText(conversationId: String, messageId: Long, text: String) {
        if (reply != Reply(conversationId, messageId)) return
        port.reader.feed(text, final = false)
    }

    /** The reply is complete; it is over once it is read, or now when nothing (more) is read. */
    fun onCompleted(conversationId: String, messageId: Long, text: String) {
        if (reply != Reply(conversationId, messageId)) return
        if (!port.reader.feed(text, final = true)) finish()
    }

    fun onFailed(conversationId: String, messageId: Long) {
        if (reply != Reply(conversationId, messageId)) return
        port.reader.stop()
        note = WakeNote.FAILED
        finish()
    }

    fun onReadingStarted(messageId: Long) {
        if (reply?.messageId == messageId && phase == VoicePhase.THINKING) enter(VoicePhase.SPEAKING)
    }

    /** The reading ended: read to the end, or cut off by another app's sound or a broken engine. */
    fun onReadingEnded(messageId: Long) {
        val current = reply?.takeIf { it.messageId == messageId } ?: return
        // Cut off while the reply still grows: it is written to the history as it ends.
        if (port.generating(current.conversationId, current.messageId)) {
            enter(VoicePhase.THINKING)
        } else {
            finish()
        }
    }

    /** A chat attached to the coordinator: it shows the reply, and its reading here stops (D213). */
    fun onReplaced() {
        if (reply == null) return
        port.reader.stop()
        finish()
    }

    /** "Stop" in the notification: ends the round, or the reply and its reading; the listener goes on. */
    fun stop() {
        dropAwaited()
        turn?.let { current ->
            current.cancelled = true
            if (current.shown) port.chat()?.onWakeChanged(current.apply { ended = true })
            port.withdraw(current)
            turn = null
            ignoring = true
            port.discardRound()
        }
        interrupt()
        enter(VoicePhase.IDLE)
    }

    /** The service goes: nothing is read any more; a reply that is being generated is still written to the history. */
    fun close() {
        turn?.let { current ->
            current.cancelled = true
            port.withdraw(current)
        }
        turn = null
        dropAwaited()
        ignoring = false
        port.reader.stop()
        if (reply != null) finish()
        port.reader.release()
    }

    /** Nothing was said for a while (Q101): the speech engine goes, the next reply starts it again. */
    fun idle() {
        if (phase == VoicePhase.IDLE) port.reader.release()
    }

    /** Stops the reading first, then the reply. */
    private fun interrupt() {
        val current = reply ?: return
        port.reader.stop()
        if (port.generating(current.conversationId, current.messageId)) port.stopGeneration()
        finish()
    }

    private fun finish() {
        val current = reply ?: return
        reply = null
        port.unwatch()
        continuity.ended(current.conversationId, port.now())
        enter(VoicePhase.IDLE)
    }

    private fun enter(next: VoicePhase) {
        phase = next
        port.changed()
    }

    companion object {
        /** How long the chat may take to open after the sentence; it was asked to open before the sentence began. */
        const val OPENING_MILLIS = 3_000L
        private const val OPENING_CHECK_MILLIS = 200L
    }
}
