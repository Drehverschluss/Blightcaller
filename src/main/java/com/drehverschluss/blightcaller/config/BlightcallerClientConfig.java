package com.drehverschluss.blightcaller.config;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

/**
 * Client config of Blightcaller ({@code config/blightcaller-client.toml}), editable in game in the mod list (NeoForge
 * configuration screen). Only changes what this player sees and hears; the curses work the same either way.
 * <p>
 * Plain {@link ModConfigSpec} without client classes: the damage hook that reads it sits in common code
 * ({@code mixin.LivingEntityMixin}) and only runs on the client.
 */
public final class BlightcallerClientConfig {
    public static final ModConfigSpec SPEC;
    /** Default size of the curse icons above the head, percent of the size before phase I. */
    public static final int DEFAULT_ICON_SIZE = 70;

    public static final ModConfigSpec.BooleanValue CURSE_TICK_FLASH;
    public static final ModConfigSpec.BooleanValue CURSE_TICK_SOUND;
    public static final ModConfigSpec.BooleanValue DRAIN_SOUL_TORN_SOUL;
    public static final ModConfigSpec.BooleanValue CAST_WEAPON_PARTICLES;
    public static final ModConfigSpec.BooleanValue DEATH_ROT;
    public static final ModConfigSpec.BooleanValue BLIGHTSPORE_SPORES;
    public static final ModConfigSpec.BooleanValue HEXBINDER_EYE;
    public static final ModConfigSpec.BooleanValue CURSE_VEIL;
    public static final ModConfigSpec.EnumValue<IconMode> CURSE_ICONS;
    public static final ModConfigSpec.IntValue CURSE_ICON_RANGE;
    public static final ModConfigSpec.IntValue CURSE_ICON_SIZE;
    public static final ModConfigSpec.EnumValue<IconStyle> CURSE_ICON_STYLE;
    public static final ModConfigSpec.BooleanValue CURSE_ICON_SECONDS;
    public static final ModConfigSpec.EnumValue<Priority> CURSE_PRIORITY;
    public static final ModConfigSpec.EnumValue<HudRow> CURSE_HUD_ROW;

    /**
     * Who shows the single curses when Jade is installed (phase I.1, wish of 21.11.). Without Jade there is nothing to choose:
     * the icons always stand.
     */
    public enum Priority implements TranslatableEnum {
        /** With Health Bars (coupling found) like ICONS, since the row at its box already shows the curses with seconds;
         *  without Health Bars like JADE. */
        AUTO,
        /** The icons above the head always stand, also at the mob in Jade's crosshair; Jade only shows the curse level. */
        ICONS,
        /** Jade shows every curse; the mob in Jade's crosshair within reach gets no icons (they would sit under Jade's tooltip). */
        JADE;

