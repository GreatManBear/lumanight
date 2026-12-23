package com.lumanight.tv.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import com.lumanight.tv.LumaNightApplication

/**
 * Listens for media apps opening/closing audio effect sessions so optional
 * Night Dialogue Compression can attach cleanly without deprecated global session 0.
 */
class AudioSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR)
        if (sessionId <= 0) return

        val audioController = (context.applicationContext as LumaNightApplication).audioController
        when (intent.action) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                audioController.onAudioSessionOpened(sessionId)
            }
            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                audioController.onAudioSessionClosed(sessionId)
            }
        }
    }
}
