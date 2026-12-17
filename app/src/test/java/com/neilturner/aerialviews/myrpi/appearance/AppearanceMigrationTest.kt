package com.neilturner.aerialviews.myrpi.appearance

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AppearanceMigrationTest {
    private class FakeStore(
        initial: Map<String, Any> = emptyMap(),
    ) : AppearanceMigrationStore {
        val values = initial.toMutableMap()
        var commits = 0

        override fun getBoolean(key: String) = values[key] as? Boolean

        override fun hasKey(key: String) = key in values

        override fun apply(
            puts: Map<String, String>,
            removes: Set<String>,
        ) {
            commits++
            values.putAll(puts)
            removes.forEach { values.remove(it) }
        }
    }

    private val title = "description_title_enabled"
    private val text = "description_text_enabled"
    private val source = "description_source_enabled"

    @Test
    fun `false becomes off, true becomes m, and the old keys go`() {
        val store = FakeStore(mapOf(title to false, text to true, source to false))
        AppearanceMigration.run(store)
        assertEquals("off", store.values["description_title_size"])
        assertEquals("m", store.values["description_text_size"])
        assertEquals("off", store.values["description_source_size"])
        assertFalse(title in store.values || text in store.values || source in store.values)
    }

    @Test
    fun `a missing old key leaves the size unset so it defaults to m`() {
        val store = FakeStore(mapOf(title to false))
        AppearanceMigration.run(store)
        assertEquals("off", store.values["description_title_size"])
        assertNull(store.values["description_text_size"])
        assertNull(store.values["description_source_size"])
    }

    @Test
    fun `runs once - a second run changes nothing`() {
        val store = FakeStore(mapOf(title to false, text to true, source to true))
        AppearanceMigration.run(store)
        val after = store.values.toMap()
        AppearanceMigration.run(store)
        assertEquals(after, store.values)
        assertEquals(1, store.commits)
    }

    @Test
    fun `nothing to migrate writes nothing`() {
        val store = FakeStore(mapOf("description_title_size" to "l"))
        AppearanceMigration.run(store)
        assertEquals(0, store.commits)
        assertEquals("l", store.values["description_title_size"])
    }

    @Test
    fun `a size that is already set is not overwritten`() {
        val store = FakeStore(mapOf(title to false, "description_title_size" to "l"))
        AppearanceMigration.run(store)
        assertEquals("l", store.values["description_title_size"])
        assertFalse(title in store.values)
    }
}
