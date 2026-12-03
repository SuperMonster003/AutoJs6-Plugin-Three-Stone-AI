package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import org.autojs.plugin.speech.api.ISpeechPlugin
import org.autojs.plugin.speech.api.ISpeechWakeCallback
import org.autojs.plugin.speech.api.SpeechContract
import org.autojs.plugin.speech.api.SpeechErrorCodes
import org.autojs.plugin.speech.api.SpeechOptionKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Rules of the resident listener (roadmap P6-4: D15, D27 - D32, D39, D207, D210, D247, D249). */
class ResidentRulesTest {
    private val xiaoshi = ResidentKeywords.DEFAULT.first()

    // Wake words and sensitivity (D15)

    @Test
    fun `the default wake words are valid`() {
        assertEquals(2, ResidentKeywords.DEFAULT.size)
        assertEquals("Hey Stone", ResidentKeywords.DEFAULT[1])
        assertEquals(4, xiaoshi.length)
        assertTrue(ResidentKeywords.valid(ResidentKeywords.DEFAULT))
    }

    @Test
    fun `wake words are one per line, at most five and without repeats`() {
        assertEquals(listOf("Hey Stone", xiaoshi), ResidentKeywords.parse("  Hey Stone \n\n$xiaoshi\r\n"))
        assertEquals(List(5) { "word $it" }, ResidentKeywords.parse(List(5) { "word $it" }.joinToString("\n")))
        assertNull(ResidentKeywords.parse(List(6) { "word $it" }.joinToString("\n")))
        assertNull(ResidentKeywords.parse(""))
        assertNull(ResidentKeywords.parse(" \n "))
        assertNull(ResidentKeywords.parse("hey stone\nHey Stone"))
        assertEquals(listOf("a".repeat(32)), ResidentKeywords.parse("a".repeat(32)))
        assertNull(ResidentKeywords.parse("a".repeat(33)))
        assertNull(ResidentKeywords.parse("tab\tinside"))
        assertFalse(ResidentKeywords.valid(listOf(" untrimmed")))
        assertFalse(ResidentKeywords.valid(listOf(String(Character.toChars(0x1F600)))))
    }

    @Test
    fun `sensitivity maps to the keyword threshold and medium keeps the default of 3-Macaw Speech`() {
        assertEquals(listOf(0.15f, null, 0.35f), WakeSensitivity.entries.map { it.threshold })
        assertEquals(WakeSensitivity.LOW, WakeSensitivity.of("low"))
        assertEquals(WakeSensitivity.MEDIUM, WakeSensitivity.of("unknown"))
        assertEquals(
            mapOf(SpeechOptionKeys.KEYWORD to "Hey Stone", SpeechOptionKeys.THRESHOLD to 0.15f),
            ResidentRequest.keyword("Hey Stone", WakeSensitivity.HIGH),
        )
        assertEquals(mapOf(SpeechOptionKeys.KEYWORD to "Hey Stone"), ResidentRequest.keyword("Hey Stone", WakeSensitivity.MEDIUM))
    }

    // Wake session (D210)

    @Test
    fun `the wake session is a background one of contract version 3`() {
        assertEquals(
            mapOf(SpeechContract.KEY_CONTRACT_VERSION to SpeechContract.CALL_VERSION_3, SpeechOptionKeys.BACKGROUND to true),
            ResidentRequest.session,
        )
        assertEquals(3, SpeechContract.CALL_VERSION_3)
        assertEquals(
            mapOf(
                SpeechOptionKeys.VAD to true,
                SpeechOptionKeys.SILENCE_END_MILLIS to 1_200L,
                SpeechOptionKeys.MAX_DURATION_MILLIS to 30_000L,
                SpeechOptionKeys.TIMEOUT_MILLIS to 8_000L,
                SpeechOptionKeys.PUNCTUATION to true,
            ),
            ResidentRequest.thenListen,
        )
        // The bundled contract has the callbacks of a background session.
        assertNotNull(ISpeechWakeCallback::class.java.methods.single { it.name == "onPaused" })
        assertNotNull(ISpeechWakeCallback::class.java.methods.single { it.name == "onResumed" })
        assertNotNull(ISpeechPlugin::class.java.methods.single { it.name == "openWakeSession" })
    }

