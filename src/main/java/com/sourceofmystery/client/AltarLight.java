package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static java.lang.Math.*;

/** Depth-tested, additive altar light. Writes colour only, never covers terrain behind a wall. */
final class AltarLight {
    static final Vec3 UP = new Vec3(0,1,0), EAST = new Vec3(1,0,0), SOUTH = new Vec3(0,0,1);
    static final double TAU = PI*2;
    static final int WHITE = 0xfffbef;
    static RenderType texture(String path) { return Layers.texture(path); }

    private static final class Layers extends RenderType {
        private Layers() {
            super("som_altar",DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,256,false,false,()->{},()->{});
        }
        private static final RenderType LIGHT = create("som_altar_rays",DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,262144,false,false,CompositeState.builder()
                .setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(LIGHTNING_TRANSPARENCY)
                .setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));

        private static final RenderType INK = create("som_altar_ink",DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,131072,false,false,CompositeState.builder()
                .setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));

        static RenderType texture(String path) {
            return create("som_altar_"+path.substring(path.lastIndexOf('/')+1),DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,8192,false,false,CompositeState.builder()
                    .setTextureState(new TextureStateShard(new ResourceLocation("sourceofmystery","textures/"+path+".png"),true,false))
                    .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER).setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        }

    }

    private final Matrix4f matrix;
    final Vec3 eye, right, up;
    private final MultiBufferSource.BufferSource batch;
    private VertexConsumer out;

    AltarLight(PoseStack pose, MultiBufferSource.BufferSource batch, Vec3 eye, Quaternionf view) {
        this.batch=batch;
        this.eye=eye;
        this.matrix=pose.last().pose();
        right=new Vec3(view.transform(new Vector3f(1,0,0)));
        up=new Vec3(view.transform(new Vector3f(0,1,0)));
    }

    void ink() { out=batch.getBuffer(Layers.INK); }
    void finishInk() { batch.endBatch(Layers.INK); }
    void begin() { out=batch.getBuffer(Layers.LIGHT); }
    void finish() { batch.endBatch(Layers.LIGHT); }

    void stamp(RenderType layer, Vec3 center, Vec3 x, Vec3 y, double angle, double radius, int color, double alpha) {
        if (alpha<.005 || radius<.001) return;
        Vec3 u=x.scale(radius*cos(angle)).add(y.scale(radius*sin(angle)));
        Vec3 v=y.scale(radius*cos(angle)).subtract(x.scale(radius*sin(angle)));
        var consumer=batch.getBuffer(layer);
        for (int j=0;j<4;j++) {
            int s=(j==1||j==2)?1:0, t=j<2?0:1;
            Vec3 p=center.add(u.scale(2*s-1)).add(v.scale(1-2*t));
            consumer.vertex(matrix,(float)p.x,(float)p.y,(float)p.z)
                    .color(color>>16&255,color>>8&255,color&255,(int)(255*min(1,alpha)))
                    .uv(s,t).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                    .normal(0,1,0).endVertex();
        }
    }

    private void vertex(Vec3 pos,int color,double alpha) {
        out.vertex(matrix,(float)pos.x,(float)pos.y,(float)pos.z)
                .color(color>>16&255,color>>8&255,color&255,(int)(255*max(0,min(1,alpha)))).endVertex();
    }

    void strip(Vec3 a,Vec3 b,Vec3 c,Vec3 d,int color,double strength,double fade) {
        vertex(a,color,strength);vertex(b,color,strength);vertex(c,color,fade);vertex(d,color,fade);
    }

    // A bright spine with falloff on both sides. Use the same normal at each joint to avoid gaps.
    void ribbon(Vec3 a,Vec3 b,Vec3 start,Vec3 end,int col,double power) {
        if (power<.004) return;
        vertex(a,col,power);vertex(b,col,power);vertex(b.add(end),col,0);vertex(a.add(start),col,0);
        vertex(a,col,power);vertex(b,col,power);vertex(b.subtract(end),col,0);vertex(a.subtract(start),col,0);
    }

    void ray(Vec3 a,Vec3 b,double width,double tip,int color,double alpha) {
        if(alpha<.004)return;
        Vec3 n=b.subtract(a).cross(eye.subtract(a)).normalize();
        ribbon(a,b,n.scale(width),n.scale(tip),color,alpha);
    }

    void star(Vec3 p,double r,int col,double opacity) {
        if(opacity<.01 || r<.001)return;
        Vec3 a=right.scale(r),b=up.scale(r*1.36);
        for(int i=0;i<4;i++){
            Vec3 dx=i%2==0?a:b,dy=i%2==0?b:a;
            ribbon(p,p.add(dx.scale(i<2?1:-1)),dy.scale(.21),Vec3.ZERO,col,opacity);
        }
        ribbon(p.subtract(a.scale(.28)),p.add(a.scale(.28)),b.scale(.06),b.scale(.06),WHITE,opacity);
    }

    void ring(Vec3 center,Vec3 x,Vec3 y,double radius,double width,int col,double alpha) {
        if(alpha<.005 || radius<.02)return;
        Vec3 last=x;
        for(int j=1;j<=80;j++) {
            double theta=TAU*j/80;
            Vec3 dir=x.scale(cos(theta)).add(y.scale(sin(theta)));
            ribbon(center.add(last.scale(radius)),center.add(dir.scale(radius)),last.scale(width),dir.scale(width),col,alpha);
            last=dir;
        }
    }
}
