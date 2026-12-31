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
import org.joml.Matrix4f;
import org.joml.Vector3f;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;

/** Transient world effects only. No particles, entities, chunk lookups or block writes. */
final class BlackDragonStorm {
    static ShaderInstance shader;
    private static final int[][] FACES={{0,4,6,2},{1,3,7,5},{0,1,5,4},{2,6,7,3},{0,2,3,1},{4,5,7,6}};
    private static final float[] SHADE={.64f,.85f,.41f,1,.56f,.75f};
    private static final float[] VIOLET_INNER={.78f,.24f,1f,.82f};
    private static final float[] VIOLET_OUTER={.22f,.02f,.55f,0f};
    private static final float[] CRIMSON_INNER={1f,.18f,.12f,.88f};
    private static final float[] CRIMSON_OUTER={.45f,.01f,.05f,0f};

    private static double effects(){return Minecraft.getInstance().options.screenEffectScale().get();}

    // Draw at the far plane with depth testing. The clouds stay behind the island and pillars.
    static void sky(Camera camera,float t,Vec3 ground,Vec3 dragon){
        if(shader==null)return;
        float cover=(float)pulse(t,RETURN,QUAKE+15,DIVE+8,IMPACT+14);
        if(cover<=0)return;
        Vec3 focus=ground.add(0,48,0);
        if(dragon!=null)focus=focus.lerp(dragon.add(0,18,0),ease(t,RELEASE,SPIRAL+12));
        Vec3 dir=focus.subtract(camera.getPosition()).normalize();
        var proj=RenderSystem.getProjectionMatrix();
        Vector3f look=camera.getLookVector(),right=camera.getLeftVector(),up=camera.getUpVector();
        var old=RenderSystem.getShader();
        RenderSystem.disableCull();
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
                    +pulse(t,RISE-6,RISE-4,RISE-3,RISE+4)
                    +pulse(t,RISE+2,RISE+4,RISE+5,RISE+13)
                    +pulse(t,SPIRAL-5,SPIRAL-3,SPIRAL-2,SPIRAL+5)
                    +pulse(t,DIVE-22,DIVE-20,DIVE-19,DIVE-9)
                    +.85*pulse(t,IMPACT,IMPACT+1,IMPACT+2,IMPACT+9));
            shader.safeGetUniform("Storm").set((t-RETURN)/20f,cover,(float)(flash*effects()),(float)ease(t,QUAKE,RISE+24));
            var b=Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
            b.vertex(-1,-1,0).endVertex();b.vertex(1,-1,0).endVertex();
            b.vertex(1,1,0).endVertex();b.vertex(-1,1,0).endVertex();
            BufferUploader.drawWithShader(b.end());
        }finally{
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.setShader(()->old);
        }
    }

    /** Swirling abyssal maelstrom below the End island during the opening camera plunge. */
    static void abyssVortex(PoseStack ps,MultiBufferSource out,float t){
        if(t>=RETURN)return;
        float fade=(float)(ease(t,6,26)*(1-ease(t,DARK-8,DARK+12)));
        if(fade<=.01f)return;
        VertexConsumer glow=OutsiderShaderCompat.glow(out,RenderType.lightning());
        Matrix4f m=ps.last().pose();
        for(int ring=0;ring<8;ring++){
            float y=-8f-ring*11.5f;
            float r=18f-ring*1.4f+1.5f*(float)Math.sin(t*.18f+ring);
            float w=1.05f+ring*.12f;
            double spin=t*(.065+.015*ring)*(ring%2==0?1:-1);
            float[] c1=ring%2==0
                    ?new float[]{.68f,.14f,.96f,.55f*fade}
                    :new float[]{.95f,.14f,.24f,.58f*fade};
            float[] c2=new float[]{c1[0]*.3f,c1[1]*.2f,c1[2]*.5f,0f};
            ringQuad(glow,m,y,r,r+w,spin,24,c1,c2);
        }
        long flick=(long)(t/3f);
        float[] arc={.92f,.28f,1f,.75f*fade};
        for(int i=0;i<6;i++){
            double a=i*Math.PI/3+t*.035;
            float rad=11f+EffectGeometry.hash(31,i)*5f;
            float[] start={(float)Math.cos(a)*rad,-6f,(float)Math.sin(a)*rad};
            float[] dir={-(float)Math.cos(a)*.08f,-1f,-(float)Math.sin(a)*.08f};
            float[] side={-(float)Math.sin(a),0,(float)Math.cos(a)};
            EffectGeometry.crack(glow,m,start,dir,side,10,7.5f,.32f,flick*19+i,arc);
        }
    }

    /** World-space emergence breach at launch: glowing fissures, levitating End rubble, storm bolts, and eruption column. */
    static void omen(PoseStack ps,MultiBufferSource out,Camera camera,float yaw,float t){
        double strength=com.sourceofmystery.cinematic.BlackDragonTimeline.omen(t);
        double suck=implode(t);
        double blast=eruption(t);
        if(strength<=.005 && blast<=.005)return;
        float alpha=(float)Math.max(strength,blast);
        Matrix4f m=ps.last().pose();
        // Ground void breach and counter-rotating energy seals.
        float coreRadius=(float)(.4+5.4*ease(t,RETURN+10,LOCK+10))*(float)(1-.62*suck)*(float)(1-ease(t,RISE+2,RISE+14));
        if(coreRadius>.25f){
            VertexConsumer voidBuf=EffectGeometry.voidBuffer(out);
            int segs=24;
            for(int i=0;i<segs;i++){
                double a0=i*Math.PI*2/segs,a1=(i+1)*Math.PI*2/segs;
                float r0=coreRadius*(.88f+.12f*(float)Math.sin(i*3+t*.25));
                float r1=coreRadius*(.88f+.12f*(float)Math.sin((i+1)*3+t*.25));
                EffectGeometry.voidQuad(voidBuf,m,new float[]{0,.12f,0},
                        new float[]{(float)Math.cos(a0)*r0,.12f,(float)Math.sin(a0)*r0},
                        new float[]{(float)Math.cos(a1)*r1,.12f,(float)Math.sin(a1)*r1},
                        new float[]{0,.12f,0});
            }
        }
        VertexConsumer glow=OutsiderShaderCompat.glow(out,RenderType.lightning());
        float pinch=(float)(1-.58*suck);
        if(strength>.01){
            float outerR=(6.5f+6.5f*(float)ease(t,RETURN+15,QUAKE+30))*pinch;
            float innerR=outerR*.56f;
            ringQuad(glow,m,.16f,outerR,outerR+.75f,t*.032,36,
                    new float[]{VIOLET_INNER[0],VIOLET_INNER[1],VIOLET_INNER[2],.72f*(float)strength},VIOLET_OUTER);
            ringQuad(glow,m,.20f,innerR,innerR+.52f,-t*.055,32,
                    new float[]{CRIMSON_INNER[0],CRIMSON_INNER[1],CRIMSON_INNER[2],.78f*(float)strength},CRIMSON_OUTER);
            long seed=1700L+(long)(t/4f);
            float crackLen=(float)(4.5+9.5*ease(t,QUAKE-10,LOCK+15))*pinch;
            float[] crackCol={.94f,.24f,.58f,.78f*(float)strength};
            for(int i=0;i<10;i++){
                double a=i*Math.PI/5+EffectGeometry.hash(97,i)*.35;
                float[] dir={(float)Math.cos(a),0,(float)Math.sin(a)};
                float[] side={-dir[2],0,dir[0]};
                EffectGeometry.crack(glow,m,new float[]{dir[0]*1.5f,.18f,dir[2]*1.5f},
                        dir,side,6,crackLen/6f,.18f,seed*13+i,crackCol);
            }
        }
        // Vertical storm lightning bolts striking the breach on flash peaks.
        float bolt=(float)(pulse(t,QUAKE+8,QUAKE+10,QUAKE+11,QUAKE+17)
                +pulse(t,LOCK+8,LOCK+10,LOCK+11,LOCK+18)
                +pulse(t,RISE-7,RISE-4,RISE-3,RISE+3)
                +.9*pulse(t,RISE+1,RISE+3,RISE+4,RISE+10));
        if(bolt>.04f){
            long strikeSeed=(long)(t/2f)*41L;
            float[] boltCol={.88f,.58f,1f,Math.min(1f,bolt*.95f)};
            float[] coreCol={1f,.72f,.86f,Math.min(1f,bolt)};
            for(int b=0;b<3;b++){
                float ox=(EffectGeometry.hash(strikeSeed,b*2)-.5f)*8f;
                float oz=(EffectGeometry.hash(strikeSeed,b*2+1)-.5f)*8f;
                EffectGeometry.crack(glow,m,new float[]{ox,76f,oz},new float[]{0,-1f,0},
                        new float[]{b==1?0:1,0,b==1?1:0},12,6.3f,.42f,strikeSeed+b*17L,boltCol);
                if(b==0)EffectGeometry.crack(glow,m,new float[]{ox,76f,oz},new float[]{0,-1f,0},
                        new float[]{0,0,1},12,6.3f,.20f,strikeSeed+99L,coreCol);
            }
        }
        // Eruption energy column & ground shockwave ring when the dragon tears upward.
        if(blast>.01){
            float ringR=3f+34f*(float)ease(t,RISE+2,SPIRAL+10);
            ringQuad(glow,m,.28f,ringR,ringR+2.4f,t*.09,40,
                    new float[]{1f,.22f,.32f,.85f*(float)blast},CRIMSON_OUTER);
            float colR=3.2f*(float)(1-.45*ease(t,RISE+6,SPIRAL+12));
            float colH=64f*(float)ease(t,RISE+1,RISE+12);
            float[] topCol={.65f,.18f,1f,0f};
            float[] botCol={1f,.24f,.35f,.62f*(float)blast};
            int sides=16;
            for(int i=0;i<sides;i++){
                double a0=i*Math.PI*2/sides+t*.12,a1=(i+1)*Math.PI*2/sides+t*.12;
                float x0=(float)Math.cos(a0)*colR,z0=(float)Math.sin(a0)*colR;
                float x1=(float)Math.cos(a1)*colR,z1=(float)Math.sin(a1)*colR;
                EffectGeometry.glowQuad(glow,m,new float[]{x0,0,z0},new float[]{x1,0,z1},
                        new float[]{x1*1.4f,colH,z1*1.4f},new float[]{x0*1.4f,colH,z0*1.4f},botCol,topCol);
            }
        }
        // Levitating End-stone chunks rising out of the fractured ground around launch.
        if(t>=QUAKE-15 && t<SPIRAL+15){
            double lift=ease(t,QUAKE-10,RISE-2);
            double burst=t<RISE+2?0:ease(t,RISE+2,SPIRAL+15);
            if(lift>.01 && burst<.99){
                var sprite=Minecraft.getInstance().getBlockRenderer().getBlockModelShaper()
                        .getParticleIcon(Blocks.END_STONE.defaultBlockState());
                var vc=out.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
                int blockAlpha=(int)(255*(1-burst));
                for(int i=0;i<26;i++){
                    double a=i*2.399963+t*(.016+.003*(i%4));
                    double baseR=5.5+(i%7)*1.45;
                    double rad=baseR*(1-.62*suck)+burst*(14+i%8);
                    double y=(.3+(.8+i%6)*1.65*lift)+.45*Math.sin(t*.13+i)+burst*(10+(i%5)*4.2);
                    float size=(float)((.24+(i%5)*.065)*Math.min(1,lift*2)*(1-burst));
                    if(size<=.02f)continue;
                    ps.pushPose();
                    ps.translate(Math.cos(a)*rad,y,Math.sin(a)*rad);
                    ps.mulPose(Axis.YP.rotation((float)a+t*.04f));
                    ps.mulPose(Axis.XP.rotation(.4f*i+t*(.03f+.012f*(i%4))));
                    var pose=ps.last().pose();
                    for(int f=0;f<6;f++){
                        int l=(int)(SHADE[f]*215);
                        for(int k=0;k<4;k++){
                            int v=FACES[f][k];
                            vc.vertex(pose,(v&1)==0?-size:size,(v&2)==0?-size*.78f:size*.78f,(v&4)==0?-size:size)
                                    .color(l,l,(int)(l*.95),blockAlpha)
                                    .uv(k==0||k==3?sprite.getU0():sprite.getU1(),k<2?sprite.getV0():sprite.getV1())
                                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                                    .normal(0,1,0).endVertex();
                        }
                    }
                    ps.popPose();
                }
            }
        }
    }

    /** Wingtip and tail helical ribbons during the ascent spiral and corkscrew dive. */
    static void trails(PoseStack ps,MultiBufferSource out,Vec3 eye,Vec3[] left,Vec3[] right,Vec3[] tail,int count,float t){
        if(count<2)return;
        float fade=(float)(ease(t,RISE+2,RISE+8)*(1-ease(t,IMPACT,IMPACT+14)));
        if(fade<=.02f)return;
        VertexConsumer glow=OutsiderShaderCompat.glow(out,RenderType.lightning());
        Matrix4f m=ps.last().pose();
        ribbon(glow,m,eye,left,count,.72f,fade,new float[]{.74f,.18f,1f},new float[]{1f,.16f,.36f});
        ribbon(glow,m,eye,right,count,.72f,fade,new float[]{.74f,.18f,1f},new float[]{1f,.16f,.36f});
        ribbon(glow,m,eye,tail,count,.52f,fade*.85f,new float[]{.55f,.10f,.95f},new float[]{.95f,.12f,.24f});
    }

    private static void ribbon(VertexConsumer vc,Matrix4f m,Vec3 eye,Vec3[] pts,int count,float halfW,float fade,float[] colStart,float[] colEnd){
        for(int i=0;i<count-1;i++){
            Vec3 a=pts[i],b=pts[i+1];
            if(a==null||b==null)continue;
            Vec3 da=a.subtract(eye),db=b.subtract(eye);
            Vec3 seg=b.subtract(a);
            if(seg.lengthSqr()<1e-5 || seg.lengthSqr()>625)continue;
            Vec3 sideA=seg.cross(da).normalize();
            Vec3 sideB=seg.cross(db).normalize();
            if(sideA.lengthSqr()<1e-4 || sideB.lengthSqr()<1e-4)continue;
            float u0=(float)i/(count-1),u1=(float)(i+1)/(count-1);
            float w0=halfW*u0*u0,w1=halfW*u1*u1;
            float a0=fade*u0*u0*.68f,a1=fade*u1*u1*.68f;
            float[] c0={colStart[0]+(colEnd[0]-colStart[0])*u0,colStart[1]+(colEnd[1]-colStart[1])*u0,colStart[2]+(colEnd[2]-colStart[2])*u0,a0};
            float[] c1={colStart[0]+(colEnd[0]-colStart[0])*u1,colStart[1]+(colEnd[1]-colStart[1])*u1,colStart[2]+(colEnd[2]-colStart[2])*u1,a1};
            EffectGeometry.glowQuad(vc,m,
                    new float[]{(float)(da.x-sideA.x*w0),(float)(da.y-sideA.y*w0),(float)(da.z-sideA.z*w0)},
                    new float[]{(float)(da.x+sideA.x*w0),(float)(da.y+sideA.y*w0),(float)(da.z+sideA.z*w0)},
                    new float[]{(float)(db.x+sideB.x*w1),(float)(db.y+sideB.y*w1),(float)(db.z+sideB.z*w1)},
                    new float[]{(float)(db.x-sideB.x*w1),(float)(db.y-sideB.y*w1),(float)(db.z-sideB.z*w1)},
                    c0,c1);
        }
    }

    /** Impact ground fissures, shockwave ring, and sonic bellow cone. */
    static void craterAndRoar(PoseStack ps,MultiBufferSource out,float yaw,float t){
        if(t<IMPACT || t>=CLEAR+12)return;
        VertexConsumer glow=OutsiderShaderCompat.glow(out,RenderType.lightning());
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-yaw));
        Matrix4f m=ps.last().pose();
        float impactAge=t-IMPACT;
        if(impactAge>=0 && impactAge<18){
            float ringAlpha=(float)(1-ease(t,IMPACT+2,IMPACT+18));
            float ringR=4f+32f*(float)ease(t,IMPACT,IMPACT+16);
            ringQuad(glow,m,.25f,ringR,ringR+2.2f,0,44,
                    new float[]{1f,.26f,.32f,.78f*ringAlpha},CRIMSON_OUTER);
        }
        float crackAlpha=(float)(1-ease(t,BELLOW-4,BELLOW+10));
        if(crackAlpha>.02f){
            float[] crackCol={.96f,.20f,.38f,.62f*crackAlpha};
            for(int i=0;i<14;i++){
                double a=i*Math.PI*2/14+.22;
                float[] dir={(float)Math.cos(a),0,(float)Math.sin(a)};
                float[] side={-dir[2],0,dir[0]};
                EffectGeometry.crack(glow,m,new float[]{dir[0]*2.5f,.15f,dir[2]*2.5f+8f},
                        dir,side,6,2.3f,.20f,8800L+i*29L,crackCol);
            }
        }
        double blast=roarBlast(t);
        if(blast>.01){
            float dt=t-BELLOW;
            for(int ring=0;ring<2;ring++){
                float age=dt-ring*3.2f;
                if(age<0)continue;
                float u=Math.min(1f,age/16f);
                float r=3.5f+26f*u;
                float z=13f+38f*u;
                float a=(float)(blast*(1-u)*(ring==0?.82:.55));
                float[] inner=ring==0?new float[]{1f,.28f,.35f,a}:new float[]{.74f,.24f,1f,a};
                int segs=36;
                for(int i=0;i<segs;i++){
                    double a0=i*Math.PI*2/segs,a1=(i+1)*Math.PI*2/segs;
                    float x0=(float)Math.cos(a0)*r,y0=8.2f+(float)Math.sin(a0)*r;
                    float x1=(float)Math.cos(a1)*r,y1=8.2f+(float)Math.sin(a1)*r;
                    float x0o=(float)Math.cos(a0)*(r+1.8f),y0o=8.2f+(float)Math.sin(a0)*(r+1.8f);
                    float x1o=(float)Math.cos(a1)*(r+1.8f),y1o=8.2f+(float)Math.sin(a1)*(r+1.8f);
                    EffectGeometry.glowQuad(glow,m,new float[]{x0,y0,z},new float[]{x1,y1,z},
                            new float[]{x1o,y1o,z+.8f},new float[]{x0o,y0o,z+.8f},inner,VIOLET_OUTER);
                }
            }
        }
        ps.popPose();
    }

    private static void ringQuad(VertexConsumer vc,Matrix4f m,float y,float rIn,float rOut,double spin,int segs,float[] inner,float[] outer){
        for(int i=0;i<segs;i++){
            double a0=i*Math.PI*2/segs+spin,a1=(i+1)*Math.PI*2/segs+spin;
            EffectGeometry.glowQuad(vc,m,
                    new float[]{(float)Math.cos(a0)*rIn,y,(float)Math.sin(a0)*rIn},
                    new float[]{(float)Math.cos(a1)*rIn,y,(float)Math.sin(a1)*rIn},
                    new float[]{(float)Math.cos(a1)*rOut,y,(float)Math.sin(a1)*rOut},
                    new float[]{(float)Math.cos(a0)*rOut,y,(float)Math.sin(a0)*rOut},
                    inner,outer);
        }
    }

    static void lens(GuiGraphics g,int w,int h,float t,double facing){
        double fx=effects();
        double shade=pulse(t,RETURN,RISE-6,RISE-3,RISE+8)*.52
                +implode(t)*.28
                +pulse(t,SPIRAL,DIVE-6,DIVE,IMPACT-2)*.36*facing;
        if(shade>0){
            int color=((int)(255*fx*Math.min(1,shade))<<24)|0x090514;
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
        int tintR=t<4?245:226,tintG=t<4?196:208,tintB=t<4?204:194;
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
                        .color(tintR,tintG,tintB,alpha).uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(LightTexture.FULL_BRIGHT).normal(0,1,0).endVertex();
            }
            ps.popPose();
        }
    }
}