    @Test
    fun `a waiting listener that yielded says so and a round that is still ending keeps its state`() {
        val pauses = ResidentYield()
        assertEquals(ResidentState.WAITING, pauses.shown(ResidentState.WAITING))
        pauses.paused()
        assertEquals(ResidentState.YIELDED, pauses.shown(ResidentState.WAITING))
        listOf(ResidentState.CONNECTING, ResidentState.LISTENING, ResidentState.PAUSED, ResidentState.BLOCKED).forEach { state ->
            assertEquals(state, pauses.shown(state))
        }
        pauses.resumed()
        assertEquals(ResidentState.WAITING, pauses.shown(ResidentState.WAITING))
        pauses.paused()
        pauses.reset()
        assertFalse(pauses.yielded)
    }

    @Test
    fun `the round's text is the end's own text or the joined finals`() {
        assertEquals("two", ResidentRound.text(SpeechContract.REASON_STOPPED, " two ", "one"))
        assertEquals("one", ResidentRound.text(SpeechContract.REASON_STOPPED, " ", "one"))
        assertEquals("one", ResidentRound.text(SpeechContract.REASON_TIMEOUT, null, "one"))
        assertNull(ResidentRound.text(SpeechContract.REASON_TIMEOUT, "", ""))
        assertNull(ResidentRound.text(SpeechContract.REASON_CANCELLED, "text", "text"))
        assertNull(ResidentRound.text(SpeechContract.REASON_ERROR, "text", "text"))
    }

    @Test
    fun `pieces join with a space only between words of scripts that use spaces`() {
        assertEquals("one two", ResidentRound.join("one", "two"))
        assertEquals("One. Two", ResidentRound.join("One.", " Two"))
        assertEquals(xiaoshi + xiaoshi, ResidentRound.join(xiaoshi, xiaoshi))
        assertEquals(xiaoshi + "two", ResidentRound.join(xiaoshi, "two"))
        assertEquals("\u043e\u0434\u0438\u043d \u0434\u0432\u0430", ResidentRound.join("\u043e\u0434\u0438\u043d", "\u0434\u0432\u0430"))
        assertEquals("one", ResidentRound.join("one", "  "))
        assertEquals("one", ResidentRound.join("", "one"))
        assertEquals("", ResidentRound.join("", null))
    }

    // Listening time and power (D39)

    @Test
    fun `turning on starts the listening time`() {
        val now = 1_000_000L
        assertEquals(now + 600_000L, ResidentSettings(duration = ListeningDuration.MINUTES_10).turnedOn(now).deadline)
        assertEquals(now + 1_800_000L, ResidentSettings(duration = ListeningDuration.MINUTES_30).turnedOn(now).deadline)
        assertEquals(now + 3_600_000L, ResidentSettings(duration = ListeningDuration.MINUTES_60).turnedOn(now).deadline)
        // An earlier deadline does not survive turning on without one.
        assertNull(ResidentSettings(duration = ListeningDuration.ALWAYS, deadline = 5L).turnedOn(now).deadline)
    }

    @Test
    fun `another duration counts from now only while the listener is on`() {
        val now = 1_000_000L
        val off = ResidentSettings().withDuration(ListeningDuration.MINUTES_10, enabled = false, now = now)
        assertEquals(ListeningDuration.MINUTES_10, off.duration)
        assertNull(off.deadline)
        val on = off.withDuration(ListeningDuration.MINUTES_30, enabled = true, now = now)
        assertEquals(now + 1_800_000L, on.deadline)
        assertNull(on.withDuration(ListeningDuration.ALWAYS, enabled = true, now = now).deadline)
    }

    @Test
    fun `the gate ends at the deadline, pauses unplugged and listens otherwise`() {
        val timed = ResidentSettings(deadline = 1_000L)
        assertEquals(ResidentGate.LISTEN, ResidentGate.of(timed, 999L, plugged = false))
        assertEquals(ResidentGate.EXPIRED, ResidentGate.of(timed, 1_000L, plugged = true))
        val charging = ResidentSettings(chargingOnly = true)
        assertEquals(ResidentGate.PAUSED, ResidentGate.of(charging, 1L, plugged = false))
        assertEquals(ResidentGate.LISTEN, ResidentGate.of(charging, 1L, plugged = true))
        // The time is over even while it was paused for the power.
        assertEquals(ResidentGate.EXPIRED, ResidentGate.of(charging.copy(deadline = 10L), 20L, plugged = false))
    }

