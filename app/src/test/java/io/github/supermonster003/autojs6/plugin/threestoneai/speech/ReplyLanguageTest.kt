package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Roadmap D248, with D249 for Latin letters: the first speakable sentence of a reply picks its voice once. */
class ReplyLanguageTest {
    @Test
    fun eachScriptIsRecognized() {
        assertEquals(ReplyScript.HAN, ReplyScript.of("今天天气很好."))
        assertEquals(ReplyScript.KANA, ReplyScript.of("今日はいい天気です."))
        assertEquals(ReplyScript.KANA, ReplyScript.of("カタカナだけ"))
        assertEquals(ReplyScript.HANGUL, ReplyScript.of("오늘 날씨가 좋네요."))
        assertEquals(ReplyScript.CYRILLIC, ReplyScript.of("Сегодня хорошая погода."))
        assertEquals(ReplyScript.ARABIC, ReplyScript.of("الطقس جميل اليوم."))
        assertNull(ReplyScript.of("The weather is nice today."))
        assertNull(ReplyScript.of("Il fait beau aujourd'hui, à Paris."))
    }

    @Test
    fun mixedChineseAndEnglishFollowsTheHeavierScript() {
        assertEquals(ReplyScript.HAN, ReplyScript.of("TextToSpeech 接口的用法如下."))
        assertEquals(ReplyScript.HAN, ReplyScript.of("在 Android 上用 Kotlin 写."))
        assertEquals(ReplyScript.HAN, ReplyScript.of("OK, 好."))
        assertNull(ReplyScript.of("This is 中文 text in English."))
        assertNull(ReplyScript.of("Use the LiteRT-LM engine for 本地 models."))
    }

    @Test
    fun leadingPunctuationDigitsAndEmojiAreIgnored() {
        assertEquals(ReplyScript.HAN, ReplyScript.of("1. \"你好\", 世界!"))
        assertEquals(ReplyScript.HAN, ReplyScript.of("😀👍 好的, 我来回答."))
        assertEquals(ReplyScript.CYRILLIC, ReplyScript.of("2026 - (Привет)"))
        assertNull(ReplyScript.of("42"))
        assertNull(ReplyScript.of("... !? 😀"))
        assertTrue(ReplyScript.hasLetter("1. a"))
        assertFalse(ReplyScript.hasLetter("2026-12-03 😀 ..."))
    }

    @Test
    fun blankTextCannotDecide() {
        assertNull(ReplyScript.of(""))
        assertNull(ReplyScript.of(" \n\t"))
        val language = ReadingLanguage("en-US", null)
        assertNull(language.decide(""))
        assertNull(language.decide("   "))
        assertNull(language.decide("12."))
        assertEquals(listOf("en-US"), language.fallback)
    }

    @Test
    fun aDetectedLanguageComesBeforeTheInterfaceLanguage() {
        assertEquals(listOf("zh-CN", "en-US"), ReadAloudPolicy.languageTags("你好, 世界.", "en-US", null))
        assertEquals(listOf("zh-CN", "ar"), ReadAloudPolicy.languageTags("你好, 世界.", "ar", null))
        assertEquals(listOf("ja-JP", "zh-CN"), ReadAloudPolicy.languageTags("こんにちは.", "zh-CN", null))
        assertEquals(listOf("ko-KR", "en-US"), ReadAloudPolicy.languageTags("안녕하세요.", "en-US", null))
        assertEquals(listOf("ru-RU", "fr-FR"), ReadAloudPolicy.languageTags("Привет.", "fr-FR", null))
        assertEquals(listOf("ar", "es-ES"), ReadAloudPolicy.languageTags("مرحبا.", "es-ES", null))
    }

