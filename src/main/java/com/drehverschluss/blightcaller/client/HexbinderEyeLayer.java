package com.drehverschluss.blightcaller.client;

import com.drehverschluss.blightcaller.Blightcaller;
import com.drehverschluss.blightcaller.client.fx.HandTip;
import com.drehverschluss.blightcaller.client.fx.SetFx;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.EquipmentSlot;
import net.rpg_foundation.armor_api.client.ArmorRenderContext;
import net.rpg_foundation.armor_api.client.ArmorRenderLayer;
import net.rpg_foundation.armor_api.client.GeoModelCache;
import net.rpg_foundation.armor_api.client.compatibility.ShaderCompat;
import net.rpg_foundation.armor_api.client.geo.GeoModel;
import net.rpg_foundation.armor_api.client.geo.GeoParser;
import net.rpg_foundation.armor_api.client.model.GeoArmorModel;
import org.joml.Matrix4f;

/**
 * Render layer of the Hexbinder hat (phase 14D, concept 15.7 and 15.11 point 5): the brow eye glows brighter while the wearer's
 * own curses lie on enemies nearby ({@link SetFx#eyeGlow}). Without own curses it draws nothing and the hat looks as before.
 * <p>
 * Only the eye is drawn again, nothing else of the model: the cubes of the head whose box UV touches the eye mask
 * ({@code textures/armor/hexbinder_robe_eyemask.png}, same size as the robe texture, the eye's texels with the glow mask's
 * alpha). They are found in the geo file of the hat, so a resource pack that moves the eye only has to change the mask.
 * The texture of the layer is the robe texture times the mask, premultiplied (black elsewhere), drawn like vanilla's
 * {@code eyes} render type (the shader of the eyes of spiders and endermen: additive, full bright; shader packs draw it as
 * glowing eyes), its strength in the vertex colour; unlike {@code eyes} without back face culling (the armour model is drawn
 * without, its faces are not all wound for culling) and pulled a little towards the camera like the Armor Model API's glow. A faint round halo in front of the eye in the same render type makes the
 * glow readable from a distance and without a shader pack.
 * <p>
 * Skipped in Iris' shadow pass (no glowing shadow), in the own first person and for anything that is not the hat.
 */
public final class HexbinderEyeLayer implements ArmorRenderLayer {
    private static final ResourceLocation EYE_MASK = Blightcaller.id("textures/armor/hexbinder_robe_eyemask.png");
    private static final ResourceLocation HALO = Blightcaller.id("textures/misc/eye_halo.png");
    /**
     * Tint of the extra eye (red, green, blue): adding the robe's violet #9D4DFF to itself turns it pink (red runs into 255 first),
     * so the addition is bluer; the eye gets lighter violet instead (hue about 264 degrees, the robe's 267). Complementary shifts
     * glowing violet towards red, a reason more to stay blue.
     */
    private static final float EYE_TINT_R = 0.5F;
    private static final float EYE_TINT_G = 1.0F;
    private static final float EYE_TINT_B = 1.0F;
    /** Colour of the halo: a bluer violet than the glow #9D4DFF (see the tint). */
    private static final float HALO_R = 0x7A / 255.0F;
    private static final float HALO_G = 0x52 / 255.0F;
    private static final float HALO_B = 0xFF / 255.0F;

    /** Strength of the extra eye at full glow, without and with a shader pack (the pack's own bloom adds to it). */
    private static final float EYE_GAIN = 1.0F;
    private static final float EYE_GAIN_SHADER = 1.0F;
    /** Halo: half its width in pixels of the model at full glow, and its strength (0 = no halo). */
    private static final float HALO_RADIUS = 4.5F;
    private static final float HALO_STRENGTH = 0.55F;
    /**
     * With a shader pack the eye glows near white by the pack's bloom already, the extra eye adds little (measured 14D: +6 % by day,
     * +15 % at night): there the halo carries the difference, larger and stronger.
     */
    private static final float HALO_RADIUS_SHADER = 6.5F;
    private static final float HALO_STRENGTH_SHADER = 0.9F;