    @Test
    fun `a missed deadline neither resumes nor reminds`() {
        val timed = ResidentSettings(deadline = 1_000L)
        assertEquals(ResidentResume.NOTHING, ResidentResume.of(enabled = false, timed, 10L))
        assertEquals(ResidentResume.NOTHING, ResidentResume.of(enabled = false, timed, 2_000L))
        assertEquals(ResidentResume.RESUME, ResidentResume.of(enabled = true, timed, 999L))
        assertEquals(ResidentResume.TURN_OFF, ResidentResume.of(enabled = true, timed, 1_000L))
        assertEquals(ResidentResume.RESUME, ResidentResume.of(enabled = true, ResidentSettings(), Long.MAX_VALUE))
    }

    @Test
    fun `a restart by the system only reminds while the switch is on and the time runs`() {
        val always = ResidentSettings()
        val timed = ResidentSettings(duration = ListeningDuration.MINUTES_10).turnedOn(1_000L)
        val deadline = checkNotNull(timed.deadline)
        // Commands of a visible screen or of the notification are not restarts.
        assertEquals(ResidentStart.COMMAND, ResidentStart.of(restarted = false, enabled = true, always, 0L))
        assertEquals(ResidentStart.COMMAND, ResidentStart.of(restarted = false, enabled = false, timed, deadline))
        // Ended while it listened: "tap to resume", also with a listening time that still runs.
        assertEquals(ResidentStart.REMIND, ResidentStart.of(restarted = true, enabled = true, always, Long.MAX_VALUE))
        assertEquals(ResidentStart.REMIND, ResidentStart.of(restarted = true, enabled = true, timed, deadline - 1))
        // The listening time ran out meanwhile: turned off without a reminder.
        assertEquals(ResidentStart.TURN_OFF, ResidentStart.of(restarted = true, enabled = true, timed, deadline))
        assertEquals(ResidentStart.TURN_OFF, ResidentStart.of(restarted = true, enabled = true, timed, deadline + 60_000L))
        // Turned off by the user or by the timer: nothing.
        assertEquals(ResidentStart.STOP, ResidentStart.of(restarted = true, enabled = false, always, 0L))
        assertEquals(ResidentStart.STOP, ResidentStart.of(restarted = true, enabled = false, timed, deadline - 1))
        assertEquals(ResidentStart.STOP, ResidentStart.of(restarted = true, enabled = false, timed, deadline + 1))
    }

    @Test
    fun `a listening process ended by the system is noted once on the next visible screen`() {
        val run = ResidentRun(pid = 4_242, startedAt = 10_000L)
        val resume = ResidentResume.RESUME
        // ColorOS 15 records a kill by its memory or power management as SIGNALED (2); low memory, crashes, ANRs as well.
        listOf(2, 3, 4, 5, 6, 9, 13, 14).forEach { reason ->
            assertTrue("$reason", ResidentEnded.of(run, currentPid = 5_000, ProcessExit(reason, 20_000L), resume))
        }
        assertTrue(ResidentEnded.of(run, currentPid = 5_000, ProcessExit(2, run.startedAt), resume))
        // Force stop (10), the user, an update, a permission change, the app's own exit, unknown reasons: no note.
        listOf(0, 1, 7, 8, 10, 11, 12, 15, 16, 99).forEach { reason ->
            assertFalse("$reason", ResidentEnded.of(run, currentPid = 5_000, ProcessExit(reason, 20_000L), resume))
        }
        // The listener stopped normally (no run), or still runs in this process.
        assertFalse(ResidentEnded.of(null, currentPid = 5_000, ProcessExit(2, 20_000L), resume))
        assertFalse(ResidentEnded.of(run, currentPid = run.pid, ProcessExit(2, 20_000L), resume))
        // No record of that process (before Android 11, or dropped), or a record from before it started listening.
        assertFalse(ResidentEnded.of(run, currentPid = 5_000, exit = null, resume))
        assertFalse(ResidentEnded.of(run, currentPid = 5_000, ProcessExit(2, run.startedAt - 1), resume))
        // Turned off by the user or by the timer, or the listening time ran out meanwhile: no note.
        assertFalse(ResidentEnded.of(run, currentPid = 5_000, ProcessExit(2, 20_000L), ResidentResume.NOTHING))
        assertFalse(ResidentEnded.of(run, currentPid = 5_000, ProcessExit(2, 20_000L), ResidentResume.TURN_OFF))
        // A screen resumed without the user (D249): not yet; the note waits with the record for a screen with the user.
        assertFalse(ResidentEnded.of(run, currentPid = 5_000, ProcessExit(2, 20_000L), ResidentResume.WAIT))
    }

