package com.sourceofmystery.client.gear;

import com.sourceofmystery.SourceOfMystery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraftforge.fml.ModList;
import org.joml.Matrix4f;

import java.lang.reflect.Field;
import java.util.Arrays;

/** Optional adapter for the jointed player model in Smooth Player Animations. */
final class SpaArmorPose {
    private static final String CLIENT_PACKAGE = "com.huaxiaosheng.spapacks.client.";
    private static final String[] REQUIRED_JOINTS = {
            "head", "torso", "torso_mid", "torso_upper", "right_arm", "right_arm_lower_def",
            "left_arm", "left_arm_lower_def", "right_leg", "right_leg_lower_def", "left_leg", "left_leg_lower_def"
    };
    private static final Access ACCESS = findAccess();

    private SpaArmorPose() {}

    static Matrix4f[] current(AbstractClientPlayer player) {
        if (ACCESS == null || !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player)
                instanceof PlayerRenderer renderer) || !ACCESS.shown.getDeclaringClass().isInstance(renderer.getModel())) {
            return null;
        }
        try {
            Object frame = ACCESS.shown.get(renderer.getModel());
            // The model is shared by all players with the same skin type.
            if (frame == null || ACCESS.posing.get(frame) != player || !ACCESS.custom.getBoolean(frame)) return null;
            Matrix4f[] matrices = (Matrix4f[]) ACCESS.matrices.get(frame);
            return matrices != null && matrices.length == REQUIRED_JOINTS.length ? matrices : null;
        } catch (IllegalAccessException exception) {
            return null;
        }
    }

    private static Access findAccess() {
        if (!ModList.get().isLoaded("spa_packs")) return null;
        try {
            Class<?> model = Class.forName(CLIENT_PACKAGE + "RigPlayerModel");
            Field shown = field(model, "shown");
            Class<?> frame = shown.getType();
            Field posing = field(frame, "posing");
            Field custom = field(frame, "custom");
            Field matrices = field(frame, "bendMatrices");
            Class<?> bend = Class.forName(CLIENT_PACKAGE + "RigBend");
            if (posing.getType() != AbstractClientPlayer.class || custom.getType() != boolean.class
                    || matrices.getType() != Matrix4f[].class
                    || !Arrays.equals(REQUIRED_JOINTS, (String[]) field(bend, "BONES").get(null))) {
                throw new NoSuchFieldException("Unrecognized joint layout");
            }
            return new Access(shown, posing, custom, matrices);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            SourceOfMystery.LOGGER.warn("Smooth Player Animations armor pose is unavailable: {}", exception.toString());
            return null;
        }
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private record Access(Field shown, Field posing, Field custom, Field matrices) {}
}
