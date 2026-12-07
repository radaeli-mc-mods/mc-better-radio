package com.radaeli.betterradio.client;

import com.radaeli.betterradio.mixin.SoundManagerAccessor;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;

/** Applies or clears the audio-thread pause lock for a specific SoundInstance. */
public final class RadioChannelPause {
    private RadioChannelPause() {}

    public static boolean setPaused(SoundManager soundManager, SoundInstance soundInstance, boolean paused) {
        if (soundManager == null || soundInstance == null) {
            return false;
        }
        SoundEngine engine = ((SoundManagerAccessor) soundManager).betterRadio$getSoundEngine();
        if (engine == null) {
            return false;
        }
        return ((RadioSoundEngine) engine).betterRadio$setSoundInstancePaused(soundInstance, paused);
    }
}
