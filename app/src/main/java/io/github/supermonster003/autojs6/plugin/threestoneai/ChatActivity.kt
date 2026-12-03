package io.github.supermonster003.autojs6.plugin.threestoneai

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.Toolbar
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.drawerlayout.widget.DrawerLayout
import com.google.android.material.button.MaterialButton
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.Ui
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.accentRipple
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.accentTone
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.boundedRipple
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.filledButton
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.materialDialog
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.roundedFill
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.showSnackbar
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.roundedRippleFill
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiBackendSessionRequest
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTarget
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTargetCatalog
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTargetIds
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTargetLocality
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.GenerationEffort
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.GenerationListener
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.GenerationMessage
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.GenerationRequest
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.GenerationRole
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.GenerationStatistics
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.OnlineAiEffortSupport
import io.github.supermonster003.autojs6.plugin.threestoneai.download.AvailableLiteRtModelCatalog
import io.github.supermonster003.autojs6.plugin.threestoneai.model.ModelImportCoordinator
import io.github.supermonster003.autojs6.plugin.threestoneai.model.ModelImportState
import io.github.supermonster003.autojs6.plugin.threestoneai.model.ModelManagerState
import io.github.supermonster003.autojs6.plugin.threestoneai.profile.OnlineAiProvider
import io.github.supermonster003.autojs6.plugin.threestoneai.profile.OnlineAiProviderCatalog
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.DictationFailure
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.DictationInsertion
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.DictationIntents
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.DictationMode
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.DictationOutcome
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.DictationOutcomePolicy
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.LiveDictationComposer
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.LiveDictationEnd
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.LiveDictationListener
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.LiveDictationMode
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.LiveDictationRecovery
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.LiveDictationRecoveryPolicy
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.LiveDictationSession
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.LiveVoiceRound
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.LiveVoiceRoundPolicy
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.MacawSpeech
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.MacawSpeechConnection
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ResidentListener
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ResidentScreen
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ReadAloudMenuItem
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ReadAloudPolicy
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ReadingLanguage
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ReadableReply
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ReadingStopReason
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.SpeakableHints
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.SpeakableTextPolicy
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.SpeakableTextSegmenter
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.SpeechAvailability
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.SpeechAvailabilityPolicy
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.SpeechDeviceProbe
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.SpeechDeviceState
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.SpeechOutput
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.VoiceConversationMachine
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.VoiceEffect
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.VoiceEvent
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.VoicePhase
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.VoiceSituation
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.VoiceStatus
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.VoiceStatusAction
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.VoiceStatusLabel
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.VoiceStatusPolicy
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.WakeChat
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.WakeDestination
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.WakeEcho
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.WakeInbox
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.WakeTurn
import io.github.supermonster003.autojs6.plugin.threestoneai.voice.VoiceCommand
import io.github.supermonster003.autojs6.plugin.threestoneai.voice.VoiceCommandDisposition
import io.github.supermonster003.autojs6.plugin.threestoneai.voice.VoiceCommandInbox
import io.github.supermonster003.autojs6.plugin.threestoneai.voice.VoiceCommandPolicy
import io.github.supermonster003.autojs6.plugin.threestoneai.voice.VoiceCommandStore
import org.autojs.plugin.ai.provider.api.AiProviderBackendProfile
import org.autojs.plugin.speech.api.SpeechErrorCodes
import java.text.DateFormat
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Launcher surface for explicit, multi-turn interaction with one conversation-bound AI target. */
class ChatActivity : ConfiguredActivity() {
    private lateinit var importCoordinator: ModelImportCoordinator
    private lateinit var historyStore: ConversationHistoryStore
    private lateinit var uiSettingsStore: ChatUiSettingsStore
    private lateinit var draftStore: ChatComposerDraftStore
    private lateinit var attachmentStore: ChatAttachmentStore
    private lateinit var attachmentViews: ChatAttachmentViews
    private lateinit var attachmentBar: android.widget.HorizontalScrollView
    private lateinit var attachButton: android.widget.ImageButton
    private lateinit var contextTokenCalibrationStore: ContextTokenCalibrationStore
    private lateinit var updateController: AppUpdateController
    private lateinit var drawerLayout: DrawerLayout
    private lateinit var drawerHistoryColumn: LinearLayout
    private lateinit var toolbar: Toolbar
    private lateinit var targetLocalityStatus: TextView
    private lateinit var targetStatus: TextView
    private lateinit var targetEffortBadge: TextView
    private lateinit var targetFastBadge: TextView
    private val modelPickerFavorites by lazy { ModelPickerFavoritesStore(this) }
    private lateinit var contextUsageStatus: TextView
    private lateinit var searchInput: EditText
    private lateinit var messagesScroll: ChatMessagesScrollView
    private lateinit var messagesColumn: LinearLayout
    private lateinit var emptyStateScroll: ScrollView
    private lateinit var emptyState: LinearLayout
    private lateinit var emptyTitle: TextView
    private lateinit var emptyDescription: TextView
    private lateinit var emptyActionButton: View
    private lateinit var suggestionButtons: List<Button>
    private lateinit var input: EditText
    private lateinit var sendButton: android.widget.ImageButton
    private lateinit var micButton: android.widget.ImageButton
    private lateinit var scrollToBottomButton: android.widget.ImageButton
    private lateinit var editingBar: LinearLayout
    private lateinit var voiceStatusBar: LinearLayout
    private lateinit var voiceStatusIcon: ImageView
    private lateinit var voiceStatusLabel: TextView
    private lateinit var voiceStatusAction: ImageView
    private lateinit var editingLabel: TextView
    private var pendingSearchRefresh: Runnable? = null

    private val messages = ArrayList<ChatMessage>()
    private val messageViews = HashMap<Long, MessageViewHolder>()
    /** Version switches of the shown path, by the message they sit under (P6.2). */
    private var branchPositions: Map<Long, ChatBranchPosition> = emptyMap()
    private val markdownCache = HashMap<Long, CachedMarkdown>()
    /** Thinking cards the user opened or closed during the current reply (D79). */
    private val reasoningExpanded = HashMap<Long, Boolean>()
    /** Files picked for the next message (P4.1); they wait in `attachments/.pending/`. */
    private val pendingAttachments = ArrayList<ChatAttachment>()
    private var renderedAttachmentKey: String? = null
    private val attachmentImportReceiver: (ChatAttachmentImport) -> Unit = { result -> onAttachmentImported(result) }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val residentScreen = ResidentScreen(this) {
        showSnackbar(
            drawerLayout,
            getString(R.string.resident_resume_note),
            com.google.android.material.snackbar.Snackbar.LENGTH_LONG,
        )
    }
    // The reply being generated belongs to the process-wide coordinator (roadmap D77), so a
    // configuration change or leaving the chat does not interrupt it.
    private lateinit var generationCoordinator: ChatGenerationCoordinator
    private val generationText by lazy(LazyThreadSafetyMode.NONE) { ChatGenerationText(this) }

