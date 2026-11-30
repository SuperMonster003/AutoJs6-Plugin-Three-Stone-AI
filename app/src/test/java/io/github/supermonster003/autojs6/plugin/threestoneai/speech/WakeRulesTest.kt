package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import io.github.supermonster003.autojs6.plugin.threestoneai.ChatMessage
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatMessageRole
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatStoredTurn
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatUiSettings
import io.github.supermonster003.autojs6.plugin.threestoneai.ConversationTargetSnapshot
import io.github.supermonster003.autojs6.plugin.threestoneai.StoredConversation
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiExecutionProfile
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTarget
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTargetCapabilities
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTargetCatalog
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTargetCredentialMode
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTargetLimits
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTargetLocality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules of what follows a wake word (roadmap P6-5, D29, D33, D205, D211 - D213, Q101). */
class WakeRulesTest {
    @Test
    fun aLockedOrDarkPhoneAnswersWithoutAScreen() {
        listOf(true, false).forEach { visible ->
            listOf(true, false).forEach { overlay ->
                assertEquals(
                    WakeRoute.BACKGROUND,
                    WakeRoute.of(unlocked = false, screenVisible = visible, overlay = overlay),
                )
            }
        }
    }

    @Test
    fun anUnlockedPhoneOpensTheChatWhenItMay() {
        assertEquals(WakeRoute.CHAT, WakeRoute.of(unlocked = true, screenVisible = false, overlay = true))
        assertEquals(WakeRoute.CHAT, WakeRoute.of(unlocked = true, screenVisible = true, overlay = false))
        assertEquals(WakeRoute.CHAT, WakeRoute.of(unlocked = true, screenVisible = true, overlay = true))
        // The permission to display over other apps was refused and no screen of this app is visible.
        assertEquals(WakeRoute.BACKGROUND, WakeRoute.of(unlocked = true, screenVisible = false, overlay = false))
    }

    @Test
    fun theNextWakeWordContinuesForFiveMinutesAfterTheEnd() {
        val continuity = WakeContinuity()
        assertNull(continuity.candidate(0L))
        continuity.began("a")
        // Still running, however long it takes.
        assertEquals("a", continuity.candidate(10_000_000L))
        continuity.ended("a", 1_000L)
        assertEquals("a", continuity.candidate(1_000L))
        assertEquals("a", continuity.candidate(1_000L + WakeContinuity.WINDOW_MILLIS - 1L))
        assertNull(continuity.candidate(1_000L + WakeContinuity.WINDOW_MILLIS))
        assertEquals(300_000L, WakeContinuity.WINDOW_MILLIS)
    }

    @Test
    fun onlyTheOwnEndCountsAndANewRoundStartsAgain() {
        val continuity = WakeContinuity()
        continuity.began("a")
        continuity.began("b")
        continuity.ended("a", 0L)
        assertEquals("b", continuity.candidate(WakeContinuity.WINDOW_MILLIS * 2))
        continuity.ended("b", 5_000L)
        continuity.began("b")
        assertEquals("b", continuity.candidate(WakeContinuity.WINDOW_MILLIS * 2))
        continuity.forget()
        assertNull(continuity.candidate(0L))
    }

    @Test
    fun aClockThatWentBackContinuesNothing() {
        val continuity = WakeContinuity()
        continuity.began("a")
        continuity.ended("a", 10_000L)
        assertNull(continuity.candidate(9_000L))
    }

