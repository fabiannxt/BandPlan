package io.github.fabiannxt.bandplan.ios

import io.github.fabiannxt.bandplan.ui.AudioHub
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.Foundation.NSNumber
import platform.MediaPlayer.MPChangePlaybackPositionCommandEvent
import platform.MediaPlayer.MPMediaItemPropertyArtist
import platform.MediaPlayer.MPMediaItemPropertyPlaybackDuration
import platform.MediaPlayer.MPMediaItemPropertyTitle
import platform.MediaPlayer.MPNowPlayingInfoCenter
import platform.MediaPlayer.MPNowPlayingInfoPropertyElapsedPlaybackTime
import platform.MediaPlayer.MPNowPlayingInfoPropertyPlaybackRate
import platform.MediaPlayer.MPRemoteCommandCenter
import platform.MediaPlayer.MPRemoteCommandHandlerStatus

/**
 * Wiedergabe bei geschlossener App (abgesprochen 17.12.2026): Steuerung auf dem Sperrbildschirm
 * und im Kontrollzentrum (Song, Fortschritt, ⏯, ±10 s), auch mit Kopfhörer-Tasten.
 */
internal object IosNowPlaying {
    private var started = false
    private var shown = false
    private val ok = MPRemoteCommandHandlerStatus.MPRemoteCommandHandlerStatusSuccess

    fun start() {
        if (started) return
        started = true
        val c = MPRemoteCommandCenter.sharedCommandCenter()
        c.togglePlayPauseCommand.addTargetWithHandler { _ -> AudioHub.toggle(); ok }
        c.playCommand.addTargetWithHandler { _ -> if (!AudioHub.isPlaying) AudioHub.toggle(); ok }
        c.pauseCommand.addTargetWithHandler { _ -> if (AudioHub.isPlaying) AudioHub.toggle(); ok }
        c.skipForwardCommand.preferredIntervals = listOf(NSNumber(double = 10.0))
        c.skipForwardCommand.addTargetWithHandler { _ -> AudioHub.skip(10_000); ok }
        c.skipBackwardCommand.preferredIntervals = listOf(NSNumber(double = 10.0))
        c.skipBackwardCommand.addTargetWithHandler { _ -> AudioHub.skip(-10_000); ok }
        c.changePlaybackPositionCommand.addTargetWithHandler { e ->
            (e as? MPChangePlaybackPositionCommandEvent)?.let { AudioHub.seekTo((it.positionTime * 1000).toLong()) }
            ok
        }
        // Jede Sekunde: Stelle aktualisieren (auch ohne sichtbare Oberfläche) und anzeigen
        MainScope().launch {
            while (true) {
                AudioHub.tick()
                update()
                delay(1_000)
            }
        }
    }

    private fun update() {
        val center = MPNowPlayingInfoCenter.defaultCenter()
        val now = AudioHub.now
        if (now == null) {
            if (shown) center.nowPlayingInfo = null
            shown = false
            return
        }
        center.nowPlayingInfo = mapOf<Any?, Any?>(
            MPMediaItemPropertyTitle to now.song,
            MPMediaItemPropertyArtist to now.track,
            MPMediaItemPropertyPlaybackDuration to NSNumber(double = AudioHub.length() / 1000.0),
            MPNowPlayingInfoPropertyElapsedPlaybackTime to NSNumber(double = AudioHub.position() / 1000.0),
            MPNowPlayingInfoPropertyPlaybackRate to NSNumber(double = if (AudioHub.isPlaying) 1.0 else 0.0),
        )
        shown = true
    }
}
