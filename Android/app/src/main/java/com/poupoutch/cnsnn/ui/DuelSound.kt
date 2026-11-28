package com.poupoutch.cnsnn.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import com.poupoutch.cnsnn.R

/**
 * The "match found" sound of a live duel (res/raw/duel_found.m4a, the same file as the iPhone's
 * App/Resources/duel-found.m4a): a rising pad, four quick notes and a "gling". Silent when the phone is
 * on vibrate or silent.
 */
object DuelSound {
    fun found(context: Context) = play(context, R.raw.duel_found)

    /**
     * The found word's sound (res/raw/word_found.m4a, the same file as the iPhone's App/Resources/word-found.m4a):
     * Mixkit's "Christmas reveal tones", shortened and softened; its last tone comes [WORD_LEAD] s after the start.
     */
    fun wordFound(context: Context) = play(context, R.raw.word_found)
    const val WORD_LEAD = 0.65f

    private fun play(context: Context, sound: Int) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        runCatching {
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            val player = MediaPlayer.create(context, sound, attributes, audio.generateAudioSessionId()) ?: return
            player.setOnCompletionListener { it.release() }
            player.start()
        }
    }
}
