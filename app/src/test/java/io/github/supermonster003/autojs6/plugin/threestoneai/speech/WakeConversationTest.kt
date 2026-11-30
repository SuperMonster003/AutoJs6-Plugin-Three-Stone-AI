package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The conversation after a wake word (roadmap P6-5, D206, D211 - D213): routes, rounds, interruptions, yielding. */
class WakeConversationTest {
    private val port = FakePort()
    private val continuity = WakeContinuity()
    private val conversation = WakeConversation(port, continuity)

    @Test
    fun withoutAScreenTheSentenceIsSentAndReadAndTheListenerWaitsAgain() {
        conversation.onWake("Hey Stone")
        assertEquals(VoicePhase.LISTENING, conversation.phase)
        conversation.onPartial("what")
        conversation.onRound("what time is it")
        assertEquals(VoicePhase.THINKING, conversation.phase)
        assertEquals(listOf("what time is it" to null), port.started)
        assertTrue(port.watching)
        assertEquals("c1", conversation.conversationId)

        conversation.onText("c1", 2L, "It is ")
        conversation.onReadingStarted(2L)
        assertEquals(VoicePhase.SPEAKING, conversation.phase)
        port.generating = null
        conversation.onCompleted("c1", 2L, "It is noon.")
        assertEquals(listOf("It is ", "It is noon.!"), port.speech.fed)
        assertEquals(VoicePhase.SPEAKING, conversation.phase)
        conversation.onReadingEnded(2L)
        assertEquals(VoicePhase.IDLE, conversation.phase)
        assertFalse(port.watching)
        assertNull(conversation.note)
    }

    @Test
    fun theNextSentenceWithinFiveMinutesContinues() {
        answer()
        port.now += WakeContinuity.WINDOW_MILLIS - 1L
        answer()
        port.now += WakeContinuity.WINDOW_MILLIS
        answer()
        assertEquals(listOf(null, "c1", null), port.started.map { it.second })
    }

    @Test
    fun aRoundWithoutASentenceGoesBackToWaiting() {
        conversation.onWake(null)
        conversation.onRound(null)
        assertEquals(VoicePhase.IDLE, conversation.phase)
        assertTrue(port.started.isEmpty())
    }

    @Test
    fun aReplyWithoutAnEngineEndsWithItsText() {
        port.speech.available = false
        conversation.onWake(null)
        conversation.onRound("hello")
        assertEquals(VoicePhase.THINKING, conversation.phase)
        port.generating = null
        conversation.onCompleted("c1", 2L, "Hi.")
        assertEquals(VoicePhase.IDLE, conversation.phase)
    }

    @Test
    fun aRefusedTurnIsExplainedUntilTheNextWakeWord() {
        WakeNote.entries.forEach { note ->
            port.refusal = note
            conversation.onWake(null)
            assertNull(conversation.note)
            conversation.onRound("hello")
            assertEquals(note, conversation.note)
            assertEquals(VoicePhase.IDLE, conversation.phase)
            assertFalse(port.watching)
        }
        // Giving up changes nothing about what the next wake word continues.
        assertNull(continuity.candidate(port.now))
    }

    @Test
    fun aFailedReplySaysSo() {
        conversation.onWake(null)
        conversation.onRound("hello")
        port.generating = null
        conversation.onFailed("c1", 2L)
        assertEquals(WakeNote.FAILED, conversation.note)
        assertEquals(VoicePhase.IDLE, conversation.phase)
        assertEquals(1, port.speech.stops)
        // It is still the conversation to open and to continue.
        assertEquals("c1", conversation.conversationId)
    }

    @Test
    fun aWakeWordWhileThinkingStopsTheReplyAndListens() {
        conversation.onWake(null)
        conversation.onRound("first")
        conversation.onWake(null)
        assertEquals(listOf("stopReading", "stopGeneration"), port.order)
        assertEquals(VoicePhase.LISTENING, conversation.phase)
        conversation.onRound("second")
        assertEquals(listOf("first" to null, "second" to "c1"), port.started)
        // Late events of the reply that was stopped are not those of the new one.
        conversation.onCompleted("c1", 2L, "old")
        assertEquals(VoicePhase.THINKING, conversation.phase)
    }

    @Test
    fun aWakeWordWhileReadingStopsTheReadingFirst() {
        conversation.onWake(null)
        conversation.onRound("first")
        conversation.onReadingStarted(2L)
        port.generating = null
        conversation.onCompleted("c1", 2L, "A long answer.")
        conversation.onWake(null)
        // Complete already: there is nothing to stop but the sound.
        assertEquals(listOf("stopReading"), port.order)
        assertEquals(VoicePhase.LISTENING, conversation.phase)
        conversation.onRound(null)
        assertEquals(VoicePhase.IDLE, conversation.phase)
    }

