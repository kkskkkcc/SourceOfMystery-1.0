package com.sourceofmystery.client;

import com.google.gson.JsonParseException;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.item.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.ModelEvent;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.DataInputStream;
import java.io.IOException;

/** Baked OBJ surfaces with animated, full-bright details in the same prop coordinates. */
public final class BloodDaoRenderer extends BlockEntityWithoutLevelRenderer {
    static final ResourceLocation SCABBARD = id("item/dark_source_dao_scabbard");
    private static final ResourceLocation HANDLE = id("item/dark_source_dao");
    private static final ResourceLocation CRYSTAL = id("item/dark_source_dao_crystal");
    private static final ResourceLocation TASSEL = id("item/dark_source_dao_tassel");
    private static final ResourceLocation WHITE = id("textures/entity/outsider/white.png");
    static final int FLOW_TICKS = 80; // The reference's 64-frame loop was authored at 16 fps.
    static final int SWEEP_TICKS = 17;
    private static final Face[] EMPTY = {};
    private static Face[] weaponLights = EMPTY;
    private static Face[] sheathLights = EMPTY;
    private static Vector3f tasselPivot;
    private static LocalPlayer holder;
    private static int selectedSlot = -1;
    private static int selectedAt;

    public BloodDaoRenderer(Minecraft client) {
        super(client.getBlockEntityRenderDispatcher(), client.getEntityModels());
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(SourceOfMystery.MOD_ID, path);
    }

