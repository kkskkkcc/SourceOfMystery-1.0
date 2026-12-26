package com.sourceofmystery.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.cinematic.DivineCinematic;
import com.sourceofmystery.energy.MysteryEnergy;
import com.sourceofmystery.config.MysteryConfig;
import net.minecraft.world.damagesource.DamageTypes;
import com.sourceofmystery.item.ModItems;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.opengl.GL11;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Isolated production client fixture for both grips and the normal attack-key path. */
@Mod.EventBusSubscriber(modid = SourceOfMystery.MOD_ID, value = Dist.CLIENT)
public final class TangDaoSmokeCheck {
    private enum Shot {
        EQUIP_BLADE("00a-equip-exposed-blade", 0, 4, "equip"),
        EQUIP_RELEASE("00b-equip-release", 0, 11, "equip"),
        SHEATHED("01-first-sheathed"), DRAW_PULL("02-draw-pull", 1, 3, "draw"), DRAW_IMPACT("03-draw-cut", 1, 5, "draw"),
        DRAW_FOLLOW("03b-draw-follow-through", 1, 6, "draw"),
        RISING_IMPACT("05-rising-cut", 2, 4, "rising"), OVERHEAD_RAISED("06a-overhead-raised", 3, 3, "overhead"),
        OVERHEAD_IMPACT("06-overhead-cut", 3, 7, "overhead"), OVERHEAD_FOLLOW("06b-overhead-follow-through", 3, 8, "overhead"),
        DIAGONAL_IMPACT("07-diagonal-cut", 4, 5, "diagonal"), READY("04-drawn-ready", 4, 22),
        INSPECT_FACE("08a-inspect-face", 4, 36), INSPECT_WIPE("08b-inspect-wipe", 4, 46),
        INSPECT_EDGE("08c-inspect-edge", 4, 64), INSPECT_READY("08d-inspect-return", 4, 84),
        HOLD("09-hold", 4, 270), SHEATHING("10-auto-sheathe", 4, 285), RESHEATHED("11-first-resheathed", 4, 296),
        THIRD_FRONT("12-third-front"), THIRD_BACK("13-third-back"), FIRST_LEFT("14-first-left"),
        THIRD_LEFT("15-third-left"), OFFHAND("16-busy-offhand"),
        THIRD_DRAW("24-third-draw-hit", 5, 5, "draw"),
        SWITCH_FIRST("25-first-draw-continuation", 5, 7, "draw"),
        SWITCH_THIRD("26-third-draw-follow-through", 5, 9, "draw"),
        THIRD_RISING("27-third-rising-hit", 6, 5, "rising"),
        THIRD_SHEATHE("28-third-sheathe", 6, 8, "sheathe"),
        THIRD_REST("29-third-rest", 6, 251),
        ARMOR_MYSTERY("18-mystery-crouch"), ARMOR_SPIRIT("19-spirit-crouch"), ARMOR_DARK("20-dark-crouch"),
        ARMOR_DRAGON("21-dragon-crouch"), ARMOR_DIVINE("22-divine-crouch"),
        ARMOR_SWING("23-divine-swing"),
        DARK_REAR_NIGHT("30-dark-night-scabbard"), DARK_GRIP_NIGHT("31-dark-night-grip"),
        DARK_SWEEP_NEAR("32-dark-equip-near", 6, 2, "equip"),
        DARK_SWEEP_FAR("33-dark-equip-far"),
        DARK_SWEEP_END("34-dark-equip-ended"), INVENTORY("17-inventory");

