package com.drehverschluss.blightcaller.client.fx;

import com.drehverschluss.blightcaller.client.CurseParticles;
import com.drehverschluss.blightcaller.client.display.CurseDisplay;
import com.drehverschluss.blightcaller.client.sound.MomentSounds;
import com.drehverschluss.blightcaller.config.BlightcallerClientConfig;
import com.drehverschluss.blightcaller.curse.CurseEffects;
import com.drehverschluss.blightcaller.curse.CurseView;
import com.drehverschluss.blightcaller.fx.BlightParticleType;
import com.drehverschluss.blightcaller.fx.BlightcallerParticles;
import com.drehverschluss.blightcaller.fx.MomentPackets;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.spell_engine.api.spell.fx.ParticleGroup;
import net.spell_engine.fx.ParticleGroupType;
import org.jetbrains.annotations.Nullable;

/**
 * The moments of the curses (phase 14B2, concept 15.4, 15.4a, 15.5): what happens briefly when a curse is put on, spreads, is
 * detonated, reaches curse level 3 or when a cursed enemy dies. On the mob only the sign of each curse stays ({@link
 * com.drehverschluss.blightcaller.client.CurseParticles}); a moment never shows the sign of another curse (hex embers are no
 * curse's sign and free for general curse moments).
 * <ul>
 *     <li><b>From the synced curse view</b> (so for every player's curses): Enfeeble appears, a flat circle of runes on the ground
 *     lights up and breaks outwards and a faint grey-violet copy of the mob sags into itself ({@link EntityGhost}); the curse level
 *     reaches 3, a ring of hex embers draws together above the curse icons (once, again only after the level fell below 3); a cursed
 *     enemy dies, the signs of the curses it wore come off it while it falls (client option {@code death_rot}, the vanilla cloud
 *     stays). Soul Rot has no moment of its own when put on. A refresh of a curse the mob already has shows nothing. Mobs that come into view
 *     with their curses show nothing either.</li>
 *     <li><b>From the server</b> ({@link MomentPackets}): Last Rites, per target an implosion (the curse icons are drawn into the
 *     mob, a few hex embers fall inwards), then the burst with Spell Engine's violet skulls, embers, soul fire flames and the signs
 *     of exactly the curses detonated there, and a ritual circle of hex embers under the main target; Pestilence, a small swarm of
 *     spores flies from the old carrier to the new one and wraps it for a moment.</li>
 * </ul>
 * Particles follow the particle setting; moments are only drawn for mobs within 32 blocks; in the own first person view nothing
 * of a moment on the own player is drawn. The sounds of the moments (phase 14C) come from {@link MomentSounds}.
 */
public final class Moments {
    // ---- Last Rites per target (user's choice at the halt of 14B2, variant 2): with the ring at the caster (16) and the ritual circle
    // (30) 466 particles per detonation against 10 targets, below the 471 of before 14B1 (decided 27.11.)
    /** Spell Engine's violet skulls per target (14 until 14B2). */
    private static final int RITES_SKULLS = 6;
    /** Signs of the detonated curses per target, shared among them. */
    private static final int RITES_SIGNS = 12;
    /** Hex embers falling in per target (implosion). */
    private static final int RITES_IMPLODE = 6;

    /** Moments only for mobs this close to the camera (like the signs). */
    private static final double RANGE = 32.0;
    /** Last Rites: ticks of the implosion before the burst. */
    public static final int IMPLODE_TICKS = 5;
    /** Pestilence swarm: ticks of the flight and of wrapping the new carrier. */
    private static final int SWARM_FLIGHT = 12;
    private static final int SWARM_WRAP = 10;
    /**
     * Death: client death animation tick of the moment. Early, while the body falls: the rot comes off it before the vanilla cloud
     * (tick 20) covers everything (the first probe at tick 17 showed only the cloud).
     */
    private static final int DEATH_AT = 4;
    /** Death right after Last Rites on the mob: later, after the burst (else it vanishes in it). */
    private static final int DEATH_AFTER_RITES = 12;
    /** Death: curses seen on the mob this many ticks before it began to die still count (Last Rites took them a moment ago). */
    private static final int DEATH_MEMORY = 30;
    /** Death: at most this many particles per tick for all deaths together (10 at once by Last Rites must not become a cloud). */
    private static final int DEATH_BUDGET = 70;
    /** Enfeeble's copy: ticks it sags. */
    private static final int GHOST_TICKS = 20;
    /** Grey violet of Enfeeble's sagging copy. */
    private static final float[] GHOST = {0.62F, 0.56F, 0.78F};

