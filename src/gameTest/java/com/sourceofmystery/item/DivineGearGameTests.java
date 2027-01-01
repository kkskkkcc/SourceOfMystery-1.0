package com.sourceofmystery.item;

import com.mojang.authlib.GameProfile;
import com.sourceofmystery.config.MysteryConfig;
import com.sourceofmystery.energy.MysteryEnergy;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder("sourceofmystery")
@PrefixGameTestTemplate(false)
public final class DivineGearGameTests {
    @GameTest(template = "outsider_test")
    public static void guideOncePerPlayer(GameTestHelper h) {
        var player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "GuideTest"));
        var login = new PlayerEvent.PlayerLoggedInEvent(player);
        var book = ModItems.GUIDE_BOOK.get();
        StarterGuide.onLogin(login);
        h.assertTrue(player.getInventory().countItem(book) == 1, "Missing starter guide");
        StarterGuide.onLogin(login);
        h.assertTrue(player.getInventory().countItem(book) == 1, "Duplicate starter guide");
        player.getInventory().clearContent();
        StarterGuide.onLogin(login);
        h.assertTrue(player.getInventory().countItem(book) == 0, "Reissued discarded guide");
        h.succeed();
    }

    @GameTest(template = "outsider_test", timeoutTicks = 90)
    public static void lifeSavingWindow(GameTestHelper h) {
        var player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "RescueTest"));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.DIVINE_BLESSING_CHESTPLATE.get()));
        long cost = MysteryConfig.DIVINE_BLESSING_BLOCK_COST.get();
        h.assertTrue(cost > 0, "This test requires rescue enabled");
        MysteryEnergy.setEnergy(player, cost);
        player.setHealth(5);
        h.assertTrue(ChestplateEffectHandler.absorbDamage(player, 5) == 0, "Lethal hit got through");
        h.assertTrue(MysteryEnergy.getEnergy(player) == 0, "Shield took precedence over rescue");
        MysteryEnergy.setEnergy(player, cost);
        var source = player.damageSources().genericKill();
        h.runAfterDelay(59, () -> {
            player.setHealth(0);
            h.assertTrue(player.getHealth() == 5, "Direct health write before expiry");
            h.assertTrue(MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(player, source)), "Death not canceled");
            h.assertTrue(MysteryEnergy.getEnergy(player) == cost, "Duplicate charge");
        });
        h.runAfterDelay(60, () -> {
            h.assertFalse(ChestplateEffectHandler.isDivineProtected(player), "Window refreshed or lasted too long");
            player.setHealth(0);
            h.assertTrue(MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(player, source)), "No fallback");
            h.assertTrue(player.getHealth() == 1 && MysteryEnergy.getEnergy(player) == 0, "Incorrect fallback");
            h.succeed();
        });
    }

    @GameTest(template = "outsider_test")
    public static void chestSlotAndDrops(GameTestHelper h) {
        var player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "ArmorLockTest"));
        var chest = new ItemStack(ModItems.DIVINE_BLESSING_CHESTPLATE.get());
        player.setItemSlot(EquipmentSlot.CHEST, chest);
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        player.getInventory().clearContent();
        h.assertTrue(chest.split(1).isEmpty() && chest.copyAndClear().isEmpty(), "Locked stack extracted");
        h.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST) == chest && chest.getCount() == 1, "Chest lost");
        DivineArmorSlots.manualChange(chest, () -> player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY));
        h.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST).isEmpty() && !DivineArmorSlots.locked(chest),
                "Manual release failed");
        for (Item item : new Item[]{ModItems.DARK_SOURCE_SWORD.get(), ModItems.ORIGIN_DRAGON_SWORD.get(),
                ModItems.DIVINE_PUNISHMENT_SWORD.get(), ModItems.DARK_SOURCE_CHESTPLATE.get(),
                ModItems.ORIGIN_DRAGON_CHESTPLATE.get(), ModItems.DIVINE_BLESSING_CHESTPLATE.get()}) {
            var drop = new ItemEntity(h.getLevel(), 0, 0, 0, new ItemStack(item));
            drop.hurt(player.damageSources().lava(), 100);
            drop.kill();
            h.assertFalse(drop.isRemoved(), "Destroyed drop " + item);
        }
        h.succeed();
    }
}
