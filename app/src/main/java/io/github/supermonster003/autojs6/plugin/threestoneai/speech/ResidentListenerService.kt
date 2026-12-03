package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import android.annotation.SuppressLint
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.VisibleForTesting
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatGenerationCoordinator
import io.github.supermonster003.autojs6.plugin.threestoneai.ThreeStoneAiApplication
import io.github.supermonster003.autojs6.plugin.threestoneai.ThreeStoneAiPlugin
import org.autojs.plugin.speech.api.ISpeechPlugin
import org.autojs.plugin.speech.api.ISpeechSession
import org.autojs.plugin.speech.api.ISpeechSessionCallback
import org.autojs.plugin.speech.api.ISpeechWakeCallback
import org.autojs.plugin.speech.api.SpeechContract
import org.autojs.plugin.speech.api.SpeechErrorCodes
import org.autojs.plugin.speech.api.SpeechOptionKeys
import org.autojs.plugin.speech.api.SpeechResultKeys
import java.io.FileDescriptor
import java.io.PrintWriter
import java.util.concurrent.Executors

/** Instrumentation only: the speech service the resident listener uses instead of binding 3-Macaw Speech. */
@VisibleForTesting
internal object ResidentTestHooks {
    @Volatile
    var plugin: ISpeechPlugin? = null

    /** Whether the phone counts as unlocked and as allowing screens from the background (P6-5), instead of asking it. */
    @Volatile
    var unlocked: Boolean? = null

    @Volatile
    var overlay: Boolean? = null

    /** Whether a screen of this app counts as having the user at the phone (D249), instead of asking the phone. */
    @Volatile
    var present: Boolean? = null

    /** The idle time after which the on-device engine is released (Q101). */
    @Volatile
    var engineIdleMillis: Long? = null

    /** How often an idle engine was released, and whether the last release left none behind (Q101). */
    @Volatile
    var engineReleases = 0

    @Volatile
    var engineReleased: Boolean? = null
}

/**
 * Resident listener (roadmap P6-4, D27, D32, D202, D210): a `specialUse` foreground service in the main process that
 * holds a background wake session of 3-Macaw Speech (contract version 3, 1.6.0 and later). 3-Macaw Speech records;
 * 3-Stone AI never does (D16). Any other dictation (the chat's own, another app's, a script's, 3-Macaw Speech's sheet
 * and assistant) takes the microphone without `SESSION_BUSY`; the session reports paused and, once that dictation ends,
 * resumed, and the notification says so meanwhile. A hit is followed by one dictation round, which [WakeConversation]
 * hands to the chat or answers here (P6-5). The component is exported for the D31 convention only: the other apps query it and never
 * start it, and the Manifest keeps it disabled until the user turns it on.
 *
 * The listening time and "only while charging" (D39): at the deadline the service turns the switch off and goes away
 * with its notification; unplugged, it keeps running without a wake session (3-Macaw Speech stops recording) and opens
 * one again when the power comes back. That open happens in the background, where Android may deny 3-Macaw Speech the
 * microphone (API 34+); it then waits for a visible screen, as after a reboot (D30), and says so.
 *
 * Ported from 3-Stove Agent 1.5.0. Recognized text is never logged (D16).
 */