    /** Path of the hat's bone in the baked model (below the head part). */
    private static final String HEAD_BONE = "/armorHead";

    /** Below this glow nothing is drawn. */
    private static final float MIN_GLOW = 0.01F;

    private record Eye(String path, int index) {}

    private static int generation = -1;
    private static ResourceLocation resolvedModel;
    private static List<Eye> eyes = List.of();
    private static Set<String> eyeKeys = Set.of();
    private static ResourceLocation baseTexture;
    private static ResourceLocation eyeTexture;
    private static boolean warned;

    @Override
    public int preferredOrder() {
        // after the glow mask of the Armor Model API
        return ORDER_EMISSIVE + 1;
    }

    @Override
    public void render(ArmorRenderContext context) {
        if (context.slot() != EquipmentSlot.HEAD) {
            return;
        }
        try {
            draw(context);
        } catch (Exception e) {
            if (!warned) {
                warned = true;
                Blightcaller.LOGGER.error("Blightcaller: the Hexbinder eye failed (reported once)", e);
            }
        }
    }

    private static void draw(ArmorRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(false);
        float glow = SetFx.eyeGlow(context.entity(), partialTick);
        if (glow < MIN_GLOW || HandTip.inShadowPass()) {
            return;
        }
        if (context.entity() == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        GeoArmorModel model = context.model();
        if (model.young) {
            return;
        }
        ResourceLocation modelId = context.overrides().model() != null ? context.overrides().model() : context.renderer().config().modelId();
        resolve(modelId, context.texture());
        if (eyes.isEmpty() || eyeTexture == null) {
            return;
        }
        boolean shader = ShaderCompat.isShaderPackInUse();
        float eyeStrength = glow * (shader ? EYE_GAIN_SHADER : EYE_GAIN);
        int eyeColor = FastColor.ARGB32.colorFromFloat(1.0F, eyeStrength * EYE_TINT_R, eyeStrength * EYE_TINT_G, eyeStrength * EYE_TINT_B);
        float haloStrength = glow * (shader ? HALO_STRENGTH_SHADER : HALO_STRENGTH);
        // the eye first, then the halo: a buffer source ends a render type's buffer when the next one is asked for
        VertexConsumer eyeBuffer = context.vertexConsumers().getBuffer(EyeTypes.glow(eyeTexture));
        visitEyes(model, context.matrices(), (p, cube) -> cube.compile(p, eyeBuffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, eyeColor));
        float haloRadius = shader ? HALO_RADIUS_SHADER : HALO_RADIUS;
        if (haloStrength > MIN_GLOW && haloRadius > 0.0F) {
            VertexConsumer haloBuffer = context.vertexConsumers().getBuffer(EyeTypes.glow(HALO));
            visitEyes(model, context.matrices(), (p, cube) -> halo(p, haloBuffer, cube, glow, haloStrength, haloRadius));
        }
    }

    /**
     * Calls the action for every eye cube with its pose. On a copy of the pose (a failure inside must not leave the entity renderer's
     * stack pushed).
     */
    private static void visitEyes(GeoArmorModel model, PoseStack pose, java.util.function.BiConsumer<PoseStack.Pose, ModelPart.Cube> action) {
        PoseStack local = new PoseStack();
        local.last().pose().set(pose.last().pose());
        local.last().normal().set(pose.last().normal());
        model.head.visit(local, (p, path, index, cube) -> {
            // paths below the head part: the Armor Model API hangs armorHead under bipedHead when the file has one
            int at = path.indexOf(HEAD_BONE);
            if (at >= 0 && eyeKeys.contains(path.substring(at + HEAD_BONE.length()) + "#" + index)) {
                action.accept(p, cube);
            }
        });
    }

    /** A round soft glow in front of the eye cube, a little larger with more glow (pixels of the model / 16 = blocks). */
    private static void halo(PoseStack.Pose p, VertexConsumer buffer, ModelPart.Cube cube, float glow, float strength, float radius) {
        float cx = (cube.minX + cube.maxX) / 2.0F / 16.0F;
        float cy = (cube.minY + cube.maxY) / 2.0F / 16.0F;
        float z = cube.minZ / 16.0F;
        float r = radius * (0.75F + 0.25F * glow) / 16.0F;
        int color = FastColor.ARGB32.colorFromFloat(1.0F, HALO_R * strength, HALO_G * strength, HALO_B * strength);
        Matrix4f m = p.pose();
        // one quad (the render type draws both sides)
        quad(buffer, p, m, cx - r, cy - r, cx + r, cy + r, z, color);
    }

    private static void quad(VertexConsumer b, PoseStack.Pose p, Matrix4f m, float x0, float y0, float x1, float y1, float z, int color) {
        float[][] corners = {{x0, y0, 0, 0}, {x0, y1, 0, 1}, {x1, y1, 1, 1}, {x1, y0, 1, 0}};
        for (float[] c : corners) {
            b.addVertex(m, c[0], c[1], z).setColor(color).setUv(c[2], c[3]).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0.0F, 0.0F, -1.0F);
        }
    }

