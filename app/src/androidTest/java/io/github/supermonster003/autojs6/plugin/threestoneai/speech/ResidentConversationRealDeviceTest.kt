package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatActivity
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatMessage
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatMessageStatus
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatUiSettingsStore
import io.github.supermonster003.autojs6.plugin.threestoneai.ConversationHistoryStore
import io.github.supermonster003.autojs6.plugin.threestoneai.ConversationTargetSnapshot
import io.github.supermonster003.autojs6.plugin.threestoneai.SpeechSettingsActivity
import io.github.supermonster003.autojs6.plugin.threestoneai.StoredConversation
import io.github.supermonster003.autojs6.plugin.threestoneai.ThreeStoneAiApplication
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTargetLocality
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

/**
 * P6-5 with the real 3-Macaw Speech and the phone's own speaker and microphone, driven by `.python/device_resident_check.py`;
 * each case runs only when its argument asks for it. The target is the scripted one (no request leaves the phone), except
 * in [theFirstAnswerAfterTheEngineWasReleased], which needs a model on the phone and makes no sound. The pushed wake words
 * (`--words`) and the first sentence of `en.wav` are played; receipts hold counts and times, never text.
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

    // Helpers

    /** 3-Macaw Speech with its wake callbacks tapped: counts the real hits and can inject one with its sentence. */
    private class TappedMacaw(private val real: ISpeechPlugin) : ISpeechPlugin.Stub(), ISpeechPlugin by real {
        val hits = CopyOnWriteArrayList<Long>()
        val finishes = CopyOnWriteArrayList<Boolean>()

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
            val tap = object : ISpeechWakeCallback.Stub(), ISpeechWakeCallback by original {
                override fun asBinder(): IBinder = this
                override fun onWake(hit: Bundle?) {
                    hits += SystemClock.elapsedRealtime()
                    original.onWake(hit)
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
