package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Notification
import android.app.NotificationManager
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.media.AudioManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.speech.RecognizerIntent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.supermonster003.autojs6.plugin.threestoneai.AppConfiguration
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatActivity
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatGenerationCoordinator
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatMessage
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatMessageStatus
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatUiSettingsStore
import io.github.supermonster003.autojs6.plugin.threestoneai.ConversationHistoryStore
import io.github.supermonster003.autojs6.plugin.threestoneai.ConversationTargetSnapshot
import io.github.supermonster003.autojs6.plugin.threestoneai.R
import io.github.supermonster003.autojs6.plugin.threestoneai.SpeechSettingsActivity
import io.github.supermonster003.autojs6.plugin.threestoneai.StoredConversation
import io.github.supermonster003.autojs6.plugin.threestoneai.ThreeStoneAiApplication
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTargetLocality
import io.github.supermonster003.autojs6.plugin.threestoneai.voice.VoiceCommandActivity
import io.github.supermonster003.autojs6.plugin.threestoneai.voice.VoiceCommandPolicy
import org.autojs.plugin.speech.api.ISpeechPlugin
import org.autojs.plugin.speech.api.ISpeechSession
import org.autojs.plugin.speech.api.ISpeechSessionCallback
import org.autojs.plugin.speech.api.ISpeechWakeCallback
import org.autojs.plugin.speech.api.SpeechContract
import org.autojs.plugin.speech.api.SpeechResultKeys
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * P6-5 with the real 3-Macaw Speech and the phone's own speaker and microphone, driven by `.python/device_resident_check.py`;
 * each case runs only when its argument asks for it. The target is the scripted one (no request leaves the phone), except
 * in [theFirstAnswerAfterTheEngineWasReleased], which needs a model on the phone and makes no sound. The pushed wake words
 * (`--words`) and the first sentence of `en.wav` are played; receipts hold counts and times, never text.
 * [aRemoteAnswerTimeline] asks an online service (one request) and makes no sound.
 */
class ResidentConversationRealDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val application = context.applicationContext as ThreeStoneAiApplication
    private val arguments = InstrumentationRegistry.getArguments()
    private val case = arguments.getString("residentCase")
    private val count = arguments.getString("count")?.toIntOrNull()
    private val store = ResidentListener.settings(context)
    private val history = ConversationHistoryStore(context)
    private val audio = context.getSystemService(AudioManager::class.java)
    private lateinit var environment: ChatTestEnvironment
    private lateinit var speaker: VoiceRoundSpeaker
    private lateinit var words: List<File>
    private lateinit var sentence: File
    private var existing = emptySet<String>()
    private var saved: ResidentSettings? = null
    private var connection: ServiceConnection? = null
    private var tapped: TappedMacaw? = null
    private var savedVolume: Int? = null
    private var nextWord = 0
    private var unplugged = false
    private var takeoverSince = 0L
    private var chatScenario: ActivityScenario<ChatActivity>? = null
    private val chatFinals = CopyOnWriteArrayList<String>()

    private val backend get() = environment.backend
    private val macaw get() = tapped!!

    @After
    fun restore() {
        if (!::environment.isInitialized) return
        if (unplugged) environment.shell("dumpsys battery reset")
        backend.release()
        instrumentation.runOnMainSync { ResidentListener.turnOff(context) }
        SystemClock.sleep(500L)
        instrumentation.runOnMainSync {
            chats().forEach(ChatActivity::finish)
            if (::speaker.isInitialized) speaker.close()
        }
        chatScenario?.close()
        ResidentTestHooks.plugin = null
        ResidentTestHooks.overlay = null
        ResidentTestHooks.engineIdleMillis = null
        FakeSpeechEngine.uninstall()
        connection?.let(context::unbindService)
        savedVolume?.let(::setVolume)
        environment.close()
        instrumentation.runOnMainSync { WakeInbox.continuity.forget() }
        saved?.let(store::write)
    }

    /** Wake word, sentence, answer, five times without a screen: with `screen=off` behind the lock screen. */
    @Test
    fun roundsWithoutAScreen() = listening("background") {
        val off = arguments.getString("screen") == "off"
        if (off) {
            environment.shell("input keyevent KEYCODE_SLEEP")
            waitFor("the screen is off") { !context.getSystemService(PowerManager::class.java).isInteractive }
        } else {
            ResidentTestHooks.overlay = false
        }
        SystemClock.sleep(1_500L)
        backend.reply = REPLY
        val values = linkedMapOf<String, Any?>("screen" to if (off) "off" else "on", "engine" to engine())
        var answered = 0
        val rounds = count ?: 5
        repeat(rounds) { round ->
            val timing = round(round) { ResidentMonitor.state == ResidentState.SPEAKING }
            values["round${round + 1}"] = timing
            waitFor("the answer is read", 40_000L) { ResidentMonitor.state == ResidentState.WAITING }
            if (backend.prompts.size == round + 1) answered++
            SystemClock.sleep(1_200L)
        }
        values["answered"] = "$answered/$rounds"
        val conversations = created()
        values["conversations"] = conversations.size
        values["messages"] = conversations.sumOf { it.messages.size }
        values["complete"] = conversations.flatMap(StoredConversation::messages).count { it.status == ChatMessageStatus.COMPLETE }
        values["chatOpened"] = chats().isNotEmpty()
        report("resident-background-${if (off) "off" else "on"}", values)
        if (off) environment.shell("input keyevent KEYCODE_WAKEUP")
        assertEquals("Every sentence was answered", rounds, answered)
        assertEquals("They continue one conversation", 1, conversations.size)
        assertEquals(rounds * 2, conversations.single().messages.size)
        assertTrue(conversations.single().messages.all { it.status == ChatMessageStatus.COMPLETE })
        assertTrue("No screen opened", chats().isEmpty())
    }

    /** The wake word opens the chat over the launcher; five sentences in its voice conversation, then silence. */
    @Test
    fun roundsInTheChat() = listening("chat") {
        // Instrumentation may open a screen from the background; `open` checks that with the app's own permission.
        ResidentTestHooks.overlay = true
        environment.shell("input keyevent KEYCODE_HOME")
        SystemClock.sleep(1_500L)
        backend.reply = REPLY
        val rounds = count ?: 5
        val values = linkedMapOf<String, Any?>("engine" to engine())
        val attempts = hit()
        val heardAt = SystemClock.elapsedRealtime()
        waitFor("the chat opens", 15_000L) { chats().isNotEmpty() }
        values["attempts"] = attempts
        values["openMillis"] = SystemClock.elapsedRealtime() - heardAt
        val chat = chats().single()
        val asked = CopyOnWriteArrayList<Long>()
        onMain {
            chat.liveDictationObserverForTest = object : LiveDictationListener {
                override fun onReady() {
                    if (asked.size < rounds) asked += speaker.play(sentence)
                }

                override fun onPartial(text: String) = Unit
                override fun onFinal(text: String) = Unit
                override fun onEnd(end: LiveDictationEnd) = Unit
            }
        }
        SystemClock.sleep(300L)
        asked += onMain { speaker.play(sentence) }
        val answered = waitedFor(rounds * 60_000L) { onMain { chat.currentVoicePhase == VoicePhase.IDLE } }
        values["rounds"] = onMain { chat.voiceRounds.size }
        values["prompts"] = backend.prompts.size
        values["exit"] = onMain { chat.lastVoiceExit }
        values["sheetFallbacks"] = onMain { chat.voiceSheetFallbackCount }
        values["conversations"] = created().size
        report("resident-chat", values)
        assertTrue("The conversation ends by itself", answered)
        assertTrue("$rounds sentences were sent", backend.prompts.size >= rounds)
        assertEquals(1, created().size)
    }

    /** Wake words while the answer is waited for and while it is read, until `count` interruptions of each. */
    @Test
    fun wakeWordsInterrupt() = listening("interrupt") {
        val wanted = count ?: 3
        ResidentTestHooks.overlay = false
        val values = linkedMapOf<String, Any?>("engine" to engine())
        values["readVolume"] = volume(arguments.getString("readVolume")?.toIntOrNull())

        backend.reply = LONG_REPLY
        for (speaking in listOf(false, true)) {
            var interrupted = 0
            var played = 0
            while (interrupted < wanted && played < wanted * 4) {
                macaw.hits.clear()
                backend.pauseBeforeReply = !speaking
                macaw.inject("question")
                val state = if (speaking) ResidentState.SPEAKING else ResidentState.THINKING
                waitFor("the answer is $state", 20_000L) { ResidentMonitor.state == state }
                SystemClock.sleep(if (speaking) 1_500L else 300L)
                played++
                val before = created().sumOf { it.messages.size }
                play(words[nextWord++ % words.size])
                if (waitedFor(HIT_WAIT_MILLIS) { macaw.hits.isNotEmpty() }) {
                    waitFor("the hit interrupts") { ResidentMonitor.state == ResidentState.LISTENING }
                    waitFor("the reading stops") { !audioPlaying() }
                    interrupted++
                    if (!speaking) assertEquals(ChatMessageStatus.STOPPED, last()?.status)
                    assertEquals(before, created().sumOf { it.messages.size })
                    onMain { WakeInbox.discardRound?.invoke() }
                } else {
                    backend.continueReply()
                    context.startService(
                        Intent(context, ResidentListenerService::class.java)
                            .setAction(ResidentListenerService.ACTION_STOP_TURN),
                    )
                }
                waitFor("the listener waits", 15_000L) { ResidentMonitor.state == ResidentState.WAITING }
                SystemClock.sleep(1_800L)
            }
            values[if (speaking) "whileReading" else "whileThinking"] = "$interrupted of $played plays"
        }
        report("resident-interrupt", values)
    }

    /** Answers without a wake word, read at `readVolume` percent: how many of them interrupt themselves (D212). */
    @Test
    fun answersDoNotInterruptThemselves() = listening("echo") {
        ResidentTestHooks.overlay = false
        val values = linkedMapOf<String, Any?>("engine" to engine())
        values["readVolume"] = volume(arguments.getString("readVolume")?.toIntOrNull() ?: 70)
        var interrupted = 0
        var readMillis = 0L
        val total = count ?: PLAIN.size
        repeat(total) { index ->
            macaw.hits.clear()
            backend.reply = listOf(PLAIN[index % PLAIN.size])
            macaw.inject("question")
            waitFor("the answer is read", 30_000L) { ResidentMonitor.state == ResidentState.SPEAKING }
            val started = SystemClock.elapsedRealtime()
            waitFor("the answer ends", 60_000L) { ResidentMonitor.state != ResidentState.SPEAKING || macaw.hits.isNotEmpty() }
            readMillis += SystemClock.elapsedRealtime() - started
            // The hit comes a moment after the word.
            waitedFor(1_200L) { macaw.hits.isNotEmpty() }
            if (macaw.hits.isNotEmpty()) {
                interrupted++
                values["interrupted${interrupted}"] = "reply ${index + 1}"
                onMain { WakeInbox.discardRound?.invoke() }
            }
            waitFor("the listener waits", 40_000L) { ResidentMonitor.state == ResidentState.WAITING }
        }
        values["falseInterruptions"] = "$interrupted/$total"
        values["meanReadMillis"] = readMillis / total
        report("resident-echo", values)
    }

    /** Answers that say a wake word: the listener may hear it, but the reading goes on to its end (D212). */
    @Test
    fun answersWithTheWakeWordAreNotInterrupted() = listening("ignored") {
        ResidentTestHooks.overlay = false
        val values = linkedMapOf<String, Any?>("engine" to engine())
        values["readVolume"] = volume(arguments.getString("readVolume")?.toIntOrNull() ?: 70)
        var heard = 0
        var interrupted = 0
        val total = count ?: 10
        repeat(total) { index ->
            macaw.hits.clear()
            val completed = backend.completions
            val finishes = macaw.finishes.size
            backend.reply = listOf(WITH_WORD[index % WITH_WORD.size])
            macaw.inject("question")
            waitFor("the answer is read", 30_000L) { ResidentMonitor.state == ResidentState.SPEAKING }
            waitFor("the reading ends", 60_000L) { ResidentMonitor.state != ResidentState.SPEAKING }
            SystemClock.sleep(1_500L)
            heard += if (macaw.hits.isEmpty()) 0 else 1
            // A hit that is taken starts a round that is not dropped; one that is ignored ends its round at once.
            if (macaw.hits.size > macaw.finishes.size - finishes) {
                interrupted++
                onMain { WakeInbox.discardRound?.invoke() }
            }
            assertEquals(completed + 1, backend.completions)
            waitFor("the listener waits", 40_000L) { ResidentMonitor.state == ResidentState.WAITING }
        }
        values["heard"] = "$heard/$total"
        values["interruptions"] = "$interrupted/$total"
        report("resident-ignored", values)
    }

    /**
     * The screen is off for `minutes`, then words are played until one is heard. The script's own `idle` does this without
     * instrumentation, but with the targets of the phone: a hit while somebody talks would send what was said.
     */
    @Test
    fun aWordAfterTheScreenWasOff() = listening("rest", warmUp = false) {
        ResidentTestHooks.overlay = false
        val minutes = arguments.getString("minutes")?.toDoubleOrNull() ?: 30.0
        backend.reply = REPLY
        unplugged = true
        environment.shell("dumpsys battery unplug")
        environment.shell("input keyevent KEYCODE_SLEEP")
        waitFor("the screen is off") { !context.getSystemService(PowerManager::class.java).isInteractive }
        val begin = SystemClock.elapsedRealtime()
        var alive = true
        while (alive && SystemClock.elapsedRealtime() - begin < minutes * 60_000) {
            SystemClock.sleep(5_000L)
            alive = ResidentMonitor.state != null
        }
        val values = linkedMapOf<String, Any?>("seconds" to (SystemClock.elapsedRealtime() - begin) / 1_000L, "alive" to alive)
        values["wakesDuring"] = macaw.hits.map { (it - begin) / 1_000L }.joinToString(",").ifEmpty { "none" }
        val dozing = environment.shell("dumpsys deviceidle get light").trim() + "/" + environment.shell("dumpsys deviceidle get deep").trim()
        values["doze"] = dozing
        waitFor("the listener waits", 60_000L) { ResidentMonitor.state == ResidentState.WAITING }
        values["heardAfterwards"] = runCatching { "play ${hit()}" }.getOrElse { "no" }
        values["screenOff"] = !context.getSystemService(PowerManager::class.java).isInteractive
        report("resident-rest", values)
        assertTrue("The listener lives", alive)
        assertTrue("A word is heard", values["heardAfterwards"] != "no")
    }

    /** Q101: the time from the sentence to the first sound with the engine in memory and after it was released. No sound. */
    @Test
    fun theFirstAnswerAfterTheEngineWasReleased() {
        assumeTrue("not asked for", case == "engine")
        existing = history.loadAll().map(StoredConversation::id).toSet()
        saved = store.read()
        environment = ChatTestEnvironment(
            scripted = false,
            macaw = MacawSpeechAvailability(MacawSpeechStatus.AVAILABLE, contractVersion = 3, resident = ResidentAvailability.READY),
        )
        val wanted = arguments.getString("targetModel")
        val target = application.aiBackend.catalog().targets.firstOrNull { target ->
            target.locality == AiTargetLocality.LOCAL && target.configured && target.available &&
                target.capabilities.streaming && (wanted == null || target.modelId == wanted)
        }
        assumeTrue("No ready model on this device", target != null)
        val settings = ChatUiSettingsStore(context)
        settings.save(settings.load().copy(maximumOutputTokens = 48, maximumOutputTokensDraft = 48))
        SpeechDeviceProbe.stateOverride = SpeechDeviceState(
            macawRecognizer = false,
            anyRecognizer = true,
            macawTtsEngine = false,
            anyTtsEngine = true,
        )
        FakeSpeechEngine.install()
        val fake = FakeResidentPlugin()
        ResidentTestHooks.plugin = fake
        ResidentTestHooks.overlay = false
        ResidentTestHooks.engineIdleMillis = 4_000L
        onMain {
            WakeInbox.continuity.forget()
            WakeInbox.selected = ConversationTargetSnapshot.from(target!!)
        }
        turnOn()
        val warm = ArrayList<Long>()
        val reloaded = ArrayList<Long>()
        fun answer(): Long {
            onMain { WakeInbox.continuity.forget() }
            val started = SystemClock.elapsedRealtime()
            fake.last.hit()
            fake.last.end("Say one short sentence about spring.")
            waitFor("the answer is read", 180_000L) { ResidentMonitor.state == ResidentState.SPEAKING }
            val took = SystemClock.elapsedRealtime() - started
            waitFor("the answer ends", 180_000L) { ResidentMonitor.state == ResidentState.WAITING }
            return took
        }
        fun released() {
            val before = ResidentTestHooks.engineReleases
            waitFor("the idle engine is released", 60_000L) { ResidentTestHooks.engineReleases > before }
            assertEquals(true, ResidentTestHooks.engineReleased)
        }
        val cold = answer()
        repeat(count ?: 3) {
            warm += answer()
            released()
            reloaded += answer()
        }
        report(
            "resident-engine",
            mapOf(
                "modelId" to target!!.modelId,
                "firstMillis" to cold,
                "warmMillis" to warm.joinToString(","),
                "reloadedMillis" to reloaded.joinToString(","),
                "medianExtraMillis" to reloaded.sorted()[reloaded.size / 2] - warm.sorted()[warm.size / 2],
            ),
        )
    }

    /**
     * 3-stone-voice-2d C: the timeline of one background wake conversation with an online service (`targetModel`), its
     * answer read by a silent fake engine: when each piece of the reply arrived (characters so far, never the text), when
     * each sentence was handed to the engine, how long the phone was suspended meanwhile, the longest pause of this
     * test's own polling, and the power state (interactive, Doze, standby bucket, Data Saver). With `screen=off` the
     * phone is unplugged (reset afterwards) and its screen turned off first. Sends one request to the service.
     */
    @Test
    fun aRemoteAnswerTimeline() {
        assumeTrue("not asked for", case == "timeline")
        existing = history.loadAll().map(StoredConversation::id).toSet()
        saved = store.read()
        environment = ChatTestEnvironment(
            scripted = false,
            macaw = MacawSpeechAvailability(MacawSpeechStatus.AVAILABLE, contractVersion = 3, resident = ResidentAvailability.READY),
        )
        val wanted = arguments.getString("targetModel")
        val target = application.aiBackend.catalog().targets.firstOrNull { target ->
            target.locality == AiTargetLocality.REMOTE && target.configured && target.available &&
                target.capabilities.streaming && (wanted == null || target.modelId == wanted)
        }
        assumeTrue("No ready online service", target != null)
        SpeechDeviceProbe.stateOverride = SpeechDeviceState(
            macawRecognizer = false,
            anyRecognizer = true,
            macawTtsEngine = false,
            anyTtsEngine = true,
        )
        FakeSpeechEngine.install()
        val fake = FakeResidentPlugin()
        ResidentTestHooks.plugin = fake
        ResidentTestHooks.overlay = false
        onMain {
            WakeInbox.continuity.forget()
            WakeInbox.selected = ConversationTargetSnapshot.from(target!!)
        }
        turnOn()
        val power = context.getSystemService(PowerManager::class.java)
        val off = arguments.getString("screen") == "off"
        val offSeconds = arguments.getString("offSeconds")?.toLongOrNull() ?: 3L
        if (off) {
            environment.shell("dumpsys battery unplug")
            unplugged = true
            environment.shell("input keyevent KEYCODE_SLEEP")
            waitFor("the screen is off") { !power.isInteractive }
            SystemClock.sleep(offSeconds * 1_000L)
        }
        val values = linkedMapOf<String, Any?>(
            "screen" to if (off) "off" else "on",
            "offSeconds" to if (off) offSeconds else null,
            "modelId" to target!!.modelId,
            "standbyBucket" to standbyBucket(),
            "dataSaver" to context.getSystemService(ConnectivityManager::class.java).restrictBackgroundStatus,
        )
        val coordinator = ChatGenerationCoordinator.get(context)
        val asleepBefore = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()
        val sent = SystemClock.elapsedRealtime()
        fake.last.hit()
        fake.last.end(TIMELINE_PROMPT)
        var conversation: String? = null
        var seen = false
        var length = 0
        var lastTick = sent
        var longestTick = 0L
        var lastPiece = sent
        var longestPiece = 0L
        var longestPieceAt = 0L
        var dozed = false
        var interactive = false
        val pieces = ArrayList<String>()
        val deadline = sent + TIMELINE_MILLIS
        while (SystemClock.elapsedRealtime() < deadline) {
            val now = SystemClock.elapsedRealtime()
            longestTick = maxOf(longestTick, now - lastTick)
            lastTick = now
            dozed = dozed || power.isDeviceIdleMode
            interactive = interactive || power.isInteractive
            if (conversation == null) conversation = created().firstOrNull()?.id
            val active = conversation?.let { id -> onMain { coordinator.activeFor(id) } }
            if (active != null) {
                seen = true
                if (active.text.length != length) {
                    if (now - lastPiece > longestPiece) {
                        longestPiece = now - lastPiece
                        longestPieceAt = now - sent
                    }
                    lastPiece = now
                    length = active.text.length
                    pieces += "${now - sent}:$length"
                }
            } else if (seen && ResidentMonitor.state == ResidentState.WAITING) {
                break
            }
            SystemClock.sleep(100L)
        }
        val finished = SystemClock.elapsedRealtime() - sent
        val asleep = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis() - asleepBefore
        val reply = created().firstOrNull()?.messages?.lastOrNull()
        val spoken = FakeSpeechEngine.engines.lastOrNull()?.spoken?.toList().orEmpty()
        values += mapOf(
            "finishedMillis" to finished,
            "status" to reply?.status?.name,
            "characters" to reply?.text?.length,
            "outputTokens" to reply?.usage?.outputTokens,
            "serviceMillis" to reply?.usage?.durationMillis,
            "firstPieceMillis" to pieces.firstOrNull()?.substringBefore(':'),
            "pieces" to pieces.size,
            "longestPieceGapMillis" to longestPiece,
            "longestPieceGapEndedAt" to longestPieceAt,
            "timeline" to pieces.joinToString(","),
            "sentencesQueuedAt" to spoken.joinToString(",") { (it.queuedAt - sent).toString() },
            "suspendedMillis" to asleep,
            "longestPollGapMillis" to longestTick,
            "dozed" to dozed,
            "screenWasOn" to interactive,
        )
        report("resident-timeline-${if (off) "off" else "on"}", values)
        if (off) environment.shell("input keyevent KEYCODE_WAKEUP")
        assertTrue("The reply arrived", seen)
        assertEquals(ChatMessageStatus.COMPLETE, reply?.status)
    }

    private fun standbyBucket(): Int? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        context.getSystemService(UsageStatsManager::class.java).appStandbyBucket
    } else {
        null
    }

    /**
     * P6-6 (Macaw D57, ours D210 / D245): 3-Macaw Speech's voice input sheet, its digital assistant or its recognition
     * service (`takeover` = sheet, assistant or recognizer), or the live dictation of our own chat (`chat`, P6-2), takes
     * the microphone over from the wake session. The wake word and the first sentence of `en.wav` are played meanwhile:
     * the session spots nothing, the ongoing notification says it paused and no other one is posted; afterwards it continues by itself, without being reopened, and the wake word
     * is heard again. The wake word alone is played before and after, so those rounds end without a sentence. The
     * assistant's text goes to the button of 3-Stone AI (the long press of the power key, roadmap P6-6 (a)): one chat asks
     * the target, then the listener waits again.
     */
    @Test
    fun macawTakesTheMicrophoneOver() = listening("takeover") {
        val kind = arguments.getString("takeover") ?: "sheet"
        ResidentTestHooks.overlay = false
        backend.reply = REPLY
        val values = linkedMapOf<String, Any?>("takeover" to kind)
        val shown = notificationsShown()
        values["notifications"] = if (shown) "on" else "off"
        values["beforeAttempts"] = hit()
        waitFor("the round before the takeover ends", 20_000L) { ResidentMonitor.state == ResidentState.WAITING }
        SystemClock.sleep(1_500L)
        val opens = macaw.opens.get()
        val pausesBefore = macaw.pauses.size
        val resumesBefore = macaw.resumes.size
        macaw.hits.clear()
        val since = System.currentTimeMillis()
        takeoverSince = since
        val opened = SystemClock.elapsedRealtime()
        val takeover = TAKEOVERS.getValue(kind)
        takeover.open(this)
        waitFor("the listener yields to the $kind", 15_000L) { ResidentMonitor.state == ResidentState.YIELDED }
        values["yieldMillis"] = SystemClock.elapsedRealtime() - opened
        // The dictation loads its recognition model, then records.
        SystemClock.sleep(1_000L)
        val word = words[nextWord++ % words.size]
        val wordEnds = onMain { speaker.play(word) } + length(word)
        var sentencePlayed = false
        val states = linkedSetOf<String>()
        val posted = linkedSetOf<Int>()
        var saidPaused = !shown
        var done: MatchResult? = null
        var heard: Int? = null
        var lastRead = 0L
        val deadline = SystemClock.elapsedRealtime() + 60_000L
        while (done == null && heard == null && SystemClock.elapsedRealtime() < deadline) {
            val now = SystemClock.elapsedRealtime()
            if (!sentencePlayed && now >= wordEnds + 200L) {
                onMain { speaker.play(sentence) }
                sentencePlayed = true
            }
            states += ResidentMonitor.state?.name ?: "off"
            if (shown) {
                posted += activeIds()
                if (listeningText()?.endsWith(localized().getString(R.string.resident_yielded)) == true) saidPaused = true
            }
            if (now - lastRead >= 500L) {
                val ended = takeover.ended
                if (ended != null) {
                    if (sentencePlayed && now >= wordEnds + 200L + VoiceTestAudio.SENTENCE_MILLIS + 1_500L) heard = ended(this)
                } else {
                    done = takeover.result!!.find(macawLog(since))
                }
                lastRead = now
            }
            SystemClock.sleep(100L)
        }
        val dictationMillis = SystemClock.elapsedRealtime() - opened
        assertTrue("the $kind's dictation ended", done != null || heard != null)
        val ended = SystemClock.elapsedRealtime()
        waitFor("the listener continues after the $kind", 15_000L) { ResidentMonitor.state == ResidentState.WAITING }
        values["resumeMillis"] = SystemClock.elapsedRealtime() - ended
        val duringHits = macaw.hits.size
        values["outcome"] = takeover.close(this)
        values["dictationMillis"] = dictationMillis
        val chars = heard ?: done!!.groupValues.last().toInt()
        values["resultChars"] = chars
        done?.groupValues?.drop(1)?.dropLast(1)?.firstOrNull()?.let { values["resultCode"] = it }
        values["duringHits"] = duringHits
        values["statesDuring"] = states.joinToString("+")
        values["pauses"] = macaw.pauses.drop(pausesBefore).joinToString("+").ifEmpty { "none" }
        values["resumes"] = macaw.resumes.drop(resumesBefore).joinToString("+").ifEmpty { "none" }
        values["sessionsOpened"] = macaw.opens.get() - opens
        values["notificationsPosted"] = posted.joinToString("+").ifEmpty { "none" }
        values["saidPaused"] = saidPaused
        // (a): the assistant sent the text to 3-Stone AI, whose chat asks the target at once (D35).
        val sends = if (kind == "assistant") 1 else 0
        if (sends == 1) {
            waitFor("the chat opens", 15_000L) { chats().isNotEmpty() }
            waitFor("the text is sent", 20_000L) { backend.prompts.size == 1 }
            values["promptChars"] = backend.prompts.single().length
            waitFor("the answer is complete", 40_000L) { last()?.status == ChatMessageStatus.COMPLETE }
            values["stateWithTheChat"] = ResidentMonitor.state?.name
            onMain { chats().forEach(ChatActivity::finish) }
            waitFor("no screen is left") { !application.screenVisible }
            waitFor("the listener waits", 40_000L) { ResidentMonitor.state == ResidentState.WAITING }
            values["conversations"] = created().size
        }
        SystemClock.sleep(1_500L)
        values["afterAttempts"] = hit()
        waitFor("the round after the takeover ends", 20_000L) { ResidentMonitor.state == ResidentState.WAITING }
        values["macawYields"] = YIELDS.findAll(macawLog(since)).count()
        values["macawResumes"] = RESUMES.findAll(macawLog(since)).count()
        report("resident-takeover-$kind", values)
        assertEquals("The listener stayed silent while the $kind dictated (D57)", 0, duringHits)
        assertTrue("The dictation heard something", chars > 0)
        values["resultCode"]?.let { assertEquals("The sheet returned RESULT_OK", "-1", it) }
        (values["outcome"] as? Int)?.let { assertTrue("The caller got the result ($it)", it > 0) }
        assertEquals("The wake session was neither closed nor reopened (D210)", 0, macaw.opens.get() - opens)
        assertEquals("One pause", 1, macaw.pauses.size - pausesBefore)
        assertEquals("One resume", 1, macaw.resumes.size - resumesBefore)
        assertTrue("The ongoing notification said the listener paused (D245)", saidPaused)
        assertTrue("No other notification (D245): $posted", posted.all { it == ResidentNotifications.LISTENING_ID })
        assertEquals("What was sent to the target", sends, backend.prompts.size)
    }

    /**
     * P6-6 (Macaw D190 / D229): once a wake word was heard and the listener records the question, 3-Macaw Speech's
     * assistant cannot take the microphone over; its sheet says the microphone is in use (`SESSION_BUSY`), the listener
     * is not paused, and its round and the wake word afterwards go on as before. Only the wake word is played.
     */
    @Test
    fun theAssistantWhileTheListenerRecords() = listening("busy") {
        ResidentTestHooks.overlay = false
        val assistant = environment.shell("settings get secure voice_interaction_service").trim()
        assertTrue("3-Macaw Speech is the default digital assistant", assistant.startsWith("${MacawSpeech.PACKAGE}/"))
        val values = linkedMapOf<String, Any?>()
        val opens = macaw.opens.get()
        val pausesBefore = macaw.pauses.size
        val since = System.currentTimeMillis()
        values["attempts"] = hit()
        waitFor("the listener records", 5_000L) { ResidentMonitor.state == ResidentState.LISTENING }
        val asked = SystemClock.elapsedRealtime()
        environment.shell("input keyevent KEYCODE_ASSIST")
        var refused: MatchResult? = null
        waitFor("3-Macaw Speech refuses the dictation", 15_000L) {
            refused = REFUSED.find(macawLog(since))
            refused != null
        }
        values["refusedMillis"] = SystemClock.elapsedRealtime() - asked
        values["refusedCode"] = refused!!.groupValues[1]
        values["stateWhenRefused"] = ResidentMonitor.state?.name
        SystemClock.sleep(800L)
        SpeechDeviceReport.screenshot("resident-busy-sheet")
        if (ASSISTANT_SHEET in resumed()) environment.shell("input keyevent KEYCODE_BACK")
        waitFor("the assistant sheet closes") { ASSISTANT_SHEET !in resumed() }
        waitFor("the round ends", 40_000L) { ResidentMonitor.state == ResidentState.WAITING }
        values["pauses"] = macaw.pauses.size - pausesBefore
        SystemClock.sleep(1_500L)
        values["afterAttempts"] = hit()
        waitFor("the round after the assistant ends", 20_000L) { ResidentMonitor.state == ResidentState.WAITING }
        values["sessionsOpened"] = macaw.opens.get() - opens
        values["macawYields"] = YIELDS.findAll(macawLog(since)).count()
        report("resident-busy", values)
        assertEquals("The assistant got SESSION_BUSY", "SESSION_BUSY", values["refusedCode"])
        assertEquals("The listener was not paused", 0, macaw.pauses.size - pausesBefore)
        assertEquals("The wake session was not reopened", 0, macaw.opens.get() - opens)
        assertTrue("Nothing was sent", backend.prompts.isEmpty())
    }

    /**
     * P6-6 (D35): 3-Macaw Speech's `VOICE_COMMAND`, started like its assistant does (explicit component, new task), while
     * the listener waits: the chat opens and sends the text to the selected target at once; the listener is not reopened
     * and hears the wake word afterwards.
     */
    @Test
    fun aVoiceCommandWhileTheListenerWaits() = listening("command") {
        ResidentTestHooks.overlay = false
        backend.reply = REPLY
        val opens = macaw.opens.get()
        val started = SystemClock.elapsedRealtime()
        context.startActivity(
            Intent(VoiceCommandPolicy.ACTION)
                .setClassName(context.packageName, VoiceCommandActivity::class.java.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(Intent.EXTRA_TEXT, COMMAND)
                .putExtra(VoiceCommandPolicy.EXTRA_VOICE_LANGUAGE, "zh-CN"),
        )
        val values = linkedMapOf<String, Any?>()
        waitFor("the chat opens", 15_000L) { chats().isNotEmpty() }
        values["openMillis"] = SystemClock.elapsedRealtime() - started
        waitFor("the command is sent", 20_000L) { backend.prompts.size == 1 }
        values["sentMillis"] = SystemClock.elapsedRealtime() - started
        waitFor("the answer is complete", 40_000L) { last()?.status == ChatMessageStatus.COMPLETE }
        values["stateWithTheChat"] = ResidentMonitor.state?.name
        values["sentText"] = backend.prompts.single() == COMMAND
        onMain { chats().forEach(ChatActivity::finish) }
        waitFor("no screen is left") { !application.screenVisible }
        waitFor("the listener waits", 40_000L) { ResidentMonitor.state == ResidentState.WAITING }
        SystemClock.sleep(1_500L)
        values["afterAttempts"] = hit()
        waitFor("the round after the command ends", 20_000L) { ResidentMonitor.state == ResidentState.WAITING }
        values["sessionsOpened"] = macaw.opens.get() - opens
        values["conversations"] = created().size
        report("resident-command", values)
        assertEquals("The text was sent as it came", COMMAND, backend.prompts.single())
        assertEquals("The wake session was not reopened", 0, macaw.opens.get() - opens)
        assertEquals(1, created().size)
    }

    /**
     * What takes the microphone over in [macawTakesTheMicrophoneOver]: its end is a line of 3-Macaw Speech ([result], the
     * length heard last) or, for our own chat, [ended] (the length heard, null until then); [close] answers the caller's
     * outcome, if any.
     */
    private class Takeover(
        val result: Regex?,
        val open: ResidentConversationRealDeviceTest.() -> Unit,
        val close: ResidentConversationRealDeviceTest.() -> Any? = { null },
        val ended: (ResidentConversationRealDeviceTest.() -> Int?)? = null,
    )

    // Helpers

    private fun notificationsShown(): Boolean = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    private fun activeIds(): List<Int> = context.getSystemService(NotificationManager::class.java).activeNotifications.map { it.id }

    private fun listeningText(): String? = context.getSystemService(NotificationManager::class.java).activeNotifications
        .firstOrNull { it.id == ResidentNotifications.LISTENING_ID }?.notification?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    private fun localized(): Context = AppConfiguration.wrap(context)

    /** 3-Macaw Speech's session, voice input, assistant and recognition lines (counts only) since [since], in epoch milliseconds. */
    private fun macawLog(since: Long): String = environment.shell(
        "logcat -d -v brief -T ${since / 1000}.${"%03d".format(since % 1000)} -s MacawSessions:I MacawVoiceInput:I MacawAssistant:I MacawRecognition:I",
    )

    /**
     * Clicks the first node that shows [text] in a window of [packageName], or its nearest clickable parent. The
     * assistant sheet of 3-Macaw Speech is not the active window of the session that starts it, so every interactive
     * window is searched; the package keeps a launcher label of the same text out. The sheet is Compose, whose nodes
     * `findAccessibilityNodeInfosByText` does not search, hence the walk over the tree.
     */
    private fun clickText(text: String, packageName: String = MacawSpeech.PACKAGE): Boolean {
        val automation = instrumentation.uiAutomation
        val info = automation.serviceInfo
        if (info.flags and AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS == 0) {
            automation.serviceInfo = info.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
        }
        val roots = (automation.windows.mapNotNull { it.root } + listOfNotNull(automation.rootInActiveWindow))
            .filter { it.packageName == packageName }
        for (root in roots) {
            var node: AccessibilityNodeInfo? = findNode(root, text, depth = 0) ?: continue
            while (node != null && !node.isClickable) node = node.parent
            if (node != null && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        }
        return false
    }

    private fun findNode(node: AccessibilityNodeInfo, text: String, depth: Int): AccessibilityNodeInfo? {
        if (node.text?.toString() == text || node.contentDescription?.toString() == text) return node
        if (depth >= 40) return null
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            findNode(child, text, depth + 1)?.let { return it }
        }
        return null
    }

    private fun resumed(): String =
        environment.shell("dumpsys activity activities").lineSequence().filter { "ResumedActivity" in it }.joinToString("\n")

    /** Closes [ResidentRecognizerActivity] if it is still open; its outcome (the length heard, or minus the error code). */
    private fun stopRecognizer(): Int {
        val stopped = CountDownLatch(1)
        var outcome = 0
        context.sendOrderedBroadcast(
            Intent().setComponent(ComponentName(instrumentation.context.packageName, ResidentRecognizerActivity.Stop::class.java.name)),
            null,
            object : BroadcastReceiver() {
                override fun onReceive(receiverContext: Context?, intent: Intent?) {
                    outcome = resultCode
                    stopped.countDown()
                }
            },
            null,
            0,
            null,
            null,
        )
        assertTrue("the recognizer stops", stopped.await(10, TimeUnit.SECONDS))
        return outcome
    }

    private fun length(file: File): Long {
        val retriever = android.media.MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.path)
            retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 2_000L
        } finally {
            retriever.release()
        }
    }

    /** 3-Macaw Speech with its wake callbacks tapped: counts the real hits and can inject one with its sentence. */
    private class TappedMacaw(private val real: ISpeechPlugin) : ISpeechPlugin.Stub(), ISpeechPlugin by real {
        val hits = CopyOnWriteArrayList<Long>()
        val finishes = CopyOnWriteArrayList<Boolean>()
        val opens = AtomicInteger()

        /** The reasons of `onPaused` and `onResumed` (Macaw D230: listen, wake or plugin). */
        val pauses = CopyOnWriteArrayList<String>()
        val resumes = CopyOnWriteArrayList<String>()

        @Volatile
        private var wake: ISpeechWakeCallback? = null

        @Volatile
        private var listen: ISpeechSessionCallback? = null

        override fun asBinder(): IBinder = this

        override fun openWakeSession(
            options: Bundle?,
            callback: ISpeechWakeCallback?,
            listenCallback: ISpeechSessionCallback?,
        ): ISpeechSession {
            val original = callback!!
            wake = original
            listen = listenCallback
            opens.incrementAndGet()
            val tap = object : ISpeechWakeCallback.Stub(), ISpeechWakeCallback by original {
                override fun asBinder(): IBinder = this
                override fun onWake(hit: Bundle?) {
                    hits += SystemClock.elapsedRealtime()
                    original.onWake(hit)
                }

                override fun onPaused(info: Bundle?) {
                    pauses += info?.getString(SpeechResultKeys.REASON).orEmpty()
                    original.onPaused(info)
                }

                override fun onResumed(info: Bundle?) {
                    resumes += info?.getString(SpeechResultKeys.REASON).orEmpty()
                    original.onResumed(info)
                }
            }
            val session = real.openWakeSession(options, tap, listenCallback)
            return object : ISpeechSession.Stub(), ISpeechSession by session {
                override fun asBinder(): IBinder = this
                override fun finishRound(discard: Boolean) {
                    finishes += discard
                    session.finishRound(discard)
                }
            }
        }

        /** A hit and a sentence that nobody said; the session itself keeps listening for the wake words. */
        fun inject(text: String) {
            wake!!.onWake(Bundle())
            listen!!.onReady(Bundle())
            listen!!.onFinal(Bundle().apply { putString(SpeechResultKeys.TEXT, text) })
            listen!!.onEnd(Bundle().apply { putString(SpeechResultKeys.REASON, SpeechContract.REASON_STOPPED) })
        }
    }

    private fun listening(name: String, warmUp: Boolean = true, block: () -> Unit) {
        assumeTrue("not asked for", case == name)
        assertTrue("another resident listener is on", ResidentListener.others(context).isEmpty())
        existing = history.loadAll().map(StoredConversation::id).toSet()
        saved = store.read()
        environment = ChatTestEnvironment(macaw = null)
        words = File(context.cacheDir, WORDS).listFiles().orEmpty().filter { it.name.startsWith("word") }.sortedBy(File::getName)
        assertTrue("the wake words are pushed", words.isNotEmpty())
        sentence = VoiceTestAudio.sentence(instrumentation.context.assets, context.cacheDir)
        speaker = onMain { VoiceRoundSpeaker(context, arguments.getString("minVolume")?.toIntOrNull() ?: 70) }
        onMain {
            WakeInbox.continuity.forget()
            WakeInbox.selected = ConversationTargetSnapshot.from(backend.target)
        }
        ActivityScenario.launch<SpeechSettingsActivity>(Intent(context, SpeechSettingsActivity::class.java)).use { scenario ->
            val bound = CountDownLatch(1)
            connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                    tapped = TappedMacaw(ISpeechPlugin.Stub.asInterface(service))
                    bound.countDown()
                }

                override fun onServiceDisconnected(name: ComponentName?) = Unit
            }
            assertTrue(context.bindService(MacawSpeech.intent(), connection!!, MacawSpeech.bindFlags()))
            assertTrue("3-Macaw Speech is bound", bound.await(20, TimeUnit.SECONDS))
            ResidentTestHooks.plugin = macaw
            turnOn(scenario)
            // The first play after a silence may start late on some outputs; it is not measured.
            if (warmUp) {
                onMain { speaker.play(sentence) }
                SystemClock.sleep(VoiceTestAudio.SENTENCE_MILLIS + 1_500L)
            }
        }
        waitFor("no screen is left") { !application.screenVisible }
        block()
    }

    private fun turnOn(scenario: ActivityScenario<SpeechSettingsActivity>? = null) {
        store.write(ResidentSettings())
        val opened = scenario ?: ActivityScenario.launch(Intent(context, SpeechSettingsActivity::class.java))
        instrumentation.runOnMainSync { ResidentListener.turnOff(context) }
        waitFor("the listener is off") { ResidentMonitor.state == null }
        opened.onActivity { activity -> assertTrue(ResidentListener.turnOn(activity)) }
        waitFor("the wake session is ready", 30_000L) { ResidentMonitor.state == ResidentState.WAITING }
        SystemClock.sleep(1_000L)
        if (scenario == null) opened.close()
    }

    /** One wake word and one sentence; the times of what followed, or why nothing did. */
    private fun round(index: Int, answering: () -> Boolean): String {
        val attempts = hit()
        SystemClock.sleep(300L)
        val spoken = onMain { speaker.play(sentence) } + VoiceTestAudio.SENTENCE_MILLIS
        if (!waitedFor(40_000L) { backend.prompts.size > index }) return "attempts=$attempts not sent"
        val sent = SystemClock.elapsedRealtime() - spoken
        if (!waitedFor(20_000L, answering)) return "attempts=$attempts sentAfter=$sent not read"
        return "attempts=$attempts sentAfter=$sent firstSoundAfter=${SystemClock.elapsedRealtime() - spoken}"
    }

    /** Plays wake words until one is heard; how many it took. */
    private fun hit(): Int {
        repeat(MAXIMUM_ATTEMPTS) { attempt ->
            macaw.hits.clear()
            play(words[nextWord++ % words.size])
            if (waitedFor(HIT_WAIT_MILLIS) { macaw.hits.isNotEmpty() }) {
                return attempt + 1
            }
            SystemClock.sleep(500L)
        }
        throw AssertionError("No wake word was heard in $MAXIMUM_ATTEMPTS plays (state ${ResidentMonitor.state})")
    }

    private fun play(file: File) {
        onMain { speaker.play(file) }
    }

    private fun volume(percent: Int?): String {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val before = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (percent != null) {
            savedVolume = before
            setVolume((max * percent + 99) / 100)
        }
        return "${audio.getStreamVolume(AudioManager.STREAM_MUSIC)}/$max (was $before)"
    }

    /** ColorOS 15 ignores the app's own call and `media_session` while the app has no screen; `cmd audio` is applied. */
    private fun setVolume(index: Int) {
        val stream = AudioManager.STREAM_MUSIC
        audio.setStreamVolume(stream, index, 0)
        if (audio.getStreamVolume(stream) != index) environment.shell("cmd media_session volume --stream $stream --set $index")
        if (audio.getStreamVolume(stream) != index) environment.shell("cmd audio set-volume $stream $index")
    }

    private fun audioPlaying(): Boolean = ResidentMonitor.state == ResidentState.SPEAKING

    private fun engine(): String =
        SpeechDeviceProbe.availability(context, ChatUiSettingsStore(context).load().preferMacawSpeech).readAloud.name

    private fun created(): List<StoredConversation> = history.loadAll().filter { it.id !in existing }

    private fun last(): ChatMessage? = created().maxByOrNull(StoredConversation::updatedAtMillis)?.messages?.lastOrNull()

    private fun chats(): List<ChatActivity> = onMain {
        val monitor = ActivityLifecycleMonitorRegistry.getInstance()
        listOf(Stage.STARTED, Stage.RESUMED, Stage.PAUSED).flatMap(monitor::getActivitiesInStage).filterIsInstance<ChatActivity>()
    }

    private fun <T> onMain(block: () -> T): T {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) return block()
        var result: T? = null
        instrumentation.runOnMainSync { result = block() }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    private fun report(name: String, values: Map<String, Any?>) = SpeechDeviceReport.receipt(
        name,
        values + mapOf(
            "api" to Build.VERSION.SDK_INT,
            "model" to Build.MODEL,
            "mediaVolume" to audio.getStreamVolume(AudioManager.STREAM_MUSIC),
        ),
    )

    private fun waitedFor(timeoutMillis: Long, condition: () -> Boolean): Boolean {
        val deadline = SystemClock.elapsedRealtime() + timeoutMillis
        while (!condition()) {
            if (SystemClock.elapsedRealtime() >= deadline) return false
            SystemClock.sleep(20L)
        }
        return true
    }

    private fun waitFor(what: String, timeoutMillis: Long = 10_000L, condition: () -> Boolean) =
        assertTrue("$what (state ${ResidentMonitor.state}, note ${ResidentMonitor.note})", waitedFor(timeoutMillis, condition))

    private companion object {
        const val WORDS = "resident-words"
        const val HIT_WAIT_MILLIS = 4_000L
        const val MAXIMUM_ATTEMPTS = 6
        const val COMMAND = "明天早上提醒我带伞"
        const val TIMELINE_PROMPT = "请用六句话介绍春天的公园, 每句话一行."
        const val TIMELINE_MILLIS = 600_000L
        const val ASSISTANT_SHEET = "${MacawSpeech.PACKAGE}/.ui.assistant.AssistantActivity"

        /** 3-Macaw Speech's own lines of a takeover (its D57 / D230). */
        val YIELDS = Regex("Wake session \\S+ yields the microphone")
        val REFUSED = Regex("Voice input refused: (\\S+)")
        val RESUMES = Regex("Wake session \\S+ resumes after")

        val TAKEOVERS = mapOf(
            "sheet" to Takeover(
                Regex("Voice input result (-?\\d+) \\((\\d+) chars\\)"),
                open = {
                    context.startActivity(
                        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).setPackage(MacawSpeech.PACKAGE)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
            ),
            // The maintainer chose 3-Macaw Speech as the default digital assistant beforehand.
            "assistant" to Takeover(
                Regex("Dictation done \\((\\d+) chars"),
                open = {
                    val assistant = environment.shell("settings get secure voice_interaction_service").trim()
                    assertTrue("3-Macaw Speech is the default digital assistant", assistant.startsWith("${MacawSpeech.PACKAGE}/"))
                    environment.shell("input keyevent KEYCODE_ASSIST")
                },
                // (a): the target button of 3-Stone AI (its VOICE_COMMAND label); the outcome is the length sent.
                close = {
                    val label = context.packageManager
                        .getActivityInfo(ComponentName(context, VoiceCommandActivity::class.java), 0)
                        .loadLabel(context.packageManager).toString()
                    try {
                        waitFor("the button of $label is clicked") { clickText(label) }
                    } catch (failure: Throwable) {
                        SpeechDeviceReport.screenshot("resident-takeover-assistant")
                        throw failure
                    }
                    var sent: MatchResult? = null
                    waitFor("3-Macaw Speech sent the text", 10_000L) {
                        sent = Regex("Sent (\\d+) chars to ${Regex.escape(context.packageName)}").find(macawLog(takeoverSince))
                        sent != null
                    }
                    waitFor("the assistant sheet closes") { ASSISTANT_SHEET !in resumed() }
                    sent!!.groupValues[1].toInt()
                },
            ),
            // (c): the microphone button of our own chat, a live dictation through 3-Macaw Speech's session (P6-2).
            "chat" to Takeover(
                result = null,
                open = {
                    chatFinals.clear()
                    val scenario = environment.launchChat()
                    chatScenario = scenario
                    waitFor("the chat probed 3-Macaw Speech", 8_000L) {
                        var probed = false
                        scenario.onActivity { activity -> probed = activity.macawSpeechForTest != null }
                        probed
                    }
                    var live = false
                    scenario.onActivity { activity ->
                        live = activity.liveDictationAvailableForTest
                        ChatTestEnvironment.composer(activity).setText("")
                        activity.liveDictationObserverForTest = object : LiveDictationListener {
                            override fun onReady() = Unit
                            override fun onPartial(text: String) = Unit
                            override fun onFinal(text: String) {
                                if (text.isNotBlank()) chatFinals += text
                            }

                            override fun onEnd(end: LiveDictationEnd) = Unit
                        }
                    }
                    assertTrue("3-Macaw Speech dictates live in the chat", live)
                    scenario.onActivity { activity -> ChatTestEnvironment.mic(activity).performClick() }
                },
                close = {
                    chatScenario?.close()
                    chatScenario = null
                    waitFor("no screen is left") { !application.screenVisible }
                    null
                },
                ended = {
                    val scenario = checkNotNull(chatScenario)
                    var chars: Int? = null
                    if (chatFinals.isNotEmpty()) {
                        scenario.onActivity { activity -> if (activity.liveDictationActive) ChatTestEnvironment.mic(activity).performClick() }
                        waitFor("the live dictation ends", 10_000L) {
                            var active = true
                            scenario.onActivity { activity -> active = activity.liveDictationActive }
                            !active
                        }
                        scenario.onActivity { activity -> chars = ChatTestEnvironment.composer(activity).length() }
                    }
                    chars
                },
            ),
            "recognizer" to Takeover(
                Regex("Recognition ended: results \\((\\d+) chars\\)"),
                open = {
                    context.startActivity(
                        Intent().setComponent(ComponentName(instrumentation.context.packageName, ResidentRecognizerActivity::class.java.name))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
                close = { stopRecognizer() },
            ),
        )

        val REPLY = listOf("今天天气不错. ", "适合出门走走.")
        val LONG_REPLY = listOf(
            "春天来了, 山坡上的草慢慢变绿. ",
            "河水也开始流得更快. ",
            "人们脱下厚外套, 到公园里散步. ",
            "孩子们在草地上放风筝. ",
            "傍晚的风还有一点凉. ",
            "路边的店铺把桌椅搬到了门外.",
        )

        /** Twenty answers without a wake word, some with words close to one. */
        val PLAIN = listOf(
            "今天下午的会议改到三点半. 请提前十分钟到.",
            "小时候我住在河边的小镇上. 那里有一座石桥.",
            "石头剪刀布, 输的人去倒垃圾. 这是家里的规矩.",
            "小李和小石头在院子里玩. 他们很开心.",
            "明天去上海的火车是早上八点. 记得带上证件.",
            "晓得了, 是时候出发了. 路上小心.",
            "水的沸点是一百度. 高原上会低一些.",
            "一周有七天. 周末是星期六和星期日.",
            "苹果, 香蕉和葡萄都是常见的水果. 我推荐苹果.",
            "彩虹是阳光经过水滴折射形成的. 雨后最容易看到.",
            "Hey there, how was your weekend. I hope it was fine.",
            "The old stone bridge crosses the river. It is two hundred years old.",
            "Please set the table for dinner. We eat at seven.",
            "He stole the show last night. Everybody stayed until the end.",
            "实时数据每十分钟更新一次. 你可以随时查看.",
            "消失的石碑后来在博物馆里找到了. 现在对公众开放.",
            "建议你每天走六千步. 坚持一个月就会有变化.",
            "这道菜先放盐再放糖. 最后撒一点葱花.",
            "下小时雨的时候记得关窗. 阳台上的衣服也要收.",
            "The stones on the beach are smooth. They stay warm after sunset.",
        )

        val WITH_WORD = listOf(
            "你可以说小石小石来唤醒我. 然后直接提问.",
            "叫我小石小石就行. 我一直在听.",
            "You can say Hey Stone to wake me. Then ask your question.",
        )
    }
}
