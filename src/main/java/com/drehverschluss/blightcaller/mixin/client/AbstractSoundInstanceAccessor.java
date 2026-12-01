package com.drehverschluss.blightcaller.mixin.client;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Raw volume and pitch of a sound instance before it is resolved (phase 14C, {@code client.sound.SoundLayers}): the getters multiply
 * them with the chosen sound, which does not exist yet when the play event comes.
 */
@Mixin(AbstractSoundInstance.class)
public interface AbstractSoundInstanceAccessor {
    @Accessor("volume")
    float blightcaller$volume();

    @Accessor("pitch")
    float blightcaller$pitch();
}
