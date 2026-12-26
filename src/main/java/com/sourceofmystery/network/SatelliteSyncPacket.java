package com.sourceofmystery.network;

import com.sourceofmystery.client.ClientSatelliteCache;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;
import java.util.UUID;
import java.util.function.Supplier;

/** One position per active outer light. Idle positions are reconstructed locally. */
public record SatelliteSyncPacket(int busyMask,UUID wearer,Vec3[] flight) {
    public SatelliteSyncPacket(int mask){this(mask,null,null);}
    public static void encode(SatelliteSyncPacket msg,FriendlyByteBuf buf){
        buf.writeVarInt(msg.busyMask);
        if(msg.wearer==null)return;
        buf.writeUUID(msg.wearer);
        for(int i=0;i<5;i++)if((msg.busyMask&(1<<i))!=0){
            Vec3 p=msg.flight[i];
            buf.writeDouble(p.x);buf.writeDouble(p.y);buf.writeDouble(p.z);
        }
    }
    public static SatelliteSyncPacket decode(FriendlyByteBuf buf){
        int mask=buf.readVarInt()&31;
        if(!buf.isReadable())return new SatelliteSyncPacket(mask);
        UUID wearer=buf.readUUID();
        Vec3[] points=new Vec3[5];
        for(int i=0;i<5;i++)if((mask&(1<<i))!=0)
            points[i]=new Vec3(buf.readDouble(),buf.readDouble(),buf.readDouble());
        return new SatelliteSyncPacket(mask,wearer,points);
    }
    public static void handle(SatelliteSyncPacket msg,Supplier<NetworkEvent.Context> ctx){
        ctx.get().enqueueWork(()->{
            if(msg.wearer==null)ClientSatelliteCache.busyMask=msg.busyMask;
            else com.sourceofmystery.client.DivineSatelliteRenderer.receive(msg);
        });
        ctx.get().setPacketHandled(true);
    }
}
