package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import io.github.supermonster003.autojs6.plugin.threestoneai.ChatStoredTurn
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatTurns
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatUiSettings
import io.github.supermonster003.autojs6.plugin.threestoneai.ConversationTargetPolicy
import io.github.supermonster003.autojs6.plugin.threestoneai.ConversationTargetSnapshot
import io.github.supermonster003.autojs6.plugin.threestoneai.StoredConversation
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTarget
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTargetCatalog

/** Where what is said after the wake word goes (roadmap D29, D205, D211). */
internal enum class WakeRoute {
    /** The chat opens (or is there already), sends the sentence and goes on as a voice conversation. */
    CHAT,

    /** The resident listener's service sends it and reads the answer, without a screen. */
    BACKGROUND,
    ;

    companion object {
        /**
         * [unlocked]: the screen is on and no lock screen is shown. [screenVisible]: a screen of this app is started.
         * [overlay]: Android lets the app open a screen from the background (before API 29, or with the permission to
         * display over other apps).
         */
        fun of(unlocked: Boolean, screenVisible: Boolean, overlay: Boolean): WakeRoute =
            if (unlocked && (screenVisible || overlay)) CHAT else BACKGROUND
    }
}

/**
 * The conversation of the last wake word (roadmap D33): the next one continues it while it runs and for five minutes
 * after it ended, else a new one begins. Kept for the process only; times are `elapsedRealtime`. Main thread.
 */
internal class WakeContinuity {
    private var conversationId: String? = null
    private var endedAt: Long? = null

    /** A wake word's sentence was sent in [id]. */
    fun began(id: String) {
        conversationId = id
        endedAt = null
    }

    /** The conversation in [id] is over: its answer was read, stopped or failed, or its screen was left. */
    fun ended(id: String, now: Long) {
        if (conversationId == id) endedAt = now
    }

    fun candidate(now: Long): String? {
        val id = conversationId ?: return null
        val ended = endedAt ?: return id
        return id.takeIf { now - ended in 0 until WINDOW_MILLIS }
    }

    fun forget() {
        conversationId = null
        endedAt = null
    }

    companion object {
        const val WINDOW_MILLIS = 5L * 60L * 1_000L
    }
}

/**
 * A wake word heard while this app reads a sentence that contains it is the loudspeaker, not a person (roadmap D212):
 * there is no echo cancellation. Compared without case, spaces and punctuation, as a substring.
 */
internal object WakeEcho {
    /** A hit comes a moment after the word sounded, so a sentence counts for this long after its end. */
    const val GRACE_MILLIS = 1_500L

    /** [sounding]: the sentence being read and one that ended within [GRACE_MILLIS]. */
    fun ignores(sounding: List<String>, keywords: List<String>): Boolean {
        val words = keywords.map(::plain).filter(String::isNotEmpty)
        return sounding.map(::plain).any { sentence -> words.any { word -> word in sentence } }
    }

    private fun plain(text: String): String = buildString {
        text.lowercase().forEach { character -> if (character.isLetterOrDigit()) append(character) }
    }
}

/** Why a sentence said after the wake word was not sent; the notification says so (roadmap D213). */
internal enum class WakeNote {
    /** Another reply is being generated; a process generates one at a time (D86). */
    BUSY,

    /** The selected model cannot answer now. */
    NO_TARGET,

    /** The conversation could not be written. */
    NOT_STORED,

    /** The reply failed; the conversation says why. */
    FAILED,
}

/** The outcome of [WakeTurnStarter.start]. */
internal sealed interface WakeStart {
    data class Started(val conversationId: String, val replyId: Long) : WakeStart
    data class Refused(val note: WakeNote) : WakeStart
}

/**
 * Which conversation and target a wake word's sentence uses (roadmap D33): the one to continue with its own target while
 * that one is ready, else a new conversation with the target the chat has selected. A target is never replaced by
 * another one behind the user's back.
 */
internal data class WakeDestination(val conversation: StoredConversation?, val target: AiTarget) {
    companion object {
        fun of(
            candidate: StoredConversation?,
            selected: ConversationTargetSnapshot?,
            catalog: AiTargetCatalog?,
        ): WakeDestination? {
            val continued = candidate?.let { ConversationTargetPolicy.resolve(it.target, catalog) }
            if (candidate != null && continued != null && ChatTurns.ready(continued)) {
                return WakeDestination(candidate, continued)
            }
            val fresh = ConversationTargetPolicy.resolve(
                selected ?: catalog?.let(ConversationTargetPolicy::defaultSnapshot),
                catalog,
            )
            return fresh?.takeIf(ChatTurns::ready)?.let { target -> WakeDestination(null, target) }
        }
    }
}

/**
 * Begins a turn in the history while no chat screen shows it (roadmap D213): gives up when a reply is being generated or
 * no target is ready, otherwise appends the sentence to the conversation to continue (or a new one), writes it and starts
 * the reply.
 */
internal class WakeTurnStarter(
    private val generating: () -> Boolean,
    private val catalog: () -> AiTargetCatalog?,
    private val find: (String) -> StoredConversation?,
    /** The target the chat has selected; null when nothing is known of it, and the default target counts. */
    private val selected: () -> ConversationTargetSnapshot?,
    private val settings: () -> ChatUiSettings,
    private val untitled: () -> String,
    private val newConversationId: () -> String,
    private val write: (StoredConversation) -> Boolean,
    private val generate: (ChatStoredTurn) -> Unit,
    private val clock: () -> Long,
) {
    fun start(text: String, continueId: String?): WakeStart {
        if (generating()) return WakeStart.Refused(WakeNote.BUSY)
        val destination = WakeDestination.of(continueId?.let(find), selected(), catalog())
            ?: return WakeStart.Refused(WakeNote.NO_TARGET)
        val turn = ChatTurns.append(
            stored = destination.conversation,
            newConversationId = newConversationId,
            prompt = ChatTurns.prompt(text),
            target = destination.target,
            settings = settings(),
            untitled = untitled(),
            nowMillis = clock(),
        )
        if (!write(turn.conversation)) return WakeStart.Refused(WakeNote.NOT_STORED)
        generate(turn)
        return WakeStart.Started(turn.conversation.id, turn.request.assistantMessageId)
    }
}

/**
 * When an idle on-device engine is given back while the resident listener runs (Q101): the foreground service keeps the
 * process out of the reach of the system's memory trimming, so the engine goes after five minutes without a visible chat
 * and without a reply or a summary, and the next turn loads it again. Times are `elapsedRealtime`. Main thread.
 */
internal class EngineIdlePolicy(private val idleMillis: Long = IDLE_MILLIS) {
    private var idleSince: Long? = null
    private var released = false

    /** The idle time counts from the moment neither the chat is visible nor a reply or summary is in progress. */
    fun update(chatVisible: Boolean, busy: Boolean, now: Long) {
        if (chatVisible || busy) {
            idleSince = null
            released = false
        } else if (idleSince == null) {
            idleSince = now
        }
    }

    /** Milliseconds until the engine is due to be released, or null when it is in use or was released already. */
    fun dueIn(now: Long): Long? {
        val since = idleSince ?: return null
        return if (released) null else (since + idleMillis - now).coerceAtLeast(0L)
    }

    fun released() {
        released = true
    }

    companion object {
        const val IDLE_MILLIS = 5L * 60L * 1_000L
    }
}
