package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.supermonster003.autojs6.plugin.threestoneai.AppConfiguration
import io.github.supermonster003.autojs6.plugin.threestoneai.AutoJs6HostSettingsClient
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatActivity
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatMessage
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatMessageStatus
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatViewTags
import io.github.supermonster003.autojs6.plugin.threestoneai.ConversationHistoryStore
import io.github.supermonster003.autojs6.plugin.threestoneai.ConversationNavigation
import io.github.supermonster003.autojs6.plugin.threestoneai.ConversationTargetSnapshot
import io.github.supermonster003.autojs6.plugin.threestoneai.R
import io.github.supermonster003.autojs6.plugin.threestoneai.SpeechSettingsActivity
import io.github.supermonster003.autojs6.plugin.threestoneai.StoredConversation
import io.github.supermonster003.autojs6.plugin.threestoneai.ThreeStoneAiApplication
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ChatTestEnvironment.Companion.composer
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ChatTestEnvironment.Companion.mic
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ChatTestEnvironment.Companion.showsText
import org.autojs.plugin.speech.api.SpeechContract
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * P6-5 on a device with a scripted 3-Macaw Speech, a scripted target and a silent speech engine: what follows a wake
 * word without a screen (locked, or no permission to open one) and in the chat, the interruption and the loudspeaker
 * rule, the chat taking over, giving up, the notification and its public version, and the idle engine (Q101). No
 * microphone and no sound; the settings file, the switch and the conversations are restored.
 */
class ResidentConversationDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val application = context.applicationContext as ThreeStoneAiApplication
    private val history = ConversationHistoryStore(context)
    private val file = File(context.filesDir, ResidentSettingsFile.NAME)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val plugin = FakeResidentPlugin()
    private val source = FakeLiveDictationSource()
    private lateinit var environment: ChatTestEnvironment
    private var existing = emptySet<String>()
    private var savedFile: ByteArray? = null
    private var savedEnabled = false
    private var savedSelected: ConversationTargetSnapshot? = null
    private var prepared = false

    private val backend get() = environment.backend
    private val session get() = plugin.last

    @Before
    fun setUp() {
        // With another app's listener on, this one refuses to start; that switch belongs to the person using the phone.
        assumeTrue("another resident listener is on", ResidentListener.others(context).isEmpty())
        existing = history.loadAll().map(StoredConversation::id).toSet()
        savedFile = file.takeIf(File::exists)?.readBytes()
        savedEnabled = ResidentListener.enabled(context)
        ResidentListener.turnOff(context)
        file.delete()
        waitFor("the listener is off") { ResidentMonitor.state == null && shown() == null }
        environment = ChatTestEnvironment(
            macaw = MacawSpeechAvailability(
                MacawSpeechStatus.AVAILABLE,
                contractVersion = 3,
                resident = ResidentAvailability.READY,
            ),
        )
        backend.reply = listOf("It is ten. ", "Anything else?")
        MacawSpeechTestHooks.source = source
        SpeechDeviceProbe.stateOverride = SpeechDeviceState(
            macawRecognizer = false,
            anyRecognizer = true,
            macawTtsEngine = false,
            anyTtsEngine = true,
        )
        FakeSpeechEngine.install()
        ResidentTestHooks.plugin = plugin
        ResidentTestHooks.unlocked = false
        ResidentTestHooks.overlay = true
        instrumentation.runOnMainSync {
            ResidentMonitor.refused(null)
            WakeInbox.continuity.forget()
            WakeInbox.waiting = null
            savedSelected = WakeInbox.selected
            WakeInbox.selected = ConversationTargetSnapshot.from(backend.target)
        }
        prepared = true
    }

    @After
    fun restore() {
        if (!prepared) return
        backend.release()
        instrumentation.runOnMainSync {
            ResidentListener.turnOff(context)
            ResidentMonitor.refused(null)
            chats().forEach(ChatActivity::finish)
        }
        waitFor("the listener stops") { ResidentMonitor.state == null }
        ResidentTestHooks.plugin = null
        ResidentTestHooks.unlocked = null
        ResidentTestHooks.overlay = null
        ResidentTestHooks.engineIdleMillis = null
        FakeSpeechEngine.uninstall()
        environment.close()
        instrumentation.runOnMainSync {
            WakeInbox.continuity.forget()
            WakeInbox.selected = savedSelected
        }
        savedFile?.let(file::writeBytes) ?: file.delete()
        if (savedEnabled) ResidentListener.setEnabled(context, true)
    }

    // Without a screen

    @Test
    fun aSentenceIsAnsweredWithoutAScreenAndTheNextOneContinuesIt() = listening {
        backend.pauseBeforeReply = true
        FakeSpeechEngine.hold = true
        session.hit()
        awaitState(ResidentState.LISTENING)
        assertText(R.string.resident_listening)
        session.partial("what")
        session.end("what time is it")
        awaitState(ResidentState.THINKING)
        assertText(R.string.resident_thinking)
        backend.continueReply()
        awaitState(ResidentState.SPEAKING)
        assertText(R.string.resident_speaking)
        val first = created().single()
        assertEquals(listOf("what time is it"), first.messages.take(1).map(ChatMessage::text))
        SpeechDeviceReport.screenshot("resident-background")
        FakeSpeechEngine.release()
        awaitState(ResidentState.WAITING)
        assertText(R.string.resident_waiting, ResidentKeywords.DEFAULT.first())
        assertEquals(listOf("It is ten.", "Anything else?"), FakeSpeechEngine.spokenTexts().map(String::trim))
        assertMessages(first.id, "what time is it", REPLY)
        assertEquals(backend.target.targetId, created().single().target?.targetId)
        assertTrue("No screen opened", chats().isEmpty())

        // Within five minutes the next wake word goes on in the same conversation, with its history.
        backend.pauseBeforeReply = false
        FakeSpeechEngine.hold = false
        say("and in Tokyo")
        waitFor("the second answer is read") { backend.completions == 2 && ResidentMonitor.state == ResidentState.WAITING }
        assertEquals(listOf("what time is it", "and in Tokyo"), backend.prompts.toList())
        assertEquals(listOf("what time is it", REPLY), backend.histories.last())
        assertMessages(first.id, "what time is it", REPLY, "and in Tokyo", REPLY)
        assertEquals(1, created().size)

        // Afterwards a new one begins.
        instrumentation.runOnMainSync { WakeInbox.continuity.forget() }
        say("something new")
        waitFor("the third answer is read") { backend.completions == 3 && ResidentMonitor.state == ResidentState.WAITING }
        assertEquals(emptyList<String>(), backend.histories.last())
        assertEquals(2, created().size)

        // A round in which nothing is said sends nothing.
        session.hit()
        awaitState(ResidentState.LISTENING)
        session.end(null)
        awaitState(ResidentState.WAITING)
        assertEquals(3, backend.prompts.size)
        assertEquals("One wake session all along", 1, plugin.sessions.size)
    }

    @Test
    fun unlockedWithoutThePermissionToOpenAScreenItIsAnsweredWithoutOne() = listening {
        ResidentTestHooks.unlocked = true
        ResidentTestHooks.overlay = false
        say("what time is it")
        waitFor("the answer is read") { backend.completions == 1 && ResidentMonitor.state == ResidentState.WAITING }
        assertTrue("No screen opened", chats().isEmpty())
        assertEquals(listOf("It is ten.", "Anything else?"), FakeSpeechEngine.spokenTexts().map(String::trim))
    }

    @Test
    fun aWakeWordInterruptsTheThinkingAndTheReading() = listening {
        backend.pauseBeforeReply = true
        say("first")
        awaitState(ResidentState.THINKING)
        session.hit()
        awaitState(ResidentState.LISTENING)
        waitFor("the first reply is stopped") { statuses().last() == ChatMessageStatus.STOPPED }
        session.end("second")
        awaitState(ResidentState.THINKING)
        assertEquals(listOf("first", "second"), backend.prompts.toList())
        assertEquals("The interrupted conversation goes on", 1, created().size)

        // While the answer is read, and still generated.
        FakeSpeechEngine.hold = true
        backend.hold = true
        backend.continueReply()
        awaitState(ResidentState.SPEAKING)
        val stops = FakeSpeechEngine.engines.single().stops
        session.hit()
        awaitState(ResidentState.LISTENING)
        assertTrue("The reading stops", FakeSpeechEngine.engines.single().stops > stops)
        waitFor("the second reply is stopped") { statuses().last() == ChatMessageStatus.STOPPED }
        backend.hold = false
        FakeSpeechEngine.hold = false
        backend.pauseBeforeReply = false
        session.end("third")
        waitFor("the third answer is read") { backend.completions == 1 && ResidentMonitor.state == ResidentState.WAITING }
        assertEquals(listOf("first", "second", "third"), backend.prompts.toList())
        assertEquals(
            listOf(
                ChatMessageStatus.COMPLETE, ChatMessageStatus.STOPPED,
                ChatMessageStatus.COMPLETE, ChatMessageStatus.STOPPED,
                ChatMessageStatus.COMPLETE, ChatMessageStatus.COMPLETE,
            ),
            statuses(),
        )
        assertTrue("No round was dropped", session.finishes.isEmpty())
    }

    @Test
    fun aWakeWordThatTheAnswerItselfSaysIsIgnored() = listening {
        backend.reply = listOf("Just say hey, stone to wake me. ", "I answer then.")
        FakeSpeechEngine.hold = true
        say("how do I wake you")
        awaitState(ResidentState.SPEAKING)
        val engine = FakeSpeechEngine.engines.single()
        val stops = engine.stops
        session.hit()
        waitFor("the round is dropped") { session.finishes.toList() == listOf(true) }
        SystemClock.sleep(300L)
        assertEquals(ResidentState.SPEAKING, ResidentMonitor.state)
        assertEquals(stops, engine.stops)

        // A sentence that does not say it: the same hit interrupts, once the last one is a moment past.
        FakeSpeechEngine.utteranceMillis = 20_000L
        FakeSpeechEngine.release()
        waitFor("the second sentence is read") { engine.spoken.size == 2 }
        SystemClock.sleep(WakeEcho.GRACE_MILLIS + 500L)
        session.hit()
        awaitState(ResidentState.LISTENING)
        assertTrue(engine.stops > stops)
        session.end(null)
        awaitState(ResidentState.WAITING)
        assertEquals(1, backend.prompts.size)
    }

    @Test
    fun aChatThatOpensTakesTheAnswerOver() = listening {
        backend.hold = true
        FakeSpeechEngine.hold = true
        say("what time is it")
        awaitState(ResidentState.SPEAKING)
        val id = created().single().id
        val engine = FakeSpeechEngine.engines.single()
        val stops = engine.stops
        ActivityScenario.launch<ChatActivity>(
            Intent(context, ChatActivity::class.java).putExtra(ConversationNavigation.EXTRA_CONVERSATION_ID, id),
        ).use { scenario ->
            awaitState(ResidentState.WAITING)
            assertTrue("The reading without a screen stops", engine.stops > stops)
            waitFor("the chat shows the reply") {
                var generating = false
                scenario.onActivity { activity -> generating = activity.conversationIdForTest == id && activity.generatingForTest }
                generating
            }
            backend.release()
            waitFor("the chat completes the reply") {
                var complete = false
                scenario.onActivity { activity ->
                    complete = activity.messagesForTest.lastOrNull()?.status == ChatMessageStatus.COMPLETE
                }
                complete
            }
            scenario.onActivity { activity -> assertTrue(showsText(activity, "what time is it")) }
            // The chat's own hit continues this conversation; nothing more is read without a screen.
            assertEquals(1, FakeSpeechEngine.engines.count { !it.shutDown && it.spoken.isNotEmpty() })
        }
        assertMessages(id, "what time is it", REPLY)
    }

    @Test
    fun nothingIsSentWhileAnotherReplyIsGeneratedOrWithoutATarget() = listening {
        // A reply of the chat that goes on after it was left (D86).
        backend.hold = true
        environment.launchChat().use { scenario ->
            send(scenario, "a long one")
            waitFor("the reply is generated") { backend.prompts.size == 1 }
            scenario.moveToState(Lifecycle.State.CREATED)
            say("what time is it")
            awaitState(ResidentState.WAITING)
            waitFor("the notification says why") { ResidentMonitor.note == WakeNote.BUSY }
            assertNote(R.string.resident_note_busy)
            assertEquals(listOf("a long one"), backend.prompts.toList())
            backend.release()
            waitFor("the first reply ends") { backend.completions == 1 }
        }
        backend.hold = false
        // The next hit clears the note, and the target is looked at again.
        backend.available = false
        session.hit()
        waitFor("the note goes") { ResidentMonitor.note == null }
        session.end("what time is it")
        waitFor("the notification says why") { ResidentMonitor.note == WakeNote.NO_TARGET }
        assertNote(R.string.resident_note_no_target)
        assertEquals(1, backend.prompts.size)

        backend.available = true
        backend.failNext = true
        say("what time is it")
        waitFor("the notification says why") { ResidentMonitor.note == WakeNote.FAILED }
        assertNote(R.string.resident_note_failed)
        assertEquals(ChatMessageStatus.FAILED, statuses().last())
        awaitState(ResidentState.WAITING)
        say("and again")
        waitFor("the answer is read") { backend.completions >= 3 && ResidentMonitor.state == ResidentState.WAITING }
        assertNull(ResidentMonitor.note)
    }

    // The notification

    @Test
    fun theNotificationStopsTheTurnAndShowsNoText() = listening {
        assumeTrue("notifications are off", notifications.areNotificationsEnabled())
        assertActions(R.string.resident_turn_off, R.string.resident_open)
        assertPublic(R.string.resident_waiting_public)

        // "Stop" while it listens drops the round.
        session.hit()
        awaitState(ResidentState.LISTENING)
        session.partial(SECRET)
        assertActions(R.string.resident_stop, R.string.resident_open)
        assertPublic(R.string.resident_listening)
        assertSilent()
        tap(0)
        waitFor("the round is dropped") { session.finishes.toList() == listOf(true) }
        awaitState(ResidentState.WAITING)
        assertTrue(backend.prompts.isEmpty())

        // While it waits for the answer, and while it reads it, "Stop" ends the turn and the listener goes on.
        backend.reply = listOf("$ANSWER. ", "More.")
        backend.pauseBeforeReply = true
        say(SECRET)
        awaitState(ResidentState.THINKING)
        assertActions(R.string.resident_stop, R.string.resident_open)
        assertPublic(R.string.resident_thinking)
        assertSilent()
        tap(0)
        awaitState(ResidentState.WAITING)
        waitFor("the reply is stopped") { statuses().last() == ChatMessageStatus.STOPPED }
        assertNull(ResidentMonitor.note)

        backend.pauseBeforeReply = false
        FakeSpeechEngine.hold = true
        say(SECRET)
        awaitState(ResidentState.SPEAKING)
        assertActions(R.string.resident_stop, R.string.resident_open)
        assertPublic(R.string.resident_speaking)
        assertSilent()
        val engine = FakeSpeechEngine.engines.last()
        val stops = engine.stops
        tap(0)
        awaitState(ResidentState.WAITING)
        assertTrue(engine.stops > stops)
        assertTrue(ResidentListener.enabled(context))
        assertActions(R.string.resident_turn_off, R.string.resident_open)

        // "Open" leads to the conversation.
        val id = created().single().id
        tap(1)
        waitFor("the conversation opens") { chats().any { it.conversationIdForTest == id } }
        instrumentation.runOnMainSync { chats().forEach(ChatActivity::finish) }
    }

    @Test
    fun theListeningTimeEndsAfterTheConversation() = listening {
        backend.pauseBeforeReply = true
        FakeSpeechEngine.utteranceMillis = 300L
        say("what time is it")
        awaitState(ResidentState.THINKING)
        ResidentListener.settings(context).update { it.copy(deadline = System.currentTimeMillis() + 500L) }
        instrumentation.runOnMainSync { ResidentListener.start(context) }
        SystemClock.sleep(1_500L)
        assertEquals(ResidentState.THINKING, ResidentMonitor.state)
        assertTrue(ResidentListener.enabled(context))
        backend.continueReply()
        waitFor("the switch is off") { !ResidentListener.enabled(context) && ResidentMonitor.state == null }
        assertEquals(listOf("It is ten.", "Anything else?"), FakeSpeechEngine.spokenTexts().map(String::trim))
        assertMessages(created().single().id, "what time is it", REPLY)
    }

    // The chat

    @Test
    fun theChatOpensAndGoesOnAsAVoiceConversation() = listening {
        ResidentTestHooks.unlocked = true
        session.hit()
        waitFor("the chat opens") { chats().isNotEmpty() }
        session.partial("what time")
        waitFor("the chat shows the round") { chat { composer(it).text.toString() == "what time" } }
        assertTrue(chat { it.currentVoicePhase == VoicePhase.LISTENING })
        assertText(R.string.resident_listening)
        SpeechDeviceReport.screenshot("resident-chat")
        FakeSpeechEngine.utteranceMillis = 200L
        session.end("what time is it")
        waitFor("the sentence is sent") { backend.prompts.toList() == listOf("what time is it") }
        assertTrue(chat { composer(it).text.isEmpty() })
        // The answer is read and the chat listens again, on its own session.
        waitFor("the chat listens again", 20_000L) { source.sessions.size == 1 }
        assertEquals(listOf("It is ten.", "Anything else?"), FakeSpeechEngine.spokenTexts().map(String::trim))
        assertEquals(LiveDictationMode.SINGLE_UTTERANCE, source.last.mode)
        source.last.ready()
        source.last.final("and in Tokyo")
        waitFor("the second sentence is sent") { backend.prompts.size == 2 }
        waitFor("the chat listens again", 20_000L) { source.sessions.size == 2 }
        source.last.end(SpeechContract.REASON_TIMEOUT)
        waitFor("the conversation ends") { chat { it.currentVoicePhase == VoicePhase.IDLE } }
        val id = created().single().id
        assertMessages(id, "what time is it", REPLY, "and in Tokyo", REPLY)

        // The chat is on the screen: the next wake word goes on in it.
        say("and in Paris")
        waitFor("the third sentence is sent") { backend.prompts.size == 3 }
        assertEquals(4, backend.histories.last().size)
        waitFor("the chat listens again", 20_000L) { source.sessions.size == 3 }
        source.last.end(SpeechContract.REASON_TIMEOUT)
        waitFor("the conversation ends") { chat { it.currentVoicePhase == VoicePhase.IDLE } }
        assertMessages(id, "what time is it", REPLY, "and in Tokyo", REPLY, "and in Paris", REPLY)
        assertEquals(1, chats().size)
    }

    @Test
    fun theVisibleChatKeepsItsDraftAndAnotherConversation() = listening {
        ResidentTestHooks.unlocked = true
        ResidentTestHooks.overlay = false
        environment.launchChat().use { scenario ->
            FakeSpeechEngine.hold = true
            scenario.onActivity { activity -> composer(activity).setText("my draft") }
            var before = ""
            scenario.onActivity { activity -> before = activity.conversationIdForTest }
            session.hit()
            waitFor("the chat listens") { phase(scenario) == VoicePhase.LISTENING }
            session.partial("what")
            waitFor("the round shows after the draft") { text(scenario) == "my draft what" }
            session.end("what time is it")
            waitFor("the answer is read") { phase(scenario) == VoicePhase.SPEAKING }
            assertEquals("my draft", text(scenario))
            scenario.onActivity { activity -> assertFalse(activity.conversationIdForTest == before) }
            SpeechDeviceReport.screenshot("resident-chat-speaking")
            // Leaving the chat ends the conversation and its reading, as for any voice conversation.
            scenario.moveToState(Lifecycle.State.CREATED)
            awaitState(ResidentState.WAITING)
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertEquals(VoicePhase.IDLE, phase(scenario))
        }
    }

    @Test
    fun aChatThatIsRecreatedKeepsTheRound() = listening {
        ResidentTestHooks.unlocked = true
        environment.launchChat().use { scenario ->
            session.hit()
            waitFor("the chat listens") { phase(scenario) == VoicePhase.LISTENING }
            session.partial("what")
            waitFor("the round shows") { text(scenario) == "what" }
            scenario.recreate()
            waitFor("the new chat listens") { phase(scenario) == VoicePhase.LISTENING }
            waitFor("the round shows again") { text(scenario) == "what" }
            session.end("what time is it")
            waitFor("the sentence is sent") { backend.prompts.toList() == listOf("what time is it") }
            waitFor("the input box is empty") { text(scenario).isEmpty() }
            assertTrue(session.finishes.isEmpty())
            assertEquals(1, created().size)
        }
    }

    @Test
    fun aWakeWordInterruptsTheVoiceConversationItBegan() = listening {
        ResidentTestHooks.unlocked = true
        environment.launchChat().use { scenario ->
            backend.pauseBeforeReply = true
            say("first")
            waitFor("the chat thinks") { phase(scenario) == VoicePhase.THINKING }
            session.hit()
            waitFor("the chat listens") { phase(scenario) == VoicePhase.LISTENING }
            session.end("second")
            waitFor("the second sentence is sent") { backend.prompts.toList() == listOf("first", "second") }

            FakeSpeechEngine.hold = true
            backend.hold = true
            backend.continueReply()
            waitFor("the answer is read") { phase(scenario) == VoicePhase.SPEAKING }
            val engine = FakeSpeechEngine.engines.last()
            val stops = engine.stops
            session.hit()
            waitFor("the chat listens") { phase(scenario) == VoicePhase.LISTENING }
            assertTrue(engine.stops > stops)
            backend.hold = false
            backend.pauseBeforeReply = false
            FakeSpeechEngine.hold = false
            session.end("third")
            waitFor("the third answer is read", 20_000L) { source.sessions.size == 1 }
            assertEquals(listOf("first", "second", "third"), backend.prompts.toList())
            assertEquals(1, created().size)
            assertTrue(session.finishes.isEmpty())
            // Nothing heard after a hit: the conversation is over and the chat stays.
            source.last.end(SpeechContract.REASON_TIMEOUT)
            waitFor("the conversation ends") { phase(scenario) == VoicePhase.IDLE }
            session.hit()
            waitFor("the chat listens") { phase(scenario) == VoicePhase.LISTENING }
            session.end(null)
            waitFor("the conversation ends") { phase(scenario) == VoicePhase.IDLE }
            assertEquals(3, backend.prompts.size)
        }
    }

    @Test
    fun aConversationFromTheMicrophoneButtonAndAnAnswerWithTheWordIgnoreIt() = listening {
        ResidentTestHooks.unlocked = true
        environment.launchChat().use { scenario ->
            FakeSpeechEngine.hold = true
            source.scriptRounds(Heard.Said("from the button"))
            scenario.onActivity { activity -> assertTrue(mic(activity).performLongClick()) }
            waitFor("the answer is read") { phase(scenario) == VoicePhase.SPEAKING }
            session.hit()
            waitFor("the round is dropped") { session.finishes.toList() == listOf(true) }
            assertEquals(VoicePhase.SPEAKING, phase(scenario))
            scenario.onActivity { activity ->
                activity.window.decorView.findViewWithTag<View>(ChatViewTags.VOICE_STATUS_ACTION).performClick()
            }
            waitFor("the conversation ends") { phase(scenario) == VoicePhase.IDLE }

            backend.reply = listOf("You say Hey Stone. ", "Then you ask.")
            SystemClock.sleep(WakeEcho.GRACE_MILLIS + 200L)
            say("how do I wake you")
            waitFor("the answer is read") { phase(scenario) == VoicePhase.SPEAKING }
            session.hit()
            waitFor("the round is dropped") { session.finishes.toList() == listOf(true, true) }
            assertEquals(VoicePhase.SPEAKING, phase(scenario))
        }
    }

    /** The query blocks as long as the system keeps AutoJs6 frozen (HyperOS does, in the background). */
    @Test
    fun aChatThatWaitsForTheAppearanceOfAFrozenHostGoesOn() = listening {
        val frozen = CountDownLatch(1)
        AutoJs6HostSettingsClient.refresh(
            object : ContextWrapper(context) {
                override fun getApplicationContext(): Context = this
                override fun getPackageManager(): PackageManager {
                    frozen.await(60L, TimeUnit.SECONDS)
                    return super.getPackageManager()
                }
            },
        ) {}
        try {
            ResidentTestHooks.unlocked = true
            environment.launchChat().use { scenario ->
                session.hit()
                waitFor("the chat listens") { phase(scenario) == VoicePhase.LISTENING }
                session.partial("what")
                waitFor("the round shows") { text(scenario) == "what" }
                session.end("what time is it")
                waitFor("the sentence is sent") { backend.prompts.toList() == listOf("what time is it") }
                frozen.countDown()
                waitFor("the answer is read and listened to") { source.sessions.size == 1 }
                assertEquals(1, backend.prompts.size)
            }
        } finally {
            frozen.countDown()
        }
    }

    @Test
    fun whileAnotherReplyIsGeneratedTheSentenceStaysInTheInputBox() = listening {
        ResidentTestHooks.unlocked = true
        environment.launchChat().use { scenario ->
            backend.hold = true
            send(scenario, "a long one")
            waitFor("the reply is generated") { backend.prompts.size == 1 }
            say("what time is it")
            waitFor("the sentence is in the input box") { text(scenario) == "what time is it" }
            assertEquals(VoicePhase.IDLE, phase(scenario))
            scenario.onActivity { activity -> assertTrue(activity.generatingForTest) }
            waitFor("the chat says why") { chat { showsText(it, it.getString(R.string.resident_chat_busy)) } }
            SpeechDeviceReport.screenshot("resident-chat-busy")
            assertEquals(1, backend.prompts.size)
            backend.release()
            waitFor("the reply ends") { backend.completions == 1 }
        }
    }

    @Test
    fun leavingTheRoundKeepsItsTextAndDropsTheRest() = listening {
        ResidentTestHooks.unlocked = true
        environment.launchChat().use { scenario ->
            session.hit()
            waitFor("the chat listens") { phase(scenario) == VoicePhase.LISTENING }
            session.partial("half a")
            waitFor("the round shows") { text(scenario) == "half a" }
            scenario.onActivity { activity ->
                activity.window.decorView.findViewWithTag<View>(ChatViewTags.VOICE_STATUS_ACTION).performClick()
            }
            waitFor("the round is dropped") { session.finishes.toList() == listOf(true) }
            assertEquals(VoicePhase.IDLE, phase(scenario))
            assertEquals("half a", text(scenario))
            awaitState(ResidentState.WAITING)

            // "Stop" in the notification does the same.
            scenario.onActivity { activity -> composer(activity).setText("") }
            session.hit()
            waitFor("the chat listens") { phase(scenario) == VoicePhase.LISTENING }
            context.startService(
                Intent(context, ResidentListenerService::class.java).setAction(ResidentListenerService.ACTION_STOP_TURN),
            )
            waitFor("the round is dropped") { session.finishes.toList() == listOf(true, true) }
            waitFor("the chat is idle") { phase(scenario) == VoicePhase.IDLE }
            assertTrue(backend.prompts.isEmpty())
        }
    }

    // The on-device engine (Q101)

    @Test
    fun anIdleEngineIsGivenBackAndTheNextSentenceLoadsItAgain() {
        ResidentTestHooks.engineIdleMillis = 1_500L
        // The runtime exists once a chat or a script used the engine; creating it loads nothing.
        application.engineRuntime
        listening {
            val before = ResidentTestHooks.engineReleases
            backend.pauseBeforeReply = true
            say("what time is it")
            awaitState(ResidentState.THINKING)
            // Never during a turn, however long it takes.
            SystemClock.sleep(2_500L)
            val during = ResidentTestHooks.engineReleases
            assertEquals(1, backend.sessionsOpened)
            assertEquals(0, backend.sessionsClosed)
            backend.continueReply()
            awaitState(ResidentState.WAITING)
            waitFor("the idle engine is given back") { ResidentTestHooks.engineReleases > during }
            assertEquals(true, ResidentTestHooks.engineReleased)
            assertEquals("The session that held it is closed", 1, backend.sessionsClosed)
            assertTrue(during >= before)
            // Once is enough while nothing happens.
            val released = ResidentTestHooks.engineReleases
            SystemClock.sleep(2_500L)
            assertEquals(released, ResidentTestHooks.engineReleases)

            // The next sentence opens a session again, with the conversation's history.
            backend.pauseBeforeReply = false
            say("and in Tokyo")
            waitFor("it is answered") { backend.completions == 2 && ResidentMonitor.state == ResidentState.WAITING }
            assertEquals(2, backend.sessionsOpened)
            assertEquals(listOf("what time is it", REPLY), backend.histories.last())
            waitFor("the idle engine is given back again") { ResidentTestHooks.engineReleases > released }
            // So is the speech engine.
            waitFor("the speech engine goes") { FakeSpeechEngine.engines.all(FakeSpeechEngine::shutDown) }

            // Not while the chat is on the screen.
            environment.launchChat().use {
                val open = ResidentTestHooks.engineReleases
                SystemClock.sleep(2_500L)
                assertEquals(open, ResidentTestHooks.engineReleases)
            }
            val closed = ResidentTestHooks.engineReleases
            waitFor("it goes after the chat is left") { ResidentTestHooks.engineReleases > closed }
        }
    }

    // Helpers

    private fun listening(block: () -> Unit) {
        ActivityScenario.launch<SpeechSettingsActivity>(Intent(context, SpeechSettingsActivity::class.java)).use { scenario ->
            scenario.onActivity { activity -> assertTrue(ResidentListener.turnOn(activity)) }
            awaitState(ResidentState.WAITING)
        }
        waitFor("no screen is left") { !application.screenVisible }
        block()
    }

    private fun say(text: String) {
        session.hit()
        session.partial(text.substringBefore(' '))
        session.end(text)
    }

    private fun send(scenario: ActivityScenario<ChatActivity>, text: String) = scenario.onActivity { activity ->
        composer(activity).setText(text)
        activity.window.decorView.findViewWithTag<View>(ChatViewTags.COMPOSER_SEND).performClick()
    }

    private fun created(): List<StoredConversation> = history.loadAll().filter { it.id !in existing }

    /** The states of the messages of the newest conversation. */
    private fun statuses(): List<ChatMessageStatus> =
        created().maxByOrNull(StoredConversation::updatedAtMillis)?.messages.orEmpty().map(ChatMessage::status)

    private fun assertMessages(id: String, vararg texts: String) {
        waitFor("the conversation has its messages") { history.find(id)?.messages?.map(ChatMessage::text) == texts.toList() }
        assertTrue(history.find(id)!!.messages.all { it.status == ChatMessageStatus.COMPLETE })
    }

    /** The chats that are started. */
    private fun chats(): List<ChatActivity> {
        var result = emptyList<ChatActivity>()
        onMain {
            val monitor = ActivityLifecycleMonitorRegistry.getInstance()
            result = listOf(Stage.STARTED, Stage.RESUMED, Stage.PAUSED)
                .flatMap(monitor::getActivitiesInStage)
                .filterIsInstance<ChatActivity>()
        }
        return result
    }

    private fun chat(condition: (ChatActivity) -> Boolean): Boolean {
        val activity = chats().singleOrNull() ?: return false
        var result = false
        onMain { result = condition(activity) }
        return result
    }

    private fun onMain(block: () -> Unit) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) block() else instrumentation.runOnMainSync(block)
    }

    private fun phase(scenario: ActivityScenario<ChatActivity>): VoicePhase {
        var phase = VoicePhase.IDLE
        scenario.onActivity { activity -> phase = activity.currentVoicePhase }
        return phase
    }

    private fun text(scenario: ActivityScenario<ChatActivity>): String {
        var text = ""
        scenario.onActivity { activity -> text = composer(activity).text.toString() }
        return text
    }

    private fun shown(): StatusBarNotification? =
        notifications.activeNotifications.firstOrNull { it.id == ResidentNotifications.LISTENING_ID }

    private fun localized(): Context = AppConfiguration.wrap(context)

    private fun content(notification: Notification): String =
        notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

    private fun assertText(text: Int, vararg arguments: Any) {
        if (!notifications.areNotificationsEnabled()) return
        val expected = localized().getString(text, *arguments)
        waitFor("the notification says \"$expected\"") { shown()?.notification?.let(::content) == expected }
    }

    private fun assertNote(text: Int) {
        if (!notifications.areNotificationsEnabled()) return
        val expected = localized().getString(text)
        waitFor("the notification says \"$expected\"") { shown()?.notification?.let(::content)?.startsWith(expected) == true }
    }

    private fun assertActions(vararg titles: Int) {
        val expected = titles.map { localized().getString(it) }
        waitFor("the notification offers $expected") {
            shown()?.notification?.actions.orEmpty().map { it.title.toString() } == expected
        }
    }

    private fun assertPublic(text: Int) {
        val expected = localized().getString(text)
        waitFor("the lock screen says \"$expected\"") {
            val notification = shown()?.notification
            notification?.visibility == Notification.VISIBILITY_PRIVATE &&
                notification.publicVersion?.let(::content) == expected
        }
        assertTrue("No action on the lock screen", shown()?.notification?.publicVersion?.actions.orEmpty().isEmpty())
    }

    /** Nothing that was said or answered is in the notification or its public version (D205). */
    private fun assertSilent() {
        val notification = shown()!!.notification
        listOf(notification, notification.publicVersion!!).forEach { shown ->
            val keys = shown.extras.keySet().associateWith { key ->
                @Suppress("DEPRECATION")
                shown.extras.get(key).toString()
            }
            assertTrue(keys.values.none { SECRET in it || ANSWER in it })
        }
    }

    private fun tap(action: Int) = shown()!!.notification.actions[action].actionIntent.send()

    private fun awaitState(state: ResidentState) = waitFor("the listener is $state") { ResidentMonitor.state == state }

    private fun waitFor(what: String, timeoutMillis: Long = 15_000L, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMillis
        while (!condition()) {
            assertTrue(
                "$what (API ${Build.VERSION.SDK_INT}, state ${ResidentMonitor.state}, note ${ResidentMonitor.note}, " +
                    "prompts ${if (prepared) backend.prompts.size else 0})",
                SystemClock.elapsedRealtime() < deadline,
            )
            SystemClock.sleep(30L)
        }
    }

    private companion object {
        const val REPLY = "It is ten. Anything else?"
        const val SECRET = "confidential question"
        const val ANSWER = "Confidential answer"
    }
}
