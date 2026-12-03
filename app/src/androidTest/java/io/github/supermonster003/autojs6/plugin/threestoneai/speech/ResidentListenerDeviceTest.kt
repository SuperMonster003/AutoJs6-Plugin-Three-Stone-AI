package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.supermonster003.autojs6.plugin.threestoneai.AppConfiguration
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatActivity
import io.github.supermonster003.autojs6.plugin.threestoneai.R
import io.github.supermonster003.autojs6.plugin.threestoneai.ResidentSettingsSection
import io.github.supermonster003.autojs6.plugin.threestoneai.SpeechSettingsActivity
import org.autojs.plugin.speech.api.SpeechContract
import org.autojs.plugin.speech.api.SpeechErrorCodes
import org.autojs.plugin.speech.api.SpeechOptionKeys
import org.autojs.plugin.speech.api.SpeechResultKeys
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * P6-4 on a device with a scripted 3-Macaw Speech ([FakeResidentPlugin]): the switch is the component state, the
 * conflict with another app's listener, the notification's states, the listening time, the power rule, the resume
 * receiver and the settings alias. No microphone, no sound; the settings file and the switch are restored.
 */
class ResidentListenerDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val testPackage = instrumentation.context.packageName
    private val file = File(context.filesDir, ResidentSettingsFile.NAME)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val plugin = FakeResidentPlugin()
    private var savedFile: ByteArray? = null
    private var savedEnabled = false
    private var prepared = false

    @Before
    fun setUp() {
        // With another app's listener on, this one refuses to start; that switch belongs to the person using the phone.
        assumeTrue("another resident listener is on", ResidentListener.others(context).isEmpty())
        savedFile = file.takeIf(File::exists)?.readBytes()
        savedEnabled = ResidentListener.enabled(context)
        ResidentListener.turnOff(context)
        file.delete()
        waitFor("the listener is off") { ResidentMonitor.state == null && !shown(ResidentNotifications.LISTENING_ID) }
        instrumentation.runOnMainSync { ResidentMonitor.refused(null) }
        ResidentTestHooks.plugin = plugin
        MacawSpeechTestHooks.availability = available(ResidentAvailability.READY)
        prepared = true
    }

    @After
    fun restore() {
        if (!prepared) return
        shell("dumpsys battery reset")
        rival(false)
        instrumentation.runOnMainSync {
            ResidentListener.turnOff(context)
            ResidentRounds.listener = null
            ResidentMonitor.refused(null)
        }
        ResidentTestHooks.plugin = null
        ResidentTestHooks.present = null
        MacawSpeechTestHooks.availability = null
        savedFile?.let(file::writeBytes) ?: file.delete()
        if (savedEnabled) ResidentListener.setEnabled(context, true)
    }

    @Test
    fun theSwitchIsTheComponentState() = launch { scenario ->
        // Turning on asks for it with a system dialog, which only a person answers.
        assumeTrue(
            "the notification permission is not granted",
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
        assertFalse(ResidentListener.enabled(context))
        scenario.onActivity { activity -> row(activity, ResidentSettingsSection.TAG_RESIDENT).performClick() }
        answerTurningOn(scenario)
        waitFor("the switch enables the component") { ResidentListener.enabled(context) }
        awaitState(ResidentState.WAITING)
        assertEquals(1, plugin.sessions.size)
        assertEquals(ResidentKeywords.DEFAULT, plugin.last.keywords)
        assertEquals(listOf(null, null), plugin.last.thresholds)
        assertEquals(SpeechContract.CALL_VERSION_3, plugin.last.options.getInt(SpeechContract.KEY_CONTRACT_VERSION))
        assertTrue(plugin.last.options.getBoolean(SpeechOptionKeys.BACKGROUND))
        val round = plugin.last.options.getBundle(SpeechOptionKeys.THEN_LISTEN)!!
        assertEquals(1_200L, round.getLong(SpeechOptionKeys.SILENCE_END_MILLIS))
        assertEquals(30_000L, round.getLong(SpeechOptionKeys.MAX_DURATION_MILLIS))
        assertEquals(8_000L, round.getLong(SpeechOptionKeys.TIMEOUT_MILLIS))
        assertNotification(R.string.resident_waiting, ResidentKeywords.DEFAULT.first())
        assertTrue(summary(scenario, ResidentSettingsSection.TAG_RESIDENT).contains(ResidentKeywords.DEFAULT.first()))
        SpeechDeviceReport.screenshot("resident-on")

        scenario.onActivity { activity -> row(activity, ResidentSettingsSection.TAG_RESIDENT).performClick() }
        waitFor("the switch disables the component") { !ResidentListener.enabled(context) }
        waitFor("the service stops") { ResidentMonitor.state == null && plugin.last.cancels.get() > 0 }
        waitFor("the notification goes") { !shown(ResidentNotifications.LISTENING_ID) }
        // Turning off leaves no reminder.
        assertFalse(shown(ResidentNotifications.STOPPED_ID))
    }

    @Test
    fun everyMissingPieceDisablesTheSwitchAndSaysWhy() {
        val texts = mapOf(
            ResidentAvailability.MACAW_MISSING to R.string.resident_missing,
            ResidentAvailability.MACAW_UNAVAILABLE to R.string.resident_unavailable,
            ResidentAvailability.MACAW_OUTDATED to R.string.resident_outdated,
            ResidentAvailability.NO_WAKE_MODEL to R.string.resident_no_wake_model,
            ResidentAvailability.NO_RECOGNITION_MODEL to R.string.resident_no_recognition_model,
            ResidentAvailability.MICROPHONE_DENIED to R.string.resident_microphone,
        )
        val macaw = context.packageManager.getLaunchIntentForPackage(MacawSpeech.PACKAGE) != null
        ResidentAvailability.entries.forEach { availability ->
            MacawSpeechTestHooks.availability = available(availability)
            launch { scenario ->
                awaitProbe(scenario, availability)
                scenario.onActivity { activity ->
                    val row = row(activity, ResidentSettingsSection.TAG_RESIDENT)
                    val ready = availability == ResidentAvailability.READY
                    assertEquals(availability.name, ready, row.isEnabled)
                    texts[availability]?.let { text ->
                        assertTrue(availability.name, activity.getString(text) in text(row))
                        row.performClick()
                        assertFalse(availability.name, ResidentListener.enabled(activity))
                    }
                    val open = row(activity, ResidentSettingsSection.TAG_OPEN_MACAW)
                    val offered = macaw && !ready && availability != ResidentAvailability.MACAW_MISSING
                    assertEquals(availability.name, offered, open.visibility == View.VISIBLE)
                }
            }
        }
    }

    @Test
    fun anotherResidentListenerIsNamedAndItsSettingsOpen() {
        rival(true)
        waitFor("the rival is found") { ResidentListener.others(context).isNotEmpty() }
        val found = ResidentListener.others(context).single { it.packageName == testPackage }
        assertEquals(ResidentRivalSettingsActivity::class.java.name, found.settingsClass)
        launch { scenario ->
            val conflict = context(scenario).getString(R.string.resident_conflict, found.label)
            waitFor("the row names the rival") { conflict in summary(scenario, ResidentSettingsSection.TAG_RESIDENT) }
            scenario.onActivity { activity -> row(activity, ResidentSettingsSection.TAG_RESIDENT).performClick() }
            val dialog = awaitDialog(scenario)
            val message = dialog.findViewById<TextView>(android.R.id.message)!!
            assertEquals(context(scenario).getString(R.string.resident_conflict_message, found.label), message.text.toString())
            SpeechDeviceReport.screenshot("resident-conflict")
            assertFalse(ResidentListener.enabled(context))
            assertTrue(plugin.sessions.isEmpty())
            val open = context(scenario).getString(R.string.resident_conflict_open, found.label)
            instrumentation.runOnMainSync {
                val button = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                assertEquals(open, button.text.toString())
                button.performClick()
            }
            waitFor("the rival's settings open") {
                shell("dumpsys activity activities").lineSequence().any { line ->
                    "ResumedActivity" in line && ResidentRivalSettingsActivity::class.java.simpleName in line
                }
            }
        }
        // The rival also stops a listener that is already enabled (for example after an update of the other app).
        ResidentListener.setEnabled(context, true)
        launch {
            instrumentation.runOnMainSync { ResidentListener.start(context) }
            awaitStopped(R.string.resident_stopped_conflict, found.label)
        }
        assertTrue(plugin.sessions.isEmpty())
        assertTrue(ResidentListener.enabled(context))
    }

    @Test
    fun aRivalLeftEnabledDoesNotStartOnAVisibleScreen() {
        rival(true)
        waitFor("the rival is found") { ResidentListener.others(context).isNotEmpty() }
        ResidentListener.setEnabled(context, true)
        launch {
            SystemClock.sleep(1_000L)
            assertTrue(plugin.sessions.isEmpty())
            assertNull(ResidentMonitor.state)
        }
    }

    @Test
    fun aHitListensForOneRoundAndReportsItsText() = turnedOn {
        val heard = CopyOnWriteArrayList<String>()
        instrumentation.runOnMainSync {
            ResidentRounds.listener = object : ResidentRoundListener {
                override fun onWake(keyword: String?) {
                    heard += "wake:$keyword"
                }

                override fun onPartial(text: String) {
                    heard += "partial:$text"
                }

                override fun onRound(text: String?) {
                    heard += "round:$text"
                }
            }
        }
        val session = plugin.last
        session.wake.onWake(Bundle().apply { putString(SpeechResultKeys.KEYWORD, "Hey Stone") })
        awaitState(ResidentState.LISTENING)
        assertNotification(R.string.resident_listening)
        session.listen.onReady(Bundle())
        session.listen.onPartial(result("what"))
        session.listen.onFinal(result("what time"))
        session.listen.onPartial(result("is it"))
        session.listen.onFinal(result("is it"))
        session.listen.onEnd(Bundle().apply { putString(SpeechResultKeys.REASON, SpeechContract.REASON_STOPPED) })
        awaitState(ResidentState.WAITING)
        assertNotification(R.string.resident_waiting, ResidentKeywords.DEFAULT.first())
        assertEquals(
            listOf("wake:Hey Stone", "partial:what", "partial:what time is it", "round:what time is it"),
            heard.toList(),
        )

        // A round without speech reports nothing said, and the session goes on.
        heard.clear()
        session.wake.onWake(Bundle())
        session.listen.onReady(Bundle())
        session.listen.onEnd(Bundle().apply { putString(SpeechResultKeys.REASON, SpeechContract.REASON_TIMEOUT) })
        waitFor("the empty round ends") { "round:null" in heard }
        assertEquals(listOf("wake:null", "round:null"), heard.toList())
        awaitState(ResidentState.WAITING)
        assertEquals(0, session.cancels.get())
    }

    @Test
    fun theNotificationAndTheRowFollowPauses() = turnedOn { scenario ->
        repeat(2) {
            plugin.last.wake.onPaused(Bundle().apply { putString(SpeechResultKeys.REASON, "listen") })
            awaitState(ResidentState.YIELDED)
            assertNotification(R.string.resident_yielded)
            val yielded = context(scenario).getString(R.string.resident_yielded)
            waitFor("the row says so") { yielded in summary(scenario, ResidentSettingsSection.TAG_RESIDENT) }
            plugin.last.wake.onResumed(Bundle().apply { putString(SpeechResultKeys.REASON, "listen") })
            awaitState(ResidentState.WAITING)
            waitFor("the row forgets it") { yielded !in summary(scenario, ResidentSettingsSection.TAG_RESIDENT) }
        }
        assertEquals(1, plugin.sessions.size)
    }

    @Test
    fun wakeWordsAndSensitivityReopenTheSession() = turnedOn { scenario ->
        val first = plugin.last
        scenario.onActivity { activity -> row(activity, ResidentSettingsSection.TAG_KEYWORDS).performClick() }
        val dialog = awaitDialog(scenario)
        instrumentation.runOnMainSync {
            val field = views(dialog.window!!.decorView).filterIsInstance<EditText>().single()
            field.setText("one\none")
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        }
        // Refused in place: repeated words.
        assertTrue(dialog.isShowing)
        assertEquals(1, plugin.sessions.size)
        instrumentation.runOnMainSync {
            views(dialog.window!!.decorView).filterIsInstance<EditText>().single().setText("Hello Stone\n\nHey Stone")
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        }
        waitFor("the session reopens with the new words") { plugin.sessions.size == 2 }
        assertEquals(listOf("Hello Stone", "Hey Stone"), plugin.last.keywords)
        assertTrue(first.cancels.get() > 0)
        assertNotification(R.string.resident_waiting, "Hello Stone")
        assertTrue("Hello Stone, Hey Stone" in summary(scenario, ResidentSettingsSection.TAG_KEYWORDS))

        choose(scenario, ResidentSettingsSection.TAG_SENSITIVITY, WakeSensitivity.HIGH.ordinal)
        waitFor("the session reopens with the new threshold") { plugin.sessions.size == 3 }
        assertEquals(listOf(0.15f, 0.15f), plugin.last.thresholds)
        assertEquals(WakeSensitivity.HIGH, ResidentListener.settings(context).read().sensitivity)
    }

    @Test
    fun aWordThatCannotBeSpelledIsNamed() = turnedOn { scenario ->
        plugin.refusal = IllegalArgumentException(
            SpeechErrorCodes.encode(
                SpeechErrorCodes.INVALID_OPTIONS,
                "Keyword 'Hey Stone' cannot be spelled with the model's tokens: the English word 'x' is not in the lexicon",
            ),
        )
        scenario.onActivity { activity -> ResidentListener.restart(activity) }
        awaitStopped(R.string.resident_stopped_keyword, "Hey Stone")
        // The switch stays on for the next visible screen; the row names the word until the words change.
        assertTrue(ResidentListener.enabled(context))
        val named = context(scenario).getString(R.string.resident_stopped_keyword, "Hey Stone")
        waitFor("the row names it") { named in summary(scenario, ResidentSettingsSection.TAG_KEYWORDS) }
        plugin.refusal = null
        launch { awaitState(ResidentState.WAITING) }
        assertNull(ResidentMonitor.unspellable)
        // Running again withdraws the note.
        waitFor("the note goes") { !shown(ResidentNotifications.STOPPED_ID) }
    }

    @Test
    fun anEndedOrOutdatedSessionStopsWithANote() = turnedOn { scenario ->
        plugin.last.wake.onError(Bundle().apply { putString(SpeechContract.KEY_ERROR_CODE, SpeechErrorCodes.PERMISSION_DENIED) })
        plugin.last.wake.onEnd(Bundle().apply { putString(SpeechResultKeys.REASON, SpeechContract.REASON_ERROR) })
        awaitStopped(R.string.resident_stopped_microphone)
        assertTrue(ResidentListener.enabled(context))
        // 3-Macaw Speech was replaced by an older version meanwhile.
        plugin.maxContractVersion = 2
        scenario.onActivity { activity -> ResidentListener.start(activity) }
        awaitStopped(R.string.resident_stopped_outdated)
        assertEquals(1, plugin.sessions.size)
    }

    @Test
    fun aStartOnItsWayOutlivesTheStop() = turnedOn { scenario ->
        // In one main-thread message the session ends (posted) and a screen starts the service again: the stop comes first.
        scenario.onActivity { activity ->
            plugin.last.wake.onEnd(Bundle().apply { putString(SpeechResultKeys.REASON, SpeechContract.REASON_ERROR) })
            ResidentListener.start(activity)
        }
        waitFor("a new session opens") { plugin.sessions.size == 2 }
        awaitState(ResidentState.WAITING)
        assertNotification(R.string.resident_waiting, ResidentKeywords.DEFAULT.first())
        assertFalse(shown(ResidentNotifications.STOPPED_ID))
    }

    @Test
    fun theListeningTimeTurnsTheSwitchOff() = turnedOn { scenario ->
        choose(scenario, ResidentSettingsSection.TAG_DURATION, ListeningDuration.MINUTES_10.ordinal)
        val deadline = ResidentListener.settings(context).read().deadline
        assertNotNull(deadline)
        val remaining = deadline!! - System.currentTimeMillis()
        assertTrue(remaining.toString(), remaining in 590_000L..600_000L)
        // Another time does not reopen the session.
        assertEquals(1, plugin.sessions.size)
        val until = ResidentNotifications.until(context(scenario), deadline)
        waitFor("the row says when") { until in summary(scenario, ResidentSettingsSection.TAG_RESIDENT) }
        waitFor("the notification says when") {
            !notifications.areNotificationsEnabled() ||
                extras(ResidentNotifications.LISTENING_ID)?.getString(Notification.EXTRA_SUB_TEXT) ==
                ResidentNotifications.until(localized(), deadline)
        }
        ResidentListener.settings(context).update { it.copy(deadline = System.currentTimeMillis() + 1_500L) }
        scenario.onActivity { activity -> ResidentListener.refresh(activity) }
        waitFor("the time is over") { !ResidentListener.enabled(context) && ResidentMonitor.state == null }
        waitFor("the notification goes") { !shown(ResidentNotifications.LISTENING_ID) }
        assertFalse(shown(ResidentNotifications.STOPPED_ID))
        assertFalse(shown(ResidentNotifications.RESUME_ID))
    }

    @Test
    fun onlyWhileChargingPausesUnpluggedAndContinuesPlugged() = turnedOn { scenario ->
        plug()
        scenario.onActivity { activity -> row(activity, ResidentSettingsSection.TAG_CHARGING).performClick() }
        assertTrue(ResidentListener.settings(context).read().chargingOnly)
        awaitState(ResidentState.WAITING)
        assertEquals(1, plugin.sessions.size)
        shell("dumpsys battery unplug")
        awaitState(ResidentState.PAUSED, 20_000L)
        assertTrue(plugin.last.cancels.get() > 0)
        assertNotification(R.string.resident_paused)
        plug()
        awaitState(ResidentState.WAITING, 20_000L)
        assertEquals(2, plugin.sessions.size)

        // Opened from the background without a microphone: waits for a visible screen and says so.
        plugin.last.wake.onWarning(Bundle().apply { putString(SpeechContract.KEY_ERROR_CODE, SpeechErrorCodes.PERMISSION_DENIED) })
        awaitState(ResidentState.BLOCKED)
        assertNotification(R.string.resident_blocked)
        scenario.onActivity { activity -> ResidentListener.resume(activity) }
        awaitState(ResidentState.WAITING)
        assertEquals(3, plugin.sessions.size)
    }

    @Test
    fun theResumeReceiverOnlyReminds() {
        val receiver = ResidentResumeReceiver()
        listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED).forEach { action ->
            instrumentation.runOnMainSync { receiver.onReceive(context, Intent(action)) }
            SystemClock.sleep(300L)
            assertFalse("off: $action", shown(ResidentNotifications.RESUME_ID))

            ResidentListener.setEnabled(context, true)
            instrumentation.runOnMainSync { receiver.onReceive(context, Intent(action)) }
            if (notifications.areNotificationsEnabled()) {
                waitFor("on: $action") { shown(ResidentNotifications.RESUME_ID) }
            }
            assertTrue(plugin.sessions.isEmpty())
            assertNull(ResidentMonitor.state)
            ResidentNotifications.cancelReminders(context)
            waitFor("the reminder goes") { !shown(ResidentNotifications.RESUME_ID) }

            ResidentListener.settings(context).update { it.copy(deadline = System.currentTimeMillis() - 1) }
            instrumentation.runOnMainSync { receiver.onReceive(context, Intent(action)) }
            SystemClock.sleep(300L)
            assertFalse("expired: $action", ResidentListener.enabled(context))
            assertFalse("expired: $action", shown(ResidentNotifications.RESUME_ID))
            file.delete()
        }
        // Any other action does nothing.
        ResidentListener.setEnabled(context, true)
        instrumentation.runOnMainSync { receiver.onReceive(context, Intent(Intent.ACTION_USER_PRESENT)) }
        SystemClock.sleep(300L)
        assertFalse(shown(ResidentNotifications.RESUME_ID))
    }

    @Test
    fun openingTheAppResumesAnEnabledListener() {
        ResidentListener.setEnabled(context, true)
        ResidentNotifications.resume(context)
        ActivityScenario.launch(ChatActivity::class.java).use {
            awaitState(ResidentState.WAITING)
            assertEquals(1, plugin.sessions.size)
            waitFor("the reminder goes") { !shown(ResidentNotifications.RESUME_ID) }
        }
        // It keeps listening after the screen is gone.
        SystemClock.sleep(500L)
        assertEquals(ResidentState.WAITING, ResidentMonitor.state)
        assertEquals(0, plugin.last.cancels.get())
        // One whose time ran out while nothing ran is turned off instead.
        ResidentListener.turnOff(context)
        waitFor("the listener is off") { ResidentMonitor.state == null }
        ResidentListener.setEnabled(context, true)
        ResidentListener.settings(context).update { it.copy(deadline = System.currentTimeMillis() - 1) }
        ActivityScenario.launch(ChatActivity::class.java).use {
            waitFor("the switch is off") { !ResidentListener.enabled(context) }
            assertEquals(1, plugin.sessions.size)
        }
    }

    @Test
    fun aScreenWithoutTheUserLeavesTheReminder() {
        // D249: a screen of this app resumed behind the lock screen, as the chat left on top after the system restarted
        // the process; the hook stands for the lock screen, the window's focus for the user who unlocked the phone.
        listOf(ChatActivity::class.java, SpeechSettingsActivity::class.java).forEach { page ->
            ResidentListener.setEnabled(context, true)
            ResidentNotifications.resume(context, ended = true)
            ResidentTestHooks.present = false
            ActivityScenario.launch(page).use { scenario ->
                SystemClock.sleep(1_500L)
                assertNull(page.simpleName, ResidentMonitor.state)
                assertTrue(page.simpleName, plugin.sessions.isEmpty())
                if (notifications.areNotificationsEnabled()) {
                    assertTrue(page.simpleName, shown(ResidentNotifications.RESUME_ID))
                    assertFalse(page.simpleName, shown(ResidentNotifications.LISTENING_ID))
                }
                ResidentTestHooks.present = null
                scenario.onActivity { activity -> activity.onWindowFocusChanged(true) }
                awaitState(ResidentState.WAITING)
                assertEquals(page.simpleName, 1, plugin.sessions.size)
                waitFor("the reminder goes") { !shown(ResidentNotifications.RESUME_ID) }
            }
            instrumentation.runOnMainSync { ResidentListener.turnOff(context) }
            waitFor("the listener is off") { ResidentMonitor.state == null }
            plugin.sessions.clear()
        }
    }

    @Test
    fun theTurnOffActionTurnsTheSwitchOff() = turnedOn {
        val action = ResidentNotifications.listening(context, ResidentView(ResidentState.WAITING, "Hey Stone")).actions.first()
        action.actionIntent.send()
        waitFor("the switch is off") { !ResidentListener.enabled(context) && ResidentMonitor.state == null }
        waitFor("the notification goes") { !shown(ResidentNotifications.LISTENING_ID) }
    }

    @Test
    fun theSettingsAliasOpensThePageAtTheListener() {
        val intent = Intent().setComponent(ComponentName(context.packageName, ResidentListener.SETTINGS_ALIAS))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // With the chat in the task, as when another app's button opens it; a task whose root is the page itself only
        // comes to the front.
        ActivityScenario.launch(ChatActivity::class.java).use {
            context.startActivity(intent)
            checkAliasPage()
        }
    }

    private fun checkAliasPage() {
        var activity: Activity? = null
        waitFor("the alias opens the page") {
            instrumentation.runOnMainSync {
                activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .firstOrNull { it.intent.component?.className == ResidentListener.SETTINGS_ALIAS }
            }
            activity != null
        }
        val page = activity!!
        assertTrue(page is SpeechSettingsActivity)
        try {
            waitFor("the page shows the listener") {
                var visible = false
                instrumentation.runOnMainSync {
                    val row = page.window.decorView.findViewWithTag<View>(ResidentSettingsSection.TAG_RESIDENT)
                    val scroll = views(page.window.decorView).filterIsInstance<ScrollView>().first()
                    val content = scroll.getChildAt(0)
                    val scrollable = content.height > scroll.height
                    // Scrolled so that the section is at the top, or as far as the page goes.
                    val end = scroll.scrollY >= content.height - scroll.height - 1
                    visible = row != null && row.height > 0 && (!scrollable || end || row.top - scroll.scrollY < row.height * 2)
                }
                visible
            }
            SpeechDeviceReport.screenshot("resident-alias")
        } finally {
            instrumentation.runOnMainSync { page.finish() }
        }
    }

    // Helpers

    private fun available(resident: ResidentAvailability) =
        MacawSpeechAvailability(MacawSpeechStatus.AVAILABLE, contractVersion = 3, resident = resident)

    private fun launch(block: (ActivityScenario<SpeechSettingsActivity>) -> Unit) {
        ActivityScenario.launch<SpeechSettingsActivity>(Intent(context, SpeechSettingsActivity::class.java)).use(block)
    }

    private fun turnedOn(block: (ActivityScenario<SpeechSettingsActivity>) -> Unit) = launch { scenario ->
        scenario.onActivity { activity -> assertTrue(ResidentListener.turnOn(activity)) }
        awaitState(ResidentState.WAITING)
        block(scenario)
    }

    /** Answers what turning on asks: the notification permission (granted beforehand by shell on emulators) and the overlay. */
    private fun answerTurningOn(scenario: ActivityScenario<SpeechSettingsActivity>) {
        if (Settings.canDrawOverlays(context)) return
        val dialog = awaitDialog(scenario)
        val message = dialog.findViewById<TextView>(android.R.id.message)!!
        assertEquals(context(scenario).getString(R.string.resident_overlay_message), message.text.toString())
        SpeechDeviceReport.screenshot("resident-overlay")
        // Asked before the component is enabled.
        assertFalse(ResidentListener.enabled(context))
        instrumentation.runOnMainSync { dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick() }
    }

    private fun choose(scenario: ActivityScenario<SpeechSettingsActivity>, tag: String, index: Int) {
        scenario.onActivity { activity -> row(activity, tag).performClick() }
        val dialog = awaitDialog(scenario)
        instrumentation.runOnMainSync {
            dialog.listView.performItemClick(dialog.listView.getChildAt(index), index, index.toLong())
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        }
        waitFor("the choice dialog closes") { !dialog.isShowing }
    }

    private fun awaitDialog(scenario: ActivityScenario<SpeechSettingsActivity>): AlertDialog {
        var dialog: AlertDialog? = null
        waitFor("a dialog shows") {
            scenario.onActivity { activity -> dialog = activity.resident.dialog?.takeIf { it.isShowing } }
            dialog != null
        }
        return dialog!!
    }

    private fun awaitProbe(scenario: ActivityScenario<SpeechSettingsActivity>, availability: ResidentAvailability) {
        waitFor("the page knows $availability") {
            var known: ResidentAvailability? = null
            scenario.onActivity { activity -> known = activity.resident.availability }
            known == availability
        }
    }

    private fun awaitState(state: ResidentState, timeoutMillis: Long = 10_000L) =
        waitFor("the listener is $state", timeoutMillis) { ResidentMonitor.state == state }

    private fun awaitStopped(text: Int, vararg arguments: Any) {
        waitFor("the listener stops") { ResidentMonitor.state == null && !shown(ResidentNotifications.LISTENING_ID) }
        if (!notifications.areNotificationsEnabled()) return
        val expected = localized().getString(text, *arguments)
        waitFor("the note says why") {
            extras(ResidentNotifications.STOPPED_ID)?.getString(Notification.EXTRA_TEXT).orEmpty().startsWith(expected)
        }
    }

    private fun assertNotification(text: Int, vararg arguments: Any) {
        if (!notifications.areNotificationsEnabled()) return
        val expected = localized().getString(text, *arguments)
        waitFor("the notification says \"$expected\"") {
            extras(ResidentNotifications.LISTENING_ID)?.getString(Notification.EXTRA_TEXT) == expected
        }
    }

    private fun extras(id: Int): Bundle? =
        notifications.activeNotifications.firstOrNull { it.id == id }?.notification?.extras

    private fun shown(id: Int): Boolean = extras(id) != null

    private fun localized(): Context = AppConfiguration.wrap(context)

    private fun context(scenario: ActivityScenario<SpeechSettingsActivity>): Context {
        var result: Context? = null
        scenario.onActivity { activity -> result = activity }
        return result!!
    }

    private fun summary(scenario: ActivityScenario<SpeechSettingsActivity>, tag: String): String {
        var text = ""
        scenario.onActivity { activity -> text = text(row(activity, tag)) }
        return text
    }

    private fun row(activity: Activity, tag: String): View =
        checkNotNull(activity.window.decorView.findViewWithTag<View>(tag)) { tag }

    private fun text(row: View): String = views(row).filterIsInstance<TextView>().joinToString("\n") { it.text }

    private fun views(root: View): List<View> = listOf(root) + if (root is ViewGroup) {
        (0 until root.childCount).flatMap { views(root.getChildAt(it)) }
    } else {
        emptyList()
    }

    private fun result(text: String) = Bundle().apply { putString(SpeechResultKeys.TEXT, text) }

    /** The other app's listener lives in the test APK and switches itself ([ResidentRivalService.Switch]). */
    private fun rival(enabled: Boolean) {
        context.sendBroadcast(
            Intent().setComponent(ComponentName(testPackage, ResidentRivalService.Switch::class.java.name))
                .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                .putExtra(ResidentRivalService.EXTRA_ENABLED, enabled),
        )
        waitFor("the rival is ${if (enabled) "on" else "off"}") {
            ResidentListener.others(context).any { it.packageName == testPackage } == enabled
        }
    }

    private fun plug() {
        // A phone on USB is plugged already; an emulator's charger is simulated. Either way the broadcast follows a change.
        shell("dumpsys battery reset")
        if (!ResidentPower.plugged(context)) shell("dumpsys battery set ac 1")
        waitFor("the device is plugged") { ResidentPower.plugged(context) }
    }

    private fun shell(command: String): String {
        val descriptor = instrumentation.uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes().toString(Charsets.UTF_8) }
    }

    private fun waitFor(what: String, timeoutMillis: Long = 10_000L, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMillis
        while (!condition()) {
            assertTrue("$what (API ${Build.VERSION.SDK_INT}, state ${ResidentMonitor.state})", SystemClock.elapsedRealtime() < deadline)
            SystemClock.sleep(50L)
        }
    }
}
