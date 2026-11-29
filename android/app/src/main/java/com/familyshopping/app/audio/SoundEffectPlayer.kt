package com.familyshopping.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import com.familyshopping.app.R

object SoundEffectPlayer {
    private const val BOUGHT_SOUND_VOLUME = 0.675f

    @Volatile
    private var soundPool: SoundPool? = null

    @Volatile
    private var boughtSoundId: Int = 0

    @Volatile
    private var boughtSoundLoaded: Boolean = false

    fun preload(context: Context) {
        if (soundPool != null) return
        synchronized(this) {
            if (soundPool != null) return
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder()
                .setMaxStreams(2)
                .setAudioAttributes(attrs)
                .build()
            pool.setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0 && sampleId == boughtSoundId) {
                    boughtSoundLoaded = true
                }
            }
            boughtSoundId = pool.load(context.applicationContext, R.raw.pencil_bought, 1)
            soundPool = pool
        }
    }

    fun playBoughtSound(context: Context) {
        val appContext = context.applicationContext
        preload(appContext)
        val pool = soundPool
        if (pool != null && boughtSoundLoaded && boughtSoundId != 0) {
            pool.play(boughtSoundId, BOUGHT_SOUND_VOLUME, BOUGHT_SOUND_VOLUME, 1, 0, 1.0f)
            return
        }
        runCatching {
            MediaPlayer.create(appContext, R.raw.pencil_bought)?.apply {
                setVolume(BOUGHT_SOUND_VOLUME, BOUGHT_SOUND_VOLUME)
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
