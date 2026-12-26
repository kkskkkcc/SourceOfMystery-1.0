package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import com.sourceofmystery.cinematic.DivineCGTimeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import java.util.*;

/** A client-only stage: no chunks, blocks, entities or world time are changed. */
final class DivineCGScene extends RenderType {
    private static ResourceLocation texture(String name){return new ResourceLocation("sourceofmystery","textures/cinematic/divine/"+name+".png");}
    private static final ResourceLocation SPACE=texture("space"),EARTH=texture("blue_marble_east"),CLOUDS=texture("weather_shell"),WHITE=texture("white"),HALO=texture("mandala");
    private static final RenderType SKY=RenderType.create("som_divine_cosmos",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,262144,false,false,
            CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                    .setTextureState(new TextureStateShard(SPACE,true,false)).setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY)
                    .setDepthTestState(NO_DEPTH_TEST).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    // Entity presets force nearest filtering; a photographed planet needs linear sampling.
    private static final RenderType EARTH_SURFACE=RenderType.create("som_divine_earth",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,262144,false,false,
            CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                    .setTextureState(new TextureStateShard(EARTH,true,false)).setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY)
                    .setWriteMaskState(COLOR_DEPTH_WRITE).createCompositeState(false));
    private static final RenderType WEATHER=RenderType.create("som_divine_clouds",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,524288,false,false,
            CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                    .setTextureState(new TextureStateShard(CLOUDS,true,false)).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY)
                    .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    private final DivineCGPlayer player=new DivineCGPlayer();
    private final DivineManifestation lights=new DivineManifestation();
    private ArmorStand mannequin;
    private HumanoidModel<net.minecraft.world.entity.LivingEntity> armorPose;
    private DivineCGStage stage;
    private static final Map<Long,float[]> SPHERES=new HashMap<>();
    private DivineCGThrone throne;
    private DivineCGScene(String n,VertexFormat f,VertexFormat.Mode m,int size,boolean cr,boolean sorted,Runnable a,Runnable b){super(n,f,m,size,cr,sorted,a,b);}
    DivineCGScene(){this("som_divine_scene",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,256,false,false,()->{},()->{});}
    void clear(){mannequin=null;armorPose=null;throne=null;stage=null;}
    void prepare(){
        DivineCGTrack.load();
        // Upload before starting the camera clock, rather than at the cloud exit.
        var textures=Minecraft.getInstance().getTextureManager();
        for(var resource:new ResourceLocation[]{SPACE,EARTH,CLOUDS,WHITE,HALO,texture("ascent_clouds"),texture("stage")})textures.bindForSetup(resource);
        textures.bindForSetup(DivineThroneMaterial.texture());
        DivineManifestation.prepareTextures(textures);
        DivineEclipse.prepare();
        sphereGeometry(48,24);
    }
    void render(PoseStack p,Vec3 cam,float partial,Vec3 origin,float time,ItemStack armor){
        var mc=Minecraft.getInstance();var b=mc.renderBuffers().bufferSource();
        p.pushPose();
        try {
            // No depth writes: this replaces the sky without hiding the near stage.
            float stars=DivineCGTimeline.ramp(DivineCGDirector.seconds(),4.3f,6.7f);
            sky(p,b.getBuffer(SKY),stars);
            b.endBatch();
            DivineEclipse.atmosphere(p,b,cam.subtract(origin),time,DivineCGDirector.seconds());
            lights.sky(p,b,stars,time);
            b.endBatch();
            p.translate(origin.x-cam.x,origin.y-cam.y,origin.z-cam.z);
            Vec3 eye=cam.subtract(origin);
            if(time<8.01f){
                // Dollying away from the limb gives a wide establishing view before the descent.
                float reveal=DivineCGTimeline.ramp(time,3.96f,4.52f)*(1-DivineCGTimeline.ramp(time,4.68f,5.04f));
                Vec3 earth=DivineCGTimeline.EARTH.scale(1+1.18*reveal);
                planet(p,b.getBuffer(EARTH_SURFACE),earth,eye,92,false,time);
                b.endBatch();
                planet(p,b.getBuffer(WEATHER),earth,eye,92.36f,true,time);
                b.endBatch();
                lights.atmosphere(p,b,earth,eye,time);
            }
            if(time>9.6f){
                if(stage==null)stage=new DivineCGStage();
                stage.render(p,b,time,DivineCGDirector.seconds());
            }
            if(time>25.55f){
                if(throne==null)throne=new DivineCGThrone();
                float reveal=DivineCGTimeline.ramp(time,25.55f,29.4f);
                p.pushPose();p.translate(0,1.8-(1-reveal)*2.45,-7.7);
                throne.render(p,b,DivineCGDirector.seconds());p.popPose();
            }
            // The entire rear crown pass is flushed before either character.
            // Both the solid hero and the spectral skin composite over it.
            DivineEclipse.wheels(p,b,time,DivineCGDirector.seconds());
            if(time>25.6f)lights.backdrop(p,b,eye,time,DivineCGDirector.seconds());
            sanctumLight(p,b,time);
            if(time>10.4f && time<DivineCGTimeline.EQUIP)floatingArmor(p,b,time,armor);
            if(time>=12 && time<18.6f){
                // Both tracking cameras are inside the balustrade. Finish the
                // emissive stair pass before compositing the foreground actor.
                b.endBatch();
                com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
                com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT,Minecraft.ON_OSX);
            }
            p.pushPose();var body=DivineCGTrack.body(time);
            if(body!=null){var v=body.values;p.translate(v[1],v[2],v[3]);p.mulPose(Axis.YP.rotationDegrees(v[4]));}
            else {var pos=DivineCGTimeline.player(time);p.translate(pos.x,pos.y,pos.z);}
            player.render(p,b,time,partial,armor);p.popPose();
            b.endBatch();
            if(time>=32.04f)player.avatar(p,b,time);
            lights.render(p,b,eye,time,DivineCGDirector.seconds(),player);
            b.endBatch();
        } finally {p.popPose();}
    }
    private void sanctumLight(PoseStack p,MultiBufferSource.BufferSource b,float t){
        float open=DivineCGTimeline.ramp(t,10,12),crown=DivineCGTimeline.ramp(t,23,25.5f);
        if(open<.001)return;
        var glow=b.getBuffer(RenderType.entityTranslucentEmissive(WHITE));
        // A halo of low, fine motes implies a sacred space rather than a storm.
        for(int i=0;i<38;i++){
            double a=i*2.39996+t*.035;double r=2.6+(i%6)*.35;
            float y=1.7f+((i*.29f+t*.065f)%3.2f),s=.009f+(i%4)*.004f;
            p.pushPose();p.translate(Math.cos(a)*r,y,-4.5+Math.sin(a)*r);
            p.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
            quad(p,glow,-s,-s,s,s,0,1,.92f,.74f,.34f*open);p.popPose();
        }
        b.endBatch();
    }
    private void floatingArmor(PoseStack p,MultiBufferSource.BufferSource b,float t,ItemStack armor){
        var mc=Minecraft.getInstance();
        if(mannequin==null || mannequin.level()!=mc.level){
            mannequin=new ArmorStand(mc.level,0,0,0);mannequin.setNoGravity(true);mannequin.setInvisible(true);
            armorPose=new HumanoidModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER));
        }
        mannequin.tickCount=(int)(t*20);mannequin.setItemSlot(EquipmentSlot.CHEST,armor);
        armorPose.setAllVisible(true);armorPose.young=false;
        armorPose.rightArm.zRot=.10f;armorPose.leftArm.zRot=-.10f;
        float appear=DivineCGTimeline.ramp(t,10.4f,11.85f)*(1-.97f*DivineCGTimeline.ramp(t,24.0f,24.49f)),bob=.032f*Mth.sin(t*1.6f);
        p.pushPose();p.translate(0,1.98+bob,-4.55);p.scale(appear,appear,appear);
        p.mulPose(Axis.YP.rotationDegrees(180));p.scale(-1,-1,1);p.translate(0,-1.501,0);
        var rendered=IClientItemExtensions.of(armor).getHumanoidArmorModel(mannequin,armor,EquipmentSlot.CHEST,armorPose);
        rendered.renderToBuffer(p,b.getBuffer(RenderType.entityCutoutNoCull(new ResourceLocation("sourceofmystery","textures/armor/divine_blessing.png"))),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,1,1,1,1);
        p.popPose();b.endBatch();
        // Slow counter-rotating dark/white discs form the chaos aura behind the armor.
        for(int i=0;i<2;i++){
            p.pushPose();p.translate(0,2.94,-4.87-i*.015);p.mulPose(Axis.ZP.rotationDegrees(t*(i==0?3:-4)));
            float r=i==0?1.42f:1.05f;
            quad(p,b.getBuffer(RenderType.entityTranslucentEmissive(HALO)),-r,-r,r,r,0,i==0?.73f:.38f,i==0?.70f:.44f,i==0?.60f:.66f,(i==0?.24f:.19f)*appear);
            p.popPose();
        }
        var glow=b.getBuffer(RenderType.entityTranslucentEmissive(WHITE));
        for(int i=0;i<22;i++){
            double a=i*2.399963+t*.13;float r=.55f+(i%4)*.12f,y=2.1f+((i*.17f+t*.14f)%1.9f);
            float size=.009f+(i%3)*.004f;
            p.pushPose();p.translate(Math.cos(a)*r,y,-4.65+Math.sin(a)*.4);p.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
            quad(p,glow,-size,-size,size,size,0,.93f,.86f,.67f,.6f);p.popPose();
        }
    }
    // The entire visible cap stays inside the eastern 180 degrees. Keep the
    // geographic pole away from the eye and orient east toward screen right.
    private static final int GRID=152;
    private static final Vec3 FRONT=DivineCGTimeline.EARTH.scale(-1).normalize();
    private static final Vec3 EAST=new Vec3(0,1,0).cross(FRONT).normalize();
    private static final Vec3 NORTH=FRONT.cross(EAST);
    private static final Vec3 SUN=FRONT.scale(.41).add(NORTH.scale(.59)).subtract(EAST.scale(.70)).normalize();
    private record Point(float x,float y,float z,float u,float v,float light) {}
    private static final Point[] EARTH_MESH=earthMesh();
    private static Point[] earthMesh(){
        var m=new Point[(GRID+1)*(GRID+1)];
        double tilt=.128;
        var pole=NORTH.scale(Math.cos(tilt)).add(FRONT.scale(Math.sin(tilt)));
        var mid=EAST.cross(pole);
        for(int j=0;j<=GRID;j++)for(int i=0;i<=GRID;i++){
            float u=i/(float)GRID,v=j/(float)GRID;
            double lon=(u-.5)*Math.PI,lat=(.5-v)*Math.PI;
            Vec3 n=mid.scale(Math.cos(lon)*Math.cos(lat)).add(pole.scale(Math.sin(lat))).add(EAST.scale(Math.sin(lon)*Math.cos(lat)));
            double l=Math.pow(Math.max(0,n.dot(SUN)+.13)/1.13,.55);
            m[j*(GRID+1)+i]=new Point((float)n.x,(float)n.y,(float)n.z,u,v,(float)l);
        }
        return m;
    }
    private static void planet(PoseStack p,VertexConsumer v,Vec3 center,Vec3 eye,float radius,boolean clouds,float t){
        Vec3 d=eye.subtract(center);
        float dx=(float)d.x,dy=(float)d.y,dz=(float)d.z;
        // Horizon test per cell, including the diagonal. Reject the invisible hemisphere before submission.
        float margin=(float)d.length()*.038f;
        for(int j=0;j<GRID;j++)for(int i=0;i<GRID;i++){
            int index=j*(GRID+1)+i;
            Point n=EARTH_MESH[index];
            if(n.x*dx+n.y*dy+n.z*dz<radius-margin)continue;
            for(int k=0;k<4;k++){
                Point q=EARTH_MESH[index+(k>=2?GRID+1:0)+(k==1||k==2?1:0)];
                float x=q.x*radius,y=q.y*radius,z=q.z*radius;
                float a=dx-x,h=dy-y,c=dz-z;
                float facing=Mth.clamp((q.x*a+q.y*h+q.z*c)/(float)Math.sqrt(a*a+h*h+c*c),0,1);
                float haze=1-facing;haze*=haze;
                float l=q.light,light=.085f+.9f*l;
                float r=light*(.93f-.28f*haze),g=light*(.99f-.21f*haze),b=.19f+.81f*l;
                float alpha=1,uv=q.u;
                if(clouds){
                    uv+=.0023f*(t-4);
                    r=.052f+.948f*l;g=.079f+.921f*l;b=.18f+.82f*l;alpha=.94f;
                }
                vertex(p,v,(float)center.x+x,(float)center.y+y,(float)center.z+z,uv,q.v,r,g,b,alpha,q.x,q.y,q.z);
            }
        }
    }
    private static void sky(PoseStack p,VertexConsumer v,float stars){
        float[] unit=sphereGeometry(48,24);
        for(int i=0;i<unit.length;i+=5){
            float x=unit[i],y=unit[i+1],z=unit[i+2];
            vertex(p,v,380*x,380*y,380*z,unit[i+3],unit[i+4],stars,stars,stars,1,x,y,z);
        }
    }
    private static float[] sphereGeometry(int slices,int rings){
        long key=((long)slices<<32)|rings;
        return SPHERES.computeIfAbsent(key,unused->{
            float[] mesh=new float[slices*rings*4*5];int cursor=0;
            for(int j=0;j<rings;j++)for(int i=0;i<slices;i++)for(int corner=0;corner<4;corner++){
                float u=(i+(corner==1||corner==2?1:0))/(float)slices,v=(j+(corner>=2?1:0))/(float)rings;
                double lon=u*Math.PI*2,lat=v*Math.PI;
                mesh[cursor++]=(float)(Math.sin(lat)*Math.cos(lon));mesh[cursor++]=(float)Math.cos(lat);
                mesh[cursor++]=(float)(Math.sin(lat)*Math.sin(lon));mesh[cursor++]=u;mesh[cursor++]=v;
            }
            return mesh;
        });
    }
    private static void face(PoseStack p,VertexConsumer v,float[][] points,float r,float g,float b,float a,float nx,float ny,float nz){
        for(int i=0;i<4;i++)vertex(p,v,points[i][0],points[i][1],points[i][2],i<2?0:1,i==0||i==3?1:0,r,g,b,a,nx,ny,nz);
    }
    private static void quad(PoseStack p,VertexConsumer v,float x,float y,float X,float Y,float z,float r,float g,float b,float a){face(p,v,new float[][]{{x,y,z},{x,Y,z},{X,Y,z},{X,y,z}},r,g,b,a,0,0,1);}
    private static void vertex(PoseStack p,VertexConsumer v,float x,float y,float z,float u,float vv,float r,float g,float b,float a,float nx,float ny,float nz){
        v.vertex(p.last().pose(),x,y,z).color(r,g,b,a).uv(u,vv).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(p.last().normal(),nx,ny,nz).endVertex();
    }
}
