package com.neilturner.aerialviews.myrpi.description

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class InfoSwitchMigrationTest {
    private class FakeStore(
        vararg initial: Pair<String, Boolean>,
    ) : InfoSwitchStore {
        val values = mutableMapOf(*initial)

        override fun getBoolean(key: String) = values[key]

        override fun putBooleans(values: Map<String, Boolean>) {
            this.values.putAll(values)
        }

        override fun remove(key: String) {
            values.remove(key)
        }
    }

    private fun FakeStore.switches() =
        listOf(InfoSwitchMigration.TITLE_KEY, InfoSwitchMigration.TEXT_KEY, InfoSwitchMigration.SOURCE_KEY).map { values[it] }

    @Test
    fun `old off turns all three off and removes the old key`() {
        val store = FakeStore(InfoSwitchMigration.OLD_KEY to false)
        InfoSwitchMigration.run(store)
        assertEquals(listOf(false, false, false), store.switches())
        assertNull(store.values[InfoSwitchMigration.OLD_KEY])
    }

    @Test
    fun `old on leaves all three at their default of on`() {
        val store = FakeStore(InfoSwitchMigration.OLD_KEY to true)
        InfoSwitchMigration.run(store)
        assertEquals(listOf(null, null, null), store.switches()) // not written: the default is on
        assertNull(store.values[InfoSwitchMigration.OLD_KEY])
    }

    @Test
    fun `no old key changes nothing`() {
        val store = FakeStore()
        InfoSwitchMigration.run(store)
        assertEquals(emptyMap<String, Boolean>(), store.values)
    }

    @Test
    fun `it runs once, a later choice is not overwritten`() {
        val store = FakeStore(InfoSwitchMigration.OLD_KEY to false)
        InfoSwitchMigration.run(store)
        store.values[InfoSwitchMigration.TITLE_KEY] = true // switched back on in the panel
        InfoSwitchMigration.run(store)
        assertEquals(listOf(true, false, false), store.switches())
    }
}
