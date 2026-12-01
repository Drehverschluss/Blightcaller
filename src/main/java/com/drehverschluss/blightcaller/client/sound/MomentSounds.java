package com.drehverschluss.blightcaller.client.sound;

import com.drehverschluss.blightcaller.curse.CurseView;
import com.drehverschluss.blightcaller.fx.BlightcallerSounds;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Sounds of the curse moments that the client plays itself (phase 14C, concept 15.5, 15.6), called from {@code client.fx.Moments}.
 * Played locally at the mob, so nothing goes over the network:
 * <ul>
 *     <li>Last Rites: the burst, once per cast at the main target, 5 ticks after the implosion (everyone near who gets the moment).</li>
 *     <li>Curse level 3: a short dark ring, only for a player with an own curse on the target, at most once per second; several
 *     targets reaching level 3 close together give one sound (decided 26.11. and at the halt of 14A).</li>
 *     <li>Enfeeble put on: the copy of the mob sags (everyone who sees it, like the copy), at most once per 4 ticks.</li>
 *     <li>A cursed enemy dies: a very quiet escaping soul, only if it wore an own curse, at most once per half second.</li>
 * </ul>
 */
public final class MomentSounds {
    /** Curse level 3: at most once per second. */
    private static final int LEVEL_GAP = 20;
    private static final int SAG_GAP = 4;
    private static final int DEATH_GAP = 10;

    private static long lastLevel = Long.MIN_VALUE;
    private static long lastSag = Long.MIN_VALUE;
    private static long lastDeath = Long.MIN_VALUE;

    /** Counters for the probe and the report. */
    public static int bursts;
    public static int levels;
    public static int levelsSkippedNotOwn;
    public static int levelsThrottled;
    public static int sags;
    public static int deaths;
    public static int deathsThrottled;

    private MomentSounds() {}

    /** Last Rites burst at the main target. */
    public static void ritesBurst(ClientLevel level, Vec3 at) {
        play(level, at, BlightcallerSounds.LAST_RITES_BURST);
        bursts++;
    }

    /** The curse level of a mob reached 3. */
    public static void curseLevel(ClientLevel level, LivingEntity living, CurseView view) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || living == mc.player || !hasOwn(view, mc.player.getUUID())) {
            levelsSkippedNotOwn++;
            return;
        }
        long now = level.getGameTime();
        if (now < lastLevel + LEVEL_GAP && now >= lastLevel) {
            levelsThrottled++;
            return;
        }
        lastLevel = now;
        play(level, living.position().add(0.0, living.getBbHeight() * 0.8, 0.0), BlightcallerSounds.CURSE_LEVEL);
        levels++;
    }

    /** Enfeeble was put on the mob. */
    public static void enfeebleSag(ClientLevel level, LivingEntity living) {
        long now = level.getGameTime();
        if (now < lastSag + SAG_GAP && now >= lastSag) {
            return;
        }
        lastSag = now;
        play(level, living.position().add(0.0, living.getBbHeight() * 0.5, 0.0), BlightcallerSounds.ENFEEBLE_SAG);
        sags++;
    }

    /** A mob that wore an own curse died (its death moment). */
    public static void death(ClientLevel level, Vec3 at) {
        long now = level.getGameTime();
        if (now < lastDeath + DEATH_GAP && now >= lastDeath) {
            deathsThrottled++;
            return;
        }
        lastDeath = now;
        play(level, at, BlightcallerSounds.DEATH);
        deaths++;
    }

    /** Whether this player has an entry in any curse of the view. */
    public static boolean hasOwn(@Nullable CurseView view, @Nullable UUID player) {
        if (view == null || player == null) {
            return false;
        }
        for (CurseView.Line line : view.lines()) {
            if (line.of(player) != null) {
                return true;
            }
        }
        return false;
    }

    private static void play(ClientLevel level, Vec3 at, Holder<SoundEvent> sound) {
        level.playLocalSound(at.x, at.y, at.z, sound.value(), SoundSource.PLAYERS, 1.0F, 1.0F, false);
    }
}
