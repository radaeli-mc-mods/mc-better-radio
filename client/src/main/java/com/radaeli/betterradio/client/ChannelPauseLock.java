package com.radaeli.betterradio.client;

/**
 * Coordinates audio-thread pause locking for Better Radio channels so vanilla screen transitions
 * or asynchronous buffer attachment cannot briefly play a paused track.
 */
public final class ChannelPauseLock {
    private volatile boolean locked;
    private boolean playDeferred;

    public boolean isLocked() {
        return locked;
    }

    public boolean interceptPlay() {
        if (!locked) {
            return false;
        }
        playDeferred = true;
        return true;
    }

    public boolean interceptUnpause() {
        return locked;
    }

    public void setLocked(boolean lock, Runnable pauseAction, Runnable playAction, Runnable unpauseAction) {
        this.locked = lock;
        if (lock) {
            pauseAction.run();
        } else if (playDeferred) {
            playDeferred = false;
            playAction.run();
        } else {
            unpauseAction.run();
        }
    }

    public void reset() {
        locked = false;
        playDeferred = false;
    }
}
