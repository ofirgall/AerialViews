package com.neilturner.aerialviews.myrpi.embed

import com.neilturner.aerialviews.models.MediaPlaylist
import com.neilturner.aerialviews.models.videos.AerialMedia
import io.mockk.mockk
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LastPlaybackTest {
    private val media = mockk<AerialMedia>()

    private fun point(savedAt: Long = 1_000L) = LastPlayback.Resume(MediaPlaylist(listOf(media)), media, 42_000L, savedAt)

    @AfterEach
    fun clear() = LastPlayback.forget()

    @Test
    fun `the next session carries on, once`() {
        val p = point()
        LastPlayback.save(p, LastPlayback.generation)
        assertSame(p, LastPlayback.take(2_000L))
        assertNull(LastPlayback.take(3_000L))
    }

    @Test
    fun `after 30 minutes the playlist is built again`() {
        LastPlayback.save(point(savedAt = 0L), LastPlayback.generation)
        assertNull(LastPlayback.take(LastPlayback.MAX_AGE_MS + 1))
        assertTrue(LastPlayback.fresh(0L, LastPlayback.MAX_AGE_MS))
        assertFalse(LastPlayback.fresh(5_000L, 1_000L))
    }

    @Test
    fun `a session that began before a change of settings keeps nothing`() {
        val began = LastPlayback.generation
        LastPlayback.forget() // settings loaded while it played
        LastPlayback.save(point(), began)
        assertNull(LastPlayback.take(2_000L))
    }

    @Test
    fun `a change of settings drops what was kept`() {
        LastPlayback.save(point(), LastPlayback.generation)
        LastPlayback.forget()
        assertNull(LastPlayback.take(2_000L))
    }
}
