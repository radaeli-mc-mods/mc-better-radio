package com.radaeli.betterradio.mixin;

import com.radaeli.betterradio.client.RadioAudioChannel;
import com.radaeli.betterradio.client.RadioSoundEngine;
import com.radaeli.betterradio.client.RadioSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/** Locks Better Radio channels before initial playback or screen-resume can unpause them. */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin implements RadioSoundEngine {
    @Shadow @Final private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;

    @Override
    public boolean betterRadio$setSoundInstancePaused(SoundInstance instance, boolean paused) {
        ChannelAccess.ChannelHandle handle = instanceToChannel.get(instance);
        if (handle == null || handle.isStopped()) {
            return false;
        }
        handle.execute(channel -> ((RadioAudioChannel) channel).betterRadio$setPauseLocked(paused));
        return true;
    }

    @Inject(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)V",
            at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Multimap;put(Ljava/lang/Object;Ljava/lang/Object;)Z",
                    shift = At.Shift.AFTER, remap = false))
    private void betterRadio$lockInitialPlayback(SoundInstance soundInstance, CallbackInfo ci) {
        if (soundInstance instanceof RadioSoundInstance radio && radio.betterRadio$startsPaused()) {
            ChannelAccess.ChannelHandle handle = instanceToChannel.get(soundInstance);
            if (handle != null) {
                handle.execute(channel -> ((RadioAudioChannel) channel).betterRadio$setPauseLocked(true));
            }
        }
    }
}