class ResidentListenerService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "three-stone-ai-resident").apply { isDaemon = true }
    }
    private lateinit var store: ResidentSettingsFile
    private var connection: ServiceConnection? = null
    private var plugin: ISpeechPlugin? = null
    private var session: ISpeechSession? = null

    /** A wake session is being opened on the worker thread. */
    private var opening = false

    /** Bumped for every wake session, pause and stop, so that late events of an earlier session are dropped. */
    private var generation = 0
    private var keyword = ResidentKeywords.DEFAULT.first()
    private var deadline: Long? = null
    private var state = ResidentState.CONNECTING

    /** Pauses of the background wake session; the notification shows [ResidentYield.shown]. */
    private val pauses = ResidentYield()
    private var sessionError: String? = null
    private var stopping = false

    /** The listening time ended during a conversation. */
    private var expiring = false
    private var lastStartId = 0

    /** Between a hit and the end of its dictation round. */
    private var inRound = false

    /** Hits since the service was created, for [dump]. */
    private var wakes = 0
    private var keywords = ResidentKeywords.DEFAULT
    private lateinit var port: ServiceWakePort
    private lateinit var conversation: WakeConversation
    private val engineIdle = EngineIdlePolicy(ResidentTestHooks.engineIdleMillis ?: EngineIdlePolicy.IDLE_MILLIS)
    private val engineCheck = Runnable { checkEngine() }

    /** What the notification shows, and since when. */
    private var shown: ResidentView? = null
    private var shownAt = 0L
    private val showState = Runnable { showState() }

    /** Plugged into power; follows the power broadcasts while the service runs (D39). */
    private var plugged = true
    private var watchingPower = false

    /** The last command came from a visible screen; a power change acts from the background. */
    private var visible = false

    /** When the current wake session was opened from the background (after the power came back), else null. */
    private var openedInBackground: Long? = null
    private val death = IBinder.DeathRecipient { main.post { stop(ResidentStop.UNAVAILABLE) } }
    private val expiry = Runnable { apply() }
    private val power = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            plugged = intent.action == Intent.ACTION_POWER_CONNECTED
            visible = false
            apply()
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = ResidentListener.settings(this)
        port = ServiceWakePort(
            service = this,
            keywords = { keywords },
            endRound = ::discardRound,
            notifyState = ::conversationChanged,
        )
        conversation = WakeConversation(port, WakeInbox.continuity).also { port.conversation = it }
        WakeInbox.discardRound = ::discardRound
        WakeInbox.onChatChanged = ::checkEngine
        ChatGenerationCoordinator.get(this).onBusyChanged = ::checkEngine
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        // The system's restart after it ended the process (D247): no startForeground, no microphone, only a reminder.
        if (intent == null) {
            restarted(startId)
            return START_NOT_STICKY
        }
        // startForegroundService needs startForeground first, even when the service stops right away.
        if (!promote()) {
            stopSelf()
            return START_NOT_STICKY
        }
        // Every command but Turn off comes from a visible screen of this app.
        when (intent.action) {
            ACTION_TURN_OFF -> {
                ResidentListener.setEnabled(this, false)
                ResidentNotifications.cancelReminders(this)
                stop(null)
            }
            ACTION_STOP_TURN -> if (plugin != null) conversation.stop() else start()
            ACTION_RESTART -> {
                visible = true
                if (plugin != null) apply(reopen = true) else start()
            }
            else -> {
                visible = true
                start()
            }
        }
        // Sticky while it runs (D247): when the system ends the process, its restart posts "tap to resume". A stopped
        // service (turned off, timed out, force-stopped) is not restarted.
        return START_STICKY
    }

    /** Restarted by the system without an intent, from the background (D247): reminds, never listens (D30). */
    private fun restarted(startId: Int) {
        remindAfterRestart("")
        // A command from a visible screen that arrived meanwhile keeps the service and starts it as usual.
        stopSelfResult(startId)
    }

    private fun remindAfterRestart(how: String) {
        val enabled = ResidentListener.enabled(this)
        val action = ResidentStart.of(restarted = true, enabled, store.read(), System.currentTimeMillis())
        Log.i(TAG, "Resident listener restarted by the system after its process ended$how: $action")
        // The reminder replaces the note of the next visible screen (D247).
        ResidentListener.clearRun(this)
        when (action) {
            ResidentStart.REMIND -> ResidentNotifications.resume(this, ended = true)
            ResidentStart.TURN_OFF -> {
                ResidentListener.setEnabled(this, false)
                ResidentNotifications.cancelReminders(this)
            }
            ResidentStart.STOP, ResidentStart.COMMAND -> Unit
        }
    }

    private fun promote(): Boolean = runCatching {
        val view = view()
        val notification = ResidentNotifications.listening(this, view)
        shown = view
        shownAt = SystemClock.elapsedRealtime()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ResidentNotifications.LISTENING_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ResidentNotifications.LISTENING_ID, notification)
        }
    }.onFailure { error -> Log.w(TAG, "Resident listener refused: ${error.javaClass.simpleName}") }.isSuccess

    private fun start() {
        if (stopping) return
        // Running already: a visible screen re-applies the rules, which also reopens a session that waited for it.
        if (connection != null || plugin != null) {
            apply()
            return
        }
        if (!ResidentListener.enabled(this)) {
            stop(null)
            return
        }
        if (store.read().expired(System.currentTimeMillis())) {
            expire()
            return
        }
        ResidentListener.others(this).firstOrNull()?.let { other ->
            stop(ResidentStop.CONFLICT, other.label)
            return
        }
        ResidentNotifications.cancelReminders(this)
        // When the system ends this process and does not restart the service, the next visible screen says so (D247).
        ResidentListener.markRun(this)
        watchPower()
        ResidentTestHooks.plugin?.let { fake ->
            connected(fake)
            return
        }
        val binding = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                val bound = service?.let(ISpeechPlugin.Stub::asInterface) ?: return stop(ResidentStop.UNAVAILABLE)
                connected(bound)
            }

            override fun onServiceDisconnected(name: ComponentName?) = stop(ResidentStop.UNAVAILABLE)
            override fun onBindingDied(name: ComponentName?) = stop(ResidentStop.UNAVAILABLE)
            override fun onNullBinding(name: ComponentName?) = stop(ResidentStop.UNAVAILABLE)
        }
        connection = binding
        // Bound like the chat (D219): the flags only add the microphone capability while a screen of this app is visible.
        val bound = runCatching { bindService(MacawSpeech.intent(), binding, MacawSpeech.bindFlags()) }.getOrDefault(false)
        if (!bound) stop(ResidentStop.UNAVAILABLE)
    }

    private fun connected(bound: ISpeechPlugin) {
        if (stopping) return
        runCatching { bound.asBinder().linkToDeath(death, 0) }
        plugin = bound
        apply()
    }

    /** Power broadcasts are implicit: only a registered receiver hears them, so they are watched while the service runs. */
    @SuppressLint("UnspecifiedRegisterReceiverFlag") // Before API 33 there is no flag; only the system sends these actions.
    private fun watchPower() {
        if (watchingPower) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        watchingPower = runCatching {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(power, filter, RECEIVER_NOT_EXPORTED)
            else registerReceiver(power, filter)
        }.isSuccess
        plugged = ResidentPower.plugged(this)
    }

    /**
     * Applies the listening time and the power rule (D39) to the bound service: at the deadline the switch turns off,
     * unplugged the wake session pauses, otherwise a session opens unless one runs. [reopen] reopens a running session
     * with new keywords. A session that the background could not give a microphone waits for a visible screen.
     */
    private fun apply(reopen: Boolean = false) {
        if (stopping || plugin == null) return
        val settings = store.read()
        val now = System.currentTimeMillis()
        deadline = settings.deadline
        main.removeCallbacks(expiry)
        // Wall clock: a timer that slept with the phone fires late, and the next power change or visible screen checks again.
        settings.deadline?.let { main.postDelayed(expiry, (it - now).coerceAtLeast(0)) }
        when (ResidentGate.of(settings, now, plugged)) {
            // A conversation in progress is not cut off; the rules apply again when it ends.
            ResidentGate.EXPIRED -> if (conversing()) expiring = true else expire()
            ResidentGate.PAUSED -> pause()
            ResidentGate.LISTEN -> {
                val idle = session == null && !opening && (state != ResidentState.BLOCKED || visible)
                if (reopen || idle) open(settings) else notifyState()
            }
        }
    }

    /** Unplugged with "only while charging": no wake session, so 3-Macaw Speech stops recording; the service waits for the power. */
    private fun pause() {
        if (state == ResidentState.PAUSED && session == null && !opening) return
        dropSession()
        state = ResidentState.PAUSED
        notifyState()
    }

    /** A wake session opened from the background got no microphone: wait for a visible screen (D30, D39). */
    private fun block() {
        Log.i(TAG, "Wake session without a microphone in the background; waiting for a visible screen")
        dropSession()
        state = ResidentState.BLOCKED
        notifyState()
    }

    private fun dropSession() {
        generation++
        opening = false
        pauses.reset()
        runCatching { session?.cancel() }
        session = null
        endRound(null)
    }

    /** A round or a conversation without a screen is in progress. */
    private fun conversing() = inRound || conversation.phase != VoicePhase.IDLE

    /** Ends the dictation round after a hit without its text; keyword spotting continues. */
    private fun discardRound() {
        if (!inRound) return
        val current = session ?: return
        worker.execute { runCatching { current.finishRound(true) } }
    }

    private fun conversationChanged() {
        notifyState()
        checkEngine()
        if (expiring && !stopping && !conversing()) {
            expiring = false
            main.post { apply() }
        }
    }

    /**
     * The engine of an on-device model is given back after five minutes without a visible chat, a reply or a summary
     * (Q101); the next turn loads it again.
     */
    private fun checkEngine() {
        main.removeCallbacks(engineCheck)
        if (stopping) return
        val now = SystemClock.elapsedRealtime()
        val busy = ChatGenerationCoordinator.get(this).isBusy || conversation.phase != VoicePhase.IDLE
        engineIdle.update(chatVisible = WakeInbox.chat != null, busy = busy, now = now)
        val due = engineIdle.dueIn(now) ?: return
        if (due > 0L) {
            main.postDelayed(engineCheck, due)
            return
        }
        engineIdle.released()
        // The speech engine is not needed either until the next reply.
        conversation.idle()
        val application = application as ThreeStoneAiApplication
        Thread({
            val released = application.releaseIdleLocalEngine(ChatGenerationCoordinator.REASON_RESIDENT_IDLE)
            Log.i(TAG, "Idle on-device engine released: $released")
            ResidentTestHooks.engineReleased = released
            ResidentTestHooks.engineReleases++
        }, "three-stone-ai-resident-engine").apply { isDaemon = true }.start()
    }

    /** The listening time is over (D39): the switch turns off and the ongoing notification goes; nothing reminds. */
    private fun expire() {
        Log.i(TAG, "Resident listener turned off: the listening time is over")
        ResidentListener.setEnabled(this, false)
        ResidentNotifications.cancelReminders(this)
        stop(null)
    }

    /** Opens (or reopens, after a settings change) the wake session with the stored keywords. */
    private fun open(settings: ResidentSettings) {
        val bound = plugin ?: return
        dropSession()
        val current = generation
        opening = true
        openedInBackground = if (visible) null else SystemClock.elapsedRealtime()
        keyword = settings.keywords.first()
        keywords = settings.keywords
        sessionError = null
        state = ResidentState.CONNECTING
        notifyState()
        worker.execute {
            val result = runCatching {
                val availability = MacawSpeechAvailabilityPolicy.resolve(MacawSpeech.read(bound))
                check(availability.resident != ResidentAvailability.MACAW_OUTDATED) {
                    SpeechErrorCodes.encode(SpeechErrorCodes.FEATURE_UNAVAILABLE)
                }
                bound.openWakeSession(request(settings), WakeEvents(current), RoundEvents(current))
            }
            main.post {
                val opened = result.getOrNull()
                if (current != generation || stopping) {
                    runCatching { opened?.cancel() }
                    return@post
                }
                opening = false
                if (opened != null) {
                    session = opened
                    ResidentMonitor.refused(null)
                } else {
                    refused(result.exceptionOrNull(), settings)
                }
            }
        }
    }

    private fun refused(error: Throwable?, settings: ResidentSettings) {
        val code = error?.let(ResidentStop::code)
        Log.w(TAG, "Wake session refused: ${code ?: "unknown"}")
        val reason = ResidentStop.of(code)
        val word = if (reason == ResidentStop.KEYWORDS) ResidentStop.unspellable(error?.message, settings.keywords) else null
        ResidentMonitor.refused(word)
        stop(reason, word)
    }

    private fun request(settings: ResidentSettings): Bundle = bundle(ResidentRequest.session).apply {
        putParcelableArrayList(
            SpeechOptionKeys.KEYWORDS,
            settings.keywords.mapTo(ArrayList()) { bundle(ResidentRequest.keyword(it, settings.sensitivity)) },
        )
        putBundle(SpeechOptionKeys.THEN_LISTEN, bundle(ResidentRequest.thenListen))
    }

    private fun bundle(values: Map<String, Any>) = Bundle().apply {
        values.forEach { (key, value) ->
            when (value) {
                is Int -> putInt(key, value)
                is Long -> putLong(key, value)
                is Float -> putFloat(key, value)
                is Boolean -> putBoolean(key, value)
                is String -> putString(key, value)
            }
        }
    }

    private fun notifyState() {
        if (stopping) return
        val view = view()
        ResidentMonitor.publish(view.state, view.note)
        main.removeCallbacks(showState)
        val wait = shownAt + NOTIFY_INTERVAL_MILLIS - SystemClock.elapsedRealtime()
        if (wait > 0L) main.postDelayed(showState, wait) else showState()
    }

    /** Android drops the updates of a notification beyond five in a second, so the last state must not be one of them. */
    private fun showState() {
        if (stopping) return
        val view = view()
        if (view == shown) return
        shown = view
        shownAt = SystemClock.elapsedRealtime()
        ResidentNotifications.updateListening(this, view)
    }

    private fun view() = ResidentView(
        state = ResidentView.state(pauses.shown(state), conversation.phase),
        keyword = keyword,
        deadline = deadline,
        note = conversation.note,
        conversationId = conversation.conversationId,
    )

    /**
     * `dumpsys activity service`: states and counts for a check without instrumentation, where some phones' logs drop
     * lines; nothing that was said or answered (D16).
     */
    override fun dump(fd: FileDescriptor?, writer: PrintWriter, args: Array<out String>?) {
        writer.println(
            "resident state=${ResidentMonitor.state} note=${ResidentMonitor.note} wakes=$wakes " +
                "route=${port.lastRoute} session=${session != null} engineReleases=${ResidentTestHooks.engineReleases}",
        )
    }

    private fun rounds(): ResidentRoundListener = ResidentRounds.listener ?: conversation

    private fun endRound(text: String?) {
        if (!inRound) return
        inRound = false
        rounds().onRound(text)
    }

    private fun stop(reason: ResidentStop?, detail: String? = null) {
        if (stopping) return
        stopping = true
        expiring = false
        main.removeCallbacks(expiry)
        main.removeCallbacks(engineCheck)
        main.removeCallbacks(showState)
        if (watchingPower) {
            runCatching { unregisterReceiver(power) }
            watchingPower = false
        }
        reason?.let { Log.i(TAG, "Resident listener stopped: $it") }
        conversation.close()
        dropSession()
        plugin?.asBinder()?.let { binder -> runCatching { binder.unlinkToDeath(death, 0) } }
        plugin = null
        connection?.let { runCatching { unbindService(it) } }
        connection = null
        if (reason != null) ResidentNotifications.stopped(this, reason, detail)
        ResidentListener.clearRun(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        ResidentNotifications.cancelListening(this)
        ResidentMonitor.publish(null, null)
        // With another start on its way the service stays and begins again when it arrives: bringing it down before its
        // startForeground would crash the process, and the chat with it.
        if (!stopSelfResult(lastStartId)) {
            state = ResidentState.CONNECTING
            stopping = false
        }
    }

    override fun onDestroy() {
        // Created but never started: the system's restart was stopped before its start arrived. The restarted process
        // begins with an idle uid, which Android 8+ may stop at once ("Stopping service due to app idle", XQ-DQ72): the
        // reminder is decided here instead (D247).
        if (lastStartId == 0) remindAfterRestart(" (stopped before its start)")
        stop(null)
        stopping = true
        ResidentNotifications.cancelListening(this)
        WakeInbox.discardRound = null
        WakeInbox.onChatChanged = null
        ChatGenerationCoordinator.get(this).onBusyChanged = null
        worker.shutdown()
        super.onDestroy()
    }

    /** Wake events: hits only; the dictation round after each hit reports on [RoundEvents]. */
    private inner class WakeEvents(private val current: Int) : ISpeechWakeCallback.Stub() {
        override fun onReady(info: Bundle?) = post {
            state = ResidentState.WAITING
            notifyState()
        }

        override fun onWake(hit: Bundle?) {
            val word = hit?.getString(SpeechResultKeys.KEYWORD)
            post {
                Log.i(TAG, "Wake word heard")
                wakes++
                state = ResidentState.LISTENING
                inRound = true
                rounds().onWake(word)
                notifyState()
            }
        }

        override fun onWarning(warning: Bundle?) {
            val code = warning?.getString(SpeechContract.KEY_ERROR_CODE)
            Log.i(TAG, "Wake warning: $code")
            // Refused microphone service or silenced recording. Right after an open from the background it means Android
            // gave 3-Macaw Speech no microphone there, and the session would never hear anything. Later, or after an open
            // from a visible screen, it is kept: another app may hold the microphone for a while (a call).
            if (code == SpeechErrorCodes.PERMISSION_DENIED) post {
                val since = openedInBackground
                if (since != null && SystemClock.elapsedRealtime() - since < BACKGROUND_CHECK_MILLIS) block()
            }
        }

        override fun onError(error: Bundle?) {
            val code = error?.getString(SpeechContract.KEY_ERROR_CODE)
            post { sessionError = code }
        }

        override fun onEnd(end: Bundle?) = post { stop(ResidentStop.of(sessionError)) }

        /** Another dictation took the microphone; the session spots nothing until it resumes. */
        override fun onPaused(info: Bundle?) {
            val reason = info?.getString(SpeechResultKeys.REASON)
            post {
                Log.i(TAG, "Wake session paused for ${reason ?: "another session"}")
                pauses.paused()
                notifyState()
            }
        }

        override fun onResumed(info: Bundle?) {
            val reason = info?.getString(SpeechResultKeys.REASON)
            post {
                Log.i(TAG, "Wake session resumed after ${reason ?: "another session"}")
                pauses.resumed()
                notifyState()
            }
        }

        private fun post(block: () -> Unit) {
            main.post { if (current == generation && !stopping) block() }
        }
    }

    /** The dictation round after a hit. */
    private inner class RoundEvents(private val current: Int) : ISpeechSessionCallback.Stub() {
        /** Finals of the current round; main thread only. */
        private var finals = ""

        override fun onReady(info: Bundle?) = post { finals = "" }

        override fun onPartial(result: Bundle?) {
            val text = result?.getString(SpeechResultKeys.TEXT)
            post { rounds().onPartial(ResidentRound.join(finals, text)) }
        }

        override fun onFinal(result: Bundle?) {
            val text = result?.getString(SpeechResultKeys.TEXT)
            post { finals = ResidentRound.join(finals, text) }
        }

        override fun onEndpoint() = Unit
        override fun onVoiceActivity(activity: Bundle?) = Unit
        override fun onWarning(warning: Bundle?) = Unit

        // The round's end follows an error; a failed round has no text.
        override fun onError(error: Bundle?) = Unit

        override fun onEnd(end: Bundle?) {
            val reason = end?.getString(SpeechResultKeys.REASON)
            val text = end?.getString(SpeechResultKeys.TEXT)
            post {
                val said = ResidentRound.text(reason, text, finals)
                finals = ""
                Log.i(TAG, "Round ended: ${reason ?: "unknown"}, ${if (said == null) "without" else "with"} text")
                state = ResidentState.WAITING
                endRound(said)
                notifyState()
            }
        }

        private fun post(block: () -> Unit) {
            main.post { if (current == generation && !stopping) block() }
        }
    }

    companion object {
        private const val TAG = "StoneResidentListener"

        private const val NOTIFY_INTERVAL_MILLIS = 250L

        /** 3-Macaw Speech reports a refused or silenced microphone within a few seconds of recording (one second of zeros). */
        private const val BACKGROUND_CHECK_MILLIS = 15_000L
        const val ACTION_TURN_OFF = ThreeStoneAiPlugin.PACKAGE_NAME + ".RESIDENT_TURN_OFF"
        const val ACTION_RESTART = ThreeStoneAiPlugin.PACKAGE_NAME + ".RESIDENT_RESTART"

        /** "Stop" in the notification: ends the round or the reply in progress; the listener goes on (D213). */
        const val ACTION_STOP_TURN = ThreeStoneAiPlugin.PACKAGE_NAME + ".RESIDENT_STOP_TURN"
    }
}
