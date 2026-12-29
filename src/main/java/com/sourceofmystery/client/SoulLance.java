package com.sourceofmystery.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.sourceofmystery.SourceOfMystery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.io.*;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;

/** Optional rigid weapon, authored with the grip at the origin and the tip on -Z. */
final class SoulLance {
    static SoulLance active;
    private static final ResourceLocation MATERIAL=id("soul_lance_material");
    private static ResourceLocation id(String file){
        return new ResourceLocation(SourceOfMystery.MOD_ID,"textures/entity/coralie/"+file);
    }
    final DragonSkin mesh=new DragonSkin();
    private final float[] data,weights;
    private final int[] index,joints,tints;
    private final Vector3f p=new Vector3f(),n=new Vector3f();
    private NativeImage pixels;

    static void reload(ResourceManager rm){
        if(active!=null){
            active.mesh.release();
            if(active.pixels!=null)active.pixels.close();
            else Minecraft.getInstance().getTextureManager().release(MATERIAL);
            active=null;
        }
        var geometry=rm.getResource(id("lithic.bin.gz"));
        var texture=rm.getResource(id("lithic.png"));
        if(geometry.isEmpty()||texture.isEmpty())return;
        try(var in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(geometry.get().open())));
            var image=texture.get().open()){
            active=new SoulLance(in,image);
            SourceOfMystery.LOGGER.info("Soul lance: {} vertices, {} triangles",active.tints.length,active.index.length/3);
        }catch(IOException|RuntimeException failure){
            SourceOfMystery.LOGGER.warn("Missing or invalid lance asset, using legacy spear",failure);
        }
    }
    private SoulLance(DataInputStream in,InputStream texture)throws IOException{
        if(in.readInt()!=0x4c544831)throw new IOException("Unknown spear mesh");
        int size=in.readInt(),count=in.readInt();
        if(size<=0||size>65535||count<3||count%3!=0||count>120000)throw new IOException("Spear bounds");
        data=new float[size*8];index=new int[count];weights=new float[size*4];joints=new int[size*4];tints=new int[size];
        Arrays.fill(tints,0xffffff);
        for(int i=0;i<size;i++)weights[4*i]=1;
        for(int i=0;i<data.length;i++)data[i]=in.readFloat();
        for(int i=0;i<count;i++)if((index[i]=in.readUnsignedShort())>=size)throw new IOException("Spear index");
        pixels=NativeImage.read(texture);
        // Shared material pass once per reload, identical on the CPU and GPU.
        for(int y=0;y<pixels.getHeight();y++)for(int x=0;x<pixels.getWidth();x++){
            int abgr=pixels.getPixelRGBA(x,y),r=abgr&255,g=abgr>>8&255,b=abgr>>16&255;
            float value=(r*.24f+g*.65f+b*.11f)/255;
            int rgb;
            if(g>b+36&&g>=r-4)rgb=mix(0x6020b3,0xf3cfff,value);
            else if(r>b+40&&r>g+24)rgb=mix(0x291348,0xc899ff,value);
            else if(value<.29f)rgb=mix(0x100e1b,0x463060,value/.29f);
            else if(value<.59f)rgb=mix(0x463060,0x9774c5,(value-.29f)/.30f);
            else rgb=mix(0x9774c5,0xf5f5ff,(value-.59f)/.41f);
            pixels.setPixelRGBA(x,y,(abgr&0xff000000)|(rgb&255)<<16|(rgb&0xff00)|(rgb>>16));
        }
    }
    private static int mix(int a,int b,float f){
        int color=0;
        for(int s=0;s<=16;s+=8)color|=Math.round((a>>s&255)*(1-f)+(b>>s&255)*f)<<s;
        return color;
    }
    void draw(Matrix4f grip,MultiBufferSource buffers,int light,float alpha){
        if(pixels!=null){
            Minecraft.getInstance().getTextureManager().register(MATERIAL,new DynamicTexture(pixels));
            pixels=null;
        }
        light=LightTexture.FULL_BRIGHT;
        if(DragonSkin.supported(buffers)){
            DragonSkin.start();DragonSkin.joint(grip);DragonSkin.finish();
            mesh.draw(data,index,joints,weights,tints,MATERIAL,9,alpha<1?-alpha:0,light);
            return;
        }
        float value=DragonSkin.highlight(9);
        var out=DragonSkin.begin(buffers.getBuffer(alpha<1?RenderType.entityTranslucent(MATERIAL):RenderType.entityCutoutNoCull(MATERIAL)));
        for(int j=0;j<index.length;j+=3)for(int k=0;k<4;k++){
            int i=8*index[j+Math.min(k,2)];
            grip.transformPosition(data[i],data[i+1],data[i+2],p);
            grip.transformDirection(data[i+3],data[i+4],data[i+5],n).normalize();
            out.vertex(p.x,p.y,p.z,value,value,value,alpha,data[i+6],data[i+7],OverlayTexture.NO_OVERLAY,light,n.x,n.y,n.z);
        }
        DragonSkin.end(out);
    }
}