    private static final long VIOLET = 0x6F5BE8FFL;
    private static final long VIOLET_LIGHT = 0x9C8BF5FFL;
    private static final ResourceLocation MAGIC_SKULL = ResourceLocation.fromNamespaceAndPath("spell_engine", "magic_skull");

    /** What the client knew of a cursed mob in the last tick. */
    private static final class State {
        /** Curses in the view last tick. */
        Set<MobEffect> present = new HashSet<>();
        /** Every curse seen and the last tick it was seen. */
        final Map<MobEffect, Long> seen = new HashMap<>();
        long lastTick;
        boolean newcomer;
        long dyingSince = -1;
        boolean deathDone;
        /** Game time of the last Last Rites on the mob (-1 = none). */
        long ritesAt = -1;
        /** Game time this client's player last had an own curse on the mob (-1 = never; phase 14C, death sound). */
        long ownSeen = -1;
    }

    /** {@code bell}: the burst sound plays here (the main target, or the first target in range without one). */
    private record Rite(int entity, int mask, boolean main, boolean bell, long start, Vec3 at, float width, float height) {}

    private record Swarm(int from, int to, Vec3 fromAt, long start, float seed) {}

    private record Ghost(int entity, long start) {}

    /** {@code own}: the mob wore a curse of this client's player shortly before it died (death sound). */
    private record Death(Vec3 at, float width, float height, Set<MobEffect> curses, float yaw, boolean own) {}

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static final List<Rite> RITES = new ArrayList<>();
    private static final List<Swarm> SWARMS = new ArrayList<>();
    private static final List<Ghost> GHOSTS = new ArrayList<>();
    private static final List<Death> DEATHS = new ArrayList<>();

    /** Counters for the probe and the report: moments started since the start. */
    public static int ritesReceived;
    public static int swarmsReceived;
    public static int levelRings;
    public static int deaths;
    public static int runeCircles;

    private Moments() {}

    // ------------------------------------------------------------------------------------------------ curse view

    /** Every client tick for every living entity (alive or dying): new curses, curse level 3, death. */
    public static void entityTick(LivingEntity living, @Nullable CurseView view) {
        int id = living.getId();
        State state = STATES.get(id);
        boolean cursed = view != null && !view.lines().isEmpty();
        if (state == null) {
            if (!cursed) {
                return;
            }
            state = new State();
            // just came into view (or was just created on this client): its curses are not new
            state.newcomer = living.tickCount < 5;
            STATES.put(id, state);
        }
        ClientLevel level = (ClientLevel) living.level();
        long now = level.getGameTime();
        state.lastTick = now;
        if (living.isDeadOrDying()) {
            dying(living, state, now);
            return;
        }
        Set<MobEffect> current = new HashSet<>();
        if (cursed) {
            for (CurseView.Line line : view.lines()) {
                current.add(line.curse().value());
            }
        }
        if (!state.newcomer && inRange(living)) {
            for (MobEffect curse : current) {
                if (!state.present.contains(curse)) {
                    added(level, living, curse, now);
                }
            }
            if (current.size() >= 3 && state.present.size() < 3) {
                levelRing(level, living);
                MomentSounds.curseLevel(level, living, view);
            }
        }
        state.newcomer = false;
        state.present = current;
        for (MobEffect curse : current) {
            state.seen.put(curse, now);
        }
        if (cursed && Minecraft.getInstance().player != null && MomentSounds.hasOwn(view, Minecraft.getInstance().player.getUUID())) {
            state.ownSeen = now;
        }
    }

    /** A curse newly on the mob. */
    private static void added(ClientLevel level, LivingEntity living, MobEffect curse, long now) {
        if (ownFirstPerson(living)) {
            return;
        }
        // Soul Rot: no moment of its own when put on (the tendrils of the concept were built in 14B2 and removed again at the
        // user's wish: they looked like a druid's vines and, as dark veins of rot, still did not please); its hit and its sign stay
        if (curse == CurseEffects.ENFEEBLE.value()) {
            runeCircle(level, living);
            MomentSounds.enfeebleSag(level, living);
            if (GHOSTS.size() < 32) {
                GHOSTS.add(new Ghost(living.getId(), now));
            }
            runeCircles++;
        }
    }

