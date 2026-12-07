package com.radaeli.betterradio.client;

/** Only Better Radio's own channels opt in to streaming offset bookkeeping and pause locking. */
public interface RadioAudioChannel {
    void betterRadio$trackProgress(AudioPlaybackProgress progress);

    void betterRadio$setPauseLocked(boolean locked);
}
