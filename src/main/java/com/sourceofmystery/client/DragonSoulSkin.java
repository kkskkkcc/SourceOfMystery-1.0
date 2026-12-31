package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sourceofmystery.SourceOfMystery;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.GeoBone;
import com.sourceofmystery.entity.DragonSoulBoss;
import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Optional local skin. GeckoLib still owns the animation clocks, transforms and weapon. */
final class DragonSoulSkin {
    private static final List<String> MATERIALS=List.of("face","iris","armor","skin","hair","wing");
    static DragonSoulSkin active;
    private final Map<String,Matrix4f> bones=new LinkedHashMap<>();
    private final DragonSoulPose rig=new DragonSoulPose();
    private final Matrix4f root=new Matrix4f();
    final Matrix4f weapon=new Matrix4f(),gripFrame=new Matrix4f(),effectFrame=new Matrix4f();
    GeoBone spear;
    private final SoulDeformation deform;
    private final Part[] parts;
    private final Matrix4f[] pose;
    private final Matrix4f[] rigid;
    private static ResourceLocation file(String name){
        return new ResourceLocation(SourceOfMystery.MOD_ID,"textures/entity/coralie/"+name);
    }
    static void reload(ResourceManager rm){
        SoulLance.reload(rm);
        if(active!=null)for(var p:active.parts)p.gpu.release();
        active=null;
        var resource=rm.getResource(file("soul.bin.gz"));
        if(resource.isEmpty())return;
        try(var input=new DataInputStream(new BufferedInputStream(new GZIPInputStream(resource.get().open())))){
            active=new DragonSoulSkin(input,rm);
            SourceOfMystery.LOGGER.info("Dragon soul skin loaded: {} joints, {} materials",active.pose.length,active.parts.length);
        }catch(IOException|RuntimeException ex){
            SourceOfMystery.LOGGER.warn("Cannot load local dragon soul skin, keeping default model",ex);
        }
    }
    private DragonSoulSkin(DataInputStream in,ResourceManager rm)throws IOException {
        if(in.readInt()!=0x534f5533)throw new IOException("Bad SOU3 header");
        int n=in.readUnsignedShort(),count=in.readUnsignedShort();
        if(n<1||n>75||count!=MATERIALS.size())throw new IOException("Bad soul palette");
        for(int i=0;i<n;i++)bones.put(in.readUTF(),new Matrix4f());
        if(bones.size()!=n)throw new IOException("Duplicate bone");
        motion=bones.containsKey("Digit106") && rm.getResource(new ResourceLocation(SourceOfMystery.MOD_ID,"animations/entity/coralie.animation.json")).isPresent();
        var phases=rm.getResource(PHASES);
        if(motion && phases.isPresent() && rm.getResource(new ResourceLocation(SourceOfMystery.MOD_ID,"animations/entity/coralie_clocks.animation.json")).isPresent()){
            try(var stream=new DataInputStream(new BufferedInputStream(phases.get().open()))){
                library=new DragonSoulMotion(stream);
            }
        }else library=null;
        pose=bones.values().toArray(Matrix4f[]::new);
        rigid=new Matrix4f[n];
        Arrays.setAll(rigid,i->new Matrix4f());
        deform=new SoulDeformation(n);
        parts=new Part[count];
        for(int i=0;i<count;i++){
            parts[i]=new Part(in,n);
            if(rm.getResource(parts[i].texture).isEmpty())throw new IOException("Missing "+parts[i].texture);
        }
        // Older SOU3 packs retain their original three packed expression channels.
        var table=rm.getResource(EXPRESSIONS);
        if(table.isPresent()){
            try(var stream=table.get().open();var image=com.mojang.blaze3d.platform.NativeImage.read(stream)){
                if(image.getWidth()!=256||image.getHeight()!=256)throw new IOException("Invalid expression table");
                int vertex=0;
                for(int kind=3;kind<=4;kind++)for(Part p:parts)if(p.kind==kind){
                    p.offsets=new byte[p.colors.length*DragonSoulFace.CHANNELS*3];
                    int b=0;
                    for(int i=0;i<p.colors.length;i++){
                        p.colors[i]=vertex++;
                        int index=p.colors[i]*DragonSoulFace.CHANNELS;
                        for(int k=index;k<index+DragonSoulFace.CHANNELS;k++){
                            int xyz=image.getPixelRGBA(k&255,k>>8);
                            for(int axis=0;axis<3;axis++)p.offsets[b++]=(byte)(((xyz>>(axis*8))&255)-128);
                        }
                    }
                }
                expressive=true;
            }
        }
    }
    private final DragonSoulFace face=new DragonSoulFace();
    private static final ResourceLocation EXPRESSIONS=file("expressions.png");
    private boolean expressive;
    final boolean motion;
    private final DragonSoulMotion library;
    boolean usesMotionPlayer(){return library!=null;}
    private final Map<DragonSoulBoss,DragonSoulMotion.Player> players=new WeakHashMap<>();
    private final Map<DragonSoulBoss,FootPlant> plants=new WeakHashMap<>();
    // The boss normally hovers above its target. Ground the whole pose at the
    // right boot, without moving the authoritative hitbox or dragging the
    // foot along with late network corrections to position or facing.
    private static final class FootPlant {
        private int revision;
        private boolean pinned;
        private double x,y,z,level;
        private float facing;

