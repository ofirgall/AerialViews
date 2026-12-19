package com.neilturner.aerialviews.myrpi.mix

import com.neilturner.aerialviews.myrpi.panel.PanelScene
import com.neilturner.aerialviews.myrpi.panel.PanelSource

/**
 * The four video collections, each with its own preferences and its own scene values
 * (`res/values/arrays.xml`). Community is two of them, so it is switched as a pair.
 */
enum class VideoSource(
    val panelSource: PanelSource,
    /** Start of the keys: `apple_videos_enabled`, `apple_videos_scene_type`. */
    val prefix: String,
    /** The scene values this source knows (the `*_scene_type_values` array). */
    val knownScenes: Set<String>,
) {
    APPLE(PanelSource.APPLE, "apple_videos_", setOf("NATURE", "COUNTRYSIDE", "BEACH", "CITY", "SEA", "SPACE")),
    AMAZON(
        PanelSource.AMAZON,
        "amazon_videos_",
        setOf("NATURE", "BEACH", "CITY", "SEA", "SPACE", "PATTERNS", "FIRE"),
    ),
    COMM1(PanelSource.COMMUNITY, "comm1_videos_", setOf("NATURE", "COUNTRYSIDE", "BEACH", "CITY", "SEA", "SPACE")),
    COMM2(PanelSource.COMMUNITY, "comm2_videos_", setOf("NATURE", "WATERFALL", "BEACH", "SEA")),
    ;

    val enabledKey get() = prefix + "enabled"
    val sceneKey get() = prefix + "scene_type"
    val timeOfDayKey get() = prefix + "time_of_day"

    companion object {
        fun of(source: PanelSource): List<VideoSource> = entries.filter { it.panelSource == source }
    }
}

/** design.md, "Scenes across sources". */
object MixScenes {
    const val PI_SCENES_KEY = "pi_photos_scene_type"
    const val PI_ENABLED_KEY = "pi_photos_enabled"
    const val PI_SOURCES_OFF_KEY = "pi_photos_sources_off"
    const val PI_SUBJECTS_OFF_KEY = "pi_photos_subjects_off"
    const val PANEL_SCENES_KEY = "panel_scenes"

    /** Panel scene, as the lowercase name used in `panel_scenes` and `pi_photos_scene_type`. */
    fun name(scene: PanelScene): String = scene.name.lowercase()

    fun fromName(name: String): PanelScene? = PanelScene.entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }

    /** Video scene values a panel scene stands for, before a source's own list narrows them. */
    fun videoValues(scene: PanelScene): Set<String> =
        when (scene) {
            PanelScene.NATURE -> setOf("NATURE", "COUNTRYSIDE", "WATERFALL")
            PanelScene.SEA -> setOf("SEA")
            PanelScene.BEACH -> setOf("BEACH")
            PanelScene.CITY -> setOf("CITY")
            PanelScene.SPACE -> setOf("SPACE")
            PanelScene.AERIAL -> emptySet()
            PanelScene.ABSTRACT -> setOf("PATTERNS", "FIRE")
        }

    /** What to write to a source's scene setting: only values it knows, and none of the tags switched off ([tagsOff]). */
    fun valuesFor(
        source: VideoSource,
        scenes: Set<PanelScene>,
        tagsOff: Set<String> = emptySet(),
    ): Set<String> = scenes.flatMap(::videoValues).filter { it in source.knownScenes && it !in tagsOff }.toSet()

    /** The panel scene a video's scene value (`SceneType` name) falls under; null if none (unknown). */
    fun panelSceneOfVideo(value: String): PanelScene? = PanelScene.entries.firstOrNull { value.uppercase() in videoValues(it) }

    /** Panel scenes as read back from a stored set; unknown names are ignored. */
    fun parseScenes(names: Set<String>): Set<PanelScene> = names.mapNotNull(::fromName).toSet()

    val defaultScenes: Set<PanelScene> =
        setOf(PanelScene.NATURE, PanelScene.SEA, PanelScene.BEACH, PanelScene.SPACE, PanelScene.AERIAL)
}
