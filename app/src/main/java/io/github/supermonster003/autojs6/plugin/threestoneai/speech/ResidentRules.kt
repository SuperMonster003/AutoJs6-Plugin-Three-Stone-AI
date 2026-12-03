package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import org.autojs.plugin.speech.api.SpeechContract
import org.autojs.plugin.speech.api.SpeechErrorCodes
import org.autojs.plugin.speech.api.SpeechOptionKeys
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/*
 * Rules of the resident listener (roadmap P6-4, D27 - D32, D39, D210), ported from 3-Stove Agent 1.5.0 (its P17 and P26).
 * Everything here is free of Android types except the exception classes, for unit tests.
 */

/** Wake word sensitivity (roadmap D15, D210): the keyword threshold given to 3-Macaw Speech; medium keeps its default (0.25). */
internal enum class WakeSensitivity(val id: String, val threshold: Float?) {
    HIGH("high", 0.15f), MEDIUM("medium", null), LOW("low", 0.35f);

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

/** Wake words (roadmap D15): one per line in the settings, 1 to 5, each 1 to 32 characters. */
internal object ResidentKeywords {
    const val MAX_KEYWORDS = 5
    const val MAX_CHARACTERS = 32

    /** "Xiao shi xiao shi" (little stone) and "Hey Stone". */
    val DEFAULT = listOf("\u5c0f\u77f3\u5c0f\u77f3", "Hey Stone")

    fun valid(keywords: List<String>): Boolean = keywords.size in 1..MAX_KEYWORDS &&
        keywords.map { it.lowercase(Locale.ROOT) }.distinct().size == keywords.size &&
        keywords.all { keyword ->
            keyword == keyword.trim() && keyword.codePointCount(0, keyword.length) in 1..MAX_CHARACTERS &&
                keyword.none { Character.isISOControl(it) || it.isSurrogate() }
        }

    /** The keywords of the settings field (one per line, blank lines ignored), or null when the list breaks a rule. */
    fun parse(text: String): List<String>? = text.lines().map(String::trim).filter(String::isNotEmpty).takeIf(::valid)
}

/** How long the resident listener stays on once turned on (roadmap D39); it then turns its switch off. */
internal enum class ListeningDuration(val id: String, val minutes: Int?) {
    MINUTES_10("10", 10), MINUTES_30("30", 30), MINUTES_60("60", 60), ALWAYS("always", null);

    /** When a listener turned on at [now] (epoch milliseconds) turns off, or null when it stays on. */
    fun deadline(now: Long): Long? = minutes?.let { now + it * 60_000L }

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: ALWAYS
    }
}

/**
 * Preferences of the resident listener; the switch itself is the component state (roadmap D31). [deadline] (epoch
 * milliseconds, wall clock, so that it holds across a reboot) ends the current listening time: turning the switch on, or
 * choosing another [duration] while it is on, sets it; null keeps the listener on.
 */
internal data class ResidentSettings(
    val keywords: List<String> = ResidentKeywords.DEFAULT,
    val sensitivity: WakeSensitivity = WakeSensitivity.MEDIUM,
    val duration: ListeningDuration = ListeningDuration.ALWAYS,
    val chargingOnly: Boolean = false,
    val deadline: Long? = null,
) {
    init {
        require(ResidentKeywords.valid(keywords))
        require(deadline == null || deadline > 0)
    }

    /** The listening time of a switch turned on at [now]. */
    fun turnedOn(now: Long) = copy(deadline = duration.deadline(now))

    /** Another duration: an enabled listener counts it from [now], a disabled one only remembers it for the next start. */
    fun withDuration(value: ListeningDuration, enabled: Boolean, now: Long) =
        copy(duration = value, deadline = if (enabled) value.deadline(now) else deadline)

    /** The listening time of an enabled listener is over. */
    fun expired(now: Long): Boolean = deadline != null && now >= deadline

    fun encode(): String = JSONObject().apply {
        put("version", VERSION)
        put("keywords", JSONArray(keywords))
        put("sensitivity", sensitivity.id)
        put("duration", duration.id)
        put("chargingOnly", chargingOnly)
        deadline?.let { put("deadline", it) }
    }.toString()

    companion object {
        /** The layout of 3-Stove Agent's file of version 2 (D210). */
        private const val VERSION = 2

        /** A missing, unreadable or invalid file means the defaults. */
        fun decode(text: String?): ResidentSettings = runCatching {
            val json = JSONObject(requireNotNull(text))
            require(json.getInt("version") == VERSION)
            val keywords = json.getJSONArray("keywords").let { array -> (0 until array.length()).map(array::getString) }
            ResidentSettings(
                keywords = keywords,
                sensitivity = WakeSensitivity.of(json.optString("sensitivity")),
                duration = ListeningDuration.of(json.optString("duration")),
                chargingOnly = json.optBoolean("chargingOnly", false),
                deadline = json.optLong("deadline", 0L).takeIf { it > 0 },
            )
        }.getOrDefault(ResidentSettings())
    }
}