    @Test
    fun latinLettersAskForEnglishBeforeANonLatinInterfaceLanguage() {
        // Q106 / D249: the interfaces that do not write in Latin letters (P6-6b: a Chinese voice read 81 characters of
        // English in 249 ms).
        val english = "The weather is nice today. Let us take a walk in the park."
        listOf("zh-CN", "zh-TW", "zh-HK", "ja-JP", "ko-KR", "ru-RU", "ar").forEach { tag ->
            assertEquals(tag, listOf("en-US", tag), ReadAloudPolicy.languageTags(english, tag, null))
        }
        assertEquals(listOf("en-US", "zh-CN"), ReadingLanguage("zh-CN", null).decide("Hello there."))
    }

    @Test
    fun aLatinInterfaceLanguageKeepsLatinLetters() {
        listOf("en-US", "en-GB", "fr-FR", "es-ES", "de-DE").forEach { tag ->
            assertEquals(tag, listOf(tag), ReadAloudPolicy.languageTags("Hello there.", tag, null))
        }
        assertEquals(listOf("fr-FR"), ReadAloudPolicy.languageTags("Il fait beau aujourd'hui, à Paris.", "fr-FR", null))
        assertEquals(listOf("es-ES"), ReadAloudPolicy.languageTags("Hace buen tiempo hoy.", "es-ES", null))
    }

    @Test
    fun theFirstPreferredLanguageInLatinLettersComesFirst() {
        // Only the voice command's language writes in Latin letters, or only the interface's.
        assertEquals(listOf("en-US", "zh-CN"), ReadAloudPolicy.languageTags("Sure, here it is.", "zh-CN", "en-US"))
        assertEquals(listOf("fr-FR", "ar"), ReadAloudPolicy.languageTags("Sure, here it is.", "ar", "fr-FR"))
        assertEquals(listOf("en-GB", "zh-CN"), ReadAloudPolicy.languageTags("Sure, here it is.", "en-GB", "zh-CN"))
        assertEquals(listOf("es-ES", "ja-JP"), ReadAloudPolicy.languageTags("Sure, here it is.", "es-ES", "ja-JP"))
        // Both do: the voice command's first, as before.
        assertEquals(listOf("en-US", "fr-FR"), ReadAloudPolicy.languageTags("Sure, here it is.", "fr-FR", "en-US"))
        // Neither does: English first, then both.
        assertEquals(listOf("en-US", "ru-RU", "zh-CN"), ReadAloudPolicy.languageTags("Sure, here it is.", "zh-CN", "ru-RU"))
        // Languages in other scripts (Greek, Thai, Hindi) do not write in Latin letters either.
        assertEquals(listOf("en-US", "el-GR"), ReadAloudPolicy.languageTags("Sure, here it is.", "el-GR", null))
        assertEquals(listOf("en-US", "th-TH"), ReadAloudPolicy.languageTags("Sure, here it is.", "th-TH", null))
        assertTrue(ReplyScript.writesLatin("en-US"))
        assertTrue(ReplyScript.writesLatin("fr"))
        assertTrue(ReplyScript.writesLatin("vi-VN"))
        assertFalse(ReplyScript.writesLatin("zh-Hans-CN"))
        assertFalse(ReplyScript.writesLatin("ar"))
        assertFalse(ReplyScript.writesLatin("hi-IN"))
    }

    @Test
    fun mixedChineseAndEnglishPicksOneLanguageEitherWay() {
        assertEquals(listOf("en-US", "zh-CN"), ReadAloudPolicy.languageTags("This is 中文 text in English.", "zh-CN", null))
        assertEquals(listOf("en-US", "zh-CN"), ReadAloudPolicy.languageTags("Use the LiteRT-LM engine for 本地 models.", "zh-CN", null))
        assertEquals(listOf("zh-CN"), ReadAloudPolicy.languageTags("TextToSpeech 接口的用法如下.", "zh-CN", null))
        assertEquals(listOf("zh-CN", "en-US"), ReadAloudPolicy.languageTags("在 Android 上用 Kotlin 写.", "en-US", null))
        assertEquals(listOf("en-US"), ReadAloudPolicy.languageTags("This is 中文 text in English.", "en-US", null))
    }

