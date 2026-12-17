package com.neilturner.aerialviews.myrpi.description

/** The few preference operations the one-time migration needs, so it can be tested without Android. */
interface InfoSwitchStore {
    fun getBoolean(key: String): Boolean?

    fun putBooleans(values: Map<String, Boolean>)

    fun remove(key: String)
}

/**
 * `description_view_enabled` became three switches. If the old one was off, all three start off.
 * The old key is removed, so this happens once; with no old key nothing changes.
 */
object InfoSwitchMigration {
    const val OLD_KEY = "description_view_enabled"
    const val TITLE_KEY = "description_title_enabled"
    const val TEXT_KEY = "description_text_enabled"
    const val SOURCE_KEY = "description_source_enabled"

    fun run(store: InfoSwitchStore) {
        val old = store.getBoolean(OLD_KEY) ?: return
        if (!old) store.putBooleans(mapOf(TITLE_KEY to false, TEXT_KEY to false, SOURCE_KEY to false))
        store.remove(OLD_KEY)
    }
}
