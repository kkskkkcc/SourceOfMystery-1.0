package com.sourceofmystery.item;

import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.energy.MysteryEnergy;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = SourceOfMystery.MOD_ID)
public final class StarterGuide extends Item {
    private static final String RECEIVED = "received_guide";

    public StarterGuide() {
        super(new Properties().stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) com.sourceofmystery.client.GuideScreen.open();
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        // This compound is saved with the world and copied on death and return from the End.
        var data = MysteryEnergy.getPlayerData(player);
        if (data.getBoolean(RECEIVED)) return;
        ItemStack book = new ItemStack(ModItems.GUIDE_BOOK.get());
        if (!player.getInventory().contains(book) && !player.getEnderChestInventory().hasAnyOf(java.util.Set.of(book.getItem()))) {
            if (!player.addItem(book)) {
                var drop = player.drop(book, false);
                if (drop == null) return;
                drop.setTarget(player.getUUID());
            }
        }
        data.putBoolean(RECEIVED, true);
    }
}