        @Override
        public Component getTranslatedName() {
            return Component.translatable("blightcaller.configuration.curse_priority." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** Whether Health Bars was coupled at client setup (set by the curse display; read for {@link Priority#AUTO}). */
    private static volatile boolean healthBarsCoupled;

    /** Which mobs show the curse icons above their head. */
    public enum IconMode implements TranslatableEnum {
        /** No icons above the head. */
        OFF,
        /** Only the mob you look at. */
        LOOKED_AT,
        /** The mob you look at and every mob with one of your own curses in range. */
        OWN_TARGETS;

        @Override
        public Component getTranslatedName() {
            return Component.translatable("blightcaller.configuration.curse_icons." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** How the curse icons above the head look. */
    public enum IconStyle implements TranslatableEnum {
        /** A small symbol with a ring that runs down with the remaining time. */
        SIMPLE,
        /** The curse icon as a tile that turns grey from the top as the curse runs out, with the remaining seconds. */
        DETAILED;

        @Override
        public Component getTranslatedName() {
            return Component.translatable("blightcaller.configuration.curse_icon_style." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** Where the row of curses goes at the mob box of Health Bars. */
    public enum HudRow implements TranslatableEnum {
        /** In the box: under the health line for a box at the top of the screen, else above the mob's name. */
        AUTO,
        /** In the box, right above the mob's name, in line with it. */
        NAME,
        /** In the box, right under the health line, in line with the name. */
        TEXT,
        /** Outside, above the whole box. */
        ABOVE,
        /** Outside, below the whole box. */
        BELOW,
        OFF;

        @Override
        public Component getTranslatedName() {
            return Component.translatable("blightcaller.configuration.curse_hud_row." + name().toLowerCase(Locale.ROOT));
        }
    }

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Feedback of curse ticks (the damage curses deal every second). Real hits always flash and sound.")
                .translation("blightcaller.configuration.curse_ticks")
                .push("curse_ticks");
        CURSE_TICK_FLASH = builder
                .comment("A cursed mob flashes red on every curse tick.")
                .translation("blightcaller.configuration.curse_tick_flash")
                .define("flash", true);
        CURSE_TICK_SOUND = builder
                .comment("A cursed mob plays its hurt sound on every curse tick.")
                .translation("blightcaller.configuration.curse_tick_sound")
                .define("hurt_sound", true);
        builder.pop();

        builder.comment("How you see curses on mobs, also without Jade.")
                .translation("blightcaller.configuration.curse_display")
                .push("curse_display");
        CURSE_VEIL = builder
                .comment("A faint violet veil over cursed mobs, stronger with every curse level (1 to 3, pulsing at 3).",
                        "Off by default: the number of different curse icons above the head shows the curse level as well.")
                .translation("blightcaller.configuration.curse_veil")
                .define("veil", false);
        CURSE_ICONS = builder
                .comment("Small curse icons above the head that show their remaining time (see icon_style).",
                        "OFF: none. LOOKED_AT: only the mob you look at. OWN_TARGETS: also every mob with one of your own curses in range.")
                .translation("blightcaller.configuration.curse_icons")
                .defineEnum("icons", IconMode.OWN_TARGETS);
        CURSE_ICON_RANGE = builder
                .comment("Range in blocks for the curse icons (the mob you look at and your own targets).")
                .translation("blightcaller.configuration.curse_icon_range")
                .defineInRange("icon_range", 16, 4, 64);
        CURSE_ICON_SIZE = builder
                .comment("Size of the curse icons above the head in percent (100 = the largest size).")
                .translation("blightcaller.configuration.curse_icon_size")
                .defineInRange("icon_size", DEFAULT_ICON_SIZE, 40, 100);
        CURSE_ICON_STYLE = builder
                .comment("DETAILED: the curse icon as a tile that turns grey from the top as the curse runs out, with the remaining seconds.",
                        "SIMPLE: a small symbol with a ring that runs down with the remaining time.")
                .translation("blightcaller.configuration.curse_icon_style")
                .defineEnum("icon_style", IconStyle.DETAILED);
        CURSE_ICON_SECONDS = builder
                .comment("Remaining seconds in the corner of the curse tiles above the head (style DETAILED; hidden while a tile is too small on the screen).")
                .translation("blightcaller.configuration.curse_icon_seconds")
                .define("icon_seconds", true);
        // replaces icons_with_jade (phase I.1): no icons at all with Jade is icons = OFF; an old entry is dropped by NeoForge
        CURSE_PRIORITY = builder
                .comment("Only with Jade: who shows the single curses.",
                        "ICONS: the icons above the head always stand, Jade only shows the curse level.",
                        "JADE: Jade shows every curse, the mob in Jade's crosshair gets no icons.",
                        "AUTO: ICONS with Health Bars (its box row shows the curses with seconds), JADE without.")
                .translation("blightcaller.configuration.curse_priority")
                .defineEnum("priority", Priority.AUTO);
        CURSE_HUD_ROW = builder
                .comment("Row of curses with seconds at the mob box of Health Bars (only with Health Bars).",
                        "NAME: right above the mob's name. TEXT: right under the health line. ABOVE / BELOW: outside the whole box.",
                        "AUTO: TEXT for a box at the top of the screen, else NAME.")
                .translation("blightcaller.configuration.curse_hud_row")
                .defineEnum("hud_row", HudRow.AUTO);
        builder.pop();

        builder.comment("Look of Drain Soul.")
                .translation("blightcaller.configuration.drain_soul")
                .push("drain_soul");
        DRAIN_SOUL_TORN_SOUL = builder
                .comment("A see-through copy of the target is torn out of its body at every pulse and drawn to you.")
                .translation("blightcaller.configuration.drain_soul_torn_soul")
                .define("torn_soul", true);
        builder.pop();

        builder.comment("Look of casting.")
                .translation("blightcaller.configuration.casting")
                .push("casting");
        CAST_WEAPON_PARTICLES = builder
                .comment("Small particles at the tip of the wand or grimoire while a Blightcaller spell is cast (yours and other players').",
                        "Off: no cast particles.")
                .translation("blightcaller.configuration.cast_weapon_particles")
                .define("weapon_particles", true);
        builder.pop();

        builder.comment("Short moments of the curses (phase 14B2).")
                .translation("blightcaller.configuration.moments")
                .push("moments");
        DEATH_ROT = builder
                .comment("A cursed enemy that dies sheds the signs of its curses besides the usual cloud of death, with a very quiet sound if it wore one of your curses.",
                        "Off: only the usual cloud, no sound.")
                .translation("blightcaller.configuration.death_rot")
                .define("death_rot", true);
        builder.pop();

        builder.comment("Quiet effects of the tier 4 robes on the one who wears them (phase 14D). Never in your own first person view.")
                .translation("blightcaller.configuration.robes")
                .push("robes");
        BLIGHTSPORE_SPORES = builder
                .comment("The Blightspore Robe sheds a few matte spores from the shoulders and the hem (yours in third person and other players').",
                        "Off: no spores.")
                .translation("blightcaller.configuration.blightspore_spores")
                .define("blightspore_spores", true);
        HEXBINDER_EYE = builder
                .comment("The brow eye of the Hexbinder Robe glows brighter while the wearer's curses lie on enemies nearby, more with every cursed enemy.",
                        "Off: the eye always glows as without curses.")
                .translation("blightcaller.configuration.hexbinder_eye")
                .define("hexbinder_eye", true);
        builder.pop();
        SPEC = builder.build();
    }

    private BlightcallerClientConfig() {}

    /** Red flash on curse ticks (default on, also while the config is not loaded). */
    public static boolean curseTickFlash() {
        return !SPEC.isLoaded() || CURSE_TICK_FLASH.get();
    }

    /** Hurt sound on curse ticks (default on, also while the config is not loaded). */
    public static boolean curseTickSound() {
        return !SPEC.isLoaded() || CURSE_TICK_SOUND.get();
    }

    /** The torn soul of Drain Soul (default on). */
    public static boolean drainSoulTornSoul() {
        return !SPEC.isLoaded() || DRAIN_SOUL_TORN_SOUL.get();
    }

    /** Cast particles at the tip of the weapon (default on, phase 14B1). */
    public static boolean castWeaponParticles() {
        return !SPEC.isLoaded() || CAST_WEAPON_PARTICLES.get();
    }

    /** Signs of the curses and the death sound when a cursed enemy dies (default on, phase 14B2). */
    public static boolean deathRot() {
        return !SPEC.isLoaded() || DEATH_ROT.get();
    }

    /** Spores falling from the Blightspore Robe (default on, phase 14D). */
    public static boolean blightsporeSpores() {
        return !SPEC.isLoaded() || BLIGHTSPORE_SPORES.get();
    }

    /** The Hexbinder eye glowing up with own curses (default on, phase 14D). */
    public static boolean hexbinderEye() {
        return !SPEC.isLoaded() || HEXBINDER_EYE.get();
    }

    /** The veil over cursed mobs (default off since phase I.1). */
    public static boolean curseVeil() {
        return SPEC.isLoaded() && CURSE_VEIL.get();
    }

    public static IconMode curseIcons() {
        return SPEC.isLoaded() ? CURSE_ICONS.get() : IconMode.OWN_TARGETS;
    }

    public static int curseIconRange() {
        return SPEC.isLoaded() ? CURSE_ICON_RANGE.get() : 16;
    }

    /** Size factor of the curse icons above the head (1 = the size before phase I). */
    public static float curseIconScale() {
        return (SPEC.isLoaded() ? CURSE_ICON_SIZE.get() : DEFAULT_ICON_SIZE) / 100.0F;
    }

    public static IconStyle curseIconStyle() {
        return SPEC.isLoaded() ? CURSE_ICON_STYLE.get() : IconStyle.DETAILED;
    }

    /** Remaining seconds in the corner of the curse tiles (default on). */
    public static boolean curseIconSeconds() {
        return !SPEC.isLoaded() || CURSE_ICON_SECONDS.get();
    }

    public static Priority cursePriority() {
        return SPEC.isLoaded() ? CURSE_PRIORITY.get() : Priority.AUTO;
    }

    public static void setHealthBarsCoupled(boolean coupled) {
        healthBarsCoupled = coupled;
    }

    /**
     * Whether Jade shows every single curse (and the mob in Jade's crosshair therefore gets no icons), or only the curse level
     * line. Read every frame, so a change of the option works at once. Only meaningful while Jade is installed.
     */
    public static boolean jadeShowsAllCurses() {
        return switch (cursePriority()) {
            case ICONS -> false;
            case JADE -> true;
            case AUTO -> !healthBarsCoupled;
        };
    }

    public static HudRow curseHudRow() {
        return SPEC.isLoaded() ? CURSE_HUD_ROW.get() : HudRow.AUTO;
    }
}
