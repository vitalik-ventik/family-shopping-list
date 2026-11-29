package com.familyshopping.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import com.familyshopping.app.R

object SoundEffectPlayer {
    private const val DEFAULT_VOLUME = 0.5f

    @Volatile
    private var soundPool: SoundPool? = null

    @Volatile
    private var boughtSoundId: Int = 0

    @Volatile
    private var unboughtSoundId: Int = 0

    @Volatile
    private var boughtSoundLoaded: Boolean = false

    @Volatile
    private var unboughtSoundLoaded: Boolean = false

    fun preload(context: Context) {
        if (soundPool != null) return
        synchronized(this) {
            if (soundPool != null) return
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(attrs)
                .build()
            pool.setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0) {
                    when (sampleId) {
                        boughtSoundId -> boughtSoundLoaded = true
                        unboughtSoundId -> unboughtSoundLoaded = true
                    }
                }
            }
            boughtSoundId = pool.load(context.applicationContext, R.raw.pencil_bought, 1)
            unboughtSoundId = pool.load(context.applicationContext, R.raw.pencil_unbought, 1)
            soundPool = pool
        }
    }

    fun playBoughtSound(context: Context, volume: Float = DEFAULT_VOLUME) {
        val appContext = context.applicationContext
        preload(appContext)
        playSound(
            appContext = appContext,
            soundId = boughtSoundId,
            isLoaded = boughtSoundLoaded,
            rawResId = R.raw.pencil_bought,
            volume = volume
        )
    }

    fun playUnboughtSound(context: Context, volume: Float = DEFAULT_VOLUME) {
        val appContext = context.applicationContext
        preload(appContext)
        playSound(
            appContext = appContext,
            soundId = unboughtSoundId,
            isLoaded = unboughtSoundLoaded,
            rawResId = R.raw.pencil_unbought,
            volume = volume
        )
    }

    private fun playSound(
        appContext: Context,
        soundId: Int,
        isLoaded: Boolean,
        rawResId: Int,
        volume: Float
    ) {
        val safeVolume = volume.coerceIn(0f, 1f)
        if (safeVolume <= 0.005f) return

        val pool = soundPool
        if (pool != null && isLoaded && soundId != 0) {
            pool.play(soundId, safeVolume, safeVolume, 1, 0, 1.0f)
            return
        }
        runCatching {
            MediaPlayer.create(appContext, rawResId)?.apply {
                setVolume(safeVolume, safeVolume)
                setOnCompletionListener { mp ->
                    runCatching { mp.release() }
                }
                setOnErrorListener { mp, _, _ ->
                    runCatching { mp.release() }
                    true
                }
                start()
            }
        }
    }
}
