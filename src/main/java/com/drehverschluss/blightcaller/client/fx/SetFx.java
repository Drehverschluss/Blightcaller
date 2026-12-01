package com.drehverschluss.blightcaller.client.fx;

import com.drehverschluss.blightcaller.config.BlightcallerClientConfig;
import com.drehverschluss.blightcaller.curse.CurseView;
import com.drehverschluss.blightcaller.item.BlightcallerItems;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.spell_engine.rpg_series.item.Armor;

/**
 * The quiet effects of the tier 4 robes on the one who wears them (phase 14D, concept 15.7). Both come from the client alone:
 * the worn armour and the synced curse views, nothing over the network.
 * <ul>
 *     <li><b>Blightspore:</b> now and then a few matte spores come loose from the spore clusters on the shoulders and from the
 *     hem of the skirt and sink slowly to the ground, a few a second. Single spores falling from the robe, not the small cloud
 *     around the legs that marks Pestilence on a mob, and in the robe's own pale green.</li>
 *     <li><b>Hexbinder:</b> the brow eye glows brighter while the wearer's own curses lie on enemies nearby, more with every
 *     cursed enemy, fading in and out softly ({@link #eyeGlow}, drawn by {@code client.HexbinderEyeLayer}).</li>
 * </ul>
 * Every piece shows its own part: the robe top the shoulders, the robe bottom the hem, the hat the eye (chosen at the halt of
 * 14D; {@link #FULL_SET_ONLY} would switch to "only with all four pieces"). Never in front of the own eyes in first person;
 * other players and the own third person see it. Each has a client option; the spores follow the particle setting. Chosen at
 * the halt of 14D as well: the same rate of spores in and out of combat, the eye by the number of own cursed enemies.
 */
public final class SetFx {
    /** Pale sickly green of the Blightspore glow (#99D169, the spore balls on the shoulders), opaque RGBA. */
    public static final long ROBE_SPORE = 0x99D169FFL;

    /** Only with the whole set instead of per piece (chosen at the halt of 14D: per piece). */
    private static final boolean FULL_SET_ONLY = false;

    /** Spores per second from the shoulders (both together) and from the hem. */
    private static final float SHOULDER_PER_SECOND = 1.6F;
    private static final float HEM_PER_SECOND = 1.2F;
    /** Extra factor while own curses lie (chosen at the halt of 14D: 0, the same rate always; spores are Pestilence's sign). */
    private static final float CURSED_BOOST = 0.0F;

    /** Players this far from the camera shed no spores (vanilla's particle distance). */
    private static final double RANGE = 32.0;
    /** Cursed enemies within this distance of the wearer count for the eye. */
    private static final double EYE_RANGE = 24.0;
    /** How fast the eye fades in and out, share of the full glow per tick (in about 1 s, out in about 2 s). */
    private static final float EYE_IN = 0.05F;
    private static final float EYE_OUT = 0.025F;

    /** Glow of the eye per player: last tick, this tick, the target. */
    private static final Map<UUID, float[]> EYES = new HashMap<>();
    /** Own cursed enemies per player near him (for the spore boost), counted with the eye. */
    private static final Map<UUID, Integer> CURSED = new HashMap<>();

    private SetFx() {}