    /** Enfeeble: a flat circle of runes on the ground under the mob; lights up, then breaks outwards. */
    private static void runeCircle(ClientLevel level, LivingEntity living) {
        float w = Math.min(living.getBbWidth(), 6.0F);
        Vec3 at = living.position();
        double r = w * 0.5 + 0.55;
        int n = Math.max(10, Math.round((float) (Mth.TWO_PI * r / 0.42)));
        n = Math.min(n, 18);
        RandomSource random = level.random;
        float spin = random.nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < n; i++) {
            float a = spin + Mth.TWO_PI * i / n;
            double cos = Mth.cos(a);
            double sin = Mth.sin(a);
            BlightParticle p = BlightParticle.spawn(level, BlightParticle.Kind.RUNE, at.x + cos * r, at.y + 0.03 + i * 0.0005, at.z + sin * r,
                    0.0, 0.0, 0.0, -1L, 1.6F, true, ParticleGroup.Motion.STATIC);
            if (p != null) {
                // lying flat, the top of the rune pointing outwards; holds 7 ticks, then breaks outwards
                double speed = 0.11 + random.nextFloat() * 0.03;
                p.flat(a + Mth.HALF_PI).holdThenMove(7, cos * speed, 0.0, sin * speed, 11);
            }
        }
    }

    /**
     * Curse level 3: a ring of hex embers above the curse icons that draws together over them (no skull, no runes; user's choice at the
     * halt of 14B2 over a ring around the head, which mixed with Enfeeble's runes there).
     */
    private static void levelRing(ClientLevel level, LivingEntity living) {
        if (ownFirstPerson(living)) {
            return;
        }
        levelRings++;
        float h = Math.min(living.getBbHeight(), 8.0F);
        float w = Math.min(living.getBbWidth(), 6.0F);
        Vec3 pos = living.position();
        Vec3 tag = living.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, living.getYRot());
        double cy = pos.y + (tag != null ? tag.y : h) + 0.5 + 0.22;
        double r0 = 0.95;
        double r1 = 0.12;
        RandomSource random = level.random;
        BlightParticleType ember = BlightcallerParticles.HEX_EMBER.get();
        int n = 18;
        float spin = random.nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < n; i++) {
            float a = spin + Mth.TWO_PI * i / n;
            double cos = Mth.cos(a);
            double sin = Mth.sin(a);
            // inwards (an ember travels about 4 times its start speed in 5 ticks with its friction) and a little around
            double in = (r0 - r1) / 4.2;
            double vx = -cos * in - sin * 0.025;
            double vz = -sin * in + cos * 0.025;
            add(level, ember.with(i % 3 == 0 ? VIOLET_LIGHT : VIOLET, 0.85F, true), pos.x + cos * r0, cy, pos.z + sin * r0, vx, 0.0, vz);
        }
    }

    /** The mob is dying: remember its curses, then at the right tick of the death animation the death moment. */
    private static void dying(LivingEntity living, State state, long now) {
        if (state.dyingSince < 0) {
            state.dyingSince = now;
        }
        boolean afterRites = state.ritesAt >= 0 && now - state.ritesAt < 30;
        if (state.deathDone || living.deathTime < (afterRites ? DEATH_AFTER_RITES : DEATH_AT)) {
            return;
        }
        state.deathDone = true;
        if (!BlightcallerClientConfig.deathRot() || !inRange(living)) {
            return;
        }
        Set<MobEffect> curses = new HashSet<>();
        for (Map.Entry<MobEffect, Long> e : state.seen.entrySet()) {
            if (e.getValue() >= state.dyingSince - DEATH_MEMORY) {
                curses.add(e.getKey());
            }
        }
        if (curses.isEmpty() || DEATHS.size() >= 64) {
            return;
        }
        // drawn in the client tick, all deaths of this tick together within one budget
        boolean own = state.ownSeen >= 0 && state.ownSeen >= state.dyingSince - DEATH_MEMORY;
        DEATHS.add(new Death(living.position(), Math.min(living.getBbWidth(), 6.0F), Math.min(living.getBbHeight(), 8.0F), curses,
                living.yBodyRot, own));
        deaths++;
    }

    // ------------------------------------------------------------------------------------------------ from the server

    /** Last Rites of one cast (main thread). */
    public static void onRites(MomentPackets.Rites rites) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        ritesReceived++;
        long now = level.getGameTime();
        int implode = RITES_IMPLODE;
        // the burst sound plays once per cast: at the main target, or at the first target in range if the main target is not
        boolean mainInRange = false;
        for (int i = 0; i < rites.targets().length; i++) {
            Entity e = level.getEntity(rites.targets()[i]);
            if (rites.targets()[i] == rites.main() && e instanceof LivingEntity && inRange(e)) {
                mainInRange = true;
            }
        }
        boolean bellPlaced = false;
        for (int i = 0; i < rites.targets().length; i++) {
            Entity e = level.getEntity(rites.targets()[i]);
            if (!(e instanceof LivingEntity living) || !inRange(living) || RITES.size() >= 128) {
                continue;
            }
            boolean main = rites.targets()[i] == rites.main();
            float w = Math.min(living.getBbWidth(), 6.0F);
            float h = Math.min(living.getBbHeight(), 8.0F);
            boolean bell = !bellPlaced && (main || !mainInRange);
            bellPlaced |= bell;
            RITES.add(new Rite(living.getId(), rites.masks()[i] & 0xFF, main, bell, now, living.position(), w, h));
            State state = STATES.get(living.getId());
            if (state != null) {
                state.ritesAt = now;
            }
            CurseDisplay.implode(living.getId(), now);
            implosion(level, living.position(), w, h, implode);
            if (main) {
                ritualCircle(level, living.position(), w);
            }
        }
    }

    /** Pestilence jumped (main thread). */
    public static void onSwarm(MomentPackets.Swarm swarm) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        swarmsReceived++;
        Entity from = level.getEntity(swarm.from());
        Entity to = level.getEntity(swarm.to());
        if (!(to instanceof LivingEntity target) || !inRange(target) || SWARMS.size() >= 48) {
            return;
        }
        Vec3 start = from != null ? middle(from) : middle(target).add(0.0, 1.0, 0.0);
        SWARMS.add(new Swarm(swarm.from(), swarm.to(), start, level.getGameTime(), level.random.nextFloat() * Mth.TWO_PI));
    }

    /** Last Rites: a few hex embers falling into the target from all sides. */
    private static void implosion(ClientLevel level, Vec3 pos, float w, float h, int n) {
        RandomSource random = level.random;
        Vec3 c = pos.add(0.0, h * 0.55, 0.0);
        double r = Math.max(w, h) * 0.5 + 0.8;
        BlightParticleType ember = BlightcallerParticles.HEX_EMBER.get();
        for (int i = 0; i < n; i++) {
            Vec3 d = randomDirection(random);
            Vec3 p = c.add(d.scale(r));
            // about 95 % of the way in 5 ticks with the ember's friction
            Vec3 v = d.scale(-r / 4.0);
            add(level, ember.with(VIOLET, 0.8F, true), p.x, p.y, p.z, v.x, v.y, v.z);
        }
    }

    /** Last Rites: a circle of hex embers on the ground under the main target (instead of Spell Engine's area effect). */
    private static void ritualCircle(ClientLevel level, Vec3 pos, float w) {
        RandomSource random = level.random;
        BlightParticleType ember = BlightcallerParticles.HEX_EMBER.get();
        double r = Math.max(1.6, w * 0.5 + 1.2);
        float spin = random.nextFloat() * Mth.TWO_PI;
        // outer circle 20, inner circle 10, turning slowly against each other
        for (int i = 0; i < 30; i++) {
            boolean outer = i < 20;
            float a = spin + Mth.TWO_PI * (outer ? i / 20.0F : (i - 20 + 0.5F) / 10.0F);
            double rr = outer ? r : r * 0.55;
            double turn = outer ? 0.02 : -0.02;
            double cos = Mth.cos(a);
            double sin = Mth.sin(a);
            add(level, ember.with(outer ? VIOLET : VIOLET_LIGHT, outer ? 1.5F : 1.2F, true, ParticleGroup.Motion.STATIC),
                    pos.x + cos * rr, pos.y + 0.08, pos.z + sin * rr, -sin * turn, 0.0, cos * turn);
        }
    }

    /** Last Rites: the burst on one target after the implosion. */
    private static void burst(ClientLevel level, Rite rite) {
        Entity e = level.getEntity(rite.entity());
        Vec3 pos = e != null ? e.position() : rite.at();
        float w = rite.width();
        float h = rite.height();
        RandomSource random = level.random;
        Vec3 c = pos.add(0.0, h * 0.6, 0.0);
        if (rite.bell()) {
            MomentSounds.ritesBurst(level, c);
        }
        // Spell Engine's violet skulls (back since 14B1.1), as in the spell file until 14B2
        ParticleOptions skull = magicSkull();
        int skulls = RITES_SKULLS;
        for (int i = 0; skull != null && i < skulls; i++) {
            if (BlightParticle.skipBySetting(level)) {
                continue;
            }
            Vec3 v = randomDirection(random).scale(0.15 + random.nextFloat() * 0.25);
            add(level, skull, c.x, c.y, c.z, v.x, v.y, v.z);
        }
        BlightParticleType ember = BlightcallerParticles.HEX_EMBER.get();
        for (int i = 0; i < 8; i++) {
            Vec3 v = randomDirection(random).scale(0.2 + random.nextFloat() * 0.3);
            add(level, ember.with(VIOLET, 0.7F, null, ParticleGroup.Motion.BURST), c.x, c.y, c.z, v.x, v.y, v.z);
        }
        Vec3 f = pos.add(0.0, h * 0.5, 0.0);
        for (int i = 0; i < 10; i++) {
            if (BlightParticle.skipBySetting(level)) {
                continue;
            }
            Vec3 v = randomDirection(random).scale(0.05 + random.nextFloat() * 0.1);
            add(level, ParticleTypes.SOUL_FIRE_FLAME, f.x, f.y, f.z, v.x, v.y, v.z);
        }
        // the signs of the curses detonated here
        List<Integer> kinds = new ArrayList<>();
        for (int bit : new int[]{MomentPackets.SOULBURN, MomentPackets.SOUL_ROT, MomentPackets.PESTILENCE, MomentPackets.OTHER}) {
            if ((rite.mask() & bit) != 0) {
                kinds.add(bit);
            }
        }
        if (kinds.isEmpty()) {
            return;
        }
        int signs = RITES_SIGNS;
        for (int k = 0; k < kinds.size(); k++) {
            int n = signs / kinds.size() + (k < signs % kinds.size() ? 1 : 0);
            sign(level, kinds.get(k), pos, w, h, n, random);
        }
    }

    /** The burst of one curse's sign on a target of Last Rites. */
    private static void sign(ClientLevel level, int kind, Vec3 pos, float w, float h, int n, RandomSource random) {
        if (kind == MomentPackets.SOULBURN) {
            // every sculk soul at once, shooting up out of the target
            for (int i = 0; i < n; i++) {
                if (BlightParticle.skipBySetting(level)) {
                    continue;
                }
                double a = random.nextFloat() * Mth.TWO_PI;
                double r = w * 0.5 * random.nextFloat();
                add(level, ParticleTypes.SCULK_SOUL, pos.x + Math.cos(a) * r, pos.y + h * (0.5 + 0.3 * random.nextFloat()),
                        pos.z + Math.sin(a) * r, Math.cos(a) * 0.02, 0.18 + random.nextFloat() * 0.12, Math.sin(a) * 0.02);
            }
        } else if (kind == MomentPackets.SOUL_ROT) {
            BlightParticleType drip = BlightcallerParticles.ROT_DRIP.get();
            BlightParticleType smoke = BlightcallerParticles.ROT_SMOKE.get();
            Vec3 c = pos.add(0.0, h * 0.6, 0.0);
            for (int i = 0; i < n; i++) {
                Vec3 v = randomDirection(random);
                if (i % 3 == 2) {
                    v = v.scale(0.06 + random.nextFloat() * 0.05);
                    add(level, smoke.with(CurseParticles.ROT_GREEN_SOFT, 1.0F, true, ParticleGroup.Motion.DECELERATE), c.x, c.y, c.z, v.x,
                            Math.abs(v.y), v.z);
                } else {
                    v = v.scale(0.14 + random.nextFloat() * 0.12);
                    add(level, drip.with(CurseParticles.ROT_GREEN, 1.6F, true, ParticleGroup.Motion.BURST), c.x, c.y, c.z, v.x, v.y, v.z);
                }
            }
        } else if (kind == MomentPackets.PESTILENCE) {
            BlightParticleType spore = BlightcallerParticles.SPORE.get();
            Vec3 c = pos.add(0.0, h * 0.35, 0.0);
            for (int i = 0; i < n; i++) {
                Vec3 v = randomDirection(random).scale(0.25 + random.nextFloat() * 0.2);
                add(level, spore.with(CurseParticles.PLAGUE_SPORE, 1.2F, null), c.x, c.y, c.z, v.x, v.y * 0.5, v.z);
            }
        } else {
            BlightParticleType ember = BlightcallerParticles.HEX_EMBER.get();
            Vec3 c = pos.add(0.0, h * 0.6, 0.0);
            for (int i = 0; i < n; i++) {
                Vec3 v = randomDirection(random).scale(0.2 + random.nextFloat() * 0.2);
                add(level, ember.with(VIOLET_LIGHT, 0.8F, true, ParticleGroup.Motion.BURST), c.x, c.y, c.z, v.x, v.y, v.z);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ client tick

    /** Every client tick: bursts after the implosion, swarms, deaths; old states go. */
    public static void clientTick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            STATES.clear();
            RITES.clear();
            SWARMS.clear();
            GHOSTS.clear();
            DEATHS.clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        long now = level.getGameTime();
        for (Iterator<Rite> it = RITES.iterator(); it.hasNext(); ) {
            Rite rite = it.next();
            long age = now - rite.start();
            if (age >= IMPLODE_TICKS) {
                burst(level, rite);
                it.remove();
            } else if (age < 0) {
                it.remove();
            }
        }
        float thin = Math.max(0.35F, 1.0F / (1.0F + 0.15F * Math.max(0, SWARMS.size() - 1)));
        for (Iterator<Swarm> it = SWARMS.iterator(); it.hasNext(); ) {
            if (!swarm(level, it.next(), now, thin)) {
                it.remove();
            }
        }
        if (!DEATHS.isEmpty()) {
            int total = 0;
            for (Death d : DEATHS) {
                total += deathCount(d);
            }
            float share = total <= DEATH_BUDGET ? 1.0F : DEATH_BUDGET / (float) total;
            for (Death d : DEATHS) {
                death(level, d, share);
                if (d.own()) {
                    MomentSounds.death(level, d.at().add(0.0, d.height() * 0.5, 0.0));
                }
            }
            DEATHS.clear();
        }
        GHOSTS.removeIf(g -> now - g.start() > GHOST_TICKS || now < g.start());
        if (now % 20 == 0) {
            STATES.entrySet().removeIf(e -> now - e.getValue().lastTick > 40 || now < e.getValue().lastTick);
        }
    }

    /** One tick of a Pestilence swarm; false when it is over. */
    private static boolean swarm(ClientLevel level, Swarm s, long now, float thin) {
        long age = now - s.start();
        Entity to = level.getEntity(s.to());
        if (age > SWARM_FLIGHT + SWARM_WRAP || age < 0 || to == null) {
            return false;
        }
        RandomSource random = level.random;
        BlightParticleType spore = BlightcallerParticles.SPORE.get();
        Vec3 b = middle(to);
        if (age < SWARM_FLIGHT) {
            Entity from = level.getEntity(s.from());
            Vec3 a = from != null ? middle(from) : s.fromAt();
            double distance = a.distanceTo(b);
            double lift = Math.min(1.2, 0.5 + 0.12 * distance);
            float u = (age + 0.5F) / SWARM_FLIGHT;
            Vec3 head = point(a, b, lift, u);
            Vec3 dir = point(a, b, lift, Math.min(1.0F, u + 0.08F)).subtract(head);
            // a small cluster at the head of the swarm that trails behind it
            // 1.5 times the halt's 3.2 a tick in flight (user at the halt of 14B2); thinned out when several swarms fly (at most to 35 %)
            int n = chances(4.8F * thin, random);
            for (int i = 0; i < n; i++) {
                Vec3 j = randomDirection(random).scale(0.12 + random.nextFloat() * 0.12);
                Vec3 v = dir.scale(1.2).add(randomDirection(random).scale(0.01));
                add(level, spore.with(CurseParticles.PLAGUE_SPORE, 1.1F, null), head.x + j.x, head.y + j.y, head.z + j.z, v.x, v.y, v.z);
            }
            return true;
        }
        // wrapping the new carrier for a moment: spores circling around it
        float w = Math.min(to.getBbWidth(), 6.0F);
        float h = Math.min(to.getBbHeight(), 8.0F);
        int n = chances(2.2F * thin, random);
        for (int i = 0; i < n; i++) {
            double a = s.seed() + age * 0.9 + random.nextFloat() * 1.2;
            double r = w * 0.5 + 0.25 + random.nextFloat() * 0.2;
            double y = to.getY() + h * (0.25 + 0.55 * random.nextFloat());
            double cos = Math.cos(a);
            double sin = Math.sin(a);
            add(level, spore.with(CurseParticles.PLAGUE_SPORE, 1.1F, null), to.getX() + cos * r, y, to.getZ() + sin * r,
                    -sin * 0.08, -0.005, cos * 0.08);
        }
        return true;
    }

    /** Particles a death moment wants (before the budget). */
    private static int deathCount(Death d) {
        int n = 0;
        for (MobEffect curse : d.curses()) {
            n += curse == CurseEffects.GRAVEBIND.value() ? 0 : 4;
        }
        return n;
    }

    /** The death moment of one cursed enemy; {@code share} of its particles (budget of all deaths in this tick). */
    private static void death(ClientLevel level, Death d, float share) {
        RandomSource random = level.random;
        Vec3 pos = d.at();
        float w = d.width();
        float h = d.height();
        // the body is falling over: points over its width and the lower two thirds of its height
        float lie = Math.max(w, h * 0.5F);
        // the signs of the curses it wore come off (user's choice at the halt of 14B2 over rot smoke, spores and sculk souls on every
        // death, concept 15.5)
        for (MobEffect curse : d.curses()) {
            int n = count(4, share, random);
            if (curse == CurseEffects.SOULBURN.value()) {
                // sculk souls rise
                for (int i = 0; i < n; i++) {
                    if (BlightParticle.skipBySetting(level)) {
                        continue;
                    }
                    Vec3 p = onBody(pos, w, lie, random);
                    add(level, ParticleTypes.SCULK_SOUL, p.x, p.y, p.z, 0.0, 0.07 + random.nextFloat() * 0.04, 0.0);
                }
            } else if (curse == CurseEffects.SOUL_ROT.value()) {
                // drips fall off and splash, a puff of rot smoke
                BlightParticleType drip = BlightcallerParticles.ROT_DRIP.get();
                for (int i = 0; i < n; i++) {
                    Vec3 p = onBody(pos, w, lie, random).add(0.0, 0.15, 0.0);
                    if (i == 0) {
                        add(level, BlightcallerParticles.ROT_SMOKE.get().with(CurseParticles.ROT_GREEN_SOFT, 1.1F, true,
                                ParticleGroup.Motion.DECELERATE), p.x, p.y, p.z, 0.0, 0.02, 0.0);
                    } else {
                        Vec3 v = randomDirection(random).scale(0.08);
                        add(level, drip.with(CurseParticles.ROT_GREEN, 1.6F, true, ParticleGroup.Motion.BURST), p.x, p.y, p.z, v.x,
                                Math.abs(v.y), v.z);
                    }
                }
            } else if (curse == CurseEffects.ENFEEBLE.value()) {
                // runes crumble: they sink and drift apart
                for (int i = 0; i < n; i++) {
                    Vec3 p = onBody(pos, w, lie, random).add(0.0, 0.2, 0.0);
                    Vec3 v = randomDirection(random).scale(0.04);
                    add(level, BlightcallerParticles.RUNE.get().with(-1L, 1.4F, true), p.x, p.y, p.z, v.x, -0.03, v.z);
                }
            } else if (curse == CurseEffects.SOUL_REND.value()) {
                // the pale shreds flutter away
                for (int i = 0; i < n; i++) {
                    Vec3 p = onBody(pos, w, lie, random);
                    double a = random.nextFloat() * Mth.TWO_PI;
                    add(level, BlightcallerParticles.SOUL_SHRED.get().with(CurseParticles.SHRED_PALE, 1.0F, true), p.x, p.y + 0.2, p.z,
                            Math.cos(a) * 0.09, 0.02, Math.sin(a) * 0.09);
                }
            } else if (curse == CurseEffects.PESTILENCE.value()) {
                // the spores scatter
                BlightParticleType spore = BlightcallerParticles.SPORE.get();
                for (int i = 0; i < n; i++) {
                    Vec3 p = onBody(pos, w, lie, random);
                    Vec3 v = randomDirection(random).scale(0.2);
                    add(level, spore.with(CurseParticles.PLAGUE_SPORE, 1.15F, null), p.x, p.y, p.z, v.x, Math.abs(v.y) * 0.4, v.z);
                }
            }
            // Gravebind: its chains crumble on their own (GravebindChains), no extra sign
        }
    }

    /** {@code base x share}, the remainder by chance, at least 1. */
    private static int count(int base, float share, RandomSource random) {
        float f = base * share;
        int n = (int) f;
        if (random.nextFloat() < f - n) {
            n++;
        }
        return Math.max(1, n);
    }

    /** {@code f} on average: its whole part and one more with the chance of the rest (may be 0). */
    private static int chances(float f, RandomSource random) {
        int n = (int) f;
        return random.nextFloat() < f - n ? n + 1 : n;
    }

    /** A point on the falling body. */
    private static Vec3 onBody(Vec3 pos, float w, float lie, RandomSource random) {
        double a = random.nextFloat() * Mth.TWO_PI;
        double r = lie * 0.5 * random.nextFloat();
        return pos.add(Math.cos(a) * r, 0.15 + random.nextFloat() * Math.max(0.4, lie * 1.1), Math.sin(a) * r);
    }

    // ------------------------------------------------------------------------------------------------ render

    /** Enfeeble's sagging copies (after the translucent blocks). */
    public static void render(PoseStack.Pose base, Vec3 cam, MultiBufferSource.BufferSource buffers, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        long tick = level.getGameTime();
        for (Ghost g : GHOSTS) {
            if (level.getEntity(g.entity()) instanceof LivingEntity living && !ownFirstPerson(living)) {
                ghost(base, cam, buffers, partialTick, living, (tick - g.start() + partialTick) / GHOST_TICKS);
            }
        }
    }

    /** One copy of the mob sagging into itself: flatter and a little wider, fading (grey violet). */
    private static void ghost(PoseStack.Pose base, Vec3 cam, MultiBufferSource.BufferSource buffers, float partialTick, LivingEntity living,
                              float k) {
        if (k < 0.0F || k > 1.0F || !EntityGhost.supported(living.getType())) {
            return;
        }
        float sag = k * k;
        float sy = 1.0F - 0.82F * sag;
        float sx = 1.0F + 0.25F * sag;
        // starts faint (user at the halt of 14B2: by day the whole mob was covered in bright violet at first, until then 0.5 and glow 0.5)
        float alpha = 0.24F * Mth.clamp(k / 0.1F, 0.0F, 1.0F) * (1.0F - (float) Math.pow(k, 1.6)) * DrainSoulBeam.sizeFade(living);
        if (alpha < 0.01F) {
            return;
        }
        Vec3 at = GravebindChains.lerpPos(living, partialTick).subtract(cam);
        PoseStack pose = new PoseStack();
        pose.last().pose().set(base.pose());
        pose.last().normal().set(base.normal());
        pose.translate(at.x, at.y, at.z);
        pose.scale(sx, sy, sx);
        EntityGhost.render(living, pose, partialTick, buffers, new EntityGhost.Style(GHOST[0], GHOST[1], GHOST[2], alpha, alpha * 0.35F));
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private static boolean inRange(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        return e.position().distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) <= RANGE * RANGE;
    }

    private static boolean ownFirstPerson(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        return e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
    }

    private static Vec3 middle(Entity e) {
        return e.position().add(0.0, Math.min(e.getBbHeight(), 8.0F) * 0.6, 0.0);
    }

    /** A point on the arc from a to b with this lift at its top, u from 0 to 1. */
    private static Vec3 point(Vec3 a, Vec3 b, double lift, float u) {
        return a.lerp(b, u).add(0.0, lift * 4.0 * u * (1.0F - u), 0.0);
    }

    private static Vec3 randomDirection(RandomSource random) {
        double y = random.nextDouble() * 2.0 - 1.0;
        double a = random.nextDouble() * Mth.TWO_PI;
        double r = Math.sqrt(1.0 - y * y);
        return new Vec3(Math.cos(a) * r, y, Math.sin(a) * r);
    }

    @Nullable
    private static ParticleOptions magicSkull() {
        if (!(BuiltInRegistries.PARTICLE_TYPE.get(MAGIC_SKULL) instanceof ParticleGroupType type)) {
            return null;
        }
        ParticleGroup.Appearance look = new ParticleGroup.Appearance();
        look.color = VIOLET;
        look.scale = 1.0F;
        look.glow = true;
        look.motion = ParticleGroup.Motion.BURST;
        return type.spawnable(look, null);
    }

    /**
     * Spawns with force: Blightcaller's own particles apply the particle setting themselves, vanilla and Spell Engine particles are
     * thinned out before ({@link BlightParticle#skipBySetting}).
     */
    private static void add(ClientLevel level, ParticleOptions options, double x, double y, double z, double vx, double vy, double vz) {
        level.addParticle(options, true, x, y, z, vx, vy, vz);
    }
}
