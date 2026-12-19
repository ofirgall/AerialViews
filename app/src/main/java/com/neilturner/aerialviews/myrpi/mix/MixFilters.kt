package com.neilturner.aerialviews.myrpi.mix

import com.neilturner.aerialviews.models.enums.SceneType
import com.neilturner.aerialviews.myrpi.description.InfoLook
import com.neilturner.aerialviews.myrpi.panel.PanelScene
import com.neilturner.aerialviews.myrpi.panel.PanelSource
import com.neilturner.aerialviews.myrpi.photos.PiPhotoScenes

/**
 * The fine filters behind the scene chips: a video tag (an upstream `SceneType`, switched in every
 * source that knows it) or a Pi photo subject. A chip is a group switch over the filters under it.
 * Pure, so it is tested without a screen.
 */
object MixFilters {
    sealed interface Filter {
        /** A video tag: the `SceneType` name, uppercase. */
        data class Tag(
            val value: String,
        ) : Filter

        /** A photo subject: lowercase with underscores, as stored in `pi_photos_subjects_off`. */
        data class Subject(
            val key: String,
        ) : Filter
    }

    /** One row of the Advanced filters page: [filter] under the heading [chip]. Coast has two rows, one switch. */
    data class Row(
        val chip: PanelScene,
        val filter: Filter,
    )

    enum class ChipState(
        val word: String,
    ) {
        ON("On"),
        PARTLY("Partly"),
        OFF("Off"),
    }

    /** What the panel keeps: the chips that are on, and the filters switched off under them. */
    data class Choice(
        val scenes: Set<PanelScene>,
        val tagsOff: Set<String> = emptySet(),
        val subjectsOff: Set<String> = emptySet(),
    )

    private val knownTags: Set<String> = VideoSource.entries.flatMap { it.knownScenes }.toSet()

    /** Every video tag some source knows, in chip order. */
    val tags: List<String> = PanelScene.entries.flatMap { chip -> MixScenes.videoValues(chip).filter { it in knownTags } }

    fun filtersOf(chip: PanelScene): List<Filter> =
        MixScenes.videoValues(chip).filter { it in knownTags }.map { Filter.Tag(it) } +
            PiPhotoScenes.subjectsOf(MixScenes.name(chip)).map { Filter.Subject(it) }

    /** The page's rows: each chip's tags, then its subjects. */
    val rows: List<Row> = PanelScene.entries.flatMap { chip -> filtersOf(chip).map { Row(chip, it) } }

    /** Every filter once (Coast is one). */
    val all: List<Filter> = rows.map { it.filter }.distinct()

    fun chipsOf(filter: Filter): Set<PanelScene> =
        when (filter) {
            is Filter.Tag -> setOfNotNull(MixScenes.panelSceneOfVideo(filter.value))
            is Filter.Subject -> PiPhotoScenes.scenesFor(filter.key).mapNotNull(MixScenes::fromName).toSet()
        }

    fun label(filter: Filter): String =
        when (filter) {
            is Filter.Tag -> InfoLook.sceneLabel(SceneType.fromString(filter.value))
            is Filter.Subject -> PiPhotoScenes.subjectLabel(filter.key)
        }

    /** The sources a switch changes: the videos' sources that know the tag, or the Pi's photos. */
    fun affects(filter: Filter): String =
        when (filter) {
            is Filter.Tag -> {
                VideoSource.entries
                    .filter { filter.value in it.knownScenes }
                    .map { it.panelSource }
                    .distinct()
                    .joinToString(" \u00b7 ") { sourceName(it) }
            }

            is Filter.Subject -> {
                "Pi photos"
            }
        }

    private fun sourceName(source: PanelSource): String =
        when (source) {
            PanelSource.APPLE -> "Apple"
            PanelSource.AMAZON -> "Amazon"
            else -> "Community"
        }

    /** Whether [filter] plays: its chip is on and it isn't switched off. A subject with two chips needs only one. */
    fun on(
        choice: Choice,
        filter: Filter,
    ): Boolean =
        when (filter) {
            is Filter.Tag -> filter.value !in choice.tagsOff && chipsOf(filter).any { it in choice.scenes }
            is Filter.Subject -> filter.key !in choice.subjectsOff && chipsOf(filter).any { it in choice.scenes }
        }

    fun enabled(choice: Choice): Set<Filter> = all.filter { on(choice, it) }.toSet()

    /** The stored form of a set of switched-on filters: chips with any filter on, and what is off under them. */
    fun derive(on: Set<Filter>): Choice {
        val scenes = PanelScene.entries.filter { chip -> filtersOf(chip).any { it in on } }.toSet()
        val tagsOff = all.filterIsInstance<Filter.Tag>().filter { it !in on && chipsOf(it).any { c -> c in scenes } }
        val subjectsOff = all.filterIsInstance<Filter.Subject>().filter { it !in on && chipsOf(it).any { c -> c in scenes } }
        return Choice(scenes, tagsOff.map { it.value }.toSet(), subjectsOff.map { it.key }.toSet())
    }

    /** The same choice with its chips following its filters (a chip with nothing on is off). */
    fun normalize(choice: Choice): Choice = derive(enabled(choice))

    fun chipState(
        choice: Choice,
        chip: PanelScene,
    ): ChipState {
        if (chip !in choice.scenes) return ChipState.OFF
        val filters = filtersOf(chip)
        val count = filters.count { on(choice, it) }
        return when (count) {
            0 -> ChipState.OFF
            filters.size -> ChipState.ON
            else -> ChipState.PARTLY
        }
    }

    fun withFilter(
        choice: Choice,
        filter: Filter,
        value: Boolean,
    ): Choice {
        val now = enabled(choice)
        return derive(if (value) now + filter else now - filter)
    }

    /** Pressing a chip: all on turns all its filters off; partly or off turns them all on. */
    fun pressChip(
        choice: Choice,
        chip: PanelScene,
    ): Choice {
        val now = enabled(choice)
        val group = filtersOf(chip).toSet()
        return derive(if (chipState(choice, chip) == ChipState.ON) now - group else now + group)
    }

    /** "All on", or how many switches are off ("3 off"; Coast counts once). */
    fun summary(choice: Choice): String {
        val off = all.count { !on(choice, it) }
        return if (off == 0) "All on" else "$off off"
    }
}
