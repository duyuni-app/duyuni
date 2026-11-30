package com.duyuni.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.util.AppPrivacyManager
import com.duyuni.app.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AppPrivacyManagerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // Clear prefs before each test
        context.getSharedPreferences("dain_privacy_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        AppPrivacyManager.init(context)
    }

    @Test
    fun defaultStateIsFalse() {
        assertFalse(AppPrivacyManager.isBalancesHidden.value)
    }

    @Test
    fun setBalancesHiddenTrueUpdatesStateFlow() {
        AppPrivacyManager.setBalancesHidden(context, true)
        assertTrue(AppPrivacyManager.isBalancesHidden.value)
    }

    @Test
    fun setBalancesHiddenFalseUpdatesStateFlow() {
        AppPrivacyManager.setBalancesHidden(context, true)
        assertTrue(AppPrivacyManager.isBalancesHidden.value)

        AppPrivacyManager.setBalancesHidden(context, false)
        assertFalse(AppPrivacyManager.isBalancesHidden.value)
    }

    @Test
    fun toggleFlipsState() {
        assertFalse(AppPrivacyManager.isBalancesHidden.value)

        AppPrivacyManager.toggle(context)
        assertTrue(AppPrivacyManager.isBalancesHidden.value)

        AppPrivacyManager.toggle(context)
        assertFalse(AppPrivacyManager.isBalancesHidden.value)
    }

    @Test
    fun statePersistsAcrossSimulatedRestart() {
        AppPrivacyManager.setBalancesHidden(context, true)
        assertTrue(AppPrivacyManager.isBalancesHidden.value)

        // Verify direct SharedPreferences content
        val prefs = context.getSharedPreferences("dain_privacy_prefs", Context.MODE_PRIVATE)
        assertTrue(prefs.getBoolean("hide_monetary_amounts", false))

        // Simulate restart by re-initializing from SharedPreferences
        AppPrivacyManager.init(context)
        assertTrue(AppPrivacyManager.isBalancesHidden.value)
    }

    @Test
    fun twoConsecutiveTogglesReturnToOriginalState() {
        val initial = AppPrivacyManager.isBalancesHidden.value
        AppPrivacyManager.toggle(context)
        assertEquals(!initial, AppPrivacyManager.isBalancesHidden.value)
        AppPrivacyManager.toggle(context)
        assertEquals(initial, AppPrivacyManager.isBalancesHidden.value)
    }

    @Test
    fun maskIfHiddenReturnsOriginalWhenFalse() {
        assertEquals("1,500 دج", Formatters.maskIfHidden("1,500 دج", false))
        assertEquals("+ 250 دج", Formatters.maskIfHidden("+ 250 دج", false))
        assertEquals("- 50.00 دج", Formatters.maskIfHidden("- 50.00 دج", false))
        assertEquals("", Formatters.maskIfHidden("", false))
    }

    @Test
    fun maskIfHiddenReturnsBulletsWhenTrue() {
        assertEquals("******", Formatters.maskIfHidden("1,500 دج", true))
        assertEquals("******", Formatters.maskIfHidden("+ 250 دج", true))
        assertEquals("******", Formatters.maskIfHidden("- 50.00 دج", true))
        assertEquals("******", Formatters.maskIfHidden("", true))
    }
}
