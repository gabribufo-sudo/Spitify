package com.gabribu.vivify.ui.theme

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.compose.ui.graphics.Color
import com.gabribu.vivify.data.local.AccentMode
import com.gabribu.vivify.data.local.ThemePreferences
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

class VivifyThemeTest {

    @Test
    fun VivifyDarkScheme_usesBrandColors() {
        val scheme = Md3SchemeBuilder.buildVivifyDarkScheme(amoled = false)

        assertThat(scheme.primary).isEqualTo(Color(0xFF9E4747))
        assertThat(scheme.onPrimary).isEqualTo(Color(0xFFF5ECEC))
        assertThat(scheme.surface).isEqualTo(Color(0xFF141111))
        assertThat(scheme.background).isEqualTo(Color(0xFF141111))
    }

    @Test
    fun VivifyDarkScheme_amoledUsesBlackBaseAndNearBlackContainers() {
        val scheme = Md3SchemeBuilder.buildVivifyDarkScheme(amoled = true)

        assertThat(scheme.primary).isEqualTo(Color(0xFF9E4747))
        assertThat(scheme.onPrimary).isEqualTo(Color(0xFFF5ECEC))
        assertThat(scheme.background).isEqualTo(Color.Black)
        assertThat(scheme.surface).isEqualTo(Color.Black)
        assertThat(scheme.surfaceContainerLowest).isEqualTo(Color.Black)
        assertThat(scheme.surfaceContainerLow).isEqualTo(Color(0xFF0A090A))
    }

    @Test
    fun VivifyLightScheme_usesBrandHighlights() {
        val scheme = Md3SchemeBuilder.buildVivifyLightScheme()

        assertThat(scheme.onPrimaryContainer).isEqualTo(Color(0xFF4A2526))
        assertThat(scheme.inversePrimary).isEqualTo(Color(0xFF9E4747))
        assertThat(scheme.inverseSurface).isEqualTo(Color(0xFF141111))
    }

    @Test
    fun manualAccentSelectionDisablesTheSignatureTheme() = runTest {
        val preferences = ThemePreferences(MemoryPreferences())
        preferences.setVivifyTheme(true)

        preferences.setManualAccent("#2196C6", "#60C6FF")

        val saved = preferences.prefs.first()
        assertThat(saved.accentMode).isEqualTo(AccentMode.MANUAL)
        assertThat(saved.accentColor).isEqualTo("#2196C6")
        assertThat(saved.accentLight).isEqualTo("#60C6FF")
        assertThat(saved.VivifyTheme).isFalse()
        assertThat(Md3SchemeBuilder.buildDarkScheme(saved.accentColor, amoled = false).primary)
            .isNotEqualTo(Md3SchemeBuilder.buildVivifyDarkScheme(amoled = false).primary)
    }

    private class MemoryPreferences : DataStore<Preferences> {
        private val state = MutableStateFlow<Preferences>(emptyPreferences())
        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }
}