    static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(HANDLE);
        event.register(CRYSTAL);
        event.register(SCABBARD);
        event.register(TASSEL);
    }

    static void reload(ResourceManager resources) {
        weaponLights = load(resources, id("meshes/item/dark_source_dao.bin"));
        sheathLights = load(resources, id("meshes/item/dark_source_dao_scabbard.bin"));
        tasselPivot = loadTasselPivot(resources, TASSEL);
    }

    static Vector3f loadTasselPivot(ResourceManager resources, ResourceLocation model) {
        ResourceLocation definition = model.withPath(path -> "models/" + path + ".json");
        try (var reader = resources.openAsReader(definition)) {
            var values = GsonHelper.getAsJsonArray(GsonHelper.parse(reader), "tassel_pivot");
            if (values.size() != 3) throw new JsonParseException("Expected three tassel pivot coordinates");
            var pivot = new Vector3f(values.get(0).getAsFloat(), values.get(1).getAsFloat(), values.get(2).getAsFloat());
            if (!pivot.isFinite()) throw new JsonParseException("Non-finite tassel pivot");
            return pivot;
        } catch (IOException | JsonParseException | IllegalStateException | NumberFormatException error) {
            SourceOfMystery.LOGGER.error("Unable to load the tassel pivot for {}", model, error);
            return null;
        }
    }

    private static Face[] load(ResourceManager resources, ResourceLocation name) {
        try (var input = new DataInputStream(resources.open(name))) {
            int count = input.readInt();
            if (count < 1 || count > 50_000) throw new IOException("invalid face count " + count);
            Face[] faces = new Face[count];
            for (int i = 0; i < count; i++) {
                int material = input.readUnsignedByte();
                if (material > 6) throw new IOException("invalid light material " + material);
                float[] points = new float[9];
                for (int j = 0; j < points.length; j++) {
                    points[j] = input.readFloat();
                    if (!Float.isFinite(points[j])) throw new IOException("non-finite vertex");
                }
                faces[i] = new Face(material, points);
            }
            if (input.read() != -1) throw new IOException("unexpected trailing data");
            return faces;
        } catch (IOException error) {
            SourceOfMystery.LOGGER.error("Unable to load blood-crystal lights {}", name, error);
            return EMPTY;
        }
    }

    /** Track real hotbar selection across camera, offhand and attack animation changes. */
    static void updateSelection(LocalPlayer player) {
        if (player == null || !player.getMainHandItem().is(ModItems.DARK_SOURCE_SWORD.get())) {
            holder = null;
            selectedSlot = -1;
            return;
        }
        int slot = player.getInventory().selected;
        if (holder != player || selectedSlot != slot) {
            holder = player;
            selectedSlot = slot;
            selectedAt = player.tickCount;
        }
    }

    static float sweepAge(LocalPlayer player, float partialTick) {
        if (player == null || player != holder || selectedSlot != player.getInventory().selected
                || !player.getMainHandItem().is(ModItems.DARK_SOURCE_SWORD.get())) return -1;
        float age = player.tickCount - selectedAt + partialTick;
        return age >= 0 && age < SWEEP_TICKS ? age : -1;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poses,
                             MultiBufferSource buffers, int light, int overlay) {
        var client = Minecraft.getInstance();
        var player = client.player;
        boolean firstPerson = context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        boolean held = firstPerson || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        float equip = held && player != null && stack == player.getMainHandItem()
                ? sweepAge(player, client.getFrameTime()) : -1;
        // ItemRenderer has already centered the custom item; the nested OBJ pass centers itself.
        poses.pushPose();
        poses.translate(.5, .5, .5);
        Vector3f tasselDown = null;
        if (held) {
            var down = firstPerson && player != null ? viewDown(player.getViewXRot(client.getFrameTime())) : new Vector3f(0, -1, 0);
            tasselDown = new Matrix3f(poses.last().pose()).invert().transform(down);
        }
        renderWeapon(stack, poses, buffers, light, overlay, equip, tasselDown);
        poses.popPose();
    }

    static Vector3f viewDown(float pitchDegrees) {
        float pitch = pitchDegrees * Mth.DEG_TO_RAD;
        return new Vector3f(0, -Mth.cos(pitch), -Mth.sin(pitch));
    }

    static void renderWeapon(ItemStack stack, PoseStack poses, MultiBufferSource buffers, int light,
                             int overlay, float equip, Vector3f tasselDown) {
        renderBaked(HANDLE, stack, poses, buffers, light, overlay);
        renderTassel(TASSEL, tasselPivot, stack, poses, buffers, light, overlay, tasselDown);
        renderBaked(CRYSTAL, stack, poses, buffers, light, overlay);
        renderLights(weaponLights, poses, buffers, equip);
    }

    static void renderTassel(ResourceLocation model, Vector3f pivot, ItemStack stack, PoseStack poses,
                             MultiBufferSource buffers, int light, int overlay, Vector3f down) {
        if (pivot == null) return;
        poses.pushPose();
        if (down != null && down.isFinite() && down.lengthSquared() > 1e-6f) {
            down.normalize();
            // Exported +X points down the tassel. Keep its axis vertical and use the blade for its roll.
            var along = new Vector3f(0, 1, 0).fma(-down.y, down);
            if (along.lengthSquared() < .001f) along.set(0, 0, 1).fma(-down.z, down);
            along.normalize();
            var basis = new Matrix3f().setColumn(0, down).setColumn(1, along)
                    .setColumn(2, new Vector3f(down).cross(along));
            poses.translate(pivot.x, pivot.y, pivot.z);
            poses.mulPose(new Quaternionf().setFromNormalized(basis));
            poses.translate(-pivot.x, -pivot.y, -pivot.z);
        }
        renderBaked(model, stack, poses, buffers, light, overlay);
        poses.popPose();
    }

    static void renderScabbard(ItemStack stack, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        renderBaked(SCABBARD, stack, poses, buffers, light, overlay);
        renderLights(sheathLights, poses, buffers, -1);
    }

    static void renderBaked(ResourceLocation name, ItemStack stack, PoseStack poses,
                                    MultiBufferSource buffers, int light, int overlay) {
        var client = Minecraft.getInstance();
        client.getItemRenderer().render(stack, ItemDisplayContext.NONE, false, poses, buffers, light, overlay,
                client.getModelManager().getModel(name));
    }

    private static void renderLights(Face[] mesh, PoseStack poses, MultiBufferSource buffers, float equip) {
        if (mesh.length == 0 || OutsiderShaderCompat.shadowPass()) return;
        var client = Minecraft.getInstance();
        float cycle = client.level == null ? 0 : (client.level.getGameTime() % FLOW_TICKS + client.getFrameTime()) / FLOW_TICKS;
        var vertices = buffers.getBuffer(RenderType.entityTranslucentEmissive(WHITE));
        var pose = poses.last();
        for (Face face : mesh) {
            int material = face.material;
            if (material == 0 && equip < 0) continue;
            float a = brightness(face, 0, cycle, equip);
            float b = brightness(face, 3, cycle, equip);
            float c = brightness(face, 6, cycle, equip);
            if (a + b + c <= 0) continue;
            emit(vertices, pose, face, 0, a);
            emit(vertices, pose, face, 3, b);
            emit(vertices, pose, face, 6, c);
            emit(vertices, pose, face, 6, c);
        }
    }

    private static float brightness(Face face, int offset, float cycle, float equip) {
        float y = face.points[offset + 1];
        return switch (face.material) {
            case 0 -> sweepBrightness(face.points[offset], y, equip);
            case 1 -> flow(y, cycle, .83f, .48f);
            case 2 -> flow(y, cycle, .43f, .22f);
            case 3 -> .67f;
            case 4 -> .91f;
            case 5 -> 1;
            case 6 -> .82f;
            default -> 0;
        };
    }

    static float flow(float along, float cycle, float frequency, float resting) {
        // The Blender drivers sample source X, which points from the blade back to the grip.
        float wave = .5f + .5f * Mth.cos((-along / .1716f * frequency - cycle) * Mth.TWO_PI);
        float square = wave * wave;
        float fourth = square * square;
        return Mth.lerp(fourth * fourth * fourth, resting, 1);
    }

    static float sweepBrightness(float across, float along, float age) {
        if (age < 0 || age >= SWEEP_TICKS) return 0;
        // Keep the flash near the guard while the game seats the blade, then sweep out to the tip.
        float fraction = age / SWEEP_TICKS;
        float center = Mth.lerp(fraction * fraction, .095f, 1.94f);
        float distance = Math.abs(along - across * .36f - center);
        float broad = Math.max(0, 1 - distance / .19f);
        float core = Math.max(0, 1 - distance / .062f);
        return Math.min(1, (SWEEP_TICKS - age) / 1.25f) * (.42f * broad + .58f * core);
    }

    private static void emit(VertexConsumer out, PoseStack.Pose pose, Face face, int at, float strength) {
        int red = switch (face.material) {
            case 3 -> 123;
            case 4 -> 207;
            default -> 255;
        };
        int green = face.material >= 3 ? switch (face.material) {
            case 3 -> 3;
            case 4 -> 15;
            case 5 -> 73;
            default -> 8;
        } : (int) Mth.lerp(strength * strength, 4, face.material == 0 ? 150 : 102);
        out.vertex(pose.pose(), face.points[at], face.points[at + 1], face.points[at + 2])
                .color(red, green, green / 2 + 8, Math.round(strength * 255))
                .uv(.5f, .5f).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(), 0, 0, 1).endVertex();
    }

    private record Face(int material, float[] points) {}
}
