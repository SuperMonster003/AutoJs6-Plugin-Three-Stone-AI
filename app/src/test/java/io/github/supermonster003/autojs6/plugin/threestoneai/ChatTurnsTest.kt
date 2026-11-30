package io.github.supermonster003.autojs6.plugin.threestoneai

import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiExecutionProfile
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTarget
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTargetCapabilities
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTargetCredentialMode
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTargetLimits
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTargetLocality
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.GenerationEffort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The turn entry shared by the chat screen and the resident listener's conversation (roadmap P6-5, D213). */
class ChatTurnsTest {
    @Test
    fun promptIsTrimmedAndBounded() {
        assertEquals("a b", ChatTurns.prompt("  a b\n"))
        assertEquals("", ChatTurns.prompt(" \n "))
        val long = "x".repeat(ChatConversationPolicy.MAXIMUM_INPUT_CHARACTERS + 5)
        assertEquals(ChatConversationPolicy.MAXIMUM_INPUT_CHARACTERS, ChatTurns.prompt(long).length)
    }

    @Test
    fun onlyAConfiguredAvailableStreamingTargetIsReady() {
        assertTrue(ChatTurns.ready(target()))
        assertFalse(ChatTurns.ready(null))
        assertFalse(ChatTurns.ready(target().copy(configured = false, available = false)))
        assertFalse(ChatTurns.ready(target().copy(available = false)))
        assertFalse(ChatTurns.ready(target(streaming = false)))
    }

    @Test
    fun effortAndFastFollowTheChoiceThenTheProfileThenTheCapability() {
        val capable = target(
            effortLevels = listOf(GenerationEffort.LOW, GenerationEffort.HIGH),
            fastMode = true,
        ).copy(defaultEffort = GenerationEffort.LOW, defaultFast = true)
        assertEquals(GenerationEffort.HIGH, ChatTurns.effort(capable, GenerationEffort.HIGH))
        assertEquals(GenerationEffort.LOW, ChatTurns.effort(capable, null))
        assertEquals(false, ChatTurns.fast(capable, false))
        assertEquals(true, ChatTurns.fast(capable, null))
        assertNull(ChatTurns.effort(target(), GenerationEffort.HIGH))
        assertNull(ChatTurns.fast(target(), true))
    }

    @Test
    fun aTurnIsAUserMessageAndAGeneratingReply() {
        var next = 7L
        val turn = ChatTurns.begin("hello", emptyList(), target()) { next++ }
        assertEquals(ChatMessage(7L, ChatMessageRole.USER, "hello"), turn.user)
        assertEquals(8L, turn.reply.id)
        assertEquals(ChatMessageRole.ASSISTANT, turn.reply.role)
        assertEquals(ChatMessageStatus.GENERATING, turn.reply.status)
        assertEquals("", turn.reply.text)
        assertEquals("local:gemma", turn.reply.target?.targetId)
    }

    @Test
    fun withoutAConversationANewOneBegins() {
        val stored = ChatTurns.append(
            stored = null,
            newConversationId = { "fresh" },
            prompt = "what time is it",
            target = target(),
            settings = ChatUiSettings(),
            untitled = "Untitled",
            nowMillis = 1_000L,
        )
        assertEquals("fresh", stored.conversation.id)
        assertEquals("what time is it", stored.conversation.title)
        assertEquals(1_000L, stored.conversation.createdAtMillis)
        assertEquals(1_000L, stored.conversation.updatedAtMillis)
        assertEquals(listOf(1L, 2L), stored.conversation.messages.map(ChatMessage::id))
        assertEquals("local:gemma", stored.conversation.target?.targetId)
        assertNull(stored.conversation.effortOverride)
        assertEquals("fresh", stored.request.conversationId)
        assertEquals(2L, stored.request.assistantMessageId)
        assertEquals("what time is it", stored.request.prompt)
        assertEquals(stored.conversation.messages, stored.request.transcript)
        assertEquals("cpu", stored.request.executionProfileId)
        assertTrue(stored.request.promptAttachments.isEmpty())
    }

    @Test
    fun aContinuedConversationKeepsItsChoicesAndGrows() {
        val capable = target(effortLevels = listOf(GenerationEffort.LOW, GenerationEffort.HIGH), fastMode = true)
        val before = StoredConversation(
            id = "old",
            title = "first question",
            createdAtMillis = 5_000L,
            updatedAtMillis = 6_000L,
            target = ConversationTargetSnapshot.from(capable),
            messages = listOf(
                ChatMessage(3L, ChatMessageRole.USER, "first question"),
                // Left behind by a process that ended while it generated.
                ChatMessage(
                    9L,
                    ChatMessageRole.ASSISTANT,
                    "half",
                    ChatMessageStatus.GENERATING,
                    target = ConversationTargetSnapshot.from(capable),
                ),
            ),
            effortOverride = GenerationEffort.HIGH,
            fastOverride = true,
        )
        val stored = ChatTurns.append(
            stored = before,
            newConversationId = { error("the conversation is continued") },
            prompt = "and then",
            target = capable,
            settings = ChatUiSettings(),
            untitled = "Untitled",
            nowMillis = 4_000L,
        )
        assertEquals("old", stored.conversation.id)
        assertEquals("first question", stored.conversation.title)
        assertEquals(5_000L, stored.conversation.createdAtMillis)
        // A clock that went back never makes the conversation older than its creation.
        assertEquals(5_000L, stored.conversation.updatedAtMillis)
        assertEquals(listOf(3L, 9L, 10L, 11L), stored.conversation.messages.map(ChatMessage::id))
        assertEquals(ChatMessageStatus.STOPPED, stored.conversation.messages[1].status)
        assertEquals(11L, stored.request.assistantMessageId)
        assertEquals(GenerationEffort.HIGH, stored.request.effort)
        assertEquals(true, stored.request.fast)
    }

    private fun target(
        streaming: Boolean = true,
        effortLevels: List<GenerationEffort> = emptyList(),
        fastMode: Boolean = false,
    ) = AiTarget(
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
        capabilities = AiTargetCapabilities(
            streaming = streaming,
            persistentSession = true,
            structuredJson = false,
            usage = true,
            reasoning = false,
            tools = false,
            effortLevels = effortLevels,
            fastMode = fastMode,
        ),
        limits = AiTargetLimits(maximumContextBytes = null, maximumOutputBytes = null),
        executionProfiles = listOf(AiExecutionProfile("cpu", available = true)),
    )
}