        void apply(DragonSoulBoss entity,float partial,float yaw,float sin,float cos,float weight,Matrix4f root){
            var pos=entity.getPosition(partial);
            if(revision!=entity.soulActionRevision() || pos.distanceToSqr(x,y,z)>9 || weight<=0){
                pinned=false;
                revision=entity.soulActionRevision();
            }
            if(!pinned){
                x=pos.x;y=pos.y;z=pos.z;facing=yaw;
                double px=x-(cos*DragonSoulPose.PLANT_X-sin*DragonSoulPose.PLANT_Z)/16;
                double pz=z-(sin*DragonSoulPose.PLANT_X+cos*DragonSoulPose.PLANT_Z)/16;
                var start=new net.minecraft.world.phys.Vec3(px,y+1.125,pz);
                var hit=entity.level().clip(new net.minecraft.world.level.ClipContext(start,start.add(0,-4.125,0),
                        net.minecraft.world.level.ClipContext.Block.COLLIDER,
                        net.minecraft.world.level.ClipContext.Fluid.NONE,entity));
                // Preserve aerial attacks over voids and deep drop-offs.
                level=hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK?hit.getLocation().y:y;
                pinned=weight>=.99999f;
            }
            float dx=(float)(x-pos.x),dz=(float)(z-pos.z);
            root.translate((-cos*dx-sin*dz)*weight,(float)(level-pos.y)*weight,(sin*dx-cos*dz)*weight)
                    .rotateY(net.minecraft.util.Mth.wrapDegrees(yaw-facing)*net.minecraft.util.Mth.DEG_TO_RAD*weight);
        }
    }

    private static final ResourceLocation PHASES=new ResourceLocation(SourceOfMystery.MOD_ID,
            "animations/entity/coralie.animation.bin");
    private float blink,voice,width,brow;
    private static float unit(float v){return Math.max(0,Math.min(1,v));}
    void capture(GeoBone bone,Matrix4f m){
        String name=bone.getName();
        switch(name){
            case "Root" -> {root.set(m);
                if(library!=null)root.translate(bone.getPosX()/16,-bone.getPosY()/16,-bone.getPosZ()/16);
                spear=null;blink=voice=width=brow=0;}
            case "RightEyelid" -> blink=unit((1-bone.getScaleY())/.9f);
            case "Mouth" -> {
                voice=unit((bone.getScaleY()-1)/1.85f);
                width=unit((bone.getScaleX()-1)/.15f);
            }
            case "RightEyebrow" -> brow=bone.getRotZ();
            case "longspear" -> spear=bone;
        }
        if(library==null)rig.channel(name,bone.getRotX(),bone.getRotY(),bone.getRotZ());
    }
    private final Matrix4f ghostRoot=new Matrix4f(),relativeRoot=new Matrix4f();
    private final Matrix4f localGrip=new Matrix4f(),localWeapon=new Matrix4f();
    private float shut,mouth,glare;

    void prepareGhosts(Matrix4f view){
        ghostRoot.set(view).invert();
        ghostRoot.mul(root,relativeRoot);
        ghostRoot.mul(gripFrame,localGrip);
        ghostRoot.mul(weapon,localWeapon);
    }

