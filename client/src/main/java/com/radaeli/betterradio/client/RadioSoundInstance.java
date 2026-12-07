package com.radaeli.betterradio.client;

/** Marks a SoundInstance that must start with its audio channel pause-locked before playback begins. */
public interface RadioSoundInstance {
    boolean betterRadio$startsPaused();
}
