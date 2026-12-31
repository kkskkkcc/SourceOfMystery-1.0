package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sourceofmystery.SourceOfMystery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Apparent shadow and a single accretion flow, bent around the far side of the shadow. */
public final class ChaosCoreRenderer extends BlockEntityWithoutLevelRenderer {
    private static final RenderType SHADOW = layer("chaos_horizon");
    private static final RenderType FLOW = layer("chaos_flow");
    private static final int SEGMENTS = 96;
    private static final float[] BANDS = {0,.08f,.16f,.26f,.4f,.6f,.8f,1};
    private static final float[] X = new float[SEGMENTS], Y = new float[SEGMENTS];

    static {
        for (int i=0; i<SEGMENTS; i++) {
            X[i]=Mth.cos(i*Mth.TWO_PI/SEGMENTS);
            Y[i]=Mth.sin(i*Mth.TWO_PI/SEGMENTS);
        }
    }

    private static RenderType layer(String name) {
        return RenderType.entityTranslucentEmissive(
                new ResourceLocation(SourceOfMystery.MOD_ID, "textures/effect/"+name+".png"));
    }

    public ChaosCoreRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),Minecraft.getInstance().getEntityModels());
    }

    @Override public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poses,
                                       MultiBufferSource buffers, int light, int overlay) {
        var mc=Minecraft.getInstance();
        float time=mc.level==null ? 0 : (mc.level.getGameTime()%160+mc.getFrameTime())/160f;
        float phase=time*Mth.TWO_PI;
        poses.pushPose();
        poses.translate(.5,.5+.038*Mth.sin(phase*2),.5);
        // The silhouette of a black hole stays circular even as the hand turns.
        poses.mulPose(poses.last().pose().getUnnormalizedRotation(new Quaternionf()).conjugate());
        float size=.58f+.007f*Mth.sin(phase*2);
        poses.scale(size,size,size);
        poses.mulPose(Axis.ZP.rotation(.245f+.06f*Mth.sin(phase)));
        poses.pushPose();
        poses.mulPose(Axis.ZP.rotation(-phase));
        var horizon=buffers.getBuffer(SHADOW);
        var m=poses.last().pose();
        point(horizon,m,-2,-2,0,1,255);
        point(horizon,m, 2,-2,1,1,255);
        point(horizon,m, 2, 2,1,0,255);
        point(horizon,m,-2, 2,0,0,255);
        poses.popPose();

        var flow=buffers.getBuffer(FLOW);
        m=poses.last().pose();
        float pitch=.195f+.037f*Mth.cos(phase);
        for (int i=0; i<SEGMENTS; i++) {
            for (int j=1; j<BANDS.length; j++) {
                float v0=BANDS[j-1],v1=BANDS[j];
                stream(flow,m,i,  v0,pitch,time);
                stream(flow,m,i,  v1,pitch,time);
                stream(flow,m,i+1,v1,pitch,time);
                stream(flow,m,i+1,v0,pitch,time);
            }
        }
        poses.popPose();
    }

    private static void stream(VertexConsumer out,Matrix4f m,int i,float v,float pitch,float time) {
        int index=i%SEGMENTS;
        float r=1.025f+1.525f*v;
        float x=X[index]*r, y=Y[index]*r*pitch;
        if (Y[index]>0) {
            // Project the back of the disc over the rim. Rays near the axis bend most.
            float impact=1.01f+.21f*v;
            float delta=impact*impact-x*x;
            float blur=.14f*Y[index];
            y=Mth.sqrt(y*y+.5f*(delta+Mth.sqrt(delta*delta+blur*blur)));
        }
        float u=(float)i/SEGMENTS+time+.032f*Mth.sin(time*Mth.TWO_PI+v*5);
        point(out,m,x,y,u,.002f+.996f*v,(int)(220-32*X[index]));
    }

    private static void point(VertexConsumer out,Matrix4f m,float x,float y,float u,float v,int alpha) {
        out.vertex(m,x,y,0).color(255,255,255,alpha).uv(u,v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0,1,0).endVertex();
    }
}
