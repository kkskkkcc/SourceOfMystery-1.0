package com.sourceofmystery.client.gear;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sourceofmystery.item.MysteryChestplateItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

/** Deforms the base armor and its GeckoLib layers with the same player joints. */
public abstract class JointedChestplateRenderer<T extends MysteryChestplateItem> extends GeoArmorRenderer<T> {
    private static final int TORSO = 1;
    private static final int RIGHT_ARM = 4;
    private static final int RIGHT_LEG = 8;
    private static final float PIXELS_PER_BLOCK = 16;
    // The SPA rig is offset .001 model blocks from Minecraft's rest origin.
    private static final float REST_OFFSET_PIXELS = .016f;
    private Skin skin;
    private int joint = -1;

    protected JointedChestplateRenderer(GeoModel<T> model) {
        super(model);
    }

    @Override
    public void renderToBuffer(PoseStack poses, VertexConsumer vertices, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        Matrix4f[] palette = getCurrentEntity() instanceof AbstractClientPlayer player ? SpaArmorPose.current(player) : null;
        Skin previous = skin;
        skin = palette == null ? null : new Skin(palette, poses.last());
        try {
            super.renderToBuffer(poses, vertices, light, overlay, red, green, blue, alpha);
        } finally {
            skin = previous;
        }
    }

    @Override
    protected void applyBaseTransformations(HumanoidModel<?> baseModel) {
        if (skin == null) {
            super.applyBaseTransformations(baseModel);
            return;
        }
        resetToRest(getHeadBone());
        resetToRest(getBodyBone());
        resetToRest(getRightArmBone());
        resetToRest(getLeftArmBone());
        resetToRest(getRightLegBone());
        resetToRest(getLeftLegBone());
    }

    private void resetToRest(GeoBone bone) {
        if (bone == null) return;
        var rest = bone.getInitialSnapshot();
        bone.updatePosition(rest.getOffsetX(), rest.getOffsetY(), rest.getOffsetZ());
        bone.updateRotation(rest.getRotX(), rest.getRotY(), rest.getRotZ());
    }

    @Override
    public void renderCubesOfBone(PoseStack poses, GeoBone bone, VertexConsumer vertices, int light, int overlay,
                                  float red, float green, float blue, float alpha) {
        int previous = joint;
        if (skin != null) {
            GeoBone root = bone;
            while (root.getParent() != null) root = root.getParent();
            joint = switch (root.getName()) {
                case "armorHead" -> 0;
                case "armorBody" -> TORSO;
                case "armorRightArm" -> RIGHT_ARM;
                case "armorLeftArm" -> RIGHT_ARM + 2;
                case "armorRightLeg" -> RIGHT_LEG;
                case "armorLeftLeg" -> RIGHT_LEG + 2;
                default -> -1;
            };
        }
        try {
            super.renderCubesOfBone(poses, bone, vertices, light, overlay, red, green, blue, alpha);
        } finally {
            joint = previous;
        }
    }

    @Override
    public void createVerticesOfQuad(GeoQuad quad, Matrix4f cubePose, Vector3f normal, VertexConsumer vertices,
                                     int light, int overlay, float red, float green, float blue, float alpha) {
        if (skin == null || joint < 0 || quad.vertices().length != 4) {
            super.createVerticesOfQuad(quad, cubePose, normal, vertices, light, overlay, red, green, blue, alpha);
            return;
        }
        GeoVertex[] corners = quad.vertices();
        skin.cubeToRest.set(skin.viewToRest).mul(cubePose);
        for (int i = 0; i < corners.length; i++) {
            skin.cubeToRest.transformPosition(corners[i].position(), skin.corners[i]);
        }
        skin.viewToRestNormal.transform(normal, skin.restNormal);
        // Subdivide the long edges so broad plates can follow the elbow or spine arc.
        float along01 = skin.verticalSpan(0, 1, 3, 2);
        float along12 = skin.verticalSpan(1, 2, 0, 3);
        int start = along01 >= along12 ? 0 : 1;
        int segments = joint == 0 ? 1 : Math.max(1, Mth.ceil(Math.max(along01, along12) * 8));
        for (int segment = 0; segment < segments; segment++) {
            float from = (float) segment / segments;
            float to = (float) (segment + 1) / segments;
            emit(corners, start, (start + 1) % 4, from, vertices, light, overlay, red, green, blue, alpha);
            emit(corners, start, (start + 1) % 4, to, vertices, light, overlay, red, green, blue, alpha);
            emit(corners, (start + 3) % 4, (start + 2) % 4, to, vertices, light, overlay, red, green, blue, alpha);
            emit(corners, (start + 3) % 4, (start + 2) % 4, from, vertices, light, overlay, red, green, blue, alpha);
        }
    }

    private void emit(GeoVertex[] corners, int a, int b, float fraction, VertexConsumer vertices,
                      int light, int overlay, float red, float green, float blue, float alpha) {
        Vector3f rest = skin.corners[a].lerp(skin.corners[b], fraction, skin.restPosition);
        float y = rest.y * PIXELS_PER_BLOCK - REST_OFFSET_PIXELS;
        int upper = joint;
        float blend = 0;
        if (joint == TORSO) {
            upper = y < 6 ? TORSO + 2 : TORSO + 1;
            blend = smooth((y - (y < 6 ? 2 : 6)) / 4);
        } else if (joint >= RIGHT_ARM) {
            float hinge = joint < RIGHT_LEG ? 6 : 18;
            blend = smooth((y - hinge + 1.5f) / 3);
        }
        int lower = joint == TORSO ? upper - 1 : upper + 1;
        skin.transform(upper, lower, blend);
        Vector3f p = skin.position;
        Vector3f n = skin.normal;
        vertices.vertex(p.x, p.y, p.z, red, green, blue, alpha,
                Mth.lerp(fraction, corners[a].texU(), corners[b].texU()),
                Mth.lerp(fraction, corners[a].texV(), corners[b].texV()),
                overlay, light, n.x, n.y, n.z);
    }

    private static float smooth(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static final class Skin {
        final Matrix4f[] joints;
        final Matrix4f restToView;
        final Matrix4f viewToRest;
        final Matrix3f restToViewNormal;
        final Matrix3f viewToRestNormal;
        final Matrix4f cubeToRest = new Matrix4f();
        final Vector3f[] corners = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
        final Vector3f restPosition = new Vector3f();
        final Vector3f restNormal = new Vector3f();
        final Vector3f position = new Vector3f();
        final Vector3f normal = new Vector3f();
        final Vector3f other = new Vector3f();

        Skin(Matrix4f[] joints, PoseStack.Pose view) {
            this.joints = joints;
            restToView = new Matrix4f(view.pose());
            viewToRest = new Matrix4f(restToView).invert();
            restToViewNormal = new Matrix3f(view.normal());
            viewToRestNormal = new Matrix3f(restToViewNormal).invert();
        }

        float verticalSpan(int a, int b, int c, int d) {
            return Math.max(Math.abs(corners[a].y - corners[b].y), Math.abs(corners[c].y - corners[d].y));
        }

        void transform(int from, int to, float blend) {
            joints[from].transformPosition(restPosition, position);
            joints[from].transformDirection(restNormal, normal);
            if (blend > 0) {
                position.lerp(joints[to].transformPosition(restPosition, other), blend);
                normal.lerp(joints[to].transformDirection(restNormal, other), blend);
            }
            restToView.transformPosition(position);
            restToViewNormal.transform(normal).normalize();
        }
    }
}
