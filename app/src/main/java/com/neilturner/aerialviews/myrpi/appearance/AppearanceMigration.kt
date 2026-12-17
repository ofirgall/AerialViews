package com.neilturner.aerialviews.myrpi.appearance

/** The few preference operations the migration needs, so it can be tested without Android. */
interface AppearanceMigrationStore {
    /** Null when the key is missing (or isn't a boolean). */
    fun getBoolean(key: String): Boolean?

    fun hasKey(key: String): Boolean

    /** Null when the key is missing (or isn't a string). */
    fun getString(key: String): String?

    /** Writes [puts] and removes [removes] in one commit. */
    fun apply(
        puts: Map<String, String>,
        removes: Set<String>,
    )
}

/**
 * Two one-time steps, each of which leaves nothing for a second run to do.
 *
 * First, `description_{title,text,source}_enabled` (booleans) became `description_*_size`: false is "off",
 * true is "m". The old keys are removed, so this happens once; a key with no old value keeps its
 * default (Medium), and a size already set is never overwritten.
 *
 * Second, the words and coarse times of the settings that got fine stops become the nearest new
 * stop, so the look doesn't change (sizes S, M, L are 0.8, 1, 1.25 × the default; shadows Soft and
 * Strong 50 and 100; fade strengths Off, Light, Medium, Strong 0, 35, 60, 85; heights Low, Medium,
 * High 25, 40, 55; photo and video times snap to the nearest stop; the media fades, in ms, snap to the nearest
 * 50, so 280 becomes 300 and 210 becomes 200). Values already on a stop stay.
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
            if (!store.hasKey(new)) puts[new] = if (on) "m" else "off" // "m" is moved to its size by [migrateValues]
            removes += old
        }
        if (removes.isNotEmpty()) store.apply(puts, removes)
        migrateValues(store)
    }

    private fun roundHalfUp(x: Double): Double = Math.floor(x * 2 + 0.5) / 2

    /** Old size word to its sp: Small, Medium, Large are 0.8, 1 and 1.25 times [base], to the nearest 0.5 (ties up). */
    fun sizeFor(
        word: String,
        base: Float,
    ): String? =
        when (word) {
            "s" -> 0.8
            "m" -> 1.0
            "l" -> 1.25
            else -> null
        }?.let { AppearanceSettings.num(roundHalfUp(base * it)) }

    private val SHADOWS = mapOf("soft" to "50", "strong" to "100")
    private val FADE_STRENGTHS = mapOf("off" to "0", "light" to "35", "medium" to "60", "strong" to "85")
    private val FADE_HEIGHTS = mapOf("low" to "25", "medium" to "40", "high" to "55")

    /** The new value for [old] under [setting], or null if it needs no change. */
    fun convert(
        setting: AppearanceSettings.Stepped,
        old: String,
    ): String? {
        if (old in setting.values) return null
        val base =
            when (setting) {
                AppearanceSettings.TITLE_SIZE -> AppearanceSettings.TITLE_DEFAULT_SP
                AppearanceSettings.TEXT_SIZE -> AppearanceSettings.DESCRIPTION_DEFAULT_SP
                AppearanceSettings.SOURCE_SIZE -> AppearanceSettings.SOURCE_DEFAULT_SP
                AppearanceSettings.SCENE_SIZE -> AppearanceSettings.SCENE_DEFAULT_SP
                AppearanceSettings.CLOCK_SIZE -> AppearanceSettings.CLOCK_DEFAULT_SP
                else -> null
            }
        return when {
            base != null -> sizeFor(old, base)
            setting == AppearanceSettings.INFO_SHADOW || setting == AppearanceSettings.CLOCK_SHADOW -> SHADOWS[old]
            setting == AppearanceSettings.FADE_STRENGTH -> FADE_STRENGTHS[old]
            setting == AppearanceSettings.FADE_HEIGHT -> FADE_HEIGHTS[old]
            setting in FADE_TIMES -> snapMillis(setting, old)
            setting == AppearanceSettings.PHOTO_TIME || setting == AppearanceSettings.VIDEO_LIMIT -> snap(setting, old)
            else -> null
        }
    }

    private val FADE_TIMES = setOf(AppearanceSettings.FADE_OUT, AppearanceSettings.FADE_IN, AppearanceSettings.BLACK_PAUSE)

    /** A fade in ms (upstream's 800, our 280) goes to the nearest 50 ms stop, ties up, and no further than the last stop. */
    private fun snapMillis(
        setting: AppearanceSettings.Stepped,
        old: String,
    ): String? {
        val n = old.trim().toLongOrNull()?.takeIf { it >= 0 } ?: return null
        return setting.choices
            .mapNotNull { it.value.toLongOrNull() }
            .minWithOrNull(compareBy<Long> { kotlin.math.abs(it - n) }.thenByDescending { it })
            ?.toString()
    }

    /** A time already in seconds goes to the nearest stop (ties up); "0" and other stops stay, and a non-number is left alone. */
    private fun snap(
        setting: AppearanceSettings.Stepped,
        old: String,
    ): String? {
        val n = old.trim().toLongOrNull()?.takeIf { it > 0 } ?: return null
        return setting.choices
            .mapNotNull { c -> c.value.toLongOrNull()?.takeIf { it > 0 } }
            .minWithOrNull(compareBy<Long> { kotlin.math.abs(it - n) }.thenByDescending { it })
            ?.toString()
    }

    /** The old words (and off-stop times) of the settings that got finer stops, moved to the nearest new stop. */
    private fun migrateValues(store: AppearanceMigrationStore) {
        val puts = mutableMapOf<String, String>()
        for (setting in AppearanceSettings.stepped) {
            val old = store.getString(setting.key) ?: continue
            convert(setting, old)?.let { puts[setting.key] = it }
        }
        if (puts.isNotEmpty()) store.apply(puts, emptySet())
    }
}