        final String file;
        final int requiredInputs;
        final int captureTick;
        /** When set, captureTick counts ticks into this clip instead of ticks since the last click. */
        final String clip;
        Shot(String file) { this(file, 0, 0, null); }
        Shot(String file, int requiredInputs, int captureTick) { this(file, requiredInputs, captureTick, null); }
        Shot(String file, int requiredInputs, int captureTick, String clip) {
            this.file = file;
            this.requiredInputs = requiredInputs;
            this.captureTick = captureTick;
            this.clip = clip;
        }
        boolean leftHanded() { return this == FIRST_LEFT || this == THIRD_LEFT; }
        boolean armor() { return ordinal() >= ARMOR_MYSTERY.ordinal() && ordinal() <= ARMOR_SWING.ordinal(); }
        boolean bloodCrystal() { return ordinal() >= DARK_REAR_NIGHT.ordinal() && ordinal() <= DARK_SWEEP_END.ordinal(); }
        ItemStack chestplate() {
            return switch (this) {
                case ARMOR_MYSTERY -> new ItemStack(ModItems.MYSTERY_CHESTPLATE.get());
                case ARMOR_SPIRIT -> new ItemStack(ModItems.SPIRIT_SOURCE_CHESTPLATE.get());
                case ARMOR_DARK -> new ItemStack(ModItems.DARK_SOURCE_CHESTPLATE.get());
                case ARMOR_DRAGON -> new ItemStack(ModItems.ORIGIN_DRAGON_CHESTPLATE.get());
                case ARMOR_DIVINE, ARMOR_SWING -> new ItemStack(ModItems.DIVINE_BLESSING_CHESTPLATE.get());
                default -> ItemStack.EMPTY;
            };
        }
    }
    private static final Shot[] SHOTS = Arrays.stream(Shot.values()).filter(shot -> dark() || !shot.bloodCrystal()).toArray(Shot[]::new);
    private static int ticks;
    private static int stage;
    private static boolean frameReady;
    private static long stageTime;
    private static int attackInputTick;
    private static int attackInputs;
    private static int requestedInputs;
    private static boolean requestedInspect;
    private static volatile int targetId;
    private static final List<String> IMPACT_CLIPS = new ArrayList<>();
    private static final List<Float> EDGE_LEAD = new ArrayList<>();
    private static final List<Float> CENTRE_MISS = new ArrayList<>();
    private static final List<Integer> IMPACT_TICKS = new ArrayList<>();
    private static int checkedImpacts;
    private static boolean thirdPersonChecked;
    private static final AtomicInteger SERVER_HITS = new AtomicInteger();
    private static final AtomicInteger SERVER_ATTACKS = new AtomicInteger();
    private static final AtomicInteger DIVINE_STRIKES = new AtomicInteger();
    private static final AtomicInteger BURN_BEFORE_FOURTH = new AtomicInteger();
    private static final AtomicInteger WITHER_BEFORE_FOURTH = new AtomicInteger();
    private static final AtomicInteger DAMAGE_BEFORE_FOURTH = new AtomicInteger();
    private static int switchBackTick;
    private static volatile boolean worldReady;
    private static boolean worldRequested;
    private static boolean fixtureEquipped;
    private static volatile Throwable failure;

    private TangDaoSmokeCheck() {}

    private static boolean enabled() {
        return Boolean.getBoolean("sourceofmystery.tangDaoCheck");
    }

    private static boolean spirit() {
        return Boolean.getBoolean("sourceofmystery.tangDaoSpirit");
    }

    private static boolean dark() {
        return Boolean.getBoolean("sourceofmystery.tangDaoDark");
    }

    private static boolean dragon() {
        return Boolean.getBoolean("sourceofmystery.tangDaoDragon");
    }

    private static boolean divine() {
        return Boolean.getBoolean("sourceofmystery.tangDaoDivine");
    }

    private static Item sword() {
        if (divine()) return ModItems.DIVINE_PUNISHMENT_SWORD.get();
        if (dragon()) return ModItems.ORIGIN_DRAGON_SWORD.get();
        if (dark()) return ModItems.DARK_SOURCE_SWORD.get();
        return spirit() ? ModItems.SPIRIT_SOURCE_SWORD.get() : ModItems.MYSTERY_SWORD.get();
    }

