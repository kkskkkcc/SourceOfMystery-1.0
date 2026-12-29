package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import software.bernie.geckolib.cache.object.GeoBone;
import com.mojang.math.Axis;
import com.sourceofmystery.entity.DragonSoulBoss;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * 末地城龙魂 的 GeckoLib 渲染器。高速冲刺 / 瞬移时在身后画出半透明的紫色残影（用当前姿势在过去的位置重画模型）。
 */
public class DragonSoulRenderer extends GeoEntityRenderer<DragonSoulBoss> {

    public DragonSoulRenderer(EntityRendererProvider.Context context) {
        super(context, new DragonSoulModel());
        this.shadowRadius = 1.0F;
    }

    @Override
    public void renderCubesOfBone(PoseStack stack, GeoBone bone, VertexConsumer consumer, int light, int overlay,
                                  float red, float green, float blue, float alpha) {
        var skin=DragonSoulSkin.active;
        if(skin==null){
            super.renderCubesOfBone(stack,bone,consumer,light,overlay,red,green,blue,alpha);
        }else{
            skin.capture(bone,stack.last().pose());
        }
    }

    private void drawSoul(DragonSoulSkin skin,MultiBufferSource buffers,DragonSoulBoss entity,int light,float partial,float alpha,org.joml.Matrix4f ghostView){
        skin.draw(buffers,light,entity,partial,alpha,ghostView);
        if(skin.spear==null || skin.spear.isHidden() || skin.spear.getScaleX()<.01f)return;
        if(SoulLance.active!=null){
            SoulLance.active.draw(skin.gripFrame,buffers,light,alpha);
            return;
        }
        PoseStack held=new PoseStack();
        held.last().pose().set(skin.weapon);
        skin.weapon.normal(held.last().normal());
        var texture=getTextureLocation(entity);
        var type=alpha<1?RenderType.entityTranslucent(texture):RenderType.entityCutoutNoCull(texture);
        int weaponLight=LightTexture.pack(Math.max(9,LightTexture.block(light)),LightTexture.sky(light));
        super.renderCubesOfBone(held,skin.spear,buffers.getBuffer(type),weaponLight,OverlayTexture.NO_OVERLAY,1,1,1,alpha);
    }

    @Override
    public void render(DragonSoulBoss entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        var skin=DragonSoulSkin.active;
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        if(skin!=null && !entity.isInvisible()){
            drawSoul(skin,bufferSource,entity,packedLight,partialTick,1,null);
            SoulWake.draw(entity,skin,poseStack.last().pose(),bufferSource,partialTick);
        }
        if (entity.afterimages.isEmpty() || entity.isInvisible()) {
            return;
        }
        Vec3 current = entity.getPosition(partialTick);
        float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        float now = entity.tickCount + partialTick;
        if(skin!=null)skin.prepareGhosts(poseStack.last().pose());
        RenderType type = skin==null?RenderType.entityTranslucent(getTextureLocation(entity)):null;
        BakedGeoModel model = skin==null?getGeoModel().getBakedModel(getGeoModel().getModelResource(entity)):null;
        int stride=skin==null?1:Math.max(1,(entity.afterimages.size()+1)/2);
        int sample=0;
        for (DragonSoulBoss.Afterimage ghost : entity.afterimages) {
            if(sample++%stride!=0)continue;
            float age = now - ghost.born();
            if (age < 0 || age >= DragonSoulBoss.AFTERIMAGE_LIFE) {
                continue;
            }
            float alpha = 0.45f * (1 - age / DragonSoulBoss.AFTERIMAGE_LIFE);
            poseStack.pushPose();
            poseStack.translate(ghost.x() - current.x, ghost.y() - current.y, ghost.z() - current.z);
            // actuallyRender 会再按当前身体朝向旋转，这里补上残影与当前朝向的差
            poseStack.mulPose(Axis.YP.rotationDegrees(bodyYaw - ghost.yaw()));
            if(skin!=null)drawSoul(skin,bufferSource,entity,packedLight,partialTick,alpha,poseStack.last().pose());
            else{
                this.animatable = entity;
                reRender(model, poseStack, bufferSource, entity, type, bufferSource.getBuffer(type), partialTick,
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0.7f, 0.5f, 1.0f, alpha);
            }
            poseStack.popPose();
        }
        this.animatable = null;
    }
}
