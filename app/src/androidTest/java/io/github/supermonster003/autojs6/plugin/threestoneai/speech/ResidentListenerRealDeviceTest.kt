package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.supermonster003.autojs6.plugin.threestoneai.SpeechSettingsActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * P6-4 with the real 3-Macaw Speech, driven by `.python/device_resident_check.py`; each case runs only when its argument
 * asks for it. Wake words are spoken by a text-to-speech engine into files and played through the phone's speaker
 * (roadmap D214). The report holds counts and times; recognized text is neither kept nor logged.
 *
 * [enable] and [disable] only set the switch and the settings for measurements without instrumentation, whose end kills
 * the process: the script then opens the chat, which resumes the listener.
 */
class ResidentListenerRealDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val arguments = InstrumentationRegistry.getArguments()
    private val case = arguments.getString("residentCase")
    private val store = ResidentListener.settings(context)
    private var saved: ResidentSettings? = null

    @After
    fun restore() {
        instrumentation.runOnMainSync { ResidentRounds.listener = null }
        saved?.let { settings ->
            instrumentation.runOnMainSync { ResidentListener.turnOff(context) }
            store.write(settings)
        }
    }

    @Test
    fun enable() {
        assumeTrue("not asked for", case == "enable")
        instrumentation.runOnMainSync { ResidentListener.turnOff(context) }
        store.update {
            it.copy(
                sensitivity = WakeSensitivity.of(arguments.getString("level")),
                duration = ListeningDuration.of(arguments.getString("duration")),
                chargingOnly = arguments.getString("chargingOnly") == "true",
            ).turnedOn(System.currentTimeMillis())
        }
        ResidentListener.setEnabled(context, true)
    }

    @Test
    fun disable() {
        assumeTrue("not asked for", case == "disable")
        instrumentation.runOnMainSync { ResidentListener.turnOff(context) }
        File(context.filesDir, ResidentSettingsFile.NAME).delete()
    }

    /** Another dictation through 3-Macaw Speech pauses the listener instead of finding the microphone busy (D210). */
    @Test
    fun dictationPausesAndResumes() {
        assumeTrue("not asked for", case == "pause")
        assumeTrue("3-Macaw Speech is not ready: ${probe().resident}", probe().resident == ResidentAvailability.READY)
        listen(ResidentSettings()) {
            val pauses = mutableListOf<Long>()
            val resumes = mutableListOf<Long>()
            repeat(ROUNDS) {
                val events = CopyOnWriteArrayList<String>()
                var connection: MacawSpeechConnection? = null
                var session: LiveDictationSession? = null
                instrumentation.runOnMainSync { connection = MacawSpeechConnection(context) {}.also { it.connect() } }
                waitFor("3-Macaw Speech is bound") { connection?.availability?.liveDictation == true }
                var since = SystemClock.elapsedRealtime()
                instrumentation.runOnMainSync {
                    session = connection!!.open(LiveDictationMode.CONTINUOUS, object : LiveDictationListener {
                        override fun onReady() {
                            events += "ready"
                        }

                        override fun onPartial(text: String) = Unit
                        override fun onFinal(text: String) = Unit
                        override fun onEnd(end: LiveDictationEnd) {
                            events += "end"
                        }
                    })
                }
                waitFor("the dictation is ready, not busy", 20_000L) { events.firstOrNull() == "ready" }
                waitFor("the listener yields") { ResidentMonitor.state == ResidentState.YIELDED }
                pauses += SystemClock.elapsedRealtime() - since
                SystemClock.sleep(1_000L)
                since = SystemClock.elapsedRealtime()
                instrumentation.runOnMainSync { session!!.cancel() }
                waitFor("the listener resumes") { ResidentMonitor.state == ResidentState.WAITING }
                resumes += SystemClock.elapsedRealtime() - since
                instrumentation.runOnMainSync { connection!!.disconnect() }
            }
            report("resident-pause", mapOf("rounds" to ROUNDS, "pausedMillis" to pauses.joinToString(","), "resumedMillis" to resumes.joinToString(",")))
        }
    }

    /** How many of `count` spoken default wake words are heard, and how many other sentences wake it by mistake. */
    @Test
    fun wakeWordHits() {
        assumeTrue("not asked for", case == "hits")
        assertEquals(ResidentAvailability.READY, probe().resident)
        val level = WakeSensitivity.of(arguments.getString("level"))
        val count = arguments.getString("count")?.toInt() ?: 20
        val engine = arguments.getString("ttsEngine") ?: MacawSpeech.PACKAGE
        val words = speak(engine, ResidentKeywords.DEFAULT)
        val others = speak(engine, OTHERS)
        listen(ResidentSettings(sensitivity = level)) {
            val hits = CopyOnWriteArrayList<String>()
            instrumentation.runOnMainSync {
                ResidentRounds.listener = object : ResidentRoundListener {
                    override fun onWake(keyword: String?) {
                        hits += keyword.orEmpty()
                    }

                    override fun onPartial(text: String) = Unit
                    override fun onRound(text: String?) = Unit
                }
            }
            val speaker = onMain { VoiceRoundSpeaker(context, arguments.getString("minVolume")?.toInt() ?: 70) }
            val values = linkedMapOf<String, Any?>("level" to level.id, "engine" to engine.substringAfterLast('.'), "count" to count)
            try {
                // One unmeasured play: the first one after a silence may start late on some outputs.
                play(speaker, others.first(), hits)
                hits.clear()
                ResidentKeywords.DEFAULT.forEachIndexed { index, word ->
                    var heard = 0
                    var mistaken = 0
                    val delays = mutableListOf<Long>()
                    repeat(count) {
                        hits.clear()
                        val delay = play(speaker, words[index], hits)
                        when (hits.firstOrNull()) {
                            null -> Unit
                            word -> {
                                heard++
                                delay?.let(delays::add)
                            }
                            else -> mistaken++
                        }
                        reset(hits)
                    }
                    values["word$index"] = "$heard/$count"
                    values["word${index}Mistaken"] = mistaken
                    values["word${index}MedianMillis"] = delays.sorted().getOrNull(delays.size / 2)
                    Log.i(TAG, "hits level=${level.id} word=$index heard=$heard count=$count")
                }
                var falseWakes = 0
                others.forEach { file ->
                    hits.clear()
                    play(speaker, file, hits)
                    falseWakes += hits.size
                    reset(hits)
                }
                values["falseWakes"] = "$falseWakes/${others.size}"
            } finally {
                values["volume"] = speaker.described.substringBefore(" ")
                instrumentation.runOnMainSync { speaker.close() }
            }
            report("resident-hits-${level.id}", values)
        }
    }

    /** Another app recording in front takes the microphone: the session stays, hears nothing and continues afterwards (V9). */
    @Test
    fun anotherAppRecordingSilencesTheListener() {
        assumeTrue("not asked for", case == "recorder")
        assertEquals(ResidentAvailability.READY, probe().resident)
        val count = arguments.getString("count")?.toInt() ?: 5
        val word = speak(arguments.getString("ttsEngine") ?: MacawSpeech.PACKAGE, listOf(ResidentKeywords.DEFAULT.first())).single()
        listen(ResidentSettings()) {
            val hits = CopyOnWriteArrayList<String>()
            instrumentation.runOnMainSync {
                ResidentRounds.listener = object : ResidentRoundListener {
                    override fun onWake(keyword: String?) {
                        hits += keyword.orEmpty()
                    }

                    override fun onPartial(text: String) = Unit
                    override fun onRound(text: String?) = Unit
                }
            }
            val speaker = onMain { VoiceRoundSpeaker(context, arguments.getString("minVolume")?.toInt() ?: 70) }
            val values = linkedMapOf<String, Any?>("count" to count)
            fun heard(): Int = (1..count).count {
                hits.clear()
                play(speaker, word, hits)
                hits.isNotEmpty().also { reset(hits) }
            }
            try {
                play(speaker, word, hits)
                reset(hits)
                values["before"] = "${heard()}/$count"
                val recorder = ComponentName(instrumentation.context.packageName, ResidentRecorderActivity::class.java.name)
                context.startActivity(Intent().setComponent(recorder).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                SystemClock.sleep(3_000L)
                values["during"] = "${heard()}/$count"
                values["stateDuring"] = ResidentMonitor.state?.name
                // The recorder had the sound the listener missed.
                values["recorderPeak"] = stopRecorder()
                SystemClock.sleep(3_000L)
                values["after"] = "${heard()}/$count"
            } finally {
                values["volume"] = speaker.described.substringBefore(" ")
                instrumentation.runOnMainSync { speaker.close() }
            }
            report("resident-recorder", values)
        }
    }

    // Helpers

    private fun stopRecorder(): Int {
        val stopped = CountDownLatch(1)
        var peak = 0
        val name = ResidentRecorderActivity.Stop::class.java.name
        context.sendOrderedBroadcast(
            Intent().setComponent(ComponentName(instrumentation.context.packageName, name)),
            null,
            object : BroadcastReceiver() {
                override fun onReceive(receiverContext: Context?, intent: Intent?) {
                    peak = resultCode
                    stopped.countDown()
                }
            },
            null,
            0,
            null,
            null,
        )
        assertTrue("the recorder stops", stopped.await(10, TimeUnit.SECONDS))
        return peak
    }

    private fun listen(settings: ResidentSettings, block: (ActivityScenario<SpeechSettingsActivity>) -> Unit) {
        saved = store.read()
        assertTrue("another resident listener is on", ResidentListener.others(context).isEmpty())
        instrumentation.runOnMainSync { ResidentListener.turnOff(context) }
        store.write(settings)
        ActivityScenario.launch<SpeechSettingsActivity>(Intent(context, SpeechSettingsActivity::class.java)).use { scenario ->
            visible = scenario
            scenario.onActivity { activity -> assertTrue(ResidentListener.turnOn(activity)) }
            waitFor("the wake session is ready", 30_000L) { ResidentMonitor.state == ResidentState.WAITING }
            SystemClock.sleep(1_000L)
            block(scenario)
        }
    }

    private lateinit var visible: ActivityScenario<SpeechSettingsActivity>

    /** A hit starts a dictation round of up to 8 s; a new session ends it, so the next word is played at once. */
    private fun reset(hits: List<String>) {
        if (hits.isNotEmpty()) {
            val before = ResidentMonitor.state
            visible.onActivity { activity -> ResidentListener.restart(activity) }
            waitFor("the session reopens ($before)", 15_000L) { ResidentMonitor.state != ResidentState.LISTENING }
        }
        waitFor("the listener waits", 15_000L) { ResidentMonitor.state == ResidentState.WAITING }
        SystemClock.sleep(SETTLE_MILLIS)
    }

    /** Plays [file] and waits for a hit, at most [HIT_WAIT_MILLIS] past its end; the time from its start to the hit. */
    private fun play(speaker: VoiceRoundSpeaker, file: File, hits: List<String>): Long? {
        val started = onMain { speaker.play(file) }
        val deadline = started + length(file) + HIT_WAIT_MILLIS
        while (SystemClock.elapsedRealtime() < deadline) {
            if (hits.isNotEmpty()) {
                val delay = SystemClock.elapsedRealtime() - started
                // Let the word end before the session is reopened.
                SystemClock.sleep((started + length(file) - SystemClock.elapsedRealtime()).coerceIn(0L, 5_000L))
                return delay
            }
            SystemClock.sleep(20L)
        }
        return null
    }

    private fun <T> onMain(block: () -> T): T {
        var result: T? = null
        instrumentation.runOnMainSync { result = block() }
        @Suppress("UNCHECKED_CAST")
        return result as T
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

    /** Speaks each text into a file of the cache with [engine]. */
    private fun speak(engine: String, texts: List<String>): List<File> {
        val ready = CountDownLatch(1)
        var status = TextToSpeech.ERROR
        val tts = TextToSpeech(context, { result ->
            status = result
            ready.countDown()
        }, engine)
        try {
            assertTrue("the speech engine starts", ready.await(20, TimeUnit.SECONDS))
            assertEquals(TextToSpeech.SUCCESS, status)
            return texts.mapIndexed { index, text ->
                val chinese = text.any { it.code > 0x2e80 }
                tts.language = if (chinese) Locale.SIMPLIFIED_CHINESE else Locale.US
                arguments.getString("rate")?.toFloat()?.let(tts::setSpeechRate)
                val file = File(context.cacheDir, "resident-tts-${text.hashCode()}-$index.wav")
                val done = CountDownLatch(1)
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) = done.countDown()

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) = done.countDown()
                })
                assertEquals(TextToSpeech.SUCCESS, tts.synthesizeToFile(text, null, file, file.name))
                assertTrue("the text is spoken into a file", done.await(60, TimeUnit.SECONDS))
                assertTrue("the file has sound", file.length() > 8_000L)
                file.deleteOnExit()
                file
            }
        } finally {
            tts.shutdown()
        }
    }

    private fun probe(): MacawSpeechAvailability {
        var result: MacawSpeechAvailability? = null
        instrumentation.runOnMainSync { MacawSpeech.probeOnce(context) { availability -> result = availability } }
        waitFor("3-Macaw Speech is probed") { result != null }
        assertNotNull(result)
        return result!!
    }

    private fun report(name: String, values: Map<String, Any?>) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        SpeechDeviceReport.receipt(
            name,
            values + mapOf(
                "api" to android.os.Build.VERSION.SDK_INT,
                "model" to android.os.Build.MODEL,
                "mediaVolume" to audio.getStreamVolume(AudioManager.STREAM_MUSIC),
                "backgroundRestricted" to ResidentListener.backgroundRestricted(context),
            ),
        )
    }

    private fun waitFor(what: String, timeoutMillis: Long = 10_000L, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMillis
        while (!condition()) {
            assertTrue("$what (state ${ResidentMonitor.state})", SystemClock.elapsedRealtime() < deadline)
            SystemClock.sleep(20L)
        }
    }

    private companion object {
        const val TAG = "StoneResidentTest"
        const val ROUNDS = 3
        const val HIT_WAIT_MILLIS = 1_500L
        const val SETTLE_MILLIS = 400L

        /** Sentences without a wake word, some close to one ("when I was little", "stones", "hey there", "stone bridge"). */
        val OTHERS = listOf(
            "\u4eca\u5929\u4e0b\u5348\u7684\u4f1a\u8bae\u6539\u5230\u4e09\u70b9\u534a",
            "\u5c0f\u65f6\u5019\u6211\u4f4f\u5728\u6cb3\u8fb9\u7684\u5c0f\u9547\u4e0a",
            "\u77f3\u5934\u526a\u5200\u5e03, \u8f93\u7684\u4eba\u53bb\u5012\u5783\u573e",
            "\u5c0f\u674e, \u5c0f\u77f3\u5934\u5728\u9662\u5b50\u91cc\u73a9",
            "\u8bf7\u5e2e\u6211\u67e5\u4e00\u4e0b\u660e\u5929\u53bb\u4e0a\u6d77\u7684\u706b\u8f66",
            "\u6653\u5f97\u4e86, \u662f\u65f6\u5019\u51fa\u53d1\u4e86",
            "Hey there, how was your weekend",
            "The old stone bridge crosses the river",
            "Please set the table for dinner",
            "He stole the show last night",
        )
    }
}
