package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Roadmap D248: the first speakable sentence of a reply picks its voice once. */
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
    fun latinOrUndecidableTextKeepsTheInterfaceLanguage() {
        assertEquals(listOf("zh-CN"), ReadAloudPolicy.languageTags("Hello there.", "zh-CN", null))
        assertEquals(listOf("ar"), ReadAloudPolicy.languageTags("Hello there.", "ar", null))
        assertEquals(listOf("fr-FR"), ReadAloudPolicy.languageTags("Hello there.", "fr-FR", null))
        assertEquals(listOf("ja-JP"), ReadAloudPolicy.languageTags("42", "ja-JP", null))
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