    @Test
    fun aWakeWordInTheSentenceBeingReadIsIgnored() {
        conversation.onWake(null)
        conversation.onRound("what is your name")
        conversation.onReadingStarted(2L)
        port.speech.soundingNow = listOf("Say Hey Stone to wake me.")
        conversation.onWake("Hey Stone")
        assertEquals(VoicePhase.SPEAKING, conversation.phase)
        assertTrue(port.order.isEmpty())
        assertEquals(1, port.discarded)
        conversation.onPartial("to wake me")
        conversation.onRound("to wake me")
        assertEquals(VoicePhase.SPEAKING, conversation.phase)
        assertEquals(1, port.started.size)

        // The next sentence has no wake word: interrupted again.
        port.speech.soundingNow = listOf("What can I do for you?")
        conversation.onWake("Hey Stone")
        assertEquals(VoicePhase.LISTENING, conversation.phase)
    }

    @Test
    fun theChatOnTheScreenTakesTheRound() {
        val chat = FakeChat()
        port.chat = chat
        port.route = WakeRoute.CHAT
        conversation.onWake(null)
        assertEquals(VoicePhase.IDLE, conversation.phase)
        conversation.onPartial("what")
        assertEquals("what", chat.turns.single().partial)
        conversation.onRound("what time is it")
        assertTrue(chat.turns.single().ended)
        assertEquals("what time is it", chat.turns.single().text)
        assertTrue(port.started.isEmpty())
        assertFalse(port.watching)
    }

    @Test
    fun aHitTheChatIgnoresGoesNowhere() {
        val chat = FakeChat(accepts = false)
        port.chat = chat
        port.route = WakeRoute.CHAT
        conversation.onWake(null)
        assertEquals(1, port.discarded)
        conversation.onRound("text of the discarded round")
        assertTrue(port.started.isEmpty())
        assertEquals(0, chat.changes)
        // The next hit is a new one.
        chat.accepts = true
        conversation.onWake(null)
        conversation.onRound("hello")
        assertEquals("hello", chat.turns.last().text)
    }

    @Test
    fun theChatThatOpensTakesTheRound() {
        port.route = WakeRoute.CHAT
        conversation.onWake(null)
        assertEquals(VoicePhase.LISTENING, conversation.phase)
        val turn = port.opened.single()
        conversation.onPartial("what")
        assertEquals("what", turn.partial)
        // It starts and takes the round from the inbox.
        val chat = FakeChat()
        port.chat = chat
        chat.onWake(turn)
        turn.shown = true
        conversation.onRound("what time is it")
        assertEquals("what time is it", turn.text)
        assertEquals(1, chat.changes)
        assertEquals(VoicePhase.IDLE, conversation.phase)
        assertTrue(port.started.isEmpty())
    }

    @Test
    fun aChatThatAppearsBeforeTheRoundEndsTakesIt() {
        // Hit without a screen; the user opens the chat meanwhile.
        conversation.onWake(null)
        val chat = FakeChat()
        port.chat = chat
        conversation.onRound("hello")
        assertEquals("hello", chat.turns.single().text)
        assertTrue(port.started.isEmpty())
        // Without a sentence it is not bothered.
        conversation.onWake(null)
        conversation.onRound(null)
        assertEquals(1, chat.turns.size)
    }

    @Test
    fun aChatThatDoesNotComeLeavesTheSentenceToTheService() {
        // Some systems drop screens opened from the background without an error.
        port.route = WakeRoute.CHAT
        conversation.onWake(null)
        conversation.onRound("hello")
        assertEquals(VoicePhase.LISTENING, conversation.phase)
        assertTrue("It may still open", port.started.isEmpty())
        port.pass(WakeConversation.OPENING_MILLIS)
        assertEquals(listOf("hello" to null), port.started)
        assertTrue(port.withdrawn.contains(port.opened.single()))
        assertEquals(VoicePhase.THINKING, conversation.phase)
        // A round in which nothing was said waits for nothing.
        port.generating = null
        conversation.onCompleted("c1", 2L, "Hi.")
        conversation.onReadingEnded(2L)
        conversation.onWake(null)
        conversation.onRound(null)
        assertEquals(VoicePhase.IDLE, conversation.phase)
        port.pass(WakeConversation.OPENING_MILLIS)
        assertEquals(1, port.started.size)
    }

