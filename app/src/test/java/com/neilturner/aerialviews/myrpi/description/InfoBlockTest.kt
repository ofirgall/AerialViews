package com.neilturner.aerialviews.myrpi.description

import android.net.Uri
import com.neilturner.aerialviews.models.videos.AerialMedia
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class InfoBlockTest {
    private val events = mutableListOf<String>()

    private val sink =
        object : InfoBlock.Sink {
            override fun fadeBlock(
                visible: Boolean,
                millis: Long,
            ) {
                events += if (visible) "in($millis)" else "out($millis)"
            }

            override fun swapText(
                text: DescriptionText,
                media: AerialMedia?,
            ) {
                events += "swap(${text.title})"
            }
        }

    private fun media(title: String) = AerialMedia(mockk<Uri>(relaxed = true)).also { it.metadata.title = title }

    private val block =
        InfoBlock(sink, { 280 }, { 210 }, describe = { DescriptionText(title = it.metadata.title) })

    @Test
    fun `a switch is out, swap while invisible, in`() {
        block.itemShown(media("A"))
        events.clear()

        block.dipStarting()
        block.setMedia(media("B"))
        block.itemShown(media("B"))

        assertEquals(listOf("out(280)", "swap(B)", "in(210)"), events)
    }

    @Test
    fun `a new item alone changes nothing on screen`() {
        block.setMedia(media("A"))
        assertEquals(emptyList<String>(), events)
        assertEquals("A", block.pending?.metadata?.title)
    }

    @Test
    fun `ten switches always go out, swap, in`() {
        val seen = mutableListOf<String>()
        var fullyVisible = false
        val checking =
            object : InfoBlock.Sink {
                override fun fadeBlock(
                    visible: Boolean,
                    millis: Long,
                ) {
                    seen += if (visible) "in" else "out"
                    fullyVisible = visible // each fade completes before the next event
                }

                override fun swapText(
                    text: DescriptionText,
                    media: AerialMedia?,
                ) {
                    seen += if (fullyVisible) "swap-while-visible" else "swap"
                }
            }
        val b = InfoBlock(checking, { 280 }, { 210 }, describe = { DescriptionText(title = it.metadata.title) })
        b.itemShown(media("first"))
        repeat(10) {
            b.dipStarting()
            b.setMedia(media("n$it"))
            b.itemShown(media("n$it"))
        }
        assertEquals(false, "swap-while-visible" in seen)
        assertEquals(listOf("swap", "in") + List(10) { listOf("out", "swap", "in") }.flatten(), seen)
    }

    @Test
    fun `durations are read at the time of each switch`() {
        var out = 280L
        var inn = 210L
        val b = InfoBlock(sink, { out }, { inn }, describe = { DescriptionText(title = it.metadata.title) })
        out = 100
        inn = 50
        b.dipStarting()
        b.itemShown(media("A"))
        assertEquals(listOf("out(100)", "swap(A)", "in(50)"), events)
    }

    @Test
    fun `clearing the media empties the text`() {
        block.setMedia(null)
        assertEquals(listOf("swap()"), events)
    }
}
