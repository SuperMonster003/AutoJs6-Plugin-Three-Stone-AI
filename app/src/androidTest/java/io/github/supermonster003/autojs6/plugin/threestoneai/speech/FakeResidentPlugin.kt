package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import android.os.Bundle
import android.os.IBinder
import org.autojs.plugin.speech.api.ISpeechPlugin
import org.autojs.plugin.speech.api.ISpeechSession
import org.autojs.plugin.speech.api.ISpeechSessionCallback
import org.autojs.plugin.speech.api.ISpeechWakeCallback
import org.autojs.plugin.speech.api.SpeechCapabilityKeys
import org.autojs.plugin.speech.api.SpeechContract
import org.autojs.plugin.speech.api.SpeechOptionKeys
import org.autojs.plugin.speech.api.SpeechResultKeys
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** 3-Macaw Speech 1.6.x for the resident listener: answers its capabilities and hands out wake sessions the test drives. */
internal class FakeResidentPlugin : ISpeechPlugin.Stub(), ISpeechPlugin by ISpeechPlugin.Default() {
    /** One answered `openWakeSession`. */
    class Opened(val options: Bundle, val wake: ISpeechWakeCallback, val listen: ISpeechSessionCallback) {
        val cancels = AtomicInteger()
        val keywords: List<String>
            get() = keywordBundles.map { it.getString(SpeechOptionKeys.KEYWORD).orEmpty() }
        val thresholds: List<Float?>
            get() = keywordBundles.map { bundle ->
                SpeechOptionKeys.THRESHOLD.takeIf(bundle::containsKey)?.let(bundle::getFloat)
            }
        private val keywordBundles: List<Bundle>
            @Suppress("DEPRECATION")
            get() = options.getParcelableArrayList<Bundle>(SpeechOptionKeys.KEYWORDS).orEmpty()
    }

    val sessions = CopyOnWriteArrayList<Opened>()
    val last: Opened get() = sessions.last()

    /** When set, `openWakeSession` throws it. */
    @Volatile
    var refusal: RuntimeException? = null

    @Volatile
    var maxContractVersion = 3

    override fun asBinder(): IBinder = this

    override fun getCapabilities(): Bundle = Bundle().apply {
        putInt(SpeechCapabilityKeys.CONTRACT_VERSION, 1)
        putInt(SpeechCapabilityKeys.MAX_CONTRACT_VERSION, maxContractVersion)
        putStringArray(
            SpeechCapabilityKeys.FEATURES,
            (ResidentAvailability.FEATURES + SpeechContract.FEATURE_ASR).toTypedArray(),
        )
        putBoolean(SpeechCapabilityKeys.MICROPHONE_GRANTED, true)
    }

    override fun listModels(query: Bundle?): Bundle = Bundle().apply {
        putParcelableArrayList(SpeechResultKeys.MODELS, arrayListOf(Bundle()))
    }

    override fun openWakeSession(
        options: Bundle?,
        callback: ISpeechWakeCallback?,
        listenCallback: ISpeechSessionCallback?,
    ): ISpeechSession {
        refusal?.let { throw it }
        val opened = Opened(Bundle(options), callback!!, listenCallback!!)
        sessions += opened
        callback.onReady(Bundle())
        return object : ISpeechSession.Stub(), ISpeechSession by ISpeechSession.Default() {
            override fun asBinder(): IBinder = this
            override fun cancel() {
                opened.cancels.incrementAndGet()
            }
        }
    }
}
