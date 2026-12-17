package com.neilturner.aerialviews.myrpi.appearance

/** The few preference operations the migration needs, so it can be tested without Android. */
interface AppearanceMigrationStore {
    /** Null when the key is missing (or isn't a boolean). */
    fun getBoolean(key: String): Boolean?

    fun hasKey(key: String): Boolean

    /** Writes [puts] and removes [removes] in one commit. */
    fun apply(
        puts: Map<String, String>,
        removes: Set<String>,
    )
}

/**
 * `description_{title,text,source}_enabled` (booleans) became `description_*_size`: false is "off",
 * true is "m". The old keys are removed, so this happens once; a key with no old value keeps its
 * default (Medium), and a size already set is never overwritten.
 */
object AppearanceMigration {
    val OLD_TO_NEW: List<Pair<String, String>> =
        listOf(
            "description_title_enabled" to AppearanceSettings.TITLE_SIZE.key,
            "description_text_enabled" to AppearanceSettings.TEXT_SIZE.key,
            "description_source_enabled" to AppearanceSettings.SOURCE_SIZE.key,
        )

    fun run(store: AppearanceMigrationStore) {
        val puts = mutableMapOf<String, String>()
        val removes = mutableSetOf<String>()
        for ((old, new) in OLD_TO_NEW) {
            if (!store.hasKey(old)) continue
            val on = store.getBoolean(old) ?: true
            if (!store.hasKey(new)) puts[new] = if (on) "m" else "off"
            removes += old
        }
        if (removes.isNotEmpty()) store.apply(puts, removes)
    }
}
