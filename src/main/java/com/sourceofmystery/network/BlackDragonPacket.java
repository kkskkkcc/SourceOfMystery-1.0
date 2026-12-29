package com.sourceofmystery.network;

import com.sourceofmystery.client.BlackDragonDirector;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

/** Server-authored clock. A new observer can join mid-shot without replaying earlier cues. */
public record BlackDragonPacket(long start, int tick, Vec3 landing, float yaw) {
    public static void encode(BlackDragonPacket p, FriendlyByteBuf b) {
        b.writeLong(p.start); b.writeVarInt(p.tick);
        b.writeDouble(p.landing.x).writeDouble(p.landing.y).writeDouble(p.landing.z).writeFloat(p.yaw);
    }
    public static BlackDragonPacket decode(FriendlyByteBuf b) {
        return new BlackDragonPacket(b.readLong(), b.readVarInt(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readFloat());
    }
    public static void handle(BlackDragonPacket p, Supplier<NetworkEvent.Context> c) {
        c.get().enqueueWork(() -> BlackDragonDirector.receive(p));
        c.get().setPacketHandled(true);
    }
}
