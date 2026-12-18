package com.neilturner.aerialviews.myrpi.music

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.neilturner.aerialviews.services.sonos.SonosClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** The network side of [SonosFollower]. The calls block and may throw; the follower runs them on IO. */
interface SonosIo {
    suspend fun discover(): List<Speaker>

    fun transportState(ip: String): String

    fun position(ip: String): SonosClient.Position

    /** The album art at about 128 px, or null. */
    fun art(uri: String): Bitmap?
}

/**
 * Follows whichever Sonos speaker is playing, with no fixed address. Speakers are found with SSDP at
 * the start and again every 5 minutes (every 10 s while none is known); every known speaker is asked
 * its state every 5 s, in parallel. The speaker that plays is followed (see [FollowRules.decide]);
 * its track and album art come out as [nowPlaying], null while nothing plays. Everything runs off the
 * main thread, and only changes are logged (tag AvMusic), never single polls.
 *
 * [enabled] is asked before each round: while it is false nothing touches the network and nothing shows.
 */
class SonosFollower(
    private val io: SonosIo,
    private val enabled: () -> Boolean = { true },
    private val log: (String) -> Unit = { Log.i(TAG, it) },
    private val now: () -> Long = { SystemClock.elapsedRealtime() },
) {
    private val state = MutableStateFlow<NowPlaying?>(null)
    val nowPlaying: StateFlow<NowPlaying?> = state

    @Volatile
    private var known: List<Speaker> = emptyList()
    private var lastDiscovery: Long? = null
    private var job: Job? = null
    private var scope: CoroutineScope? = null

    // Only the poll loop touches these, but for the two below
    private var current: String? = null
    private var currentKey: FollowRules.Key? = null
    private var holds = 0
    private var artTries = 0

    // Written by the parallel reads
    private val failures = ConcurrentHashMap<String, Int>()
    private val failing: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val artCache =
        object : LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?) = size > ART_CACHE
        }

    /** Starts searching and polling on IO. Starting again restarts. */
    fun start() {
        stop()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        this.scope = scope
        job =
            scope.launch {
                launch {
                    while (isActive) {
                        if (enabled() && FollowRules.shouldDiscover(known.size, lastDiscovery?.let { now() - it })) discover()
                        delay(DISCOVERY_TICK_MS)
                    }
                }
                while (isActive) {
                    if (enabled()) poll() else clear("switched off")
                    delay(FollowRules.POLL_MS)
                }
            }
    }

    /** Stops everything and drops what is shown. Safe to call twice. */
    fun stop() {
        job?.cancel()
        scope?.cancel()
        job = null
        scope = null
        if (state.value != null) state.value = null
        current = null
        currentKey = null
        artCache.clear()
    }

    internal suspend fun discover() {
        lastDiscovery = now()
        val found =
            try {
                io.discover()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                log("search failed: ${e.message}")
                return
            }
        val before = known.map { it.ip }.toSet()
        val merged = (found + known.filter { old -> found.none { it.ip == old.ip } })
        known = merged
        if (merged.map { it.ip }.toSet() != before) {
            log("speakers: ${if (merged.isEmpty()) "none found" else merged.joinToString { "${it.name} (${it.ip})" }}")
        }
    }

    internal suspend fun poll() {
        val speakers = known
        if (speakers.isEmpty()) return clear("no speakers")
        val readings = coroutineScope { speakers.map { s -> async { s.ip to read(s) } }.awaitAll() }
        // A speaker that keeps failing is forgotten until a search finds it again
        known = known.filterNot { (failures[it.ip] ?: 0) >= FollowRules.MAX_FAILURES }

        when (val decision = FollowRules.decide(current, readings, holds)) {
            is Decision.Hold -> {
                holds++
            }

            is Decision.Nothing -> {
                clear("nothing playing")
            }

            is Decision.Follow -> {
                holds = 0
                follow(decision, speakers)
            }
        }
    }

    private fun read(speaker: Speaker): Reading {
        val ip = speaker.ip
        return try {
            val transport = io.transportState(ip)
            val reading =
                if (transport == SonosClient.STATE_PLAYING) {
                    val position = io.position(ip)
                    FollowRules.readingOf(transport, position.trackUri, position.track)
                } else {
                    FollowRules.readingOf(transport, null, null)
                }
            failures.remove(ip)
            if (failing.remove(ip)) log("${speaker.name} answers again")
            reading
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            failures[ip] = (failures[ip] ?: 0) + 1
            if (failing.add(ip)) log("${speaker.name} (${speaker.ip}) isn't answering: ${e.javaClass.simpleName}")
            Reading.Unsure
        }
    }

    private fun follow(
        decision: Decision.Follow,
        speakers: List<Speaker>,
    ) {
        val track = decision.track
        val key = FollowRules.keyOf(decision.ip, track)
        val unchanged = key == currentKey && state.value != null
        // Art that failed to load is tried again on the next polls, a few times
        val retryArt = unchanged && state.value?.art == null && track.albumArtUri.isNotBlank() && artTries < ART_TRIES
        if (unchanged && !retryArt) return
        if (current != decision.ip) {
            log("following ${speakers.firstOrNull { it.ip == decision.ip }?.name ?: decision.ip}")
        }
        if (!unchanged) {
            log("playing: ${track.title} - ${track.artist}")
            artTries = 0
        }
        current = decision.ip
        currentKey = key
        val art = if (track.albumArtUri.isBlank()) null else artOf(track.albumArtUri)
        if (track.albumArtUri.isNotBlank() && art == null) artTries++
        state.value = NowPlaying(track.title, track.artist, art)
    }

    private fun artOf(uri: String): Bitmap? {
        artCache[uri]?.let { return it }
        val bitmap =
            try {
                io.art(uri)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                null
            }
        if (bitmap != null) artCache[uri] = bitmap
        return bitmap
    }

    private fun clear(reason: String) {
        holds = 0
        if (current != null || state.value != null) log("stopped: $reason")
        current = null
        currentKey = null
        if (state.value != null) state.value = null
    }

    companion object {
        const val TAG = "AvMusic"
        private const val DISCOVERY_TICK_MS = 2_000L
        private const val ART_CACHE = 6
        private const val ART_TRIES = 3
    }
}
