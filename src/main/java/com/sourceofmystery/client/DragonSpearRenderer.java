package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sourceofmystery.entity.DragonSpear;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Uses the same blade geometry and texture as the weapon held by Dragon Soul. */
public class DragonSpearRenderer extends GeoEntityRenderer<DragonSpear> {
    public DragonSpearRenderer(EntityRendererProvider.Context context) {
        super(context, new DragonSpearModel());
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(DragonSpear spear,float yaw,float partial,PoseStack stack,
                       net.minecraft.client.renderer.MultiBufferSource buffers,int light){
        SoulWake.projectile(spear,stack.last().pose(),buffers,partial);
        if(SoulLance.active==null){super.render(spear,yaw,partial,stack,buffers,light);return;}
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(partial,spear.yRotO,spear.getYRot())+180));
        stack.mulPose(Axis.XP.rotationDegrees(Mth.lerp(partial,spear.xRotO,spear.getXRot())));
        stack.mulPose(Axis.ZP.rotationDegrees(58+(spear.tickCount+partial)*14));
        SoulLance.active.draw(stack.last().pose(),buffers,light,1);
        stack.popPose();
    }

    @Override
    protected void applyRotations(DragonSpear spear, PoseStack stack, float age, float yaw, float partialTick) {
        stack.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(partialTick, spear.yRotO, spear.getYRot()) + 180.0f));
        stack.mulPose(Axis.XP.rotationDegrees(Mth.lerp(partialTick, spear.xRotO, spear.getXRot())));
        if(DragonSoulSkin.active!=null && DragonSoulSkin.active.motion){
            stack.scale(.51f,.51f,.75f);
            stack.translate(-.375/16,-.925/16,-(13.75/.75-.025)/16);
        }
    }
}
