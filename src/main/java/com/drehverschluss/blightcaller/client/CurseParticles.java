package com.drehverschluss.blightcaller.client;

import com.drehverschluss.blightcaller.client.fx.BlightParticle;
import com.drehverschluss.blightcaller.curse.CurseEffects;
import com.drehverschluss.blightcaller.curse.CurseView;
import com.drehverschluss.blightcaller.fx.BlightParticleType;
import com.drehverschluss.blightcaller.fx.BlightcallerParticles;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.spell_engine.api.spell.fx.ParticleGroup;

/**
 * The sign of each curse on the mob (phase 14B1.1, concept 15.4a): one sign per curse, so the curses on a mob can be told
 * apart by their effect, even three or four at once. The hit of a spell may show more; on the mob only the sign stays.
 * <ul>
 *     <li><b>Soulburn:</b> sculk souls rising calmly out of the middle of the body, up to just below the curse icons. On a
 *     group (Blight Burst puts it on whole packs) each mob shows fewer, at most half as many, so a pack does not turn into a
 *     cloud of souls.</li>
 *     <li><b>Soul Rot:</b> green rot drips falling from the upper body to the ground and green rot smoke hanging at the trunk.</li>
 *     <li><b>Enfeeble:</b> runes standing and flickering in a ring around the head, below the curse icons (the haze stays
 *     only at the hit).</li>
 *     <li><b>Gravebind:</b> its chains ({@code client.fx.GravebindChains}), no particles.</li>
 *     <li><b>Soul Rend:</b> soul shreds tearing loose at the shoulders and fluttering away sideways ({@code soul_shred}).</li>
 *     <li><b>Pestilence:</b> a small cloud of matte spores around the legs, sinking.</li>
 * </ul>
 * Every sign has its own height and movement: rising in the middle, falling and hanging at the trunk, standing around the
 * head, flying off sideways at the shoulders, sinking at the legs (user at the halt of 14B1.1: runes at the head instead of the
 * chest, a little bigger; pale shreds; a group thins the souls out to half at most). Spawned by the client itself for every cursed entity it sees
 * (from the synced curse view, {@link CurseView}; bosses that refuse the display effect included), never sent over the
 * network. Particle setting: Blightcaller's own particles thin themselves out ({@code BlightParticle}), the sculk souls the
 * same way here; vanilla's distance of 32 blocks.
 * <p>
 * Until 14B1 the curse particles were Spell Engine particle spawners on the display effects (several particles per curse,
 * smoke on four curses); since 14B1.1 Spell Engine spawns nothing on the mob.
 */
public final class CurseParticles {
    // colour plan of phase 12B: violet and the greens a little bluer, so that Complementary does not turn the violet pink
    // (next to Arcane) and the greens yellow (like Pestilence)
    /** Sickly green of Soul Rot #5FBF5A, opaque (RGBA; until 12B #7FB24A). */
    public static final long ROT_GREEN = 0x5FBF5AFFL;
    /** Sickly green, half transparent (RGBA): rot smoke of Soul Rot. */
    public static final long ROT_GREEN_SOFT = 0x5FBF5A99L;
    /** Bright plague spores #C4D445 (RGBA, phase 12B). */
    public static final long PLAGUE_SPORE = 0xC4D445FFL;
    /** Soul Rend's pale shreds: a pale cyan, nearly white (beside the cyan sculk souls of Soulburn). */
    public static final long SHRED_PALE = 0xD6F5F2FFL;

    /** Particles are only spawned for entities this close to the camera (vanilla's limit for particles). */
    private static final double RANGE = 32.0;
    /** Soulburn on a group: neighbours within this distance count, each one thins the souls of a mob out. */
    private static final double GROUP_RADIUS = 2.5;
    private static final float GROUP_THINNING = 0.4F;
    /** ... but never below this share of a mob alone (user at the halt of 14B1.1: at most half). */
    private static final float GROUP_MIN_SHARE = 0.5F;
    /** Sculk souls per tick on one mob alone (about 5 a second, each lives about a second). */
    private static final float SOULS_PER_TICK = 1.0F / 4.0F;
    /** Height of the sculk souls' top above the head (the curse icons start about 1 block above the head). */
    private static final float SOUL_TOP = 0.45F;
    /** Sculk souls: vanilla's rising particle keeps 0.96 of its speed per tick, at most 44 ticks; rise = speed * this. */
    private static final float SOUL_RISE_FACTOR = 20.8F;

