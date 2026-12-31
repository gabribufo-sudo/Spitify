package com.gabribu.vivify.data.lyrics

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LyricsRtlTest {

    @Test
    fun isRtlText_arabicPhrases_returnTrue() {
        assertThat(isRtlText("????? ?? ??? ?????")).isTrue()
        assertThat(isRtlText("?? ????? ????")).isTrue()
        assertThat(isRtlText("??? ????")).isTrue()
    }

    @Test
    fun isRtlText_hebrewAndFarsi_returnTrue() {
        assertThat(isRtlText("???? ?????")).isTrue()
        assertThat(isRtlText("?? ????? ?? ??? ?????")).isTrue()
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
        assertThat(isRtlText("??? ??? ?? ???? ????")).isFalse()
        assertThat(isRtlText("??? ??ra ???? ???")).isFalse()
        assertThat(isRtlText("????? thudikkuthu")).isFalse()
    }

    @Test
    fun isRtlText_arabicWithLeadingSymbolsAndPunctuation_returnsTrue() {
        assertThat(isRtlText("? ????? ?")).isTrue()
        assertThat(isRtlText("(????? ?? ??? ?????)")).isTrue()
        assertThat(isRtlText("1. ?????")).isTrue()
        assertThat(isRtlText("2024 ??? ?????")).isTrue()
    }

    @Test
    fun isRtlText_mixedEnglishAndArabic_dominantArabicReturnsTrue() {
        assertThat(isRtlText("DJ Snake ????? ?? ??? ?????")).isTrue()
    }

    @Test
    fun isRtlText_blankOrNullOrPunctuationOnly_returnsFalse() {
        assertThat(isRtlText(null)).isFalse()
        assertThat(isRtlText("")).isFalse()
        assertThat(isRtlText("   ")).isFalse()
        assertThat(isRtlText("???")).isFalse()
        assertThat(isRtlText("12345")).isFalse()
        assertThat(isRtlText("... !?")).isFalse()
    }

    @Test
    fun lyricLine_isRtl_respectsTextAndSyllables() {
        val arabicLine = LyricLine(
            timeMs = 1000L,
            text = "????? ?? ??? ?????",
            syllables = listOf(
                LyricSyllable(timeMs = 1000L, durationMs = 500L, text = "????? "),
                LyricSyllable(timeMs = 1500L, durationMs = 500L, text = "?? "),
                LyricSyllable(timeMs = 2000L, durationMs = 500L, text = "??? "),
                LyricSyllable(timeMs = 2500L, durationMs = 500L, text = "?????"),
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
                LyricSyllable(timeMs = 1000L, durationMs = 500L, text = "?????"),
            ),
        )
        assertThat(emptyTextWithArabicSyllable.isRtl).isTrue()
    }
}