/** `files/resident-listener.json`, read fresh for every decision; only the main process uses it (roadmap D210). */
internal class ResidentSettingsFile(private val file: File) {
    fun read(): ResidentSettings = synchronized(LOCK) {
        ResidentSettings.decode(runCatching { file.takeIf { it.length() <= MAX_BYTES }?.readText() }.getOrNull())
    }

    fun write(value: ResidentSettings) = synchronized(LOCK) {
        val staged = File(file.parentFile, file.name + ".tmp")
        staged.writeText(value.encode())
        // A rename replaces the old file on Android; the fallback is for file systems that refuse to.
        if (!staged.renameTo(file)) {
            file.delete()
            check(staged.renameTo(file)) { "The resident listener settings could not be saved" }
        }
    }

    fun update(transform: (ResidentSettings) -> ResidentSettings): ResidentSettings = synchronized(LOCK) {
        transform(read()).also(::write)
    }

    companion object {
        const val NAME = "resident-listener.json"
        private const val MAX_BYTES = 4_096L
        private val LOCK = Any()
    }
}

/**
 * What an enabled resident listener does now (roadmap D39). Every start, every screen that resumes it (D30) and every
 * power change asks this first, so the listening time also ends while the service is not running.
 */
internal enum class ResidentGate {
    /** The listening time is over: turn the switch off and withdraw the ongoing notification; nothing resumes or reminds. */
    EXPIRED,

    /** Only while charging, and unplugged: no wake session (3-Macaw Speech stops recording) until the power comes back. */
    PAUSED,

    LISTEN;

    companion object {
        fun of(settings: ResidentSettings, now: Long, plugged: Boolean): ResidentGate = when {
            settings.expired(now) -> EXPIRED
            settings.chargingOnly && !plugged -> PAUSED
            else -> LISTEN
        }
    }
}

/** D30, D207 with D39, D249: what a visible screen, a reboot or an update does with the switch. */
internal enum class ResidentResume {
    NOTHING, TURN_OFF, RESUME,

    /**
     * A screen of this app resumed without the user (D249): the screen is off or the lock screen still covers it, as when
     * the system restarted the process and recreated the chat left on top behind the lock screen. Nothing changes: no
     * start, "tap to resume" (643) and the record of the last listening process stay, and no note. The screen resumes the
     * listener once the user is there.
     */
    WAIT;

    companion object {
        /**
         * An enabled listener resumes (or, after a reboot or an update, reminds), unless its listening time ran out
         * meanwhile, which turns it off even without the user (it opens no microphone, as a restart or a reboot does).
         * [present] is [UserPresence] of the screen that asks; a reboot, an update and the system's restart pass true.
         */
        fun of(enabled: Boolean, settings: ResidentSettings, now: Long, present: Boolean = true): ResidentResume = when {
            !enabled -> NOTHING
            settings.expired(now) -> TURN_OFF
            !present -> WAIT
            else -> RESUME
        }
    }
}

/**
 * Whether the user is at the phone (D249): the screen is on ([interactive], `PowerManager.isInteractive`) and no lock
 * screen covers it ([keyguardLocked], `KeyguardManager.isKeyguardLocked`); unknown (a missing system service) counts as
 * away. A wake word opens a screen only for a present user (P6-5) and a screen of this app resumes the listener only for
 * one (D249).
 */
internal object UserPresence {
    fun of(interactive: Boolean?, keyguardLocked: Boolean?): Boolean = interactive == true && keyguardLocked == false
}

