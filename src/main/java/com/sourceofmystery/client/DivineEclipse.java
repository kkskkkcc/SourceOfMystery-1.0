package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import com.sourceofmystery.cinematic.DivineCGTimeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.io.*;
import static com.sourceofmystery.cinematic.DivineCGTimeline.ramp;

/** The camera sees the same celestial field through every cut. Local stage coordinates only. */
@Mod.EventBusSubscriber(modid="sourceofmystery",bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class DivineEclipse extends RenderType {
    private static ResourceLocation asset(String name){return new ResourceLocation("sourceofmystery",name);}
    private static ShaderInstance sky,metal,spirit;
    private static ResourceLocation skin;
    private static RenderType spectral;
    static RenderType spirit(ResourceLocation texture,float real){
        if(spirit==null)return RenderType.entityTranslucentEmissive(texture);
        if(!texture.equals(skin)){
            skin=texture;
            spectral=RenderType.create("som_ascended_skin",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,65536,false,false,
                CompositeState.builder().setShaderState(new ShaderStateShard(()->spirit))
                .setTextureState(new TextureStateShard(texture,false,false)).setCullState(CULL)
                .setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .createCompositeState(false));
        }
        spirit.safeGetUniform("Clock").set(real,0f);
        return spectral;
    }
    private static float[][] wheels;
    private static final RenderType SKY=RenderType.create("som_eclipse_atmosphere",DefaultVertexFormat.POSITION_COLOR,
        VertexFormat.Mode.QUADS,512,false,false,CompositeState.builder()
        .setShaderState(new ShaderStateShard(()->sky)).setCullState(NO_CULL)
        .setDepthTestState(NO_DEPTH_TEST).setWriteMaskState(COLOR_WRITE)
        .setTransparencyState(LIGHTNING_TRANSPARENCY).createCompositeState(false));
    private static final RenderType METAL=RenderType.create("som_eclipse_metal",DefaultVertexFormat.NEW_ENTITY,
        VertexFormat.Mode.QUADS,1048576,false,false,CompositeState.builder()
        .setShaderState(new ShaderStateShard(()->metal)).setCullState(NO_CULL)
        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).createCompositeState(false));
    private DivineEclipse(){super("som_eclipse",DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,256,false,false,()->{},()->{});}

    @SubscribeEvent public static void shaders(RegisterShadersEvent e)throws IOException{
        e.registerShader(new ShaderInstance(e.getResourceProvider(),asset("divine_sky"),DefaultVertexFormat.POSITION_COLOR),s->sky=s);
        e.registerShader(new ShaderInstance(e.getResourceProvider(),asset("divine_metal"),DefaultVertexFormat.NEW_ENTITY),s->metal=s);
        e.registerShader(new ShaderInstance(e.getResourceProvider(),asset("divine_spirit"),DefaultVertexFormat.NEW_ENTITY),s->spirit=s);
        wheels=null;
        skin=null;
    }
    static void prepare(){
        if(wheels!=null)return;
        try(var in=new DataInputStream(new BufferedInputStream(Minecraft.getInstance().getResourceManager()
                .getResourceOrThrow(asset("geo/cinematic/eclipse.mesh")).open()))){
            if(in.readInt()!=0x45434C31||in.readInt()!=3)throw new IOException("Eclipse header");
            float[][] data=new float[3][];
            for(int j=0;j<3;j++){
                int count=in.readInt();
                if(count<1||count>8192)throw new IOException("Eclipse face count");
                float[] layer=data[j]=new float[count*16];
                for(int i=0;i<layer.length;i+=16){
                    for(int n=0;n<16;n++)layer[i+n]=n==3?in.readUnsignedByte():in.readFloat();
                }
            }
            if(in.read()!=-1)throw new IOException("Eclipse trailing data");
            wheels=data;
        }catch(IOException error){com.sourceofmystery.SourceOfMystery.LOGGER.warn("Cinematic crown unavailable",error);}
    }
    private static final int[] FACES={0,1,3,2,4,6,7,5,0,4,5,1,2,3,7,6,0,2,6,4,1,5,7,3};
    static void atmosphere(PoseStack p,MultiBufferSource.BufferSource b,Vec3 eye,float t,float real){
        if(sky==null||t<4.1f)return;
        var body=DivineCGTrack.body(t);
        if(body==null)return;
        var q=body.values;
        sky.safeGetUniform("Clock").set(real,t);
        sky.safeGetUniform("Eye").set((float)eye.x,(float)eye.y,(float)eye.z);
        sky.safeGetUniform("Heart").set(q[1],q[2]+1.20f,q[3]-.15f);
        var v=b.getBuffer(SKY);
        for(int i:FACES){
            int x=i&1,y=i>>1&1,z=i>>2&1;
            v.vertex(p.last().pose(),x*80-40,y*80-40,z*80-40).color(255*x,255*y,255*z,255).endVertex();
        }
        b.endBatch(SKY);
    }
    static void wheels(PoseStack p,MultiBufferSource.BufferSource b,float t,float real){
        if(metal==null||wheels==null)return;
        // The five-element seal lives in DivineManifestation.trial.
        float finalShot=ramp(t,32.88f,34.07f);
        if(finalShot>.001f)
            draw(p,b,0,14.56f,-26.5f,8.82f,real,finalShot,false);
        else if(t>25.6f && t<32.15f)
            draw(p,b,0,4.65f,-11.7f,1.86f,real,ramp(t,25.6f,29.1f)*(1-ramp(t,31.35f,32.15f)),true);
    }
    private static void draw(PoseStack p,MultiBufferSource.BufferSource b,float x,float y,float z,
                             float radius,float real,float phase,boolean softenInner){
        if(phase<.002f)return;
        metal.safeGetUniform("Clock").set(real,0f);
        var v=b.getBuffer(METAL);
        p.pushPose();
        p.translate(x,y,z);
        float size=radius*(.86f+.14f*phase);
        p.scale(size,size,size);
        for(int layer=0;layer<3;layer++){
            float open=ramp(phase,layer*.105f,.74f+layer*.13f);
            if(open<.001f)continue;
            p.pushPose();
            p.translate(0,0,(layer-1)*.09);
            float inclination=(1-open)*(layer==1?-16:14);
            p.mulPose(Axis.YP.rotationDegrees(inclination+(layer==1?14:-5)*Mth.sin(real*.24f+layer)));
            p.mulPose(Axis.XP.rotationDegrees(layer==1?-12:layer==0?6:0));
            p.mulPose(Axis.ZP.rotationDegrees(real*(layer==0?1.9f:layer==1?-4.1f:6.3f)+(1-open)*34));
            var pose=p.last();
            float[] data=wheels[layer];
            float alpha=open*(softenInner && layer==2?.57f:1);
            for(int j=0;j<data.length;j+=16){
                int material=(int)data[j+3];
                for(int k=j+4;k<j+16;k+=3){
                    float px=data[k],py=data[k+1];
                    v.vertex(pose.pose(),px,py,data[k+2]).color(material,layer,0,(int)(255*alpha)).uv(px,py).overlayCoords(0).uv2(LightTexture.FULL_BRIGHT)
                            .normal(pose.normal(),data[j],data[j+1],data[j+2]).endVertex();
                }
            }
            p.popPose();
        }
        p.popPose();
        b.endBatch(METAL);
    }
}