    @Test
    fun textWithoutADecidableScriptKeepsThePreferredLanguages() {
        assertEquals(listOf("ja-JP"), ReadAloudPolicy.languageTags("42", "ja-JP", null))
        assertEquals(listOf("zh-CN"), ReadAloudPolicy.languageTags("... !? 😀", "zh-CN", null))
        assertEquals(listOf("en-US", "zh-CN"), ReadAloudPolicy.languageTags("2026-12-03", "zh-CN", "en-US"))
        // Digits and punctuation alone never decide; the fallback holds until a sentence with letters.
        val language = ReadingLanguage("zh-CN", null)
        assertNull(language.decide("1. 2. 3."))
        assertEquals(listOf("zh-CN"), language.fallback)
        // Greek, Thai: neither Latin letters nor a script that picks a voice.
        assertFalse(ReplyScript.latin("Καλημέρα κόσμε."))
        assertEquals(listOf("zh-CN"), ReadAloudPolicy.languageTags("Καλημέρα κόσμε.", "zh-CN", null))
        assertEquals(listOf("el-GR"), ReadAloudPolicy.languageTags("Καλημέρα κόσμε.", "el-GR", null))
        assertTrue(ReplyScript.latin("Hello, 世界 and friends."))
        assertFalse(ReplyScript.latin("42"))
    }

    @Test
    fun aCompatibleInterfaceLanguageKeepsItsRegion() {
        assertEquals(listOf("zh-TW"), ReadAloudPolicy.languageTags("你好, 世界.", "zh-TW", null))
        assertEquals(listOf("zh-HK"), ReadAloudPolicy.languageTags("你好, 世界.", "zh-HK", null))
        assertEquals(listOf("zh-Hans-CN"), ReadAloudPolicy.languageTags("你好.", "zh-Hans-CN", null))
        // A Japanese interface keeps Japanese for a start with Han characters only.
        assertEquals(listOf("ja-JP"), ReadAloudPolicy.languageTags("東京都.", "ja-JP", null))
        assertEquals(listOf("ja-JP"), ReadAloudPolicy.languageTags("今日は晴れ.", "ja-JP", null))
        assertEquals(listOf("ko-KR"), ReadAloudPolicy.languageTags("안녕하세요.", "ko-KR", null))
        assertEquals(listOf("uk-UA"), ReadAloudPolicy.languageTags("Привіт.", "uk-UA", null))
        assertEquals(listOf("fa-IR"), ReadAloudPolicy.languageTags("سلام.", "fa-IR", null))
        // Kana are not written in Chinese.
        assertEquals(listOf("ja-JP", "zh-TW"), ReadAloudPolicy.languageTags("ありがとう.", "zh-TW", null))
    }

    @Test
    fun aVoiceCommandLanguageStaysPreferred() {
        assertEquals(listOf("en-US", "zh-CN"), ReadAloudPolicy.languageTags("Sure, here it is.", "zh-CN", "en-US"))
        assertEquals(listOf("zh-CN", "en-US"), ReadAloudPolicy.languageTags("好的.", "zh-CN", "en-US"))
        assertEquals(listOf("zh-TW", "en-US"), ReadAloudPolicy.languageTags("好的.", "en-US", "zh-TW"))
        assertEquals(listOf("ja-JP", "en-US", "fr-FR"), ReadAloudPolicy.languageTags("はい.", "fr-FR", "en-US"))
    }

    @Test
    fun hintsForSkippedBlocksNeverDecide() {
        val language = ReadingLanguage("en-US", null, setOf("Code block skipped.", "Table skipped."))
        assertNull(language.decide("Code block skipped."))
        assertNull(language.decide(" Table skipped. "))
        assertEquals(listOf("zh-CN", "en-US"), language.decide("这段代码打印问候语."))
        assertEquals(listOf("en-US"), language.decide("It prints a greeting."))
    }
}