    @Test
    fun aSentenceWithAWakeWordIgnoresTheHit() {
        val words = listOf("小石小石", "Hey Stone")
        assertTrue(WakeEcho.ignores(listOf("你可以说小石小石来叫我."), words))
        assertTrue(WakeEcho.ignores(listOf("Say HEY  stone to wake me."), words))
        // Spaces and punctuation do not matter.
        assertTrue(WakeEcho.ignores(listOf("小石, 小石!"), words))
        assertTrue(WakeEcho.ignores(listOf("Hey, Stone"), words))
        // Any of the sentences counts: the one that sounds and the one that just ended.
        assertTrue(WakeEcho.ignores(listOf("The weather is fine.", "Hey Stone"), words))
        assertFalse(WakeEcho.ignores(listOf("小石头", "They stoned it"), listOf("小石小石")))
        assertFalse(WakeEcho.ignores(listOf("The weather is fine."), words))
        assertFalse(WakeEcho.ignores(emptyList(), words))
        assertFalse(WakeEcho.ignores(listOf("anything"), listOf("...")))
    }

    @Test
    fun theSoundingSentenceIsTheStartedOneAndTheOneThatJustEnded() {
        var now = 0L
        val sounding = SoundingText { now }
        sounding.queued(listOf(Utterance("1:1:0", "first"), Utterance("1:1:1", "second")))
        assertEquals(emptyList<String>(), sounding.texts(1_500L))
        sounding.started("1:1:0")
        assertEquals(listOf("first"), sounding.texts(1_500L))
        now = 1_000L
        sounding.finished("1:1:0")
        sounding.started("1:1:1")
        assertEquals(listOf("second", "first"), sounding.texts(1_500L))
        now = 2_500L
        assertEquals(listOf("second", "first"), sounding.texts(1_500L))
        now = 2_501L
        assertEquals(listOf("second"), sounding.texts(1_500L))
        // Cut off: what sounded until now still counts for a moment.
        sounding.stopped()
        assertEquals(listOf("second"), sounding.texts(1_500L))
        now = 4_002L
        assertEquals(emptyList<String>(), sounding.texts(1_500L))
    }

    @Test
    fun anEngineThatReportsNoStartStillCountsForItsEnd() {
        var now = 0L
        val sounding = SoundingText { now }
        sounding.queued(listOf(Utterance("1:1:0", "first")))
        sounding.started("9:9:9")
        sounding.finished("9:9:9")
        assertEquals(emptyList<String>(), sounding.texts(1_500L))
        sounding.finished("1:1:0")
        assertEquals(listOf("first"), sounding.texts(1_500L))
    }

    @Test
    fun theConversationToContinueKeepsItsTarget() {
        val stored = conversation("old", LOCAL)
        val destination = WakeDestination.of(stored, ConversationTargetSnapshot.from(REMOTE), catalog(LOCAL, REMOTE))
        assertEquals("old", destination?.conversation?.id)
        assertEquals(LOCAL.targetId, destination?.target?.targetId)
    }

    @Test
    fun withoutOneToContinueTheSelectedTargetAnswersInANewConversation() {
        val destination = WakeDestination.of(null, ConversationTargetSnapshot.from(REMOTE), catalog(LOCAL, REMOTE))
        assertNull(destination?.conversation)
        assertEquals(REMOTE.targetId, destination?.target?.targetId)
        // The conversation's own model is gone: the selected one answers, in a new conversation.
        val gone = WakeDestination.of(conversation("old", LOCAL), ConversationTargetSnapshot.from(REMOTE), catalog(REMOTE))
        assertNull(gone?.conversation)
        assertEquals(REMOTE.targetId, gone?.target?.targetId)
        // Nothing is known of a selection: the default target.
        assertEquals(LOCAL.targetId, WakeDestination.of(null, null, catalog(LOCAL, REMOTE))?.target?.targetId)
    }

    @Test
    fun anUnavailableSelectionIsNotReplacedByAnotherTarget() {
        val selected = ConversationTargetSnapshot.from(REMOTE)
        assertNull(WakeDestination.of(null, selected, catalog(LOCAL)))
        assertNull(WakeDestination.of(null, selected, catalog(LOCAL, REMOTE.copy(available = false))))
        assertNull(WakeDestination.of(null, selected, catalog(LOCAL, REMOTE.copy(configured = false, available = false))))
        assertNull(WakeDestination.of(null, selected, catalog = null))
    }

