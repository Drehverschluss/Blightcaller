package com.drehverschluss.blightcaller.client.fx;

import com.drehverschluss.blightcaller.Blightcaller;
import com.drehverschluss.blightcaller.client.CurseParticles;
import com.drehverschluss.blightcaller.client.display.CurseDisplay;
import com.drehverschluss.blightcaller.curse.CurseEffects;
import com.drehverschluss.blightcaller.curse.CurseView;
import com.drehverschluss.blightcaller.fx.BlightcallerParticles;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Client visuals of the curses and spells that Spell Engine does not draw by itself.
 * <ul>
 *     <li><b>The sign of each curse on the mob</b> ({@link CurseParticles}, phase 14B1.1): every client tick for every entity
 *     with curses in its synced curse view, bosses without the display effect included (until 14B1 Spell Engine spawned the
 *     curse particles, and only bosses came here).</li>
 *     <li>Gravebind chains and the cast wave ({@link GravebindChains}, links from model files: {@link ChainLinks}) and
 *     Drain Soul ({@link DrainSoulBeam}: soul smoke, the torn soul {@link EntityGhost}, soul shreds), one pass after the
 *     translucent blocks.</li>
 *     <li>The particle that starts the cast wave ({@link GraveWaveParticle}) and the dust of crumbling chains.</li>
 *     <li>Blight Burst in flight: a ball of slime with a trail and a splash ({@link BlightBurstFx}, phase 12B.1).</li>
 *     <li>Cast particles at the tip of the weapon ({@link CastFx}, phase 14B1) and the own particle set ({@link BlightParticle}).</li>
 *     <li>The tier 4 robes ({@link SetFx}, phase 14D): spores falling from Blightspore, the glow of the Hexbinder eye.</li>
 * </ul>
 * Every hook catches its own exceptions: a visual must never break the game.
 */
public final class FxClient {
    private static final java.util.Set<String> WARNED = new java.util.HashSet<>();

    private FxClient() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(RegisterParticleProvidersEvent.class, FxClient::onRegisterParticles);
        modBus.addListener(ModelEvent.RegisterAdditional.class, ChainLinks::registerModels);
        modBus.addListener(ModelEvent.BakingCompleted.class, ChainLinks::onBakingCompleted);
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, FxClient::onRender);
        NeoForge.EVENT_BUS.addListener(EntityTickEvent.Post.class, FxClient::onEntityTick);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, FxClient::onClientTick);
    }

    private static void onRegisterParticles(RegisterParticleProvidersEvent event) {
        event.registerSpecial(BlightcallerParticles.GRAVE_WAVE.get(), new GraveWaveParticle.Provider());
        // own particle set (phase 14A)
        event.registerSpriteSet(BlightcallerParticles.ROT_SMOKE.get(), s -> BlightParticle.provider(BlightParticle.Kind.ROT_SMOKE, s));
        event.registerSpriteSet(BlightcallerParticles.ROT_DRIP.get(), s -> BlightParticle.provider(BlightParticle.Kind.ROT_DRIP, s));
        event.registerSpriteSet(BlightcallerParticles.SPORE.get(), s -> BlightParticle.provider(BlightParticle.Kind.SPORE, s));
        event.registerSpriteSet(BlightcallerParticles.HEX_EMBER.get(), s -> BlightParticle.provider(BlightParticle.Kind.HEX_EMBER, s));
        event.registerSpriteSet(BlightcallerParticles.HEX_SKULL.get(), s -> BlightParticle.provider(BlightParticle.Kind.HEX_SKULL, s));
        event.registerSpriteSet(BlightcallerParticles.RUNE.get(), s -> BlightParticle.provider(BlightParticle.Kind.RUNE, s));
        event.registerSpriteSet(BlightcallerParticles.BURNING_SKULL.get(), s -> BlightParticle.provider(BlightParticle.Kind.BURNING_SKULL, s));
        event.registerSpriteSet(BlightcallerParticles.SOUL_SHRED.get(), s -> BlightParticle.provider(BlightParticle.Kind.SOUL_SHRED, s));
        // 14B2: flat rot stain and Blight Burst's ground ring
        event.registerSpriteSet(BlightcallerParticles.ROT_STAIN.get(), s -> BlightParticle.provider(BlightParticle.Kind.ROT_STAIN, s));
        event.registerSpriteSet(BlightcallerParticles.ROT_RING.get(), s -> BlightParticle.provider(BlightParticle.Kind.ROT_RING, s));
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        try {
            CurseParticles.clientTick();
            Moments.clientTick();
            DrainSoulBeam.tick();
            BlightBurstFx.tick();
            // the tier 4 robes (phase 14D): Blightspore's spores, the glow of the Hexbinder eye
            SetFx.clientTick();
        } catch (Exception e) {
            warn(e);
        }
    }

    private static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity living) || !living.level().isClientSide()) {
            return;
        }
        CurseView view = CurseView.of(living).orElse(null);
        try {
            // moments from the curse view (phase 14B2): new curses, curse level 3, death; also while the mob dies
            Moments.entityTick(living, view);
        } catch (Exception e) {
            warn(e);
        }
        if (!living.isAlive() || view == null || view.lines().isEmpty()) {
            return;
        }
        try {
            for (CurseView.Line line : view.lines()) {
                if (line.curse().value() == CurseEffects.GRAVEBIND.value()) {
                    GravebindChains.dust(living, line);
                }
            }
            // the sign of every curse (phase 14B1.1; also on bosses without the display effect)
            CurseParticles.tick(living, view);
        } catch (Exception e) {
            warn(e);
        }
    }

    private static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        HandTip.nextFrame();
        try {
            float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
            Camera camera = event.getCamera();
            Vec3 cam = camera.getPosition();
            PoseStack.Pose base = event.getPoseStack().last();
            MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
            // the curse veil first (translucent, no depth write), then the chains and Drain Soul, the curse icons last
            CurseDisplay.renderLevel(base, cam, event.getFrustum(), buffers, partialTick, false);
            GravebindChains.render(base, cam, event.getFrustum(), buffers, partialTick);
            DrainSoulBeam.render(base, cam, camera, event.getProjectionMatrix(), buffers, partialTick);
            BlightBurstFx.render(base, cam, camera, event.getFrustum(), buffers, partialTick);
            Moments.render(base, cam, buffers, partialTick);
            CastFx.render(camera, event.getProjectionMatrix(), partialTick);
            CurseDisplay.renderLevel(base, cam, event.getFrustum(), buffers, partialTick, true);
        } catch (Exception e) {
            warn(e);
        }
    }

    /** Logs every kind of failure once (where and what), so one failure does not hide another. */
    private static void warn(Exception e) {
        StackTraceElement[] trace = e.getStackTrace();
        String key = e.getClass().getName() + (trace.length > 0 ? "@" + trace[0] : "");
        if (WARNED.size() < 20 && WARNED.add(key)) {
            Blightcaller.LOGGER.error("Blightcaller: curse visuals failed (reported once)", e);
        }
    }
}
