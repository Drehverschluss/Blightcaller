package com.drehverschluss.blightcaller.fx;

import com.drehverschluss.blightcaller.Blightcaller;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Server to client messages of the moments (phase 14B2) that the client cannot read from the synced curse view: which curses Last
 * Rites detonated on which target, and where Pestilence jumped. Visual only; the client draws them in {@code client.fx.Moments}.
 * Both are optional: a client without Blightcaller is never sent them.
 */
public final class MomentPackets {
    /** Last Rites: the Rites curse bits of {@link Rites#masks}. */
    public static final int SOULBURN = 1;
    public static final int SOUL_ROT = 2;
    public static final int PESTILENCE = 4;
    /** Any other curse with damage (curses of other mods in {@code #blightcaller:curses}). */
    public static final int OTHER = 8;

    /**
     * One cast of Last Rites: every target the impact hit (entity ids), the curses detonated there (bits above, 0 = only the base
     * damage) and the main target (the one with the base damage, or the one with the most detonated curses; -1 = none).
     */
    public record Rites(int main, int[] targets, byte[] masks) implements CustomPacketPayload {
        public static final Type<Rites> TYPE = new Type<>(Blightcaller.id("rites"));
        public static final StreamCodec<FriendlyByteBuf, Rites> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.main);
                    buf.writeVarInt(p.targets.length);
                    for (int i = 0; i < p.targets.length; i++) {
                        buf.writeVarInt(p.targets[i]);
                        buf.writeByte(p.masks[i]);
                    }
                },
                buf -> {
                    int main = buf.readVarInt();
                    int n = Math.min(buf.readVarInt(), 256);
                    int[] targets = new int[n];
                    byte[] masks = new byte[n];
                    for (int i = 0; i < n; i++) {
                        targets[i] = buf.readVarInt();
                        masks[i] = buf.readByte();
                    }
                    return new Rites(main, targets, masks);
                });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Pestilence jumped from one carrier to a new one (entity ids): the spore swarm flies between them. */
    public record Swarm(int from, int to) implements CustomPacketPayload {
        public static final Type<Swarm> TYPE = new Type<>(Blightcaller.id("swarm"));
        public static final StreamCodec<FriendlyByteBuf, Swarm> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.from);
                    buf.writeVarInt(p.to);
                },
                buf -> new Swarm(buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static Consumer<Rites> ritesHandler = p -> {};
    private static Consumer<Swarm> swarmHandler = p -> {};

    private MomentPackets() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional()
                .playToClient(Rites.TYPE, Rites.STREAM_CODEC, (p, context) -> context.enqueueWork(() -> ritesHandler.accept(p)))
                .playToClient(Swarm.TYPE, Swarm.STREAM_CODEC, (p, context) -> context.enqueueWork(() -> swarmHandler.accept(p)));
    }

    /** Called once by the client mod class. */
    public static void setClientHandlers(Consumer<Rites> rites, Consumer<Swarm> swarm) {
        ritesHandler = rites;
        swarmHandler = swarm;
    }

    /** Last Rites of one cast to everyone near the caster (the targets lie within the spell's range around them). */
    public static void sendRites(ServerLevel level, Entity caster, Rites rites) {
        PacketDistributor.sendToPlayersNear(level, null, caster.getX(), caster.getY(), caster.getZ(), 64.0, rites);
    }

    /** A Pestilence jump to everyone who sees the new carrier. */
    public static void sendSwarm(Entity from, Entity to) {
        PacketDistributor.sendToPlayersTrackingEntity(to, new Swarm(from.getId(), to.getId()));
    }
}
