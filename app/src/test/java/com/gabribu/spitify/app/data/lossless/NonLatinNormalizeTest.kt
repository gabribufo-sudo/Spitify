package com.gabribu.spitify.data.lossless

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NonLatinNormalizeTest {
    @Test
    fun japaneseTitlesSurviveNormalization() {
        assertEquals("å¤œã«é§†ã‘ã‚‹", LosslessMusicApi.normalizeText("å¤œã«é§†ã‘ã‚‹"))
        assertEquals("ãŒã‚‰ããŸ", LosslessMusicApi.normalizeText("ãŒã‚‰ããŸ"))
        assertTrue(LosslessMusicApi.normalizeText("ã‚¢ã‚¤ãƒ‰ãƒ« (Idol)").startsWith("ã‚¢ã‚¤ãƒ‰ãƒ«"))
    }

    @Test
    fun koreanAndIndicSurvive() {
        assertEquals("ì‚¬ëž‘", LosslessMusicApi.normalizeText("ì‚¬ëž‘"))
        assertEquals("à¤¤à¥à¤® à¤¹à¥€ à¤¹à¥‹", LosslessMusicApi.normalizeText("à¤¤à¥à¤® à¤¹à¥€ à¤¹à¥‹"))
    }

    @Test
    fun latinAccentsStillFolded() {
        assertEquals("cafe del mar", LosslessMusicApi.normalizeText("CafÃ©  del Mar!"))
        assertEquals("abc", LosslessMusicApi.normalizeText("ï¼¡ï¼¢ï¼£"))
    }
}