    void draw(MultiBufferSource buffers,int light,DragonSoulBoss entity,float partial,float alpha,Matrix4f ghostView){
        // Reuse this render pass's expression and joint palette for echoes.
        if(ghostView!=null){
            ghostView.mul(relativeRoot,ghostRoot);
            ghostView.mul(localGrip,gripFrame);
            ghostView.mul(localWeapon,weapon);
            submit(buffers,light,entity.hurtTime>0,alpha,ghostRoot);
            return;
        }
        float time=entity.tickCount+partial;
        float pain=unit((entity.hurtTime-partial-4)/4);
        float focus=entity.soulFocus(partial);
        if(expressive){
            float t=time-entity.soulActionStart();
            float challenge="taunt".equals(entity.soulAction())?unit((t-2)/7)*unit((31-t)/9):0;
            face.solve(time,entity.getId(),focus,pain,blink,voice,width,brow,challenge);
        }
        if(library!=null){
            var player=players.computeIfAbsent(entity,ignored->library.new Player());
            float yaw=net.minecraft.util.Mth.rotLerp(partial,entity.yBodyRotO,entity.yBodyRot);
            float sin=net.minecraft.util.Mth.sin(yaw*net.minecraft.util.Mth.DEG_TO_RAD);
            float cos=net.minecraft.util.Mth.cos(yaw*net.minecraft.util.Mth.DEG_TO_RAD);
            float dx=(float)(entity.getX()-entity.xo)*16, dz=(float)(entity.getZ()-entity.zo)*16;
            float dy=(float)(entity.getY()-entity.yo)*16;
            // A teleport must not deliver an impulse proportional to its distance.
            if(dx*dx+dy*dy+dz*dz>24*24)dx=dy=dz=0;
            player.inertia.travel(-yaw,-cos*dx-sin*dz,dy,cos*dz-sin*dx);
            player.update(time,entity.soulBase(),entity.soulAction(),entity.soulActionRevision(),entity.soulActionStart());
            player.apply(rig);
            float contact=rig.plantWeight();
            if(contact>0)plants.computeIfAbsent(entity,ignored->new FootPlant())
                    .apply(entity,partial,yaw,sin,cos,contact,root);
            root.translate(-player.pose[0]/16,player.pose[1]/16,player.pose[2]/16);
        }
        rig.solve(time,face.yaw,face.nod,face.tilt);
        for(var entry:bones.entrySet())entry.getValue().set(rig.joints.get(entry.getKey()));
        DragonSoulPose.world(root,rig.spear,weapon);
        gripFrame.set(weapon).translate(4.5f/16,20.5f/16,13.75f/12).scale(1/.51f,1/.51f,1/.75f)
                .translate(0,0,rig.gripOffset/16);
        boolean kick="kick".equals(entity.soulAction());
        DragonSoulPose.world(root,rig.joints.get(kick?"LeftFoot":"LeftHand"),effectFrame);
        if(kick)effectFrame.translate(-1.5f/16,.65f/16,-1.21f/16);
        else effectFrame.translate(-11.6f/16,23.62f/16,.88f/16);
        // The custom lance is drawn separately from the Gecko controller.
        // Suppress the held mesh and its trail for the full projectile flight.
        if("recall".equals(entity.soulBase()))spear=null;
        if(spear!=null)weapon.scale(spear.getScaleX(),spear.getScaleY(),spear.getScaleZ());
        shut=Math.max(blink,pain*pain*(3-2*pain));
        glare=(.78f+.19f*focus+.03f*(float)Math.sin(time*.087f))*(1-shut);
        mouth=Math.max(voice,pain*.28f);
        deform.prepare(pose);
        submit(buffers,light,entity.hurtTime>0,alpha,root);
    }
    private void submit(MultiBufferSource buffers,int light,boolean hurt,float alpha,Matrix4f root){
        boolean fast=DragonSkin.supported(buffers);
        if(fast){
            int atlas=expressive?net.minecraft.client.Minecraft.getInstance().getTextureManager().getTexture(EXPRESSIONS).getId():0;
            DragonSkin.expression(shut,mouth,glare,face.weights,atlas);
            deform.upload(root);
        }else{
            // Single-joint vertices share the exact rigid transform. Rebuild it
            // once per bone and view, including each displaced afterimage.
            for(int i=0;i<pose.length;i++)DragonSoulPose.world(root,pose[i],rigid[i]);
        }
        for(Part p:parts){
            if(fast)p.gpu.draw(p.bind,p.index,p.ids,p.weights,p.colors,p.texture,p.kind,alpha<1?-alpha:hurt?1:0,light);
            else p.drawCpu(buffers,root,deform,rigid,light,hurt,alpha,shut,mouth,glare,face.weights);
        }
    }

