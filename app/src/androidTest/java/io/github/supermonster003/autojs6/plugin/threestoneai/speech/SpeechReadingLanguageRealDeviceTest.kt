package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.View
import androidx.test.core.app.ActivityScenario
import io.github.supermonster003.autojs6.plugin.threestoneai.AppLanguage
import io.github.supermonster003.autojs6.plugin.threestoneai.ApplicationSettingsStore
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatActivity
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatUiSettingsStore
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatViewTags
import io.github.supermonster003.autojs6.plugin.threestoneai.MarkdownMessageView
import io.github.supermonster003.autojs6.plugin.threestoneai.R
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ChatTestEnvironment.Companion.composer
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ChatTestEnvironment.Companion.views
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ChatTestEnvironment.Companion.waitUntil
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Roadmap D248 with the phone's real text-to-speech engine: the first speakable sentence of a reply picks the voice,
 * whatever the interface language. Three readings, each with a scripted reply: an English interface reading a
 * Chinese reply aloud while it streams, an Arabic interface reading a Chinese reply from the message menu, and a
 * Chinese interface reading an English reply: Latin letters ask for English first (D249), which the engine takes where
 * it has an English voice (`engineSpeaksEnglish`), else the interface language stays (a Chinese voice then skips the
 * English words). Reads at media volume 0 (some phones refuse the shell's volume command), the volume restored
 * afterwards. The receipt `reading-language` records, per reading, the interface language, the language the engine took
 * and the wall clock window, so the script can match the engine's own `tts_speak_success` events (with the characters
 * and the milliseconds of audio); no reply text is stored.
 */
class SpeechReadingLanguageRealDeviceTest {
    @Test
    fun theReplyPicksItsVoice() {
        ChatTestEnvironment(macaw = null).use { environment ->
            val context = environment.context
            val chat = ChatUiSettingsStore(context)
            val availability = SpeechDeviceProbe.availability(context, chat.load().preferMacawSpeech)
            assumeTrue("No text-to-speech engine", availability.readAloudAvailable)
            val values = linkedMapOf<String, Any?>(
                "engine" to (
                    availability.ttsEnginePackage
                        ?: Settings.Secure.getString(context.contentResolver, "tts_default_synth")
                        ?: "default"
                    ),
            )
            val english = speaksEnglish(context, availability.ttsEnginePackage, values)
            values["engineSpeaksEnglish"] = english
            val readings = listOf(
                Reading("englishUiChineseReply", AppLanguage.ENGLISH, CHINESE, automatic = true, expected = "zh"),
                Reading("arabicUiChineseReply", AppLanguage.ARABIC, CHINESE, automatic = false, expected = "zh"),
                Reading(
                    "chineseUiEnglishReply",
                    AppLanguage.CHINESE_SIMPLIFIED,
                    ENGLISH,
                    automatic = true,
                    expected = if (english == false) "zh" else "en",
                ),
            )
            val audio = context.getSystemService(AudioManager::class.java)
            val volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            try {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
                values["mediaVolume"] = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                for (reading in readings) {
                    ApplicationSettingsStore(context).let { it.save(it.load().copy(language = reading.language)) }
                    chat.save(chat.load().copy(autoReadReplies = reading.automatic))
                    environment.backend.reply = reading.reply
                    environment.backend.chunkDelayMillis = 120L
                    environment.launchChat().use { scenario -> read(environment, scenario, reading, values) }
                }
            } finally {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0)
                values["mediaVolumeRestored"] = audio.getStreamVolume(AudioManager.STREAM_MUSIC) == volume
            }
            SpeechDeviceReport.receipt("reading-language", values)
            readings.forEach { reading ->
                val applied = values["${reading.name}.applied"] as String?
                assertEquals(reading.name, reading.expected, applied?.let { Locale.forLanguageTag(it).language })
            }
        }
    }

    private fun read(
        environment: ChatTestEnvironment,
        scenario: ActivityScenario<ChatActivity>,
        reading: Reading,
        values: MutableMap<String, Any?>,
    ) {
        var interfaceTag = ""
        scenario.onActivity { activity -> interfaceTag = activity.resources.configuration.locales[0].toLanguageTag() }
        val completions = environment.backend.completions
        val startedAt = System.currentTimeMillis()
        scenario.onActivity { activity ->
            composer(activity).setText("question")
            activity.window.decorView.findViewWithTag<View>(ChatViewTags.COMPOSER_SEND).performClick()
        }
        waitUntil("the reply finishes", timeoutMillis = 30_000L) { environment.backend.completions == completions + 1 }
        if (!reading.automatic) {
            scenario.onActivity { activity ->
                views(activity.window.decorView).filterIsInstance<MarkdownMessageView>().last().performLongClick()
            }
            scenario.onActivity { activity ->
                val dialog = activity.messageActionsDialog!!
                val adapter = dialog.listView.adapter
                val wanted = activity.getString(R.string.chat_message_read_aloud)
                val index = (0 until adapter.count).first { adapter.getItem(it).toString() == wanted }
                dialog.listView.performItemClick(null, index, adapter.getItemId(index))
                dialog.dismiss()
            }
        }
        waitUntil("the reading starts") {
            var started = false
            scenario.onActivity { activity ->
                started = activity.readingMessageId != null || activity.firstUtteranceLatencyMillis != null
            }
            started
        }
        waitUntil("the reply is read to the end", timeoutMillis = 60_000L) {
            var id: Long? = 0L
            scenario.onActivity { activity -> id = activity.readingMessageId }
            id == null
        }
        var applied: Locale? = null
        var firstSound: Long? = null
        scenario.onActivity { activity ->
            applied = activity.appliedReadingLanguage
            firstSound = activity.firstUtteranceLatencyMillis
        }
        values["${reading.name}.interface"] = interfaceTag
        values["${reading.name}.applied"] = applied?.toLanguageTag()
        values["${reading.name}.firstSoundMillis"] = firstSound
        values["${reading.name}.startedAt"] = startedAt
        values["${reading.name}.endedAt"] = System.currentTimeMillis()
    }

    /**
     * Whether [engine] (else the default engine) has an English voice; null when it does not start. Records the
     * languages of its installed voices as `engineVoiceLocales`.
     */
    private fun speaksEnglish(context: Context, engine: String?, values: MutableMap<String, Any?>): Boolean? {
        val ready = CountDownLatch(1)
        var status = TextToSpeech.ERROR
        val speech = TextToSpeech(context, { status = it; ready.countDown() }, engine)
        return try {
            if (ready.await(15, TimeUnit.SECONDS) && status == TextToSpeech.SUCCESS) {
                values["engineVoiceLocales"] = runCatching {
                    speech.voices.orEmpty().map { it.locale.toLanguageTag() }.distinct().sorted().joinToString(" ")
                }.getOrNull()
                speech.isLanguageAvailable(Locale.US) >= TextToSpeech.LANG_AVAILABLE
            } else {
                null
            }
        } finally {
            speech.shutdown()
        }
    }

    private class Reading(
        val name: String,
        val language: AppLanguage,
        val reply: List<String>,
        val automatic: Boolean,
        /** The language (ISO 639) the engine should take, D248 and D249. */
        val expected: String,
    )

    private companion object {
        val CHINESE = listOf("今天天气很好。", "我们下午去公园散步吧。")
        val ENGLISH = listOf("The weather is nice today. ", "Let us take a walk in the park.")
    }
}