    @Test
    fun `a screen resumed without the user waits for the user`() {
        val always = ResidentSettings()
        val timed = ResidentSettings(duration = ListeningDuration.MINUTES_10).turnedOn(1_000L)
        val deadline = checkNotNull(timed.deadline)
        // The chat left on top, recreated behind the lock screen after the system restarted the process (D249): no start.
        assertEquals(ResidentResume.WAIT, ResidentResume.of(enabled = true, always, 0L, present = false))
        assertEquals(ResidentResume.WAIT, ResidentResume.of(enabled = true, timed, deadline - 1, present = false))
        // The same screen once the user unlocked the phone: resumes as before (D30, D247).
        assertEquals(ResidentResume.RESUME, ResidentResume.of(enabled = true, always, 0L, present = true))
        assertEquals(ResidentResume.RESUME, ResidentResume.of(enabled = true, timed, deadline - 1, present = true))
        // A listening time that ran out turns the switch off even without the user (no microphone, as a restart does).
        assertEquals(ResidentResume.TURN_OFF, ResidentResume.of(enabled = true, timed, deadline, present = false))
        // Turned off: nothing, with or without the user.
        assertEquals(ResidentResume.NOTHING, ResidentResume.of(enabled = false, always, 0L, present = false))
        assertEquals(ResidentResume.NOTHING, ResidentResume.of(enabled = false, timed, deadline, present = false))
        // A reboot, an update and the system's restart do not ask for the user: their decisions stay as they were.
        assertEquals(ResidentResume.RESUME, ResidentResume.of(enabled = true, always, 0L))
        assertEquals(ResidentStart.REMIND, ResidentStart.of(restarted = true, enabled = true, always, 0L))
    }

    @Test
    fun `the user is at the phone only with the screen on and unlocked`() {
        assertTrue(UserPresence.of(interactive = true, keyguardLocked = false))
        // The screen off, the lock screen over it, or both.
        assertFalse(UserPresence.of(interactive = false, keyguardLocked = false))
        assertFalse(UserPresence.of(interactive = true, keyguardLocked = true))
        assertFalse(UserPresence.of(interactive = false, keyguardLocked = true))
        // A system service that is missing counts as away.
        assertFalse(UserPresence.of(interactive = null, keyguardLocked = false))
        assertFalse(UserPresence.of(interactive = true, keyguardLocked = null))
        assertFalse(UserPresence.of(interactive = null, keyguardLocked = null))
    }

    // Other apps (D28, D31)

    @Test
    fun `no other listener, one and several`() {
        val own = app("own", "3-Stone AI", "own.Settings")
        val stove = app("stove", "3-Stove Agent", ".speech.ResidentListenerSettings")
        val macaw = app("macaw", "3-Macaw Speech", "macaw.resident.ResidentSettingsAlias")

        assertEquals(emptyList<ResidentListenerApp>(), ResidentListenerApps.others(emptyList(), "own"))
        assertEquals(emptyList<ResidentListenerApp>(), ResidentListenerApps.others(listOf(own), "own"))
        // A relative name belongs to its package.
        assertEquals(
            listOf(app("stove", "3-Stove Agent", "stove.speech.ResidentListenerSettings")),
            ResidentListenerApps.others(listOf(own, stove), "own"),
        )
        assertEquals(
            listOf("3-Macaw Speech", "3-Stove Agent"),
            ResidentListenerApps.others(listOf(stove, own, macaw, stove), "own").map { it.label },
        )
    }

    @Test
    fun `a listener without a usable settings name still counts`() {
        listOf(null, "", "NoPackage", "bad name.Settings", "a/b.Settings").forEach { name ->
            val other = ResidentListenerApps.others(listOf(app("other", "Other", name)), "own").single()
            assertEquals("Other", other.label)
            assertNull(name, other.settingsClass)
        }
    }

    // Failures

