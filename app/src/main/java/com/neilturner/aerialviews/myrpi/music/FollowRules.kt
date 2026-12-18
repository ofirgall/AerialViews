package com.neilturner.aerialviews.myrpi.music

import com.neilturner.aerialviews.services.sonos.SonosClient

/** A speaker found on the network. */
data class Speaker(
    val ip: String,
    val name: String,
)

/** What one speaker said when asked. */
sealed interface Reading {
    /** Playing by itself (or as its group's coordinator) and with a track to show. */
    data class Playing(
        val track: SonosClient.Track,
    ) : Reading

    /** Not playing, a group follower, or playing something without track details. */
    data object Idle : Reading

    /** Between tracks, or no answer: the last answer stands for a while. */
    data object Unsure : Reading
}

/** What the follower does after a round of readings. */
sealed interface Decision {
    data class Follow(
        val ip: String,
        val track: SonosClient.Track,
    ) : Decision

    /** Keep showing what is shown. */
    data object Hold : Decision

    data object Nothing : Decision
}

/** What the follower decides, without any network, so it is tested with plain values. */
object FollowRules {
    const val POLL_MS = 5_000L
    const val REDISCOVER_MS = 5 * 60_000L

    /** While no speaker is known, searching again doesn't wait for the long interval. */
    const val EMPTY_REDISCOVER_MS = 10_000L

    /** Polls in a row a speaker may be unsure (between tracks, or silent) before it counts as stopped. */
    const val MAX_HOLDS = 3

    /** Polls in a row a speaker may fail before it is forgotten, until the next search finds it again. */
    const val MAX_FAILURES = 12

    /** A group follower's track URI points at its coordinator. */
    private const val FOLLOWER_PREFIX = "x-rincon:"

    fun isFollower(trackUri: String?): Boolean = trackUri?.startsWith(FOLLOWER_PREFIX) == true

    /** One speaker's answers as a [Reading]. */
    fun readingOf(
        transportState: String,
        trackUri: String?,
        track: SonosClient.Track?,
    ): Reading =
        when (transportState) {
            SonosClient.STATE_PLAYING -> if (isFollower(trackUri) || track == null) Reading.Idle else Reading.Playing(track)
            STATE_TRANSITIONING -> Reading.Unsure
            else -> Reading.Idle
        }

    const val STATE_TRANSITIONING = "TRANSITIONING"

    /**
     * Which speaker to follow: the one already followed while it plays, else the first that plays
     * ([readings] are in the order the speakers are known). A followed speaker that is unsure keeps
     * its place for [MAX_HOLDS] polls ([holds] so far); then it counts as stopped.
     */
    fun decide(
        current: String?,
        readings: List<Pair<String, Reading>>,
        holds: Int,
    ): Decision {
        val mine = readings.firstOrNull { it.first == current }?.second
        if (mine == Reading.Unsure && holds < MAX_HOLDS) return Decision.Hold
        val playing = readings.mapNotNull { (ip, r) -> (r as? Reading.Playing)?.let { ip to it.track } }
        val pick = playing.firstOrNull { it.first == current } ?: playing.firstOrNull() ?: return Decision.Nothing
        return Decision.Follow(pick.first, pick.second)
    }

    /** Search at the start (nothing searched yet), every 5 minutes, and soon again while nothing is known. */
    fun shouldDiscover(
        known: Int,
        sinceLastMs: Long?,
    ): Boolean = sinceLastMs == null || sinceLastMs >= if (known == 0) EMPTY_REDISCOVER_MS else REDISCOVER_MS

    /** What makes one track different from another on screen. */
    data class Key(
        val ip: String,
        val title: String,
        val artist: String,
        val artUri: String,
    )

    fun keyOf(
        ip: String,
        track: SonosClient.Track,
    ) = Key(ip, track.title, track.artist, track.albumArtUri)
}
