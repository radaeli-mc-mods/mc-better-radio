package com.radaeli.betterradio.client;

import net.minecraft.client.resources.sounds.SoundInstance;

/** Exposes pause-locking for a single SoundInstance on SoundEngine. */
public interface RadioSoundEngine {
    boolean betterRadio$setSoundInstancePaused(SoundInstance instance, boolean paused);
}