    private static void setup(ServerPlayer player) {
        var level = player.serverLevel();
        if (divine()) {
            MysteryConfig.ENERGY_REGEN_FRACTION.set(0d);
            MysteryEnergy.setEnergyAndMax(player, 10000);
            MysteryEnergy.setEnergy(player, MysteryConfig.DIVINE_PUNISHMENT_STRIKE_COST.get());
        }
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, player.server);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, player.server);
        level.setDayTime(3000);
        for (int x = -10; x <= 10; x++) {
            for (int z = -10; z <= 10; z++) {
                level.setBlock(new BlockPos(x,199,z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
            }
        }
        player.setGameMode(GameType.CREATIVE);
        player.setNoGravity(true);
        MysteryEnergy.getPlayerData(player).putBoolean(DivineCinematic.SEEN, true);
        if (player.getInventory().getItem(0).is(ModItems.MYSTERY_SWORD.get())) {
            SourceOfMystery.LOGGER.info("TANG_DAO_LEGACY_ITEM_RESTORED as={}", ForgeRegistries.ITEMS.getKey(player.getInventory().getItem(0).getItem()));
        }
        if (ForgeRegistries.ITEMS.getKeys().contains(new ResourceLocation(SourceOfMystery.MOD_ID, "tang_dao"))) {
            throw new AssertionError("Legacy Tang Dao still registered as a separate item");
        }
        player.getInventory().clearContent();
        player.getInventory().setItem(0, new ItemStack(sword()));
        player.teleportTo(level,.5,200,.5,180,3);
        level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class,
                new AABB(-4, 196, -5, 5, 205, 5)).forEach(net.minecraft.world.entity.Entity::discard);
        var target = EntityType.HUSK.create(level);
        if (target == null) throw new AssertionError("Could not create the timing-test target");
        target.setNoAi(true);
        target.setNoGravity(true);
        target.setPersistenceRequired();
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(divine() ? 1850 : dragon() ? 550 : dark() ? 300 : 100);
        target.setHealth(target.getMaxHealth());
        target.setRemainingFireTicks(0);
        target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        target.moveTo(.5, 200, -1.7, 0, 0);
        level.addFreshEntity(target);
        targetId = target.getId();
        worldReady = true;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void attack(InputEvent.InteractionKeyMappingTriggered event) {
        if (!enabled() || !event.isAttack()) return;
        if (attackInputs == requestedInputs) {
            // Keep physical input reaching an isolated test window out of the scripted timing sample.
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        attackInputs++;
        attackInputTick = ticks;
    }

    @SubscribeEvent
    public static void clientImpact(AttackEntityEvent event) {
        if (enabled() && event.getEntity().level().isClientSide && event.getTarget().getId() == targetId) {
            String clip = TangDaoPresentation.playingClip();
            if (clip == null) throw new AssertionError("Impact outside a cut");
            float charge = event.getEntity().getAttackStrengthScale(0.5f);
            if (charge < .999f) throw new AssertionError("Tang Dao impact undercharged: " + charge);
            double speed = event.getEntity().getAttributeValue(Attributes.ATTACK_SPEED);
            if (Math.abs(speed - (dragon() || divine() ? 3 : dark() ? 2 : spirit() ? 1.8 : 1.6)) > .001) {
                throw new AssertionError("Unexpected sword attack speed: " + speed);
            }
            int minimumSpacing = (int) Math.ceil(20 / speed - .5);
            if (!IMPACT_TICKS.isEmpty() && ticks - IMPACT_TICKS.get(IMPACT_TICKS.size() - 1) < minimumSpacing) {
                throw new AssertionError("Tang Dao attacks exceeded its attack speed");
            }
            IMPACT_TICKS.add(ticks);
            IMPACT_CLIPS.add(clip);
        }
    }

    /** Projects the knife around its impact tick: the blade must sweep through the reticle, edge first. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void renderedAim(RenderHandEvent event) {
        if (!enabled() || event.getHand() != InteractionHand.MAIN_HAND || checkedImpacts == IMPACT_CLIPS.size()) return;
        String clip = IMPACT_CLIPS.get(checkedImpacts++);
        Matrix4f handToClip = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(event.getPoseStack().last().pose());
        float aspect = handToClip.m11() / handToClip.m00();
        int impact = TangDaoPresentation.impactTick(clip);
        float length = TangDaoPresentation.bladeLength();
        for (int side : new int[]{1, -1}) {
            float miss = Float.MAX_VALUE;
            for (float t = impact - 1; t <= impact + 1.001f; t += .05f) {
                var knife = TangDaoPresentation.knifeSample(clip, t, side);
                for (int i = 0; i <= 30; i++) {
                    Vector3f p = handToClip.transformProject(knife.along(length * (.15f + .85f * i / 30), new Vector3f()));
                    miss = Math.min(miss, (float) Math.hypot(p.x * aspect, p.y));
                }
            }
            var before = TangDaoPresentation.knifeSample(clip, impact - .05f, side);
            var after = TangDaoPresentation.knifeSample(clip, impact + .05f, side);
            var now = TangDaoPresentation.knifeSample(clip, impact, side);
            Vector3f motion = after.along(length * .6f, new Vector3f()).sub(before.along(length * .6f, new Vector3f()));
            Vector3f blade = now.rotation.getColumn(1, new Vector3f());
            motion.fma(-motion.dot(blade), blade).normalize();
            float lead = now.rotation.getColumn(0, new Vector3f()).dot(motion);
            if (!(miss < .06f && lead > .8f)) {
                throw new AssertionError(clip + " side " + side + ": blade misses the reticle by " + miss + " or edge lead " + lead);
            }
            CENTRE_MISS.add(miss);
            EDGE_LEAD.add(lead);
        }
    }

    /** Every cut reaches the server as a vanilla attack; damage itself follows vanilla hurt cooldowns. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void serverAttack(AttackEntityEvent event) {
        if (enabled() && !event.getEntity().level().isClientSide && event.getTarget().getId() == targetId) {
            double damage = event.getEntity().getAttributeValue(Attributes.ATTACK_DAMAGE);
            if (Math.abs(damage - (divine() ? 258 : dragon() ? 98 : dark() ? 48 : spirit() ? 13 : 8)) > .001) {
                failure = new AssertionError("Unexpected sword attack damage: " + damage);
            }
            if (SERVER_ATTACKS.incrementAndGet() == 4) {
                DAMAGE_BEFORE_FOURTH.set(SERVER_HITS.get());
                BURN_BEFORE_FOURTH.set(event.getTarget().getRemainingFireTicks());
                var target = (LivingEntity) event.getTarget();
                var wither = target.getEffect(MobEffects.WITHER);
                if (wither != null) WITHER_BEFORE_FOURTH.set(wither.getDuration());
                if (dragon() || divine()) {
                    var weakness = target.getEffect(MobEffects.WEAKNESS);
                    if (!target.hasEffect(MobEffects.GLOWING) || weakness == null || weakness.getAmplifier() != 2) {
                        failure = new AssertionError("Sword glow or Weakness III missing");
                    }
                    if (divine()) {
                        var slow = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
                        if (slow == null || slow.getAmplifier() != 2) {
                            failure = new AssertionError("Divine Punishment Slowness III missing");
                        }
                    }
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void serverImpact(LivingDamageEvent event) {
        if (enabled() && !event.getEntity().level().isClientSide && event.getEntity().getId() == targetId
                && event.getSource().getEntity() instanceof ServerPlayer && event.getAmount() > 0) {
            if (divine() && event.getSource().is(DamageTypes.INDIRECT_MAGIC)) {
                var player = (ServerPlayer) event.getSource().getEntity();
                if (MysteryEnergy.getEnergy(player) != 0
                        || Math.abs(event.getAmount() - MysteryConfig.DIVINE_PUNISHMENT_STRIKE_DAMAGE.get()) > .01) {
                    failure = new AssertionError("Divine Punishment lightning cost or damage changed");
                }
                DIVINE_STRIKES.incrementAndGet();
                return;
            }
            SERVER_HITS.incrementAndGet();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void tick(TickEvent.ClientTickEvent event) {
        if (!enabled() || event.phase != TickEvent.Phase.END) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null && openWorld(client)) return;
        if (client.player == null || client.getSingleplayerServer() == null) return;
        if (failure != null) throw new AssertionError("Tang Dao fixture setup failed", failure);
        if (++ticks > 1450) {
            throw new AssertionError("Tang Dao check timed out at " + stage + ", clip=" + TangDaoPresentation.playingClip()
                    + ", clip tick=" + TangDaoPresentation.playingTick() + ", item=" + client.player.getMainHandItem());
        }
        if (ticks == 50) {
            // Let the item go through a real selection change, including when the
            // migration world already spawned the player with it in slot zero.
            client.player.getInventory().selected = 1;
            client.setScreen(null);
            client.options.pauseOnLostFocus = false;
            client.options.fov().set(70);
            client.options.bobView().set(false);
            client.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0d);
            client.getSingleplayerServer().execute(() -> {
                try {
                    setup(client.getSingleplayerServer().getPlayerList().getPlayers().get(0));
                } catch (Throwable error) {
                    failure = error;
                }
            });
        }
        var player = client.player;
        if (switchBackTick == ticks) player.getInventory().selected = 0;
        if (!fixtureEquipped && worldReady && ticks >= 85 && player.getInventory().getItem(0).is(sword())) {
            player.getInventory().selected = 0;
            fixtureEquipped = true;
        }
        if (!fixtureEquipped || !player.getMainHandItem().is(sword())) return;
        if (stageTime == 0) {
            if (stage == SHOTS.length) {
                List<String> expected = List.of("draw", "rising", "overhead", "diagonal");
                if (attackInputs != 6 || SERVER_ATTACKS.get() != 4 || SERVER_HITS.get() < 2 || !requestedInspect || !IMPACT_CLIPS.equals(expected)
                        || CENTRE_MISS.size() != 8 || !thirdPersonChecked) {
                    throw new AssertionError("Tang Dao inputs=" + attackInputs + " impacts=" + IMPACT_CLIPS
                            + " centre misses=" + CENTRE_MISS + " server attacks=" + SERVER_ATTACKS.get() + " damage=" + SERVER_HITS.get());
                }
                // A hit can arrive inside vanilla's hurt cooldown. Only damaging
                // hits apply the sword effect, so scale the expected stack by those hits.
                int appliedHits = DAMAGE_BEFORE_FOURTH.get();
                int minimumDuration = appliedHits * 200 - 75;
                if ((spirit() || dark() || dragon() || divine()) && (appliedHits < 2 || BURN_BEFORE_FOURTH.get() < minimumDuration)) {
                    throw new AssertionError("Sword burn did not stack: " + BURN_BEFORE_FOURTH.get());
                }
                if ((dark() || dragon() || divine()) && WITHER_BEFORE_FOURTH.get() < minimumDuration) {
                    throw new AssertionError("Sword wither did not stack: " + WITHER_BEFORE_FOURTH.get());
                }
                if (divine() && DIVINE_STRIKES.get() != 1) {
                    throw new AssertionError("Expected one paid Divine Punishment strike, got " + DIVINE_STRIKES.get());
                }
                SourceOfMystery.LOGGER.info("TANG_DAO_WEAPON item={} damage_before_fourth={} burn_before_fourth={} wither_before_fourth={}",
                        ForgeRegistries.ITEMS.getKey(sword()), appliedHits, BURN_BEFORE_FOURTH.get(), WITHER_BEFORE_FOURTH.get());
                SourceOfMystery.LOGGER.info("TANG_DAO_OK frames={} attack_keys={} impacts={} server_attacks={} damage_events={} impact_ticks={} edge_lead={} reticle_miss={} inspection={} shaders={}",
                        SHOTS.length, attackInputs, IMPACT_CLIPS, SERVER_ATTACKS.get(), SERVER_HITS.get(), IMPACT_TICKS, EDGE_LEAD,
                        CENTRE_MISS, requestedInspect, OutsiderShaderCompat.active());
                client.stop();
                return;
            }
            configureStage(client);
            stageTime = Util.getMillis();
        }
        Shot shot = SHOTS[stage];
        aimCamera(client, shot);
        if (shot.armor()) {
            boolean crouch = shot != Shot.ARMOR_SWING;
            player.setOnGround(true);
            player.setShiftKeyDown(crouch);
            player.setPose(crouch ? Pose.CROUCHING : Pose.STANDING);
        }
        if (shot == Shot.ARMOR_SWING) {
            if (ticks % 12 == 0) player.swing(InteractionHand.MAIN_HAND);
        }
        long settleTime = shot == Shot.SHEATHED ? 1800 : 700;
        frameReady = shot == Shot.DARK_SWEEP_FAR || shot.captureTick != 0 || Util.getMillis() - stageTime >= settleTime;
        // Draw, then the rising cut while the combo is live, then two clicks kept during the
        // follow-through of each cut so the overhead and diagonal cuts chain.
        int since = ticks - attackInputTick;
        if (attackInputs == requestedInputs && attackInputs >= 1 && attackInputs <= 3) {
            String prior = List.of("draw", "rising", "overhead").get(attackInputs - 1);
            if (prior.equals(TangDaoPresentation.playingClip())
                    && TangDaoPresentation.playingTick() == TangDaoPresentation.impactTick(prior) + 1) tap(client);
        }
        if (shot == Shot.INSPECT_FACE && !requestedInspect && attackInputs == 4
                && since >= 25 && TangDaoPresentation.playingClip() == null) {
            requestedInspect = true;
            KeyMapping.click(InputConstants.getKey(TangDaoPresentation.INSPECT.saveString()));
        }
        player.yBodyRot = player.yBodyRotO = 180;
        player.yHeadRot = player.yHeadRotO = 180;
    }

    /** In a development client (no quick-play world) create a flat test world from the title screen. */
    private static boolean openWorld(Minecraft client) {
        if (client.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
            client.options.onboardAccessibility = false;
            client.options.save();
            client.setScreen(new net.minecraft.client.gui.screens.TitleScreen(true));
            return true;
        }
        if (worldRequested || !(client.screen instanceof net.minecraft.client.gui.screens.TitleScreen)) return false;
        worldRequested = true;
        client.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
        client.options.guiScale().set(2);
        String name = "tang-dao-check-" + System.currentTimeMillis();
        client.createWorldOpenFlows().createFreshLevel(name, new net.minecraft.world.level.LevelSettings(name, GameType.CREATIVE,
                        false, net.minecraft.world.Difficulty.NORMAL, true, new GameRules(),
                        net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
                new net.minecraft.world.level.levelgen.WorldOptions(2048, false, false),
                r -> r.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                        .getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());
        return true;
    }

    private static void configureStage(Minecraft client) {
        Shot shot = SHOTS[stage];
        var camera = switch (shot) {
            case THIRD_FRONT, THIRD_LEFT, ARMOR_MYSTERY, ARMOR_SPIRIT, ARMOR_DARK,
                    ARMOR_DRAGON, ARMOR_DIVINE, ARMOR_SWING, THIRD_DRAW, SWITCH_THIRD,
                    THIRD_RISING, THIRD_SHEATHE, THIRD_REST, DARK_SWEEP_NEAR,
                    DARK_SWEEP_FAR, DARK_SWEEP_END -> CameraType.THIRD_PERSON_FRONT;
            case THIRD_BACK, DARK_REAR_NIGHT -> CameraType.THIRD_PERSON_BACK;
            default -> CameraType.FIRST_PERSON;
        };
        client.options.setCameraType(camera);
        aimCamera(client, shot);
        client.options.keyShift.setDown(shot.armor() && shot != Shot.ARMOR_SWING);
        client.options.fov().set(shot.armor() ? 48 : 70);
        if (shot == Shot.DARK_REAR_NIGHT) {
            client.level.setDayTime(18000);
            client.player.removeAllEffects();
        }
        if (shot == Shot.DARK_SWEEP_NEAR) {
            client.player.getInventory().selected = 1;
            switchBackTick = ticks + 5;
        }
        client.getToasts().clear();
        client.gui.getChat().clearMessages(true);
        if (shot == Shot.INVENTORY) client.setScreen(new InventoryScreen(client.player));
        if (stage >= Shot.THIRD_FRONT.ordinal()) {
            HumanoidArm arm = shot.leftHanded() ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
            ItemStack offhand = shot == Shot.OFFHAND ? new ItemStack(Items.TORCH) : ItemStack.EMPTY;
            client.options.mainHand().set(arm);
            client.player.setMainArm(arm);
            client.player.setItemInHand(InteractionHand.OFF_HAND, offhand.copy());
            ItemStack chestplate = shot.chestplate();
            client.player.setItemSlot(EquipmentSlot.CHEST, chestplate.copy());
            client.getSingleplayerServer().execute(() -> {
                ServerPlayer player = client.getSingleplayerServer().getPlayerList().getPlayers().get(0);
                player.setMainArm(arm);
                player.setItemInHand(InteractionHand.OFF_HAND, offhand);
                player.setItemSlot(EquipmentSlot.CHEST, chestplate);
                if (shot == Shot.DARK_REAR_NIGHT) {
                    player.serverLevel().setDayTime(18000);
                    player.removeAllEffects();
                }
                if (shot == Shot.THIRD_FRONT) {
                    var target = player.serverLevel().getEntity(targetId);
                    if (target != null) target.discard();
                }
            });
        }
        if (shot == Shot.DRAW_PULL || shot == Shot.THIRD_DRAW || shot == Shot.THIRD_RISING) tap(client);
    }

    private static void aimCamera(Minecraft client, Shot shot) {
        var player = client.player;
        player.setYRot(shot == Shot.THIRD_BACK || shot == Shot.DARK_REAR_NIGHT ? 151
                : shot == Shot.THIRD_FRONT || shot.armor() || shot.bloodCrystal() && shot != Shot.DARK_GRIP_NIGHT ? 205 : 180);
        player.yRotO = player.getYRot();
        player.setXRot(shot.armor() ? -7 : 3);
        player.xRotO = player.getXRot();
    }

    private static void tap(Minecraft client) {
        requestedInputs++;
        KeyMapping.click(InputConstants.getKey(client.options.keyAttack.saveString()));
    }

    @SubscribeEvent
    public static void thirdPerson(RenderPlayerEvent.Post event) {
        if (!enabled() || thirdPersonChecked || stage >= SHOTS.length || SHOTS[stage] != Shot.THIRD_FRONT
                || event.getEntity() != Minecraft.getInstance().player) return;
        var model = event.getRenderer().getModel();
        var player = (net.minecraft.client.player.AbstractClientPlayer) event.getEntity();
        boolean customGuard = TangDaoPresentation.usesTwoHandedGuard(player, model);
        boolean vanillaModel = model.getClass() == net.minecraft.client.model.PlayerModel.class;
        if (customGuard != vanillaModel) throw new AssertionError("Unexpected third-person item renderer");
        thirdPersonChecked = true;
        SourceOfMystery.LOGGER.info("TANG_DAO_THIRD_PERSON model={} own_guard={}", model.getClass().getName(), customGuard);
    }

    @SubscribeEvent
    public static void frame(TickEvent.RenderTickEvent event) {
        if (!enabled() || event.phase != TickEvent.Phase.END || !frameReady || stage >= SHOTS.length) return;
        var client = Minecraft.getInstance();
        if (client.player == null || !client.player.getMainHandItem().is(sword())) return;
        Shot shot = SHOTS[stage];
        if (shot.armor() && !client.player.getItemBySlot(EquipmentSlot.CHEST).is(shot.chestplate().getItem())) return;
        if (shot == Shot.ARMOR_SWING && (ticks % 12 < 2 || ticks % 12 > 4)) return;
        if (client.player.getMainArm() != (shot.leftHanded() ? HumanoidArm.LEFT : HumanoidArm.RIGHT)) return;
        if (shot == Shot.OFFHAND && !client.player.getOffhandItem().is(Items.TORCH)) return;
        if (attackInputs < shot.requiredInputs) return;
        if ((shot == Shot.RESHEATHED || shot == Shot.READY || shot == Shot.THIRD_REST)
                && TangDaoPresentation.playingClip() != null) return;
        int clipTick = TangDaoPresentation.playingTick();
        int lastCaptureTick = shot == Shot.EQUIP_BLADE ? 7 : shot == Shot.EQUIP_RELEASE ? 12 : shot.captureTick;
        if (shot.clip != null ? !shot.clip.equals(TangDaoPresentation.playingClip())
                || clipTick < shot.captureTick || clipTick > lastCaptureTick : ticks-attackInputTick < shot.captureTick) return;
        var model = client.getItemRenderer().getModel(client.player.getMainHandItem(), client.level, client.player, 0);
        if (model == client.getModelManager().getMissingModel() || model.isCustomRenderer() != dark()) {
            throw new AssertionError("Tang Dao item renderer is missing");
        }
        var scabbard = client.getModelManager().getModel(TangDaoPresentation.scabbardModel(client.player.getMainHandItem()));
        if (scabbard == client.getModelManager().getMissingModel()) throw new AssertionError("Tang Dao scabbard is missing");
        if (shot.bloodCrystal()) {
            float age = BloodDaoRenderer.sweepAge(client.player, 0);
            if (shot == Shot.DARK_SWEEP_NEAR || shot == Shot.DARK_SWEEP_FAR) {
                if (shot == Shot.DARK_SWEEP_FAR && age >= 0 && age < 15) return;
                float expectedAlong = shot == Shot.DARK_SWEEP_NEAR ? .12f : age < 16 ? 1.53f : 1.73f;
                if (age < 0 || BloodDaoRenderer.sweepBrightness(0, expectedAlong, age) < .60f) {
                    throw new AssertionError("Equip sweep did not reach blade coordinate " + expectedAlong + " at age " + age);
                }
            } else if (age >= 0) {
                throw new AssertionError("Equip sweep played without switching weapons");
            }
            if (BloodDaoRenderer.flow(0, 0, .83f, .3f) < .99f
                    || BloodDaoRenderer.flow(0, .5f, .83f, .3f) > .31f
                    || BloodDaoRenderer.flow(0, 1, .83f, .3f) < .99f) {
                throw new AssertionError("Blood flow did not loop");
            }
        }
        Screenshot.grab(client.gameDirectory, shot.file + ".png", client.getMainRenderTarget(), message -> {});
        if (GL11.glGetError() != 0) throw new AssertionError("Tang Dao OpenGL error");
        stage++;
        stageTime = 0;
        frameReady = false;
    }
}
