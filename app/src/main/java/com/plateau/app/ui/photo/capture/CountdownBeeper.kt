package com.plateau.app.ui.photo.capture

import android.media.AudioManager
import android.media.ToneGenerator
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

/** Suoni del conto alla rovescia: chi è lontano dal telefono sente quando sta per scattare. */
interface CountdownBeeper {
    fun tick()
    fun shutter()
}

@Singleton
class ToneCountdownBeeper @Inject constructor() : CountdownBeeper {
    // Alcuni telefoni rifiutano il ToneGenerator (audio occupato): allora il conto resta muto, non si rompe.
    private val tones by lazy { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, VOLUME) }.getOrNull() }

    override fun tick() { tones?.startTone(ToneGenerator.TONE_PROP_BEEP, TICK_MS) }

    override fun shutter() { tones?.startTone(ToneGenerator.TONE_PROP_ACK, SHUTTER_MS) }

    private companion object {
        const val VOLUME = 80
        const val TICK_MS = 120
        const val SHUTTER_MS = 300
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class CountdownBeeperModule {
    @Binds
    abstract fun bind(beeper: ToneCountdownBeeper): CountdownBeeper
}
