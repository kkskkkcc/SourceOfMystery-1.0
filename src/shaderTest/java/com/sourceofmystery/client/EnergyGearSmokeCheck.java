package com.sourceofmystery.client;

import com.google.gson.*;
import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.cinematic.DivineCinematic;
import com.sourceofmystery.config.MysteryConfig;
import com.sourceofmystery.energy.MysteryEnergy;
import com.sourceofmystery.item.*;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.hoglin.HoglinBase;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.nio.file.Files;

@Mod.EventBusSubscriber(modid = "sourceofmystery", value = Dist.CLIENT)
public final class EnergyGearSmokeCheck {
    private static final JsonObject results = new JsonObject();
    private static volatile Throwable failure;
    private static volatile int stage = -1;
    private static volatile boolean ready, captured;
    private static int age, ticks, held;
    private static String pending;
    private static boolean enabled() { return Boolean.getBoolean("sourceofmystery.energyGearCheck"); }
    private static void check(boolean ok, String test) {
        if (!ok) throw new AssertionError(test);
        results.addProperty(test, true);
    }
    private static Item armor(int i) {
        return switch(i) {
            case 0 -> ModItems.DARK_SOURCE_CHESTPLATE.get();
            case 1 -> ModItems.ORIGIN_DRAGON_CHESTPLATE.get();
            default -> ModItems.DIVINE_BLESSING_CHESTPLATE.get();
        };
    }
    private static void hit(ServerPlayer p, long energy, float hp, float absorption, float amount, float after, long balance, String name) {
        p.invulnerableTime = 0;
        p.setHealth(hp);
        p.setAbsorptionAmount(absorption);
        MysteryEnergy.setEnergyAndMax(p, energy);
        boolean accepted = p.hurt(p.damageSources().generic(), amount);
        if (!accepted) throw new AssertionError("Damage refused " + name + " player age=" + p.tickCount + " invulnerable=" + p.getAbilities().invulnerable);
        check(p.getHealth() == after && MysteryEnergy.getEnergy(p) == balance, name + " hp=" + p.getHealth() + " balance=" + MysteryEnergy.getEnergy(p));
    }
    private static Cow dummy(ServerPlayer p, float hp) {
        Cow cow = EntityType.COW.create(p.level());
        cow.setPos(p.getX(), p.getY(), p.getZ() - 1);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(2000);
        cow.setHealth(hp);
        return cow;
    }
    private static void sword(ServerPlayer p, Item sword, int cost) {
        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(sword));
        ItemStack stack = p.getMainHandItem();
        check(!MysterySwordItem.boostEnabled(stack), sword + " off by default");
        MysteryEnergy.setEnergyAndMax(p, cost);
        Cow off = dummy(p, 10);
        p.attack(off);
        check(off.getHealth() == 5 && MysteryEnergy.getEnergy(p) == cost, sword + " disabled damage");
        p.gameMode.useItem(p,p.level(),stack,InteractionHand.MAIN_HAND);
        check(p.isUsingItem() && MysterySwordItem.boostEnabled(stack), sword + " right click on");
        p.stopUsingItem();
        check(MysterySwordItem.boostEnabled(ItemStack.of(stack.save(new net.minecraft.nbt.CompoundTag())))
                && !MysterySwordItem.boostEnabled(new ItemStack(sword)), sword + " saved per stack");
        MysteryEnergy.setEnergyAndMax(p, 1000);
        var control = dummy(p, 2000);
        control.hurt(p.damageSources().playerAttack(p), 5);
        check(control.getHealth() == 1995 && MysteryEnergy.getEnergy(p) == 1000, sword + " non-sword source");
        MysteryEnergy.setEnergyAndMax(p, 0);
        Cow baseline = dummy(p, 10);
        p.attack(baseline);
        check(baseline.getHealth() == 5, sword + " baseline hp=" + baseline.getHealth());
        MysteryEnergy.setEnergyAndMax(p, 1000);
        var target = dummy(p, 10);
        p.attack(target);
        check(!target.isAlive() && MysteryEnergy.getEnergy(p) == 1000,
                sword + " kill limit hp=" + target.getHealth() + " balance=" + MysteryEnergy.getEnergy(p));
        MysteryEnergy.setEnergyAndMax(p, 1000);
        p.attack(dummy(p, 4));
        check(MysteryEnergy.getEnergy(p) == 1000, sword + " lethal base");
        MysteryEnergy.setEnergyAndMax(p, 3L * cost - 1);
        target = dummy(p, 100);
        p.attack(target);
        check(target.getHealth() == 93 && MysteryEnergy.getEnergy(p) == 3L * cost - 1, sword + " no spend");
        target = dummy(p, 100);
        p.attack(target);
        check(target.getHealth() == 93 && MysteryEnergy.getEnergy(p) == 3L * cost - 1, sword + " repeated");
        MysteryEnergy.setEnergyAndMax(p, cost - 1);
        target = dummy(p, 100);
        p.attack(target);
        check(target.getHealth() == 95 && MysteryEnergy.getEnergy(p) == cost - 1, sword + " insufficient");
        p.gameMode.useItem(p,p.level(),stack,InteractionHand.MAIN_HAND);
        p.stopUsingItem();
        check(!MysterySwordItem.boostEnabled(stack), sword + " right click off");
        if (sword instanceof DivinePunishmentSwordItem) {
            MysteryEnergy.setEnergyAndMax(p, 1000);
            Cow survivor = dummy(p, 100);
            p.attack(survivor);
            check(survivor.getHealth() == 95 && DivineStrikeScheduler.isPending(survivor)
                    && MysteryEnergy.getEnergy(p) == 900, "divine lightning preserved when boost off");
            survivor.discard();
            // Refund is processed on the following server tick, before the first shield screenshot.
        }
    }
    private static final class PunchArrow extends Arrow {
        PunchArrow(Zombie shooter) { super(shooter.level(), shooter); }
        void shootAt(ServerPlayer p) {
            setDeltaMovement(1, 0, 0);
            setKnockback(3);
            onHitEntity(new EntityHitResult(p));
        }
    }
    private static void push(ServerPlayer p, boolean immune) {
        p.setItemSlot(EquipmentSlot.CHEST, immune ? new ItemStack(armor(2)) : ItemStack.EMPTY);
        MysteryEnergy.setEnergyAndMax(p, 0);
        var zombie = new Zombie(p.level());
        zombie.setPos(p.getX() - 1, p.getY(), p.getZ());
        zombie.getAttribute(Attributes.ATTACK_KNOCKBACK).setBaseValue(5);
        Vec3 old = new Vec3(.12, .08, -.17);
        p.setHealth(20);
        p.setDeltaMovement(old); p.invulnerableTime = 0;
        new PunchArrow(zombie).shootAt(p);
        check(p.getDeltaMovement().equals(old) == immune && (p.getHealth() == 20) == immune, "Punch III arrow immune=" + immune);
        p.setDeltaMovement(old); p.invulnerableTime = 0;
        zombie.doHurtTarget(p);
        check(p.getDeltaMovement().equals(old) == immune, "zombie immune=" + immune);
        p.setDeltaMovement(old);
        HoglinBase.throwTarget(zombie, p);
        check(p.getDeltaMovement().equals(old) == immune, "hoglin launch immune=" + immune);
        p.setDeltaMovement(Vec3.ZERO);
    }
    private static void hover(ServerPlayer p) {
        var boss = com.sourceofmystery.entity.ModEntities.DIVINE_HEAVENLY_DAO_BOSS.get().create(p.level());
        Cow target = dummy(p, 100);
        target.setPos(.5, 240, .5);
        target.setOnGround(true);
        boss.setTarget(target);
        boss.setPos(.5, 251, 36.5);
        try {
            var tick = boss.getClass().getDeclaredMethod("tickHover");
            tick.setAccessible(true);
            for (int i=0;i<150;i++) tick.invoke(boss);
            check(Math.abs(boss.getZ()-13.5)<.05 && Math.abs(boss.getY()-241)<.05,
                    "boss approaches low " + boss.position());
            boss.setPos(.5,241,3.5);
            for (int i=0;i<20;i++) tick.invoke(boss);
            check(boss.position().distanceTo(new Vec3(.5,241,3.5))<.001, "boss no retreat");
            target.setPos(.5,260,.5);
            target.setOnGround(false);
            for(int i=0;i<20;i++) tick.invoke(boss);
            check(Math.abs(boss.getY()-241)<.001,"boss ignores launches");
            var level=p.serverLevel();
            var testBlock=new BlockPos(2,242,2);
            level.setBlock(testBlock,Blocks.STONE.defaultBlockState(),2);
            level.setBlock(testBlock.above(),Blocks.BEDROCK.defaultBlockState(),2);
            var destroy=boss.getClass().getDeclaredMethod("destroyCollidingBlocks",net.minecraft.server.level.ServerLevel.class);
            destroy.setAccessible(true);
            destroy.invoke(boss,level);
            check(level.isEmptyBlock(testBlock)&&level.getBlockState(testBlock.above()).is(Blocks.BEDROCK),
                    "boss clears loaded stone and respects bedrock");
            level.removeBlock(testBlock.above(),false);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private static void setup(ServerPlayer p) {
        hover(p);
        var level = p.serverLevel();
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, p.server);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, p.server);
        level.getGameRules().getRule(GameRules.RULE_DOMOBLOOT).set(false, p.server);
        level.setDayTime(6000);
        for (int x=-8; x<=8; x++) for (int z=-8; z<=8; z++)
            level.setBlock(new BlockPos(x,199,z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
        MysteryConfig.DAILY_REFRESH.set(false);
        MysteryConfig.ENERGY_REGEN_FRACTION.set(0d);
        MysteryConfig.ENERGY_PER_KILL.set(0L);
        MysteryEnergy.getPlayerData(p).putBoolean(DivineCinematic.SEEN, true);
        p.getInventory().clearContent();
        p.setGameMode(GameType.SURVIVAL);
        p.server.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        p.setNoGravity(true);
        p.teleportTo(level, .5, 200, .5, 180, -10);
        p.removeAllEffects();
        p.fallDistance = 0;
        p.setOnGround(true);
        p.setSprinting(false);
        p.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(5);
        p.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(40);
        sword(p, ModItems.DARK_SOURCE_SWORD.get(), 100);
        sword(p, ModItems.ORIGIN_DRAGON_SWORD.get(), 10);
        sword(p, ModItems.DIVINE_PUNISHMENT_SWORD.get(), 1);
        p.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        for (int i=0; i<3; i++) {
            int cost = i == 0 ? 100 : 10;
            p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(armor(i)));
            hit(p, cost-1, 20, 0, 3, 17, cost-1, i+" under");
            hit(p, cost, 20, 0, .5f, 20, 0, i+" fractional");
            hit(p, cost*2+1, 20, 0, 5, 17, 1, i+" partial");
            hit(p, 2000, 20, 2, 5, 20, 2000-3*cost, i+" absorption first");
        }
        hit(p, 1500, 5, 0, 5, 5, 500, "divine lethal");
        hit(p, 1500, 5, 1, 5, 5, 1460, "divine nonlethal after absorption");
        hit(p, 50, 5, 0, 5, 5, 0, "divine fallback");
        push(p,true); push(p,false);
        p.setHealth(20); p.hurtTime = 0; p.setArrowCount(0);
        stage = 0;
    }
    @SubscribeEvent public static void server(TickEvent.ServerTickEvent e) {
        if (!enabled() || e.phase != TickEvent.Phase.END || stage < 0 || stage >= 11 || failure != null) return;
        try {
            var p = Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0);
            if (++age == 1 && stage == 9) {
                p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.DARK_SOURCE_SWORD.get()));
                MysteryEnergy.setEnergyAndMax(p, 1000);
            }
            if ((age == 1 || stage == 0 && age == 5) && stage < 9) {
                p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(armor(stage/3)));
                int cost = stage < 3 ? 100 : 10;
                MysteryEnergy.setEnergyAndMax(p, stage % 3 == 0 ? cost - 1 : cost);
            }
            if (age == (stage == 0 ? 65 : 18)) ready = true;
            if (captured) { captured = false; age = 0; stage++; }
        } catch(Throwable t) { failure = t; }
    }
    @SubscribeEvent public static void client(TickEvent.ClientTickEvent e) throws Exception {
        if (!enabled() || e.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.getSingleplayerServer() == null) return;
        if (failure != null) throw new AssertionError("Gear check failed",failure);
        if (++ticks > 1500) throw new AssertionError("Gear timeout");
        if (ticks == 5) {
            mc.options.pauseOnLostFocus = false;
            mc.getSingleplayerServer().execute(() -> {
                var player = mc.getSingleplayerServer().getPlayerList().getPlayers().get(0);
                player.setNoGravity(true);
                player.setDeltaMovement(Vec3.ZERO);
                player.teleportTo(player.serverLevel(), .5, 200, .5, 180, -10);
            });
        }
        if (ticks == 110) {
            mc.setScreen(null); mc.options.pauseOnLostFocus = false; mc.options.hideGui = true;
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0d);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.options.fov().set(54);
            mc.getSingleplayerServer().execute(() -> {
                try { setup(mc.getSingleplayerServer().getPlayerList().getPlayers().get(0)); }
                catch(Throwable t) { failure = t; }
            });
        }
        if (stage >= 0 && stage < 11) mc.player.setXRot(-10);
        if (ready) {
            ready = false;
            check(mc.screen == null && mc.player.isAlive() && mc.player.deathTime == 0, "visible living player " + stage);
            if (stage < 9) {
                check(EnergyShieldLayer.visible(mc.player) == (stage % 3 != 0), "client shield stage " + stage);
                pending = "shield-" + stage + ".png";
            } else {
                mc.options.hideGui = false;
                mc.gui.getChat().clearMessages(true);
                mc.getToasts().clear();
                check(mc.player.getMainHandItem().is(ModItems.DARK_SOURCE_SWORD.get()), "selected dark sword " + stage);
                mc.options.keyUse.setDown(true);
                held = 14;
            }
        }
        if (held > 0 && --held == 0) {
            mc.options.keyUse.setDown(false);
            boolean want = stage == 9;
            check(MysterySwordItem.boostEnabled(mc.player.getMainHandItem()) == want, "held use synchronized " + stage);
            pending = want ? "boost-on.png" : "boost-off.png";
        }
        if (stage == 11) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            stage=12;
            runReach(mc,0);
        } else if (stage==12) {
            if (probeReady && ++probeAge==12) measureReach(mc);
            if (probeReady && probeAge==18) runReach(mc,probe+1);
        } else if (stage==13) {
            int count = 0;
            for (var entry : ModItems.ITEMS.getEntries()) {
                var item = entry.get();
                if (!(item instanceof MysterySwordItem || item instanceof MysteryChestplateItem || item instanceof DimensionBreakerStaffItem)) continue;
                var lines = new java.util.ArrayList<net.minecraft.network.chat.Component>();
                var stack = new ItemStack(item);
                item.appendHoverText(stack, mc.level, lines, TooltipFlag.Default.NORMAL);
                String text = String.join(" / ", lines.stream().map(c -> c.getString()).toList());
                check(!text.isBlank() && !text.contains("tooltip.sourceofmystery.") && !text.contains("%s"), "translated " + item);
                results.addProperty(entry.getId().getPath(), text);
                count++;
            }
            check(net.minecraft.network.chat.Component.translatable("message.sourceofmystery.boost_on").getString().equals("已开启能量增伤"), "enabled message");
            check(net.minecraft.network.chat.Component.translatable("message.sourceofmystery.boost_off").getString().equals("已关闭能量增伤"), "disabled message");
            check(count == 11, "all 11 descriptions");
            results.addProperty("shader",OutsiderShaderCompat.active());
            results.addProperty("volume",mc.options.getSoundSourceVolume(SoundSource.MASTER));
            Files.writeString(mc.gameDirectory.toPath().resolve("energy-gear.json"), new GsonBuilder().setPrettyPrinting().create().toJson(results));
            SourceOfMystery.LOGGER.info("ENERGY_GEAR_OK"); stage = -1; mc.stop();
        }
    }
    private static volatile boolean probeReady;
    private static int probe, probeAge, targetId;
    private static net.minecraft.world.entity.monster.Ravager ravager;
    private static void runReach(Minecraft mc,int step) {
        probeReady=false;
        probeAge=0;
        probe=step;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            try{
                var p=server.getPlayerList().getPlayers().get(0);
                if(ravager!=null) {
                    if(step<=5)check(ravager.getHealth()<100,"server accepted attack "+step);
                    ravager.discard();
                }
                if(step==8){stage=13;return;}
                Item[] weapons={ModItems.MYSTERY_SWORD.get(),ModItems.SPIRIT_SOURCE_SWORD.get(),
                        ModItems.DARK_SOURCE_SWORD.get(),ModItems.ORIGIN_DRAGON_SWORD.get(),
                        ModItems.DIVINE_PUNISHMENT_SWORD.get()};
                p.setItemSlot(EquipmentSlot.MAINHAND,step==7 ? ItemStack.EMPTY : new ItemStack(weapons[step%5]));
                var level=p.serverLevel();
                level.setBlock(new BlockPos(0,201,-4),step==6?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),3);
                ravager=EntityType.RAVAGER.create(level);
                ravager.setNoAi(true);
                ravager.setNoGravity(true);
                ravager.setPos(.5,200,.5-(step==5?10.4:9.75)-ravager.getBbWidth()/2);
                ravager.getAttribute(Attributes.MAX_HEALTH).setBaseValue(2000);
                ravager.setHealth(100);
                level.addFreshEntity(ravager);
                targetId=ravager.getId();
                probeReady=true;
            } catch(Throwable t){failure=t;}
        });
    }
    private static void measureReach(Minecraft mc) {
        var p=mc.player;
        check(p.getEntityReach()==(probe==7?3:10),"reach step "+probe+" distance "+p.getEntityReach());
        check(p.getBlockReach()==4.5,"block reach step "+probe);
        check(mc.level.getEntity(targetId)!=null,"large target loaded "+probe);
        p.setYRot(180);
        p.setXRot(0);
        mc.gameRenderer.pick(1);
        boolean hit=mc.hitResult instanceof EntityHitResult e && e.getEntity().getId()==targetId;
        check(hit==(probe<5),"pick step "+probe+" got "+mc.hitResult);
        if(hit)mc.gameMode.attack(p,mc.level.getEntity(targetId));
    }

    @SubscribeEvent public static void render(TickEvent.RenderTickEvent e) {
        if (!enabled() || e.phase != TickEvent.Phase.END || pending == null) return;
        var mc = Minecraft.getInstance();
        check(org.lwjgl.opengl.GL11.glGetError() == 0, "GL stage " + stage);
        Screenshot.grab(mc.gameDirectory, pending, mc.getMainRenderTarget(), message -> captured = true);
        pending = null;
    }
}
