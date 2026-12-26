package com.sourceofmystery.client;

import com.google.gson.*;
import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.cinematic.DivineCinematic;
import com.sourceofmystery.config.MysteryConfig;
import com.sourceofmystery.energy.MysteryEnergy;
import com.sourceofmystery.item.ModItems;
import com.sourceofmystery.hud.EquipmentHealthOverlay;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.fml.common.Mod;
import java.nio.file.Files;

/** Live survival player, real fire/lava contact, server attack pipeline and client flame predicates. */
@Mod.EventBusSubscriber(modid = "sourceofmystery", value = Dist.CLIENT)
public final class ArmorImmunitySmokeCheck {
    private static int ticks, tier, age;
    private static volatile boolean started, finished;
    private static volatile Throwable failure;
    private static volatile int capture;
    private static final BlockPos CONTACT = new BlockPos(0, 200, 0);
    private static final JsonArray rows = new JsonArray();
    private static final JsonArray hud = new JsonArray();
    private static final JsonObject report = new JsonObject();
    private static JsonObject row;
    private static boolean enabled() { return Boolean.getBoolean("sourceofmystery.armorImmunityCheck"); }
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message + " tier=" + tier + " age=" + age); }
    private static Item gear() {
        return switch (tier) {
            case 1 -> ModItems.MYSTERY_CHESTPLATE.get();
            case 2 -> ModItems.SPIRIT_SOURCE_CHESTPLATE.get();
            case 3 -> ModItems.DARK_SOURCE_CHESTPLATE.get();
            case 4 -> ModItems.ORIGIN_DRAGON_CHESTPLATE.get();
            case 5 -> ModItems.DIVINE_BLESSING_CHESTPLATE.get();
            default -> Items.AIR;
        };
    }
    private static void setup(ServerPlayer p) {
        var l = p.serverLevel();
        l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, p.server);
        l.getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(false, p.server);
        l.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, p.server);
        l.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(false, p.server);
        l.getGameRules().getRule(GameRules.RULE_ANNOUNCE_ADVANCEMENTS).set(false, p.server);
        l.setDayTime(6000);
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++)
            l.setBlock(new BlockPos(x, 199, z), Blocks.STONE.defaultBlockState(), 2);
        MysteryConfig.DAILY_REFRESH.set(false); MysteryConfig.ENERGY_REGEN_FRACTION.set(0d);
        MysteryEnergy.setEnergyAndMax(p, 0);
        MysteryEnergy.getPlayerData(p).putBoolean(DivineCinematic.SEEN, true);
        p.getInventory().clearContent(); p.setGameMode(GameType.SURVIVAL); p.setNoGravity(true);
        p.teleportTo(l, .5, 200, .5, 180, 0); started = true;
    }
    private static void resetHit(ServerPlayer p) {
        p.invulnerableTime = 0; p.hurtTime = 0; p.hurtDuration = 0;
        p.setHealth(p.getMaxHealth()); p.setAbsorptionAmount(0); p.setDeltaMovement(Vec3.ZERO);
    }
    private static void rejected(ServerPlayer p, DamageSource source) {
        resetHit(p); float health = p.getHealth();
        check(!p.hurt(source, 4), "Immune hurt returned true: " + source);
        check(p.getHealth() == health && p.hurtTime == 0 && p.hurtDuration == 0 && p.invulnerableTime == 0,
                "Immune attack produced health/hurt/cooldown feedback: " + source);
        check(p.getDeltaMovement().equals(Vec3.ZERO), "Immune hit caused knockback");
    }
    private static void probe(ServerPlayer p) {
        boolean fireImmune = tier >= 2 && tier <= 5;
        check(p.fireImmune() == fireImmune, "Native fire immunity incorrect");
        if (fireImmune) {
            p.setSecondsOnFire(6); check(p.getRemainingFireTicks() <= 0 && !p.isOnFire(), "Seconds ignition accepted");
            p.setRemainingFireTicks(120); check(p.getRemainingFireTicks() <= 0, "Direct ignition accepted");
            rejected(p, p.damageSources().inFire()); rejected(p, p.damageSources().onFire()); rejected(p, p.damageSources().lava());
            p.setRemainingFireTicks(-10); check(p.getRemainingFireTicks() == -10, "Fire cooldown changed");
        }
        if (tier >= 3 && tier <= 5) { rejected(p, p.damageSources().wither()); rejected(p, p.damageSources().witherSkull(new net.minecraft.world.entity.projectile.WitherSkull(p.level(), p, 0, 0, 0), p)); }
        if (tier == 4 || tier == 5) rejected(p, p.damageSources().dragonBreath());
        if (tier == 5) rejected(p, p.damageSources().arrow(new Arrow(p.level(), p), p));
        check(MysteryEnergy.getEnergy(p) == 0, "Passive immunity consumed energy");
        p.removeAllEffects();
        JsonArray denied = new JsonArray();
        for (MobEffect effect : BuiltInRegistries.MOB_EFFECT) {
            boolean expected = tier == 3 && effect == MobEffects.WITHER
                    || (tier == 4 || tier == 5) && effect.getCategory() == MobEffectCategory.HARMFUL;
            boolean added = p.addEffect(new MobEffectInstance(effect, 100, 0));
            check(added != expected && p.hasEffect(effect) != expected, "Effect applicability wrong: " + BuiltInRegistries.MOB_EFFECT.getKey(effect));
            if (expected) denied.add(BuiltInRegistries.MOB_EFFECT.getKey(effect).toString());
            p.removeEffect(effect);
        }
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 0));
        check(p.hasEffect(MobEffects.REGENERATION), "Beneficial effect rejected");
        resetHit(p); check(p.hurt(p.damageSources().generic(), 4), "Nonimmune zero-energy damage rejected");
        check(p.getHealth() < p.getMaxHealth() && p.hurtTime > 0, "Nonimmune damage lost feedback");
        row.add("denied_effects", denied); row.addProperty("damage_feedback_and_energy_rules", true);
        p.clearFire(); resetHit(p);
    }
    @SubscribeEvent public static void server(TickEvent.ServerTickEvent e) {
        if (!enabled() || e.phase != TickEvent.Phase.END || !started || finished || failure != null) return;
        try {
            ServerPlayer p = Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0);
            var l = p.serverLevel(); age++;
            if (tier >= 7) {
                if (age == 1) {
                    l.setBlockAndUpdate(CONTACT, Blocks.AIR.defaultBlockState()); p.removeAllEffects(); p.clearFire();
                    p.setItemSlot(EquipmentSlot.CHEST, tier == 13 ? ItemStack.EMPTY : new ItemStack(tier <= 8
                            ? ModItems.ORIGIN_DRAGON_CHESTPLATE.get() : ModItems.DIVINE_BLESSING_CHESTPLATE.get()));
                    p.teleportTo(l, .5, 200, .5, 180, 0); p.setDeltaMovement(Vec3.ZERO);
                    p.setAbsorptionAmount(tier == 12 ? 30 : 0); p.hurtTime = 0;
                }
                if (age == 6) p.setHealth(tier == 8 ? 65 : tier == 11 ? 47 : p.getMaxHealth());
                if (age == 18) capture = 4;
                if (age == 30) {
                    if (tier == 13) { report.add("tiers", rows); finished = true; }
                    else { tier++; age = 0; }
                }
                return;
            }
            if (age == 1) {
                l.setBlockAndUpdate(CONTACT, Blocks.AIR.defaultBlockState());
                p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY); p.removeAllEffects(); p.clearFire();
                p.addEffect(new MobEffectInstance(MobEffects.WITHER, 600, 0));
                p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 600, 0)); p.setSecondsOnFire(6);
                p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(gear()));
                row = new JsonObject(); row.addProperty("tier", tier); row.addProperty("item", gear().toString());
            }
            if (age == 8) {
                check(p.hasEffect(MobEffects.WITHER) == !(tier >= 3 && tier <= 5), "Existing wither not cleaned correctly");
                check(p.hasEffect(MobEffects.BLINDNESS) == !(tier == 4 || tier == 5), "Existing blindness not cleaned correctly");
                if (tier >= 2 && tier <= 5) check(p.getRemainingFireTicks() <= 0 && !p.isOnFire(), "Existing fire survived equip");
                row.addProperty("existing_states_cleaned", true); probe(p);
                l.setBlockAndUpdate(CONTACT, Blocks.FIRE.defaultBlockState());
            }
            if (age >= 12 && age <= 26) {
                if (tier >= 2 && tier <= 5) check(!p.isOnFire() && !p.displayFireAnimation() && p.getRemainingFireTicks() <= 0 && p.hurtTime == 0,
                        "Fire contact caused burning/feedback");
                else if (age == 26) check(p.isOnFire(), "Unprotected fire control failed");
            }
            if (age == 25) capture = 1;
            if (age == 40) capture = 2;
            if (age == 52) { p.clearFire(); resetHit(p); l.setBlockAndUpdate(CONTACT, Blocks.LAVA.defaultBlockState()); }
            if (age >= 58 && age <= 70 && tier >= 2 && tier <= 5)
                check(!p.isOnFire() && p.getRemainingFireTicks() <= 0 && p.hurtTime == 0 && p.getHealth() == p.getMaxHealth(), "Lava caused burning/damage feedback");
            if (age == 70) capture = 3;
            if (age == 82) {
                row.addProperty("live_fire_and_lava_contact", true); rows.add(row);
                l.setBlockAndUpdate(CONTACT, Blocks.AIR.defaultBlockState()); p.clearFire();
                tier++; age = 0;
            }
        } catch (Throwable t) { failure = t; }
    }
    @SubscribeEvent public static void client(TickEvent.ClientTickEvent e) {
        if (!enabled() || e.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance(); if (mc.player == null || mc.getSingleplayerServer() == null) return;
        if (failure != null) throw new AssertionError("Armor immunity failed", failure);
        if (++ticks > 1500) throw new AssertionError("Armor immunity timeout");
        if (ticks == 60) {
            mc.setScreen(null); mc.options.pauseOnLostFocus = false; mc.options.hideGui = true;
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0d);
            mc.getSingleplayerServer().execute(() -> { try { setup(mc.getSingleplayerServer().getPlayerList().getPlayers().get(0)); } catch (Throwable t) { failure = t; } });
        }
        if (capture > 0) {
            int scene = capture; capture = 0;
            if (scene == 4) {
                mc.options.hideGui = false; mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.gui.getChat().clearMessages(true); mc.getToasts().clear();
                check(EquipmentHealthOverlay.healthPerGem(mc.player) == (tier == 13 ? 0 : tier <= 8 ? 10 : 20), "HUD tier mapping incorrect");
                JsonObject state = new JsonObject(); state.addProperty("stage", tier);
                state.addProperty("health", mc.player.getHealth()); state.addProperty("max_health", mc.player.getMaxHealth());
                state.addProperty("health_per_gem", EquipmentHealthOverlay.healthPerGem(mc.player));
                state.addProperty("absorption", mc.player.getAbsorptionAmount()); hud.add(state);
                pendingShot = String.format("%02d-hud.png", tier);
            } else {
            boolean immune = tier >= 2 && tier <= 5;
            check(mc.player.fireImmune() == immune, "Client equipment/fire immunity out of sync");
            check(mc.player.isOnFire() != immune && mc.player.displayFireAnimation() != immune, "Client flame render predicates wrong");
            mc.options.setCameraType(scene == 2 ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
            pendingShot = String.format("%02d-%s.png", tier, scene == 1 ? "fire-first" : scene == 2 ? "fire-third" : "lava-first");
            }
        }
        if (finished) {
            report.addProperty("master_volume", mc.options.getSoundSourceVolume(SoundSource.MASTER));
            report.addProperty("shader_enabled", OutsiderShaderCompat.active()); report.addProperty("real_two_client_multiplayer", false);
            report.addProperty("client_flame_predicates_and_equipment_sync", true);
            report.add("hud", hud);
            try { Files.writeString(mc.gameDirectory.toPath().resolve("armor-immunity-verification.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
            catch (Exception error) { throw new RuntimeException(error); }
            SourceOfMystery.LOGGER.info("ARMOR_IMMUNITY_OK"); mc.stop(); finished = false; started = false;
        }
    }
    private static String pendingShot;
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void layout(RenderGuiOverlayEvent.Pre event) {
        if (!enabled() || tier < 7 || age < 10 || !event.getOverlay().id().equals(VanillaGuiOverlay.PLAYER_HEALTH.id())) return;
        var mc = Minecraft.getInstance(); if (mc.options.hideGui) return;
        check(event.isCanceled() == (tier != 13), "Vanilla health replacement/restoration failed");
        if (tier != 13) check(((ForgeGui) mc.gui).leftHeight == (tier == 12 ? 69 : 59), "Health rows did not reserve armor space");
    }
    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent e) {
        if (!enabled() || e.phase != TickEvent.Phase.END || pendingShot == null) return;
        var mc = Minecraft.getInstance(); Screenshot.grab(mc.gameDirectory, pendingShot, mc.getMainRenderTarget(), message -> {}); pendingShot = null;
        check(org.lwjgl.opengl.GL11.glGetError() == 0, "OpenGL error");
    }
}
