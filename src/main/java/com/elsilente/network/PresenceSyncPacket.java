package com.elsilente.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Sincroniza el nivel de presencia (0-100) del servidor al cliente.
 * Solo viaja el nivel del propio jugador receptor.
 */
public class PresenceSyncPacket {

    private final int level;

    public PresenceSyncPacket(int level) {
        this.level = level;
    }

    public static void encode(PresenceSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.level);
    }

    public static PresenceSyncPacket decode(FriendlyByteBuf buf) {
        return new PresenceSyncPacket(buf.readVarInt());
    }

    public static void handle(PresenceSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        // El puente no menciona clases de cliente: es seguro en servidor dedicado.
        ctx.get().enqueueWork(() -> ClientPacketBridge.presence(msg.level));
        ctx.get().setPacketHandled(true);
    }
}