    @Test
    fun `error codes become stop reasons`() {
        assertEquals(ResidentStop.MICROPHONE, ResidentStop.of(SpeechErrorCodes.PERMISSION_DENIED))
        assertEquals(ResidentStop.MODEL, ResidentStop.of(SpeechErrorCodes.MODEL_MISSING))
        assertEquals(ResidentStop.KEYWORDS, ResidentStop.of(SpeechErrorCodes.INVALID_OPTIONS))
        assertEquals(ResidentStop.BUSY, ResidentStop.of(SpeechErrorCodes.SESSION_BUSY))
        assertEquals(ResidentStop.OUTDATED, ResidentStop.of(SpeechErrorCodes.FEATURE_UNAVAILABLE))
        assertEquals(ResidentStop.OUTDATED, ResidentStop.of(SpeechErrorCodes.PLUGIN_INCOMPATIBLE))
        assertEquals(ResidentStop.UNAVAILABLE, ResidentStop.of(SpeechErrorCodes.PLUGIN_UNAVAILABLE))
        assertEquals(ResidentStop.ENDED, ResidentStop.of(SpeechErrorCodes.INTERNAL))
        assertEquals(ResidentStop.ENDED, ResidentStop.of(null))
    }

    @Test
    fun `an exception across Binder tells its code`() {
        assertEquals(
            SpeechErrorCodes.SESSION_BUSY,
            ResidentStop.code(IllegalStateException(SpeechErrorCodes.encode(SpeechErrorCodes.SESSION_BUSY, "busy"))),
        )
        assertEquals(SpeechErrorCodes.PLUGIN_UNAVAILABLE, ResidentStop.code(SecurityException("no permission")))
        assertNull(ResidentStop.code(IllegalStateException("something else")))
    }

    @Test
    fun `the refused wake word is named when it is one of ours`() {
        val keywords = listOf(xiaoshi, "Hey Stone", "Hey Stone Two")
        fun message(word: String) = SpeechErrorCodes.encode(
            SpeechErrorCodes.INVALID_OPTIONS,
            "Keyword '$word' cannot be spelled with the model's tokens: the English word 'x' is not in the model's lexicon",
        )
        keywords.forEach { word -> assertEquals(word, ResidentStop.unspellable(message(word), keywords)) }
        assertNull(ResidentStop.unspellable(message("another"), keywords))
        assertNull(ResidentStop.unspellable("INVALID_OPTIONS: keywords is empty", keywords))
        assertNull(ResidentStop.unspellable(null, keywords))
    }

    // Settings file (D210)

    @Test
    fun `settings survive writing and reading`() = withDirectory { directory ->
        val file = ResidentSettingsFile(File(directory, ResidentSettingsFile.NAME))
        assertEquals(ResidentSettings(), file.read())
        val value = ResidentSettings(
            keywords = listOf("Hey Stone", xiaoshi),
            sensitivity = WakeSensitivity.LOW,
            duration = ListeningDuration.MINUTES_30,
            chargingOnly = true,
            deadline = 1_764_500_000_000L,
        )
        file.write(value)
        assertEquals(value, file.read())
        // Replaces the file and leaves nothing else behind.
        assertEquals(value.copy(chargingOnly = false), file.update { it.copy(chargingOnly = false) })
        assertEquals(value.copy(chargingOnly = false), file.read())
        assertEquals(listOf(ResidentSettingsFile.NAME), directory.list()!!.toList())
    }

    @Test
    fun `a damaged or foreign settings file means the defaults`() = withDirectory { directory ->
        val path = File(directory, ResidentSettingsFile.NAME)
        val file = ResidentSettingsFile(path)
        listOf(
            "",
            "not json",
            "[]",
            "{}",
            """{"version":1,"keywords":["a"],"sensitivity":"low"}""",
            """{"version":2,"keywords":[]}""",
            """{"version":2,"keywords":["a","a"]}""",
            "x".repeat(10_000),
        ).forEach { text ->
            path.writeText(text)
            assertEquals(text.take(40), ResidentSettings(), file.read())
        }
        // Unknown choices fall back one by one.
        path.writeText("""{"version":2,"keywords":["Hey Stone"],"sensitivity":"?","duration":"?","deadline":-1}""")
        assertEquals(ResidentSettings(keywords = listOf("Hey Stone")), file.read())
    }

    private fun app(packageName: String, label: String, settings: String?) = ResidentListenerApp(packageName, label, settings)

    private fun withDirectory(block: (File) -> Unit) {
        val directory = Files.createTempDirectory("resident").toFile()
        try {
            block(directory)
        } finally {
            directory.deleteRecursively()
        }
    }
}
