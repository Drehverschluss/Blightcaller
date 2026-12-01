package com.drehverschluss.blightcaller.fx;

import com.drehverschluss.blightcaller.Blightcaller;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Blightcaller's own sounds (phase 14C, concept 15.6): every spell has its own casting and release sound, and the moments of the
 * curses have theirs. All of them are entries in {@code assets/blightcaller/sounds.json} that only use vanilla sound files (pitch,
 * volume, variants); a sound made of several vanilla sounds at once has layer events that the client plays with it
 * ({@code assets/blightcaller/sound_layers.json}, {@code client.sound.SoundLayers}). Only the main events are registered here: the
 * server plays them (spell files, Pestilence) or the client plays them for a moment. The equip sounds of the robes (phase 12B) are
 * registered with the armour materials ({@code item.BlightcallerItems}).
 */
public final class BlightcallerSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Blightcaller.MODID);

    // spells (named in the spell files); the hits keep their vanilla or Spell Engine sound and only get an own subtitle
    static {
        for (String spell : new String[] {"hex_bolt", "blight_burst", "soul_rot", "enfeeble", "gravebind", "pestilence", "drain_soul"}) {
            register("spell." + spell + ".casting");
            register("spell." + spell + ".release");
            register("spell." + spell + ".impact");
        }
        register("spell.drain_soul.start");
        register("spell.last_rites.release");
        register("spell.last_rites.impact");
    }

    // moments (played from code)
    /** Last Rites: the burst after the implosion (client, at the main target). */
    public static final Holder<SoundEvent> LAST_RITES_BURST = register("moment.last_rites.burst");
    /** Curse level 3 (client, only for players with an own curse on the target). */
    public static final Holder<SoundEvent> CURSE_LEVEL = register("moment.curse_level");
    /** Enfeeble put on: its copy sags (client). */
    public static final Holder<SoundEvent> ENFEEBLE_SAG = register("moment.enfeeble.sag");
    /** Pestilence jumps to a new carrier (server). */
    public static final Holder<SoundEvent> PESTILENCE_JUMP = register("moment.pestilence.jump");
    /** A cursed enemy dies (client, only for own curses, throttled). */
    public static final Holder<SoundEvent> DEATH = register("moment.death");

    private BlightcallerSounds() {}

    private static Holder<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(Blightcaller.id(name)));
    }

    public static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }
}