    @Test
    fun aChatThatCannotBeOpenedIsNotWaitedFor() {
        port.route = WakeRoute.CHAT
        port.opens = false
        conversation.onWake(null)
        conversation.onRound("hello")
        assertEquals(listOf("hello" to null), port.started)
    }

    @Test
    fun aChatThatOpensAfterTheSentenceTakesIt() {
        port.route = WakeRoute.CHAT
        conversation.onWake(null)
        conversation.onRound("hello")
        port.pass(1_000L)
        // It starts and takes the round, which is over, from the inbox.
        val turn = port.opened.single()
        turn.shown = true
        assertEquals("hello", turn.text)
        assertTrue(turn.ended)
        port.pass(WakeConversation.OPENING_MILLIS)
        assertEquals(VoicePhase.IDLE, conversation.phase)
        assertTrue(port.started.isEmpty())
    }

    @Test
    fun whatWaitsForTheChatIsDroppedByTheNextHitAndByStop() {
        port.route = WakeRoute.CHAT
        conversation.onWake(null)
        conversation.onRound("first")
        conversation.onWake(null)
        assertTrue(port.opened.first().cancelled)
        conversation.onRound("second")
        conversation.stop()
        assertTrue(port.opened.last().cancelled)
        assertEquals(VoicePhase.IDLE, conversation.phase)
        port.pass(WakeConversation.OPENING_MILLIS)
        conversation.onWake(null)
        conversation.onRound("third")
        conversation.close()
        port.pass(WakeConversation.OPENING_MILLIS)
        assertTrue(port.started.isEmpty())
        assertEquals(VoicePhase.IDLE, conversation.phase)
    }

    @Test
    fun whatTheUserLeftIsNotSent() {
        val chat = FakeChat()
        port.chat = chat
        port.route = WakeRoute.CHAT
        conversation.onWake(null)
        // The chat was left while it listened.
        chat.turns.single().cancelled = true
        port.chat = null
        conversation.onRound("hello")
        assertTrue(port.started.isEmpty())
        assertEquals(VoicePhase.IDLE, conversation.phase)
    }

    @Test
    fun anInterruptedConversationContinuesInTheChat() {
        conversation.onWake(null)
        conversation.onRound("first")
        // Unlocked meanwhile.
        port.route = WakeRoute.CHAT
        conversation.onWake(null)
        assertEquals(listOf("stopReading", "stopGeneration"), port.order)
        assertEquals(1, port.opened.size)
        assertEquals("c1", continuity.candidate(port.now))
    }

    @Test
    fun aChatThatAttachesTakesOver() {
        conversation.onWake(null)
        conversation.onRound("first")
        conversation.onReadingStarted(2L)
        conversation.onReplaced()
        assertEquals(1, port.speech.stops)
        assertEquals(VoicePhase.IDLE, conversation.phase)
        // The reply goes on: it is not stopped, and its end is the chat's business.
        assertFalse(port.order.contains("stopGeneration"))
        conversation.onCompleted("c1", 2L, "text")
        assertEquals(VoicePhase.IDLE, conversation.phase)
        assertEquals("c1", continuity.candidate(port.now))
        // A listener without a conversation has nothing to give up.
        conversation.onReplaced()
        assertEquals(1, port.speech.stops)
    }

    @Test
    fun aReadingThatIsCutOffLetsTheReplyFinish() {
        conversation.onWake(null)
        conversation.onRound("first")
        conversation.onReadingStarted(2L)
        // Another app took the sound while the reply still grows.
        conversation.onReadingEnded(2L)
        assertEquals(VoicePhase.THINKING, conversation.phase)
        port.speech.reading = false
        port.generating = null
        conversation.onCompleted("c1", 2L, "text")
        assertEquals(VoicePhase.IDLE, conversation.phase)
    }

    @Test
    fun stopEndsTheRoundOrTheReplyAndTheListenerGoesOn() {
        conversation.onWake(null)
        conversation.stop()
        assertEquals(1, port.discarded)
        assertEquals(VoicePhase.IDLE, conversation.phase)
        conversation.onRound("said before stop")
        assertTrue(port.started.isEmpty())

        conversation.onWake(null)
        conversation.onRound("hello")
        conversation.stop()
        assertEquals(listOf("stopReading", "stopGeneration"), port.order)
        assertEquals(VoicePhase.IDLE, conversation.phase)
        // Nothing left to stop.
        conversation.stop()
        assertEquals(VoicePhase.IDLE, conversation.phase)
        answer()
        assertEquals(2, port.started.size)
    }