/**
 * What a start command of [ResidentListenerService] does (roadmap D30, D207, D247). The service is sticky while it runs, so
 * the system restarts it, without an intent, after it ended its process (low memory, a crash). That restart comes from the
 * background, where 3-Macaw Speech cannot open the microphone: an enabled listener only posts "tap to resume" and stops,
 * one whose listening time ran out meanwhile is turned off without a reminder, and one the user turned off stays quiet.
 * A service that was stopped (turned off, timed out, `am force-stop`) is never restarted at all.
 */
internal enum class ResidentStart {
    /** A command from a visible screen of this app or from the notification: run as before. */
    COMMAND,
    REMIND,
    TURN_OFF,
    STOP;

    companion object {
        fun of(restarted: Boolean, enabled: Boolean, settings: ResidentSettings, now: Long): ResidentStart = when {
            !restarted -> COMMAND
            else -> when (ResidentResume.of(enabled, settings, now)) {
                ResidentResume.RESUME, ResidentResume.WAIT -> REMIND
                ResidentResume.TURN_OFF -> TURN_OFF
                ResidentResume.NOTHING -> STOP
            }
        }
    }
}

/** The last listening process of [ResidentListenerService]: written when it starts listening, cleared when it stops (D247). */
internal data class ResidentRun(val pid: Int, val startedAt: Long)

/** How a process of this app ended: `ApplicationExitInfo.getReason` and `getTimestamp` (API 30+). */
internal data class ProcessExit(val reason: Int, val timestamp: Long)

/**
 * Some systems (ColorOS 15) never restart a sticky service after they ended its process, so "tap to resume" does not
 * appear (D247). The next visible screen of this app resumes the listener as usual (D30) and, when the listening process
 * was ended by the system rather than by the user, says so once.
 */
internal object ResidentEnded {
    /**
     * `ApplicationExitInfo.REASON_*` that mean the system ended the process: SIGNALED (2, a kill by the system's memory or
     * power management, ColorOS 15), LOW_MEMORY (3), CRASH (4), CRASH_NATIVE (5), ANR (6), EXCESSIVE_RESOURCE_USAGE (9),
     * OTHER (13), FREEZER (14). Not: UNKNOWN (0), EXIT_SELF (1), INITIALIZATION_FAILURE (7), PERMISSION_CHANGE (8),
     * USER_REQUESTED (10, force stop), USER_STOPPED (11), DEPENDENCY_DIED (12), PACKAGE_STATE_CHANGE (15),
     * PACKAGE_UPDATED (16).
     */
    private val BY_SYSTEM = setOf(2, 3, 4, 5, 6, 9, 13, 14)

    /**
     * True for the one-time note: the listener resumes now, the last listening process is not this one, and it ended,
     * after it started listening, for a reason of the system. A stop by the user, the end of the listening time or a
     * force stop never notes.
     */
    fun of(run: ResidentRun?, currentPid: Int, exit: ProcessExit?, resume: ResidentResume): Boolean =
        resume == ResidentResume.RESUME && run != null && run.pid != currentPid && exit != null &&
            exit.timestamp >= run.startedAt && exit.reason in BY_SYSTEM
}

/** Why the resident listener switch is usable or not (roadmap D27, D203, D210); the settings row names the first missing piece. */
internal enum class ResidentAvailability {
    MACAW_MISSING,

    /** Installed, but its speech service cannot be bound (no AutoJs6) or did not answer. */
    MACAW_UNAVAILABLE,

    /** Older than 1.6.0: no contract version 3, or no `kws`, streaming recognition or `speechBackgroundWake` in it. */
    MACAW_OUTDATED,

    NO_WAKE_MODEL,
    NO_RECOGNITION_MODEL,
    MICROPHONE_DENIED,
    READY;

    companion object {
        /** The features the background wake session and its dictation round need (D210). */
        val FEATURES = setOf(
            SpeechContract.FEATURE_ASR_STREAMING,
            SpeechContract.FEATURE_KWS,
            SpeechContract.FEATURE_BACKGROUND_WAKE,
        )

        /** From the [agreed] contract version and the [features] which that version grants. */
        fun of(probe: MacawSpeechProbe, agreed: Int, features: Set<String>): ResidentAvailability = when {
            !probe.installed -> MACAW_MISSING
            !probe.bound -> MACAW_UNAVAILABLE
            agreed < SpeechContract.CALL_VERSION_3 || !features.containsAll(FEATURES) -> MACAW_OUTDATED
            probe.wakeModels <= 0 -> NO_WAKE_MODEL
            probe.recognitionModels <= 0 -> NO_RECOGNITION_MODEL
            !probe.microphoneGranted -> MICROPHONE_DENIED
            else -> READY
        }
    }
}

