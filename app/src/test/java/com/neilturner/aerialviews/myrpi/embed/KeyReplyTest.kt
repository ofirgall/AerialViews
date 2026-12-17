package com.neilturner.aerialviews.myrpi.embed

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class KeyReplyTest {
    @Test
    fun `not used, used, and used with the launcher starting the screensaver`() {
        assertEquals(0, KeyReply.of(used = false, startScreensaver = false))
        assertEquals(1, KeyReply.of(used = true, startScreensaver = false))
        assertEquals(2, KeyReply.of(used = true, startScreensaver = true))
    }

    @Test
    fun `a start request wins even if the key isn't reported used`() {
        assertEquals(2, KeyReply.of(used = false, startScreensaver = true))
    }
}
