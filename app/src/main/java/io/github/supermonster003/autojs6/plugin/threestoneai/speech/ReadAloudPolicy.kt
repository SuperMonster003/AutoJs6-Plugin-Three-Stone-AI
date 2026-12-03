package io.github.supermonster003.autojs6.plugin.threestoneai.speech

/** The read-aloud entry in a reply's message menu (roadmap D10, D18). */
internal enum class ReadAloudMenuItem {
    READ,
    STOP,
}

/** What a reply looks like to the read-aloud rules, without the chat's message types. */
internal data class ReadableReply(
    val messageId: Long,
    val isAssistant: Boolean,
    val complete: Boolean,
    val text: String,
)

internal object ReadAloudPolicy {
    /**
     * "Read aloud" for a finished, non-empty reply; "Stop reading" for the reply being read
     * (also while it still streams); nothing when no engine is installed (D8).
     */
    fun menuItem(reply: ReadableReply, readingMessageId: Long?, engineAvailable: Boolean): ReadAloudMenuItem? = when {
        !engineAvailable || !reply.isAssistant -> null
        readingMessageId == reply.messageId -> ReadAloudMenuItem.STOP
        reply.complete && reply.text.isNotBlank() -> ReadAloudMenuItem.READ
        else -> null
    }

    /**
     * Whether a reply that starts now is read while it streams: the automatic setting (D10), every
     * turn of a voice conversation (D13) and the turn answering a voice command (D36).
     */
    fun readsNewReply(
        autoRead: Boolean,
        voiceConversation: Boolean,
        voiceCommandTurn: Boolean,
        engineAvailable: Boolean,
    ): Boolean = engineAvailable && (autoRead || voiceConversation || voiceCommandTurn)

    /**
     * Engine languages to try in order (D19, D36): a valid voice-command language first, then the
     * interface language; when none is supported the engine keeps its default voice.
     */
    fun languageTags(interfaceTag: String, voiceCommandTag: String?): List<String> =
        listOfNotNull(voiceCommandTag, interfaceTag).distinct()

    /**
     * Engine languages to try for a reply whose first speakable sentence is [sentence] (roadmap D248, revises D19): the
     * script of the sentence picks the language once per reply. A preferred language (the voice command's, then the
     * interface's) that writes in that script keeps its place and region; otherwise the script's language comes first
     * and the preferred ones follow. Latin letters or no decidable script keep the preferred languages.
     */
    fun languageTags(sentence: String, interfaceTag: String, voiceCommandTag: String?): List<String> {
        val preferred = languageTags(interfaceTag, voiceCommandTag)
        val script = ReplyScript.of(sentence) ?: return preferred
        val compatible = preferred.firstOrNull(script::writes) ?: return (listOf(script.languageTag) + preferred).distinct()
        return (listOf(compatible) + preferred).distinct()
    }
}

/**
 * The non-Latin scripts that pick a reply's voice (roadmap D248). [languages] write in the script; [languageTag] is asked
 * for when none of the preferred languages does.
 */
internal enum class ReplyScript(val languageTag: String, private val languages: Set<String>) {
    HAN("zh-CN", setOf("zh", "ja")),
    KANA("ja-JP", setOf("ja")),
    HANGUL("ko-KR", setOf("ko")),
    CYRILLIC("ru-RU", setOf("ru", "uk", "be", "bg", "sr", "mk", "kk", "ky", "tg", "mn")),
    ARABIC("ar", setOf("ar", "fa", "ur"));

    fun writes(languageTag: String): Boolean = languageTag.substringBefore('-').lowercase() in languages

    companion object {
        /** Whether [text] has a letter at all; digits, punctuation and emoji alone cannot pick a voice. */
        fun hasLetter(text: String): Boolean = text.codePoints().anyMatch(Character::isLetter)

        /**
         * The script of [text], or null for Latin letters and for text without letters. Any kana makes it Japanese, with
         * its Han characters. Otherwise the scripts are weighed: a Han character counts like a word, Hangul, Cyrillic,
         * Arabic and Latin count by words, so "TextToSpeech 接口的用法" is Chinese and "This is 中文 text" is not. The
         * heaviest non-Latin script wins when it weighs at least as much as the Latin words.
         */
        fun of(text: String): ReplyScript? {
            val weights = HashMap<Character.UnicodeScript, Int>()
            var previous: Character.UnicodeScript? = null
            text.codePoints().forEach { codePoint ->
                val script = if (Character.isLetter(codePoint)) Character.UnicodeScript.of(codePoint) else null
                when (script) {
                    Character.UnicodeScript.HAN,
                    Character.UnicodeScript.HIRAGANA,
                    Character.UnicodeScript.KATAKANA,
                    -> weights.merge(script, 1, Int::plus)
                    null -> Unit
                    else -> if (script != previous) weights.merge(script, 1, Int::plus)
                }
                previous = script
            }
            val han = weights[Character.UnicodeScript.HAN] ?: 0
            val kana = (weights[Character.UnicodeScript.HIRAGANA] ?: 0) + (weights[Character.UnicodeScript.KATAKANA] ?: 0)
            val candidates = listOf(
                if (kana > 0) KANA to kana + han else HAN to han,
                HANGUL to (weights[Character.UnicodeScript.HANGUL] ?: 0),
                CYRILLIC to (weights[Character.UnicodeScript.CYRILLIC] ?: 0),
                ARABIC to (weights[Character.UnicodeScript.ARABIC] ?: 0),
            )
            val (script, weight) = candidates.maxBy { it.second }
            val latin = weights[Character.UnicodeScript.LATIN] ?: 0
            return script.takeIf { weight > 0 && weight >= latin }
        }
    }
}

/**
 * How one reading picks its voice (roadmap D248): the first sentence that has letters and is not a hint for a skipped
 * code block or table decides; [fallback] holds until then and for a reply without such a sentence.
 */
internal class ReadingLanguage(
    private val interfaceTag: String,
    private val voiceCommandTag: String?,
    private val hints: Set<String> = emptySet(),
) {
    val fallback: List<String> get() = ReadAloudPolicy.languageTags(interfaceTag, voiceCommandTag)

    /** The languages to try once [sentence] arrives, or null when it cannot decide. */
    fun decide(sentence: String): List<String>? = when {
        sentence.trim() in hints || !ReplyScript.hasLetter(sentence) -> null
        else -> ReadAloudPolicy.languageTags(sentence, interfaceTag, voiceCommandTag)
    }
}
