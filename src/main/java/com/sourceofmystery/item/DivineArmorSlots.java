package com.sourceofmystery.item;

import com.sourceofmystery.SourceOfMystery;
import net.minecraft.core.NonNullList;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.Collections;

/** Guards the actual server armor list, including direct writes from commands and effects. */
@Mod.EventBusSubscriber(modid = SourceOfMystery.MOD_ID)
public final class DivineArmorSlots extends NonNullList<ItemStack> {
    public interface WornStack {
        void som$setWorn(boolean worn);
        boolean som$isWorn();
    }

    private static final ThreadLocal<ItemStack> MANUAL = new ThreadLocal<>();

    public DivineArmorSlots(int size, ItemStack empty) {
        super(Arrays.asList(Collections.nCopies(size, empty).toArray(ItemStack[]::new)), empty);
    }

    public static boolean locked(ItemStack stack) {
        return (Object) stack instanceof WornStack worn && worn.som$isWorn() && MANUAL.get() != stack;
    }

    /** Grant access only to the stack clicked, for the duration of that packet. */
    public static void manualChange(ItemStack stack, Runnable change) {
        ItemStack previous = MANUAL.get();
        MANUAL.set(stack);
        try {
            change.run();
        } finally {
            if (previous == null) MANUAL.remove();
            else MANUAL.set(previous);
        }
    }

    @Override
    public ItemStack set(int index, ItemStack next) {
        if (index != EquipmentSlot.CHEST.getIndex()) return super.set(index, next);
        ItemStack old = get(index);
        if (locked(old)) return ItemStack.EMPTY;
        super.set(index, next);
        if ((Object) old instanceof WornStack worn && worn.som$isWorn()) worn.som$setWorn(false);
        if (next.getItem() instanceof DivineBlessingChestplateItem)
            ((WornStack) (Object) next).som$setWorn(true);
        return old;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void preventQuickSwap(PlayerInteractEvent.RightClickItem event) {
        // Reject before vanilla returns a copy of the worn armor to the hand.
        if (event.getEntity().getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof DivineBlessingChestplateItem
                && Mob.getEquipmentSlotForItem(event.getItemStack()) == EquipmentSlot.CHEST) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void keepOnRespawn(PlayerEvent.Clone event) {
        if (!event.isWasDeath() || event.getEntity().level().isClientSide) return;
        ItemStack original = event.getOriginal().getItemBySlot(EquipmentSlot.CHEST);
        if (locked(original) && event.getEntity().getItemBySlot(EquipmentSlot.CHEST).isEmpty())
            event.getEntity().setItemSlot(EquipmentSlot.CHEST, original.copy());
    }
}