/** What the running resident listener shows in its notification and in the settings. */
internal enum class ResidentState {
    CONNECTING,
    WAITING,

    /** After a hit, until its dictation round ends. */
    LISTENING,

    /** A conversation without a screen waits for its reply (P6-5). */
    THINKING,

    /** A conversation without a screen reads its reply (P6-5). */
    SPEAKING,

    /** Unplugged with "only while charging". */
    PAUSED,

    /** The wake session waits for a visible screen: Android gave 3-Macaw Speech no microphone in the background. */
    BLOCKED,

    /** The background wake session gave the microphone to another dictation and resumes after it. */
    YIELDED,
}

/**
 * Pauses of the background wake session, on the service's main thread: 3-Macaw Speech reports paused once another
 * dictation takes the microphone and at most one resumed after it. [shown] is what the notification and the settings
 * say: a waiting listener that yielded says so; a dictation round that is still ending keeps its own state, since its
 * end and the pause may arrive in either order.
 */
internal class ResidentYield {
    var yielded = false
        private set

    fun paused() {
        yielded = true
    }

    fun resumed() {
        yielded = false
    }

    /** A new or dropped wake session starts unpaused. */
    fun reset() = resumed()

    fun shown(state: ResidentState): ResidentState =
        if (yielded && state == ResidentState.WAITING) ResidentState.YIELDED else state
}

/** What the resident listener's notification and settings row show. */
internal data class ResidentView(
    val state: ResidentState,
    val keyword: String,
    /** When the listening time ends (D39). */
    val deadline: Long? = null,
    /** Why the last sentence was not answered (P6-5). */
    val note: WakeNote? = null,
    /** The conversation "Open" goes to: the one in progress or the one the next wake word continues. */
    val conversationId: String? = null,
) {
    /** A round, a reply or its reading is in progress: "Stop" ends it instead of turning the listener off. */
    val conversing: Boolean
        get() = state == ResidentState.LISTENING || state == ResidentState.THINKING || state == ResidentState.SPEAKING

    companion object {
        /** The conversation's phase counts before the state of the wake session, which keeps waiting meanwhile (D212). */
        fun state(session: ResidentState, phase: VoicePhase): ResidentState = when (phase) {
            VoicePhase.THINKING -> ResidentState.THINKING
            VoicePhase.SPEAKING -> ResidentState.SPEAKING
            VoicePhase.LISTENING -> ResidentState.LISTENING
            VoicePhase.IDLE -> session
        }
    }
}

/** Why a running resident listener stopped; the switch stays on and the next visible start retries. */
internal enum class ResidentStop {
    CONFLICT, UNAVAILABLE, OUTDATED, MICROPHONE, MODEL, KEYWORDS, BUSY, ENDED;

    companion object {
        /** A speech contract error code of an exception or an error event. */
        fun of(code: String?): ResidentStop = when (code) {
            SpeechErrorCodes.PERMISSION_DENIED -> MICROPHONE
            SpeechErrorCodes.MODEL_MISSING -> MODEL
            SpeechErrorCodes.INVALID_OPTIONS -> KEYWORDS
            SpeechErrorCodes.SESSION_BUSY -> BUSY
            SpeechErrorCodes.PLUGIN_INCOMPATIBLE, SpeechErrorCodes.FEATURE_UNAVAILABLE -> OUTDATED
            SpeechErrorCodes.PLUGIN_UNAVAILABLE, SpeechErrorCodes.PLUGIN_DISABLED -> UNAVAILABLE
            else -> ENDED
        }

        /** The code of an exception thrown across Binder (`CODE: detail`), or null. */
        fun code(error: Throwable): String? = when (error) {
            is SecurityException, is android.os.RemoteException -> SpeechErrorCodes.PLUGIN_UNAVAILABLE
            else -> SpeechErrorCodes.decode(error.message)?.first
        }

        /**
         * The wake word that 3-Macaw Speech could not spell in its model's tokens: it refuses the whole session for one
         * word (`INVALID_OPTIONS: Keyword '<word>' cannot be spelled ...`), so the settings name that word. Only a word
         * of [keywords] counts, since the message is foreign text.
         */
        fun unspellable(message: String?, keywords: List<String>): String? {
            val rest = message?.substringAfter(KEYWORD_PREFIX, missingDelimiterValue = "") ?: return null
            return keywords.firstOrNull { keyword -> rest.startsWith("$keyword'") }
        }

        private const val KEYWORD_PREFIX = "Keyword '"
    }
}