    /** Positions of the mobs with Soulburn seen last tick and this tick (for the thinning on groups). */
    private static List<Vec3> burnedLast = new ArrayList<>();
    private static List<Vec3> burnedNow = new ArrayList<>();
    private static final int MAX_BURNED = 96;

    private CurseParticles() {}

    /** Start of a client tick: this tick's Soulburn positions become last tick's. */
    public static void clientTick() {
        List<Vec3> swap = burnedLast;
        burnedLast = burnedNow;
        burnedNow = swap;
        burnedNow.clear();
    }

    /** One client tick of a cursed entity: the sign of every curse on it. */
    public static void tick(LivingEntity living, CurseView view) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || living.isInvisibleTo(mc.player)) {
            return;
        }
        // not in front of the own eyes (a cursed player in first person)
        if (living == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        if (living.position().distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) > RANGE * RANGE) {
            return;
        }
        RandomSource random = level.random;
        long t = level.getGameTime() + living.getId();
        for (CurseView.Line line : view.lines()) {
            MobEffect curse = line.curse().value();
            // Deepening Rot (phase 14B2): the sign of a curse with damage grows denser, up to about twice at the full bonus
            float dense = 1.0F + line.deepeningShare();
            if (curse == CurseEffects.SOULBURN.value()) {
                soulburn(level, living, random, dense);
            } else if (curse == CurseEffects.SOUL_ROT.value()) {
                if (due(t, 0, dense, random)) {
                    soulRot(level, living, random);
                }
            } else if (curse == CurseEffects.ENFEEBLE.value()) {
                if (t % 5 == 0) {
                    enfeeble(level, living, random);
                }
            } else if (curse == CurseEffects.SOUL_REND.value()) {
                if (t % 4 == 1) {
                    soulRend(level, living, random);
                }
            } else if (curse == CurseEffects.PESTILENCE.value()) {
                if (due(t, 2, dense, random)) {
                    pestilence(level, living, random);
                }
            }
            // Gravebind: its chains are the sign (client.fx.GravebindChains)
        }
    }

    /**
     * Every fourth tick (at {@code phase}), and with Deepening Rot ({@code dense} above 1) in between with the chance of the rest:
     * twice as often at the full bonus.
     */
    private static boolean due(long t, int phase, float dense, RandomSource random) {
        long k = t % 4;
        return k == phase || dense > 1.0F && k == (phase + 2) % 4 && random.nextFloat() < dense - 1.0F;
    }

    /** Sculk souls rising calmly from the middle of the body (just outside it) to just below the curse icons; fewer on a group. */
    private static void soulburn(ClientLevel level, LivingEntity living, RandomSource random, float dense) {
        Vec3 at = living.position();
        int neighbours = 0;
        for (Vec3 other : burnedLast) {
            double dx = other.x - at.x;
            double dz = other.z - at.z;
            double d = dx * dx + dz * dz;
            if (d > 1.0E-4 && d < GROUP_RADIUS * GROUP_RADIUS && Math.abs(other.y - at.y) < 3.0) {
                neighbours++;
            }
        }
        if (burnedNow.size() < MAX_BURNED) {
            burnedNow.add(at);
        }
        float chance = SOULS_PER_TICK * dense * Math.max(GROUP_MIN_SHARE, 1.0F / (1.0F + GROUP_THINNING * neighbours));
        if (random.nextFloat() >= chance || BlightParticle.skipBySetting(level)) {
            return;
        }
        float h = Math.min(living.getBbHeight(), 8.0F);
        float w = Math.min(living.getBbWidth(), 6.0F);
        // just outside the body (inside, the model hides them until they pass the head)
        double r = w * 0.5 + 0.05 + random.nextFloat() * 0.15;
        double a = random.nextFloat() * Mth.TWO_PI;
        double y = h * (0.45F + random.nextFloat() * 0.15F);
        // fast enough that the longest living soul just reaches the top, the others end on the way
        double vy = Math.max(0.01, (h + SOUL_TOP - y) / SOUL_RISE_FACTOR);
        add(level, ParticleTypes.SCULK_SOUL, at.x + Math.cos(a) * r, at.y + y, at.z + Math.sin(a) * r, 0.0, vy, 0.0);
    }

    /** Rot drips falling from the upper body to the ground, rot smoke hanging at the trunk (no. 47, 48 of the 14A list). */
    private static void soulRot(ClientLevel level, LivingEntity living, RandomSource random) {
        float h = Math.min(living.getBbHeight(), 8.0F);
        float w = Math.min(living.getBbWidth(), 6.0F);
        BlightParticleType drip = BlightcallerParticles.ROT_DRIP.get();
        for (int n = 0; n < 3; n++) {
            Vec3 p = around(living, random, w * 0.5F, h * (0.62F + random.nextFloat() * 0.25F));
            // a landing drip of the sign may leave a flat stain on the ground (phase 14B2, BlightParticle.STAIN_CHANCE)
            BlightParticle.stainNext = true;
            add(level, drip.with(ROT_GREEN, 1.8F, true), p.x, p.y, p.z, 0.0, 0.0, 0.0);
            BlightParticle.stainNext = false;
        }
        Vec3 p = around(living, random, w * 0.45F, h * (0.35F + random.nextFloat() * 0.25F));
        add(level, BlightcallerParticles.ROT_SMOKE.get().with(ROT_GREEN_SOFT, 0.7F, true, ParticleGroup.Motion.DECELERATE),
                p.x, p.y, p.z, 0.0, 0.0, 0.0);
    }

    /**
     * Runes standing and flickering in a ring around the head, below the curse icons (no. 50; the haze no. 49 is gone from the
     * mob). The head is taken as the top 0.4 of the hitbox height (at most half a block).
     */
    private static void enfeeble(ClientLevel level, LivingEntity living, RandomSource random) {
        float h = Math.min(living.getBbHeight(), 8.0F);
        float w = Math.min(living.getBbWidth(), 6.0F);
        float head = Math.min(0.5F, h * 0.25F);
        for (int n = 0; n < 2; n++) {
            Vec3 p = around(living, random, w * 0.5F + 0.25F, h - head * (0.2F + random.nextFloat() * 0.8F));
            add(level, BlightcallerParticles.RUNE.get().with(-1L, 1.7F, true, ParticleGroup.Motion.STATIC), p.x, p.y, p.z, 0.0, 0.0, 0.0);
        }
    }

    /** Soul shreds tearing loose at the shoulders and fluttering off sideways (the shred moves on its own, BlightParticle). */
    private static void soulRend(ClientLevel level, LivingEntity living, RandomSource random) {
        float h = Math.min(living.getBbHeight(), 8.0F);
        float w = Math.min(living.getBbWidth(), 6.0F);
        double a = random.nextFloat() * Mth.TWO_PI;
        double cos = Math.cos(a);
        double sin = Math.sin(a);
        Vec3 at = living.position();
        double y = at.y + h * (0.78F + random.nextFloat() * 0.1F);
        double speed = 0.07 + random.nextFloat() * 0.03;
        add(level, BlightcallerParticles.SOUL_SHRED.get().with(SHRED_PALE, 1.0F, true),
                at.x + cos * w * 0.5, y, at.z + sin * w * 0.5, cos * speed, 0.01, sin * speed);
    }

    /** A small cloud of matte spores around the legs, sinking slowly (no. 55; the olive rot smoke no. 54 is gone). */
    private static void pestilence(ClientLevel level, LivingEntity living, RandomSource random) {
        float h = Math.min(living.getBbHeight(), 8.0F);
        float w = Math.min(living.getBbWidth(), 6.0F);
        BlightParticleType spore = BlightcallerParticles.SPORE.get();
        for (int n = random.nextFloat() < 0.5F ? 2 : 3; n > 0; n--) {
            double a = random.nextFloat() * Mth.TWO_PI;
            double r = w * 0.35 + random.nextFloat() * 0.35;
            Vec3 at = living.position();
            double y = at.y + h * (0.08F + random.nextFloat() * 0.32F);
            add(level, spore.with(PLAGUE_SPORE, 1.15F, null), at.x + Math.cos(a) * r, y, at.z + Math.sin(a) * r,
                    Math.cos(a) * 0.01, -0.004, Math.sin(a) * 0.01);
        }
    }

    /** A point on a ring of radius r around the entity's axis, at height y above its feet. */
    private static Vec3 around(LivingEntity living, RandomSource random, float r, float y) {
        double a = random.nextFloat() * Mth.TWO_PI;
        double rr = r * (0.7 + 0.3 * random.nextFloat());
        return living.position().add(Math.cos(a) * rr, y, Math.sin(a) * rr);
    }

    /**
     * Spawns with force (no vanilla limit): Blightcaller's own particles apply the particle setting themselves, the sculk souls
     * are thinned out before (BlightParticle.skipBySetting).
     */
    private static void add(ClientLevel level, ParticleOptions options, double x, double y, double z, double vx, double vy, double vz) {
        level.addParticle(options, true, x, y, z, vx, vy, vz);
    }
}
