package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.media.AudioManager
import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.supermonster003.autojs6.plugin.threestoneai.R
import io.github.supermonster003.autojs6.plugin.threestoneai.ResidentSettingsSection
import io.github.supermonster003.autojs6.plugin.threestoneai.SpeechSettingsActivity
import org.autojs.plugin.speech.api.ISpeechPlugin
import org.autojs.plugin.speech.api.ISpeechSession
import org.autojs.plugin.speech.api.ISpeechWakeCallback
import org.autojs.plugin.speech.api.SpeechContract
import org.autojs.plugin.speech.api.SpeechOptionKeys
import org.autojs.plugin.speech.api.SpeechResultKeys
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    /**
     * P6-6 with the real other app (`rival`, its package: 3-Stove Agent or 3-Macaw Speech), whose resident listener the
     * maintainer turned on: the switch names it, stays off, explains why in a dialog and opens the other app's settings.
     */
    @Test
    fun anotherAppsListenerIsNamed() {
        assumeTrue("not asked for", case == "rival")
        val rival = checkNotNull(arguments.getString("rival")) { "-e rival <package>" }
        saved = store.read()
        instrumentation.runOnMainSync { ResidentListener.turnOff(context) }
        val found = ResidentListener.others(context).firstOrNull { it.packageName == rival }
        assertNotNull("the resident listener of $rival is on", found)
        val values = linkedMapOf<String, Any?>("rival" to rival.substringAfterLast('.'), "others" to ResidentListener.others(context).size)
        ActivityScenario.launch<SpeechSettingsActivity>(Intent(context, SpeechSettingsActivity::class.java)).use { scenario ->
            var opened: Context? = null
            scenario.onActivity { activity -> opened = activity }
            val page = checkNotNull(opened)
            val conflict = page.getString(R.string.resident_conflict, found!!.label)
            waitFor("the row names ${found.label}") { conflict in summary(scenario) }
            SpeechDeviceReport.screenshot("resident-rival-${values["rival"]}-row")
            scenario.onActivity { activity -> row(activity).performClick() }
            var dialog: AlertDialog? = null
            waitFor("a dialog shows") {
                scenario.onActivity { activity -> dialog = activity.resident.dialog?.takeIf { it.isShowing } }
                dialog != null
            }
            val message = onMain { dialog!!.findViewById<TextView>(android.R.id.message)!!.text.toString() }
            assertEquals(page.getString(R.string.resident_conflict_message, found.label), message)
            SpeechDeviceReport.screenshot("resident-rival-${values["rival"]}-dialog")
            assertFalse("the switch stays off", ResidentListener.enabled(context))
            assertNull("no listener runs", ResidentMonitor.state)
            val open = page.getString(R.string.resident_conflict_open, found.label)
            onMain {
                val button = dialog!!.getButton(AlertDialog.BUTTON_POSITIVE)
                assertEquals(open, button.text.toString())
                button.performClick()
            }
            waitFor("the settings of ${found.label} open") { resumed().contains("$rival/") }
            values["settingsOpened"] = resumed().substringAfter("$rival/").substringBefore(' ').substringBefore('}').substringAfterLast('.')
            SpeechDeviceReport.screenshot("resident-rival-${values["rival"]}-settings")
            shell("input keyevent KEYCODE_BACK")
        }
        values["switchOff"] = !ResidentListener.enabled(context)
        report("resident-rival-${values["rival"]}", values)
    }

    /** How many of `count` spoken default wake words are heard, and how many other sentences wake it by mistake. */
    @Test
    fun wakeWordHits() {
        assumeTrue("not asked for", case == "hits")
        assertEquals(ResidentAvailability.READY, probe().resident)
        val level = WakeSensitivity.of(arguments.getString("level"))
        val count = arguments.getString("count")?.toInt() ?: 20
        val engine = arguments.getString("ttsEngine") ?: MacawSpeech.PACKAGE
        val words = spoken(engine)
        val others = otherSentences(engine)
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
                    val byVoice = IntArray(words[index].size)
                    values["word${index}Millis"] = words[index].joinToString("+") { length(it).toString() }
                    repeat(count) { round ->
                        hits.clear()
                        val voice = round % words[index].size
                        val delay = play(speaker, words[index][voice], hits)
                        when (hits.firstOrNull()) {
                            null -> Unit
                            word -> {
                                heard++
                                byVoice[voice]++
                                delay?.let(delays::add)
                            }
                            else -> mistaken++
                        }
                        reset(hits)
                    }
                    values["word$index"] = "$heard/$count"
                    if (byVoice.size > 1) values["word${index}ByVoice"] = byVoice.joinToString("+")
                    values["word${index}Mistaken"] = mistaken
                    values["word${index}MedianMillis"] = delays.sorted().getOrNull(delays.size / 2)
                    values["word${index}MaxMillis"] = delays.maxOrNull()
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
                values["othersFrom"] = if (others.first().name.startsWith("other")) "pushed" else "engine"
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
        val word = spoken(arguments.getString("ttsEngine") ?: MacawSpeech.PACKAGE).first().first()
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

    /**
     * The default wake words in wake sessions of its own with each `boost:threshold` of `grid` (d is 3-Macaw Speech's
     * default), for choosing the three sensitivities (D15): hits of `count` plays per word and false wakes in [OTHERS].
     */
    @Test
    fun wakeWordTuning() {
        assumeTrue("not asked for", case == "tune")
        assertEquals(ResidentAvailability.READY, probe().resident)
        val count = arguments.getString("count")?.toInt() ?: 10
        val engine = arguments.getString("ttsEngine") ?: MacawSpeech.PACKAGE
        val words = spoken(engine)
        val others = otherSentences(engine)
        val values = linkedMapOf<String, Any?>("count" to count, "engine" to engine.substringAfterLast('.'))
        ActivityScenario.launch<SpeechSettingsActivity>(Intent(context, SpeechSettingsActivity::class.java)).use {
            val bound = CountDownLatch(1)
            var plugin: ISpeechPlugin? = null
            val connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                    plugin = ISpeechPlugin.Stub.asInterface(service)
                    bound.countDown()
                }

                override fun onServiceDisconnected(name: ComponentName?) = Unit
            }
            assertTrue(context.bindService(MacawSpeech.intent(), connection, MacawSpeech.bindFlags()))
            assertTrue("3-Macaw Speech is bound", bound.await(20, TimeUnit.SECONDS))
            val speaker = onMain { VoiceRoundSpeaker(context, arguments.getString("minVolume")?.toInt() ?: 70) }
            try {
                (arguments.getString("grid") ?: "d:d").split(",").forEach { setting ->
                    val (boost, threshold) = setting.split(":").map(String::toFloatOrNull)
                    val hits = CopyOnWriteArrayList<String>()
                    val session = openTuned(plugin!!, boost, threshold, hits)
                    val found = words.mapIndexed { index, files ->
                        files.joinToString("/") { file ->
                            (1..count).count {
                                hits.clear()
                                play(speaker, file, hits)
                                // Past the minimum interval of 1.5 s between two hits.
                                SystemClock.sleep(1_200L)
                                hits.firstOrNull() == ResidentKeywords.DEFAULT[index]
                            }.toString()
                        }
                    }
                    hits.clear()
                    others.forEach { file ->
                        play(speaker, file, emptyList())
                        SystemClock.sleep(SETTLE_MILLIS)
                    }
                    values[setting] = "${found.joinToString("+")} false ${hits.size}"
                    Log.i(TAG, "tune $setting: ${values[setting]}")
                    session.cancel()
                    SystemClock.sleep(1_000L)
                }
            } finally {
                values["volume"] = speaker.described.substringBefore(" ")
                instrumentation.runOnMainSync { speaker.close() }
                context.unbindService(connection)
            }
        }
        report("resident-tune", values)
    }

    private fun openTuned(plugin: ISpeechPlugin, boost: Float?, threshold: Float?, hits: MutableList<String>): ISpeechSession {
        val ready = CountDownLatch(1)
        val options = Bundle().apply {
            putInt(SpeechContract.KEY_CONTRACT_VERSION, SpeechContract.CALL_VERSION_3)
            putBoolean(SpeechOptionKeys.BACKGROUND, true)
            putParcelableArrayList(
                SpeechOptionKeys.KEYWORDS,
                ResidentKeywords.DEFAULT.mapTo(ArrayList()) { word ->
                    Bundle().apply {
                        putString(SpeechOptionKeys.KEYWORD, word)
                        boost?.let { putFloat(SpeechOptionKeys.BOOST, it) }
                        threshold?.let { putFloat(SpeechOptionKeys.THRESHOLD, it) }
                    }
                },
            )
        }
        val wake = object : ISpeechWakeCallback.Stub() {
            override fun onReady(info: Bundle?) = ready.countDown()
            override fun onWake(hit: Bundle?) {
                hits += hit?.getString(SpeechResultKeys.KEYWORD).orEmpty()
            }

            override fun onWarning(warning: Bundle?) = Unit
            override fun onError(error: Bundle?) = Unit
            override fun onEnd(end: Bundle?) = Unit
            override fun onPaused(info: Bundle?) = Unit
            override fun onResumed(info: Bundle?) = Unit
        }
        val session = plugin.openWakeSession(options, wake, null)
        assertTrue("the wake session is ready", ready.await(20, TimeUnit.SECONDS))
        SystemClock.sleep(1_000L)
        return session
    }

    // Helpers

    private fun row(activity: Activity): View =
        checkNotNull(activity.window.decorView.findViewWithTag<View>(ResidentSettingsSection.TAG_RESIDENT)) { "the resident row" }

    private fun summary(scenario: ActivityScenario<SpeechSettingsActivity>): String {
        var text = ""
        scenario.onActivity { activity -> text = views(row(activity)).filterIsInstance<TextView>().joinToString("\n") { it.text } }
        return text
    }

    private fun views(root: View): List<View> =
        listOf(root) + if (root is ViewGroup) (0 until root.childCount).flatMap { views(root.getChildAt(it)) } else emptyList()

    private fun shell(command: String): String {
        val descriptor = instrumentation.uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes().toString(Charsets.UTF_8) }
    }

    private fun resumed(): String = shell("dumpsys activity activities").lineSequence().filter { "ResumedActivity" in it }.joinToString("\n")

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

    /** The default wake words, one or more files each: the pushed recordings of `words`, else spoken by [engine]. */
    private fun spoken(engine: String): List<List<File>> {
        if (arguments.getString("words") == null) return speak(engine, ResidentKeywords.DEFAULT).map(::listOf)
        val pushed = File(context.cacheDir, WORDS).listFiles().orEmpty().sortedBy(File::getName)
        return ResidentKeywords.DEFAULT.indices.map { index ->
            pushed.filter { it.name.startsWith("word$index-") }.also { assertTrue("word $index is pushed", it.isNotEmpty()) }
        }
    }

    /** Sentences that must not wake it: pushed recordings when there are some, else [OTHERS] spoken by [engine]. */
    private fun otherSentences(engine: String): List<File> =
        File(context.cacheDir, WORDS).listFiles().orEmpty().filter { it.name.startsWith("other") }.sortedBy(File::getName)
            .takeIf { arguments.getString("words") != null && it.isNotEmpty() } ?: speak(engine, OTHERS)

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
        const val HIT_WAIT_MILLIS = 2_500L
        const val WORDS = "resident-words"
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
