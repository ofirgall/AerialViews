package com.neilturner.aerialviews.myrpi.music

import android.graphics.Bitmap
import com.neilturner.aerialviews.services.sonos.SonosClient
import com.neilturner.aerialviews.services.sonos.SonosClient.Track
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SonosFollowerTest {
    private class FakeSpeaker(
        var state: String = "STOPPED",
        var uri: String = "x-sonos-spotify:abc",
        var track: Track? = null,
        var fails: Boolean = false,
    )

    private class FakeIo : SonosIo {
        var found = listOf<Speaker>()
        val speakers = mutableMapOf<String, FakeSpeaker>()
        var searches = 0
        val artFetches = mutableListOf<String>()

        override suspend fun discover(): List<Speaker> {
            searches++
            return found
        }

        override fun transportState(ip: String): String {
            val s = speakers.getValue(ip)
            if (s.fails) error("no answer")
            return s.state
        }

        override fun position(ip: String): SonosClient.Position = speakers.getValue(ip).let { SonosClient.Position(it.uri, it.track) }

        override fun art(uri: String): Bitmap? {
            artFetches += uri
            return null
        }
    }

    private val a = Speaker("192.0.2.1", "Kitchen")
    private val b = Speaker("192.0.2.2", "Living room")
    private val logs = mutableListOf<String>()

    private fun setup(vararg speakers: Speaker): Pair<FakeIo, SonosFollower> {
        val io = FakeIo()
        io.found = speakers.toList()
        speakers.forEach { io.speakers[it.ip] = FakeSpeaker() }
        return io to SonosFollower(io, log = { logs += it }, now = { 0L })
    }

    private fun song(title: String) = Track(title, "Artist", "")

    private fun SonosFollower.round() = runBlocking { poll() }

    @Test
    fun `nothing playing shows nothing`() {
        val (io, f) = setup(a, b)
        runBlocking { f.discover() }
        f.round()
        assertNull(f.nowPlaying.value)
        assertEquals(0, io.artFetches.size)
    }

    @Test
    fun `a playing speaker is followed, and stopping clears it`() {
        val (io, f) = setup(a, b)
        runBlocking { f.discover() }
        io.speakers.getValue(b.ip).apply {
            state = "PLAYING"
            track = song("Song")
        }
        f.round()
        assertEquals("Song", f.nowPlaying.value?.title)
        io.speakers.getValue(b.ip).state = "PAUSED_PLAYBACK"
        f.round()
        assertNull(f.nowPlaying.value)
    }

    @Test
    fun `a group follower is skipped for its coordinator`() {
        val (io, f) = setup(a, b)
        runBlocking { f.discover() }
        io.speakers.getValue(a.ip).apply {
            state = "PLAYING"
            uri = "x-rincon:RINCON_B"
            track = song("Same")
        }
        io.speakers.getValue(b.ip).apply {
            state = "PLAYING"
            track = song("Same")
        }
        f.round()
        assertEquals("Same", f.nowPlaying.value?.title)
        assertEquals(true, logs.any { it.contains("following Living room") })
    }

    @Test
    fun `the followed speaker stays followed while another starts`() {
        val (io, f) = setup(a, b)
        runBlocking { f.discover() }
        io.speakers.getValue(b.ip).apply {
            state = "PLAYING"
            track = song("B song")
        }
        f.round()
        io.speakers.getValue(a.ip).apply {
            state = "PLAYING"
            track = song("A song")
        }
        f.round()
        assertEquals("B song", f.nowPlaying.value?.title)
    }

    @Test
    fun `a track change updates, and an unchanged track neither logs nor fetches art again`() {
        val (io, f) = setup(a)
        runBlocking { f.discover() }
        io.speakers.getValue(a.ip).apply {
            state = "PLAYING"
            track = Track("One", "X", "http://192.0.2.1:1400/art1")
        }
        f.round()
        val lines = logs.size
        f.round()
        f.round()
        assertEquals(lines, logs.size)
        // The fake has no bitmaps, so the art is retried a few times, but never beyond three polls
        assertEquals(true, io.artFetches.size <= 3)
        io.speakers.getValue(a.ip).track = Track("Two", "X", "")
        f.round()
        assertEquals("Two", f.nowPlaying.value?.title)
        assertEquals(lines + 1, logs.size)
    }

    @Test
    fun `a speaker between tracks keeps what is shown for a few polls`() {
        val (io, f) = setup(a)
        runBlocking { f.discover() }
        io.speakers.getValue(a.ip).apply {
            state = "PLAYING"
            track = song("Song")
        }
        f.round()
        io.speakers.getValue(a.ip).state = "TRANSITIONING"
        repeat(FollowRules.MAX_HOLDS) {
            f.round()
            assertEquals("Song", f.nowPlaying.value?.title)
        }
        f.round()
        assertNull(f.nowPlaying.value)
    }

    @Test
    fun `an unreachable speaker is logged once and doesn't stop the others`() {
        val (io, f) = setup(a, b)
        runBlocking { f.discover() }
        io.speakers.getValue(a.ip).fails = true
        io.speakers.getValue(b.ip).apply {
            state = "PLAYING"
            track = song("Song")
        }
        repeat(3) { f.round() }
        assertEquals("Song", f.nowPlaying.value?.title)
        assertEquals(1, logs.count { it.contains("isn't answering") })
    }

    @Test
    fun `a speaker that keeps failing is forgotten until found again`() {
        val (io, f) = setup(a)
        runBlocking { f.discover() }
        io.speakers.getValue(a.ip).fails = true
        repeat(FollowRules.MAX_FAILURES) { f.round() }
        val before = io.speakers.size
        io.speakers.getValue(a.ip).apply {
            fails = false
            state = "PLAYING"
            track = song("Back")
        }
        f.round()
        assertNull(f.nowPlaying.value)
        runBlocking { f.discover() }
        f.round()
        assertEquals("Back", f.nowPlaying.value?.title)
        assertEquals(1, before)
    }

    @Test
    fun `no speakers known is nothing, quietly`() {
        val (_, f) = setup()
        runBlocking { f.discover() }
        f.round()
        assertNull(f.nowPlaying.value)
    }

    @Test
    fun `stop drops what is shown`() {
        val (io, f) = setup(a)
        runBlocking { f.discover() }
        io.speakers.getValue(a.ip).apply {
            state = "PLAYING"
            track = song("Song")
        }
        f.round()
        f.stop()
        assertNull(f.nowPlaying.value)
    }

    @Test
    fun `the bar line`() {
        assertEquals("\u266A Song \u00b7 Artist", NowPlaying("Song", "Artist", null).barLine)
        assertEquals("\u266A Song", NowPlaying("Song", "", null).barLine)
        assertNull(NowPlaying("", " ", null).barLine)
    }
}
