package com.gabribu.spitify.data.lyrics

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LyricsRtlTest {

    @Test
    fun isRtlText_arabicPhrases_returnTrue() {
        assertThat(isRtlText("Ø­Ø¨ÙŠØ¨ÙŠ ÙŠØ§ Ù†ÙˆØ± Ø§Ù„Ø¹ÙŠÙ†")).isTrue()
        assertThat(isRtlText("ÙŠØ§ Ù…Ø³Ø§ÙØ± ÙˆØ­Ø¯Ùƒ")).isTrue()
        assertThat(isRtlText("Ø§Ù†Øª Ø¹Ù…Ø±ÙŠ")).isTrue()
    }

    @Test
    fun isRtlText_hebrewAndFarsi_returnTrue() {
        assertThat(isRtlText("×©×œ×•× ×¢×œ×™×›×")).isTrue()
        assertThat(isRtlText("Ø§ÛŒ Ø§ÛŒØ±Ø§Ù† Ø§ÛŒ Ù…Ø±Ø² Ù¾Ø±Ú¯Ù‡Ø±")).isTrue()
    }

    @Test
    fun isRtlText_latinText_returnsFalse() {
        assertThat(isRtlText("Never gonna give you up")).isFalse()
        assertThat(isRtlText("Habibi ya nour el ain")).isFalse()
        assertThat(isRtlText("Hello World 123")).isFalse()
    }

    @Test
    fun isRtlText_indicScriptsAreLeftToRight() {
        // Gurmukhi, Devanagari and friends are bidi class L: treating one as
        // RTL mirrors its layout direction and offsets the whole line.
        assertThat(isRtlText("à¨¤à©‚à©° à¨¤à©‚à¨‚ à¨¤à©‚ à¨µà¨šà¨¦à©‡ à¨¨à©‡à©œà©‡")).isFalse()
        assertThat(isRtlText("à¤®à¥ˆà¤‚ à¤¤à¥‡ra à¤¨à¤¹à¥€à¤‚ à¤¹à¤¾à¤")).isFalse()
        assertThat(isRtlText("à®‡à®¤à®¯à®®à¯ thudikkuthu")).isFalse()
    }

    @Test
    fun isRtlText_arabicWithLeadingSymbolsAndPunctuation_returnsTrue() {
        assertThat(isRtlText("â™ª Ø­Ø¨ÙŠØ¨ÙŠ â™ª")).isTrue()
        assertThat(isRtlText("(Ø­Ø¨ÙŠØ¨ÙŠ ÙŠØ§ Ù†ÙˆØ± Ø§Ù„Ø¹ÙŠÙ†)")).isTrue()
        assertThat(isRtlText("1. Ø­Ø¨ÙŠØ¨ÙŠ")).isTrue()
        assertThat(isRtlText("2024 Ø³Ù†Ø© Ø³Ø¹ÙŠØ¯Ø©")).isTrue()
    }

    @Test
    fun isRtlText_mixedEnglishAndArabic_dominantArabicReturnsTrue() {
        assertThat(isRtlText("DJ Snake Ø­Ø¨ÙŠØ¨ÙŠ ÙŠØ§ Ù†ÙˆØ± Ø§Ù„Ø¹ÙŠÙ†")).isTrue()
    }

    @Test
    fun isRtlText_blankOrNullOrPunctuationOnly_returnsFalse() {
        assertThat(isRtlText(null)).isFalse()
        assertThat(isRtlText("")).isFalse()
        assertThat(isRtlText("   ")).isFalse()
        assertThat(isRtlText("â™ªâ™ªâ™ª")).isFalse()
        assertThat(isRtlText("12345")).isFalse()
        assertThat(isRtlText("... !?")).isFalse()
    }

    @Test
    fun lyricLine_isRtl_respectsTextAndSyllables() {
        val arabicLine = LyricLine(
            timeMs = 1000L,
            text = "Ø­Ø¨ÙŠØ¨ÙŠ ÙŠØ§ Ù†ÙˆØ± Ø§Ù„Ø¹ÙŠÙ†",
            syllables = listOf(
                LyricSyllable(timeMs = 1000L, durationMs = 500L, text = "Ø­Ø¨ÙŠØ¨ÙŠ "),
                LyricSyllable(timeMs = 1500L, durationMs = 500L, text = "ÙŠØ§ "),
                LyricSyllable(timeMs = 2000L, durationMs = 500L, text = "Ù†ÙˆØ± "),
                LyricSyllable(timeMs = 2500L, durationMs = 500L, text = "Ø§Ù„Ø¹ÙŠÙ†"),
            ),
        )
        assertThat(arabicLine.isRtl).isTrue()

        val englishLine = LyricLine(
            timeMs = 1000L,
            text = "Never gonna give you up",
            syllables = listOf(
                LyricSyllable(timeMs = 1000L, durationMs = 500L, text = "Never "),
                LyricSyllable(timeMs = 1500L, durationMs = 500L, text = "gonna "),
            ),
        )
        assertThat(englishLine.isRtl).isFalse()

        val emptyTextWithArabicSyllable = LyricLine(
            timeMs = 1000L,
            text = "",
            syllables = listOf(
                LyricSyllable(timeMs = 1000L, durationMs = 500L, text = "Ø­Ø¨ÙŠØ¨ÙŠ"),
            ),
        )
        assertThat(emptyTextWithArabicSyllable.isRtl).isTrue()
    }
}

