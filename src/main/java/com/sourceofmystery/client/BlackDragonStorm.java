package com.sourceofmystery.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;

/** Transient world effects only. No particles, entities, chunk lookups or block writes. */
final class BlackDragonStorm {
    static ShaderInstance shader;
    private static final int[][] FACES={{0,4,6,2},{1,3,7,5},{0,1,5,4},{2,6,7,3},{0,2,3,1},{4,5,7,6}};
    private static final float[] SHADE={.64f,.85f,.41f,1,.56f,.75f};

    private static double effects(){return Minecraft.getInstance().options.screenEffectScale().get();}

    // Draw at the far plane with depth testing. The clouds stay behind the island and pillars.
    static void sky(Camera camera,float t,Vec3 radial,Vec3 ground,Vec3 dragon){
        if(shader==null)return;
        float cover=(float)pulse(t,RETURN,QUAKE+15,DIVE+8,IMPACT+14);
        if(cover<=0)return;
        Vec3 focus=radial.scale(90).add(0,ground.y+32,0);
        if(dragon!=null)focus=focus.lerp(dragon.add(0,14,0),ease(t,RELEASE,SPIRAL+12));
        Vec3 dir=focus.subtract(camera.getPosition()).normalize();
        var proj=RenderSystem.getProjectionMatrix();
        Vector3f look=camera.getLookVector(),right=camera.getLeftVector(),up=camera.getUpVector();
        var old=RenderSystem.getShader();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try{
            RenderSystem.setShader(()->shader);
            shader.safeGetUniform("Forward").set(look.x(),look.y(),look.z());
            shader.safeGetUniform("Right").set(-right.x()/proj.m00(),-right.y()/proj.m00(),-right.z()/proj.m00());
            shader.safeGetUniform("Up").set(up.x()/proj.m11(),up.y()/proj.m11(),up.z()/proj.m11());
            shader.safeGetUniform("Center").set((float)dir.x,(float)dir.y,(float)dir.z);
            float flash=(float)(pulse(t,QUAKE+9,QUAKE+10,QUAKE+11,QUAKE+18)
                    +pulse(t,LOCK+9,LOCK+10,LOCK+11,LOCK+20)
                    +pulse(t,RISE+2,RISE+4,RISE+5,RISE+13)
                    +pulse(t,SPIRAL-5,SPIRAL-3,SPIRAL-2,SPIRAL+5)
                    +pulse(t,DIVE-22,DIVE-20,DIVE-19,DIVE-9));
            shader.safeGetUniform("Storm").set((t-RETURN)/20f,cover,(float)(flash*effects()),(float)ease(t,QUAKE,RISE+24));
            var b=Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
            b.vertex(-1,-1,0).endVertex();b.vertex(1,-1,0).endVertex();
            b.vertex(1,1,0).endVertex();b.vertex(-1,1,0).endVertex();
            BufferUploader.drawWithShader(b.end());
        }finally{
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.setShader(()->old);
        }
    }
    static void lens(GuiGraphics g,int w,int h,float t,double facing){
        double fx=effects();
        double shade=pulse(t,RETURN,RISE-6,RISE-3,RISE+8)*.52
                +pulse(t,SPIRAL,DIVE-6,DIVE,IMPACT-2)*.36*facing;
        if(shade>0){
            int color=((int)(255*fx*shade)<<24)|0x090514;
            g.fillGradient(0,0,w,h/3,color,0x00090514);
            g.fillGradient(0,h*2/3,w,h,0x00090514,color);
        }
        double a=t-IMPACT;
        if(a>=0 && a<10 && facing>0){
            int light=(int)(fx*facing*110*Math.exp(-a*1.55));
            if(light>0)g.fill(0,0,w,h,light<<24|0xffead1);
            int dark=(int)(fx*facing*110*pulse(a,.35,1.65,1.8,9.5));
            if(dark>0){
                g.fillGradient(0,0,w,h/2,dark<<24|0x10091d,0x0010091d);
                g.fillGradient(0,h/2,w,h,0x0010091d,dark<<24|0x10091d);
            }
        }
    }
    // Launch fragments from the two contact patches in staggered ballistic arcs.
    static void debris(PoseStack ps,MultiBufferSource out,float age,float yaw){
        if(age<0 || age>=26)return;
        var sprite=Minecraft.getInstance().getBlockRenderer().getBlockModelShaper()
                .getParticleIcon(Blocks.END_STONE.defaultBlockState());
        var vc=out.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-yaw));
        for(int i=0;i<116;i++){
            float t=age-(i%7)*.22f-(i%2)*.7f;
            if(t<0)continue;
            double angle=i*2.399963, speed=.48+(i*17%31)*.038;
            double y=.18+t*(.53+(i*43%29)*.049-.092*t);
            if(y<=0)continue;
            float radius=(float)((.11+(i*31%23)*.014)*Math.min(1,y*2));
            ps.pushPose();
            ps.translate(((i&1)==0?9:-9)+Math.sin(angle)*(2+t*speed),y,16+Math.cos(angle)*(2+t*speed)+t*.32);
            ps.mulPose(Axis.YP.rotation((float)angle+.27f*t));
            ps.mulPose(Axis.XP.rotation(.14f*i+t*(.15f+.054f*(i%6))));
            var pose=ps.last().pose();
            for(int f=0;f<6;f++){
                int l=(int)(SHADE[f]*(t<2?245:176));
                for(int k=0;k<4;k++){
                    int v=FACES[f][k];
                    vc.vertex(pose,(v&1)==0?-radius:radius,(v&2)==0?-radius*.72f:radius*.72f,(v&4)==0?-radius:radius)
                            .color(l,l,(int)(l*.94),255)
                            .uv(k==0||k==3?sprite.getU0():sprite.getU1(),k<2?sprite.getV0():sprite.getV1())
                            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                            .normal(0,1,0).endVertex();
                }
            }
            ps.popPose();
        }
        ps.popPose();
    }
    static void dust(PoseStack ps,VertexConsumer vc,Camera cam,float t,float yaw){
        if(t<0 || t>19)return;
        double dir=Math.toRadians(yaw),radius=5+51*(1-Math.exp(-.112*t));
        for(int i=0;i<56;i++){
            double a=i*2.399963,r=radius*(.84+.024*(i%9));
            float size=(float)(2.5+3.65*ease(t,0,6)+.32*(i%6));
            int alpha=(int)(245*(1-ease(t,4,16+i%4)));
            if(alpha<=0)continue;
            ps.pushPose();
            ps.translate(Math.cos(a)*r-12*Math.sin(dir),.75+Math.sin(.16*t)*(.44+.34*(i%6)),Math.sin(a)*r+12*Math.cos(dir));
            ps.mulPose(cam.rotation());
            for(int k=0;k<4;k++){
                int u=k==1||k==2?1:0,v=k<2?1:0;
                vc.vertex(ps.last().pose(),(2*u-1)*size,(1-2*v)*size*.53f,0)
                        .color(233,216,184,alpha).uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(LightTexture.FULL_BRIGHT).normal(0,1,0).endVertex();
            }
            ps.popPose();
        }
    }
}
