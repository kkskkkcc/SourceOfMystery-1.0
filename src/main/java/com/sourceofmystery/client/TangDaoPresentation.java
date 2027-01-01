package com.sourceofmystery.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.item.ModItems;
import com.sourceofmystery.mixin.ItemInHandAccess;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * Tang Dao presentation. First person plays the authored clips of {@link TangDaoClips} on
 * the vanilla arms through {@link TangDaoRig}; third person plays the same prop motion
 * from the player's body space and returns to a two-handed guard.
 *
 * <p>First-person flow: sheathed, a click draws with a cut, further clicks run the combo
 * (diagonal, rising, overhead). A click after a cut's impact is kept and starts the next cut
 * at its chain tick. The combo restarts after a short pause, the inspect key plays the
 * inspection while drawn, and the knife returns to its scabbard after {@link #IDLE_TICKS}.
 */
@Mod.EventBusSubscriber(modid = SourceOfMystery.MOD_ID, value = Dist.CLIENT)
public final class TangDaoPresentation {
    private static final float GRIP_SPACING = .255f;
    private static final float ARM_TO_PALM = TangDaoRig.FIST;
    private static final int IDLE_TICKS = 200;
    private static final int COMBO_RESET_TICKS = 16;
    private static final int TRAIL_TICKS = 4;
    private static final float TRAIL_LEAD = 2.1f;
    private static final float EQUIP_DROP = .6f;
    static final KeyMapping INSPECT = new KeyMapping("key.sourceofmystery.tang_dao_inspect",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.sourceofmystery");
    private static final ResourceLocation SCABBARD = new ResourceLocation(SourceOfMystery.MOD_ID, "item/tang_dao_scabbard");
    private static final ResourceLocation EMERALD_SCABBARD = new ResourceLocation(SourceOfMystery.MOD_ID, "item/spirit_source_dao_scabbard");
    private static final ResourceLocation GOLDEN_SCABBARD = new ResourceLocation(SourceOfMystery.MOD_ID, "item/origin_dragon_dao_scabbard");
    private static final ResourceLocation GOLDEN_HELD = new ResourceLocation(SourceOfMystery.MOD_ID, "item/origin_dragon_dao_held");
    private static final ResourceLocation GOLDEN_TASSEL = new ResourceLocation(SourceOfMystery.MOD_ID, "item/origin_dragon_dao_tassel");
    private static Vector3f goldenTasselPivot;

    private static AbstractClientPlayer owner;
    private static ItemStack ownerStack = ItemStack.EMPTY;
    private static int ownerSlot = -1;
    private static TangDaoClips.Clip clip;
    private static float[][] clipStart;
    private static float[] releasingSheath;
    private static int clipTick;
    private static float thirdBlendFrom;
    private static int comboStage;
    private static int idleTicks;
    private static boolean drawn;
    private static boolean alternateInspect;
    private static TangDaoClips.Clip sheathTrack;
    private static final float[] sheathScratch = new float[TangDaoClips.WIDTH];
    private static boolean buffered;
    private static final float[] scratch = new float[TangDaoClips.WIDTH];
    private static EntityModelSet armModels;
    private static PlayerModel<AbstractClientPlayer> standardArms;
    private static PlayerModel<AbstractClientPlayer> slimArms;

    private TangDaoPresentation() {}

    @Mod.EventBusSubscriber(modid = SourceOfMystery.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Models {
        @SubscribeEvent
        public static void register(ModelEvent.RegisterAdditional event) {
            event.register(SCABBARD);
            event.register(EMERALD_SCABBARD);
            event.register(GOLDEN_SCABBARD);
            event.register(GOLDEN_HELD);
            event.register(GOLDEN_TASSEL);
            BloodDaoRenderer.registerModels(event);
            BlackLacquerDaoModels.register(event);
        }

        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(INSPECT);
        }

        @SubscribeEvent
        public static void registerClips(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) TangDaoClips::load);
            event.registerReloadListener((ResourceManagerReloadListener) BloodDaoRenderer::reload);
            event.registerReloadListener((ResourceManagerReloadListener) BlackLacquerDaoModels::reload);
            event.registerReloadListener((ResourceManagerReloadListener) resources ->
                    goldenTasselPivot = BloodDaoRenderer.loadTasselPivot(resources, GOLDEN_TASSEL));
        }
    }

    public static boolean supports(ItemStack stack) {
        return stack.is(ModItems.MYSTERY_SWORD.get()) || stack.is(ModItems.SPIRIT_SOURCE_SWORD.get())
                || stack.is(ModItems.DARK_SOURCE_SWORD.get()) || stack.is(ModItems.ORIGIN_DRAGON_SWORD.get())
                || stack.is(ModItems.DIVINE_PUNISHMENT_SWORD.get());
    }

    static ResourceLocation scabbardModel(ItemStack stack) {
        if (stack.is(ModItems.DARK_SOURCE_SWORD.get())) return BloodDaoRenderer.SCABBARD;
        if (stack.is(ModItems.ORIGIN_DRAGON_SWORD.get())) return GOLDEN_SCABBARD;
        return stack.is(ModItems.SPIRIT_SOURCE_SWORD.get()) ? EMERALD_SCABBARD : SCABBARD;
    }

    public static boolean active(AbstractClientPlayer player) {
        return supports(player.getMainHandItem())
                && player.getOffhandItem().isEmpty() && !player.isUsingItem()
                && !player.isSpectator() && !player.isInvisible();
    }

    public static boolean canPoseHeldWeapon(AbstractClientPlayer player) {
        return active(player) && !player.isVisuallySwimming() && !player.isFallFlying() && !player.isSleeping();
    }

    public static boolean usesTwoHandedGuard(AbstractClientPlayer player, PlayerModel<?> model) {
        return model.getClass() == PlayerModel.class && canPoseHeldWeapon(player);
    }

    // ------------------------------------------------------------------ input and timing

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void attack(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft client = Minecraft.getInstance();
        var player = client.player;
        if (!event.isAttack() || !event.shouldSwingHand() || player == null || !TangDaoClips.ready()
                || !presentationActive(client, player) || client.screen != null) return;
        // The vanilla attack runs at the cut's impact tick instead of on the click.
        event.setCanceled(true);
        event.setSwingHand(false);
        if (!owns(player)) select(player);
        if (clip == null || !clip.attack() || clipTick >= clip.impact) {
            buffered = true;
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft client = Minecraft.getInstance();
        boolean inspect = false;
        while (INSPECT.consumeClick()) inspect = true;
        var player = client.player;
        BloodDaoRenderer.updateSelection(player);
        if (player == null || !presentationActive(client, player) || !TangDaoClips.ready()) {
            if (owner != null) reset();
            return;
        }
        if (client.isPaused()) return;
        if (!owns(player)) {
            select(player);
            return;
        }
        if (clip != null) {
            clipTick++;
            if (clip.attack() && clipTick == clip.impact) hit(client);
            boolean chainWindow = clip.attack() && clipTick >= clip.chain || clip.name.equals("inspect") || clip.name.equals("inspect_turn")
                    || (clip.name.equals("equip") || clip.name.equals("sheathe")) && sheathTrack != null && clipTick >= 5;
            if (buffered && chainWindow && startQueuedAttack(player)) return;
            if (clipTick < clip.duration()) return;
            if (clip.name.equals("sheathe") || clip.name.equals("equip")) drawn = false;
            clip = null;
            clipStart = null;
            idleTicks = 0;
        }
        if (buffered) {
            startQueuedAttack(player);
            return;
        }
        if (!drawn) return;
        if (++idleTicks > COMBO_RESET_TICKS) comboStage = 0;
        if (inspect && client.screen == null && idleTicks < IDLE_TICKS) {
            start(alternateInspect && TangDaoClips.clip("inspect_turn") != null ? "inspect_turn" : "inspect", null);
            alternateInspect = !alternateInspect;
        } else if (idleTicks >= IDLE_TICKS) {
            start("sheathe", null);
        }
    }

    private static void select(AbstractClientPlayer player) {
        reset();
        owner = player;
        ownerStack = player.getMainHandItem();
        ownerSlot = player.getInventory().selected;
        // Packs with the older clip set can still begin in the usual sheathed guard.
        if (TangDaoClips.clip("equip") != null) start("equip", null);
    }

    /** Start the animation in time for its impact to use a full vanilla attack charge. */
    private static boolean startQueuedAttack(AbstractClientPlayer player) {
        var order = TangDaoClips.combo();
        String name = drawn ? order.get(comboStage % order.size()) : "draw";
        if (clip != null && clip.name.equals("draw") && name.equals("rising")
                && TangDaoClips.clip("return_cut") != null) name = "return_cut";
        if (player.getAttackStrengthScale(TangDaoClips.clip(name).impact) < 1) return false;

        float[][] from = clip == null ? null : join(clip, clipTick, TangDaoClips.clip(name));
        comboStage = drawn ? (comboStage + 1) % order.size() : 1 % order.size();
        drawn = true;
        start(name, from);
        return true;
    }

    // Bake the join once on input. Both views and the trail then sample the
    // same uninterrupted motion. A second attack cannot chain during this span.
    private static final int JOIN_RATE = 6;
    private static final int JOIN_STEPS = 3 * JOIN_RATE;

    private static Quaternionf orientation(float[] pose) {
        var knife = new TangDaoRig.Prop();
        TangDaoRig.knife(pose, TangDaoClips.rig(), knife);
        return new Quaternionf().setFromNormalized(knife.rotation);
    }

    private static void putAxis(float[] row, int offset, Vector3f axis) {
        row[offset] = axis.x;
        row[offset + 1] = axis.y;
        row[offset + 2] = axis.z;
    }

    private static float[][] join(TangDaoClips.Clip previous, int tick, TangDaoClips.Clip next) {
        float[][] poses = new float[JOIN_STEPS + 1][TangDaoClips.WIDTH];
        float[] incoming = new float[TangDaoClips.WIDTH];
        // Spherical Bezier through two handles on the old recovery and the
        // incoming windup. Opposing edge vectors must not cancel mid-turn.
        Quaternionf a = orientation(previous.sample(tick, null, incoming));
        Quaternionf b = orientation(previous.sample(tick + 1, null, incoming));
        Quaternionf c = orientation(next.sample(2, null, incoming));
        Quaternionf d = orientation(next.sample(3, null, incoming));
        for (int i = 0; i <= JOIN_STEPS; i++) {
            float t = i / (float) JOIN_RATE;
            float u = i / (float) JOIN_STEPS;
            float[] row = previous.sample(tick + t, null, poses[i]);
            next.sample(t, null, incoming);
            float w = ease(u);
            for (int k = 0; k < row.length; k++) row[k] = Mth.lerp(w, row[k], incoming[k]);
            Quaternionf mid = new Quaternionf(b).slerp(c, u);
            Quaternionf first = new Quaternionf(a).slerp(b, u).slerp(mid, u);
            Quaternionf last = mid.slerp(new Quaternionf(c).slerp(d, u), u);
            Quaternionf turn = first.slerp(last, u);
            putAxis(row, TangDaoRig.BLADE, turn.transformPositiveY(new Vector3f()));
            putAxis(row, TangDaoRig.EDGE, turn.transformPositiveX(new Vector3f()));
        }
        return poses;
    }

    private static float[] actionPose(float t, float[] out) {
        if (clipStart == null || t >= JOIN_STEPS / (float) JOIN_RATE) return clip.sample(t, null, out);
        float index = Math.max(0, t * JOIN_RATE);
        int i = Math.min(JOIN_STEPS - 1, (int) index);
        for (int k = 0; k < out.length; k++) {
            out[k] = Mth.lerp(index - i, clipStart[i][k], clipStart[i + 1][k]);
        }
        return out;
    }

    private static void start(String name, float[][] from) {
        thirdBlendFrom = from == null || clip == null ? 0 : thirdBlend(clipTick);
        releasingSheath = null;
        if (from != null && sheathTrack != null && clip.name.equals("inspect_turn")) {
            float[] sc = sheathTrack.sample(clipTick, null, new float[TangDaoClips.WIDTH]);
            if (sc[TangDaoRig.DROP] < .5f) releasingSheath = sc;
        }
        clip = TangDaoClips.clip(name);
        sheathTrack = TangDaoClips.clip(name + "_sheath");
        clipStart = from;
        clipTick = 0;
        idleTicks = 0;
        buffered = false;
    }

    private static boolean presentationActive(Minecraft client, AbstractClientPlayer player) {
        return player.isAlive() && active(player) && client.getCameraEntity() == player;
    }

    private static boolean owns(AbstractClientPlayer player) {
        return owner == player && ownerStack == player.getMainHandItem()
                && ownerSlot == player.getInventory().selected;
    }

    private static void reset() {
        owner = null;
        ownerStack = ItemStack.EMPTY;
        ownerSlot = -1;
        clip = null;
        clipStart = null;
        releasingSheath = null;
        drawn = false;
        alternateInspect = false;
        sheathTrack = null;
        buffered = false;
        comboStage = 0;
        idleTicks = 0;
    }

    private static void hit(Minecraft client) {
        var player = client.player;
        if (player == null || client.gameMode == null) return;
        client.gameRenderer.pick(1.0f);
        if (client.hitResult instanceof EntityHitResult target) {
            client.gameMode.attack(player, target.getEntity());
        } else {
            player.resetAttackStrengthTicker();
        }
        player.swing(InteractionHand.MAIN_HAND);
    }

    // ------------------------------------------------------------------ first-person rendering

    /** Channels on screen this frame, right-handed. */
    private static float[] currentPose(AbstractClientPlayer player, float partial, float[] out) {
        if (!owns(player)) return TangDaoClips.clip("sheathed").sample(0, null, out);
        if (clip == null) return TangDaoClips.clip(drawn ? "ready" : "sheathed").sample(0, null, out);
        return actionPose(clipTick + partial, out);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void firstPerson(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !supports(event.getItemStack())) return;
        Minecraft client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || !active(player) || client.getCameraEntity() != player || !TangDaoClips.ready()) return;
        event.setCanceled(true);

        int side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        float partial = event.getPartialTick();
        var rig = TangDaoClips.rig();
        float[] v = currentPose(player, partial, scratch);
        if (side < 0) TangDaoRig.mirror(v);

        var knife = new TangDaoRig.Prop();
        TangDaoRig.knife(v, rig, knife);
        TangDaoRig.Prop scabbard = scabbardAt(v, side, knife, rig, owns(player) ? clip : null, clipTick + partial);
        boolean toBlade = owns(player) && clip != null && clip.reachBlade;
        Vector3f target = toBlade ? knife.along(v[TangDaoRig.ALONG], new Vector3f())
                : scabbard != null ? scabbard.along(v[TangDaoRig.ALONG], new Vector3f()) : null;
        var mainArm = new TangDaoRig.Arm();
        var freeArm = new TangDaoRig.Arm();
        TangDaoRig.mainArm(v, side, mainArm);
        TangDaoRig.offArm(v, -side, target, freeArm);

        // Match the vanilla empty hand's roll as well as its position at the
        // renderer hand-off. The sword's own roll no longer drags a released fist.
        float rest = 0;
        if (owns(player) && sheathTrack != null && clip != null) {
            float frame = clipTick + partial;
            if (clip.name.equals("equip") || clip.name.equals("sheathe")) {
                rest = ease(1 - (clip.duration() - frame) / (clip.name.equals("equip") ? 14 : 9));
            } else if (clip.name.equals("draw") && clipStart == null) {
                rest = 1 - ease(frame / 2);
            }
        }
        if (rest > 0) matchRestHand(player, mainArm, side, rest);
        PoseStack poses = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();
        HumanoidArm mainSide = player.getMainArm();
        boolean vanillaRest = (!owns(player) || clip == null && !drawn)
                && TangDaoRig.mainHandOffset(v).lengthSquared() > 0;
        if (vanillaRest) {
            poses.pushPose();
            ((ItemInHandAccess) client.gameRenderer.itemInHandRenderer)
                    .som$arm(poses, buffers, light, event.getEquipProgress(), 0, mainSide);
            poses.popPose();
        }

        poses.pushPose();
        float breath = .006f * Mth.sin((player.tickCount + partial) * .11f);
        // The equip clip already lifts the props into view; the vanilla lift would hide the insert.
        boolean seatingOnEquip = owns(player) && clip != null && clip.name.equals("equip");
        // Vanilla drops the item again as attack strength refills. Stacking that
        // motion on the keyed follow-through pulls both fists out of the frame.
        boolean attacking = owns(player) && clip != null && clip.attack();
        float equipDrop = seatingOnEquip || attacking ? 0 : EQUIP_DROP * event.getEquipProgress();
        poses.translate(0, breath - equipDrop, 0);
        PlayerModel<AbstractClientPlayer> model = arms(client, player);
        if (!vanillaRest) {
            poses.translate(0, -rest * breath, 0);
            renderArm(player, model, mainSide, mainArm, poses, buffers, light);
            poses.translate(0, rest * breath, 0);
        }
        renderArm(player, model, mainSide.getOpposite(), freeArm, poses, buffers, light);
        if (scabbard != null) renderProp(player, event.getItemStack(), scabbard, rig.bladeScale(), poses, buffers, light, true, true);
        renderProp(player, event.getItemStack(), knife, rig.bladeScale(), poses, buffers, light, false, true);
        if (owns(player) && clip != null && clip.attack() && !OutsiderShaderCompat.shadowPass()) {
            renderTrail(event.getItemStack(), clipTick + partial, side, rig, poses, buffers, null);
        }
        poses.popPose();
    }

    // Reproduce ItemInHandRenderer's bare hand transform. PlayerRenderer resets
    // pitch after setupAnim but preserves the guard pose's yaw and roll.
    private static void matchRestHand(AbstractClientPlayer player, TangDaoRig.Arm arm, int side, float weight) {
        float y = ("slim".equals(player.getModelName()) ? 2.5f : 2f) / 16f;
        var shoulder = new Vector3f(-side * .3125f, y, 0);
        var home = new Quaternionf().rotationY(side * 45 * Mth.DEG_TO_RAD);
        var pivot = home.transform(new Vector3f(-side, 3.6f, 3.5f)).add(.64f * side, -.6f, -.72f);
        home.rotateZ(side * 120 * Mth.DEG_TO_RAD).rotateX(200 * Mth.DEG_TO_RAD)
                .rotateY(-side * 135 * Mth.DEG_TO_RAD);
        pivot.add(home.transform(new Vector3f(5.6f * side, 0, 0).add(shoulder)));
        if (canPoseHeldWeapon(player)) {
            var blade = guardAxis(side);
            var rear = new Vector3f(side * .3125f, y, 0).fma(GRIP_SPACING, blade);
            var lead = thirdPersonHold(side, shoulder, rear, blade).lead;
            var angles = armAngles(shoulder, lead, side * .23f);
            home.rotateZ(angles.z).rotateY(angles.y);
        }
        var local = new Vector3f(-side / 16f, TangDaoRig.FIST, 0);
        var fist = arm.rotation.transform(new Vector3f(local)).add(arm.pivot);
        // Offset from the authored sheathed hand, retaining the wrist trajectory.
        var offset = home.transform(new Vector3f(local)).add(pivot).sub(side * .6938f, -.5378f, -1.0362f);
        fist.fma(weight, offset);
        arm.rotation.set(new Quaternionf().setFromNormalized(arm.rotation).slerp(home, weight));
        arm.pivot.set(fist).sub(arm.rotation.transform(local));
    }

    /** Arc behind the edge, from just before the impact to the current blade. */
    private static void renderTrail(ItemStack stack, float frame, int side, TangDaoClips.Rig rig, PoseStack poses,
                                    MultiBufferSource buffers, TangDaoRig.Prop guard) {
        float sinceHit = frame - clip.impact;
        if (sinceHit < -TRAIL_LEAD || sinceHit >= TRAIL_TICKS) return;
        float first = Math.max(clip.impact - TRAIL_LEAD, frame - 2.5f);
        float opacity = 1 - ease((sinceHit - 1.15f) / 2.85f);
        int tint = trailColor(stack);
        // An alpha-blended emissive pass keeps dyed arcs saturated over bright backgrounds.
        var vertices = tint == 0xffffff ? OutsiderShaderCompat.glow(buffers, RenderType.lightning())
                : OutsiderShaderCompat.translucentGlow(buffers);
        Matrix4f matrix = poses.last().pose();
        float red = ((tint >>> 16) & 255) / 255f;
        float green = ((tint >>> 8) & 255) / 255f;
        float blue = (tint & 255) / 255f;
        float[] clear = {red, green, blue, 0};
        float length = (guard == null ? rig.bladeScale() : rig.thirdPersonScale()) * rig.tip();
        TangDaoRig.Prop from = trailKnifeAt(first, side, rig, guard);
        for (int i = 0; i < 9; i++) {
            float a = i / 9f, b = (i + 1) / 9f;
            TangDaoRig.Prop to = trailKnifeAt(Mth.lerp(b, first, frame), side, rig, guard);
            float[] bright = {red, green, blue, opacity * (.16f + .76f * ease(b))};
            float[] fromInner = edgePoint(from, length * (.62f + .16f * (1 - a)));
            float[] toInner = edgePoint(to, length * (.62f + .16f * (1 - b)));
            float[] fromRim = edgePoint(from, length * .96f), toRim = edgePoint(to, length * .96f);
            EffectGeometry.glowQuad(vertices, matrix, fromInner, toInner, toRim, fromRim, clear, bright);
            EffectGeometry.glowQuad(vertices, matrix, fromRim, toRim, edgePoint(to, length), edgePoint(from, length), bright, clear);
            from = to;
        }
    }

    private static int trailColor(ItemStack stack) {
        if (stack.is(ModItems.SPIRIT_SOURCE_SWORD.get())) return 0x26e86a;
        if (stack.is(ModItems.DARK_SOURCE_SWORD.get())) return 0xe21a32;
        return 0xffffff;
    }

    private static TangDaoRig.Prop knifeAt(float frame, int side, TangDaoClips.Rig rig) {
        float[] v = actionPose(frame, new float[TangDaoClips.WIDTH]);
        if (side < 0) TangDaoRig.mirror(v);
        var knife = new TangDaoRig.Prop();
        TangDaoRig.knife(v, rig, knife);
        return knife;
    }

    private static TangDaoRig.Prop trailKnifeAt(float frame, int side, TangDaoClips.Rig rig, TangDaoRig.Prop guard) {
        TangDaoRig.Prop knife = knifeAt(frame, side, rig);
        return guard == null ? knife : thirdPersonProp(knife, guard, rig, thirdBlend(frame));
    }

    private static TangDaoRig.Prop scabbardAt(float[] v, int side, TangDaoRig.Prop knife, TangDaoClips.Rig rig,
                                              TangDaoClips.Clip action, float frame) {
        if (action != null && releasingSheath != null && frame < 2.5f) {
            // A cancelled inspection throws the mouth clear to the left before
            // the cut, instead of deleting the sheath from the supporting hand.
            float w = ease(frame / 2.5f);
            System.arraycopy(releasingSheath, 0, sheathScratch, 0, sheathScratch.length);
            sheathScratch[0] -= 3.5f*w;
            sheathScratch[1] -= .62f*w;
            if (side < 0) TangDaoRig.mirror(sheathScratch);
            var released = new TangDaoRig.Prop();
            TangDaoRig.knife(sheathScratch, rig, released);
            released.origin.set(released.along(rig.bladeScale()*rig.mouth(), new Vector3f()));
            return released;
        }
        if (action != null && sheathTrack != null) {
            // The captured sheath has its own joint, independent of the swinging blade.
            float[] channel = sheathTrack.sample(frame, null, sheathScratch);
            if (channel[TangDaoRig.DROP] > .5f) return null;
            if (side < 0) TangDaoRig.mirror(channel);
            var prop = new TangDaoRig.Prop();
            TangDaoRig.knife(channel, rig, prop);
            prop.origin.set(prop.along(rig.bladeScale() * rig.mouth(), new Vector3f()));
            return prop;
        }
        if (!TangDaoRig.scabbardShown(v)) return null;
        TangDaoRig.Prop anchor = action != null && action.anchor >= 0 ? knifeAt(action.anchor, side, rig) : knife;
        var scabbard = new TangDaoRig.Prop();
        TangDaoRig.scabbard(v, side, anchor, rig, scabbard);
        return scabbard;
    }

    private static float[] edgePoint(TangDaoRig.Prop knife, float along) {
        Vector3f p = knife.along(along, new Vector3f()).add(knife.rotation.getColumn(0, new Vector3f()).mul(.02f));
        return new float[]{p.x, p.y, p.z};
    }

    private static float ease(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t*t*(3-2*t);
    }

    private static PlayerModel<AbstractClientPlayer> arms(Minecraft client, AbstractClientPlayer player) {
        EntityModelSet current = client.getEntityModels();
        if (current != armModels) {
            armModels = current;
            standardArms = bakeArms(current, false);
            slimArms = bakeArms(current, true);
        }
        return "slim".equals(player.getModelName()) ? slimArms : standardArms;
    }

    private static PlayerModel<AbstractClientPlayer> bakeArms(EntityModelSet modelSet, boolean slim) {
        var model = new PlayerModel<AbstractClientPlayer>(modelSet.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim);
        for (ModelPart part : new ModelPart[] {model.rightArm, model.leftArm, model.rightSleeve, model.leftSleeve}) {
            part.setPos(0, 0, 0);
            part.setRotation(0, 0, 0);
        }
        return model;
    }

    // Some captured reaches are longer than a vanilla arm. Extend only toward
    // the shoulder, around the fixed fist, until the upper cap clears the view.
    private static void extendSleeve(PoseStack poses, TangDaoRig.Arm arm, int side, float weight) {
        Vector3f axis = arm.rotation.getColumn(1, new Vector3f());
        Vector3f hand = arm.rotation.transform(new Vector3f(-side / 16f, TangDaoRig.FIST, 0)).add(arm.pivot);
        float length = 2.5f;
        for (int sign = -1; sign <= 1; sign += 2) {
            float dx = -sign * axis.x - 1.6f * axis.z;
            float dy = -sign * axis.y - .72f * axis.z;
            if (dx > .001f) length = Math.min(length, (.36f - sign * hand.x - 1.6f * hand.z) / dx);
            if (dy > .001f) length = Math.min(length, (.26f - sign * hand.y - .72f * hand.z) / dy);
        }
        if (length > .625f) {
            poses.translate(0, TangDaoRig.FIST, 0);
            poses.scale(1, Mth.lerp(weight, 1, length / .625f), 1);
            poses.translate(0, -TangDaoRig.FIST, 0);
        }
    }

    private static void renderArm(AbstractClientPlayer player, PlayerModel<?> model, HumanoidArm side,
                                  TangDaoRig.Arm arm, PoseStack poses, MultiBufferSource buffers, int light) {
        boolean right = side == HumanoidArm.RIGHT;
        poses.pushPose();
        poses.translate(arm.pivot.x, arm.pivot.y, arm.pivot.z);
        poses.mulPose(new Quaternionf().setFromNormalized(arm.rotation));
        if (clip != null && sheathTrack != null) {
            float frame = clipTick + Minecraft.getInstance().getFrameTime();
            float w = ease((clip.duration() - frame) / 3) * (clipStart == null ? ease(frame / 2) : 1);
            extendSleeve(poses, arm, right ? 1 : -1, w);
        }
        var skin = player.getSkinTextureLocation();
        (right ? model.rightArm : model.leftArm).render(poses,
                buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
        if (player.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE)) {
            (right ? model.rightSleeve : model.leftSleeve).render(poses,
                    buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
        }
        poses.popPose();
    }

    private static void renderProp(AbstractClientPlayer player, ItemStack stack, TangDaoRig.Prop prop, float scale,
                                   PoseStack poses, MultiBufferSource buffers, int light, boolean sheath) {
        renderProp(player, stack, prop, scale, poses, buffers, light, sheath, false);
    }

    private static void renderProp(AbstractClientPlayer player, ItemStack stack, TangDaoRig.Prop prop, float scale,
                                   PoseStack poses, MultiBufferSource buffers, int light, boolean sheath, boolean firstPerson) {
        poses.pushPose();
        poses.translate(prop.origin.x, prop.origin.y, prop.origin.z);
        poses.mulPose(new Quaternionf().setFromNormalized(prop.rotation));
        poses.scale(scale, scale, scale);
        Vector3f tasselDown = null;
        if (stack.is(ModItems.DIVINE_PUNISHMENT_SWORD.get())
                || !sheath && (stack.is(ModItems.DARK_SOURCE_SWORD.get()) || stack.is(ModItems.ORIGIN_DRAGON_SWORD.get()))) {
            float partial = Minecraft.getInstance().getFrameTime();
            // Player model space uses +Y down. The hand pass uses the camera's pitch.
            var down = firstPerson ? BloodDaoRenderer.viewDown(player.getViewXRot(partial)) : new Vector3f(0, 1, 0);
            tasselDown = prop.rotation.transformTranspose(down);
        }
        renderModel(player, stack, poses, buffers, light, sheath, tasselDown);
        poses.popPose();
    }

    // ------------------------------------------------------------------ test hooks

    /** Name of the clip playing in either view, or null when idle or sheathed. */
    static String playingClip() { return clip == null ? null : clip.name; }

    /** Ticks into the playing clip. */
    static int playingTick() { return clipTick; }

    /** The knife at time t of a clip from its own first key, mirrored for side -1. */
    static TangDaoRig.Prop knifeSample(String name, float t, int side) {
        var c = TangDaoClips.clip(name);
        float[] v = c.sample(t, null, new float[TangDaoClips.WIDTH]);
        if (side < 0) TangDaoRig.mirror(v);
        var knife = new TangDaoRig.Prop();
        TangDaoRig.knife(v, TangDaoClips.rig(), knife);
        return knife;
    }

    static int impactTick(String name) { return TangDaoClips.clip(name).impact; }
    static java.util.List<String> combo() { return TangDaoClips.combo(); }
    static float bladeLength() { return TangDaoClips.rig().bladeScale() * TangDaoClips.rig().tip(); }

    // ------------------------------------------------------------------ third person

    private static boolean isSwordMotion() {
        return clip != null && (clip.attack() || clip.name.equals("inspect") || clip.name.equals("inspect_turn"));
    }

    public static void applyThirdPerson(AbstractClientPlayer player, PlayerModel<?> model) {
        if (!usesTwoHandedGuard(player, model)) return;
        Hold hold = thirdPersonHold(player, model);
        if (owns(player) && isSwordMotion() && TangDaoClips.ready()) {
            float frame = clipTick + Minecraft.getInstance().getFrameTime();
            int side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
            float[] pose = actionPose(frame, scratch);
            if (side < 0) TangDaoRig.mirror(pose);
            var blade = new Vector3f(-pose[TangDaoRig.BLADE], -pose[TangDaoRig.BLADE + 1], pose[TangDaoRig.BLADE + 2]).normalize();
            var rest = guardAxis(side);
            float w = thirdBlend(frame);
            new Quaternionf().slerp(new Quaternionf().rotationTo(rest, blade), w).transform(rest);
            var lead = shoulder(side == 1 ? model.rightArm : model.leftArm);
            var rear = shoulder(side == 1 ? model.leftArm : model.rightArm).fma(GRIP_SPACING, rest);
            // Lift the elbows with the wrist and carry the point across the chest.
            var reach = new Vector3f(-side*.19f, .82f, -.58f)
                    .lerp(new Vector3f(-pose[0]*.52f, -(pose[1]+.22f)*1.85f, -.77f), w);
            hold = thirdPersonHold(lead, rear, rest, reach);
        }
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        aimArm(model.rightArm, right ? hold.lead : hold.rear, right ? .23f : .37f);
        aimArm(model.leftArm, right ? hold.rear : hold.lead, right ? -.37f : -.23f);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
    }

    public static void renderThirdPerson(AbstractClientPlayer player, PlayerModel<?> model, ItemStack stack,
                                         PoseStack poses, MultiBufferSource buffers, int light) {
        HumanoidArm mainSide = player.getMainArm();
        int side = mainSide == HumanoidArm.RIGHT ? 1 : -1;
        var guard = new TangDaoRig.Prop();
        guard.origin.set(palmCenter(model, mainSide));
        Vector3f direction = guardAxis(side);
        if (usesTwoHandedGuard(player, model)) {
            direction.set(guard.origin).sub(palmCenter(model, mainSide.getOpposite()));
            if (direction.lengthSquared() < 1.0e-6f) direction.set(guardAxis(side));
        }
        // The body-space guard has the opposite roll from the first-person scabbard pose.
        float guardRoll = stack.is(ModItems.ORIGIN_DRAGON_SWORD.get()) ? .12f + Mth.PI : .12f;
        guard.rotation.set(facingRotation(direction.normalize(), guardRoll));

        var hip = hipScabbard(model, side);
        var rig = TangDaoClips.rig();
        float scale = rig == null ? 1 : rig.thirdPersonScale();
        if (!owns(player) || clip == null || !TangDaoClips.ready()) {
            renderProp(player, stack, hip, scale, poses, buffers, light, true);
            renderProp(player, stack, guard, scale, poses, buffers, light, false);
            return;
        }
        float frame = clipTick + Minecraft.getInstance().getFrameTime();
        float weight = thirdBlend(frame);
        float[] channels = currentPose(player, frame - clipTick, scratch);
        if (side < 0) TangDaoRig.mirror(channels);
        TangDaoRig.Prop knife = new TangDaoRig.Prop();
        TangDaoRig.knife(channels, rig, knife);
        // During combat the scabbard stays at the hip. Use the same palm
        // anchor for the visible weapon and every sample of its trail.
        TangDaoRig.Prop sheath = isSwordMotion() ? null
                : scabbardAt(channels, side, knife, rig, clip, frame);
        if (sheath != null) {
            hip = thirdPersonProp(sheath, hip, rig, weight * (1 - ease(channels[TangDaoRig.DROP])));
        }
        renderProp(player, stack, hip, scale, poses, buffers, light, true);
        renderProp(player, stack, thirdPersonProp(knife, guard, rig, weight), scale, poses, buffers, light, false);
        if (clip.attack() && !OutsiderShaderCompat.shadowPass()) renderTrail(stack, frame, side, rig, poses, buffers, guard);
    }

    private static float thirdBlend(float frame) {
        return Mth.lerp(ease(frame / 2.5f), thirdBlendFrom, 1) * ease((clip.duration() - frame) / 3);
    }

    private static TangDaoRig.Prop thirdPersonProp(TangDaoRig.Prop authored, TangDaoRig.Prop rest,
                                                   TangDaoClips.Rig rig, float weight) {
        // Rotate camera-space X/Y into Minecraft's body-space axes and place the action in front of the chest.
        if (isSwordMotion()) {
            authored.origin.set(rest.origin);
        } else {
            float cameraToBody = rig.thirdPersonScale() / rig.bladeScale();
            authored.origin.add(0, .55f, 1).mul(-1, -1, 1).mul(cameraToBody).add(0, .45f, -.48f);
            authored.origin.lerp(rest.origin, 1 - weight);
        }
        var rotation = new Quaternionf().rotationZ(Mth.PI).mul(new Quaternionf().setFromNormalized(authored.rotation));
        authored.rotation.set(new Quaternionf().setFromNormalized(rest.rotation).slerp(rotation, weight));
        return authored;
    }

    private static Vector3f palmCenter(PlayerModel<?> model, HumanoidArm side) {
        PoseStack armPose = new PoseStack();
        model.translateToHand(side, armPose);
        // translateToHand also applies the vanilla half-pixel adjustment for slim arms.
        float x = side == HumanoidArm.RIGHT ? -1 / 16f : 1 / 16f;
        return armPose.last().pose().transformPosition(x, TangDaoRig.FIST, 0, new Vector3f());
    }

    public static void renderHipScabbard(AbstractClientPlayer player, PlayerModel<?> model, ItemStack stack,
                                         PoseStack poses, MultiBufferSource buffers, int light) {
        int side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        var rig = TangDaoClips.rig();
        float scale = rig == null ? 1 : rig.thirdPersonScale();
        renderProp(player, stack, hipScabbard(model, side), scale, poses, buffers, light, true);
    }

    private static TangDaoRig.Prop hipScabbard(PlayerModel<?> model, int side) {
        PoseStack torsoPose = new PoseStack();
        model.body.translateAndRotate(torsoPose);
        Matrix4f torso = torsoPose.last().pose();
        var sheath = new TangDaoRig.Prop();
        torso.transformPosition(side*.355f, .656f, -.265f, sheath.origin);
        Vector3f tail = new Vector3f(side*.21f, .25f, .946f).normalize();
        var rotation = new Quaternionf().setFromNormalized(torso).mul(facingRotation(tail, side*.60f));
        sheath.rotation.set(rotation);
        return sheath;
    }

    private static Vector3f guardAxis(float side) {
        return new Vector3f(-side*.89f, -.28f, -.36f).normalize();
    }

    private static Hold thirdPersonHold(AbstractClientPlayer player, PlayerModel<?> model) {
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        float sign = right ? 1 : -1;
        Vector3f blade = guardAxis(sign);
        Vector3f mainShoulder = shoulder(right ? model.rightArm : model.leftArm);
        Vector3f rearShoulder = shoulder(right ? model.leftArm : model.rightArm).fma(GRIP_SPACING, blade);

        return thirdPersonHold(sign, mainShoulder, rearShoulder, blade);
    }

    private static Hold thirdPersonHold(float sign, Vector3f mainShoulder, Vector3f rearShoulder, Vector3f blade) {
        return thirdPersonHold(mainShoulder, rearShoulder, blade, new Vector3f(-sign*.19f, .82f, -.58f));
    }

    private static Hold thirdPersonHold(Vector3f mainShoulder, Vector3f rearShoulder, Vector3f blade, Vector3f downForward) {
        // Intersect the two arm-reach spheres after offsetting the rear shoulder by the grip spacing.
        Vector3f span = new Vector3f(rearShoulder).sub(mainShoulder);
        float spanLength = span.length();
        span.div(spanLength);
        Vector3f lead = new Vector3f(mainShoulder).lerp(rearShoulder, .5f);
        // A lower, offset guard leaves each palm visible on its own part of the handle.
        downForward.fma(-downForward.dot(span), span).normalize();
        float radius = Mth.sqrt(Math.max(0, ARM_TO_PALM*ARM_TO_PALM - spanLength*spanLength*.25f));
        lead.fma(radius, downForward);
        return new Hold(lead, new Vector3f(lead).fma(-GRIP_SPACING, blade));
    }

    private static Vector3f shoulder(ModelPart arm) {
        return new Vector3f(arm.x/16, arm.y/16, arm.z/16);
    }

    private static void aimArm(ModelPart arm, Vector3f palm, float roll) {
        Vector3f angles = armAngles(shoulder(arm), palm, roll);
        arm.xRot = angles.x;
        arm.yRot = angles.y;
        arm.zRot = angles.z;
    }

    private static Vector3f armAngles(Vector3f shoulder, Vector3f palm, float roll) {
        Vector3f axis = new Vector3f(palm).sub(shoulder).normalize();
        float pitch = (float)Math.asin(Mth.clamp(axis.z, -1, 1));
        float tilt = (float)Math.atan2(-axis.x, axis.y);
        return new Quaternionf().rotationZ(tilt).rotateX(pitch).rotateY(roll)
                .getEulerAnglesZYX(new Vector3f());
    }

    private static Quaternionf facingRotation(Vector3f axis, float roll) {
        Vector3f across = new Vector3f(axis).cross(0, 0, 1);
        if (across.lengthSquared() < .001f) across.set(axis).cross(0, 1, 0);
        across.normalize();
        Vector3f face = new Vector3f(across).cross(axis).normalize();
        return new Quaternionf().setFromNormalized(
                new Matrix3f().setColumn(0, across).setColumn(1, axis).setColumn(2, face)).rotateY(roll);
    }

    private static void renderModel(AbstractClientPlayer player, ItemStack stack, PoseStack poses,
                                    MultiBufferSource buffers, int light, boolean sheath, Vector3f tasselDown) {
        if (stack.is(ModItems.DIVINE_PUNISHMENT_SWORD.get())) {
            BlackLacquerDaoModels.render(stack, poses, buffers, light, sheath, tasselDown);
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (stack.is(ModItems.DARK_SOURCE_SWORD.get())) {
            int overlay = OverlayTexture.NO_OVERLAY;
            if (sheath) {
                BloodDaoRenderer.renderScabbard(stack, poses, buffers, light, overlay);
            } else {
                float equip = player == client.player ? BloodDaoRenderer.sweepAge(client.player, client.getFrameTime()) : -1;
                BloodDaoRenderer.renderWeapon(stack, poses, buffers, light, overlay, equip, tasselDown);
            }
            return;
        }
        if (sheath) {
            var model = client.getModelManager().getModel(scabbardModel(stack));
            client.getItemRenderer().render(stack, ItemDisplayContext.NONE, false, poses, buffers,
                    light, OverlayTexture.NO_OVERLAY, model);
        } else if (stack.is(ModItems.ORIGIN_DRAGON_SWORD.get()) && goldenTasselPivot != null) {
            BloodDaoRenderer.renderBaked(GOLDEN_HELD, stack, poses, buffers, light, OverlayTexture.NO_OVERLAY);
            BloodDaoRenderer.renderTassel(GOLDEN_TASSEL, goldenTasselPivot, stack, poses, buffers,
                    light, OverlayTexture.NO_OVERLAY, tasselDown);
        } else {
            client.getItemRenderer().renderStatic(player, stack, ItemDisplayContext.NONE,
                    false, poses, buffers, player.level(), light, OverlayTexture.NO_OVERLAY, player.getId());
        }
    }

    private record Hold(Vector3f lead, Vector3f rear) {}
}
