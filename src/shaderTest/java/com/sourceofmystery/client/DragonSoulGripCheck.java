package com.sourceofmystery.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Standalone check against the baked motion table. Does not need a game or model assets. */
public final class DragonSoulGripCheck {
    private static void require(boolean ok, String detail, float tick) {
        if (!ok) throw new AssertionError(detail + " at tick " + tick);
    }

    private static void checkRest(DragonSoulPose rig, String mode, float tick) {
        boolean sign = mode.equals("hover");
        // The blade is at negative shaft distance. In model space +X is screen left.
        require(rig.axis.x < 0, "blade side", tick);
        if (!sign) {
            require(rig.axis.y < -.80f && rig.axis.x < -.12f, "combat blade must point up and left", tick);
            require(rig.grip.z < -2 && rig.grip.x > 6 && rig.grip.y > 23, "combat grip must be forward", tick);
            return;
        }
        require(Math.abs(rig.axis.y - Math.sqrt(.5)) < .001, "inclination", tick);
        Vector3f shoulder = rig.joints.get("RightArm").transformPosition(2.411f,30.978f,.712f,new Vector3f());
        Vector3f elbow = rig.joints.get("RightArm").transformPosition(6.732f,27.71f,1.007f,new Vector3f());
        Vector3f wrist = rig.joints.get("RightForeArm").transformPosition(10.542f,24.814f,.851f,new Vector3f());
        Vector3f upper = elbow.sub(shoulder,new Vector3f()).normalize();
        Vector3f lower = wrist.sub(elbow,new Vector3f()).normalize();
        require(upper.y < -.84f && lower.dot(upper) > .85f, "raised or folded elbow", tick);
        require(rig.grip.y > 20 && rig.grip.y < 23 && rig.grip.x > 5 && rig.grip.x < 7.5
                && rig.grip.z > 0 && rig.grip.z < 7, "grip outside right hip", tick);
    }

    public static void main(String[] args) throws Exception {
        Path file = Path.of("src/main/resources/assets/sourceofmystery/animations/entity/coralie.animation.bin");
        DragonSoulMotion motion;
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            motion = new DragonSoulMotion(in);
        }
        var rig = new DragonSoulPose();
        for (String first : new String[]{"hover","stance"}) {
            String second = first.equals("hover") ? "stance" : "hover";
            for (int phase=0; phase<192; phase+=4) {
                var player = motion.new Player();
                var previous = new Quaternionf();
                for (int i=-1; i<=384; i++) {
                    float tick = phase + i/16f;
                    player.update(tick, i<0 ? first : second, null, 0, 0);
                    player.apply(rig);
                    rig.solve(tick);
                    require(Math.abs(rig.gripOffset-13)<.001f, "shaft slipped", tick);
                    Quaternionf hand = rig.joints.get("RightHand").getNormalizedRotation(new Quaternionf()).normalize();
                    Quaternionf forearm = rig.joints.get("RightForeArm").getNormalizedRotation(new Quaternionf()).normalize();
                    require(Math.abs(hand.dot(forearm)) >= Math.cos(Math.toRadians(43.1)/2), "wrist limit", tick);
                    if (i>=0) require(Math.abs(hand.dot(previous)) > Math.cos(Math.toRadians(5)/2), "hand snap", tick);
                    previous.set(hand);
                    if (i<0 || i==384) checkRest(rig, i<0 ? first : second, tick);
                }
            }
        }
        System.out.println("PASS Dragon Soul grip and both guard transitions");
    }
}
