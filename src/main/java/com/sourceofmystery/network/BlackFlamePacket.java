package com.sourceofmystery.network;

import com.sourceofmystery.client.BlackDragonCombatEffects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

public record BlackFlamePacket(Vec3 from,Vec3 to,boolean impact) {
    public static void encode(BlackFlamePacket p,FriendlyByteBuf b) {
        for(Vec3 v:new Vec3[]{p.from,p.to}) b.writeDouble(v.x).writeDouble(v.y).writeDouble(v.z);
        b.writeBoolean(p.impact);
    }
    private static Vec3 read(FriendlyByteBuf b) { return new Vec3(b.readDouble(),b.readDouble(),b.readDouble()); }
    public static BlackFlamePacket decode(FriendlyByteBuf b) {return new BlackFlamePacket(read(b),read(b),b.readBoolean());}
    public static void handle(BlackFlamePacket p,Supplier<NetworkEvent.Context> c) {
        c.get().enqueueWork(()->BlackDragonCombatEffects.flame(p)); c.get().setPacketHandled(true);
    }
}
