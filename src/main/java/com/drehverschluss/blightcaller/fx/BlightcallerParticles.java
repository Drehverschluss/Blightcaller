package com.drehverschluss.blightcaller.fx;

import com.drehverschluss.blightcaller.Blightcaller;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Particle types of Blightcaller (drawn on the client by {@code client.fx}). */
public final class BlightcallerParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, Blightcaller.MODID);

    /**
     * Cast of Gravebind: starts a wave of chain that runs over the ground away from the caster (drawn by the client, the
     * particle itself is invisible). Used once by the spell's release particles ({@code shape NONE}, {@code anchor GROUND}).
     */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> GRAVE_WAVE =
            PARTICLES.register("grave_wave", () -> new SimpleParticleType(true));

    // ---- own particle set (phase 14A, used by the spells and curses since 14B1, soul shred 14B1.1): registered on both sides, drawn by
    // client.fx.BlightParticle; Spell Engine files can name them like its own particles.

    /** Rot smoke: thick, uneven puffs with a dark rim, green by default (meant to replace Spell Engine's smoke_medium). */
    public static final DeferredHolder<ParticleType<?>, BlightParticleType> ROT_SMOKE = PARTICLES.register("rot_smoke", BlightParticleType::new);
    /** Rot drip: a thick drop that hangs, falls and splashes on the ground (meant to replace dripping_blood). */
    public static final DeferredHolder<ParticleType<?>, BlightParticleType> ROT_DRIP = PARTICLES.register("rot_drip", BlightParticleType::new);
    /** Spore: a matte, soft mote of pollen drifting and slowly sinking, yellow green, at most faintly glimmering (14B1). */
    public static final DeferredHolder<ParticleType<?>, BlightParticleType> SPORE = PARTICLES.register("spore", BlightParticleType::new);
    /** Hex ember: a small flickering violet ember that burns down (meant to replace magic_spark). */
    public static final DeferredHolder<ParticleType<?>, BlightParticleType> HEX_EMBER = PARTICLES.register("hex_ember", BlightParticleType::new);
    /**
     * Hex skull: a small bone-white skull, only its eyes glow violet. Unused since 14B1.1 (the user found our skulls too
     * distracting, Spell Engine's magic_skull is back); kept registered with its textures for later.
     */
    public static final DeferredHolder<ParticleType<?>, BlightParticleType> HEX_SKULL = PARTICLES.register("hex_skull", BlightParticleType::new);
    /**
     * Burning skull (14B1): a bone skull that catches a violet soul flame while it rises and ends as the glowing violet skull.
     * Unused since 14B1.1 (like the hex skull), kept registered with its textures and code for later.
     */
    public static final DeferredHolder<ParticleType<?>, BlightParticleType> BURNING_SKULL = PARTICLES.register("burning_skull", BlightParticleType::new);
    /** Rune: one of several angular carved runes, violet (meant to replace magic_stripe). */
    public static final DeferredHolder<ParticleType<?>, BlightParticleType> RUNE = PARTICLES.register("rune", BlightParticleType::new);
    /**
     * Soul shred (14B1.1): Soul Rend's sign on the mob, a shred of soul that tears loose and flutters away sideways (the look
     * of Drain Soul's shreds, which follow the strands instead).
     */
    public static final DeferredHolder<ParticleType<?>, BlightParticleType> SOUL_SHRED = PARTICLES.register("soul_shred", BlightParticleType::new);
    /** Rot stain (14B2): a flat green stain on the ground where a drip of Soul Rot's sign landed, fades in 1.5 to 2 seconds. */
    public static final DeferredHolder<ParticleType<?>, BlightParticleType> ROT_STAIN = PARTICLES.register("rot_stain", BlightParticleType::new);
    /**
     * Rot ring (14B2): Blight Burst's flat green ground ring (instead of Spell Engine's area_effect_293); its scale is the radius in
     * blocks. Spreads quickly and fades, no curse sign in it.
     */
    public static final DeferredHolder<ParticleType<?>, BlightParticleType> ROT_RING = PARTICLES.register("rot_ring", BlightParticleType::new);

    private BlightcallerParticles() {}

    public static void register(IEventBus modBus) {
        PARTICLES.register(modBus);
    }
}
