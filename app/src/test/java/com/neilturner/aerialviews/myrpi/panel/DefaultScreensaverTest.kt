package com.neilturner.aerialviews.myrpi.panel

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DefaultScreensaverTest {
    private class FakeSystem(
        var permission: Boolean = true,
        var installed: Boolean = true,
        var current: String? = "com.neilturner.aerialviews/.ui.screensaver.DreamActivity",
    ) : ScreensaverSystem {
        val log = mutableListOf<String>()
        var failStart = false
        var failFirstRestore = false
        var pending: ScreensaverSystem.Pending? = null
        val scheduled = mutableListOf<Pair<Long, () -> Unit>>()

        override fun hasPermission() = permission

        override fun dreamInstalled() = installed

        override fun getComponents() = current

        override fun putComponents(value: String?) {
            if (failFirstRestore && value != DefaultScreensaver.BACKDROP) {
                failFirstRestore = false
                throw SecurityException("no")
            }
            log += "put $value"
            current = value
        }

        override fun startSleep() {
            log += "sleep"
            if (failStart) throw IllegalStateException("no activity")
        }

        override fun pendingRestore() = pending

        override fun setPendingRestore(pending: ScreensaverSystem.Pending?) {
            this.pending = pending
        }

        override fun later(
            delayMs: Long,
            action: () -> Unit,
        ) {
            scheduled += delayMs to action
        }
    }

    private val original = "com.neilturner.aerialviews/.ui.screensaver.DreamActivity"

    @Test
    fun `switches the setting, starts the sleep action and puts the old value back 2 s later`() {
        val system = FakeSystem()
        assertTrue(DefaultScreensaver(system).open())
        assertEquals(listOf("put ${DefaultScreensaver.BACKDROP}", "sleep"), system.log)
        assertEquals(DefaultScreensaver.BACKDROP, system.current)
        assertEquals(2_000L, system.scheduled.single().first)
        system.scheduled.single().second()
        assertEquals(original, system.current)
        assertNull(system.pending)
    }

    @Test
    fun `the value put back is the one read just before, whatever it was`() {
        val system = FakeSystem(current = "some.other/.Dream")
        DefaultScreensaver(system).open()
        system.scheduled.single().second()
        assertEquals("some.other/.Dream", system.current)
        val unset = FakeSystem(current = null)
        DefaultScreensaver(unset).open()
        unset.scheduled.single().second()
        assertNull(unset.current)
    }

    @Test
    fun `without the permission nothing is touched`() {
        val system = FakeSystem(permission = false)
        val saver = DefaultScreensaver(system)
        assertFalse(saver.available())
        assertFalse(saver.open())
        assertTrue(system.log.isEmpty())
        assertTrue(system.scheduled.isEmpty())
    }

    @Test
    fun `without Google's dream nothing is touched`() {
        val system = FakeSystem(installed = false)
        assertFalse(DefaultScreensaver(system).open())
        assertTrue(system.log.isEmpty())
    }

    @Test
    fun `when starting fails the setting is restored at once`() {
        val system = FakeSystem().apply { failStart = true }
        assertFalse(DefaultScreensaver(system).open())
        assertEquals(original, system.current)
        assertEquals(listOf("put ${DefaultScreensaver.BACKDROP}", "sleep", "put $original"), system.log)
        assertTrue(system.scheduled.isEmpty())
        assertNull(system.pending)
    }

    @Test
    fun `a restore that failed is tried again on the next start`() {
        val system = FakeSystem()
        DefaultScreensaver(system).open()
        system.failFirstRestore = true
        system.scheduled.single().second()
        assertEquals(DefaultScreensaver.BACKDROP, system.current)
        assertEquals(ScreensaverSystem.Pending(original), system.pending)
        DefaultScreensaver(system).restorePending()
        assertEquals(original, system.current)
        assertNull(system.pending)
    }

    @Test
    fun `embedded mode switches the setting but doesn't start the activity, and still restores`() {
        val system = FakeSystem()
        assertTrue(DefaultScreensaver(system).open(startItself = false))
        assertEquals(listOf("put ${DefaultScreensaver.BACKDROP}"), system.log)
        assertEquals(DefaultScreensaver.BACKDROP, system.current)
        assertEquals(2_000L, system.scheduled.single().first)
        system.scheduled.single().second()
        assertEquals(original, system.current)
        assertNull(system.pending)
    }

    @Test
    fun `embedded mode without the permission does nothing`() {
        val system = FakeSystem(permission = false)
        assertFalse(DefaultScreensaver(system).open(startItself = false))
        assertTrue(system.log.isEmpty())
    }
}
