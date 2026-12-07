package com.radaeli.betterradio.client;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ChannelPauseLockTest {
    @Test
    public void unpauseIsAllowedWhenUnlockedAndBlockedWhileLocked() {
        ChannelPauseLock lock = new ChannelPauseLock();
        List<String> actions = new ArrayList<>();

        assertFalse(lock.isLocked());
        assertFalse(lock.interceptUnpause());

        lock.setLocked(true, () -> actions.add("pause"), () -> actions.add("play"), () -> actions.add("unpause"));
        assertTrue(lock.isLocked());
        assertTrue(lock.interceptUnpause());

        lock.setLocked(false, () -> actions.add("pause"), () -> actions.add("play"), () -> actions.add("unpause"));
        assertFalse(lock.isLocked());
        assertFalse(lock.interceptUnpause());

        assertEquals(List.of("pause", "unpause"), actions);
    }

    @Test
    public void playInterceptedWhileLockedDefersUntilUnlockAndClearsDeferredFlag() {
        ChannelPauseLock lock = new ChannelPauseLock();
        List<String> actions = new ArrayList<>();

        lock.setLocked(true, () -> actions.add("pause"), () -> actions.add("play"), () -> actions.add("unpause"));
        assertTrue(lock.interceptPlay());
        assertTrue(lock.interceptUnpause());

        // Redundant lock re-application must not lose the deferred play flag.
        lock.setLocked(true, () -> actions.add("pause"), () -> actions.add("play"), () -> actions.add("unpause"));

        lock.setLocked(false, () -> actions.add("pause"), () -> actions.add("play"), () -> actions.add("unpause"));
        assertFalse(lock.interceptPlay());

        // Subsequent unlock without a deferred play runs unpause normally.
        lock.setLocked(true, () -> actions.add("pause"), () -> actions.add("play"), () -> actions.add("unpause"));
        lock.setLocked(false, () -> actions.add("pause"), () -> actions.add("play"), () -> actions.add("unpause"));

        assertEquals(List.of("pause", "pause", "play", "pause", "unpause"), actions);
    }

    @Test
    public void lockingAndUnlockingBeforePlayDoesNotBlockLaterPlay() {
        ChannelPauseLock lock = new ChannelPauseLock();
        List<String> actions = new ArrayList<>();

        lock.setLocked(true, () -> actions.add("pause"), () -> actions.add("play"), () -> actions.add("unpause"));
        lock.setLocked(false, () -> actions.add("pause"), () -> actions.add("play"), () -> actions.add("unpause"));

        assertFalse(lock.interceptPlay());
        assertEquals(List.of("pause", "unpause"), actions);
    }

    @Test
    public void resetClearsBothLockAndDeferredPlay() {
        ChannelPauseLock lock = new ChannelPauseLock();
        List<String> actions = new ArrayList<>();

        lock.setLocked(true, () -> actions.add("pause"), () -> actions.add("play"), () -> actions.add("unpause"));
        assertTrue(lock.interceptPlay());

        lock.reset();
        assertFalse(lock.isLocked());
        assertFalse(lock.interceptPlay());
        assertFalse(lock.interceptUnpause());

        lock.setLocked(false, () -> actions.add("pause"), () -> actions.add("play"), () -> actions.add("unpause"));
        assertEquals(List.of("pause", "unpause"), actions);
    }
}
