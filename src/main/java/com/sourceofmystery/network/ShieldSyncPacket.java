package com.sourceofmystery.network;

import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.client.EnergyShieldLayer;
import com.sourceofmystery.energy.MysteryEnergy;
import com.sourceofmystery.item.ChestplateEffectHandler;
import com.sourceofmystery.item.EnergyCombat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/** Observers only need the on/off transition. The owner already receives exact energy updates. */
@Mod.EventBusSubscriber(modid = SourceOfMystery.MOD_ID)
public record ShieldSyncPacket(int entityId, boolean active) {
    private static final Map<ServerPlayer, Boolean> LAST = new WeakHashMap<>();

    private static boolean active(ServerPlayer player) {
        int cost = EnergyCombat.shieldCost(ChestplateEffectHandler.getChestplateMaterial(player));
        return cost > 0 && MysteryEnergy.getEnergy(player) >= cost;
    }

    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer wearer) {
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                    new ShieldSyncPacket(wearer.getId(), active(wearer)));
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer wearer)) return;
        boolean current = active(wearer);
        if (LAST.put(wearer, current) != Boolean.valueOf(current)) {
            ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> wearer),
                    new ShieldSyncPacket(wearer.getId(), current));
        }
    }

    public static void encode(ShieldSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.entityId);
        buf.writeBoolean(msg.active);
    }

    public static ShieldSyncPacket decode(FriendlyByteBuf buf) {
        return new ShieldSyncPacket(buf.readVarInt(), buf.readBoolean());
    }

    public static void handle(ShieldSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> EnergyShieldLayer.update(msg.entityId, msg.active));
        ctx.get().setPacketHandled(true);
    }
}