    private static final class Part {
        final DragonSkin gpu=new DragonSkin();
        final ResourceLocation texture;
        final int kind;
        final int[] ids,index,colors;
        final float[] bind,weights;
        private float[] temp;
        private byte[] offsets;
        Part(DataInputStream in,int n)throws IOException{
            String name=in.readUTF();
            kind=MATERIALS.indexOf(name)+3;
            if(kind<3)throw new IOException("Unknown soul material");
            texture=file(name+".png");
            int vertices=in.readInt(),indices=in.readInt();
            if(vertices<1||vertices>65535||indices<3||indices>200000||indices%3!=0)throw new IOException("Bad soul geometry");
            bind=new float[8*vertices];weights=new float[4*vertices];ids=new int[4*vertices];
            colors=new int[vertices];Arrays.fill(colors,0xffffff);
            for(int i=0;i<vertices;i++){
                for(int k=0;k<8;k++)bind[8*i+k]=in.readFloat();
                int count=in.readUnsignedByte();
                if(count<1||count>4)throw new IOException("Invalid weight count");
                for(int k=4*i;k<4*i+count;k++){
                    ids[k]=in.readUnsignedByte();weights[k]=in.readFloat();
                    if(ids[k]>=n||!(weights[k]>0&&weights[k]<=1))throw new IOException("Invalid joint or weight");
                }
                if(kind==3||kind==4){
                    colors[i]=((in.readByte()+128)<<16)|((in.readByte()+128)<<8)|(in.readByte()+128);
                    if(count!=1)throw new IOException("Expected rigid facial binding");
                    // Unused joint slots carry the independent brow / eye / lip expression.
                    for(int k=1;k<4;k++)ids[i*4+k]=in.readByte()+128;
                }
            }
            index=new int[indices];
            for(int i=0;i<indices;i++){
                index[i]=in.readUnsignedShort();
                if(index[i]>=vertices)throw new IOException("Invalid vertex index");
            }
        }
        void drawCpu(MultiBufferSource buffers,Matrix4f root,SoulDeformation deform,Matrix4f[] rigid,int light,boolean hurt,float alpha,float blink,float voice,float glare,float[] channels){
            if(temp==null)temp=new float[colors.length*6];
            VertexConsumer out=buffers.getBuffer(alpha<1?RenderType.entityTranslucent(texture):RenderType.entityCutoutNoCull(texture));
            out=DragonSkin.begin(out);
            int packed=LightTexture.FULL_BRIGHT;
            float value=DragonSkin.highlight(kind);
            float red=value*(kind==8?1.08f:1)*(alpha<1?.72f:1);
            float green=value*(alpha<1?.48f:1);
            int overlay=OverlayTexture.pack(0,OverlayTexture.v(hurt));
            for(int i=0;i<colors.length;i++){
                int j=i*8;
                float x=bind[j],y=bind[j+1],z=bind[j+2],nx=bind[j+3],ny=bind[j+4],nz=bind[j+5];
                if(offsets!=null){
                    int base=i*DragonSoulFace.CHANNELS*3;
                    for(int k=0;k<channels.length;k++){
                        if(channels[k]==0)continue;
                        int at=base+k*3;
                        float scale=channels[k]/3200;
                        x+=offsets[at]*scale;y+=offsets[at+1]*scale;z+=offsets[at+2]*scale;
                    }
                }else if(kind==3||kind==4){
                    float w=(y>2.14f?blink:voice)/3200;
                    int v=colors[i];
                    x+=(ids[i*4+1]-128)*glare/3200;y+=(ids[i*4+2]-128)*glare/3200;z+=(ids[i*4+3]-128)*glare/3200;
                    x+=((v>>16)-128)*w;y+=(((v>>8)&255)-128)*w;z+=((v&255)-128)*w;
                }
                Matrix4f m=weights[i*4+1]==0?rigid[ids[i*4]]:deform.blend(ids,weights,i*4,root);
                float a=m.m00()*x+m.m10()*y+m.m20()*z+m.m30();
                float b=m.m01()*x+m.m11()*y+m.m21()*z+m.m31();
                float c=m.m02()*x+m.m12()*y+m.m22()*z+m.m32();
                float d=m.m00()*nx+m.m10()*ny+m.m20()*nz;
                float e=m.m01()*nx+m.m11()*ny+m.m21()*nz;
                float f=m.m02()*nx+m.m12()*ny+m.m22()*nz;
                int k=i*6;float inv=1f/(float)Math.sqrt(Math.max(1e-8f,d*d+e*e+f*f));
                temp[k]=a;temp[k+1]=b;temp[k+2]=c;temp[k+3]=d*inv;temp[k+4]=e*inv;temp[k+5]=f*inv;
            }
            for(int j=0;j<index.length;j+=3)for(int k=0;k<4;k++){
                int i=index[j+Math.min(k,2)],o=i*6;
                out.vertex(temp[o],temp[o+1],temp[o+2],red,green,value,alpha,
                        bind[i*8+6],bind[i*8+7],overlay,packed,temp[o+3],temp[o+4],temp[o+5]);
            }
            DragonSkin.end(out);
        }
    }
}