    private var nextMessageId = 1L
    private var currentConversationId = newConversationId()
    private var conversationCreatedAtMillis = System.currentTimeMillis()
    private var conversationUpdatedAtMillis = conversationCreatedAtMillis
    private var conversationTarget: ConversationTargetSnapshot? = null
    private var conversationContextState = ConversationContextState.EMPTY
    // Model switcher choices for this conversation; null follows the target's profile default (D72).
    private var conversationEffortOverride: GenerationEffort? = null
    private var conversationFastOverride: Boolean? = null
    private var uiSettings = ChatUiSettings()
    private var editingMessageId: Long? = null
    private var draftBeforeEditing: String? = null
    private var restoredComposerText: String? = null
    private var restoredSearchQuery: String? = null
    private var pendingDrawerExportId: String? = null
    private var searchMenuItem: MenuItem? = null
    private var searchExpanded = false
    private var searchMatches: List<ConversationSearchMatch> = emptyList()
    private var currentSearchMatchIndex = -1
    private var persistenceScheduled = false
    private var allowDeletedConversationRevival = false
    private var targetCatalogAvailability = TargetCatalogAvailability.LOADING
    private var targetCatalog: AiTargetCatalog? = null
    // The screen stays on while a reply of the shown conversation is being generated, so a long turn
    // is not cut short by the screen timeout (maintainer request, 2026-11-02). The property mirrors
    // the generation coordinator's state: every start, completion, failure and stop reaches it
    // through applyGenerationState.
    private var isGenerating = false
        set(value) {
            field = value
            if (value) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    private var activeAssistantMessageId: Long? = null
    private var managerAttached = false
    // Between onStart and onStop the chat observes the coordinator and alone persists the shown
    // conversation; outside that window the coordinator writes a reply that finishes to history.
    private var generationAttached = false
    private var pendingConversationSwitch: String? = null
    private var destroyed = false
    private var speechAvailability: SpeechAvailability =
        SpeechAvailabilityPolicy.resolve(SpeechDeviceState.NONE, preferMacaw = true)
    private var pendingDictation: DictationMode? = null

    /** Instrumentation only: a recognizer result is still outstanding. */
    @VisibleForTesting
    internal val dictationPending: Boolean
        get() = pendingDictation != null

    // Live dictation through 3-Macaw Speech's session (roadmap P6-2, D208, D209): bound while the chat is started.
    private lateinit var macawSpeech: MacawSpeechConnection
    private var liveRun: LiveDictationRun? = null
    private var liveDictationPressPending = false
    private val liveDictationPressTimeout = Runnable {
        if (liveDictationPressPending) {
            liveDictationPressPending = false
            startDictation(DictationMode.SINGLE)
        }
    }

    // A long press while 3-Macaw Speech is still probed waits for it as briefly as a short press (D217, D220).
    private var voiceConversationPressPending = false
    private val voiceConversationPressTimeout = Runnable {
        if (voiceConversationPressPending) {
            voiceConversationPressPending = false
            beginVoiceConversation()
        }
    }

    /** Instrumentation only: a live dictation session runs. */
    @VisibleForTesting
    internal val liveDictationActive: Boolean
        get() = liveRun != null

    /** Instrumentation only: live dictation sessions opened so far, and how the last one ended. */
    @VisibleForTesting
    internal var liveDictationRequestCount = 0
        private set

    @VisibleForTesting
    internal var lastLiveDictationEnd: LiveDictationEnd? = null
        private set

    /** Instrumentation only: voice conversation rounds that fell back to the recognizer sheet (D209). */
    @VisibleForTesting
    internal var voiceSheetFallbackCount = 0
        private set

    /** Instrumentation only: the gray partial in the input box, or null. */
    @VisibleForTesting
    internal val livePartialForTest: String?
        get() = liveRun?.composer?.partialText

    /** Instrumentation only: whether the microphone dictates live into the input box. */
    @VisibleForTesting
    internal val liveDictationAvailableForTest: Boolean
        get() = speechAvailability.liveDictation

    /** Instrumentation only: the AutoJs6 appearance is known, so the chat will not recreate itself for it. */
    @VisibleForTesting
    internal val appearanceSettledForTest: Boolean
        get() = appearanceSettled

    /** Instrumentation only: the probed state of 3-Macaw Speech, null while it is probed. */
    @VisibleForTesting
    internal val macawSpeechForTest: io.github.supermonster003.autojs6.plugin.threestoneai.speech.MacawSpeechAvailability?
        get() = speechAvailability.macaw

    /** Instrumentation only: sees the events of the current session after the input box (timings of P6-2). */
    @VisibleForTesting
    internal var liveDictationObserverForTest: LiveDictationListener? = null

    private lateinit var speechOutput: SpeechOutput
    private var readingSegmenter: SpeakableTextSegmenter? = null
    private var readingSegmenterMessageId: Long? = null
    private var readingBeganAtMillis = 0L
    private var voicePhase = VoicePhase.IDLE
    private var voiceReplyId: Long? = null
    private lateinit var voiceCommandStore: VoiceCommandStore
    private var voiceCommandCheckPending = false
    private var appearanceSettled = false

    /** A frozen AutoJs6 answers much later or never; what waits for its appearance then goes on with the stored one. */
    private val appearanceWait = Runnable { if (!appearanceSettled) onAppearanceSettled() }
    // A wake word of the resident listener (roadmap P6-5, D211): the round being dictated and its gray text.
    private var wakeTurn: WakeTurn? = null
    private var wakeComposer: LiveDictationComposer? = null

    /** The voice conversation began with a wake word, so the next wake word may interrupt it (D206, D212). */
    private var wakeConversationId: String? = null

    /** A wake word's sentence moves to another conversation, which does not end the conversation it begins. */
    private var wakeSwitching = false
    private val wakeChat = object : WakeChat {
        override fun onWake(turn: WakeTurn): Boolean = acceptWake(turn)
        override fun onWakeChanged(turn: WakeTurn) {
            if (wakeTurn === turn) processWake()
        }
    }
    private var voiceCommandTurn = false
    private var voiceCommandTurnLanguage: String? = null

    /** Instrumentation only: the open conversation and its message count. */
    @VisibleForTesting
    internal val conversationIdForTest: String
        get() = currentConversationId

    @VisibleForTesting
    internal val messageCountForTest: Int
        get() = messages.size

    /** Instrumentation only: the open conversation's messages and whether a reply is generating (D77). */
    @VisibleForTesting
    internal val messagesForTest: List<ChatMessage>
        get() = messages.toList()

    @VisibleForTesting
    internal val generatingForTest: Boolean
        get() = isGenerating

    /** Instrumentation only: the target the open conversation uses (P5.7). */
    @VisibleForTesting
    internal val conversationTargetIdForTest: String?
        get() = conversationTarget?.targetId

    /** Instrumentation only: where the voice conversation stands. */
    @VisibleForTesting
    internal val currentVoicePhase: VoicePhase
        get() = voicePhase

    /** Instrumentation only: timings of finished voice rounds; no text is kept. */
    @VisibleForTesting
    internal val voiceRounds = ArrayList<VoiceRoundTiming>()

    /** Instrumentation only: the event that last ended a voice conversation. */
    @VisibleForTesting
    internal var lastVoiceExit: String? = null
        private set

    private var voiceListenAt = 0L
    private var voiceListenMillis = 0L
    private var voiceListenLive = false
    private var voiceSendAt = 0L
    private var voiceFirstSoundAt: Long? = null

    /** Instrumentation only: the reply being read aloud. */
    @VisibleForTesting
    internal val readingMessageId: Long?
        get() = if (::speechOutput.isInitialized) speechOutput.readingMessageId else null

    /** Instrumentation only: the language the engine reads the current reply in (D248); null on its default voice. */
    @VisibleForTesting
    internal val appliedReadingLanguage: Locale?
        get() = if (::speechOutput.isInitialized) speechOutput.appliedLanguage else null

    /** Instrumentation only: milliseconds from starting a reading to its first sound. */
    @VisibleForTesting
    internal var firstUtteranceLatencyMillis: Long? = null
        private set

    private val speechListener = object : SpeechOutput.Listener {
        override fun onReadingChanged(messageId: Long?) {
            if (messageId == null) {
                readingSegmenter = null
                readingSegmenterMessageId = null
            }
            renderVoiceStatus()
        }

        override fun onReadingFinished(messageId: Long) {
            if (messageId == voiceReplyId) dispatchVoice(VoiceEvent.ReplyDone)
        }

        override fun onReadingStopped(messageId: Long, reason: ReadingStopReason) {
            if (reason == ReadingStopReason.ENGINE_FAILED && !destroyed) {
                showSnackbar(drawerLayout, getString(R.string.speech_read_aloud_failed))
            }
            if (messageId == voiceReplyId) dispatchVoice(VoiceEvent.ReadingInterrupted)
        }

        override fun onFirstUtteranceStarted(messageId: Long) {
            firstUtteranceLatencyMillis = android.os.SystemClock.elapsedRealtime() - readingBeganAtMillis
            if (messageId == voiceReplyId) voiceFirstSoundAt = android.os.SystemClock.elapsedRealtime()
            if (messageId == voiceReplyId) dispatchVoice(VoiceEvent.ReadingStarted)
        }

        override fun onLanguageUnavailable(locale: Locale) {
            if (destroyed) return
            showSnackbar(
                drawerLayout,
                getString(R.string.speech_language_unavailable, locale.getDisplayName(currentLocale())),
                com.google.android.material.snackbar.Snackbar.LENGTH_LONG,
            )
        }
    }

    /** Instrumentation only: recognizer requests handed to the system so far. */
    @VisibleForTesting
    internal var dictationRequestCount = 0
        private set

    /** Instrumentation only: the last recognizer result, without its text. */
    @VisibleForTesting
    internal var lastDictationResult: DictationResultSummary? = null
        private set

    private var dictationLaunchedAt = 0L
    private var dictationSelectionStart = -1
    private var dictationSelectionEnd = -1
    private val dictationLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result -> onDictationResult(result.resultCode, result.data) }
    private val drawerExportPicker = registerForActivityResult(
        ActivityResultContracts.CreateDocument(MIME_CONVERSATIONS),
    ) { uri ->
        if (uri != null) exportDrawerConversation(uri)
        pendingDrawerExportId = null
    }
    private val attachmentImagePicker = registerForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(ChatAttachmentLimits.MAXIMUM_PER_MESSAGE),
    ) { uris -> importAttachments(uris) }
    private val attachmentFilePicker = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> importAttachments(uris) }
    private val markdownExportPicker = registerForActivityResult(
        ActivityResultContracts.CreateDocument(ChatExportController.MIME_MARKDOWN),
    ) { uri -> exportController.onMarkdownDocument(uri) }

    /** Markdown and image export of a conversation (roadmap P7.1); test hooks read its state. */
    @VisibleForTesting
    internal lateinit var exportController: ChatExportController
        private set

    private val persistConversationRunnable = Runnable {
        persistenceScheduled = false
        persistConversationNow()
    }

    private val managerObserver = ModelImportCoordinator.ManagerObserver { state ->
        if (Looper.myLooper() == Looper.getMainLooper()) {
            renderManagerState(state)
        } else {
            mainHandler.post { renderManagerState(state) }
        }
    }

    private val generationObserver = object : ChatGenerationCoordinator.Observer {
        override fun onDelta(generation: ChatGenerationSnapshot, delta: String) {
            if (generation.conversationId != currentConversationId) return
            val current = messages.singleOrNull { message -> message.id == generation.assistantMessageId }
                ?: return
            if (current.status != ChatMessageStatus.GENERATING) return
            val followOutput = uiSettings.followStreamingOutput && !searchExpanded && messagesScroll.isFollowing
            replaceMessage(current.copy(text = generation.text, reasoning = generation.reasoning))
            feedReading(generation.assistantMessageId, final = false)
            if (followOutput) scrollToBottom()
        }

        override fun onReasoning(generation: ChatGenerationSnapshot) {
            if (generation.conversationId != currentConversationId) return
            val current = messages.singleOrNull { message -> message.id == generation.assistantMessageId }
                ?: return
            if (current.status != ChatMessageStatus.GENERATING || current.reasoning == generation.reasoning) return
            val followOutput = uiSettings.followStreamingOutput && !searchExpanded && messagesScroll.isFollowing
            replaceMessage(current.copy(reasoning = generation.reasoning))
            if (followOutput) scrollToBottom()
        }

        override fun onCompleted(generation: ChatGenerationSnapshot, completion: ChatGenerationCompletion) {
            completeGeneration(generation, completion)
        }

        override fun onFailed(generation: ChatGenerationSnapshot, failureText: String) {
            failGeneration(generation, failureText)
        }

        override fun onStateChanged(active: ChatGenerationSnapshot?) {
            applyGenerationState(active)
        }

        override fun conversationSnapshot(conversationId: String): ChatConversationSnapshot? =
            if (conversationId == currentConversationId) {
                ChatConversationSnapshot(messages.toList(), conversationContextState)
            } else {
                null
            }

        override fun onContextStateChanged(conversationId: String, state: ConversationContextState) {
            if (conversationId != currentConversationId || state == conversationContextState) return
            conversationContextState = state
            markConversationChanged()
            renderContextUsage()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        importCoordinator = ModelImportCoordinator.get(applicationContext)
        generationCoordinator = ChatGenerationCoordinator.get(applicationContext)
        historyStore = ConversationHistoryStore(applicationContext)
        uiSettingsStore = ChatUiSettingsStore(applicationContext)
        draftStore = ChatComposerDraftStore(applicationContext)
        attachmentStore = ChatAttachmentStore(applicationContext)
        attachmentViews = ChatAttachmentViews(this, attachmentStore) { drawerLayout }
        contextTokenCalibrationStore = ContextTokenCalibrationStore(applicationContext)
        uiSettings = uiSettingsStore.load()
        speechAvailability = SpeechDeviceProbe.availability(this, uiSettings.preferMacawSpeech)
        macawSpeech = MacawSpeechConnection(this, ::onMacawSpeechChanged)
        speechOutput = SpeechOutput(this, speechListener)
        voiceCommandStore = VoiceCommandStore(applicationContext)
        voiceCommandCheckPending = intent.getBooleanExtra(VoiceCommandInbox.EXTRA_CHECK_INBOX, false)
        pendingDrawerExportId = savedInstanceState?.getString(STATE_PENDING_DRAWER_EXPORT_ID)
        exportController = ChatExportController(
            activity = this,
            historyStore = historyStore,
            attachmentStore = attachmentStore,
            uiSettings = { uiSettings },
            snackbarAnchor = { drawerLayout },
            markdownPicker = markdownExportPicker,
        ).also { controller -> controller.restore(savedInstanceState) }
        pendingDictation = savedInstanceState?.getString(STATE_PENDING_DICTATION)
            ?.let { name -> runCatching { DictationMode.valueOf(name) }.getOrNull() }
        updateController = AppUpdateController(this)
        if (restoreTranscript(savedInstanceState)) {
            conversationContextState = historyStore.find(currentConversationId)?.contextState
                ?: ConversationContextState.EMPTY
        } else {
            restoreStoredConversation(
                intent.getStringExtra(ConversationNavigation.EXTRA_CONVERSATION_ID)
                    ?: historyStore.lastConversationId(),
            )
        }
        if (savedInstanceState == null) restoredComposerText = draftStore.load()
        restorePendingAttachments(savedInstanceState)
        title = getString(R.string.chat_screen_title)
        setContentView(createContentView())
        installBackNavigation()
        restoredComposerText?.let(input::setText)
        restoredSearchQuery?.takeIf(String::isNotBlank)?.let { query ->
            toolbar.post {
                showSearch()
                searchInput.setText(query)
                searchInput.setSelection(searchInput.text.length)
            }
        }
        renderEditingState()
        renderTranscript()
        renderTargetUi()
        applyUiSettings()
        historyStore.rememberLastConversation(currentConversationId)
        // Files read while the previous instance closed (rotation) arrive here.
        ChatAttachmentImportQueue.attach(attachmentImportReceiver)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(VoiceCommandInbox.EXTRA_CHECK_INBOX, false)) voiceCommandCheckPending = true
        if (intent.getBooleanExtra(WakeInbox.EXTRA_CHECK_INBOX, false) && WakeInbox.chat === wakeChat) takeWake()
        val conversationId = intent.getStringExtra(ConversationNavigation.EXTRA_CONVERSATION_ID)
            ?: return
        if (!generationAttached) {
            // A stopped chat may hold an outdated copy of its conversation; switch once attached.
            pendingConversationSwitch = conversationId
            return
        }
        if (conversationId != currentConversationId) switchConversation(conversationId)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, MENU_NEW_CONVERSATION, 0, R.string.chat_new_conversation).apply {
            icon = tintedDrawable(R.drawable.ic_add_24, appPalette.primaryText)
            setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        }
        menu.add(0, MENU_CONVERSATION_HISTORY, 1, R.string.chat_history_title).apply {
            icon = tintedDrawable(R.drawable.ic_history_24, appPalette.primaryText)
            setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        }
        searchMenuItem = menu.add(0, MENU_SEARCH, 2, R.string.chat_search_menu).apply {
            icon = tintedDrawable(R.drawable.ic_search_24, appPalette.primaryText)
            actionView = createSearchActionView()
            setShowAsAction(
                MenuItem.SHOW_AS_ACTION_IF_ROOM or MenuItem.SHOW_AS_ACTION_COLLAPSE_ACTION_VIEW,
            )
            setOnActionExpandListener(object : MenuItem.OnActionExpandListener {
                override fun onMenuItemActionExpand(item: MenuItem): Boolean {
                    searchExpanded = true
                    updateSearchControls()
                    toolbar.post {
                        tintToolbarIcons(toolbar)
                        focusSearchInput()
                    }
                    return true
                }

                override fun onMenuItemActionCollapse(item: MenuItem): Boolean {
                    clearSearchState()
                    toolbar.post { tintToolbarIcons(toolbar) }
                    return true
                }
            })
        }
        menu.add(0, MENU_EXPORT_MARKDOWN, 3, R.string.chat_export_markdown)
        menu.add(0, MENU_EXPORT_IMAGE, 3, R.string.chat_export_image)
        menu.add(0, MENU_APP_SETTINGS, 4, R.string.app_settings_title)
        toolbar.post { tintToolbarIcons(toolbar) }
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        renderOptionsMenuState(menu)
        toolbar.post { tintToolbarIcons(toolbar) }
        return super.onPrepareOptionsMenu(menu)
    }

    private fun renderOptionsMenuState(menu: Menu) {
        val hasSearchResults = searchMatches.isNotEmpty()
        menu.findItem(MENU_NEW_CONVERSATION)?.apply {
            title = getString(
                if (searchExpanded) R.string.chat_search_previous else R.string.chat_new_conversation,
            )
            icon = tintedDrawable(
                if (searchExpanded) R.drawable.ic_arrow_up_24 else R.drawable.ic_add_24,
                appPalette.primaryText,
            )
            isEnabled = if (searchExpanded) hasSearchResults else messages.isNotEmpty()
        }
        menu.findItem(MENU_CONVERSATION_HISTORY)?.apply {
            title = getString(
                if (searchExpanded) R.string.chat_search_next else R.string.chat_history_title,
            )
            icon = tintedDrawable(
                if (searchExpanded) R.drawable.ic_arrow_down_24 else R.drawable.ic_history_24,
                appPalette.primaryText,
            )
            isEnabled = !searchExpanded || hasSearchResults
        }
        menu.findItem(MENU_SEARCH)?.apply {
            isEnabled = searchExpanded || messages.any { message -> message.text.isNotBlank() }
            icon = tintedDrawable(R.drawable.ic_search_24, appPalette.primaryText)
        }
        // A reply still being generated is refused with a message rather than a disabled item (D155).
        listOf(MENU_EXPORT_MARKDOWN, MENU_EXPORT_IMAGE).forEach { id ->
            menu.findItem(id)?.apply {
                isVisible = !searchExpanded
                isEnabled = messages.isNotEmpty()
            }
        }
    }

    private fun refreshOptionsMenuState() {
        if (::toolbar.isInitialized) renderOptionsMenuState(toolbar.menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        MENU_NEW_CONVERSATION -> {
            if (searchExpanded) moveSearchResult(-1) else startNewConversation()
            true
        }
        MENU_CONVERSATION_HISTORY -> {
            if (searchExpanded) {
                moveSearchResult(1)
            } else {
                persistConversationNow()
                startActivity(Intent(this, ConversationHistoryActivity::class.java))
            }
            true
        }
        MENU_SEARCH -> {
            showSearch()
            true
        }
        MENU_EXPORT_MARKDOWN -> {
            requestConversationExport(currentConversationId, ChatExportKind.MARKDOWN)
            true
        }
        MENU_EXPORT_IMAGE -> {
            requestConversationExport(currentConversationId, ChatExportKind.IMAGE)
            true
        }
        MENU_APP_SETTINGS -> {
            startActivity(Intent(this, AppSettingsActivity::class.java))
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    /**
     * Exports what history holds for [conversationId] (D149, D155): the current conversation is saved
     * first, and a conversation whose reply is still being generated is refused until it finishes.
     */
    @VisibleForTesting
    internal fun requestConversationExport(conversationId: String, kind: ChatExportKind) {
        if (generationCoordinator.activeFor(conversationId) != null ||
            (conversationId == currentConversationId && isGenerating)
        ) {
            showSnackbar(drawerLayout, getString(R.string.chat_export_generating))
            return
        }
        if (conversationId == currentConversationId) persistConversationNow()
        exportController.start(conversationId, kind)
    }

    override fun onStart() {
        super.onStart()
        managerAttached = true
        renderManagerState(importCoordinator.attachManager(managerObserver))
        attachGeneration()
        macawSpeech.connect()
        WakeInbox.chat = wakeChat
        takeWake()
    }

    private fun attachGeneration() {
        val attachment = generationCoordinator.attach(generationObserver)
        generationAttached = true
        if (currentConversationId in attachment.changedConversationIds) {
            // A reply of this conversation finished while the chat was stopped.
            historyStore.find(currentConversationId)?.let { stored ->
                applyStoredConversation(stored)
                renderTranscript()
            }
        }
        applyGenerationState(attachment.active)
        val switchTo = pendingConversationSwitch
        pendingConversationSwitch = null
        if (switchTo != null && switchTo != currentConversationId) switchConversation(switchTo)
    }

    private fun detachGeneration() {
        if (!generationAttached) return
        generationCoordinator.detach(generationObserver)
        generationAttached = false
    }

    /** Mirrors the coordinator's [active] generation into the shown conversation. */
    private fun applyGenerationState(active: ChatGenerationSnapshot?) {
        val shown = active?.takeIf { generation -> generation.conversationId == currentConversationId }
        val message = shown?.let { generation ->
            messages.singleOrNull { message -> message.id == generation.assistantMessageId }
                ?.takeIf { message -> message.status == ChatMessageStatus.GENERATING }
        }
        if (
            shown != null && message != null &&
            (message.text != shown.text || message.target != shown.target || message.reasoning != shown.reasoning)
        ) {
            // What a reply grew by while the chat was stopped is followed like what it shows as it streams.
            val followOutput = uiSettings.followStreamingOutput && !searchExpanded && messagesScroll.isFollowing
            replaceMessage(message.copy(text = shown.text, target = shown.target, reasoning = shown.reasoning))
            if (followOutput) scrollToBottom()
        }
        val assistantMessageId = message?.id
        val changed = isGenerating != (assistantMessageId != null) || activeAssistantMessageId != assistantMessageId
        activeAssistantMessageId = assistantMessageId
        isGenerating = assistantMessageId != null
        if (!::sendButton.isInitialized) return
        if (changed) renderComposerState()
        renderContextUsage()
    }

    override fun onResume() {
        super.onResume()
        val latestSettings = uiSettingsStore.load()
        if (latestSettings != uiSettings) {
            val bubbleStylesChanged =
                latestSettings.userBubbleStyle != uiSettings.userBubbleStyle ||
                    latestSettings.assistantBubbleStyle != uiSettings.assistantBubbleStyle
            val reasoningChanged =
                latestSettings.showReasoningWhileGenerating != uiSettings.showReasoningWhileGenerating ||
                    latestSettings.collapseReasoningWhenDone != uiSettings.collapseReasoningWhenDone
            uiSettings = latestSettings
            if (bubbleStylesChanged && ::messagesColumn.isInitialized) {
                renderTranscript()
            } else if (reasoningChanged) {
                messages.forEach { message ->
                    messageViews[message.id]?.reasoning?.let { card -> updateReasoningCard(message, card) }
                }
            }
            applyUiSettings()
        }
        refreshTargetCatalog(importCoordinator.managerState())
        // A recognition model or the microphone permission of 3-Macaw Speech may have changed meanwhile.
        macawSpeech.refresh()
        // An enabled resident listener resumes on a visible screen only, with the user at the phone (roadmap D30, D249);
        // when the system ended its last process in the background without restarting it, the screen says so once (D247).
        residentScreen.onResume()
        refreshSpeechAvailability()
        refreshDrawerHistory()
        updateController.checkAutomaticallyIfDue()
        mainHandler.postDelayed(appearanceWait, APPEARANCE_WAIT_MILLIS)
    }

    override fun onPause() {
        mainHandler.removeCallbacks(appearanceWait)
        appearanceSettled = false
        residentScreen.onPause()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        residentScreen.onWindowFocusChanged(hasFocus)
    }

    // A cold start may recreate the chat once the AutoJs6 appearance is known; work started before
    // that (a voice command's reply and its reading) would be cut off.
    override fun defersAppearanceRecreation(): Boolean =
        isGenerating || readingMessageId != null || pendingDictation != null || voicePhase != VoicePhase.IDLE ||
            liveRun != null

    override fun onAppearanceSettled() {
        appearanceSettled = true
        processVoiceCommands()
        processWake()
    }

    override fun onStop() {
        if (WakeInbox.chat === wakeChat) WakeInbox.chat = null
        if (isChangingConfigurations) handWakeOver()
        // Leaving the chat stops reading and a voice conversation (roadmap D10, D13); our own
        // recognizer covering the chat is not leaving it.
        if (pendingDictation == null) {
            dispatchVoice(VoiceEvent.LeftChat)
            stopReading()
        }
        dropWakeTurn()
        // Leaving the chat cancels live dictation; what it wrote stays (roadmap D209, D215).
        cancelLiveDictation()
        macawSpeech.disconnect()
        persistComposerDraft()
        // Store every character generated so far, not only what the last 32 ms delivery showed.
        generationCoordinator.activeFor(currentConversationId)?.let(::applyGenerationState)
        persistConversationNow()
        detachGeneration()
        if (managerAttached) {
            importCoordinator.detachManager(managerObserver)
            managerAttached = false
        }
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        // Before API 28 this runs before onStop: the saved input box must not keep a session's gray partial.
        cancelLiveDictation()
        if (isChangingConfigurations) handWakeOver() else dropWakeTurn()
        // On API 28+ this runs after onStop, which already persisted; a detached chat must not
        // overwrite a reply the coordinator may write meanwhile.
        persistConversationNow()
        val savedMessages = messagesForSavedState()
        outState.putLongArray(STATE_MESSAGE_IDS, savedMessages.map(ChatMessage::id).toLongArray())
        outState.putStringArrayList(
            STATE_MESSAGE_ROLES,
            ArrayList(savedMessages.map { message -> message.role.name }),
        )
        outState.putStringArrayList(
            STATE_MESSAGE_STATUSES,
            ArrayList(savedMessages.map { message -> message.status.name }),
        )
        outState.putStringArrayList(
            STATE_MESSAGE_TEXTS,
            ArrayList(savedMessages.map(ChatMessage::text)),
        )
        outState.putLongArray(
            STATE_MESSAGE_INPUT_TOKENS,
            savedMessages.map { message -> message.usage?.inputTokens ?: NO_USAGE }.toLongArray(),
        )
        outState.putLongArray(
            STATE_MESSAGE_OUTPUT_TOKENS,
            savedMessages.map { message -> message.usage?.outputTokens ?: NO_USAGE }.toLongArray(),
        )
        outState.putLongArray(
            STATE_MESSAGE_DURATION_MILLIS,
            savedMessages.map { message -> message.usage?.durationMillis ?: NO_USAGE }.toLongArray(),
        )
        outState.putStringArrayList(
            STATE_MESSAGE_TARGET_IDS,
            ArrayList(savedMessages.map { message -> message.target?.targetId.orEmpty() }),
        )
        outState.putStringArrayList(
            STATE_MESSAGE_TARGET_PROVIDER_IDS,
            ArrayList(savedMessages.map { message -> message.target?.providerId.orEmpty() }),
        )
        outState.putStringArrayList(
            STATE_MESSAGE_TARGET_MODEL_IDS,
            ArrayList(savedMessages.map { message -> message.target?.modelId.orEmpty() }),
        )
        outState.putStringArrayList(
            STATE_MESSAGE_TARGET_NAMES,
            ArrayList(savedMessages.map { message -> message.target?.displayName.orEmpty() }),
        )
        outState.putStringArrayList(
            STATE_MESSAGE_TARGET_LOCALITIES,
            ArrayList(savedMessages.map { message -> message.target?.locality?.name.orEmpty() }),
        )
        outState.putLong(STATE_NEXT_MESSAGE_ID, nextMessageId)
        outState.putString(STATE_CONVERSATION_ID, currentConversationId)
        outState.putLong(STATE_CONVERSATION_CREATED_AT, conversationCreatedAtMillis)
        outState.putLong(STATE_CONVERSATION_UPDATED_AT, conversationUpdatedAtMillis)
        saveConversationTarget(outState)
        outState.putString(STATE_EFFORT_OVERRIDE, conversationEffortOverride?.persistentId)
        outState.putString(STATE_FAST_OVERRIDE, conversationFastOverride?.toString())
        outState.putString(STATE_COMPOSER_TEXT, input.text.toString())
        outState.putString(
            STATE_SEARCH_QUERY,
            if (::searchInput.isInitialized) searchInput.text.toString() else restoredSearchQuery,
        )
        editingMessageId?.let { id -> outState.putLong(STATE_EDITING_MESSAGE_ID, id) }
        outState.putString(STATE_DRAFT_BEFORE_EDITING, draftBeforeEditing)
        outState.putString(STATE_PENDING_DRAWER_EXPORT_ID, pendingDrawerExportId)
        exportController.save(outState)
        outState.putString(STATE_PENDING_DICTATION, pendingDictation?.name)
        outState.putByteArray(STATE_PENDING_ATTACHMENTS, ChatAttachmentCodec.encode(pendingAttachments))
        persistComposerDraft()
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        persistComposerDraft()
        destroyed = true
        updateController.cancel()
        if (managerAttached) {
            importCoordinator.detachManager(managerObserver)
            managerAttached = false
        }
        // The generation, its backend and summary checkpoints outlive this instance (roadmap D77):
        // a recreated chat attaches to them again, and a reply that finishes meanwhile is written
        // to history by the coordinator.
        persistConversationNow()
        detachGeneration()
        mainHandler.removeCallbacksAndMessages(null)
        cancelLiveDictation()
        if (::macawSpeech.isInitialized) macawSpeech.disconnect()
        if (::speechOutput.isInitialized) speechOutput.shutdown()
        ChatAttachmentImportQueue.detach(attachmentImportReceiver)
        if (::attachmentViews.isInitialized) attachmentViews.shutdown()
        if (::exportController.isInitialized) exportController.shutdown()
        super.onDestroy()
    }

    private fun createContentView(): View {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(appPalette.windowBackground)
        }

        val statusBarBackground = createStatusBarBackground()
        content.addView(
            statusBarBackground,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0),
        )
        toolbar = createAppToolbar(
            R.string.app_name,
            showBack = false,
        )
        toolbar.navigationIcon = tintedDrawable(R.drawable.ic_menu_24, appPalette.primaryText)
        toolbar.setNavigationContentDescription(R.string.navigation_open_drawer)
        toolbar.setNavigationOnClickListener {
            persistConversationNow()
            refreshDrawerHistory()
            drawerLayout.openDrawer(GravityCompat.START)
        }
        content.addView(toolbar)
        content.addView(createTargetBar())
        content.addView(View(this).apply { setBackgroundColor(appPalette.divider) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))

        val conversationFrame = FrameLayout(this)
        messagesColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipToPadding = false
            setPaddingRelative(dp(12), dp(18), dp(12), dp(24))
            // Fade new messages in; keep size changes instant so streaming stays calm.
            layoutTransition = android.animation.LayoutTransition().apply {
                disableTransitionType(android.animation.LayoutTransition.CHANGING)
                disableTransitionType(android.animation.LayoutTransition.CHANGE_APPEARING)
                disableTransitionType(android.animation.LayoutTransition.CHANGE_DISAPPEARING)
                disableTransitionType(android.animation.LayoutTransition.DISAPPEARING)
            }
        }
        messagesScroll = ChatMessagesScrollView(this, dp(NEAR_BOTTOM_DP)) { uiSettings.followStreamingOutput }.apply {
            isFillViewport = true
            clipToPadding = false
            addView(
                messagesColumn,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
        conversationFrame.addView(
            messagesScroll,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        emptyState = createEmptyState()
        emptyStateScroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            isVerticalScrollBarEnabled = false
            addView(
                emptyState,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
        conversationFrame.addView(
            emptyStateScroll,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        scrollToBottomButton = android.widget.ImageButton(this).apply {
            background = roundedRippleFill(
                appPalette.surface,
                accentRipple(appPalette.accent),
                Ui.RADIUS_SHEET,
                appPalette.outline,
            )
            setImageDrawable(tintedDrawable(R.drawable.ic_arrow_down_24, appPalette.primaryText))
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = getString(R.string.chat_scroll_to_bottom)
            visibility = View.GONE
            elevation = dp(2).toFloat()
            setOnClickListener { scrollToBottom() }
        }
        conversationFrame.addView(
            scrollToBottomButton,
            FrameLayout.LayoutParams(dp(44), dp(44), Gravity.BOTTOM or Gravity.END).apply {
                marginEnd = dp(16)
                bottomMargin = dp(16)
            },
        )
        messagesScroll.setOnScrollChangeListener { _, _, _, _, _ -> updateScrollToBottomButton() }
        messagesColumn.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft) refreshBubbleWidths()
            updateScrollToBottomButton()
        }
        content.addView(
            conversationFrame,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            ),
        )
        val composer = createComposer()
        content.addView(composer)

        val navigationDrawer = createNavigationDrawer()

        drawerLayout = DrawerLayout(this).apply {
            setBackgroundColor(appPalette.windowBackground)
            addView(
                content,
                DrawerLayout.LayoutParams(
                    DrawerLayout.LayoutParams.MATCH_PARENT,
                    DrawerLayout.LayoutParams.MATCH_PARENT,
                ),
            )
            addView(
                navigationDrawer,
                DrawerLayout.LayoutParams(
                    navigationDrawerWidth(),
                    DrawerLayout.LayoutParams.MATCH_PARENT,
                ).apply { gravity = GravityCompat.START },
            )
        }
        applyChatSystemBarInsets(content, composer, navigationDrawer, statusBarBackground)
        return drawerLayout
    }

    private fun applyChatSystemBarInsets(
        content: View,
        composer: View,
        navigationDrawer: View,
        statusBarBackground: View,
    ) {
        val contentPadding = ViewPadding.from(content)
        val composerPadding = ViewPadding.from(composer)
        applySystemBarInsets(drawerLayout) { bars ->
            content.setPadding(
                contentPadding.left + bars.left,
                contentPadding.top,
                contentPadding.right + bars.right,
                contentPadding.bottom,
            )
            updateStatusBarBackgroundHeight(statusBarBackground, bars.top)
            composer.setPadding(
                composerPadding.left,
                composerPadding.top,
                composerPadding.right,
                composerPadding.bottom + bars.bottom,
            )
            applyDrawerSystemBarMargins(navigationDrawer, bars)
        }
    }

    private fun updateStatusBarBackgroundHeight(statusBarBackground: View, height: Int) {
        val params = statusBarBackground.layoutParams ?: return
        if (params.height == height) return
        params.height = height
        statusBarBackground.layoutParams = params
    }

    private fun applyDrawerSystemBarMargins(
        navigationDrawer: View,
        bars: SystemBarPadding,
    ) {
        val params = navigationDrawer.layoutParams as? DrawerLayout.LayoutParams ?: return
        if (
            params.leftMargin == bars.left &&
            params.topMargin == bars.top &&
            params.rightMargin == bars.right &&
            params.bottomMargin == bars.bottom
        ) {
            return
        }
        params.setMargins(bars.left, bars.top, bars.right, bars.bottom)
        navigationDrawer.layoutParams = params
    }

    private fun createTargetBar(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPaddingRelative(dp(16), dp(2), dp(16), dp(8))

        val capsule = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            contentDescription = getString(R.string.chat_open_model_switcher)
            minimumHeight = dp(36)
            background = roundedRippleFill(
                appPalette.surfaceVariant,
                accentRipple(appPalette.accent),
                Ui.RADIUS_BUBBLE,
            )
            setPaddingRelative(dp(12), dp(4), dp(10), dp(4))
            setOnClickListener { showTargetSelector() }

            // The explicit Local/Cloud badge is a product invariant; keep it prominent.
            targetLocalityStatus = TextView(context).apply {
                val mainColor = AppColorPolicy.readableAccent(
                    appPalette.accent,
                    appPalette.surfaceVariant,
                )
                textSize = 10.5f
                typeface = Ui.mediumTypeface
                setTextColor(mainColor)
                background = roundedFill(Color.TRANSPARENT, Ui.RADIUS_BUBBLE, mainColor)
                setPaddingRelative(dp(8), dp(2), dp(8), dp(2))
            }
            addView(
                targetLocalityStatus,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { marginEnd = dp(8) },
            )
            targetStatus = TextView(context).apply {
                textSize = 12.5f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(appPalette.primaryText)
            }
            addView(
                targetStatus,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            // Effort and fast badges of the conversation (P2.4); local targets never show them.
            fun generationBadge() = TextView(context).apply {
                textSize = 10.5f
                typeface = Ui.mediumTypeface
                maxLines = 1
                setTextColor(appPalette.secondaryText)
                background = roundedFill(Color.TRANSPARENT, Ui.RADIUS_BUBBLE, appPalette.outline)
                setPaddingRelative(dp(6), dp(1), dp(6), dp(1))
                visibility = View.GONE
            }
            targetEffortBadge = generationBadge()
            targetFastBadge = generationBadge()
            listOf(targetEffortBadge, targetFastBadge).forEach { badge ->
                addView(
                    badge,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { marginStart = dp(6) },
                )
            }
            addView(
                ImageView(context).apply {
                    setImageDrawable(
                        tintedDrawable(R.drawable.ic_chevron_right_24, appPalette.secondaryText),
                    )
                    alpha = 0.7f
                },
                LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginStart = dp(6) },
            )
        }
        addView(
            capsule,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        contextUsageStatus = TextView(context).apply {
            textSize = 11f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(appPalette.secondaryText)
            isClickable = true
            isFocusable = true
            background = boundedRipple(accentRipple(appPalette.accent), Ui.RADIUS_CONTROL)
            setPaddingRelative(dp(8), dp(4), dp(8), dp(3))
            setOnClickListener { showContextUsageDialog() }
        }
        addView(
            contextUsageStatus,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(2) },
        )
    }

    private fun createSearchActionView(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumWidth = (resources.displayMetrics.widthPixels - dp(208))
            .coerceIn(dp(120), dp(240))
        layoutParams = Toolbar.LayoutParams(
            Toolbar.LayoutParams.MATCH_PARENT,
            Toolbar.LayoutParams.MATCH_PARENT,
        )
        setPaddingRelative(dp(4), 0, dp(4), 0)

        searchInput = EditText(context).apply {
            hint = getString(R.string.chat_search_hint)
            textSize = 18f
            maxLines = 1
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = false
            minimumHeight = 0
            setTextColor(appPalette.primaryText)
            setHintTextColor(appPalette.secondaryText)
            setPaddingRelative(0, 0, 0, 0)
            background = null
            tintEditText(this)
            backgroundTintList = null
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    hideKeyboard(this)
                    true
                } else {
                    false
                }
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(
                    value: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int,
                ) = Unit

                override fun onTextChanged(
                    value: CharSequence?,
                    start: Int,
                    before: Int,
                    count: Int,
                ) {
                    pendingSearchRefresh?.let(::removeCallbacks)
                    val refresh = Runnable {
                        if (searchExpanded) {
                            refreshSearchResults(selectFirst = true, locate = true)
                        }
                    }
                    pendingSearchRefresh = refresh
                    postDelayed(refresh, SEARCH_DEBOUNCE_MILLIS)
                }

                override fun afterTextChanged(value: Editable?) = Unit
            })
        }
        addView(
            searchInput,
            LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1f,
            ),
        )
    }

    private fun createNavigationDrawer(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        elevation = dp(16).toFloat()
        setBackgroundColor(appPalette.windowBackground)

        addView(TextView(context).apply {
            text = getString(R.string.chat_history_title)
            textSize = 16f
            typeface = Ui.mediumTypeface
            setTextColor(appPalette.primaryText)
            setPaddingRelative(dp(20), dp(20), dp(20), dp(12))
        })
        addView(
            ScrollView(context).apply {
                isFillViewport = true
                drawerHistoryColumn = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPaddingRelative(dp(10), 0, dp(10), dp(12))
                }
                addView(drawerHistoryColumn)
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            ),
        )
        addView(
            View(context).apply { setBackgroundColor(appPalette.divider) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)),
        )
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPaddingRelative(dp(4), dp(5), dp(4), dp(5))
            addView(
                drawerActionButton(R.drawable.ic_settings_24, R.string.app_settings_title) {
                    startActivity(Intent(this@ChatActivity, AppSettingsActivity::class.java))
                },
                LinearLayout.LayoutParams(0, dp(60), 1f),
            )
            addView(
                drawerActionButton(R.drawable.ic_restart_24, R.string.drawer_restart) {
                    restartApplication()
                },
                LinearLayout.LayoutParams(0, dp(60), 1f),
            )
            addView(
                drawerActionButton(R.drawable.ic_exit_24, R.string.drawer_exit) {
                    exitApplication()
                },
                LinearLayout.LayoutParams(0, dp(60), 1f),
            )
        })
        refreshDrawerHistory()
    }

    private fun drawerActionButton(
        iconResource: Int,
        titleResource: Int,
        action: () -> Unit,
    ) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        contentDescription = getString(titleResource)
        background = boundedRipple(accentRipple(appPalette.accent), Ui.RADIUS_CONTROL)
        addView(ImageView(context).apply {
            setImageDrawable(tintedDrawable(iconResource, appPalette.secondaryText))
            contentDescription = null
        }, LinearLayout.LayoutParams(dp(22), dp(22)))
        addView(TextView(context).apply {
            text = getString(titleResource)
            textSize = 11f
            gravity = Gravity.CENTER
            maxLines = 1
            setTextColor(appPalette.secondaryText)
            setPaddingRelative(0, dp(5), 0, 0)
        })
        setOnClickListener {
            drawerLayout.closeDrawer(GravityCompat.START)
            action()
        }
    }

    private fun navigationDrawerWidth(): Int {
        val screenWidthDp = resources.configuration.screenWidthDp.toFloat()
        val targetWidthDp = 300f.coerceAtMost(screenWidthDp * 0.85f)
        return dp(targetWidthDp.toInt())
    }

    private fun refreshDrawerHistory() {
        if (!::drawerHistoryColumn.isInitialized) return
        val conversations = historyStore.loadAll()
        drawerHistoryColumn.removeAllViews()
        if (conversations.isEmpty()) {
            drawerHistoryColumn.addView(TextView(this).apply {
                text = getString(R.string.chat_history_empty_title)
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(appPalette.secondaryText)
                setPaddingRelative(dp(18), dp(42), dp(18), dp(28))
            })
            return
        }
        conversations.forEach { conversation ->
            drawerHistoryColumn.addView(drawerHistoryRow(conversation))
        }
    }

    private fun drawerHistoryRow(conversation: StoredConversation): View {
        val messageCount = conversation.messages.count { message ->
            message.role != ChatMessageRole.NOTICE
        }
        val updated = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(conversation.updatedAtMillis))
        val countAndTime = getString(R.string.chat_history_count_and_time, messageCount, updated)
        val metadata = conversation.target?.let { snapshot ->
            getString(R.string.chat_history_metadata, countAndTime, targetDisplayName(snapshot))
        } ?: countAndTime
        val current = conversation.id == currentConversationId
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            contentDescription = conversation.title
            setPaddingRelative(dp(12), dp(11), dp(12), dp(11))
            background = if (current) {
                roundedRippleFill(
                    accentTone(appPalette.accent),
                    accentRipple(appPalette.accent),
                    Ui.RADIUS_CONTROL,
                )
            } else {
                boundedRipple(accentRipple(appPalette.accent), Ui.RADIUS_CONTROL)
            }
            addView(TextView(context).apply {
                text = conversation.title
                textSize = 14.5f
                typeface = if (current) Ui.mediumTypeface else Typeface.DEFAULT
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(appPalette.primaryText)
            })
            addView(TextView(context).apply {
                text = metadata
                textSize = 11f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(appPalette.secondaryText)
                setPaddingRelative(0, dp(5), 0, 0)
            })
            setOnClickListener {
                drawerLayout.closeDrawer(GravityCompat.START)
                if (conversation.id != currentConversationId) switchConversation(conversation.id)
            }
            setOnLongClickListener {
                showDrawerHistoryActions(conversation)
                true
            }
        }.also { row ->
            row.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(4) }
        }
    }

    /** Instrumentation only: the last conversation menu shown in the drawer (P7.2). */
    @VisibleForTesting
    internal var drawerActionsDialog: AlertDialog? = null
        private set

    private fun showDrawerHistoryActions(conversation: StoredConversation) {
        val actions = DrawerConversationAction.entries
        drawerActionsDialog = materialDialog()
            .setTitle(conversation.title)
            .setItems(actions.map { action -> getString(action.labelResource) }.toTypedArray()) { _, index ->
                when (actions[index]) {
                    DrawerConversationAction.COPY_ALL -> copyDrawerConversation(conversation)
                    DrawerConversationAction.EXPORT -> beginDrawerConversationExport(conversation)
                    DrawerConversationAction.EXPORT_MARKDOWN ->
                        requestConversationExport(conversation.id, ChatExportKind.MARKDOWN)
                    DrawerConversationAction.SHARE_IMAGE ->
                        requestConversationExport(conversation.id, ChatExportKind.IMAGE)
                    DrawerConversationAction.DELETE -> confirmDrawerConversationDeletion(conversation)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
            .also(::tintDialogButtons)
    }

    private fun copyDrawerConversation(conversation: StoredConversation) {
        val transcript = ConversationTranscriptFormatter.format(
            conversations = listOf(conversation),
            userLabel = getString(R.string.chat_history_role_user),
            assistantLabel = getString(R.string.chat_history_role_assistant),
            noticeLabel = getString(R.string.chat_history_role_notice),
        )
        getSystemService(ClipboardManager::class.java).setPrimaryClip(
            ClipData.newPlainText(getString(R.string.chat_history_clipboard_label), transcript),
        )
        showSnackbar(drawerLayout, getString(R.string.chat_history_copied, 1))
    }

    private fun beginDrawerConversationExport(conversation: StoredConversation) {
        pendingDrawerExportId = conversation.id
        val timestamp = SimpleDateFormat(EXPORT_TIMESTAMP_PATTERN, Locale.US).format(Date())
        drawerExportPicker.launch("3-stone-ai-conversation-$timestamp.3sac")
    }

    private fun exportDrawerConversation(uri: Uri) {
        val conversation = historyStore.find(pendingDrawerExportId)
        val result = runCatching {
            requireNotNull(conversation) { "The conversation is no longer available" }
            val bytes = ConversationHistoryCodec.encode(listOf(conversation))
            contentResolver.openOutputStream(uri, "w")?.use { output -> output.write(bytes) }
                ?: error("The selected export document could not be opened")
        }
        showSnackbar(
            drawerLayout,
            getString(
                if (result.isSuccess) R.string.chat_history_export_succeeded
                else R.string.chat_history_export_failed,
            ),
            com.google.android.material.snackbar.Snackbar.LENGTH_LONG,
        )
    }

    private fun confirmDrawerConversationDeletion(conversation: StoredConversation) {
        materialDialog()
            .setTitle(R.string.chat_history_delete_single_title)
            .setMessage(getString(R.string.chat_history_delete_single_message, conversation.title))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.chat_history_delete_selected) { _, _ ->
                val deletingCurrent = conversation.id == currentConversationId
                if (deletingCurrent) {
                    // Stop first because stopping a streamed response persists its final state.
                    // Clearing the in-memory branch after deletion then prevents the regular
                    // new-conversation path from reviving the just-deleted history entry.
                    if (isGenerating) stopGeneration(showToast = false) else persistConversationNow()
                    historyStore.delete(setOf(conversation.id))
                    messages.clear()
                    allowDeletedConversationRevival = false
                    startNewConversation()
                    refreshDrawerHistory()
                } else {
                    historyStore.delete(setOf(conversation.id))
                    refreshDrawerHistory()
                }
            }
            .show()
            .also { dialog ->
                tintDialogButtons(dialog)
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    ?.setTextColor(getColor(R.color.validation_error))
            }
    }

    private fun installBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    drawerLayout.isDrawerOpen(GravityCompat.START) ->
                        drawerLayout.closeDrawer(GravityCompat.START)
                    searchExpanded -> closeSearch()
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })
    }

    private fun restartApplication() {
        persistConversationNow()
        val component = packageManager.getLaunchIntentForPackage(packageName)?.component
        if (component == null) {
            recreate()
            return
        }
        startActivity(Intent.makeRestartActivityTask(component))
    }

    private fun exitApplication() {
        persistConversationNow()
        finishAndRemoveTask()
    }

    private fun createEmptyState(): LinearLayout {
        val firstSuggestion = suggestionButton(R.string.chat_suggestion_explain)
        val secondSuggestion = suggestionButton(R.string.chat_suggestion_code)
        val thirdSuggestion = suggestionButton(R.string.chat_suggestion_plan)
        suggestionButtons = listOf(firstSuggestion, secondSuggestion, thirdSuggestion)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPaddingRelative(dp(36), dp(24), dp(36), dp(24))

            addView(
                ImageView(context).apply {
                    setImageResource(R.mipmap.ic_launcher)
                    contentDescription = null
                },
                LinearLayout.LayoutParams(dp(96), dp(96)),
            )
            emptyTitle = TextView(context).apply {
                textSize = Ui.TEXT_PAGE_TITLE
                gravity = Gravity.CENTER
                typeface = Ui.mediumTypeface
                setTextColor(appPalette.primaryText)
                setPaddingRelative(0, dp(4), 0, dp(8))
            }
            addView(emptyTitle)
            emptyDescription = TextView(context).apply {
                textSize = Ui.TEXT_BODY
                gravity = Gravity.CENTER
                setTextColor(appPalette.secondaryText)
                setLineSpacing(0f, Ui.LINE_SPACING_BODY)
            }
            addView(
                emptyDescription,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
            emptyActionButton = this@ChatActivity.filledButton(R.string.chat_choose_target) {
                showTargetSelector()
            }
            addView(emptyActionButton, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(16) })
            suggestionButtons.forEach { suggestion ->
                addView(
                    suggestion,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = dp(8) },
                )
            }
        }
    }

    private fun suggestionButton(textResource: Int): Button =
        MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            text = getString(textResource)
            isAllCaps = false
            textSize = Ui.TEXT_BODY
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            insetTop = 0
            insetBottom = 0
            minHeight = dp(52)
            minimumHeight = dp(52)
            setTextColor(appPalette.primaryText)
            rippleColor = ColorStateList.valueOf(accentRipple(appPalette.accent))
            background = roundedFill(appPalette.surface, Ui.RADIUS_CARD, appPalette.outline)
            backgroundTintList = null
            setPaddingRelative(dp(16), dp(12), dp(16), dp(12))
            setOnClickListener { sendSuggestedPrompt(text.toString()) }
        }

    private fun createComposer(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(appPalette.windowBackground)

        // Reading and voice conversation state with its stop or exit action (roadmap D13, D18).
        voiceStatusBar = LinearLayout(context).apply {
            tag = ChatViewTags.VOICE_STATUS
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            background = roundedRippleFill(
                accentTone(appPalette.accent),
                accentRipple(appPalette.accent),
                Ui.RADIUS_CONTROL,
            )
            setPaddingRelative(dp(12), dp(2), dp(4), dp(2))
            setOnClickListener { onVoiceStatusTapped() }
            voiceStatusIcon = ImageView(context)
            addView(
                voiceStatusIcon,
                LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(8) },
            )
            voiceStatusLabel = TextView(context).apply {
                textSize = 12.5f
                typeface = Ui.mediumTypeface
                setTextColor(appPalette.accent)
            }
            addView(
                voiceStatusLabel,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            voiceStatusAction = ImageView(context).apply {
                tag = ChatViewTags.VOICE_STATUS_ACTION
                setImageDrawable(tintedDrawable(R.drawable.ic_close_24, appPalette.accent))
                isClickable = true
                isFocusable = true
                scaleType = ImageView.ScaleType.CENTER
                applySelectableBackground(this)
                setOnClickListener { onVoiceStatusAction() }
            }
            addView(voiceStatusAction, LinearLayout.LayoutParams(dp(36), dp(36)))
        }
        addView(
            voiceStatusBar,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginStart = dp(12)
                marginEnd = dp(12)
                topMargin = dp(8)
            },
        )

        editingBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            background = roundedFill(accentTone(appPalette.accent), Ui.RADIUS_CONTROL)
            setPaddingRelative(dp(12), dp(2), dp(4), dp(2))
            addView(
                ImageView(context).apply {
                    setImageDrawable(tintedDrawable(R.drawable.ic_edit_24, appPalette.accent))
                },
                LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(8) },
            )
            editingLabel = TextView(context).apply {
                text = getString(R.string.chat_editing_message)
                textSize = 12.5f
                typeface = Ui.mediumTypeface
                setTextColor(appPalette.accent)
            }
            addView(
                editingLabel,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(
                ImageView(context).apply {
                    setImageDrawable(tintedDrawable(R.drawable.ic_close_24, appPalette.accent))
                    isClickable = true
                    isFocusable = true
                    contentDescription = getString(R.string.chat_cancel_editing)
                    scaleType = ImageView.ScaleType.CENTER
                    applySelectableBackground(this)
                    setOnClickListener { cancelEditing() }
                },
                LinearLayout.LayoutParams(dp(36), dp(36)),
            )
        }
        addView(
            editingBar,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginStart = dp(12)
                marginEnd = dp(12)
                topMargin = dp(8)
            },
        )

        // Files picked for the next message (P4.1); hidden while a sent message is edited.
        attachmentBar = attachmentViews.createComposerBar()
        addView(
            attachmentBar,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginStart = dp(12)
                marginEnd = dp(12)
                topMargin = dp(8)
            },
        )

        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            isBaselineAligned = false

            // "+" for pictures and files (P4.1); it stays tappable to explain why it is unavailable.
            attachButton = android.widget.ImageButton(context).apply {
                tag = ChatViewTags.COMPOSER_ATTACH
                scaleType = ImageView.ScaleType.CENTER
                setImageDrawable(tintedDrawable(R.drawable.ic_add_24, appPalette.secondaryText))
                contentDescription = getString(R.string.chat_attachment_add)
                applySelectableBackground(this)
                setOnClickListener { view -> onAttachClicked(view) }
            }
            addView(attachButton, LinearLayout.LayoutParams(dp(40), dp(46)).apply {
                gravity = Gravity.BOTTOM
                marginEnd = dp(4)
            })

            input = EditText(context).apply {
                tag = ChatViewTags.COMPOSER_INPUT
                textSize = uiSettings.fontSize.inputSp
                maxLines = 6
                minLines = 1
                minimumHeight = dp(COMPOSER_CONTROL_MIN_HEIGHT_DP)
                minHeight = dp(COMPOSER_CONTROL_MIN_HEIGHT_DP)
                inputType = InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                    InputType.TYPE_TEXT_FLAG_MULTI_LINE
                imeOptions = editorImeOptions()
                filters = arrayOf(
                    InputFilter.LengthFilter(ChatConversationPolicy.MAXIMUM_INPUT_CHARACTERS),
                )
                setTextColor(appPalette.primaryText)
                setHintTextColor(appPalette.secondaryText)
                setPaddingRelative(dp(16), dp(10), dp(16), dp(10))
                background = null
                tintEditText(this)
                setOnEditorActionListener { _, actionId, _ ->
                    if (
                        uiSettings.enterKeyBehavior == EnterKeyBehavior.SEND &&
                        actionId == EditorInfo.IME_ACTION_SEND
                    ) {
                        sendCurrentMessage()
                        true
                    } else {
                        false
                    }
                }
                setOnKeyListener { _, keyCode, event ->
                    if (keyCode != KeyEvent.KEYCODE_ENTER || event.action != KeyEvent.ACTION_DOWN) {
                        return@setOnKeyListener false
                    }
                    val shouldSend = when (uiSettings.enterKeyBehavior) {
                        EnterKeyBehavior.SEND -> !event.isShiftPressed
                        EnterKeyBehavior.NEW_LINE -> event.isCtrlPressed
                    }
                    if (shouldSend) {
                        sendCurrentMessage()
                        true
                    } else {
                        false
                    }
                }
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(value: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(value: CharSequence?, start: Int, before: Int, count: Int) {
                        renderComposerState()
                        persistComposerDraft()
                    }
                    override fun afterTextChanged(value: Editable?) = Unit
                })
            }
            addView(
                FrameLayout(context).apply {
                    minimumHeight = dp(COMPOSER_CONTROL_MIN_HEIGHT_DP)
                    background = roundedFill(
                        appPalette.surface,
                        COMPOSER_CORNER_RADIUS_DP,
                        appPalette.outline,
                    )
                    addView(
                        input,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                        ),
                    )
                    // Inside the field and apart from send/stop (roadmap D23); shown only when a
                    // recognizer resolves, and usable while a reply streams because it only edits text.
                    micButton = android.widget.ImageButton(context).apply {
                        tag = ChatViewTags.COMPOSER_MIC
                        scaleType = ImageView.ScaleType.CENTER
                        setImageDrawable(tintedDrawable(R.drawable.ic_mic_24, appPalette.secondaryText))
                        contentDescription = getString(R.string.speech_dictate)
                        visibility = View.GONE
                        applySelectableBackground(this)
                        setOnClickListener {
                            // Pressed again while dictating live: the current sentence is finished (D209).
                            if (liveRun != null) {
                                finishLiveDictation()
                                return@setOnClickListener
                            }
                            if (voicePhase != VoicePhase.IDLE) dispatchVoice(VoiceEvent.Exit)
                            startComposerDictation()
                        }
                        // Long press starts a voice conversation (roadmap D13).
                        setOnLongClickListener {
                            if (liveRun != null) finishLiveDictation() else startVoiceConversation()
                            true
                        }
                        ViewCompat.replaceAccessibilityAction(
                            this,
                            AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_LONG_CLICK,
                            getString(R.string.speech_conversation_start),
                            null,
                        )
                    }
                    addView(
                        micButton,
                        FrameLayout.LayoutParams(
                            dp(COMPOSER_MIC_SIZE_DP),
                            dp(COMPOSER_MIC_SIZE_DP),
                            Gravity.END or Gravity.BOTTOM,
                        ).apply {
                            marginEnd = dp(COMPOSER_MIC_INSET_DP)
                            bottomMargin = dp(COMPOSER_MIC_INSET_DP)
                        },
                    )
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    gravity = Gravity.BOTTOM
                },
            )

            val onPrimary = appPalette.onPrimary
            sendButton = android.widget.ImageButton(context).apply {
                tag = ChatViewTags.COMPOSER_SEND
                scaleType = ImageView.ScaleType.CENTER
                background = roundedRippleFill(
                    android.graphics.Color.WHITE,
                    AppColorPolicy.withAlpha(onPrimary, 0x33),
                    COMPOSER_CORNER_RADIUS_DP,
                )
                backgroundTintList = ColorStateList(
                    arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                    intArrayOf(appPalette.surfaceVariant, appPalette.primary),
                )
                imageTintList = ColorStateList(
                    arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                    intArrayOf(AppColorPolicy.withAlpha(appPalette.secondaryText, 0x99), onPrimary),
                )
                setImageResource(R.drawable.ic_send_24)
                contentDescription = getString(R.string.chat_send)
                setOnClickListener {
                    if (isGenerating) {
                        stopGeneration()
                        dispatchVoice(VoiceEvent.GenerationStopped)
                    } else {
                        sendCurrentMessage()
                    }
                }
            }
            addView(sendButton, LinearLayout.LayoutParams(dp(46), dp(46)).apply {
                gravity = Gravity.BOTTOM
                marginStart = dp(8)
            })
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            marginStart = dp(12)
            marginEnd = dp(12)
            topMargin = dp(6)
        })

        setPaddingRelative(0, 0, 0, dp(10))
    }

    private fun syncComposerControlHeight() {
        if (!::input.isInitialized) return
        input.minimumHeight = dp(COMPOSER_CONTROL_MIN_HEIGHT_DP)
        input.minHeight = dp(COMPOSER_CONTROL_MIN_HEIGHT_DP)
    }

    private fun renderManagerState(state: ModelManagerState) {
        refreshTargetCatalog(state)
        processVoiceCommands()
        processWake()
    }

    /** The resident listener opened this chat for a wake word (roadmap D211), or it was about to when the chat came back. */
    private fun takeWake() {
        val turn = WakeInbox.take() ?: return
        if (acceptWake(turn)) {
            turn.shown = true
        } else {
            turn.cancelled = true
            if (!turn.ended) WakeInbox.discardRound?.invoke()
        }
    }

    /** The chat is being recreated (the AutoJs6 appearance arrived, the screen turned): the next one takes the round. */
    private fun handWakeOver() {
        val turn = wakeTurn ?: return
        wakeTurn = null
        wakeComposer?.discardPartial()
        wakeComposer = null
        turn.shown = false
        turn.opening = true
        WakeInbox.waiting = turn
    }

    /**
     * Takes a wake word when the chat can listen to its round. While a reply is read, a sentence with a wake word is the
     * loudspeaker (D212); a voice conversation that began with the microphone button is not interrupted (D206).
     */
    private fun acceptWake(turn: WakeTurn): Boolean {
        if (destroyed || pendingDictation != null || liveRun != null || wakeTurn != null) return false
        if (WakeEcho.ignores(speechOutput.sounding(WakeEcho.GRACE_MILLIS), ResidentListener.settings(this).read().keywords)) {
            return false
        }
        if (voicePhase != VoicePhase.IDLE && (wakeConversationId == null || voicePhase == VoicePhase.LISTENING)) return false
        wakeTurn = turn
        processWake()
        return true
    }

    /** Shows the round of a wake word, and sends its sentence once it ended and the targets are known. */
    private fun processWake() {
        val turn = wakeTurn ?: return
        if (destroyed || !::input.isInitialized) return
        val answering = voicePhase == VoicePhase.THINKING || voicePhase == VoicePhase.SPEAKING
        // A conversation in progress is interrupted at once; a chat that just opened may still be recreated (D211).
        if (!answering && !appearanceSettled && voicePhase != VoicePhase.LISTENING) return
        if (wakeComposer == null) {
            closeSearch()
            if (::drawerLayout.isInitialized) drawerLayout.closeDrawer(GravityCompat.START)
            wakeComposer = LiveDictationComposer(
                input,
                appPalette.secondaryText,
                ChatConversationPolicy.MAXIMUM_INPUT_CHARACTERS,
                appendOnly = true,
            )
            dispatchVoice(VoiceEvent.Wake)
            renderComposerState()
        }
        if (turn.partial.isNotEmpty() && !turn.ended) wakeComposer?.partial(turn.partial)
        if (turn.ended && targetCatalogAvailability != TargetCatalogAvailability.LOADING) finishWake(turn)
    }

    /**
     * The round ended. Its sentence is sent in the conversation the last wake word used, for five minutes after it ended
     * (D33), else in a new one, and goes on as a voice conversation. While another reply is being generated, or without
     * a ready target, it stays in the input box and nothing is sent (D213). Without a sentence the chat just stays open.
     */
    private fun finishWake(turn: WakeTurn) {
        val composer = wakeComposer
        wakeTurn = null
        wakeComposer = null
        val text = turn.text?.takeUnless { turn.cancelled }
        val destination = text?.let {
            WakeDestination.of(
                candidate = historyStore.find(WakeInbox.continuity.candidate(android.os.SystemClock.elapsedRealtime())),
                selected = conversationTarget,
                catalog = targetCatalog?.takeIf { targetCatalogAvailability == TargetCatalogAvailability.READY },
            )
        }
        if (text == null || destination == null || generationCoordinator.isGenerating) {
            if (text != null) composer?.partial(text)
            composer?.commitPartial()
            renderComposerState()
            val busy = generationCoordinator.isGenerating
            dispatchVoice(VoiceEvent.RecognitionNoMatch)
            if (text != null) {
                showSnackbar(
                    drawerLayout,
                    getString(if (busy) R.string.resident_chat_busy else R.string.speech_voice_command_no_target),
                    com.google.android.material.snackbar.Snackbar.LENGTH_LONG,
                )
            }
            return
        }
        composer?.discardPartial()
        if (editingMessageId != null) cancelEditing()
        val draft = input.text.toString()
        val continued = destination.conversation?.id
        wakeSwitching = true
        try {
            // The unsent draft, attachments included, stays in the composer.
            when {
                continued == null -> startNewConversation(
                    ConversationTargetSnapshot.from(destination.target),
                    keepPendingAttachments = true,
                )
                continued != currentConversationId -> switchConversation(continued, keepPendingAttachments = true)
            }
        } finally {
            wakeSwitching = false
        }
        wakeConversationId = currentConversationId
        dispatchVoice(VoiceEvent.Recognized(text))
        if (voicePhase == VoicePhase.THINKING) WakeInbox.continuity.began(currentConversationId)
        if (input.text.toString() != draft) {
            input.setText(draft)
            input.setSelection(input.text.length)
        }
    }

    /** Leaving the round (exit, a typed message, another conversation, leaving the chat): its text stays as shown (D215). */
    private fun dropWakeTurn() {
        val turn = wakeTurn ?: return
        wakeTurn = null
        turn.cancelled = true
        wakeComposer?.commitPartial()
        wakeComposer = null
        WakeInbox.discardRound?.invoke()
        renderComposerState()
    }

    /** Answers commands from [io.github.supermonster003.autojs6.plugin.threestoneai.voice.VoiceCommandActivity] once targets are known. */
    private fun processVoiceCommands() {
        if (!voiceCommandCheckPending || destroyed || !appearanceSettled) return
        if (targetCatalogAvailability == TargetCatalogAvailability.LOADING) return
        voiceCommandCheckPending = false
        VoiceCommandInbox.takeAll().forEach(::handleVoiceCommand)
    }

    /**
     * Roadmap D35-D38: a new conversation with the current target, sent at once and read aloud in
     * the spoken language. An edit is canceled and a running reply stopped first; without a ready
     * target or within 10 s of the last immediate send the text only fills the composer.
     */
    private fun handleVoiceCommand(command: VoiceCommand) {
        val text = command.text ?: return
        dispatchVoice(VoiceEvent.ConversationChanged)
        closeSearch()
        if (::drawerLayout.isInitialized) drawerLayout.closeDrawer(GravityCompat.START)
        if (editingMessageId != null) cancelEditing()
        val draft = input.text.toString()
        // The unsent draft, attachments included, stays in the composer (see SEND below).
        startNewConversation(
            conversationTarget ?: targetCatalog?.let(ConversationTargetPolicy::defaultSnapshot),
            keepPendingAttachments = true,
        )
        when (
            VoiceCommandPolicy.disposition(
                command = command,
                targetReady = isConversationTargetReady(),
                lastImmediateSendAtMillis = voiceCommandStore.lastImmediateSendAtMillis,
            )
        ) {
            VoiceCommandDisposition.OPEN -> Unit
            VoiceCommandDisposition.PREFILL_NO_TARGET -> prefillVoiceCommand(text, R.string.speech_voice_command_no_target)
            VoiceCommandDisposition.PREFILL_RATE_LIMITED ->
                prefillVoiceCommand(text, R.string.speech_voice_command_rate_limited)
            VoiceCommandDisposition.SEND -> {
                voiceCommandTurn = true
                voiceCommandTurnLanguage = command.languageTag
                val replyId = try {
                    sendCurrentMessage(promptOverride = text)
                } finally {
                    voiceCommandTurn = false
                    voiceCommandTurnLanguage = null
                }
                if (replyId != null) voiceCommandStore.lastImmediateSendAtMillis = command.receivedAtMillis
                // The unsent draft from before stays in the composer.
                input.setText(draft)
                input.setSelection(input.text.length)
            }
        }
    }

    private fun prefillVoiceCommand(text: String, message: Int) {
        input.setText(text)
        input.setSelection(input.text.length)
        showSnackbar(drawerLayout, getString(message), com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
    }

    private fun refreshTargetCatalog(state: ModelManagerState) {
        if (destroyed) return
        val catalogResult = runCatching {
            (application as ThreeStoneAiApplication).aiBackend.catalog()
        }
        val previousCatalog = targetCatalog
        targetCatalog = catalogResult.getOrNull()
        targetCatalogAvailability = when {
            catalogResult.isSuccess -> TargetCatalogAvailability.READY
            state.importState === ModelImportState.Preparing -> TargetCatalogAvailability.LOADING
            else -> TargetCatalogAvailability.UNAVAILABLE
        }
        val followedTarget = ConversationTargetPolicy.afterCatalogRefresh(
            current = conversationTarget,
            previousCatalog = previousCatalog,
            catalog = targetCatalog,
            hasMessages = messages.isNotEmpty(),
        )
        if (conversationTarget != null && followedTarget?.targetId != conversationTarget?.targetId) {
            closeCurrentBackend(reason = "target-changed")
        }
        conversationTarget = followedTarget
        val refreshedSnapshot = conversationTarget?.let { current ->
            targetCatalog?.targets
                ?.singleOrNull { target -> target.targetId == current.targetId }
                ?.let(ConversationTargetSnapshot::from)
        }
        val targetMetadataChanged = refreshedSnapshot != null && refreshedSnapshot != conversationTarget
        if (targetMetadataChanged) conversationTarget = refreshedSnapshot
        renderTargetUi()
        if (targetMetadataChanged && messages.isNotEmpty()) {
            persistConversationNow()
            refreshDrawerHistory()
        }
    }

    private fun renderTargetUi() {
        // What a wake word's new conversation uses while the chat is not on the screen (D33).
        WakeInbox.selected = conversationTarget
        if (!::targetStatus.isInitialized) return
        val snapshot = conversationTarget
        val resolved = resolvedConversationTarget()
        targetLocalityStatus.visibility = if (snapshot == null) View.GONE else View.VISIBLE
        targetLocalityStatus.text = snapshot?.let { targetLocalityLabel(it.locality) }.orEmpty()
        targetStatus.text = when {
            targetCatalogAvailability == TargetCatalogAvailability.LOADING ->
                getString(R.string.chat_target_loading)
            targetCatalogAvailability == TargetCatalogAvailability.UNAVAILABLE ->
                getString(R.string.chat_target_catalog_unavailable)
            snapshot == null -> getString(R.string.chat_no_target)
            resolved == null || !resolved.configured || !resolved.available ||
                !resolved.capabilities.streaming -> getString(
                R.string.chat_target_unavailable_format,
                targetBarSummary(snapshot),
            )
            else -> targetBarSummary(snapshot)
        }
        val ready = resolved?.takeIf { snapshot != null && isTargetReady(it) }
        val effort = ready?.let { target ->
            conversationEffort(target)?.let { requested ->
                OnlineAiEffortSupport.effective(requested, target.capabilities.effortLevels)
            }
        }?.takeUnless { level -> level == GenerationEffort.DEFAULT }
        targetEffortBadge.text = effort?.let(::effortLabel).orEmpty()
        targetEffortBadge.visibility = if (effort == null) View.GONE else View.VISIBLE
        val fast = ready?.let(::conversationFast) == true
        targetFastBadge.text = getString(R.string.chat_target_fast_badge)
        targetFastBadge.visibility = if (fast) View.VISIBLE else View.GONE
        renderEmptyState()
        renderComposerState()
        renderContextUsage()
    }

    private fun renderContextUsage() {
        if (!::contextUsageStatus.isInitialized) return
        val snapshot = currentContextUsageSnapshot()
        if (snapshot == null) {
            contextUsageStatus.text = getString(R.string.chat_context_usage_unavailable)
            contextUsageStatus.contentDescription = contextUsageStatus.text
            contextUsageStatus.isEnabled = false
            contextUsageStatus.alpha = Ui.DISABLED_ALPHA
            return
        }
        val layers = snapshot.layers
        contextUsageStatus.text = getString(
            R.string.chat_context_usage_compact,
            formatContextTokens(snapshot.usedTokens),
            formatContextTokens(snapshot.budgetTokens),
            snapshot.usedPercent,
            formatContextTokens(layers.workingMemoryTokens),
            formatContextTokens(layers.summaryTokens),
            formatContextTokens(layers.recalledHistoryTokens),
            formatContextTokens(layers.recentRawTokens),
        )
        contextUsageStatus.contentDescription = contextUsageStatus.text
        contextUsageStatus.isEnabled = true
        contextUsageStatus.alpha = 1f
    }

    private fun currentContextUsageSnapshot(): ContextUsageSnapshot? {
        val target = resolvedConversationTarget()?.takeIf(::isTargetReady) ?: return null
        val budget = ContextBudgetCalculator.calculate(
            targetLimits = target.limits,
            applicationInputTokenBudget = uiSettings.contextTokenBudget,
            maximumOutputTokens = uiSettings.maximumOutputTokens,
        )
        val active = generationCoordinator.contextUsage(currentConversationId, target)
        if (active != null) {
            return ContextUsagePolicy.snapshot(
                accounting = active.first,
                budget = budget,
                layers = active.second,
            )
        }

        val estimator = contextTokenCalibrationStore.current(target.targetId).estimator()
        val compiled = ChatConversationPolicy.compileContext(
            transcript = messages,
            prompt = GenerationMessage(GenerationRole.USER, listOf("")),
            policy = ContextCompilationPolicy(
                estimator = estimator,
                maximumInputTokens = budget.compactionTargetTokens,
                contextState = conversationContextState,
                // Estimates need the metadata only; no file is read here (P4.2).
                attachmentReplay = ChatAttachmentReplay(target.capabilities.attachments) { attachment ->
                    attachment.toGeneration { ByteArray(0) }
                },
            ),
        )
        return ContextUsagePolicy.snapshot(
            accounting = ContextAccounting.initial(compiled.layerTokens.estimatedTotalTokens),
            budget = budget,
            layers = compiled.layerTokens,
        )
    }

    private fun showContextUsageDialog() {
        val snapshot = currentContextUsageSnapshot() ?: return
        val layers = snapshot.layers
        val source = getString(
            if (snapshot.exact) {
                R.string.chat_context_usage_source_exact
            } else {
                R.string.chat_context_usage_source_estimated
            },
        )
        val builder = materialDialog()
            .setTitle(R.string.chat_context_usage_title)
            .setMessage(
                getString(
                    R.string.chat_context_usage_details,
                    formatContextTokens(snapshot.usedTokens),
                    formatContextTokens(snapshot.budgetTokens),
                    source,
                    formatContextTokens(layers.fixedInstructionTokens),
                    formatContextTokens(layers.workingMemoryTokens),
                    formatContextTokens(layers.summaryTokens),
                    formatContextTokens(layers.recalledHistoryTokens),
                    formatContextTokens(layers.recentRawTokens),
                    formatContextTokens(snapshot.unattributedTokens),
                    formatContextTokens(snapshot.softWatermarkTokens),
                    formatContextTokens(snapshot.hardWatermarkTokens),
                    formatContextTokens(snapshot.absoluteProtectionTokens),
                ),
            )
            .setNegativeButton(android.R.string.cancel, null)
        if (!isGenerating && messages.isNotEmpty()) {
            builder.setPositiveButton(R.string.chat_context_compact_now) { _, _ ->
                requestManualContextCompaction()
            }
        }
        builder.show().also(::tintDialogButtons)
    }

    private fun requestManualContextCompaction() {
        if (isGenerating) {
            showSnackbar(drawerLayout, getString(R.string.chat_context_compact_busy))
            return
        }
        val hadBackend = closeCurrentBackend(reason = "manual-compaction")
        showSnackbar(
            drawerLayout,
            getString(
                if (hadBackend) {
                    R.string.chat_context_compact_complete
                } else {
                    R.string.chat_context_compact_already
                },
            ),
        )
    }

    private fun formatContextTokens(tokens: Long): String =
        NumberFormat.getIntegerInstance().format(tokens)

    private fun renderEmptyState() {
        if (!::emptyState.isInitialized) return
        val visible = messages.isEmpty()
        if (visible && emptyStateScroll.visibility != View.VISIBLE) {
            emptyState.alpha = 0f
            emptyStateScroll.visibility = View.VISIBLE
            emptyState.animate().alpha(1f).setDuration(180L).start()
        } else if (!visible) {
            emptyStateScroll.visibility = View.GONE
        }
        if (messages.isNotEmpty()) return
        val targetReady = isConversationTargetReady()
        when {
            targetCatalogAvailability == TargetCatalogAvailability.LOADING -> {
                emptyTitle.text = getString(R.string.chat_target_loading_title)
                emptyDescription.text = getString(R.string.chat_target_loading_description)
            }
            targetCatalogAvailability == TargetCatalogAvailability.UNAVAILABLE -> {
                emptyTitle.text = getString(R.string.chat_target_catalog_error_title)
                emptyDescription.text = getString(R.string.chat_target_catalog_error_description)
            }
            conversationTarget == null -> {
                emptyTitle.text = getString(R.string.chat_no_target_title)
                emptyDescription.text = getString(R.string.chat_no_target_description)
            }
            !targetReady -> {
                emptyTitle.text = getString(R.string.chat_target_unavailable_title)
                emptyDescription.text = getString(
                    R.string.chat_target_unavailable_description,
                    conversationTarget?.let(::targetDisplayName).orEmpty(),
                )
            }
            else -> {
                emptyTitle.text = getString(R.string.chat_welcome_title)
                emptyDescription.text = getString(
                    R.string.chat_welcome_description,
                    conversationTarget?.let(::targetDisplayName).orEmpty(),
                )
            }
        }
        emptyActionButton.visibility = if (targetReady) View.GONE else View.VISIBLE
        suggestionButtons.forEach { suggestion ->
            suggestion.visibility = if (targetReady) View.VISIBLE else View.GONE
            suggestion.isEnabled = targetReady && !isGenerating
        }
    }

    private fun renderComposerState() {
        if (!::input.isInitialized || !::sendButton.isInitialized) return
        val targetReady = isConversationTargetReady()
        // Typing stays available while a reply streams; only sending is deferred.
        input.isEnabled = targetReady
        input.hint = getString(
            when {
                liveRun?.ready == true || wakeComposer != null -> R.string.speech_live_dictation_listening
                liveRun != null -> R.string.speech_live_dictation_preparing
                targetReady -> R.string.chat_input_hint
                isConversationLocalModelDeleted() -> R.string.chat_input_local_model_deleted_hint
                else -> R.string.chat_input_no_target_hint
            },
        )
        sendButton.setImageResource(
            if (isGenerating) R.drawable.ic_stop_24 else R.drawable.ic_send_24,
        )
        sendButton.contentDescription = getString(
            when {
                isGenerating -> R.string.chat_stop
                editingMessageId != null -> R.string.chat_save_and_send
                else -> R.string.chat_send
            },
        )
        sendButton.isEnabled = isGenerating || (
            targetReady && ChatAttachmentImportQueue.running == 0 &&
                (input.text.toString().isNotBlank() || composerAttachments().isNotEmpty())
            )
        val readyTarget = resolvedConversationTarget()?.takeIf { targetReady }
        renderAttachButton(readyTarget)
        renderAttachmentBar(readyTarget)
        renderMicButton(targetReady)
        if (::suggestionButtons.isInitialized) {
            suggestionButtons.forEach { suggestion ->
                suggestion.isEnabled = targetReady && !isGenerating
                suggestion.alpha = if (suggestion.isEnabled) 1f else Ui.DISABLED_ALPHA
            }
        }
        refreshEditableMessageActions()
    }

    private fun renderMicButton(targetReady: Boolean) {
        if (!::micButton.isInitialized) return
        val listening = liveRun != null
        val shown = speechAvailability.dictationAvailable || listening
        micButton.visibility = if (shown) View.VISIBLE else View.GONE
        // While dictating live the button is a stop button (D209) and stays usable.
        micButton.isEnabled = targetReady || listening
        micButton.alpha = if (micButton.isEnabled) 1f else Ui.DISABLED_ALPHA
        micButton.setImageDrawable(
            if (listening) tintedDrawable(R.drawable.ic_stop_24, appPalette.accent)
            else tintedDrawable(R.drawable.ic_mic_24, appPalette.secondaryText),
        )
        micButton.contentDescription = getString(if (listening) R.string.speech_dictation_stop else R.string.speech_dictate)
        val endPadding = dp(if (shown) COMPOSER_TEXT_END_WITH_MIC_DP else COMPOSER_TEXT_END_DP)
        if (input.paddingEnd != endPadding) {
            input.setPaddingRelative(input.paddingStart, input.paddingTop, endPadding, input.paddingBottom)
        }
    }

    private fun refreshSpeechAvailability() {
        speechAvailability = SpeechDeviceProbe.availability(
            this,
            uiSettings.preferMacawSpeech,
            if (::macawSpeech.isInitialized) macawSpeech.availability else null,
        )
        renderComposerState()
    }

    private fun onMacawSpeechChanged() {
        if (destroyed) return
        refreshSpeechAvailability()
        if (liveDictationPressPending && speechAvailability.macaw != null) {
            liveDictationPressPending = false
            mainHandler.removeCallbacks(liveDictationPressTimeout)
            startComposerDictation()
        }
        if (voiceConversationPressPending && speechAvailability.macaw != null) {
            voiceConversationPressPending = false
            mainHandler.removeCallbacks(voiceConversationPressTimeout)
            beginVoiceConversation()
        }
    }

    /** A short press: live dictation when 3-Macaw Speech offers it (P6-2), the recognizer sheet otherwise. */
    private fun startComposerDictation() {
        when {
            speechAvailability.liveDictation -> startLiveDictation()
            // 3-Macaw Speech is still being probed (a press right after the chat opened): wait for it briefly.
            uiSettings.preferMacawSpeech && speechAvailability.macaw == null && liveRun == null -> {
                liveDictationPressPending = true
                mainHandler.removeCallbacks(liveDictationPressTimeout)
                mainHandler.postDelayed(liveDictationPressTimeout, LIVE_DICTATION_PRESS_WAIT_MILLIS)
            }
            else -> startDictation(DictationMode.SINGLE)
        }
    }

    /**
     * Opens a session of 3-Macaw Speech: [LiveDictationMode.CONTINUOUS] for the microphone button (P6-2), or
     * [LiveDictationMode.SINGLE_UTTERANCE] for one round of a voice conversation (P6-3), whose text is shown after
     * the input box's text and sent as the voice message (Q88).
     */
    private fun startLiveDictation(mode: LiveDictationMode = LiveDictationMode.CONTINUOUS): Boolean {
        if (destroyed || pendingDictation != null || liveRun != null) return false
        if (!isConversationTargetReady()) return false
        stopReading()
        val round = mode == LiveDictationMode.SINGLE_UTTERANCE
        val run = LiveDictationRun(
            LiveDictationComposer(
                input,
                appPalette.secondaryText,
                ChatConversationPolicy.MAXIMUM_INPUT_CHARACTERS,
                appendOnly = round,
            ),
            mode,
        )
        liveRun = run
        liveDictationRequestCount++
        renderComposerState()
        val session = macawSpeech.open(mode, run)
        // A source may end the session while opening it.
        if (run.ended) session.cancel() else run.session = session
        // The button and the hint change silently; say that it listens (deprecated for live regions on API 36). A voice
        // round does not: its status bar says so, and a spoken announcement would be heard by the microphone.
        @Suppress("DEPRECATION")
        if (liveRun === run && !round) input.announceForAccessibility(getString(R.string.speech_live_dictation_listening))
        return true
    }

    /** The microphone pressed again: the pending sentence is finished, then the session ends. */
    private fun finishLiveDictation() {
        liveRun?.session?.finish()
    }

    /** Ends live dictation at once, keeping what it wrote (leaving the chat, sending, another conversation). */
    private fun cancelLiveDictation() {
        liveDictationPressPending = false
        mainHandler.removeCallbacks(liveDictationPressTimeout)
        voiceConversationPressPending = false
        mainHandler.removeCallbacks(voiceConversationPressTimeout)
        val run = liveRun ?: return
        val session = run.session
        if (session != null) session.cancel() else onLiveDictationEnd(run, LiveDictationEnd.Cancelled)
    }

    private fun onLiveDictationEnd(run: LiveDictationRun, end: LiveDictationEnd) {
        if (liveRun !== run) return
        liveRun = null
        lastLiveDictationEnd = end
        if (run.mode == LiveDictationMode.SINGLE_UTTERANCE) {
            onVoiceRoundEnd(run, end)
            return
        }
        run.composer.commitPartial()
        if (destroyed) return
        renderComposerState()
        if (end is LiveDictationEnd.Failed) recoverLiveDictation(end)
    }

    /** A voice conversation round on 3-Macaw Speech's session ended (P6-3, D209, D220). */
    private fun onVoiceRoundEnd(run: LiveDictationRun, end: LiveDictationEnd) {
        val round = LiveVoiceRoundPolicy.outcome(end, run.utterance)
        // Sent text leaves the input box; text that is not sent stays as shown (D215).
        if (round is LiveVoiceRound.Ended && !round.keepText) run.composer.discardPartial() else run.composer.commitPartial()
        if (destroyed) return
        renderComposerState()
        val listening = voicePhase == VoicePhase.LISTENING
        if (listening) {
            voiceListenMillis = android.os.SystemClock.elapsedRealtime() - voiceListenAt
            voiceListenLive = true
        }
        when (round) {
            is LiveVoiceRound.Ended -> dispatchVoice(round.event)
            LiveVoiceRound.Sheet -> {
                if (!listening) return
                val visible = lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
                // This round only; the next one tries the session again (D209).
                if (visible && startDictation(DictationMode.CONVERSATION)) {
                    voiceSheetFallbackCount++
                } else {
                    dispatchVoice(VoiceEvent.RecognitionCanceled)
                    if (end is LiveDictationEnd.Failed) showSnackbar(drawerLayout, liveDictationFailureText(end.code))
                }
            }
            LiveVoiceRound.MicrophonePermission -> {
                dispatchVoice(VoiceEvent.RecognitionCanceled)
                if (listening && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                    openMacawMicrophonePermission()
                }
            }
        }
    }

    /** SESSION_BUSY and MODEL_MISSING open the sheet this once, PERMISSION_DENIED 3-Macaw Speech's dialog (D209). */
    private fun recoverLiveDictation(failure: LiveDictationEnd.Failed) {
        val visible = lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        when (LiveDictationRecoveryPolicy.recovery(failure)) {
            LiveDictationRecovery.SHEET -> if (visible && speechAvailability.sheetDictationAvailable) {
                startDictation(DictationMode.SINGLE)
            } else {
                showSnackbar(drawerLayout, liveDictationFailureText(failure.code))
            }
            LiveDictationRecovery.MICROPHONE_PERMISSION -> if (visible) openMacawMicrophonePermission()
            LiveDictationRecovery.REPORT -> showSnackbar(drawerLayout, liveDictationFailureText(failure.code))
        }
    }

    private fun openMacawMicrophonePermission() {
        try {
            startActivity(MacawSpeech.microphonePermissionIntent())
            showSnackbar(
                drawerLayout,
                getString(R.string.speech_live_dictation_permission),
                com.google.android.material.snackbar.Snackbar.LENGTH_LONG,
            )
        } catch (_: RuntimeException) {
            // ActivityNotFoundException or SecurityException: an older 3-Macaw Speech, or no AutoJs6.
            if (speechAvailability.sheetDictationAvailable) {
                startDictation(DictationMode.SINGLE)
            } else {
                showSnackbar(drawerLayout, getString(R.string.speech_live_dictation_permission))
            }
        }
    }

    private fun liveDictationFailureText(code: String): String = getString(
        when (code) {
            SpeechErrorCodes.SESSION_BUSY -> R.string.speech_live_dictation_busy
            SpeechErrorCodes.MODEL_MISSING -> R.string.speech_live_dictation_model_missing
            SpeechErrorCodes.PERMISSION_DENIED -> R.string.speech_live_dictation_permission
            else -> R.string.speech_dictation_failed
        },
    )

    /** One live dictation session; its events reach the input box only while it is the current one. */
    private inner class LiveDictationRun(
        val composer: LiveDictationComposer,
        val mode: LiveDictationMode,
    ) : LiveDictationListener {
        var session: LiveDictationSession? = null
        var ended = false
            private set

        /** The session reported ready: 3-Macaw Speech records from now on (A4, D225). */
        var ready = false
            private set

        /** A voice conversation round: its final, sent when the session ends (P6-3). */
        var utterance: String? = null
            private set

        override fun onPartial(text: String) {
            if (liveRun !== this) return
            composer.partial(text)
            liveDictationObserverForTest?.onPartial(text)
        }

        override fun onFinal(text: String) {
            if (liveRun !== this) return
            if (mode == LiveDictationMode.SINGLE_UTTERANCE) {
                // Stays gray until the round sends it (Q88); an empty final (noise) only clears the partial (D220).
                composer.partial(text)
                if (text.isNotBlank()) utterance = text
                liveDictationObserverForTest?.onFinal(text)
                return
            }
            val edit = composer.final(text)
            liveDictationObserverForTest?.onFinal(text)
            if (edit == null) return
            input.requestFocus()
            if (!edit.limitReached) return
            // Nothing more fits: end the session and say so (D209).
            session?.cancel() ?: onLiveDictationEnd(this, LiveDictationEnd.Cancelled)
            val limit = NumberFormat.getIntegerInstance().format(ChatConversationPolicy.MAXIMUM_INPUT_CHARACTERS)
            showSnackbar(
                drawerLayout,
                getString(
                    if (edit.truncated) R.string.speech_dictation_truncated else R.string.speech_live_dictation_limit,
                    limit,
                ),
                com.google.android.material.snackbar.Snackbar.LENGTH_LONG,
            )
        }

        override fun onReady() {
            if (liveRun !== this) return
            ready = true
            // Until now the hint and the status bar said "preparing": words said before ready are not heard.
            renderComposerState()
            renderVoiceStatus()
            liveDictationObserverForTest?.onReady()
        }

        override fun onEnd(end: LiveDictationEnd) {
            ended = true
            val current = liveRun === this
            onLiveDictationEnd(this, end)
            if (current) liveDictationObserverForTest?.onEnd(end)
        }
    }

    private fun currentLocale(): Locale = resources.configuration.locales[0]

    private fun startDictation(mode: DictationMode): Boolean {
        if (destroyed || pendingDictation != null || liveRun != null) return false
        if (!speechAvailability.sheetDictationAvailable || !isConversationTargetReady()) return false
        // Insert where the user was typing; without focus, append (roadmap D9).
        if (input.hasFocus()) {
            dictationSelectionStart = input.selectionStart
            dictationSelectionEnd = input.selectionEnd
        } else {
            dictationSelectionStart = -1
            dictationSelectionEnd = -1
        }
        stopReading()
        val request = DictationIntents.create(
            availability = speechAvailability,
            locale = currentLocale(),
            prompt = getString(
                when (mode) {
                    DictationMode.SINGLE -> R.string.speech_dictation_prompt
                    DictationMode.CONVERSATION -> R.string.speech_conversation_prompt
                },
            ),
        )
        pendingDictation = mode
        return try {
            dictationLauncher.launch(request)
            dictationLaunchedAt = android.os.SystemClock.elapsedRealtime()
            dictationRequestCount++
            true
        } catch (_: ActivityNotFoundException) {
            pendingDictation = null
            refreshSpeechAvailability()
            showSnackbar(drawerLayout, getString(R.string.speech_dictation_unavailable))
            false
        }
    }

    private fun onDictationResult(resultCode: Int, data: Intent?) {
        val mode = pendingDictation ?: DictationMode.SINGLE
        pendingDictation = null
        if (destroyed) return
        val outcome = DictationOutcomePolicy.classify(resultCode, DictationIntents.results(data))
        lastDictationResult = DictationResultSummary(
            outcome = outcome::class.simpleName.orEmpty(),
            millis = android.os.SystemClock.elapsedRealtime() - dictationLaunchedAt,
            characters = (outcome as? DictationOutcome.Recognized)?.text?.length ?: 0,
        )
        if (mode == DictationMode.CONVERSATION) {
            voiceListenMillis = android.os.SystemClock.elapsedRealtime() - voiceListenAt
            voiceListenLive = false
        }
        when {
            mode == DictationMode.CONVERSATION && voicePhase == VoicePhase.LISTENING -> dispatchVoice(
                when (outcome) {
                    is DictationOutcome.Recognized -> VoiceEvent.Recognized(outcome.text)
                    DictationOutcome.Canceled -> VoiceEvent.RecognitionCanceled
                    DictationOutcome.NoMatch -> VoiceEvent.RecognitionNoMatch
                    is DictationOutcome.Failed -> VoiceEvent.RecognitionFailed(outcome.kind)
                },
            )
            // A conversation lost with a recreated chat still keeps what was said, unsent.
            else -> applySingleDictation(outcome)
        }
    }

    private fun startVoiceConversation() {
        if (destroyed || pendingDictation != null || liveRun != null || voicePhase != VoicePhase.IDLE) return
        // 3-Macaw Speech is still being probed (a long press right after the chat opened): wait for it briefly.
        if (uiSettings.preferMacawSpeech && speechAvailability.macaw == null) {
            voiceConversationPressPending = true
            mainHandler.removeCallbacks(voiceConversationPressTimeout)
            mainHandler.postDelayed(voiceConversationPressTimeout, LIVE_DICTATION_PRESS_WAIT_MILLIS)
            return
        }
        beginVoiceConversation()
    }

    private fun beginVoiceConversation() {
        if (destroyed || pendingDictation != null || liveRun != null || voicePhase != VoicePhase.IDLE) return
        // Each round listens through 3-Macaw Speech's session when it dictates live (P6-3), else the sheet (P5-4).
        if (!speechAvailability.liveDictation && !speechAvailability.sheetDictationAvailable) return
        if (!isConversationTargetReady()) return
        dispatchVoice(VoiceEvent.Start)
    }

    /** Listens for one round: 3-Macaw Speech's session without a sheet when it dictates live (P6-3), else the sheet. */
    private fun startVoiceListening(): Boolean = if (speechAvailability.liveDictation) {
        startLiveDictation(LiveDictationMode.SINGLE_UTTERANCE)
    } else {
        startDictation(DictationMode.CONVERSATION)
    }

    private fun dispatchVoice(event: VoiceEvent) {
        if (destroyed || (wakeSwitching && event == VoiceEvent.ConversationChanged)) return
        val previous = voicePhase
        val transition = VoiceConversationMachine.next(
            voicePhase,
            event,
            VoiceSituation(editing = editingMessageId != null, generating = isGenerating),
        )
        if (event == VoiceEvent.ReplyDone && (previous == VoicePhase.THINKING || previous == VoicePhase.SPEAKING)) {
            recordVoiceRound()
        }
        voicePhase = transition.phase
        if (voicePhase == VoicePhase.IDLE) voiceReplyId = null
        if (previous != VoicePhase.IDLE && voicePhase == VoicePhase.IDLE) {
            lastVoiceExit = event::class.simpleName
        }
        // A round on 3-Macaw Speech's session lives only while the conversation listens: the exit button, a typed
        // message or leaving the chat cancel it (D220); what it showed stays in the input box (D215).
        if (voicePhase != VoicePhase.LISTENING && liveRun?.mode == LiveDictationMode.SINGLE_UTTERANCE) {
            cancelLiveDictation()
        }
        // So does the round of a wake word, which the resident listener's session dictates.
        if (voicePhase != VoicePhase.LISTENING) dropWakeTurn()
        if (voicePhase == VoicePhase.IDLE) endWakeConversation()
        transition.effects.forEach(::applyVoiceEffect)
        renderVoiceStatus()
    }

    /** The voice conversation is over; the next wake word continues it for five minutes (D33). */
    private fun endWakeConversation() {
        val id = wakeConversationId ?: return
        wakeConversationId = null
        WakeInbox.continuity.ended(id, android.os.SystemClock.elapsedRealtime())
    }

    private fun recordVoiceRound() {
        val now = android.os.SystemClock.elapsedRealtime()
        val reply = messages.singleOrNull { message -> message.id == voiceReplyId }
        if (voiceRounds.size >= MAXIMUM_VOICE_ROUNDS_KEPT) voiceRounds.removeAt(0)
        voiceRounds += VoiceRoundTiming(
            listenMillis = voiceListenMillis,
            firstSoundMillis = voiceFirstSoundAt?.minus(voiceSendAt),
            roundMillis = now - voiceSendAt,
            replyCharacters = reply?.text?.length ?: 0,
            live = voiceListenLive,
        )
    }

    /** Instrumentation only: makes the conversation use [targetId] when it is ready. */
    @VisibleForTesting
    internal fun useTargetForTest(targetId: String): Boolean {
        val target = targetCatalog?.targets?.singleOrNull { candidate -> candidate.targetId == targetId }
            ?.takeIf(::isTargetReady)
            ?: return false
        applyConversationTarget(target, announce = false)
        return true
    }

    /** Instrumentation only: the conversation's effort choice, as the model picker sets it (Q15 round). */
    @VisibleForTesting
    internal fun useEffortForTest(effort: GenerationEffort?) {
        conversationEffortOverride = effort
        generationOverridesChanged()
    }

    /** Instrumentation only: imports [uris] as a picker result would (P4.4, real-device runs). */
    @VisibleForTesting
    internal fun importAttachmentsForTest(uris: List<Uri>) = importAttachments(uris)

    /** Instrumentation only: the files picked for the next message, and whether imports are running. */
    @VisibleForTesting
    internal val pendingAttachmentsForTest: List<ChatAttachment>
        get() = pendingAttachments.toList()

    @VisibleForTesting
    internal val attachmentImportsRunningForTest: Boolean
        get() = ChatAttachmentImportQueue.running > 0

    private fun applyVoiceEffect(effect: VoiceEffect) {
        when (effect) {
            VoiceEffect.CancelEditing -> cancelEditing()
            VoiceEffect.StopGeneration -> if (isGenerating) stopGeneration(showToast = false)
            VoiceEffect.StopReading -> stopReading()
            VoiceEffect.Listen -> {
                // Set first: a session source may end the round while it opens.
                voiceListenAt = android.os.SystemClock.elapsedRealtime()
                if (!startVoiceListening()) {
                    voicePhase = VoicePhase.IDLE
                    voiceReplyId = null
                    endWakeConversation()
                    lastVoiceExit = "ListenUnavailable"
                }
            }
            is VoiceEffect.Send -> {
                voiceSendAt = android.os.SystemClock.elapsedRealtime()
                voiceFirstSoundAt = null
                val replyId = sendCurrentMessage(promptOverride = effect.text)
                if (replyId == null) dispatchVoice(VoiceEvent.SendRejected) else voiceReplyId = replyId
            }
            is VoiceEffect.ReportFailure -> showSnackbar(drawerLayout, dictationFailureText(effect.kind))
        }
    }

    private fun applySingleDictation(outcome: DictationOutcome) {
        when (outcome) {
            is DictationOutcome.Recognized -> insertDictation(outcome.text)
            is DictationOutcome.Failed -> showSnackbar(drawerLayout, dictationFailureText(outcome.kind))
            DictationOutcome.Canceled, DictationOutcome.NoMatch -> Unit
        }
    }

    private fun insertDictation(text: String) {
        val editable = input.text ?: return
        val edit = DictationInsertion.edit(
            current = editable,
            selectionStart = dictationSelectionStart,
            selectionEnd = dictationSelectionEnd,
            recognized = text,
            maximumLength = ChatConversationPolicy.MAXIMUM_INPUT_CHARACTERS,
        ) ?: return
        if (edit.insertion.isNotEmpty() || edit.end > edit.start) {
            editable.replace(edit.start, edit.end, edit.insertion)
            input.setSelection(edit.cursor.coerceIn(0, editable.length))
        }
        input.requestFocus()
        if (edit.truncated) {
            showSnackbar(
                drawerLayout,
                getString(
                    R.string.speech_dictation_truncated,
                    NumberFormat.getIntegerInstance().format(ChatConversationPolicy.MAXIMUM_INPUT_CHARACTERS),
                ),
                com.google.android.material.snackbar.Snackbar.LENGTH_LONG,
            )
        }
    }

    private fun dictationFailureText(kind: DictationFailure): String = getString(
        when (kind) {
            DictationFailure.NETWORK -> R.string.speech_dictation_failed_network
            DictationFailure.AUDIO -> R.string.speech_dictation_failed_audio
            DictationFailure.OTHER -> R.string.speech_dictation_failed
        },
    )

    private fun speakableHints() = SpeakableHints(
        codeBlock = getString(R.string.speech_hint_code_block),
        table = getString(R.string.speech_hint_table),
    )

    /** The reply's first sentence picks the voice (roadmap D248); hints for skipped blocks never do. */
    private fun readingLanguage(voiceLanguageTag: String?): ReadingLanguage = speakableHints().let { hints ->
        ReadingLanguage(currentLocale().toLanguageTag(), voiceLanguageTag, setOf(hints.codeBlock, hints.table))
    }

    /** Starts reading [messageId]; its sentences follow through [feedReading]. */
    private fun startReading(messageId: Long, voiceLanguageTag: String? = null): Boolean {
        if (!speechAvailability.readAloudAvailable) return false
        val language = readingLanguage(voiceLanguageTag)
        readingSegmenter = SpeakableTextSegmenter(speakableHints())
        readingSegmenterMessageId = messageId
        readingBeganAtMillis = android.os.SystemClock.elapsedRealtime()
        firstUtteranceLatencyMillis = null
        val started = speechOutput.begin(messageId, speechAvailability.ttsEnginePackage, language)
        if (!started) {
            readingSegmenter = null
            readingSegmenterMessageId = null
        }
        return started
    }

    /** Hands the newly finished sentences of [messageId] to the engine (roadmap D10, D25). */
    private fun feedReading(messageId: Long, final: Boolean) {
        val segmenter = readingSegmenter ?: return
        if (readingSegmenterMessageId != messageId || speechOutput.readingMessageId != messageId) return
        val message = messages.singleOrNull { candidate -> candidate.id == messageId } ?: return
        speechOutput.append(if (final) segmenter.finish(message.text) else segmenter.update(message.text))
        if (final) {
            readingSegmenter = null
            readingSegmenterMessageId = null
            speechOutput.endInput()
        }
    }

    private fun stopReading() {
        readingSegmenter = null
        readingSegmenterMessageId = null
        if (::speechOutput.isInitialized) speechOutput.stop()
    }

    private fun readMessageAloud(messageId: Long) {
        val message = messages.singleOrNull { candidate -> candidate.id == messageId } ?: return
        stopReading()
        if (!speechAvailability.readAloudAvailable) return
        readingBeganAtMillis = android.os.SystemClock.elapsedRealtime()
        firstUtteranceLatencyMillis = null
        if (!speechOutput.begin(messageId, speechAvailability.ttsEnginePackage, readingLanguage(null))) return
        speechOutput.append(SpeakableTextPolicy.sentences(message.text, speakableHints()))
        speechOutput.endInput()
    }

    private fun renderVoiceStatus() {
        if (!::voiceStatusBar.isInitialized) return
        val status = currentVoiceStatus()
        if (status == null) {
            voiceStatusBar.visibility = View.GONE
            return
        }
        val listening = status.label == VoiceStatusLabel.LISTENING || status.label == VoiceStatusLabel.PREPARING
        voiceStatusIcon.setImageDrawable(
            tintedDrawable(if (listening) R.drawable.ic_mic_24 else R.drawable.ic_volume_up_24, appPalette.accent),
        )
        voiceStatusLabel.text = getString(
            when (status.label) {
                VoiceStatusLabel.READING -> R.string.speech_reading_status
                VoiceStatusLabel.PREPARING -> R.string.speech_conversation_preparing
                VoiceStatusLabel.LISTENING -> R.string.speech_conversation_listening
                VoiceStatusLabel.THINKING -> R.string.speech_conversation_thinking
                VoiceStatusLabel.SPEAKING -> R.string.speech_conversation_speaking
            },
        )
        voiceStatusAction.contentDescription = getString(
            when (status.action) {
                VoiceStatusAction.STOP_READING -> R.string.chat_message_stop_reading
                VoiceStatusAction.EXIT_CONVERSATION -> R.string.speech_conversation_exit
            },
        )
        voiceStatusBar.isClickable = status.tapInterrupts
        voiceStatusBar.isFocusable = status.tapInterrupts
        voiceStatusBar.contentDescription = voiceStatusLabel.text
        voiceStatusBar.visibility = View.VISIBLE
    }

    /** A round on the session shows "preparing" until the session is ready (A4, D225); a sheet round never does. */
    private fun currentVoiceStatus(): VoiceStatus? = VoiceStatusPolicy.status(
        voicePhase,
        readingMessageId != null,
        preparing = liveRun?.let { run -> run.mode == LiveDictationMode.SINGLE_UTTERANCE && !run.ready } == true,
    )

    /** Instrumentation only: the label the voice status bar shows, null when it is hidden. */
    @VisibleForTesting
    internal val voiceStatusLabelForTest: VoiceStatusLabel?
        get() = currentVoiceStatus()?.label

    private fun onVoiceStatusAction() {
        val status = currentVoiceStatus() ?: return
        when (status.action) {
            VoiceStatusAction.STOP_READING -> stopReading()
            VoiceStatusAction.EXIT_CONVERSATION -> dispatchVoice(VoiceEvent.Exit)
        }
    }

    private fun onVoiceStatusTapped() {
        val status = currentVoiceStatus() ?: return
        if (status.tapInterrupts) dispatchVoice(VoiceEvent.Interrupt)
    }

    private fun renderTranscript(scrollToEnd: Boolean = true) {
        messagesColumn.removeAllViews()
        messageViews.clear()
        markdownCache.keys.retainAll(messages.map(ChatMessage::id).toSet())
        reasoningExpanded.keys.retainAll(messages.map(ChatMessage::id).toSet())
        branchPositions = ChatBranchPolicy.positions(messages)
        messages.forEach(::addMessageView)
        refreshOptionsMenuState()
        renderEmptyState()
        if (scrollToEnd && messages.isNotEmpty()) scrollToBottom()
    }

    private fun appendMessage(message: ChatMessage) {
        messages += message
        addMessageView(message)
        refreshBranchSwitches()
        markConversationChanged()
        renderEmptyState()
        refreshActiveSearchResults()
        refreshOptionsMenuState()
        scrollToBottom()
    }

    private fun replaceMessage(message: ChatMessage) {
        val index = messages.indexOfFirst { candidate -> candidate.id == message.id }
        if (index < 0) return
        messages[index] = message
        markdownCache.remove(message.id)
        updateMessageView(message)
        markConversationChanged(schedulePersistence = message.status != ChatMessageStatus.GENERATING)
        refreshActiveSearchResults()
    }

    private fun addMessageView(message: ChatMessage) {
        if (message.role == ChatMessageRole.NOTICE) {
            val notice = MarkdownMessageView(this, appPalette).apply {
                gravity = Gravity.CENTER
                setPaddingRelative(dp(14), dp(6), dp(14), dp(6))
                background = roundedFill(appPalette.noticeSurface, Ui.RADIUS_BUBBLE)
                showPlainText(message.text, noticeTextSizeSp())
            }
            messagesColumn.addView(
                notice,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    topMargin = dp(6)
                    bottomMargin = dp(10)
                },
            )
            messageViews[message.id] = MessageViewHolder(notice, null)
            return
        }

        val userMessage = message.role == ChatMessageRole.USER
        val bubbleStyle = bubbleStyleFor(message.role)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (userMessage) Gravity.END else Gravity.START
        }
        val reasoningCard = if (message.role == ChatMessageRole.ASSISTANT) {
            ReasoningCardView(this, appPalette).apply {
                visibility = View.GONE
                onToggle = { toggleReasoning(message.id) }
            }.also { card ->
                row.addView(
                    card,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { bottomMargin = dp(6) },
                )
            }
        } else {
            null
        }
        if (userMessage) {
            attachmentViews.createMessageStrip(currentConversationId, message.attachments) {
                showMessageActions(message.id)
            }?.let { strip ->
                row.addView(
                    strip,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { bottomMargin = dp(6) },
                )
            }
        }
        val body = MarkdownMessageView(this, appPalette).apply {
            applyBubbleStyle(message.role, bubbleStyle)
            setMessageLongClickListener { showMessageActions(message.id) }
        }
        row.addView(
            body,
            LinearLayout.LayoutParams(
                if (bubbleStyle == ChatBubbleStyle.NONE) {
                    LinearLayout.LayoutParams.MATCH_PARENT
                } else {
                    LinearLayout.LayoutParams.WRAP_CONTENT
                },
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
        val meta = TextView(this).apply {
            textSize = 11f
            setTextColor(appPalette.secondaryText)
            setPaddingRelative(dp(4), dp(4), dp(4), 0)
            if (userMessage) gravity = Gravity.END
        }
        row.addView(meta)
        messagesColumn.addView(
            row,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = if (userMessage) dp(8) else dp(4)
                bottomMargin = if (userMessage) dp(4) else dp(14)
            },
        )
        val holder = MessageViewHolder(body, meta, reasoningCard)
        messageViews[message.id] = holder
        updateMessageView(message)
        updateBranchSwitch(message.id, holder)
    }

    /** Recomputes where the version switches go and whether they can be used now (P6.2). */
    private fun refreshBranchSwitches() {
        if (!::messagesColumn.isInitialized) return
        branchPositions = ChatBranchPolicy.positions(messages)
        messageViews.forEach { (messageId, holder) -> updateBranchSwitch(messageId, holder) }
    }

    private fun updateBranchSwitch(messageId: Long, holder: MessageViewHolder) {
        val position = branchPositions[messageId]
        if (position == null) {
            holder.branch?.visibility = View.GONE
            return
        }
        val switchView = holder.branch ?: createBranchSwitch(holder)?.also { created -> holder.branch = created } ?: return
        switchView.visibility = View.VISIBLE
        // Another version cannot be shown while a reply streams or a message is being edited.
        switchView.show(position, enabled = !isGenerating && editingMessageId == null)
    }

    private fun createBranchSwitch(holder: MessageViewHolder): ChatBranchSwitchView? {
        val row = holder.body.parent as? LinearLayout ?: return null
        return ChatBranchSwitchView(this, appPalette).apply {
            onSelect = { position, versionIndex -> selectBranchVersion(position.turnMessageId, versionIndex) }
        }.also { switchView ->
            row.addView(
                switchView,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
    }

    /** Instrumentation only: the visible version switches, by the message they sit under. */
    @VisibleForTesting
    internal fun branchSwitchesForTest(): Map<Long, ChatBranchSwitchView> =
        messageViews.mapNotNull { (messageId, holder) ->
            holder.branch?.takeIf { switchView -> switchView.visibility == View.VISIBLE }?.let { messageId to it }
        }.toMap()

    private fun toggleReasoning(messageId: Long) {
        val message = messages.singleOrNull { candidate -> candidate.id == messageId } ?: return
        val card = messageViews[messageId]?.reasoning ?: return
        reasoningExpanded[messageId] =
            !ChatReasoningCardPolicy.expanded(message.status, uiSettings, reasoningExpanded[messageId])
        updateReasoningCard(message, card)
    }

    /** Thinking card of an assistant reply; reasoning is never searched or read aloud (P3.2). */
    private fun updateReasoningCard(message: ChatMessage, card: ReasoningCardView) {
        val reasoning = message.reasoning?.takeIf { value -> value.text.isNotEmpty() }
        if (reasoning == null) {
            card.visibility = View.GONE
            return
        }
        card.visibility = View.VISIBLE
        val duration = reasoning.durationMillis
        val header = when {
            duration != null -> getString(R.string.chat_reasoning_duration, ChatReasoningCardPolicy.seconds(duration))
            message.status == ChatMessageStatus.GENERATING -> getString(R.string.chat_reasoning_thinking)
            else -> getString(R.string.chat_reasoning_title)
        }
        val body = if (reasoning.truncated) {
            reasoning.text + "\n\n" + getString(R.string.chat_reasoning_truncated)
        } else {
            reasoning.text
        }
        card.show(
            headerText = header,
            bodyText = body,
            expanded = ChatReasoningCardPolicy.expanded(message.status, uiSettings, reasoningExpanded[message.id]),
            textSizeSp = uiSettings.fontSize.messageSp * REASONING_TEXT_SCALE,
        )
    }

    private fun noticeTextSizeSp(): Float = uiSettings.fontSize.messageSp * 0.8f

    private fun bubbleMaxWidth(): Int {
        val contentWidth = messagesColumn.width -
            messagesColumn.paddingStart - messagesColumn.paddingEnd
        return if (contentWidth > 0) {
            contentWidth
        } else {
            (resources.displayMetrics.widthPixels - dp(24)).coerceAtLeast(dp(1))
        }
    }

    private fun bubbleStyleFor(role: ChatMessageRole): ChatBubbleStyle = when (role) {
        ChatMessageRole.USER -> uiSettings.userBubbleStyle
        ChatMessageRole.ASSISTANT -> uiSettings.assistantBubbleStyle
        ChatMessageRole.NOTICE -> ChatBubbleStyle.BACKGROUND
    }

    private fun MarkdownMessageView.applyBubbleStyle(
        role: ChatMessageRole,
        style: ChatBubbleStyle,
    ) {
        if (style == ChatBubbleStyle.NONE) {
            maximumWidth = Int.MAX_VALUE
            setPaddingRelative(dp(2), dp(2), dp(2), dp(2))
            background = boundedRipple(accentRipple(appPalette.accent), Ui.RADIUS_CONTROL)
            return
        }
        maximumWidth = bubbleMaxWidth()
        setPaddingRelative(dp(16), dp(10), dp(16), dp(10))
        background = when (style) {
            ChatBubbleStyle.NONE -> error("Handled above")
            ChatBubbleStyle.BACKGROUND -> roundedRippleFill(
                if (role == ChatMessageRole.USER) appPalette.userSurface
                else appPalette.assistantSurface,
                accentRipple(appPalette.accent),
                Ui.RADIUS_BUBBLE,
            )
            ChatBubbleStyle.BORDER -> roundedRippleFill(
                android.graphics.Color.TRANSPARENT,
                accentRipple(appPalette.accent),
                Ui.RADIUS_BUBBLE,
                if (role == ChatMessageRole.USER) appPalette.accent else appPalette.chatBorder,
            )
        }
    }

    private fun refreshBubbleWidths() {
        val width = bubbleMaxWidth()
        messages.forEach { message ->
            if (
                message.role != ChatMessageRole.NOTICE &&
                bubbleStyleFor(message.role) != ChatBubbleStyle.NONE
            ) {
                messageViews[message.id]?.body?.let { body ->
                    if (body.maximumWidth != width) {
                        body.maximumWidth = width
                        body.requestLayout()
                    }
                }
            }
        }
    }

    private fun updateScrollToBottomButton() {
        if (!::scrollToBottomButton.isInitialized) return
        val visible = messages.isNotEmpty() && !messagesScroll.isNearBottom
        if (visible == (scrollToBottomButton.visibility == View.VISIBLE)) return
        if (visible) {
            scrollToBottomButton.alpha = 0f
            scrollToBottomButton.visibility = View.VISIBLE
            scrollToBottomButton.animate().alpha(1f).setDuration(150L).start()
        } else {
            scrollToBottomButton.animate().alpha(0f).setDuration(150L)
                .withEndAction { scrollToBottomButton.visibility = View.GONE }
                .start()
        }
    }

    private fun updateMessageView(message: ChatMessage) {
        val holder = messageViews[message.id] ?: return
        if (message.role == ChatMessageRole.NOTICE) {
            holder.body.showPlainText(message.text, noticeTextSizeSp())
            return
        }
        if (message.role == ChatMessageRole.USER) {
            holder.body.visibility = if (message.text.isEmpty() && message.attachments.isNotEmpty()) View.GONE else View.VISIBLE
        }
        val visibleText = message.text.ifEmpty {
            getString(
                when (message.status) {
                    ChatMessageStatus.GENERATING -> R.string.chat_thinking
                    ChatMessageStatus.STOPPED -> R.string.chat_generation_stopped
                    ChatMessageStatus.FAILED -> R.string.chat_generation_failed
                    ChatMessageStatus.COMPLETE -> R.string.chat_empty_response
                },
            )
        }
        if (message.text.isNotEmpty()) {
            val document = markdownDocument(message)
            holder.body.showDocument(
                document = document,
                textSizeSp = uiSettings.fontSize.messageSp,
                highlights = searchMatches.mapIndexedNotNull { index, match ->
                    match.takeIf { candidate -> candidate.messageId == message.id }?.let {
                        MarkdownSearchHighlight(
                            start = it.start,
                            end = it.end,
                            current = index == currentSearchMatchIndex,
                        )
                    }
                },
            )
        } else {
            holder.body.showPlainText(visibleText, uiSettings.fontSize.messageSp)
        }
        holder.body.alpha = if (
            message.text.isEmpty() && message.status == ChatMessageStatus.GENERATING
        ) PLACEHOLDER_ALPHA else 1f
        holder.meta?.let { meta -> updateMessageMeta(message, meta) }
        holder.reasoning?.let { card -> updateReasoningCard(message, card) }
    }

    private fun markdownDocument(message: ChatMessage): MarkdownDocument {
        val cached = markdownCache[message.id]
        if (cached?.source == message.text) return cached.document
        return ConversationSearchPolicy.documentFor(message).also { document ->
            markdownCache[message.id] = CachedMarkdown(message.text, document)
        }
    }

    private fun refreshEditableMessageActions() {
        if (!::messagesColumn.isInitialized) return
        messages.filter { message -> message.role == ChatMessageRole.USER }
            .forEach { message ->
                messageViews[message.id]?.meta?.let { meta -> updateMessageMeta(message, meta) }
            }
        refreshBranchSwitches()
    }

    private fun updateMessageMeta(message: ChatMessage, meta: TextView) {
        val failed = message.role == ChatMessageRole.ASSISTANT &&
            message.status == ChatMessageStatus.FAILED
        val value = if (message.role == ChatMessageRole.USER) {
            ""
        } else {
            when (message.status) {
                ChatMessageStatus.GENERATING -> getString(R.string.chat_streaming)
                ChatMessageStatus.STOPPED -> getString(R.string.chat_generation_stopped)
                ChatMessageStatus.FAILED ->
                    getString(R.string.chat_generation_failure_choose_target)
                ChatMessageStatus.COMPLETE -> {
                    val limit = if (message.truncated) getString(R.string.chat_generation_truncated) else ""
                    val usage = message.usage
                        ?.takeIf { uiSettings.showGenerationUsage }
                        ?.let { value -> formatUsage(message, value) }
                        .orEmpty()
                    listOf(limit, usage).filter { part -> part.isNotEmpty() }.joinToString(" | ")
                }
            }
        }
        meta.text = value
        meta.isClickable = failed
        meta.isFocusable = failed
        meta.minimumHeight = if (failed) dp(40) else 0
        meta.gravity = when {
            failed -> Gravity.CENTER_VERTICAL
            message.role == ChatMessageRole.USER -> Gravity.END
            else -> Gravity.NO_GRAVITY
        }
        meta.setOnClickListener(if (failed) View.OnClickListener { showTargetSelector() } else null)
        meta.contentDescription = value
        meta.background = null
        if (failed) {
            applySelectableBackground(meta)
            val errorColor = getColor(R.color.validation_error)
            meta.setTextColor(errorColor)
            val warning = tintedDrawable(R.drawable.ic_warning_24, errorColor)
                ?.apply { setBounds(0, 0, dp(14), dp(14)) }
            meta.setCompoundDrawablesRelative(warning, null, null, null)
            meta.compoundDrawablePadding = dp(5)
        } else {
            meta.setTextColor(appPalette.secondaryText)
            meta.setCompoundDrawablesRelative(null, null, null, null)
        }
        setMetaPulsing(meta, message.status == ChatMessageStatus.GENERATING)
        meta.visibility = if (value.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun setMetaPulsing(meta: TextView, active: Boolean) {
        val running = meta.getTag(R.id.tag_meta_pulse_animator) as? android.animation.ValueAnimator
        if (active) {
            if (running != null) return
            val animator = android.animation.ValueAnimator.ofFloat(1f, 0.35f).apply {
                duration = 750L
                repeatMode = android.animation.ValueAnimator.REVERSE
                repeatCount = android.animation.ValueAnimator.INFINITE
                addUpdateListener { animation -> meta.alpha = animation.animatedValue as Float }
                start()
            }
            meta.setTag(R.id.tag_meta_pulse_animator, animator)
        } else if (running != null) {
            running.cancel()
            meta.setTag(R.id.tag_meta_pulse_animator, null)
            meta.alpha = 1f
        }
    }

    private fun sendSuggestedPrompt(prompt: String) {
        if (!isConversationTargetReady() || isGenerating) return
        input.setText(prompt)
        input.setSelection(input.text.length)
        sendCurrentMessage()
    }

    /**
     * Sends the composer text, or [promptOverride] from a voice conversation without touching the
     * composer. Returns the new reply's message ID, or null when nothing was sent.
     */
    private fun sendCurrentMessage(
        targetOverride: ConversationTargetSnapshot? = null,
        promptOverride: String? = null,
    ): Long? {
        if (isGenerating) return null
        // Sending ends live dictation; its gray partial is sent as shown (D215).
        cancelLiveDictation()
        val target = if (targetOverride == null) {
            resolvedConversationTarget()
        } else {
            ConversationTargetPolicy.resolveExact(targetOverride, targetCatalog)
        }
        if (!isTargetReady(target)) {
            if (targetOverride == null) {
                showTargetSelector()
            } else {
                showUnavailableRegenerationTargetDialog(targetOverride)
            }
            return null
        }
        checkNotNull(target)
        val promptText = ChatTurns.prompt(promptOverride ?: input.text.toString())
        val messageBeingEdited = editingMessageId
        // An edited or regenerated message keeps its attachments; a voice turn carries none (P4).
        val promptAttachments = when {
            messageBeingEdited != null ->
                messages.singleOrNull { message -> message.id == messageBeingEdited }?.attachments.orEmpty()
            promptOverride == null -> pendingAttachments.toList()
            else -> emptyList()
        }
        val newAttachments = messageBeingEdited == null && promptAttachments.isNotEmpty()
        if (promptOverride == null && messageBeingEdited == null && ChatAttachmentImportQueue.running > 0) {
            showSnackbar(drawerLayout, getString(R.string.chat_attachment_importing))
            return null
        }
        if (promptText.isEmpty() && promptAttachments.isEmpty()) return null
        if (newAttachments && !attachmentsSendable(target, promptAttachments)) return null
        // Sending an edited or regenerated message adds a version of its turn (P6.1, D82, D148).
        val editedTurn = messageBeingEdited?.let { messageId ->
            messages.singleOrNull { message -> message.id == messageId && message.role == ChatMessageRole.USER }
        }
        if (messageBeingEdited != null && (editedTurn == null || !branchVersionAvailable(messageBeingEdited))) {
            cancelEditing()
            return null
        }
        if (newAttachments && !attachmentStore.commit(currentConversationId, promptAttachments)) {
            // A file vanished from .pending (storage cleared meanwhile); keep the ones still there.
            pendingAttachments.removeAll { attachment -> !attachmentStore.pendingFile(attachment).isFile }
            persistComposerDraft()
            renderComposerState()
            showSnackbar(drawerLayout, getString(R.string.chat_attachment_missing))
            return null
        }
        allowDeletedConversationRevival = true
        if (promptOverride == null) {
            // A typed message ends a voice conversation.
            dispatchVoice(VoiceEvent.ConversationChanged)
            input.text.clear()
            draftStore.clear()
            if (newAttachments) {
                pendingAttachments.clear()
                draftStore.saveAttachments(emptyList())
            }
            hideKeyboard()
        }
        stopReading()

        val turn = ChatTurns.begin(promptText, promptAttachments, target, ::allocateMessageId)
        val userMessage = turn.user
        val assistantMessage = turn.reply
        activeAssistantMessageId = assistantMessage.id
        isGenerating = true
        if (editedTurn != null) {
            // The version shown so far stays, with its files; summaries and the backend session of
            // the turn belong to it (D148).
            val path = checkNotNull(ChatBranchPolicy.withNewVersion(messages, editedTurn.id, userMessage))
            invalidateConversationContextFrom(ChatBranchPolicy.firstIdOfTurn(editedTurn))
            closeCurrentBackend(reason = "edit")
            messages.clear()
            messages.addAll(path)
            messages += assistantMessage
            markdownCache.clear()
            editingMessageId = null
            draftBeforeEditing = null
            renderEditingState()
            markConversationChanged()
            renderTranscript()
        } else {
            appendMessage(userMessage)
            appendMessage(assistantMessage)
        }
        if (
            ReadAloudPolicy.readsNewReply(
                autoRead = uiSettings.autoReadReplies,
                voiceConversation = voicePhase != VoicePhase.IDLE,
                voiceCommandTurn = voiceCommandTurn,
                engineAvailable = speechAvailability.readAloudAvailable,
            )
        ) {
            // A voice command's answer is read in the spoken language first (D36).
            startReading(assistantMessage.id, voiceCommandTurnLanguage.takeIf { voiceCommandTurn })
        }
        renderComposerState()
        renderEmptyState()
        persistConversationNow()
        generationCoordinator.start(
            ChatTurns.request(
                conversationId = currentConversationId,
                turn = turn,
                target = target,
                transcript = messages.toList(),
                contextState = conversationContextState,
                settings = uiSettings,
                effortOverride = conversationEffortOverride,
                fastOverride = conversationFastOverride,
            ),
        )
        return assistantMessage.id
    }

    private fun completeGeneration(generation: ChatGenerationSnapshot, completion: ChatGenerationCompletion) {
        val assistantMessageId = generation.assistantMessageId
        val current = messages.singleOrNull { message -> message.id == assistantMessageId }
        if (current != null) {
            reasoningExpanded.remove(assistantMessageId)
            replaceMessage(
                current.copy(
                    text = completion.text,
                    status = ChatMessageStatus.COMPLETE,
                    target = completion.target,
                    usage = completion.usage,
                    truncated = completion.truncated,
                    reasoning = completion.reasoning,
                ),
            )
            if (completion.truncated) showSnackbar(drawerLayout, getString(R.string.chat_generation_truncated))
            feedReading(assistantMessageId, final = true)
            // Nothing (more) to read, for example without an engine: listen again (D13).
            if (assistantMessageId == voiceReplyId && readingMessageId != assistantMessageId) {
                dispatchVoice(VoiceEvent.ReplyDone)
            }
        }
        finishGenerationUi()
    }

    private fun failGeneration(generation: ChatGenerationSnapshot, failureText: String) {
        stopReading()
        dispatchVoice(VoiceEvent.GenerationFailed)
        val current = messages.singleOrNull { message -> message.id == generation.assistantMessageId }
        if (current != null) {
            reasoningExpanded.remove(current.id)
            replaceMessage(
                current.copy(
                    text = ChatGenerationText.withFailure(generation.text, failureText),
                    status = ChatMessageStatus.FAILED,
                    usage = null,
                    target = generation.target,
                    reasoning = generation.reasoning,
                ),
            )
        }
        finishGenerationUi()
        persistConversationNow()
        // OpenCode Go's MissingSessionID rejection offers to add the session header (1.8.0 P12.2, D169).
        val sessionProfileId = generation.target.takeIf { ServiceHeaderPolicy.isMissingSessionError(failureText) }
            ?.let { target -> runCatching { AiTargetIds.requireProfileId(target.targetId) }.getOrNull() }
        showSnackbar(
            drawerLayout,
            getString(R.string.chat_generation_failed_short),
            com.google.android.material.snackbar.Snackbar.LENGTH_LONG,
            actionText = sessionProfileId?.let { getString(R.string.service_headers_add_session_action) },
            onAction = sessionProfileId?.let { profileId ->
                {
                    startActivity(
                        ServiceDetailActivity.intent(this, profileId)
                            .putExtra(ServiceDetailActivity.EXTRA_ADD_SESSION_HEADER, true),
                    )
                }
            },
        )
    }

    private fun finishGenerationUi() {
        applyGenerationState(null)
        renderComposerState()
        input.requestFocus()
    }

    private fun invalidateConversationContextFrom(messageId: Long) {
        cancelSummaryCheckpoint()
        generationCoordinator.resetSummaryFailure()
        val invalidated = ConversationContextPolicy.invalidateFrom(
            state = conversationContextState,
            messageId = messageId,
        )
        if (invalidated != conversationContextState) {
            conversationContextState = invalidated
            markConversationChanged()
        }
    }

    private fun cancelSummaryCheckpoint() {
        generationCoordinator.cancelSummaryCheckpoint()
    }

    /** Stops the reply being generated with a hard cancel of its backend (roadmap D77). */
    private fun stopGeneration(showToast: Boolean = true) {
        if (!generationCoordinator.isGenerating) return
        stopReading()
        val followOutput = uiSettings.followStreamingOutput && !searchExpanded && messagesScroll.isFollowing
        val stopped = generationCoordinator.stop()
        if (stopped != null && stopped.conversationId == currentConversationId) {
            val current = messages.singleOrNull { message -> message.id == stopped.assistantMessageId }
            if (current != null) {
                reasoningExpanded.remove(current.id)
                replaceMessage(
                    current.copy(
                        text = stopped.text,
                        status = ChatMessageStatus.STOPPED,
                        usage = null,
                        target = stopped.target,
                        reasoning = stopped.reasoning,
                    ),
                )
            }
        }
        applyGenerationState(null)
        renderComposerState()
        if (followOutput) scrollToBottom()
        persistConversationNow()
        if (showToast) {
            showSnackbar(drawerLayout, getString(R.string.chat_generation_stopped))
        }
    }

    private fun startNewConversation(
        target: ConversationTargetSnapshot? = targetCatalog?.let(ConversationTargetPolicy::defaultSnapshot),
        keepPendingAttachments: Boolean = false,
    ) {
        cancelLiveDictation()
        dispatchVoice(VoiceEvent.ConversationChanged)
        stopReading()
        stopGeneration(showToast = false)
        persistConversationNow()
        closeCurrentBackend(reason = "new-conversation")
        messages.clear()
        messageViews.clear()
        markdownCache.clear()
        reasoningExpanded.clear()
        messagesColumn.removeAllViews()
        nextMessageId = 1L
        currentConversationId = newConversationId()
        conversationCreatedAtMillis = System.currentTimeMillis()
        conversationUpdatedAtMillis = conversationCreatedAtMillis
        conversationTarget = target
        conversationContextState = ConversationContextState.EMPTY
        // A new conversation starts from the profile defaults again (D72).
        conversationEffortOverride = null
        conversationFastOverride = null
        generationCoordinator.resetSummaryFailure()
        cancelSummaryCheckpoint()
        allowDeletedConversationRevival = false
        cancelEditing(restoreDraft = false)
        closeSearch()
        input.text.clear()
        draftStore.clear()
        if (!keepPendingAttachments) discardPendingAttachments()
        historyStore.rememberLastConversation(currentConversationId)
        renderTargetUi()
    }

    /** Closes the backend session with a hard cancel on its own thread; returns whether one was open. */
    private fun closeCurrentBackend(reason: String = "closed"): Boolean {
        val hadBackend = generationCoordinator.closeBackend(reason)
        renderContextUsage()
        return hadBackend
    }

    /** Editing keeps the later messages as the version shown so far, so it needs no warning (P6.1). */
    private fun requestEditMessage(messageId: Long) {
        if (isGenerating || editingMessageId != null) return
        if (!branchVersionAvailable(messageId)) return
        enterEditing(messageId)
    }

    /** Whether the turn at [userMessageId] can take another version; tells the user when not (P6.2). */
    private fun branchVersionAvailable(userMessageId: Long): Boolean {
        if (ChatBranchPolicy.versionCount(messages, userMessageId) < ChatBranchPolicy.MAXIMUM_VERSIONS) return true
        showSnackbar(drawerLayout, getString(R.string.chat_branch_limit, ChatBranchPolicy.MAXIMUM_VERSIONS))
        return false
    }

    private fun selectBranchVersion(turnMessageId: Long, versionIndex: Int) {
        if (isGenerating || editingMessageId != null) return
        val turn = messages.singleOrNull { message -> message.id == turnMessageId } ?: return
        val path = ChatBranchPolicy.withSelectedVersion(messages, turnMessageId, versionIndex) ?: return
        showPath(path, turn, reason = "branch-switch")
    }

    /**
     * Shows [path] after the versions of [turn] changed (P6, D148). Summaries and the backend session
     * from the turn on belong to the version shown before; files no version refers to any more go;
     * the turn keeps its place on the screen.
     */
    private fun showPath(path: List<ChatMessage>, turn: ChatMessage, reason: String) {
        val turnIndex = messages.indexOfFirst { message -> message.id == turn.id }
        val anchorOffset = turnAnchorView(turnIndex)?.let(::offsetInScroll)?.minus(messagesScroll.scrollY)
        dispatchVoice(VoiceEvent.ConversationChanged)
        val reading = readingMessageId
        if (reading != null && path.none { message -> message.id == reading }) stopReading()
        invalidateConversationContextFrom(ChatBranchPolicy.firstIdOfTurn(turn))
        closeCurrentBackend(reason = reason)
        val before = messages.toList()
        messages.clear()
        messages.addAll(path)
        deleteUnreferencedAttachments(before)
        markConversationChanged(schedulePersistence = false)
        allowDeletedConversationRevival = true
        persistConversationNow()
        renderTranscript(scrollToEnd = false)
        refreshActiveSearchResults()
        renderTargetUi()
        if (anchorOffset != null) keepTurnAnchor(turnIndex, anchorOffset)
    }

    /** The view that marks the turn at [turnIndex] on screen: its version switch, else its first message. */
    private fun turnAnchorView(turnIndex: Int): View? {
        val turn = messages.getOrNull(turnIndex) ?: return null
        val switchView = branchPositions.entries
            .firstOrNull { (_, position) -> position.turnMessageId == turn.id }
            ?.let { (messageId, _) -> messageViews[messageId]?.branch }
            ?.takeIf { view -> view.visibility == View.VISIBLE }
        return switchView ?: messageViews[turn.id]?.body?.parent as? View
    }

    private fun offsetInScroll(view: View): Int? {
        var top = 0
        var current = view
        while (current !== messagesScroll) {
            top += current.top
            current = current.parent as? View ?: return null
        }
        return top
    }

    /** After the next layout, scrolls so that the turn at [turnIndex] is [offset] pixels below the top again. */
    private fun keepTurnAnchor(turnIndex: Int, offset: Int) {
        val observer = messagesScroll.viewTreeObserver
        observer.addOnPreDrawListener(
            object : android.view.ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    messagesScroll.viewTreeObserver.removeOnPreDrawListener(this)
                    val top = turnAnchorView(turnIndex)?.let(::offsetInScroll) ?: return true
                    val content = messagesScroll.getChildAt(0) ?: return true
                    val maximum = (content.height - messagesScroll.height).coerceAtLeast(0)
                    messagesScroll.jumpTo((top - offset).coerceIn(0, maximum))
                    return true
                }
            },
        )
    }

    private fun enterEditing(messageId: Long) {
        val message = messages.singleOrNull { candidate -> candidate.id == messageId } ?: return
        if (message.role != ChatMessageRole.USER || isGenerating) return
        cancelLiveDictation()
        dispatchVoice(VoiceEvent.ConversationChanged)
        closeSearch()
        draftBeforeEditing = input.text.toString()
        draftStore.save(draftBeforeEditing)
        editingMessageId = messageId
        input.setText(message.text)
        input.setSelection(input.text.length)
        renderEditingState()
        renderComposerState()
        input.requestFocus()
        scheduleKeyboard(input)
    }

    private fun cancelEditing(restoreDraft: Boolean = true) {
        val previousDraft = draftBeforeEditing
        editingMessageId = null
        draftBeforeEditing = null
        if (restoreDraft && previousDraft != null && ::input.isInitialized) {
            input.setText(previousDraft)
            input.setSelection(input.text.length)
        } else if (!restoreDraft) {
            draftStore.clear()
        }
        renderEditingState()
        renderComposerState()
    }

    private fun renderEditingState() {
        if (!::editingBar.isInitialized) return
        editingBar.visibility = if (editingMessageId == null) View.GONE else View.VISIBLE
    }

    private fun showSearch() {
        val item = searchMenuItem ?: return
        if (!item.isActionViewExpanded) {
            if (!item.expandActionView()) return
        }
        toolbar.post { focusSearchInput() }
    }

    private fun focusSearchInput() {
        if (!::searchInput.isInitialized) return
        searchInput.requestFocus()
        searchInput.setSelection(searchInput.text.length)
        scheduleKeyboard(searchInput)
    }

    private fun closeSearch() {
        val item = searchMenuItem
        if (item?.isActionViewExpanded == true) {
            item.collapseActionView()
        } else {
            clearSearchState()
        }
    }

    private fun clearSearchState() {
        val shouldHideKeyboard = searchExpanded ||
            (::searchInput.isInitialized && searchInput.hasFocus())
        searchExpanded = false
        if (::searchInput.isInitialized) {
            searchInput.setText("")
            searchInput.clearFocus()
        }
        searchMatches = emptyList()
        currentSearchMatchIndex = -1
        updateSearchControls()
        messages.forEach(::updateMessageView)
        toolbar.subtitle = null
        if (shouldHideKeyboard && ::searchInput.isInitialized) hideKeyboard(searchInput)
    }

    private fun refreshSearchResults(selectFirst: Boolean, locate: Boolean) {
        if (!::searchInput.isInitialized || !::messagesColumn.isInitialized) return
        val previous = searchMatches.getOrNull(currentSearchMatchIndex)
        val refreshed = ConversationSearchPolicy.find(messages, searchInput.text.toString())
        searchMatches = refreshed
        currentSearchMatchIndex = when {
            refreshed.isEmpty() -> -1
            selectFirst -> 0
            previous != null && previous in refreshed -> refreshed.indexOf(previous)
            else -> currentSearchMatchIndex.coerceIn(0, refreshed.lastIndex)
        }
        updateSearchControls()
        messages.forEach(::updateMessageView)
        if (locate && currentSearchMatchIndex >= 0) locateCurrentSearchResult()
    }

    private fun refreshActiveSearchResults() {
        if (
            ::searchInput.isInitialized && searchExpanded && searchInput.text.isNotBlank()
        ) {
            refreshSearchResults(selectFirst = false, locate = false)
        }
    }

    private fun updateSearchControls() {
        toolbar.subtitle = if (searchExpanded && searchMatches.isNotEmpty()) {
            getString(
                R.string.chat_search_match_count,
                currentSearchMatchIndex + 1,
                searchMatches.size,
            )
        } else {
            null
        }
        refreshOptionsMenuState()
    }

    private fun moveSearchResult(offset: Int) {
        if (searchMatches.isEmpty()) return
        currentSearchMatchIndex = (
            currentSearchMatchIndex.coerceAtLeast(0) + offset + searchMatches.size
            ) % searchMatches.size
        updateSearchControls()
        messages.forEach(::updateMessageView)
        locateCurrentSearchResult()
    }

    private fun locateCurrentSearchResult() {
        val match = searchMatches.getOrNull(currentSearchMatchIndex) ?: return
        messageViews[match.messageId]?.body?.locate(match.start)
    }

    private fun applyUiSettings() {
        if (::input.isInitialized) {
            input.setTextSize(TypedValue.COMPLEX_UNIT_SP, uiSettings.fontSize.inputSp)
            input.imeOptions = editorImeOptions()
            syncComposerControlHeight()
            getSystemService(InputMethodManager::class.java).restartInput(input)
        }
        messageViews.values.forEach { holder ->
            holder.body.setMessageTextSize(uiSettings.fontSize.messageSp)
        }
        messages.forEach(::updateMessageView)
        if (currentSearchMatchIndex >= 0) locateCurrentSearchResult()
        renderContextUsage()
    }

    private fun restorePendingAttachments(state: Bundle?) {
        val saved = state?.getByteArray(STATE_PENDING_ATTACHMENTS)?.let(ChatAttachmentCodec::decode)
        pendingAttachments.clear()
        pendingAttachments += (saved ?: draftStore.loadAttachments())
            .filter { attachment -> attachmentStore.pendingFile(attachment).isFile }
    }

    /** Attachments the send button would send: the edited message's, or the picked ones. */
    private fun composerAttachments(): List<ChatAttachment> {
        val editing = editingMessageId ?: return pendingAttachments
        return messages.singleOrNull { message -> message.id == editing }?.attachments.orEmpty()
    }

    /** "+" left of the input (P4.1): pictures through the photo picker, other files as documents. */
    private fun onAttachClicked(anchor: View) {
        if (editingMessageId != null) {
            showSnackbar(drawerLayout, getString(R.string.chat_attachment_unavailable_editing))
            return
        }
        val target = resolvedConversationTarget()
        if (!isTargetReady(target)) {
            showTargetSelector()
            return
        }
        val attachmentInput = checkNotNull(target).capabilities.attachments
        if (attachmentInput == null) {
            showSnackbar(drawerLayout, getString(R.string.chat_attachment_unavailable_target))
            return
        }
        if (pendingAttachments.size + ChatAttachmentImportQueue.running >= ChatAttachmentLimits.MAXIMUM_PER_MESSAGE) {
            showAttachmentRefusal(ChatAttachmentRefusal.TOO_MANY)
            return
        }
        PopupMenu(this, anchor).apply {
            menu.add(
                Menu.NONE,
                MENU_ATTACH_IMAGES,
                0,
                if (attachmentInput.images) R.string.chat_attachment_pick_images else R.string.chat_attachment_pick_images_unsupported,
            ).isEnabled = attachmentInput.images
            menu.add(Menu.NONE, MENU_ATTACH_FILES, 1, R.string.chat_attachment_pick_files)
            setOnMenuItemClickListener { item ->
                try {
                    when (item.itemId) {
                        MENU_ATTACH_IMAGES -> attachmentImagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                        MENU_ATTACH_FILES -> attachmentFilePicker.launch(arrayOf("*/*"))
                    }
                } catch (_: ActivityNotFoundException) {
                    showSnackbar(drawerLayout, getString(R.string.chat_attachment_picker_unavailable))
                }
                true
            }
            show()
        }
    }

    private fun importAttachments(uris: List<Uri>) {
        if (destroyed) return
        val picked = uris.distinct()
        if (picked.isEmpty()) return
        val free = ChatAttachmentLimits.MAXIMUM_PER_MESSAGE - pendingAttachments.size - ChatAttachmentImportQueue.running
        val accepted = picked.take(free.coerceAtLeast(0))
        if (accepted.size < picked.size) showAttachmentRefusal(ChatAttachmentRefusal.TOO_MANY)
        if (accepted.isEmpty()) return
        ChatAttachmentImportQueue.submit(attachmentStore, accepted)
        renderComposerState()
    }

    private fun onAttachmentImported(result: ChatAttachmentImport) {
        when (result) {
            is ChatAttachmentImport.Failed -> showSnackbar(drawerLayout, attachmentImportFailureText(result))
            is ChatAttachmentImport.Imported -> {
                val attachment = result.attachment
                val refusal = ChatAttachmentLimits.refusal(
                    pending = pendingAttachments,
                    conversationBytes = ChatAttachmentLimits.conversationBytes(messages),
                    candidate = attachment,
                )
                if (refusal != null) {
                    attachmentStore.discardPending(listOf(attachment))
                    showAttachmentRefusal(refusal)
                } else {
                    pendingAttachments += attachment
                    persistComposerDraft()
                    val target = resolvedConversationTarget()?.takeIf(::isTargetReady)
                    if (
                        target != null &&
                        ChatAttachmentLimits.unsupported(listOf(attachment), target.capabilities.attachments).isNotEmpty()
                    ) {
                        showSnackbar(drawerLayout, getString(R.string.chat_attachment_unsupported_now, attachment.name))
                    }
                }
            }
        }
        renderComposerState()
    }

    private fun attachmentImportFailureText(result: ChatAttachmentImport.Failed): String = getString(
        when (result.failure) {
            ChatAttachmentImportFailure.UNSUPPORTED_TYPE -> R.string.chat_attachment_failed_type
            ChatAttachmentImportFailure.TOO_LARGE -> R.string.chat_attachment_failed_size
            ChatAttachmentImportFailure.UNREADABLE -> R.string.chat_attachment_failed_read
            ChatAttachmentImportFailure.BINARY_TEXT -> R.string.chat_attachment_failed_text
            ChatAttachmentImportFailure.PDF_PROTECTED -> R.string.chat_attachment_failed_pdf_protected
            ChatAttachmentImportFailure.PDF_TOO_MANY_PAGES -> R.string.chat_attachment_failed_pdf_pages
        },
        result.name.ifEmpty { getString(R.string.chat_attachment_unnamed) },
    )

    private fun showAttachmentRefusal(refusal: ChatAttachmentRefusal) {
        showSnackbar(
            drawerLayout,
            when (refusal) {
                ChatAttachmentRefusal.TOO_MANY ->
                    getString(R.string.chat_attachment_too_many, ChatAttachmentLimits.MAXIMUM_PER_MESSAGE)
                ChatAttachmentRefusal.MESSAGE_TOO_LARGE ->
                    getString(R.string.chat_attachment_message_too_large, mebibytes(ChatAttachmentLimits.MAXIMUM_MESSAGE_BYTES))
                ChatAttachmentRefusal.CONVERSATION_TOO_LARGE ->
                    getString(R.string.chat_attachment_conversation_full, mebibytes(ChatAttachmentLimits.MAXIMUM_CONVERSATION_BYTES))
            },
        )
    }

    /** Checks the picked attachments against the target before anything is committed. */
    private fun attachmentsSendable(target: AiTarget, attachments: List<ChatAttachment>): Boolean {
        val attachmentInput = target.capabilities.attachments
        val unsupported = ChatAttachmentLimits.unsupported(attachments, attachmentInput)
        val refusal = when {
            unsupported.isNotEmpty() -> getString(
                R.string.chat_attachment_send_unsupported,
                unsupported.joinToString(", ") { attachment -> attachment.name },
            )
            !ChatAttachmentLimits.fitsRequest(attachments, checkNotNull(attachmentInput)) -> getString(
                R.string.chat_attachment_send_too_large,
                mebibytes(attachmentInput.maximumRequestBytes),
                attachmentInput.maximumRequestImages,
            )
            ChatAttachmentLimits.conversationBytes(messages) + attachments.sumOf(ChatAttachment::sizeBytes) >
                ChatAttachmentLimits.MAXIMUM_CONVERSATION_BYTES -> getString(
                R.string.chat_attachment_conversation_full,
                mebibytes(ChatAttachmentLimits.MAXIMUM_CONVERSATION_BYTES),
            )
            else -> null
        } ?: return true
        showSnackbar(drawerLayout, refusal)
        return false
    }

    private fun mebibytes(bytes: Long): Long = bytes / (1024L * 1024L)

    private fun removePendingAttachment(attachment: ChatAttachment) {
        if (!pendingAttachments.remove(attachment)) return
        attachmentStore.discardPending(listOf(attachment))
        persistComposerDraft()
        renderComposerState()
    }

    /** A new or another conversation starts with an empty composer, picked files included. */
    private fun discardPendingAttachments() {
        if (pendingAttachments.isEmpty()) return
        attachmentStore.discardPending(pendingAttachments.toList())
        pendingAttachments.clear()
        draftStore.saveAttachments(emptyList())
    }

    /**
     * Files that [before] referred to and no version of the conversation refers to any more (delete
     * from here, delete a version) go at once; a file a version that is not shown still uses stays (D148).
     */
    private fun deleteUnreferencedAttachments(before: List<ChatMessage>) {
        val kept = ChatBranchPolicy.attachmentFileNames(messages)
        val dropped = ChatBranchPolicy.allMessages(before)
            .flatMap(ChatMessage::attachments)
            .filter { attachment -> attachment.fileName !in kept }
            .distinctBy(ChatAttachment::fileName)
        if (dropped.isNotEmpty()) attachmentStore.deleteFiles(currentConversationId, dropped)
    }

    private fun renderAttachButton(target: AiTarget?) {
        if (!::attachButton.isInitialized) return
        val available = target != null && editingMessageId == null && target.capabilities.attachments != null
        attachButton.alpha = if (available) 1f else Ui.DISABLED_ALPHA
    }

    private fun renderAttachmentBar(target: AiTarget?) {
        if (!::attachmentBar.isInitialized) return
        val editing = editingMessageId != null
        val unsupported = if (target == null) {
            emptySet()
        } else {
            ChatAttachmentLimits.unsupported(pendingAttachments, target.capabilities.attachments)
                .mapTo(HashSet(), ChatAttachment::id)
        }
        val importing = ChatAttachmentImportQueue.running > 0
        val key = buildString {
            append(editing).append(importing)
            pendingAttachments.forEach { attachment ->
                append('|').append(attachment.id).append(attachment.id in unsupported)
            }
        }
        if (key == renderedAttachmentKey) return
        renderedAttachmentKey = key
        if (editing) {
            attachmentBar.visibility = View.GONE
            return
        }
        attachmentViews.render(attachmentBar, pendingAttachments, unsupported, importing, ::removePendingAttachment)
    }

    private fun persistComposerDraft() {
        if (!::draftStore.isInitialized || !::input.isInitialized) return
        val draft = if (editingMessageId == null) input.text else draftBeforeEditing
        draftStore.save(draft)
        draftStore.saveAttachments(pendingAttachments)
    }

    private fun editorImeOptions(): Int = when (uiSettings.enterKeyBehavior) {
        EnterKeyBehavior.SEND -> EditorInfo.IME_ACTION_SEND
        EnterKeyBehavior.NEW_LINE -> EditorInfo.IME_ACTION_NONE
    }

    private fun markConversationChanged(schedulePersistence: Boolean = true) {
        conversationUpdatedAtMillis = System.currentTimeMillis().coerceAtLeast(
            conversationCreatedAtMillis,
        )
        if (schedulePersistence && !persistenceScheduled) {
            persistenceScheduled = true
            mainHandler.postDelayed(persistConversationRunnable, PERSISTENCE_DELAY_MILLIS)
        }
    }

    private fun persistConversationNow() {
        mainHandler.removeCallbacks(persistConversationRunnable)
        persistenceScheduled = false
        // Detached, this copy may be older than what the coordinator wrote (see onStop).
        if (!generationAttached || messages.isEmpty()) return
        val conversation = StoredConversation(
            id = currentConversationId,
            title = ConversationHistoryPolicy.titleFor(
                messages,
                getString(R.string.chat_history_untitled),
            ),
            createdAtMillis = conversationCreatedAtMillis,
            updatedAtMillis = conversationUpdatedAtMillis,
            target = conversationTarget,
            messages = messages.toList(),
            contextState = conversationContextState,
            effortOverride = conversationEffortOverride,
            fastOverride = conversationFastOverride,
        )
        val persisted = runCatching {
            historyStore.upsert(
                conversation,
                reviveDeleted = allowDeletedConversationRevival,
            )
        }
            .onFailure { error -> Log.e(TAG, "Unable to persist launcher conversation", error) }
            .getOrDefault(false)
        if (persisted) {
            allowDeletedConversationRevival = false
            Log.d(
                TAG,
                "Conversation persist conversation=$currentConversationId " +
                    "messages=${messages.size} " +
                    "summarySegments=${conversationContextState.summarySegments.size} " +
                    "workingMemoryItems=${conversationContextState.workingMemory.size}",
            )
            if (
                ::drawerLayout.isInitialized &&
                drawerLayout.isDrawerOpen(GravityCompat.START)
            ) {
                refreshDrawerHistory()
            }
        }
    }

    private fun restoreStoredConversation(conversationId: String?): Boolean {
        val stored = historyStore.find(conversationId) ?: return false
        applyStoredConversation(stored)
        return true
    }

    private fun applyStoredConversation(conversation: StoredConversation) {
        messages.clear()
        messages += ChatConversationPolicy.restore(
            conversation.messages,
            generatingMessageId = generationCoordinator.activeFor(conversation.id)?.assistantMessageId,
        )
        currentConversationId = conversation.id
        conversationCreatedAtMillis = conversation.createdAtMillis
        conversationUpdatedAtMillis = conversation.updatedAtMillis
        conversationTarget = conversation.target
        conversationContextState = conversation.contextState
        conversationEffortOverride = conversation.effortOverride
        conversationFastOverride = conversation.fastOverride
        generationCoordinator.resetSummaryFailure()
        nextMessageId = ChatBranchPolicy.maximumId(messages) + 1L
        markdownCache.clear()
        allowDeletedConversationRevival = false
        historyStore.rememberLastConversation(currentConversationId)
    }

    private fun switchConversation(conversationId: String, keepPendingAttachments: Boolean = false) {
        val target = historyStore.find(conversationId)
        if (target == null) {
            showSnackbar(drawerLayout, getString(R.string.chat_history_not_found))
            return
        }
        cancelLiveDictation()
        dispatchVoice(VoiceEvent.ConversationChanged)
        stopReading()
        if (isGenerating) stopGeneration(showToast = false) else persistConversationNow()
        cancelSummaryCheckpoint()
        // A reply the resident listener started in that conversation goes on and is shown here (D213).
        if (generationCoordinator.activeFor(conversationId) == null) closeCurrentBackend(reason = "switch-conversation")
        cancelEditing(restoreDraft = false)
        closeSearch()
        input.text.clear()
        draftStore.clear()
        if (!keepPendingAttachments) discardPendingAttachments()
        applyStoredConversation(target)
        renderTranscript()
        renderTargetUi()
        applyUiSettings()
        applyGenerationState(generationCoordinator.activeFor(currentConversationId))
    }

    private fun resolvedConversationTarget(): AiTarget? =
        ConversationTargetPolicy.resolve(conversationTarget, targetCatalog)

    private fun isConversationTargetReady(): Boolean {
        return isTargetReady(resolvedConversationTarget())
    }

    private fun isConversationLocalModelDeleted(): Boolean {
        val snapshot = conversationTarget ?: return false
        return snapshot.locality == AiTargetLocality.LOCAL &&
            targetCatalogAvailability == TargetCatalogAvailability.READY &&
            resolvedConversationTarget() == null
    }

    private fun isTargetReady(target: AiTarget?): Boolean =
        targetCatalogAvailability == TargetCatalogAvailability.READY && ChatTurns.ready(target)

    private fun targetSummary(snapshot: ConversationTargetSnapshot): String =
        generationText.targetSummary(snapshot)

    private fun targetBarSummary(snapshot: ConversationTargetSnapshot): String = getString(
        R.string.chat_model_switch_summary,
        targetDisplayName(snapshot),
        snapshot.modelId,
    )

    private fun targetDisplayName(snapshot: ConversationTargetSnapshot): String =
        generationText.displayName(snapshot)

    private fun targetLocalityLabel(locality: AiTargetLocality): String =
        generationText.localityLabel(locality)

    private fun showTargetSelector() {
        val catalog = targetCatalog
        if (
            targetCatalogAvailability != TargetCatalogAvailability.READY ||
            catalog == null || catalog.targets.isEmpty()
        ) {
            showTargetConfigurationDialog()
            return
        }
        val current = resolvedConversationTarget()?.takeIf(::isTargetReady)
        val pickerTexts = TargetPickerTexts(this)
        showModelPickerSheet(
            ModelPickerState(
                targets = catalog.targets,
                selectedTargetId = conversationTarget?.targetId,
                favorites = modelPickerFavorites.load(),
                currentTarget = current,
                effort = current?.let(::conversationEffort),
                fast = current?.let(::conversationFast),
            ),
            ModelPickerActions(
                rowTitle = pickerTexts::rowTitle,
                rowSubtitle = pickerTexts::rowSubtitle,
                groupTitle = pickerTexts::groupTitle,
                searchText = pickerTexts::searchText,
                isReady = ::isTargetReady,
                onSelect = { target ->
                    if (!target.configured || !target.available || !target.capabilities.streaming) {
                        showUnavailableTargetDialog(target)
                    } else {
                        requestTargetSelection(target)
                    }
                },
                onToggleFavorite = modelPickerFavorites::toggle,
                onEffort = { effort ->
                    conversationEffortOverride = effort
                    generationOverridesChanged()
                },
                onFast = { fast ->
                    conversationFastOverride = fast
                    generationOverridesChanged()
                },
                onManage = ::openModelManager,
            ),
        )
    }

    /** Effort or fast changed for this conversation (D72): saved with the history, shown in the target bar. */
    private fun generationOverridesChanged() {
        if (messages.isNotEmpty()) persistConversationNow()
        renderTargetUi()
    }

    private fun requestTargetSelection(target: AiTarget) {
        when (
            ConversationTargetPolicy.selectionDisposition(
                current = conversationTarget,
                candidate = target,
                hasMessages = messages.isNotEmpty(),
            )
        ) {
            ConversationTargetSelectionDisposition.UNCHANGED -> Unit
            ConversationTargetSelectionDisposition.APPLY ->
                applyConversationTarget(target, announce = false)
            ConversationTargetSelectionDisposition.CONFIRM_EXISTING_CONVERSATION ->
                confirmTargetChange(target)
        }
    }

    private fun confirmTargetChange(target: AiTarget) {
        val destinationWarning = if (target.locality == AiTargetLocality.REMOTE) {
            getString(R.string.chat_target_change_cloud_warning)
        } else {
            getString(R.string.chat_target_change_local_warning)
        }
        materialDialog()
            .setTitle(R.string.chat_target_change_title)
            .setMessage(
                getString(
                    R.string.chat_target_change_message,
                    targetDisplayName(ConversationTargetSnapshot.from(target)),
                    destinationWarning,
                ),
            )
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.chat_target_continue_current) { _, _ ->
                applyConversationTarget(target, announce = true)
            }
            .setPositiveButton(R.string.chat_target_start_new) { _, _ ->
                startNewConversation(ConversationTargetSnapshot.from(target))
            }
            .show()
            .also(::tintDialogButtons)
    }

    private fun applyConversationTarget(target: AiTarget, announce: Boolean) {
        dispatchVoice(VoiceEvent.ConversationChanged)
        if (isGenerating) stopGeneration(showToast = false)
        cancelSummaryCheckpoint()
        generationCoordinator.resetSummaryFailure()
        closeCurrentBackend(reason = "target-changed")
        val snapshot = ConversationTargetSnapshot.from(target)
        conversationTarget = snapshot
        if (announce && messages.isNotEmpty()) {
            appendMessage(
                ChatMessage(
                    id = allocateMessageId(),
                    role = ChatMessageRole.NOTICE,
                    text = getString(R.string.chat_target_changed_notice, targetSummary(snapshot)),
                ),
            )
            persistConversationNow()
        } else {
            if (messages.isNotEmpty()) {
                markConversationChanged()
                persistConversationNow()
            }
            renderTargetUi()
        }
    }

    private fun showUnavailableTargetDialog(target: AiTarget) {
        materialDialog()
            .setTitle(R.string.chat_target_unavailable_title)
            .setMessage(
                getString(
                    R.string.chat_target_unavailable_picker_message,
                    targetDisplayName(ConversationTargetSnapshot.from(target)),
                ),
            )
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.model_picker_manage) { _, _ -> openModelManager() }
            .show()
            .also(::tintDialogButtons)
    }

    private fun showUnavailableRegenerationTargetDialog(
        snapshot: ConversationTargetSnapshot,
    ) {
        materialDialog()
            .setTitle(R.string.chat_regenerate_target_unavailable_title)
            .setMessage(
                getString(
                    R.string.chat_regenerate_target_unavailable_message,
                    targetSummary(snapshot),
                ),
            )
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.model_picker_manage) { _, _ -> openModelManager() }
            .show()
            .also(::tintDialogButtons)
    }

    private fun showTargetConfigurationDialog() {
        materialDialog()
            .setTitle(R.string.chat_target_selector_empty_title)
            .setMessage(R.string.chat_target_selector_empty_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.model_picker_manage) { _, _ -> openModelManager() }
            .show()
            .also(::tintDialogButtons)
    }

    private fun showKeyboard(target: View) {
        getSystemService(InputMethodManager::class.java).showSoftInput(
            target,
            InputMethodManager.SHOW_IMPLICIT,
        )
    }

    private fun scheduleKeyboard(target: View) {
        mainHandler.postDelayed(
            {
                if (!destroyed && target.isAttachedToWindow && target.hasFocus()) {
                    showKeyboard(target)
                }
            },
            KEYBOARD_REQUEST_DELAY_MILLIS,
        )
    }

    /** "Models and services" (roadmap D95); every target dialog and the picker land there (D103). */
    private fun openModelManager() {
        startActivity(Intent(this, ModelManagerActivity::class.java))
    }

    private fun copyMessage(messageId: Long): Boolean {
        val message = messages.singleOrNull { candidate -> candidate.id == messageId } ?: return false
        if (message.text.isEmpty()) return false
        getSystemService(ClipboardManager::class.java).setPrimaryClip(
            ClipData.newPlainText(getString(R.string.chat_clipboard_label), message.text),
        )
        showSnackbar(drawerLayout, getString(R.string.chat_message_copied))
        return true
    }

    private fun showMessageActions(messageId: Long) {
        val message = messages.singleOrNull { candidate -> candidate.id == messageId } ?: return
        if (message.text.isEmpty()) return
        val actions = when (message.role) {
            ChatMessageRole.USER -> listOf(
                MessageAction.COPY,
                MessageAction.EDIT,
                MessageAction.DELETE,
            )
            ChatMessageRole.ASSISTANT -> listOfNotNull(
                MessageAction.COPY,
                readAloudAction(message),
                MessageAction.REGENERATE,
            )
            ChatMessageRole.NOTICE -> return
        }
        messageActionsDialog = materialDialog()
            .setItems(actions.map { action -> getString(action.labelResource) }.toTypedArray()) { _, index ->
                when (actions[index]) {
                    MessageAction.COPY -> copyMessage(messageId)
                    MessageAction.EDIT -> requestEditMessage(messageId)
                    MessageAction.DELETE -> requestDeleteMessage(messageId)
                    MessageAction.REGENERATE -> requestRegenerateMessage(messageId)
                    MessageAction.READ_ALOUD -> readMessageAloud(messageId)
                    MessageAction.STOP_READING -> stopReading()
                }
            }
            .show()
            .also(::tintDialogButtons)
    }

    /** Instrumentation only: the last message menu shown. */
    @VisibleForTesting
    internal var messageActionsDialog: AlertDialog? = null
        private set

    /** Instrumentation only: opens the menu of [messageId] as a long press would (P6.3). */
    @VisibleForTesting
    internal fun showMessageActionsForTest(messageId: Long) = showMessageActions(messageId)

    /** Instrumentation only: the last confirmation for deleting a version (P6.3). */
    @VisibleForTesting
    internal var deleteVersionDialog: AlertDialog? = null
        private set

    private fun readAloudAction(message: ChatMessage): MessageAction? = when (
        ReadAloudPolicy.menuItem(
            reply = ReadableReply(
                messageId = message.id,
                isAssistant = message.role == ChatMessageRole.ASSISTANT,
                complete = message.status == ChatMessageStatus.COMPLETE,
                text = message.text,
            ),
            readingMessageId = readingMessageId,
            engineAvailable = speechAvailability.readAloudAvailable,
        )
    ) {
        ReadAloudMenuItem.READ -> MessageAction.READ_ALOUD
        ReadAloudMenuItem.STOP -> MessageAction.STOP_READING
        null -> null
    }

    private fun requestDeleteMessage(messageId: Long) {
        val branches = messages.singleOrNull { message -> message.id == messageId }?.branches
        if (branches != null) {
            requestDeleteVersion(messageId, branches)
            return
        }
        val impact = ConversationDeletionPolicy.impact(messages, messageId) ?: return
        materialDialog()
            .setTitle(R.string.chat_delete_warning_title)
            .setMessage(getString(R.string.chat_delete_warning_message, impact.laterMessageCount))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.chat_message_delete) { _, _ ->
                deleteMessageAndFollowing(messageId)
            }
            .show()
            .also { dialog ->
                tintDialogButtons(dialog)
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    ?.setTextColor(getColor(R.color.validation_error))
            }
    }

    /** A turn with several versions loses only the version shown; the others stay (P6.1, D82). */
    private fun requestDeleteVersion(messageId: Long, branches: ChatMessageBranches) {
        deleteVersionDialog = materialDialog()
            .setTitle(R.string.chat_delete_version_title)
            .setMessage(getString(R.string.chat_delete_version_message, branches.selected + 1, branches.count))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.chat_message_delete) { _, _ -> deleteShownVersion(messageId) }
            .show()
            .also { dialog ->
                tintDialogButtons(dialog)
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    ?.setTextColor(getColor(R.color.validation_error))
            }
    }

    private fun deleteShownVersion(messageId: Long) {
        if (isGenerating) stopGeneration(showToast = false)
        val turn = messages.singleOrNull { message -> message.id == messageId } ?: return
        val path = ChatBranchPolicy.withoutShownVersion(messages, messageId) ?: return
        cancelEditing(restoreDraft = true)
        showPath(path, turn, reason = "delete-version")
    }

    private fun deleteMessageAndFollowing(messageId: Long) {
        val retained = ConversationDeletionPolicy.prefixBefore(messages, messageId) ?: return
        dispatchVoice(VoiceEvent.ConversationChanged)
        val reading = readingMessageId
        if (reading != null && retained.none { message -> message.id == reading }) stopReading()
        if (isGenerating) stopGeneration(showToast = false)
        invalidateConversationContextFrom(messageId)
        closeCurrentBackend(reason = "delete-messages")
        closeSearch()
        cancelEditing(restoreDraft = true)
        val before = messages.toList()
        messages.clear()
        messages.addAll(retained)
        deleteUnreferencedAttachments(before)
        markdownCache.clear()
        markConversationChanged(schedulePersistence = false)
        if (messages.isEmpty()) {
            historyStore.delete(setOf(currentConversationId))
            allowDeletedConversationRevival = false
        } else {
            allowDeletedConversationRevival = true
            persistConversationNow()
        }
        renderTranscript()
        renderTargetUi()
        refreshDrawerHistory()
    }

    private fun requestRegenerateMessage(messageId: Long) {
        val impact = ConversationRegenerationPolicy.impact(messages, messageId) ?: return
        // The reply regenerated stays as a version of its turn, so only the limit and a changed
        // destination need the user (P6.1).
        if (!branchVersionAvailable(impact.userMessageId)) return
        val originalTarget = ConversationTargetPolicy.resolveExact(
            impact.responseTarget,
            targetCatalog,
        )
        if (!isTargetReady(originalTarget)) {
            showUnavailableRegenerationTargetDialog(impact.responseTarget)
            return
        }
        checkNotNull(originalTarget)
        if (conversationTarget?.matchesExecutionIdentity(originalTarget) == true) {
            regenerateMessage(impact.userMessageId, impact.responseTarget)
            return
        }
        val destinationWarning = if (impact.responseTarget.locality == AiTargetLocality.REMOTE) {
            getString(R.string.chat_target_change_cloud_warning)
        } else {
            getString(R.string.chat_target_change_local_warning)
        }
        materialDialog()
            .setTitle(R.string.chat_regenerate_warning_title)
            .setMessage(
                getString(
                    R.string.chat_regenerate_original_target_message,
                    targetSummary(impact.responseTarget),
                    destinationWarning,
                ),
            )
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.chat_message_regenerate) { _, _ ->
                regenerateMessage(impact.userMessageId, impact.responseTarget)
            }
            .show()
            .also(::tintDialogButtons)
    }

    private fun regenerateMessage(
        userMessageId: Long,
        responseTarget: ConversationTargetSnapshot,
    ) {
        val userMessage = messages.singleOrNull { message -> message.id == userMessageId }
            ?.takeIf { message -> message.role == ChatMessageRole.USER }
            ?: return
        if (isGenerating) stopGeneration(showToast = false)
        draftBeforeEditing = null
        editingMessageId = userMessage.id
        input.setText(userMessage.text)
        input.setSelection(input.text.length)
        sendCurrentMessage(targetOverride = responseTarget)
    }

    private fun formatUsage(message: ChatMessage, usage: ChatMessageUsage): String {
        val duration = if (usage.durationMillis < MILLIS_PER_SECOND) {
            getString(R.string.chat_duration_milliseconds, usage.durationMillis)
        } else {
            getString(
                R.string.chat_duration_seconds,
                String.format(Locale.getDefault(), "%.1f", usage.durationMillis / 1_000.0),
            )
        }
        return getString(
            R.string.chat_usage_format,
            usage.inputTokens,
            usage.outputTokens,
            duration,
            ChatConversationPolicy.cumulativeInputTokensThrough(messages, message.id),
        )
    }

    private fun saveConversationTarget(outState: Bundle) {
        val snapshot = conversationTarget ?: return
        outState.putString(STATE_CONVERSATION_TARGET_ID, snapshot.targetId)
        outState.putString(STATE_CONVERSATION_TARGET_PROVIDER_ID, snapshot.providerId)
        outState.putString(STATE_CONVERSATION_TARGET_MODEL_ID, snapshot.modelId)
        outState.putString(STATE_CONVERSATION_TARGET_NAME, snapshot.displayName)
        outState.putString(STATE_CONVERSATION_TARGET_LOCALITY, snapshot.locality.name)
    }

    private fun restoreConversationTarget(state: Bundle): ConversationTargetSnapshot? {
        val targetId = state.getString(STATE_CONVERSATION_TARGET_ID) ?: return null
        val providerId = state.getString(STATE_CONVERSATION_TARGET_PROVIDER_ID) ?: return null
        val modelId = state.getString(STATE_CONVERSATION_TARGET_MODEL_ID) ?: return null
        val displayName = state.getString(STATE_CONVERSATION_TARGET_NAME) ?: return null
        val locality = state.getString(STATE_CONVERSATION_TARGET_LOCALITY) ?: return null
        return runCatching {
            ConversationTargetSnapshot(
                targetId = targetId,
                providerId = providerId,
                modelId = modelId,
                displayName = displayName,
                locality = AiTargetLocality.valueOf(locality),
            )
        }.getOrNull()
    }

    private fun restoreTranscript(state: Bundle?): Boolean {
        if (state == null) return false
        restoredComposerText = state.getString(STATE_COMPOSER_TEXT)
        restoredSearchQuery = state.getString(STATE_SEARCH_QUERY)
        draftBeforeEditing = state.getString(STATE_DRAFT_BEFORE_EDITING)
        editingMessageId = if (state.containsKey(STATE_EDITING_MESSAGE_ID)) {
            state.getLong(STATE_EDITING_MESSAGE_ID)
        } else {
            null
        }
        val storedId = state.getString(STATE_CONVERSATION_ID)
        val stored = historyStore.find(storedId)
        if (stored != null) {
            applyStoredConversation(stored)
            restoreGenerationOverrides(state)
            if (messages.none { message -> message.id == editingMessageId }) editingMessageId = null
            return true
        }

        val ids = state.getLongArray(STATE_MESSAGE_IDS) ?: return false
        val roles = state.getStringArrayList(STATE_MESSAGE_ROLES) ?: return false
        val statuses = state.getStringArrayList(STATE_MESSAGE_STATUSES) ?: return false
        val texts = state.getStringArrayList(STATE_MESSAGE_TEXTS) ?: return false
        val inputTokens = state.getLongArray(STATE_MESSAGE_INPUT_TOKENS) ?: return false
        val outputTokens = state.getLongArray(STATE_MESSAGE_OUTPUT_TOKENS) ?: return false
        val durations = state.getLongArray(STATE_MESSAGE_DURATION_MILLIS) ?: return false
        val targetIds = state.getStringArrayList(STATE_MESSAGE_TARGET_IDS) ?: return false
        val targetProviderIds =
            state.getStringArrayList(STATE_MESSAGE_TARGET_PROVIDER_IDS) ?: return false
        val targetModelIds =
            state.getStringArrayList(STATE_MESSAGE_TARGET_MODEL_IDS) ?: return false
        val targetNames = state.getStringArrayList(STATE_MESSAGE_TARGET_NAMES) ?: return false
        val targetLocalities =
            state.getStringArrayList(STATE_MESSAGE_TARGET_LOCALITIES) ?: return false
        if (
            listOf(
                roles.size,
                statuses.size,
                texts.size,
                inputTokens.size,
                outputTokens.size,
                durations.size,
                targetIds.size,
                targetProviderIds.size,
                targetModelIds.size,
                targetNames.size,
                targetLocalities.size,
            )
                .any { size -> size != ids.size }
        ) {
            return false
        }
        val restored = runCatching {
            ids.indices.map { index ->
                val usage = if (
                    inputTokens[index] == NO_USAGE || outputTokens[index] == NO_USAGE ||
                    durations[index] == NO_USAGE
                ) {
                    null
                } else {
                    ChatMessageUsage(inputTokens[index], outputTokens[index], durations[index])
                }
                val target = if (targetIds[index].isEmpty()) {
                    require(
                        listOf(
                            targetProviderIds[index],
                            targetModelIds[index],
                            targetNames[index],
                            targetLocalities[index],
                        ).all(String::isEmpty),
                    )
                    null
                } else {
                    ConversationTargetSnapshot(
                        targetId = targetIds[index],
                        providerId = targetProviderIds[index],
                        modelId = targetModelIds[index],
                        displayName = targetNames[index],
                        locality = AiTargetLocality.valueOf(targetLocalities[index]),
                    )
                }
                ChatMessage(
                    id = ids[index],
                    role = ChatMessageRole.valueOf(roles[index]),
                    text = texts[index],
                    status = ChatMessageStatus.valueOf(statuses[index]),
                    usage = usage,
                    target = target,
                )
            }.also { values ->
                require(values.map(ChatMessage::id).distinct().size == values.size)
            }
        }.getOrNull() ?: return false
        val restoredConversationId = storedId?.takeIf(String::isNotBlank) ?: currentConversationId
        messages += ChatConversationPolicy.restore(
            restored,
            generatingMessageId = generationCoordinator.activeFor(restoredConversationId)?.assistantMessageId,
        )
        val minimumNextId = ChatBranchPolicy.maximumId(messages) + 1L
        nextMessageId = state.getLong(STATE_NEXT_MESSAGE_ID, minimumNextId).coerceAtLeast(minimumNextId)
        currentConversationId = storedId?.takeIf(String::isNotBlank) ?: currentConversationId
        conversationCreatedAtMillis = state.getLong(
            STATE_CONVERSATION_CREATED_AT,
            conversationCreatedAtMillis,
        ).coerceAtLeast(0L)
        conversationUpdatedAtMillis = state.getLong(
            STATE_CONVERSATION_UPDATED_AT,
            conversationCreatedAtMillis,
        ).coerceAtLeast(conversationCreatedAtMillis)
        conversationTarget = restoreConversationTarget(state)
        restoreGenerationOverrides(state)
        if (messages.none { message -> message.id == editingMessageId }) editingMessageId = null
        return true
    }

    /** The saved instance state is newer than history when the choice changed before the first send. */
    private fun restoreGenerationOverrides(state: Bundle) {
        if (state.containsKey(STATE_EFFORT_OVERRIDE)) {
            conversationEffortOverride = state.getString(STATE_EFFORT_OVERRIDE)?.let(GenerationEffort::fromPersistentId)
        }
        if (state.containsKey(STATE_FAST_OVERRIDE)) {
            conversationFastOverride = state.getString(STATE_FAST_OVERRIDE)?.toBooleanStrictOrNull()
        }
    }

    /** Effort sent with the next turn: the conversation choice or the profile default, if supported. */
    private fun conversationEffort(target: AiTarget): GenerationEffort? =
        ChatTurns.effort(target, conversationEffortOverride)

    /** Fast mode sent with the next turn: the conversation choice or the profile default, if supported. */
    private fun conversationFast(target: AiTarget): Boolean? =
        ChatTurns.fast(target, conversationFastOverride)

    private fun messagesForSavedState(): List<ChatMessage> {
        val retained = ArrayList<ChatMessage>()
        var characters = 0
        for (message in messages.asReversed()) {
            if (
                retained.size >= MAXIMUM_SAVED_MESSAGES ||
                characters + message.text.length > MAXIMUM_SAVED_CHARACTERS
            ) {
                break
            }
            retained += message
            characters += message.text.length
        }
        return retained.asReversed()
    }

    private fun allocateMessageId(): Long {
        check(nextMessageId > 0L) { "Chat message IDs are exhausted" }
        return nextMessageId.also { current ->
            nextMessageId = if (current == Long.MAX_VALUE) 0L else current + 1L
        }
    }

    private fun scrollToBottom() = messagesScroll.scrollToBottom()

    private fun hideKeyboard(target: View = input) {
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(
            target.windowToken,
            0,
        )
        target.clearFocus()
    }

    private fun applySelectableBackground(view: View) {
        val value = TypedValue()
        if (theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, value, true)) {
            view.setBackgroundResource(value.resourceId)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private data class MessageViewHolder(
        val body: MarkdownMessageView,
        val meta: TextView?,
        val reasoning: ReasoningCardView? = null,
    ) {
        /** The version switch under this message (P6.2), added when the message first needs one. */
        var branch: ChatBranchSwitchView? = null
    }

    private data class CachedMarkdown(
        val source: String,
        val document: MarkdownDocument,
    )

    private data class ViewPadding(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
    ) {
        companion object {
            fun from(view: View) = ViewPadding(
                left = view.paddingLeft,
                top = view.paddingTop,
                right = view.paddingRight,
                bottom = view.paddingBottom,
            )
        }
    }

    private enum class TargetCatalogAvailability {
        LOADING,
        UNAVAILABLE,
        READY,
    }

    private enum class MessageAction(val labelResource: Int) {
        COPY(R.string.chat_message_copy),
        EDIT(R.string.chat_message_edit),
        DELETE(R.string.chat_message_delete),
        REGENERATE(R.string.chat_message_regenerate),
        READ_ALOUD(R.string.chat_message_read_aloud),
        STOP_READING(R.string.chat_message_stop_reading),
    }

    /** The drawer conversation menu, in display order (D149 adds the two P7.1 exports). */
    private enum class DrawerConversationAction(val labelResource: Int) {
        COPY_ALL(R.string.chat_history_copy_all),
        EXPORT(R.string.chat_history_export),
        EXPORT_MARKDOWN(R.string.chat_export_markdown),
        SHARE_IMAGE(R.string.chat_export_image),
        DELETE(R.string.chat_history_delete_selected),
    }

    private companion object {
        const val TAG = "ThreeStoneAiChat"
        const val MENU_NEW_CONVERSATION = 1
        const val MENU_CONVERSATION_HISTORY = 3
        const val MENU_SEARCH = 4
        const val MENU_APP_SETTINGS = 6
        const val MENU_EXPORT_MARKDOWN = 7
        const val MENU_EXPORT_IMAGE = 8
        const val MILLIS_PER_SECOND = 1_000L
        const val PERSISTENCE_DELAY_MILLIS = 750L
        const val KEYBOARD_REQUEST_DELAY_MILLIS = 180L
        const val NEAR_BOTTOM_DP = 96
        const val DISABLED_ALPHA = 0.42f
        const val PLACEHOLDER_ALPHA = 0.65f
        const val REASONING_TEXT_SCALE = 0.85f
        const val COMPOSER_CONTROL_MIN_HEIGHT_DP = 46
        const val COMPOSER_CORNER_RADIUS_DP = 22
        const val COMPOSER_MIC_SIZE_DP = 36
        const val MAXIMUM_VOICE_ROUNDS_KEPT = 64
        const val COMPOSER_MIC_INSET_DP = 5
        const val COMPOSER_TEXT_END_DP = 16
        const val COMPOSER_TEXT_END_WITH_MIC_DP = 44

        /** A press while 3-Macaw Speech is still probed waits this long before it opens the sheet. */
        const val LIVE_DICTATION_PRESS_WAIT_MILLIS = 1_500L

        /** How long a resumed chat waits for the appearance of AutoJs6 before it starts what waits for it. */
        const val APPEARANCE_WAIT_MILLIS = 1_000L
        const val SEARCH_DEBOUNCE_MILLIS = 150L
        const val NO_USAGE = -1L
        const val MAXIMUM_SAVED_MESSAGES = 48
        const val MAXIMUM_SAVED_CHARACTERS = 128 * 1_024
        const val STATE_MESSAGE_IDS = "chatMessageIds"
        const val STATE_MESSAGE_ROLES = "chatMessageRoles"
        const val STATE_MESSAGE_STATUSES = "chatMessageStatuses"
        const val STATE_MESSAGE_TEXTS = "chatMessageTexts"
        const val STATE_MESSAGE_INPUT_TOKENS = "chatMessageInputTokens"
        const val STATE_MESSAGE_OUTPUT_TOKENS = "chatMessageOutputTokens"
        const val STATE_MESSAGE_DURATION_MILLIS = "chatMessageDurationMillis"
        const val STATE_MESSAGE_TARGET_IDS = "chatMessageTargetIds"
        const val STATE_MESSAGE_TARGET_PROVIDER_IDS = "chatMessageTargetProviderIds"
        const val STATE_MESSAGE_TARGET_MODEL_IDS = "chatMessageTargetModelIds"
        const val STATE_MESSAGE_TARGET_NAMES = "chatMessageTargetNames"
        const val STATE_MESSAGE_TARGET_LOCALITIES = "chatMessageTargetLocalities"
        const val STATE_NEXT_MESSAGE_ID = "chatNextMessageId"
        const val STATE_CONVERSATION_ID = "chatConversationId"
        const val STATE_CONVERSATION_CREATED_AT = "chatConversationCreatedAt"
        const val STATE_CONVERSATION_UPDATED_AT = "chatConversationUpdatedAt"
        const val STATE_CONVERSATION_TARGET_ID = "chatConversationTargetId"
        const val STATE_EFFORT_OVERRIDE = "chatEffortOverride"
        const val STATE_FAST_OVERRIDE = "chatFastOverride"
        const val STATE_CONVERSATION_TARGET_PROVIDER_ID = "chatConversationTargetProviderId"
        const val STATE_CONVERSATION_TARGET_MODEL_ID = "chatConversationTargetModelId"
        const val STATE_CONVERSATION_TARGET_NAME = "chatConversationTargetName"
        const val STATE_CONVERSATION_TARGET_LOCALITY = "chatConversationTargetLocality"
        const val STATE_COMPOSER_TEXT = "chatComposerText"
        const val STATE_SEARCH_QUERY = "chatSearchQuery"
        const val STATE_EDITING_MESSAGE_ID = "chatEditingMessageId"
        const val STATE_DRAFT_BEFORE_EDITING = "chatDraftBeforeEditing"
        const val STATE_PENDING_ATTACHMENTS = "chatPendingAttachments"
        const val MENU_ATTACH_IMAGES = 1
        const val MENU_ATTACH_FILES = 2
        const val STATE_PENDING_DRAWER_EXPORT_ID = "pendingDrawerConversationExportId"
        const val STATE_PENDING_DICTATION = "chatPendingDictation"
        const val MIME_CONVERSATIONS = "application/vnd.three-stone-ai.conversations"
        const val EXPORT_TIMESTAMP_PATTERN = "yyyyMMdd-HHmmss"

        fun newConversationId(): String = UUID.randomUUID().toString()
    }
}

/** View tags that the speech device tests look up. */
internal object ChatViewTags {
    const val COMPOSER_ATTACH = "chat-composer-attach"
    const val COMPOSER_ATTACHMENTS = "chat-composer-attachments"
    const val COMPOSER_INPUT = "chat-composer-input"
    const val COMPOSER_MIC = "chat-composer-mic"
    const val COMPOSER_SEND = "chat-composer-send"
    const val VOICE_STATUS = "chat-voice-status"
    const val VOICE_STATUS_ACTION = "chat-voice-status-action"
}

/** One voice round: listening start to result, send to first sound and to the end of reading. */
internal data class VoiceRoundTiming(
    val listenMillis: Long,
    val firstSoundMillis: Long?,
    val roundMillis: Long,
    val replyCharacters: Int,
    /** The round listened through 3-Macaw Speech's session (P6-3), not the recognizer sheet. */
    val live: Boolean = false,
)

/** A recognizer result as instrumentation sees it: kind, time from request to result, text length. */
internal data class DictationResultSummary(
    val outcome: String,
    val millis: Long,
    val characters: Int,
)
