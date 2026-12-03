package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import io.github.supermonster003.autojs6.plugin.threestoneai.AppConfiguration
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatActivity
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatConversationSnapshot
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatGenerationCompletion
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatGenerationCoordinator
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatGenerationSnapshot
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatUiSettingsStore
import io.github.supermonster003.autojs6.plugin.threestoneai.ConversationContextState
import io.github.supermonster003.autojs6.plugin.threestoneai.ConversationHistoryStore
import io.github.supermonster003.autojs6.plugin.threestoneai.R
import io.github.supermonster003.autojs6.plugin.threestoneai.ThreeStoneAiApplication
import java.util.Locale
import java.util.UUID

/**
 * Reads a reply from the resident listener's service (roadmap D213) with its own [SpeechOutput]: the same sentences,
 * queue and language as the chat (D19). The engine starts with the first reading and is kept until [release].
 */
internal class ServiceWakeReader(
    private val context: Context,
    private val onStarted: (Long) -> Unit,
    private val onEnded: (Long) -> Unit,
) : WakeReader {
    private var output: SpeechOutput? = null
    private var segmenter: SpeakableTextSegmenter? = null

    private val listener = object : SpeechOutput.Listener {
        override fun onReadingChanged(messageId: Long?) {
            if (messageId == null) segmenter = null
        }

        override fun onReadingFinished(messageId: Long) = onEnded(messageId)

        override fun onReadingStopped(messageId: Long, reason: ReadingStopReason) {
            Log.i(TAG, "Reading stopped: $reason")
            onEnded(messageId)
        }

        override fun onFirstUtteranceStarted(messageId: Long) = onStarted(messageId)
        override fun onLanguageUnavailable(locale: Locale) = Unit
    }

    override fun sounding(): List<String> = output?.sounding(WakeEcho.GRACE_MILLIS).orEmpty()

    override fun begin(messageId: Long): Boolean {
        val localized = AppConfiguration.wrap(context)
        val availability = SpeechDeviceProbe.availability(context, ChatUiSettingsStore(context).load().preferMacawSpeech)
        if (!availability.readAloudAvailable) return false
        val hints = SpeakableHints(
            codeBlock = localized.getString(R.string.speech_hint_code_block),
            table = localized.getString(R.string.speech_hint_table),
        )
        // The reply's first sentence picks the voice (roadmap D248), as in the chat.
        val language = ReadingLanguage(
            localized.resources.configuration.locales[0].toLanguageTag(),
            voiceCommandTag = null,
            hints = setOf(hints.codeBlock, hints.table),
        )
        val current = output ?: SpeechOutput(context, listener).also { output = it }
        segmenter = SpeakableTextSegmenter(hints)
        return current.begin(messageId, availability.ttsEnginePackage, language)
    }

    override fun feed(text: String, final: Boolean): Boolean {
        val current = output ?: return false
        val sentences = segmenter ?: return false
        current.append(if (final) sentences.finish(text) else sentences.update(text))
        if (final) {
            segmenter = null
            current.endInput()
        }
        return current.readingMessageId != null
    }

    override fun stop() {
        segmenter = null
        output?.stop()
    }

    override fun release() {
        segmenter = null
        output?.shutdown()
        output = null
    }

    private companion object {
        const val TAG = "StoneResidentListener"
    }
}