    @Test
    fun stopEndsTheRoundInTheChatToo() {
        val chat = FakeChat()
        port.chat = chat
        port.route = WakeRoute.CHAT
        conversation.onWake(null)
        conversation.stop()
        assertTrue(chat.turns.single().ended)
        assertNull(chat.turns.single().text)
        assertEquals(1, chat.changes)
        conversation.onRound("said before stop")
        assertEquals(1, chat.changes)
    }

    @Test
    fun aListenerThatGoesReadsNothingAndLetsTheReplyFinish() {
        conversation.onWake(null)
        conversation.onRound("hello")
        conversation.close()
        assertEquals(1, port.speech.stops)
        assertEquals(1, port.speech.releases)
        assertFalse(port.order.contains("stopGeneration"))
        assertFalse(port.watching)
        conversation.onWake(null)
        conversation.close()
        conversation.onRound("too late")
        assertEquals(1, port.started.size)
    }

    @Test
    fun theSpeechEngineGoesWhenNothingIsSaid() {
        conversation.onWake(null)
        conversation.idle()
        assertEquals(0, port.speech.releases)
        conversation.onRound(null)
        conversation.idle()
        assertEquals(1, port.speech.releases)
    }

    /** One wake word, answered and read to the end. */
    private fun answer() {
        conversation.onWake(null)
        conversation.onRound("hello")
        val id = port.started.size.toLong() * 2L
        val conversationId = conversation.conversationId!!
        port.generating = null
        conversation.onCompleted(conversationId, id, "Hi.")
        conversation.onReadingEnded(id)
        assertEquals(VoicePhase.IDLE, conversation.phase)
    }

    private class FakeChat(var accepts: Boolean = true) : WakeChat {
        val turns = ArrayList<WakeTurn>()
        var changes = 0

        override fun onWake(turn: WakeTurn): Boolean {
            if (accepts) turns += turn
            return accepts
        }

        override fun onWakeChanged(turn: WakeTurn) {
            if (turn.ended) changes++
        }
    }

    private inner class FakePort : WakePort {
        val speech = FakeReader()
        val started = ArrayList<Pair<String, String?>>()
        val opened = ArrayList<WakeTurn>()
        val withdrawn = ArrayList<WakeTurn>()
        val order = ArrayList<String>()
        var now = 1_000L
        var route = WakeRoute.BACKGROUND
        var chat: WakeChat? = null
        var refusal: WakeNote? = null
        var generating: Pair<String, Long>? = null
        var watching = false
        var discarded = 0
        var opens = true
        private val delayed = ArrayList<Pair<Long, () -> Unit>>()
        private var fresh = 0

        override val reader: WakeReader get() = speech
        override fun now() = now
        override fun keywords() = listOf("Hey Stone")
        override fun route() = route
        override fun chat() = chat

        override fun openChat(turn: WakeTurn): Boolean {
            opened += turn
            return opens
        }

        override fun later(delayMillis: Long, block: () -> Unit) {
            delayed += now + delayMillis to block
        }

        /** Lets [millis] go by and runs what is due meanwhile. */
        fun pass(millis: Long) {
            val end = now + millis
            while (true) {
                val next = delayed.filter { it.first <= end }.minByOrNull { it.first } ?: break
                delayed -= next
                now = next.first
                next.second()
            }
            now = end
        }

        override fun withdraw(turn: WakeTurn) {
            withdrawn += turn
        }

        override fun discardRound() {
            discarded++
        }

        override fun start(text: String, continueId: String?): WakeStart {
            refusal?.let { return WakeStart.Refused(it) }
            started += text to continueId
            val id = continueId ?: "c${++fresh}"
            val reply = started.size * 2L
            generating = id to reply
            return WakeStart.Started(id, reply)
        }

        override fun watch() {
            watching = true
        }

        override fun unwatch() {
            watching = false
        }

        override fun generating(conversationId: String, messageId: Long) = generating == conversationId to messageId

        override fun stopGeneration() {
            order += "stopGeneration"
            generating = null
        }

        override fun changed() = Unit
    }

    private inner class FakeReader : WakeReader {
        val fed = ArrayList<String>()
        var soundingNow = emptyList<String>()
        var available = true
        var reading = false
        var stops = 0
        var releases = 0

        override fun sounding() = soundingNow

        override fun begin(messageId: Long): Boolean {
            reading = available
            return available
        }

        override fun feed(text: String, final: Boolean): Boolean {
            if (reading) fed += if (final) "$text!" else text
            return reading
        }

        override fun stop() {
            stops++
            reading = false
            port.order += "stopReading"
        }

        override fun release() {
            releases++
        }
    }
}
