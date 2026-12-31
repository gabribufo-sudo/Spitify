package com.gabribu.vivify.data.lossless

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NonLatinNormalizeTest {
    @Test
    fun japaneseTitlesSurviveNormalization() {
        assertEquals("?????", LosslessMusicApi.normalizeText("?????"))
        assertEquals("????", LosslessMusicApi.normalizeText("????"))
        assertTrue(LosslessMusicApi.normalizeText("???? (Idol)").startsWith("????"))
    }

    @Test
    fun koreanAndIndicSurvive() {
        assertEquals("??", LosslessMusicApi.normalizeText("??"))
        assertEquals("??? ?? ??", LosslessMusicApi.normalizeText("??? ?? ??"))
    }

    @Test
    fun latinAccentsStillFolded() {
        assertEquals("cafe del mar", LosslessMusicApi.normalizeText("Café  del Mar!"))
        assertEquals("abc", LosslessMusicApi.normalizeText("ABC"))
    }
}