/** [WakePort] on Android, for [ResidentListenerService]; [endRound] and [notifyState] are the service's. */
internal class ServiceWakePort(
    private val service: Context,
    private val keywords: () -> List<String>,
    private val endRound: () -> Unit,
    private val notifyState: () -> Unit,
) : WakePort {
    private val application = service.applicationContext as ThreeStoneAiApplication
    private val coordinator = ChatGenerationCoordinator.get(application)
    private val history = ConversationHistoryStore(application)
    private val main = Handler(Looper.getMainLooper())
    lateinit var conversation: WakeConversation

    /** Where the last wake word went, for [ResidentListenerService.dump]. */
    var lastRoute: WakeRoute? = null
        private set

    override val reader: WakeReader = ServiceWakeReader(
        application,
        onStarted = { messageId -> conversation.onReadingStarted(messageId) },
        onEnded = { messageId -> conversation.onReadingEnded(messageId) },
    )

    private val starter = WakeTurnStarter(
        generating = { coordinator.isGenerating },
        catalog = { runCatching { application.aiBackend.catalog() }.getOrNull() },
        find = history::find,
        selected = { WakeInbox.selected ?: history.find(history.lastConversationId())?.target },
        settings = { ChatUiSettingsStore(application).load() },
        untitled = { AppConfiguration.wrap(application).getString(R.string.chat_history_untitled) },
        newConversationId = { UUID.randomUUID().toString() },
        write = { stored ->
            runCatching { history.upsert(stored, reviveDeleted = true) }
                .onFailure { error -> Log.e(TAG, "Unable to store a wake word's turn", error) }
                .getOrDefault(false)
        },
        generate = { turn ->
            // A stopped chat may hold an older copy of the conversation; it reads it again when it starts.
            coordinator.markChangedOutside(turn.conversation.id)
            coordinator.start(turn.request)
        },
        clock = System::currentTimeMillis,
    )

    private val observer = object : ChatGenerationCoordinator.Observer {
        override val screen = false

        override fun onDelta(generation: ChatGenerationSnapshot, delta: String) =
            conversation.onText(generation.conversationId, generation.assistantMessageId, generation.text)

        override fun onCompleted(generation: ChatGenerationSnapshot, completion: ChatGenerationCompletion) = Unit
        override fun onFailed(generation: ChatGenerationSnapshot, failureText: String) = Unit

        override fun onEndedOutside(generation: ChatGenerationSnapshot, completion: ChatGenerationCompletion?) {
            if (completion != null) {
                conversation.onCompleted(generation.conversationId, generation.assistantMessageId, completion.text)
            } else {
                conversation.onFailed(generation.conversationId, generation.assistantMessageId)
            }
        }

        override fun onStateChanged(active: ChatGenerationSnapshot?) = Unit
        override fun conversationSnapshot(conversationId: String): ChatConversationSnapshot? = null
        override fun onContextStateChanged(conversationId: String, state: ConversationContextState) = Unit
        override fun onReplaced() = conversation.onReplaced()
    }

    override fun now(): Long = SystemClock.elapsedRealtime()
    override fun keywords(): List<String> = keywords.invoke()

    override fun route(): WakeRoute = WakeRoute.of(
        unlocked = ResidentTestHooks.unlocked ?: unlocked(),
        screenVisible = WakeInbox.chat != null || application.screenVisible,
        overlay = ResidentTestHooks.overlay ?: overlay(),
    ).also { route ->
        lastRoute = route
        Log.i(TAG, "Wake word goes to $route")
    }

    private fun unlocked(): Boolean =
        service.getSystemService(PowerManager::class.java)?.isInteractive == true &&
            service.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false

    /** Before API 29 an app may open a screen at any time. */
    private fun overlay(): Boolean = Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(service)

    override fun chat(): WakeChat? = WakeInbox.chat

    override fun openChat(turn: WakeTurn): Boolean {
        WakeInbox.waiting = turn
        val opened = runCatching {
            service.startActivity(
                Intent(service, ChatActivity::class.java)
                    .putExtra(WakeInbox.EXTRA_CHECK_INBOX, true)
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    ),
            )
        }.onFailure { error -> Log.w(TAG, "Unable to open the chat: ${error.javaClass.simpleName}") }.isSuccess
        if (!opened) withdraw(turn)
        return opened
    }

    override fun withdraw(turn: WakeTurn) {
        if (WakeInbox.waiting === turn) WakeInbox.waiting = null
    }

    override fun later(delayMillis: Long, block: () -> Unit) {
        main.postDelayed(block, delayMillis)
    }

    override fun discardRound() = endRound()

    override fun start(text: String, continueId: String?): WakeStart = starter.start(text, continueId)
        .also { start -> if (start is WakeStart.Refused) Log.i(TAG, "Wake word's turn not started: ${start.note}") }

    override fun watch() {
        coordinator.attach(observer)
    }

    override fun unwatch() = coordinator.detach(observer)

    override fun generating(conversationId: String, messageId: Long): Boolean =
        coordinator.activeFor(conversationId)?.assistantMessageId == messageId

    override fun stopGeneration() {
        coordinator.stop(reason = "wake-word")
    }

    override fun changed() = notifyState()

    private companion object {
        const val TAG = "StoneResidentListener"
    }
}