    /** One client tick: the eye's glow of every Hexbinder wearer, the spores of every Blightspore wearer. */
    public static void clientTick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused()) {
            if (level == null) {
                EYES.clear();
                CURSED.clear();
            }
            return;
        }
        boolean spores = BlightcallerClientConfig.blightsporeSpores();
        boolean eye = BlightcallerClientConfig.hexbinderEye();
        CURSED.clear();
        for (Player player : level.players()) {
            if (!player.isAlive()) {
                continue;
            }
            if (eye && wears(player, BlightcallerItems.hexbinderRobe, EquipmentSlot.HEAD)) {
                int n = ownCursed(level, player);
                CURSED.put(player.getUUID(), n);
                float[] glow = EYES.computeIfAbsent(player.getUUID(), id -> new float[3]);
                glow[2] = target(n);
            }
            if (spores && !player.isInvisibleTo(mc.player)
                    && player.position().distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) < RANGE * RANGE
                    && !(player == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson())) {
                shed(level, player);
            }
        }
        // fade every eye towards its target; forget the ones that are out
        Iterator<Map.Entry<UUID, float[]>> it = EYES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, float[]> e = it.next();
            float[] g = e.getValue();
            if (!CURSED.containsKey(e.getKey())) {
                g[2] = 0.0F;
            }
            g[0] = g[1];
            g[1] = g[1] < g[2] ? Math.min(g[2], g[1] + EYE_IN) : Math.max(g[2], g[1] - EYE_OUT);
            if (g[0] <= 0.0F && g[1] <= 0.0F && g[2] <= 0.0F) {
                it.remove();
            }
        }
    }

    /**
     * Glow of the eye of a player, 0 (as always, no extra glow) to 1 (many own cursed enemies), between the last two ticks.
     */
    public static float eyeGlow(Entity entity, float partialTick) {
        float[] g = EYES.get(entity.getUUID());
        return g == null ? 0.0F : Mth.lerp(partialTick, g[0], g[1]);
    }

    /**
     * Target glow for n own cursed enemies nearby: none 0, one 0.45, then rising and flattening out (two 0.57, three 0.67, five
     * 0.8, ten 0.94).
     */
    static float target(int n) {
        return n <= 0 ? 0.0F : 1.0F - 0.55F * (float) Math.pow(0.78, n - 1);
    }

    /** Number of living enemies within reach of the player that carry at least one of his curses (synced curse views). */
    private static int ownCursed(ClientLevel level, Player player) {
        UUID id = player.getUUID();
        int n = 0;
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(EYE_RANGE),
                e -> e != player && e.isAlive())) {
            CurseView view = CurseView.of(mob).orElse(null);
            if (view == null) {
                continue;
            }
            for (CurseView.Line line : view.lines()) {
                if (line.of(id) != null) {
                    n++;
                    break;
                }
            }
        }
        return n;
    }

    /** Spores falling from the Blightspore robe of one player (shoulders with the top, hem with the bottom). */
    private static void shed(ClientLevel level, Player player) {
        Armor.Set<?> set = BlightcallerItems.blightsporeRobe;
        boolean top = wears(player, set, EquipmentSlot.CHEST);
        boolean bottom = wears(player, set, EquipmentSlot.LEGS);
        if (!top && !bottom) {
            return;
        }
        Pose pose = player.getPose();
        if (pose != Pose.STANDING && pose != Pose.CROUCHING) {
            return;
        }
        RandomSource random = level.random;
        float boost = 1.0F;
        if (CURSED_BOOST > 0.0F) {
            // counted with the eye when he wears the Hexbinder hat, else here
            Integer n = CURSED.get(player.getUUID());
            if ((n != null ? n : ownCursed(level, player)) > 0) {
                boost += CURSED_BOOST;
            }
        }
        // body yaw: shoulders and hem follow the body, not the head
        float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw);
        double fz = Mth.cos(yaw);
        double sx = -fz;
        double sz = fx;
        double scale = player.getBbHeight() / 1.8;
        if (top && random.nextFloat() < SHOULDER_PER_SECOND * boost / 20.0F) {
            // from the spore clusters on the outer shoulders (model x 7..11, y 22..27 of 24 = neck), just outside the moss
            double side = random.nextBoolean() ? 1.0 : -1.0;
            double out = 0.6 + random.nextFloat() * 0.14;
            double fwd = (random.nextFloat() - 0.5) * 0.36;
            double y = (1.5 + random.nextFloat() * 0.2) * scale;
            spore(level, player.getX() + sx * side * out + fx * fwd, player.getY() + y, player.getZ() + sz * side * out + fz * fwd,
                    sx * side * 0.006, sz * side * 0.006, 46 + random.nextInt(20), 0.013F, 1.0F);
        }
        if (bottom && random.nextFloat() < HEM_PER_SECOND * boost / 20.0F) {
            // anywhere along the hem of the wide skirt (model y 2..4, about 0.43 blocks out)
            double a = random.nextFloat() * Mth.TWO_PI;
            double r = 0.44 + random.nextFloat() * 0.08;
            double y = (0.18 + random.nextFloat() * 0.14) * scale;
            double cx = Math.cos(a);
            double cz = Math.sin(a);
            spore(level, player.getX() + cx * r, player.getY() + y, player.getZ() + cz * r,
                    cx * 0.004, cz * 0.004, 28 + random.nextInt(12), 0.008F, 0.95F);
        }
    }

    private static void spore(ClientLevel level, double x, double y, double z, double vx, double vz, int life, float sink, float scale) {
        BlightParticle p = BlightParticle.spawn(level, BlightParticle.Kind.SPORE, x, y, z, vx, 0.0, vz, ROBE_SPORE, scale, null, null);
        if (p != null) {
            p.shed(life, sink);
        }
    }

    /** Whether the player wears the piece of the set in the slot (with {@link #FULL_SET_ONLY}: and all other pieces). */
    static boolean wears(Player player, Armor.Set<?> set, EquipmentSlot slot) {
        if (set == null) {
            return false;
        }
        if (FULL_SET_ONLY) {
            return is(player, EquipmentSlot.HEAD, set.head) && is(player, EquipmentSlot.CHEST, set.chest)
                    && is(player, EquipmentSlot.LEGS, set.legs) && is(player, EquipmentSlot.FEET, set.feet);
        }
        Item piece = switch (slot) {
            case HEAD -> set.head;
            case CHEST -> set.chest;
            case LEGS -> set.legs;
            default -> set.feet;
        };
        return is(player, slot, piece);
    }

    private static boolean is(Player player, EquipmentSlot slot, Item item) {
        return item != null && player.getItemBySlot(slot).is(item);
    }
}