    /** Render type of the eye and its halo (see the class comment). */
    private static final class EyeTypes extends RenderType {
        private static final java.util.function.Function<ResourceLocation, RenderType> GLOW = net.minecraft.Util.memoize(texture -> create(
                "blightcaller_eye_glow", com.mojang.blaze3d.vertex.DefaultVertexFormat.NEW_ENTITY, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
                1536, false, true,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_EYES_SHADER)
                        .setTextureState(new TextureStateShard(texture, false, false))
                        .setTransparencyState(ADDITIVE_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                        .createCompositeState(false)));

        private EyeTypes(String name, com.mojang.blaze3d.vertex.VertexFormat format, com.mojang.blaze3d.vertex.VertexFormat.Mode mode,
                         int size, boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sort, setup, clear);
        }

        static RenderType glow(ResourceLocation texture) {
            return GLOW.apply(texture);
        }
    }

    // ------------------------------------------------------------------------------------------------- the eye in the model

    /** Finds the eye cubes and bakes the eye texture once per model reload (Armor Model API generation) and model/texture. */
    private static void resolve(ResourceLocation modelId, ResourceLocation texture) {
        int now = GeoModelCache.generation();
        if (now == generation && modelId.equals(resolvedModel) && texture.equals(baseTexture)) {
            return;
        }
        generation = now;
        resolvedModel = modelId;
        baseTexture = texture;
        eyes = List.of();
        eyeKeys = Set.of();
        eyeTexture = null;
        ResourceManager resources = mc().getResourceManager();
        NativeImage mask = read(resources, EYE_MASK);
        if (mask == null) {
            return;
        }
        try (mask) {
            GeoModel geo = parse(resources, modelId);
            if (geo == null) {
                return;
            }
            List<Eye> found = new ArrayList<>();
            for (GeoModel.GeoBone bone : geo.bones()) {
                if ("armorHead".equals(bone.name())) {
                    collect(geo, bone, "", mask, found);
                }
            }
            eyes = List.copyOf(found);
            Set<String> keys = new HashSet<>();
            for (Eye e : found) {
                keys.add(e.path() + "#" + e.index());
            }
            eyeKeys = Set.copyOf(keys);
            eyeTexture = bake(resources, texture, mask);
        }
        if (eyes.isEmpty()) {
            Blightcaller.LOGGER.warn("Blightcaller: no cube of {} touches the eye mask {}; the Hexbinder eye does not glow up", modelId, EYE_MASK);
        }
    }

    /**
     * The cubes of a bone (and its child bones) whose texture area holds glowing texels of the mask. Paths (relative to the
     * hat's bone) and indices as in
     * the Armor Model API's baked parts: plain cubes in the bone's part in file order, each rotated cube in its own child part
     * {@code cube_<n>}.
     */
    private static void collect(GeoModel geo, GeoModel.GeoBone bone, String path, NativeImage mask, List<Eye> out) {
        int plain = 0;
        int rotated = 0;
        for (GeoModel.GeoCube cube : bone.cubes()) {
            boolean hit = touches(cube, mask);
            if (cube.rotation() == null) {
                if (hit) {
                    out.add(new Eye(path, plain));
                }
                plain++;
            } else {
                if (hit) {
                    out.add(new Eye(path + "/cube_" + rotated, 0));
                }
                rotated++;
            }
        }
        for (GeoModel.GeoBone child : geo.bones()) {
            if (bone.name().equals(child.parent())) {
                collect(geo, child, path + "/" + child.name(), mask, out);
            }
        }
    }

    /** Whether the box UV of the cube (sizes floored like the Armor Model API) covers a texel of the mask. */
    private static boolean touches(GeoModel.GeoCube cube, NativeImage mask) {
        int u = Math.round(cube.uv()[0]);
        int v = Math.round(cube.uv()[1]);
        int x = (int) Math.floor(cube.size()[0]);
        int y = (int) Math.floor(cube.size()[1]);
        int z = (int) Math.floor(cube.size()[2]);
        // top and bottom, then the four sides
        return any(mask, u + z, v, 2 * x, z) || any(mask, u, v + z, 2 * z + 2 * x, y);
    }

    private static boolean any(NativeImage mask, int u, int v, int w, int h) {
        for (int j = Math.max(0, v); j < Math.min(mask.getHeight(), v + h); j++) {
            for (int i = Math.max(0, u); i < Math.min(mask.getWidth(), u + w); i++) {
                if ((mask.getPixelRGBA(i, j) >>> 24) != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Robe texture times the eye mask, premultiplied (the eyes render type adds the colour and ignores the alpha). */
    private static ResourceLocation bake(ResourceManager resources, ResourceLocation texture, NativeImage mask) {
        NativeImage base = read(resources, texture);
        if (base == null) {
            return null;
        }
        try (base) {
            if (base.getWidth() != mask.getWidth() || base.getHeight() != mask.getHeight()) {
                Blightcaller.LOGGER.warn("Blightcaller: eye mask {} does not match the size of {}", EYE_MASK, texture);
                return null;
            }
            NativeImage out = new NativeImage(base.getWidth(), base.getHeight(), true);
            for (int j = 0; j < base.getHeight(); j++) {
                for (int i = 0; i < base.getWidth(); i++) {
                    int a = mask.getPixelRGBA(i, j) >>> 24;
                    if (a == 0) {
                        out.setPixelRGBA(i, j, 0);
                        continue;
                    }
                    // NativeImage is ABGR
                    int c = base.getPixelRGBA(i, j);
                    int r = (c & 0xFF) * a / 255;
                    int g = ((c >> 8) & 0xFF) * a / 255;
                    int b = ((c >> 16) & 0xFF) * a / 255;
                    out.setPixelRGBA(i, j, 0xFF000000 | (b << 16) | (g << 8) | r);
                }
            }
            ResourceLocation id = Blightcaller.id("armor_eye/" + texture.getNamespace() + "/" + texture.getPath());
            mc().getTextureManager().register(id, new DynamicTexture(out));
            return id;
        }
    }

    private static GeoModel parse(ResourceManager resources, ResourceLocation modelId) {
        Optional<Resource> res = resources.getResource(modelId);
        if (res.isEmpty()) {
            return null;
        }
        try (Reader reader = new InputStreamReader(res.get().open(), StandardCharsets.UTF_8)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            return GeoParser.parse(json, modelId.toString());
        } catch (Exception e) {
            Blightcaller.LOGGER.warn("Blightcaller: could not read {} for the Hexbinder eye", modelId, e);
            return null;
        }
    }

    private static NativeImage read(ResourceManager resources, ResourceLocation id) {
        Optional<Resource> res = resources.getResource(id);
        if (res.isEmpty()) {
            return null;
        }
        try (InputStream in = res.get().open()) {
            return NativeImage.read(in);
        } catch (Exception e) {
            Blightcaller.LOGGER.warn("Blightcaller: could not read {}", id, e);
            return null;
        }
    }

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }
}
