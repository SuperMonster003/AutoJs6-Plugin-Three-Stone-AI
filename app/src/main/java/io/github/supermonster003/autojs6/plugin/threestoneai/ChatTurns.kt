package io.github.supermonster003.autojs6.plugin.threestoneai

import io.github.supermonster003.autojs6.plugin.threestoneai.backend.AiTarget
import io.github.supermonster003.autojs6.plugin.threestoneai.backend.GenerationEffort

/** The two messages a turn adds: what was asked and the reply that is generated for it. */
internal data class ChatTurn(val user: ChatMessage, val reply: ChatMessage)

/** A turn appended to a conversation of the history, with the request that generates its reply. */
internal data class ChatStoredTurn(val conversation: StoredConversation, val request: ChatTurnRequest)

/**
 * How a turn of a conversation begins (roadmap P6-5, D213), shared by the chat screen, which keeps the shown
 * conversation itself, and by the conversation of the resident listener, which only has the history: the prompt, the
 * target's readiness, effort and fast mode, the two messages and the request for [ChatGenerationCoordinator.start].
 */
internal object ChatTurns {
    fun prompt(text: String): String = text.trim().take(ChatConversationPolicy.MAXIMUM_INPUT_CHARACTERS)

    fun ready(target: AiTarget?): Boolean =
        target?.configured == true && target.available && target.capabilities.streaming

    /** Effort sent with the turn: the conversation's choice or the profile default, if the target supports it (D72). */
    fun effort(target: AiTarget, override: GenerationEffort?): GenerationEffort? =
        if (target.capabilities.effortLevels.isEmpty()) null else override ?: target.defaultEffort

    /** Fast mode sent with the turn: the conversation's choice or the profile default, if the target supports it. */
    fun fast(target: AiTarget, override: Boolean?): Boolean? =
        if (!target.capabilities.fastMode) null else override ?: target.defaultFast

    /** The turn's messages; [allocateId] is called for the user message first, then for the reply. */
    fun begin(
        prompt: String,
        attachments: List<ChatAttachment>,
        target: AiTarget,
        allocateId: () -> Long,
    ): ChatTurn = ChatTurn(
        user = ChatMessage(
            id = allocateId(),
            role = ChatMessageRole.USER,
            text = prompt,
            attachments = attachments,
        ),
        reply = ChatMessage(
            id = allocateId(),
            role = ChatMessageRole.ASSISTANT,
            text = "",
            status = ChatMessageStatus.GENERATING,
            target = ConversationTargetSnapshot.from(target),
        ),
    )

    /** The request of [turn]; [transcript] is the conversation's shown path including the turn. */
    fun request(
        conversationId: String,
        turn: ChatTurn,
        target: AiTarget,
        transcript: List<ChatMessage>,
        contextState: ConversationContextState,
        settings: ChatUiSettings,
        effortOverride: GenerationEffort?,
        fastOverride: Boolean?,
    ) = ChatTurnRequest(
        conversationId = conversationId,
        assistantMessageId = turn.reply.id,
        target = target,
        executionProfileId = target.chatExecutionProfileId(),
        prompt = turn.user.text,
        transcript = transcript,
        contextState = contextState,
        settings = settings,
        effort = effort(target, effortOverride),
        fast = fast(target, fastOverride),
        promptAttachments = turn.user.attachments,
    )

    /**
     * Appends a turn to [stored], or begins the conversation [newConversationId] when there is none to continue, as the
     * chat does it: a new conversation starts from the profile defaults (D72), a continued one keeps its choices.
     */
    fun append(
        stored: StoredConversation?,
        newConversationId: () -> String,
        prompt: String,
        target: AiTarget,
        settings: ChatUiSettings,
        untitled: String,
        nowMillis: Long,
    ): ChatStoredTurn {
        val earlier = ChatConversationPolicy.restore(stored?.messages.orEmpty(), generatingMessageId = null)
        var nextId = ChatBranchPolicy.maximumId(earlier) + 1L
        val turn = begin(prompt, emptyList(), target) { nextId++ }
        val transcript = earlier + turn.user + turn.reply
        val conversation = StoredConversation(
            id = stored?.id ?: newConversationId(),
            title = ConversationHistoryPolicy.titleFor(transcript, untitled),
            createdAtMillis = stored?.createdAtMillis ?: nowMillis,
            updatedAtMillis = nowMillis.coerceAtLeast(stored?.createdAtMillis ?: nowMillis),
            target = ConversationTargetSnapshot.from(target),
            messages = transcript,
            contextState = stored?.contextState ?: ConversationContextState.EMPTY,
            effortOverride = stored?.effortOverride,
            fastOverride = stored?.fastOverride,
        )
        val request = request(
            conversationId = conversation.id,
            turn = turn,
            target = target,
            transcript = transcript,
            contextState = conversation.contextState,
            settings = settings,
            effortOverride = conversation.effortOverride,
            fastOverride = conversation.fastOverride,
        )
        return ChatStoredTurn(conversation, request)
    }
}
