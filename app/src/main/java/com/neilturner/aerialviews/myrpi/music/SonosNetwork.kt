package com.neilturner.aerialviews.myrpi.music

import android.content.Context
import android.graphics.Bitmap
import com.neilturner.aerialviews.services.sonos.SonosClient
import com.neilturner.aerialviews.services.sonos.SonosDiscovery

/** The real network: upstream's SSDP discovery and UPnP client. */
class SonosNetwork(
    context: Context,
) : SonosIo {
    private val appContext = context.applicationContext

    override suspend fun discover(): List<Speaker> = SonosDiscovery.discover(appContext, SEARCH_SECONDS).map { Speaker(it.ip, it.name) }

    override fun transportState(ip: String): String = SonosClient.transportState(ip)

    override fun position(ip: String): SonosClient.Position = SonosClient.position(ip)

    override fun art(uri: String): Bitmap? = SonosClient.fetchAlbumArt(uri, ART_PX)

    private companion object {
        const val SEARCH_SECONDS = 4
        const val ART_PX = 128
    }
}
