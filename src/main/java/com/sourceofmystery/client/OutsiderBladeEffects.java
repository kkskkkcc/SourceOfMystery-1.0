package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.*;
import com.sourceofmystery.entity.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Dark spatial cuts with a narrow white-violet lip; no particle packet storm. */
final class OutsiderBladeEffects {
    private static final float[] DARK={.012f,.002f,.027f,1};
    static void render(OutsiderSpell spell,float partial,PoseStack poses,MultiBufferSource buffers){
        float age=spell.age(partial);Matrix4f matrix=poses.last().pose();Vec3 direction=spell.bladeDirection();
        Vec3 right=OutsiderBladeCombat.right(direction),up=right.cross(direction).normalize();
        var glow=OutsiderShaderCompat.glow(buffers,OutsiderRitualRenderer.GLOW);
        var solid=OutsiderShaderCompat.solid(buffers,OutsiderRitualRenderer.SOLID);
        if(spell.kind()==OutsiderSpell.SPATIAL_CLEAVE){
            boolean released=age>=OutsiderBladeCombat.SWEEP_HIT;
            float fade=released?Mth.clamp((OutsiderBladeCombat.SWEEP_VISUAL_END-age)/12,0,1):.22f+.3f*age/OutsiderBladeCombat.SWEEP_HIT;
            double radius=OutsiderBladeCombat.SWEEP_RANGE;
            for(int i=0;i<60;i++){
                double a=Math.toRadians(-75+i*2.5),b=Math.toRadians(-75+(i+1)*2.5);
                double taper=Math.pow(Math.max(0,Math.sin(Math.PI*(i+.5)/60)),.55),width=released?.6*taper:.035;
                Vec3 p=direction.scale(Math.cos(a)*radius).add(right.scale(Math.sin(a)*radius));
                Vec3 q=direction.scale(Math.cos(b)*radius).add(right.scale(Math.sin(b)*radius));
                Vec3 r=q.scale(1-width/radius),s=p.scale(1-width/radius);
                if(released)quad(solid,matrix,p,q,r,s,DARK);
                quad(glow,matrix,p,q,q.add(up.scale(.045)),p.add(up.scale(.045)),new float[]{.8f,.6f,1,fade});
                quad(glow,matrix,p,q,r,s,new float[]{.32f,.025f,.7f,fade*.5f});
                if(released&&i%6==0){
                    Vec3 start=p.scale(.55),mid=start.add(up.scale((i%12==0?1:-1)*.4)),end=p.scale(.9);
                    line(glow,matrix,start,mid,right,.035,fade);line(glow,matrix,mid,end,right,.025,fade*.7f);
                }
            }
        }else{
            // A diagonal upright crescent faces the actual immutable flight direction.
            Vec3 across=right.scale(.9063).add(up.scale(.4226)),vertical=up.scale(.9063).subtract(right.scale(.4226));
            for(int trail=4;trail>=0;trail--){
                if(age<trail)continue;
                Vec3 offset=direction.scale(-trail*.7);double scale=1-trail*.11;
                for(int i=0;i<48;i++){
                    double a=Math.toRadians(-115+i*230./48),b=Math.toRadians(-115+(i+1)*230./48);
                    double thickness=.34*Math.pow(Math.sin(Math.PI*(i+.5)/48),.65)*scale;
                    Vec3 p=offset.add(across.scale(Math.cos(a)*.95*scale)).add(vertical.scale(Math.sin(a)*1.65*scale));
                    Vec3 q=offset.add(across.scale(Math.cos(b)*.95*scale)).add(vertical.scale(Math.sin(b)*1.65*scale));
                    Vec3 r=q.subtract(across.scale(thickness)),s=p.subtract(across.scale(thickness));
                    float alpha=(float)(trail==0?1:.21*(1-trail/5.));
                    if(trail==0)quad(solid,matrix,p,q,r,s,DARK);
                    quad(glow,matrix,p,q,q.subtract(across.scale(.045)),p.subtract(across.scale(.045)),new float[]{.86f,.69f,1,alpha});
                    quad(glow,matrix,p,q,r,s,new float[]{.36f,.025f,.82f,alpha*.65f});
                }
            }
        }
    }
    private static void line(VertexConsumer consumer,Matrix4f matrix,Vec3 a,Vec3 b,Vec3 normal,double width,float alpha){
        quad(consumer,matrix,a,b,b.add(normal.scale(width)),a.add(normal.scale(width)),new float[]{.7f,.35f,1,alpha});
    }
    private static void quad(VertexConsumer consumer,Matrix4f matrix,Vec3 a,Vec3 b,Vec3 c,Vec3 d,float[] color){
        EffectGeometry.glowQuad(consumer,matrix,point(a),point(b),point(c),point(d),color,color);
    }
    private static float[] point(Vec3 p){return new float[]{(float)p.x,(float)p.y,(float)p.z};}
}
