package com.sourceofmystery.network;

import com.sourceofmystery.client.AltarRitualRenderer;
import com.sourceofmystery.recipe.altar.AltarRecipeTier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Client-only presentation. No item NBT, inventory state or per-frame positions go over the wire. */
public record AltarRitualPacket(ResourceLocation dimension, BlockPos altar, AltarRecipeTier tier,
                                int age, Item result, List<Offering> offerings) {
    public static final int BURST = 116, RELEASE = 128, END = 140, MAX_VISUALS = 12;
    public static boolean usesChaosCore(AltarRecipeTier tier) {
        return tier == AltarRecipeTier.S || tier == AltarRecipeTier.S_PLUS;
    }

    public record Offering(Item item, Vec3 offset) {}

    public static void encode(AltarRitualPacket p, FriendlyByteBuf buf) {
        buf.writeResourceLocation(p.dimension);
        buf.writeBlockPos(p.altar);
        buf.writeEnum(p.tier);
        buf.writeShort(p.age);
        buf.writeId(BuiltInRegistries.ITEM, p.result);
        buf.writeByte(p.offerings.size());
        for (Offering offer : p.offerings) {
            buf.writeId(BuiltInRegistries.ITEM, offer.item);
            buf.writeFloat((float)offer.offset.x).writeFloat((float)offer.offset.y).writeFloat((float)offer.offset.z);
        }
    }

    public static AltarRitualPacket decode(FriendlyByteBuf buf) {
        var dimension = buf.readResourceLocation();
        var altar = buf.readBlockPos();
        var tier = buf.readEnum(AltarRecipeTier.class);
        int age = buf.readShort();
        var result = java.util.Objects.requireNonNull(buf.readById(BuiltInRegistries.ITEM));
        int size = buf.readUnsignedByte();
        if (size > MAX_VISUALS) throw new IllegalArgumentException("Too many altar visuals");
        var items = new ArrayList<Offering>(size);
        for (int i = 0; i < size; i++) {
            var item = java.util.Objects.requireNonNull(buf.readById(BuiltInRegistries.ITEM));
            items.add(new Offering(item, new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat())));
        }
        return new AltarRitualPacket(dimension, altar, tier, age, result, items);
    }

    public static void handle(AltarRitualPacket p, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> AltarRitualRenderer.receive(p));
        context.get().setPacketHandled(true);
    }
}
