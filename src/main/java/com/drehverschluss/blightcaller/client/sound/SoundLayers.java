package com.drehverschluss.blightcaller.client.sound;

import com.drehverschluss.blightcaller.Blightcaller;
import com.drehverschluss.blightcaller.mixin.client.AbstractSoundInstanceAccessor;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Sounds made of several vanilla sounds at once (phase 14C). A sound event can only pick one file per play, so a layered sound is a
 * main event plus layer events, and {@code assets/<namespace>/sound_layers.json} says which layer events belong to which main event:
 * <pre>{"blightcaller:spell.hex_bolt.release": [{"sound": "blightcaller:layer.spell.hex_bolt.release.1", "delay": 0}]}</pre>
 * Whenever the client starts a main event, no matter who played it (a spell file through Spell Engine, the server, a command, a
 * moment on the client), it starts the layers with it: same position, same volume and pitch of the instance (so the volume, pitch and
 * randomness in a spell file act on the whole sound), each layer with its own variants from {@code sounds.json}, optionally a few
 * ticks later. Layers of a looping or moving sound (Spell Engine's casting sound follows the caster and stops when the cast ends)
 * follow it and stop with it. Layer events have no subtitle; the main event's subtitle stands for the whole sound. Nothing goes over
 * the network: one server sound packet still plays the whole layered sound on every client. Resource packs can replace the file.
 */
public final class SoundLayers {
    private static final String FILE = "sound_layers.json";

    private record Layer(ResourceLocation sound, int delay) {}

    private record Pending(SoundInstance sound, int ticks) {}

    private static Map<ResourceLocation, List<Layer>> layers = Map.of();
    private static final List<Pending> PENDING = new ArrayList<>();

    /** Counter for the probe and the report: layer sounds started since the start. */
    public static int started;

    private SoundLayers() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(RegisterClientReloadListenersEvent.class, e -> e.registerReloadListener((ResourceManagerReloadListener) SoundLayers::reload));
        // last, so a sound another mod replaced is what we layer
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlaySoundEvent.class, SoundLayers::onPlaySound);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, SoundLayers::onClientTick);
    }

    /** The layer table, for the probe. */
    public static Map<ResourceLocation, List<ResourceLocation>> table() {
        Map<ResourceLocation, List<ResourceLocation>> out = new HashMap<>();
        layers.forEach((k, v) -> out.put(k, v.stream().map(Layer::sound).toList()));
        return out;
    }

    private static void reload(ResourceManager manager) {
        Map<ResourceLocation, List<Layer>> map = new HashMap<>();
        for (String namespace : manager.getNamespaces()) {
            ResourceLocation file = ResourceLocation.fromNamespaceAndPath(namespace, FILE);
            // lowest pack first, so a higher pack replaces the layers of an event
            for (Resource resource : manager.getResourceStack(file)) {
                try (Reader reader = resource.openAsReader()) {
                    JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                    for (Map.Entry<String, JsonElement> e : json.entrySet()) {
                        if (e.getKey().startsWith("_")) {
                            continue;
                        }
                        ResourceLocation event = ResourceLocation.parse(e.getKey());
                        List<Layer> list = new ArrayList<>();
                        JsonArray array = e.getValue().getAsJsonArray();
                        for (JsonElement el : array) {
                            if (el.isJsonPrimitive()) {
                                list.add(new Layer(ResourceLocation.parse(el.getAsString()), 0));
                            } else {
                                JsonObject o = el.getAsJsonObject();
                                list.add(new Layer(ResourceLocation.parse(GsonHelper.getAsString(o, "sound")),
                                        Math.max(0, Math.min(200, GsonHelper.getAsInt(o, "delay", 0)))));
                            }
                        }
                        map.put(event, List.copyOf(list));
                    }
                } catch (Exception ex) {
                    Blightcaller.LOGGER.warn("Blightcaller: could not read {} from {}: {}", file, resource.sourcePackId(), ex.toString());
                }
            }
        }
        layers = Map.copyOf(map);
        PENDING.clear();
    }

    private static void onPlaySound(PlaySoundEvent event) {
        try {
            SoundInstance parent = event.getSound();
            if (parent == null || layers.isEmpty()) {
                return;
            }
            List<Layer> list = layers.get(parent.getLocation());
            if (list == null) {
                return;
            }
            float volume = 1.0F;
            float pitch = 1.0F;
            if (parent instanceof AbstractSoundInstance) {
                // the raw values of the instance: the parent is not resolved yet, getVolume() would need its sound
                AbstractSoundInstanceAccessor raw = (AbstractSoundInstanceAccessor) parent;
                volume = raw.blightcaller$volume();
                pitch = raw.blightcaller$pitch();
            }
            SoundManager manager = Minecraft.getInstance().getSoundManager();
            for (Layer layer : list) {
                SoundInstance sound = create(parent, layer.sound(), volume, pitch);
                if (layer.delay() > 0) {
                    if (PENDING.size() < 256) {
                        PENDING.add(new Pending(sound, layer.delay()));
                    }
                } else {
                    // nested play is safe here: this event comes first in SoundEngine.play, before the parent touches any map
                    manager.play(sound);
                    started++;
                }
            }
        } catch (Exception e) {
            Blightcaller.LOGGER.error("Blightcaller: playing sound layers failed", e);
        }
    }

    private static SoundInstance create(SoundInstance parent, ResourceLocation layer, float volume, float pitch) {
        if (parent instanceof TickableSoundInstance || parent.isLooping()) {
            return new Following(parent, layer, volume, pitch);
        }
        return new SimpleSoundInstance(layer, parent.getSource(), volume, pitch, SoundInstance.createUnseededRandom(), false, 0,
                parent.getAttenuation(), parent.getX(), parent.getY(), parent.getZ(), parent.isRelative());
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (PENDING.isEmpty() || mc.isPaused()) {
            return;
        }
        if (mc.level == null) {
            PENDING.clear();
            return;
        }
        List<SoundInstance> due = new ArrayList<>();
        for (Iterator<Pending> it = PENDING.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            if (p.ticks() <= 1) {
                due.add(p.sound());
                it.remove();
            }
        }
        PENDING.replaceAll(p -> new Pending(p.sound(), p.ticks() - 1));
        for (SoundInstance sound : due) {
            if (!(sound instanceof Following f) || !f.parentGone()) {
                mc.getSoundManager().play(sound);
                started++;
            }
        }
    }

    /** A layer of a looping or moving sound: follows its position and stops with it. */
    private static final class Following extends AbstractTickableSoundInstance {
        private final SoundInstance parent;
        private int age;

        Following(SoundInstance parent, ResourceLocation layer, float volume, float pitch) {
            super(SoundEvent.createVariableRangeEvent(layer), parent.getSource(), RandomSource.create());
            this.parent = parent;
            this.volume = volume;
            this.pitch = pitch;
            this.looping = parent.isLooping();
            this.attenuation = parent.getAttenuation();
            this.relative = parent.isRelative();
            this.x = parent.getX();
            this.y = parent.getY();
            this.z = parent.getZ();
        }

        boolean parentGone() {
            if (parent instanceof TickableSoundInstance t && t.isStopped()) {
                return true;
            }
            // a looping parent that is no longer playing (stopped by the sound engine); a few ticks of grace while it starts
            return age > 3 && parent.isLooping() && !Minecraft.getInstance().getSoundManager().isActive(parent);
        }

        @Override
        public void tick() {
            age++;
            if (parentGone()) {
                stop();
                return;
            }
            x = parent.getX();
            y = parent.getY();
            z = parent.getZ();
        }
    }
}
