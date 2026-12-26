package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sourceofmystery.cinematic.DivineCGTimeline;
import com.sourceofmystery.mixin.DivinePlayerLayersAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/** Draw a freshly baked vanilla body, while retaining the real player's accessory layers. */
final class DivineCGPlayer {
    /** Hip height in model pixels: the leg pivots, where the torso bends. */
    private static final float HIP_Y=12;
    private PlayerModel<AbstractClientPlayer> model;
    private boolean slim;
    // Local coordinates after the hip transform, sampled from the very pose
    // that draws the hands. The ritual always faces stage -Z.
    Vec3 palm(boolean right){
        if(model==null)return new Vec3(right?.28:-.28,1.25,-.55);
        var arm=right?model.rightArm:model.leftArm;
        float offset=(slim?.5f:1)*(right?-1:1);
        var tip=new Matrix3f().rotationZYX(arm.zRot,arm.yRot,arm.xRot)
                .transform(new Vector3f(offset,slim?8.3f:8.8f,0));
        return new Vec3(-(arm.x+tip.x)/16,1.501-(arm.y+tip.y)/16,(arm.z+tip.z)/16);
    }
    // Both the gaze and the light pass use the same moving point on the hand.
    Vec3 focus(float t){
        var right=palm(true);
        return right.add(0,.29,-.090).lerp(right.lerp(palm(false),.5).add(0,.068,-.04),
                DivineCGTimeline.ramp(t,8.53f,9.02f));
    }
    private void followHands(float t){
        float weight=DivineCGTimeline.ramp(t,8.21f,8.32f)*(1-DivineCGTimeline.ramp(t,9.43f,9.65f));
        if(weight<=0)return;
        var head=model.head;
        Vec3 target=focus(t-.012f);
        // Stage +X is the player's right. Pitch down from eye height without
        // over-rotating the rigid head as the pearl approaches the chest.
        double dx=target.x+head.x/16,dz=target.z-head.z/16;
        float yaw=(float)Math.atan2(dx,-dz);
        float down=(float)Math.atan2(1.74-head.y/16-target.y,Math.hypot(dx,dz));
        head.yRot=Mth.lerp(weight,head.yRot,Mth.clamp(yaw,-.84f,.84f));
        head.xRot=Mth.lerp(weight,head.xRot,Mth.clamp(down,.10f,.67f));
        head.zRot+=.047f*weight*yaw;
    }
    private Object bakedSet;
    private static List<ModelPart> parts(PlayerModel<?> m){return List.of(m.head,m.hat,m.body,m.rightArm,m.leftArm,m.rightLeg,m.leftLeg,m.jacket,m.rightSleeve,m.leftSleeve,m.rightPants,m.leftPants);}
    private record Saved(ModelPart part,net.minecraft.client.model.geom.PartPose pose,float sx,float sy,float sz,boolean visible,boolean skip){
        Saved(ModelPart p){this(p,p.storePose(),p.xScale,p.yScale,p.zScale,p.visible,p.skipDraw);}
        void restore(){part.loadPose(pose);part.xScale=sx;part.yScale=sy;part.zScale=sz;part.visible=visible;part.skipDraw=skip;}
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    void render(PoseStack poses,MultiBufferSource.BufferSource buffers,float t,float partial,ItemStack armor){
        var mc=Minecraft.getInstance();var player=mc.player;if(player==null)return;
        boolean narrow=player.getModelName().equals("slim");
        if(model==null || narrow!=slim || bakedSet!=mc.getEntityModels()){
            slim=narrow;bakedSet=mc.getEntityModels();model=new PlayerModel<>(mc.getEntityModels().bakeLayer(slim?ModelLayers.PLAYER_SLIM:ModelLayers.PLAYER),slim);
        }
        var renderer=(PlayerRenderer)mc.getEntityRenderDispatcher().getSkinMap().get(slim?"slim":"default");
        if(renderer==null)return;
        var original=renderer.getModel();var originals=parts(original);var fresh=parts(model);
        List<Saved> saved=originals.stream().map(Saved::new).toList();
        boolean young=original.young,riding=original.riding,crouching=original.crouching;float attack=original.attackTime;
        var leftPose=original.leftArmPose;var rightPose=original.rightArmPose;
        ItemStack chest=player.getItemBySlot(EquipmentSlot.CHEST);
        try {
            // This is a render-only inventory substitution; no packet or server inventory is changed.
            player.getInventory().armor.set(2,t>=DivineCGTimeline.EQUIP?armor:ItemStack.EMPTY);
            pose(t,player);
            for(int i=0;i<fresh.size();i++){
                originals.get(i).copyFrom(fresh.get(i));originals.get(i).visible=fresh.get(i).visible;originals.get(i).skipDraw=false;
            }
            original.young=false;original.riding=false;original.crouching=false;original.attackTime=0;
            original.leftArmPose=original.rightArmPose=net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY;
            poses.pushPose();
            try {
            poses.mulPose(Axis.YP.rotationDegrees(0)); // Player faces stage -Z (Minecraft yaw 180).
            poses.scale(-1,-1,1);poses.translate(0,-1.501,0);
            var skin=buffers.getBuffer(RenderType.entityCutoutNoCull(player.getSkinTextureLocation()));
            if(t>=12 && t<18.5f && DivineCGTrack.body(t)!=null){
                boolean leggings=!player.getItemBySlot(EquipmentSlot.LEGS).isEmpty();
                DivineStairLeg.draw(poses.last(),skin,model.rightLeg,model.rightPants,original.rightLeg,true,leggings);
                DivineStairLeg.draw(poses.last(),skin,model.leftLeg,model.leftPants,original.leftLeg,false,leggings);
                original.rightPants.copyFrom(original.rightLeg);
                original.leftPants.copyFrom(original.leftLeg);
            }
            model.renderToBuffer(poses,skin,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,1,1,1,1);
            buffers.endBatch();
            for(RenderLayer layer:((DivinePlayerLayersAccess)renderer).som$divineLayers()){
                // MMD body replacement must never replace this scene's vanilla body.
                String name=layer.getClass().getName().toLowerCase(Locale.ROOT);
                if(name.contains("mmdskin") || name.contains("mmd_skin"))continue;
                // The ritual is performed empty-handed; a held item would cut through the poses.
                if(layer instanceof ItemInHandLayer)continue;
                if(layer instanceof DivineBlessingHaloRenderer){
                    // Keep the wearable rings on the actor throughout the turn.
                    DivineBlessingHaloRenderer.cinematic(poses,buffers,t);
                    buffers.endBatch();
                    continue;
                }
                layer.render(poses,buffers,LightTexture.FULL_BRIGHT,player,0,0,partial,t*20,model.head.yRot*Mth.RAD_TO_DEG,model.head.xRot*Mth.RAD_TO_DEG);
                buffers.endBatch();
            }
            } finally {poses.popPose();}
        } finally {
            player.getInventory().armor.set(2,chest);
            saved.forEach(Saved::restore);original.young=young;original.riding=riding;original.crouching=crouching;original.attackTime=attack;
            original.leftArmPose=leftPose;original.rightArmPose=rightPose;
        }
    }
    // Render only our own detached model. Never scale third-party layers or mutate the live player.
    void avatar(PoseStack poses,MultiBufferSource.BufferSource buffers,float t) {
        var mc=Minecraft.getInstance();
        if(model==null||mc.player==null)return;
        float phase=DivineCGTimeline.ramp(t,32.67f,34.04f);
        if(phase<.01f)return;
        float delayed=t-.24f;
        var track=DivineCGTrack.body(delayed);
        pose(delayed,mc.player);
        poses.pushPose();
        try {
            poses.translate(0,2.73+1.03*phase+.085*Mth.sin(t*3),-19.4);
            poses.mulPose(Axis.YP.rotationDegrees(track==null?180:track.values[4]));
            poses.scale(-7,-7,7);
            poses.translate(0,-1.501,0);
            // Keep only the player's own silhouette. No opaque GeoArmor pass,
            // equipment halo, or live inventory access on the second body.
            var skin=DivineEclipse.spirit(mc.player.getSkinTextureLocation(),DivineCGTimeline.realTime(t));
            model.renderToBuffer(poses,buffers.getBuffer(skin),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,
                    1,1,1,phase*.84f);
            buffers.endBatch();
        } finally {poses.popPose();}
    }
    /** Turn the torso about the hip and carry the head and arm pivots with it, so no seam opens at the waist or shoulders. */
    private static void attachToHip(PlayerModel<?> m){
        var turn=new Matrix3f().rotationZYX(m.body.zRot,m.body.yRot,m.body.xRot);var v=new Vector3f();
        for(ModelPart part:new ModelPart[]{m.body,m.head,m.rightArm,m.leftArm}){
            turn.transform(v.set(part.x,part.y-HIP_Y,part.z));part.x=v.x;part.y=v.y+HIP_Y;part.z=v.z;
        }
    }
    private static void rotation(ModelPart part,float[] values,int offset){part.xRot=values[offset];part.yRot=values[offset+1];part.zRot=values[offset+2];}
    private void pose(float t,AbstractClientPlayer p){
        for(var part:parts(model)){part.resetPose();part.xScale=part.yScale=part.zScale=1;part.skipDraw=false;part.visible=true;}
        model.young=model.riding=model.crouching=false;model.attackTime=0;
        var sample=DivineCGTrack.body(t);
        if(sample!=null){
            var v=sample.values;
            rotation(model.head,v,5);rotation(model.body,v,8);rotation(model.rightArm,v,11);rotation(model.leftArm,v,14);rotation(model.rightLeg,v,17);rotation(model.leftLeg,v,20);
            // On the stairs these channels specify ankle targets for DivineStairLeg.
            if(v.length>=25){model.rightLeg.y-=v[23];model.leftLeg.y-=v[24];}
        } else {
            float motion=DivineCGTimeline.walkAmount(t),cycle=(t-12)*Mth.TWO_PI/2.1666667f;
            float breath=Mth.sin(Math.min(t,32)*1.65f);
            model.body.y=.055f*breath;model.body.xRot=.018f*breath+.035f*motion;
            model.rightLeg.xRot=Mth.cos(cycle)*.44f*motion;model.leftLeg.xRot=-model.rightLeg.xRot;
            model.rightLeg.y-=Math.max(0,Mth.sin(cycle))*.65f*motion;
            model.leftLeg.y-=Math.max(0,-Mth.sin(cycle))*.65f*motion;
            // Rigid vanilla legs have no knee; compensate the arc so a stance foot
            // reaches the step rather than letting both feet hover during the stride.
            model.rightLeg.y+=12*(1-Mth.cos(model.rightLeg.xRot));
            model.leftLeg.y+=12*(1-Mth.cos(model.leftLeg.xRot));
            model.rightArm.xRot=-.35f*model.rightLeg.xRot;model.leftArm.xRot=-model.rightArm.xRot;
            model.rightArm.zRot=.045f+.012f*breath;model.leftArm.zRot=-model.rightArm.zRot;
            model.head.xRot=DivineCGTimeline.headPitch(t);model.head.yRot=DivineCGTimeline.headYaw(t);
            float touch=DivineCGTimeline.ramp(t,21,22.3f)*(1-DivineCGTimeline.ramp(t,24.2f,25.3f));
            float inspect=DivineCGTimeline.ramp(t,25.8f,26.7f)*(1-DivineCGTimeline.ramp(t,29,31.5f));
            model.rightArm.xRot=DivineCGTimeline.mix(model.rightArm.xRot,-1.36f+.035f*Mth.sin(t*2),touch);
            model.leftArm.xRot=DivineCGTimeline.mix(model.leftArm.xRot,-1.36f-.035f*Mth.sin(t*2),touch);
            model.rightArm.yRot=-.13f*touch;model.leftArm.yRot=.13f*touch;
            model.rightArm.zRot=DivineCGTimeline.mix(model.rightArm.zRot,.16f,touch);
            model.leftArm.zRot=DivineCGTimeline.mix(model.leftArm.zRot,-.16f,touch);
            model.rightArm.xRot=DivineCGTimeline.mix(model.rightArm.xRot,-.85f,inspect);
            model.leftArm.xRot=DivineCGTimeline.mix(model.leftArm.xRot,-.62f,inspect);
            model.rightArm.zRot+=.28f*inspect;model.leftArm.zRot-=.33f*inspect;
        }
        attachToHip(model);
        followHands(t);
        model.hat.copyFrom(model.head);model.jacket.copyFrom(model.body);model.rightSleeve.copyFrom(model.rightArm);model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);model.leftPants.copyFrom(model.leftLeg);
        model.hat.visible=p.isModelPartShown(PlayerModelPart.HAT);model.jacket.visible=p.isModelPartShown(PlayerModelPart.JACKET);
        model.rightSleeve.visible=p.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE);model.leftSleeve.visible=p.isModelPartShown(PlayerModelPart.LEFT_SLEEVE);
        model.rightPants.visible=p.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG);model.leftPants.visible=p.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG);
    }
}
