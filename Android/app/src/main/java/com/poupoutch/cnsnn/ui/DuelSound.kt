package com.poupoutch.cnsnn.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import com.poupoutch.cnsnn.R
import com.poupoutch.cnsnn.core.DuelEmote

/**
 * The "match found" sound of a live duel (res/raw/duel_found.m4a, the same file as the iPhone's
 * App/Resources/duel-found.m4a): a rising pad, four quick notes and a "gling". Silent when the phone is
 * on vibrate or silent.
 */
object DuelSound {
    fun found(context: Context) = play(context, R.raw.duel_found)
    /** The lightning strikes between both players (res/raw/duel_strike, the iPhone's duel-strike.m4a): the found word's own boom, deeper. */
    fun strike(context: Context) {
        val sounds = pool
        if (sounds != null && synchronized(loaded) { strikeId in loaded }) {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) sounds.play(strikeId, 1f, 1f, 1, 0, 1f)
        } else play(context, R.raw.duel_strike)
    }
    /** 1.7.1: a mode opened or a milestone reached (res/raw/unlock, the iPhone's unlock.m4a; FluidR3, CC BY 3.0). */
    /**
     * The unlock sound, prepared and NOT started: the moment starts it and runs its animation on the player's own
     * position (Yasin 12 Dec: "faut que ce soit synchro"). Null when the phone is on silent or vibrate.
     */
    /** 1.7.1: the badge sound (res/raw/badge.m4a, as the iPhone's): the spin's whoosh, the hit at [DAILY_BADGE_HIT] s. */
    fun badgePlayer(context: Context): MediaPlayer? {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return null
        return runCatching {
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            MediaPlayer.create(context, R.raw.badge, attributes, audio.generateAudioSessionId())
        }.getOrNull()
    }
    const val DAILY_BADGE_HIT = 2.2f

    /**
     * 1.7.2 (Yasin 25 Dec, "H2 chœur"): the whole Défi done (res/raw/defi_complete.m4a, as the iPhone's; FluidR3, CC BY 3.0):
     * a kalimba note per tick at [DEFI_TICKS] s, then choir, strings and timpani at [DEFI_BOOM] s, when the vowels rain.
     */
    fun defiComplete(context: Context) = play(context, R.raw.defi_complete)
    val DEFI_TICKS = listOf(0.43f, 0.73f, 1.03f)
    const val DEFI_BOOM = 1.38f

    /**
     * 1.7.2 (Yasin 27 Dec, mockup B "Les mots arrivent", notes/paliers-mots): a word milestone (res/raw/milestone.m4a,
     * the iPhone's milestone.m4a; FluidR3, CC BY 3.0): a marimba note per wave of words at [MILESTONE_TICKS] s, a harp
     * run, then timpani, horns and strings at [MILESTONE_HIT] s. Prepared, NOT started (MilestoneReveal starts it).
     */
    fun milestonePlayer(context: Context): MediaPlayer? {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return null
        return runCatching {
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            MediaPlayer.create(context, R.raw.milestone, attributes, audio.generateAudioSessionId())
        }.getOrNull()
    }
    val MILESTONE_TICKS = List(14) { k -> 0.25f + 2.05f * Math.pow(k / 13.0, 0.75).toFloat() }
    const val MILESTONE_HIT = 2.5f
    const val MILESTONE_TEXT = 3.05f

    fun unlockPlayer(context: Context): MediaPlayer? {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return null
        return runCatching {
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            MediaPlayer.create(context, R.raw.unlock, attributes, audio.generateAudioSessionId())
        }.getOrNull()
    }

    /**
     * The found word's sound (res/raw/word_found1…8, the same files as the iPhone's App/Resources/word-found1…8.m4a):
     * Mixkit's "Christmas reveal tones" in one version per number of vowels to land, with a soft boom (FluidR3 taiko,
     * CC BY 3.0) where the word bursts. The animation follows it: each vowel lands on its note ([WORD_LANDINGS]), the
     * word bursts [WORD_BOOM] s after the last one.
     */
    private val wordSounds = intArrayOf(R.raw.word_found1, R.raw.word_found2, R.raw.word_found3, R.raw.word_found4,
        R.raw.word_found5, R.raw.word_found6, R.raw.word_found7, R.raw.word_found8)
    val WORD_LANDINGS = listOf(listOf(0.03f), listOf(0.03f, 0.274f), listOf(0.03f, 0.157f, 0.401f), listOf(0.03f, 0.113f, 0.24f, 0.484f),
        listOf(0.03f, 0.14f, 0.223f, 0.35f, 0.594f), listOf(0.03f, 0.14f, 0.25f, 0.333f, 0.46f, 0.704f),
        listOf(0.03f, 0.14f, 0.25f, 0.36f, 0.443f, 0.57f, 0.814f), listOf(0.03f, 0.14f, 0.25f, 0.36f, 0.47f, 0.553f, 0.68f, 0.924f))
    const val WORD_BOOM = 0.15f
    fun wordVersion(vowels: Int) = vowels.coerceIn(1, wordSounds.size)
    private var pool: SoundPool? = null
    private val poolIds = IntArray(8)
    private var strikeId = -1
    private val loaded = HashSet<Int>()

    /** Loads the 8 sounds once, when a game opens: playing one then starts at once (creating a player at the moment
     *  the word is found made the animation skip its first images). */
    fun warmWord(context: Context) {
        if (pool != null) return
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        val sounds = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(attributes).build()
        sounds.setOnLoadCompleteListener { _, id, status -> if (status == 0) synchronized(loaded) { loaded += id } }
        wordSounds.forEachIndexed { i, res -> poolIds[i] = sounds.load(context.applicationContext, res, 1) }
        strikeId = sounds.load(context.applicationContext, R.raw.duel_strike, 1)
        pool = sounds
    }

    fun wordFound(context: Context, vowels: Int) {
        val index = wordVersion(vowels) - 1
        val sounds = pool; val id = poolIds[index]
        if (sounds != null && synchronized(loaded) { id in loaded }) {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
            sounds.play(id, 1f, 1f, 1, 0, 1f)
        } else play(context, wordSounds[index])
    }

    /** The opponent found a word: the one-note version of the found word's sound, quiet. */
    fun scored(context: Context) {
        val sounds = pool ?: return
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL || synchronized(loaded) { poolIds[0] !in loaded }) return
        sounds.play(poolIds[0], 0.35f, 0.35f, 1, 0, 1f)
    }

    private var emotePlayer: MediaPlayer? = null
    /** An emote's own sound (assets/emotes/<id>.mp3). One at a time: the newest takes over. */
    fun emote(context: Context, emote: DuelEmote, volume: Float) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        emotePlayer?.release(); emotePlayer = null
        runCatching {
            val player = MediaPlayer()
            player.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            context.assets.openFd("emotes/${emote.id}.mp3").use { player.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            player.setVolume(volume, volume)
            player.setOnPreparedListener { it.start() }
            player.setOnCompletionListener { it.release(); if (emotePlayer === it) emotePlayer = null }
            emotePlayer = player
            player.prepareAsync()
        }
    }

    private fun play(context: Context, sound: Int) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        runCatching {
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            val player = MediaPlayer.create(context, sound, attributes, audio.generateAudioSessionId()) ?: return
            player.setOnCompletionListener { it.release() }
            player.start()
        }
    }
}
