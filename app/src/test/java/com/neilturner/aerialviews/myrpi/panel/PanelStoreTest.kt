package com.neilturner.aerialviews.myrpi.panel

import android.view.KeyEvent.KEYCODE_BACK
import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.appearance.AppearanceStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PanelStoreTest {
    private class FakeStore : AppearanceStore {
        val stepped = mutableMapOf<String, String>()
        val toggles = mutableMapOf<String, Boolean>()

        override fun get(setting: AppearanceSettings.Stepped) = stepped[setting.key] ?: setting.default

        override fun set(
            setting: AppearanceSettings.Stepped,
            value: String,
        ) {
            stepped[setting.key] = value
        }

        override fun get(setting: AppearanceSettings.Toggle) = toggles[setting.key] ?: setting.default

        override fun set(
            setting: AppearanceSettings.Toggle,
            value: Boolean,
        ) {
            toggles[setting.key] = value
        }
    }

    private val fake = FakeStore()
    private val store = PanelStore(clock = { 0L })

    private fun key(code: Int) = store.dispatch(PanelEvent.Key(code, 0))

    /** Settings, the first category (Info), its first row (Title) selected. */
    private fun openAppearance() {
        store.dispatch(PanelEvent.Open(0))
        key(KEYCODE_DPAD_RIGHT)
        key(KEYCODE_DPAD_RIGHT)
        key(KEYCODE_DPAD_CENTER) // the category list
        key(KEYCODE_DPAD_CENTER) // Info
    }

    @Test
    fun `a change is saved before the listeners hear of it`() {
        store.bind(fake, null)
        var seenInStore: String? = null
        store.addEffectListener { if (it is PanelEffect.AppearanceChanged) seenInStore = fake.stepped[it.key] }
        openAppearance()
        key(KEYCODE_DPAD_RIGHT) // Title: 34 to 34.5
        assertEquals("34.5", fake.stepped["description_title_size"])
        assertEquals("34.5", seenInStore)
    }

    @Test
    fun `a toggle is saved as a boolean`() {
        store.bind(fake, null)
        openAppearance()
        key(KEYCODE_BACK)
        repeat(4) { key(KEYCODE_DPAD_DOWN) }
        key(KEYCODE_DPAD_CENTER) // Timing
        repeat(
            AppearanceSettings.categories
                .first { it.id == "timing" }
                .settings
                .indexOf(AppearanceSettings.LOOP_VIDEO),
        ) { key(KEYCODE_DPAD_DOWN) }
        key(KEYCODE_DPAD_CENTER)
        assertEquals(true, fake.toggles["loop_until_skipped"])
    }

    @Test
    fun `the stored values are read when the panel opens`() {
        store.bind(fake, null)
        fake.stepped["clock_overlay_size"] = "22.5"
        fake.toggles["loop_until_skipped"] = true
        store.dispatch(PanelEvent.Open(0))
        assertEquals("22.5", store.state.value.stepped(AppearanceSettings.CLOCK_SIZE))
        assertTrue(store.state.value.toggled(AppearanceSettings.LOOP_VIDEO))
    }
}
