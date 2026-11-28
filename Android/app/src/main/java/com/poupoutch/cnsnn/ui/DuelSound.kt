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
     * The found word's sounds (res/raw/word_note1…6 and word_boom, the same files as the iPhone's App/Resources):
     * each vowel landing on the board plays one note of Mixkit's "Christmas reveal tones", a step higher each time
     * (C D E G A C; past the 6th, the highest again), and the burst a soft boom with the same sound's sparkle.
     */
    private val wordNotes = intArrayOf(R.raw.word_note1, R.raw.word_note2, R.raw.word_note3, R.raw.word_note4, R.raw.word_note5, R.raw.word_note6)
    fun wordNote(context: Context, n: Int) = play(context, wordNotes[(n - 1).coerceIn(0, wordNotes.size - 1)])
    fun wordBoom(context: Context) = play(context, R.raw.word_boom)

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
