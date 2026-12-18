package com.neilturner.aerialviews.myrpi.music

import android.content.Context
import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.appearance.AppearanceStore
import com.neilturner.aerialviews.myrpi.appearance.SharedPrefsAppearanceStore
import com.neilturner.aerialviews.myrpi.description.DescriptionLayer
import com.neilturner.aerialviews.myrpi.description.InfoLook
import com.neilturner.aerialviews.myrpi.panel.PanelLayer

/** Wires the Sonos follower to the screen and the panel for the length of one session. */
object MusicSession {
    /** The follower runs only while the line can show: Show music is on and the size isn't Off. */
    fun enabled(store: AppearanceStore): Boolean =
        store.get(AppearanceSettings.MUSIC_SHOW) && InfoLook.sizeSp(store.get(AppearanceSettings.MUSIC_SIZE)) > 0f

    /** Starts following; the caller calls [SonosFollower.stop] when the session ends. */
    fun start(
        context: Context,
        panel: PanelLayer,
        description: DescriptionLayer?,
    ): SonosFollower {
        val store = SharedPrefsAppearanceStore(context)
        val follower = SonosFollower(SonosNetwork(context), enabled = { enabled(store) })
        panel.setMusic(follower.nowPlaying)
        description?.setMusic(follower.nowPlaying)
        follower.start()
        return follower
    }
}
