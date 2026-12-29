package com.sourceofmystery.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.sourceofmystery.SourceOfMystery;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL20;

import java.io.IOException;
import java.nio.FloatBuffer;

/** Static triangles. UV1 packs four joint indices, Color stores their weights, UV2 stores the tint. */
@Mod.EventBusSubscriber(modid="sourceofmystery",bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class DragonSkin {
    private static final int MAX=148;
    private static SkinShader shader;
    private static final boolean FORCE_CPU=Boolean.getBoolean("sourceofmystery.cpuSkin");
    private static final OutsiderVertexBatch batch=new OutsiderVertexBatch();
    // Soul material IDs 3..9. Use the same highlight ceiling for the
    // neutral GPU key light and the vanilla-lit compatibility path.
    private static final float[] FILL={0,0,0,.425f,.78f,.41f,.425f,.36f,.41f,.49f};
    private static final float[] KEY={0,0,0,.615f,.88f,.63f,.615f,.57f,.63f,.74f};
    static float highlight(int kind){return KEY[kind];}

    static VertexConsumer begin(VertexConsumer original){
        return OutsiderShaderCompat.active()?batch.begin(original):original;
    }
    static void end(VertexConsumer out){
        if(out==batch)batch.flush();
    }
    private static final FloatBuffer palette=BufferUtils.createFloatBuffer(MAX*16);
    private static long paletteRevision;
    private VertexBuffer mesh;
    static void expression(float blink,float voice,float glare,float[] weights,int atlas){
        shader.blink=blink;
        shader.voice=voice;
        shader.glare=glare;shader.weights=weights;shader.atlas=atlas;
    }

    @SubscribeEvent public static void register(RegisterShadersEvent event) {
        shader=null;
        if(org.lwjgl.opengl.GL11.glGetInteger(GL20.GL_MAX_VERTEX_UNIFORM_COMPONENTS)<MAX*16+128)return;
        try {
            event.registerShader(new SkinShader(event.getResourceProvider()),s->shader=(SkinShader)s);
        } catch(IOException|RuntimeException failure){
            SourceOfMystery.LOGGER.warn("Dragon skin shader unavailable, using CPU skinning",failure);
        }
    }
    static boolean supported(MultiBufferSource buffers){
        return !FORCE_CPU && shader!=null && buffers instanceof MultiBufferSource.BufferSource &&
                !OutsiderShaderCompat.active() && !OutsiderShaderCompat.shadowPass();
    }
    private static final class SkinShader extends ShaderInstance {
        final int joints,params,expression,faceWeights;
        float[] weights;
        int atlas;
        float vocal,blink,voice,glare;
        int kind,light;
        long uploaded=-1;
        SkinShader(ResourceProvider provider)throws IOException{
            super(provider,new ResourceLocation("sourceofmystery","dragon_skin"),DefaultVertexFormat.NEW_ENTITY);
            joints=GL20.glGetUniformLocation(getId(),"Joints[0]");
            params=GL20.glGetUniformLocation(getId(),"Params");
            expression=GL20.glGetUniformLocation(getId(),"Expression");
            faceWeights=GL20.glGetUniformLocation(getId(),"FaceWeights[0]");
            if(faceWeights<0||joints<0||params<0||expression<0){close();throw new IOException("Missing dragon uniforms");}
        }
        @Override public void apply(){
            boolean facial=kind==3 || kind==4;
            setSampler("FaceOffsets",facial?atlas:0);
            super.apply();
            if(uploaded!=paletteRevision){
                GL20.glUniformMatrix4fv(joints,false,palette);
                uploaded=paletteRevision;
            }
            if(facial){
                GL20.glUniform3f(expression,blink,voice,atlas==0?glare:-1);
                if(atlas!=0)GL20.glUniform1fv(faceWeights,weights);
            }
            if(kind>=3)GL20.glUniform4f(params,kind,vocal,FILL[kind],highlight(kind));
            else GL20.glUniform4f(params,kind,vocal,LightTexture.block(light),LightTexture.sky(light));
        }
    }
    static void start(){palette.clear();}
    static void joint(Matrix4f m){
        m.get(palette);palette.position(palette.position()+16);
    }
    static void finish(){palette.flip();paletteRevision++;}
    void release(){
        VertexBuffer old=mesh;mesh=null;
        if(old==null)return;
        if(RenderSystem.isOnRenderThread())old.close();
        else RenderSystem.recordRenderCall(old::close);
    }
    private void upload(float[] bind,int[] index,int[] ids,float[] weights,int[] colors){
        BufferBuilder b=new BufferBuilder(index.length*DefaultVertexFormat.NEW_ENTITY.getVertexSize()/6+64);
        b.begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.NEW_ENTITY);
        for(int i:index){
            int j=i*4,k=i*8;
            int bones=ids[j]|ids[j+1]<<8|ids[j+2]<<16|ids[j+3]<<24;
            b.vertex(bind[k],bind[k+1],bind[k+2],weights[j],weights[j+1],weights[j+2],weights[j+3],
                    bind[k+6],bind[k+7],bones,colors[i],bind[k+3],bind[k+4],bind[k+5]);
        }
        mesh=new VertexBuffer(VertexBuffer.Usage.STATIC);
        mesh.bind();
        try {mesh.upload(b.end());} finally {VertexBuffer.unbind();}
    }
    void draw(float[] bind,int[] index,int[] ids,float[] weights,int[] colors,ResourceLocation texture,
              int kind,float vocal,int light){
        if(mesh==null)upload(bind,index,ids,weights,colors);
        var type=kind>=3 && vocal<0?RenderType.entityTranslucent(texture):RenderType.entityCutoutNoCull(texture);
        type.setupRenderState();
        try {
            shader.kind=kind;shader.vocal=vocal;shader.light=light;
            mesh.bind();
            mesh.drawWithShader(RenderSystem.getModelViewMatrix(),RenderSystem.getProjectionMatrix(),shader);
        } finally {VertexBuffer.unbind();type.clearRenderState();}
    }
}