    @Test
    fun aTurnIsWrittenThenGenerated() {
        val steps = ArrayList<String>()
        var turn: ChatStoredTurn? = null
        val start = starter(
            write = { stored ->
                steps += "write:${stored.id}"
                true
            },
            generate = { value ->
                steps += "generate:${value.request.conversationId}"
                turn = value
            },
        ).start("  what time is it ", continueId = null)
        assertEquals(WakeStart.Started("fresh", 2L), start)
        assertEquals(listOf("write:fresh", "generate:fresh"), steps)
        assertEquals("what time is it", turn?.request?.prompt)
        assertEquals(2L, turn?.request?.assistantMessageId)
    }

    @Test
    fun aContinuedConversationIsUsedWhileItExists() {
        val stored = conversation("old", LOCAL)
        val starter = starter(find = { id -> stored.takeIf { id == "old" } })
        assertEquals(WakeStart.Started("old", 4L), starter.start("and then", "old"))
        // Deleted meanwhile.
        assertEquals(WakeStart.Started("fresh", 2L), starter.start("and then", "gone"))
    }

    @Test
    fun aReplyInProgressGivesUpTheTurn() {
        var written = false
        val starter = starter(generating = { true }, write = { written = true; true })
        assertEquals(WakeStart.Refused(WakeNote.BUSY), starter.start("hello", null))
        assertFalse(written)
    }

    @Test
    fun withoutAReadyTargetNothingIsWritten() {
        var written = false
        val starter = starter(catalog = { catalog(REMOTE.copy(available = false)) }, write = { written = true; true })
        assertEquals(WakeStart.Refused(WakeNote.NO_TARGET), starter.start("hello", null))
        assertEquals(
            WakeStart.Refused(WakeNote.NO_TARGET),
            starter(catalog = { null }).start("hello", null),
        )
        assertFalse(written)
    }

    @Test
    fun aTurnThatCannotBeWrittenIsNotGenerated() {
        var generated = false
        val starter = starter(write = { false }, generate = { generated = true })
        assertEquals(WakeStart.Refused(WakeNote.NOT_STORED), starter.start("hello", null))
        assertFalse(generated)
    }

    @Test
    fun theEngineIsDueFiveMinutesAfterTheLastUse() {
        val idle = EngineIdlePolicy()
        assertNull(idle.dueIn(0L))
        idle.update(chatVisible = true, busy = false, now = 0L)
        assertNull(idle.dueIn(0L))
        idle.update(chatVisible = false, busy = false, now = 1_000L)
        assertEquals(300_000L, idle.dueIn(1_000L))
        // Updates without a change do not push it back.
        idle.update(chatVisible = false, busy = false, now = 100_000L)
        assertEquals(201_000L, idle.dueIn(100_000L))
        assertEquals(0L, idle.dueIn(301_000L))
        assertEquals(0L, idle.dueIn(400_000L))
    }

    @Test
    fun aVisibleChatOrAReplyKeepsTheEngine() {
        val idle = EngineIdlePolicy()
        idle.update(chatVisible = false, busy = false, now = 0L)
        idle.update(chatVisible = false, busy = true, now = 299_000L)
        assertNull(idle.dueIn(299_000L))
        assertNull(idle.dueIn(600_000L))
        idle.update(chatVisible = false, busy = false, now = 600_000L)
        assertEquals(300_000L, idle.dueIn(600_000L))
        idle.update(chatVisible = true, busy = false, now = 700_000L)
        assertNull(idle.dueIn(1_000_000L))
    }

    @Test
    fun aReleasedEngineIsDueAgainOnlyAfterItWasUsed() {
        val idle = EngineIdlePolicy(idleMillis = 10L)
        idle.update(chatVisible = false, busy = false, now = 0L)
        assertEquals(0L, idle.dueIn(10L))
        idle.released()
        assertNull(idle.dueIn(1_000L))
        idle.update(chatVisible = false, busy = false, now = 1_000L)
        assertNull(idle.dueIn(2_000L))
        idle.update(chatVisible = false, busy = true, now = 3_000L)
        idle.update(chatVisible = false, busy = false, now = 4_000L)
        assertEquals(10L, idle.dueIn(4_000L))
    }