/** Another app whose resident listener is on (roadmap D28, D31); [settingsClass] is the activity its meta-data names, when valid. */
internal data class ResidentListenerApp(val packageName: String, val label: String, val settingsClass: String?)

internal object ResidentListenerApps {
    /** The other apps, one entry each, sorted by label; a relative class name (".Settings") is resolved against the package. */
    fun others(found: List<ResidentListenerApp>, ownPackage: String): List<ResidentListenerApp> = found
        .filter { it.packageName != ownPackage }
        .distinctBy { it.packageName }
        .map { app ->
            app.copy(
                settingsClass = app.settingsClass?.trim()
                    ?.let { name -> if (name.startsWith(".")) app.packageName + name else name }
                    ?.takeIf { it.matches(CLASS_NAME) },
            )
        }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })

    private val CLASS_NAME = Regex("[A-Za-z_][A-Za-z0-9_]*(?:\\.[A-Za-z_$][A-Za-z0-9_$]*)+")
}

/** The wake session request (roadmap D210) as plain values; the service turns them into Bundles. */
internal object ResidentRequest {
    const val SILENCE_END_MILLIS = 1_200L
    const val MAX_DURATION_MILLIS = 30_000L

    /** No speech for this long after the hit ends the round without text. */
    const val TIMEOUT_MILLIS = 8_000L

    /** A background session of contract version 3: it yields to every other dictation and resumes after it. */
    val session: Map<String, Any> = linkedMapOf(
        SpeechContract.KEY_CONTRACT_VERSION to SpeechContract.CALL_VERSION_3,
        SpeechOptionKeys.BACKGROUND to true,
    )

    fun keyword(keyword: String, sensitivity: WakeSensitivity): Map<String, Any> = buildMap {
        put(SpeechOptionKeys.KEYWORD, keyword)
        sensitivity.threshold?.let { put(SpeechOptionKeys.THRESHOLD, it) }
    }

    val thenListen: Map<String, Any> = linkedMapOf(
        SpeechOptionKeys.VAD to true,
        SpeechOptionKeys.SILENCE_END_MILLIS to SILENCE_END_MILLIS,
        SpeechOptionKeys.MAX_DURATION_MILLIS to MAX_DURATION_MILLIS,
        SpeechOptionKeys.TIMEOUT_MILLIS to TIMEOUT_MILLIS,
        SpeechOptionKeys.PUNCTUATION to true,
    )
}

/** The text of the dictation round after a hit (roadmap D210, D211). */
internal object ResidentRound {
    /** Joins recognized pieces: a space only between words of scripts that use spaces, never around CJK text. */
    fun join(previous: String, next: String?): String {
        val tail = next?.trim().orEmpty()
        if (tail.isEmpty()) return previous
        if (previous.isEmpty()) return tail
        val first = tail.codePointAt(0)
        val last = previous.codePointBefore(previous.length)
        // "Hello." + "again": a space follows ASCII punctuation too.
        val afterPunctuation = last < 0x80 && !Character.isWhitespace(last) && first < 0x80 && Character.isLetterOrDigit(first)
        return if (afterPunctuation || DictationInsertion.joinsWithSpace(last, first)) "$previous $tail" else previous + tail
    }

    /** The round's text: the end event's own text, else the joined finals; nothing for a cancelled or failed round. */
    fun text(reason: String?, text: String?, finals: String): String? = when (reason) {
        SpeechContract.REASON_CANCELLED, SpeechContract.REASON_ERROR -> null
        else -> text?.trim()?.takeIf(String::isNotEmpty) ?: finals.trim().takeIf(String::isNotEmpty)
    }
}