    @Test
    fun theConversationCountsBeforeTheWakeSession() {
        assertEquals(ResidentState.THINKING, ResidentView.state(ResidentState.WAITING, VoicePhase.THINKING))
        assertEquals(ResidentState.SPEAKING, ResidentView.state(ResidentState.LISTENING, VoicePhase.SPEAKING))
        assertEquals(ResidentState.LISTENING, ResidentView.state(ResidentState.WAITING, VoicePhase.LISTENING))
        assertEquals(ResidentState.YIELDED, ResidentView.state(ResidentState.YIELDED, VoicePhase.IDLE))
        val conversing = setOf(ResidentState.LISTENING, ResidentState.THINKING, ResidentState.SPEAKING)
        ResidentState.entries.forEach { state ->
            assertEquals(state.name, state in conversing, ResidentView(state, "Hey Stone").conversing)
        }
    }

    private fun starter(
        generating: () -> Boolean = { false },
        catalog: () -> AiTargetCatalog? = { catalog(LOCAL, REMOTE) },
        find: (String) -> StoredConversation? = { null },
        write: (StoredConversation) -> Boolean = { true },
        generate: (ChatStoredTurn) -> Unit = {},
    ) = WakeTurnStarter(
        generating = generating,
        catalog = catalog,
        find = find,
        selected = { null },
        settings = { ChatUiSettings() },
        untitled = { "Untitled" },
        newConversationId = { "fresh" },
        write = write,
        generate = generate,
        clock = { 1_000L },
    )

    private fun conversation(id: String, target: AiTarget) = StoredConversation(
        id = id,
        title = "title",
        createdAtMillis = 1L,
        updatedAtMillis = 1L,
        target = ConversationTargetSnapshot.from(target),
        messages = listOf(
            ChatMessage(1L, ChatMessageRole.USER, "question"),
            ChatMessage(2L, ChatMessageRole.ASSISTANT, "answer", target = ConversationTargetSnapshot.from(target)),
        ),
    )

    private fun catalog(vararg targets: AiTarget) = AiTargetCatalog(
        generation = "test",
        defaultTargetId = targets.firstOrNull()?.targetId,
        targets = targets.toList(),
    )

    private companion object {
        val CAPABILITIES = AiTargetCapabilities(
            streaming = true,
            persistentSession = true,
            structuredJson = false,
            usage = true,
            reasoning = false,
            tools = false,
        )
        val LOCAL = AiTarget(
            targetId = "local:gemma",
            backendId = "local",
            providerId = "autojs6.three-stone-ai",
            profileId = null,
            modelId = "gemma",
            displayName = "Gemma",
            locality = AiTargetLocality.LOCAL,
            credentialMode = AiTargetCredentialMode.NONE,
            declaredHttpsOrigins = emptyList(),
            configured = true,
            available = true,
            capabilities = CAPABILITIES,
            limits = AiTargetLimits(maximumContextBytes = null, maximumOutputBytes = null),
            executionProfiles = listOf(AiExecutionProfile("cpu", available = true)),
        )
        val REMOTE = AiTarget(
            targetId = "profile:00000000-0000-0000-0000-000000000001",
            backendId = "online",
            providerId = "openai-compatible",
            profileId = "00000000-0000-0000-0000-000000000001",
            modelId = "model",
            displayName = "Service",
            locality = AiTargetLocality.REMOTE,
            credentialMode = AiTargetCredentialMode.PLUGIN_MANAGED,
            declaredHttpsOrigins = listOf("https://example.com"),
            configured = true,
            available = true,
            capabilities = CAPABILITIES,
            limits = AiTargetLimits(maximumContextBytes = null, maximumOutputBytes = null),
            executionProfiles = emptyList(),
        )
    }
}
