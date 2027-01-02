package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.cinematic.BlackDragonStance;
import com.sourceofmystery.cinematic.BlackDragonTurn;
import com.sourceofmystery.cinematic.BlackDragonNeck;
import com.sourceofmystery.cinematic.BlackDragonSweep;
import com.sourceofmystery.cinematic.BlackDragonRake;
import com.sourceofmystery.cinematic.BlackDragonCombatMotion;
import com.sourceofmystery.cinematic.BlackDragonCast;
import com.sourceofmystery.cinematic.BlackDragonFlight;
import com.sourceofmystery.entity.LegendaryBlackDragon;
import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import java.io.*;
import java.util.zip.GZIPInputStream;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;
import static com.sourceofmystery.cinematic.BlackDragonEntranceMotion.*;

/** Bone pivots are stored in bind space. Skin each indexed vertex once, reusing primitive arrays. */
final class BlackDragonRig {
    static ResourceLocation asset(String file){return new ResourceLocation("sourceofmystery","textures/entity/black_dragon/"+file);}
    static final ResourceLocation BODY=asset("body.png");
    private static final ResourceLocation[] MAP={BODY,new ResourceLocation("sourceofmystery","textures/entity/outsider/white.png"),asset("eye.png")};
    private static final ResourceLocation GLOW=new ResourceLocation("sourceofmystery","textures/cinematic/divine/flare_01.png");
    private static volatile BlackDragonRig active;
    private static final int BONE_COUNT=148;
    private static Vec3 nearTrail=Vec3.ZERO,farTrail=Vec3.ZERO;
    static final Vec3[] INTRO_TIPS={Vec3.ZERO,Vec3.ZERO,Vec3.ZERO};
    static void streak(Vec3 near,Vec3 far){nearTrail=near;farTrail=far;}
    private final Bone[] bones;
    private BlackDragonTurn history;
    private float framePartial;
    private final int leftTipIndex,rightTipIndex,tailTipIndex,jawIndex;
    private final Quaternionf[] closePose=new Quaternionf[BONE_COUNT];
    private final BlackDragonFooting footing;
    private final BlackDragonAirChain airChain;
    private final Quaternionf blend=new Quaternionf(),sweep=new Quaternionf(),parentSweep=new Quaternionf();
    private final Matrix4f basis=new Matrix4f(),joint=new Matrix4f();
    private final Mesh[][] lod=new Mesh[2][];
    record Bone(String name,int parent,float x,float y,float z,Matrix4f mat){}
    static void reload(ResourceManager manager){
        try(var in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(manager.open(asset("rig.bin.gz")))))){
            var previous=active;
            active=new BlackDragonRig(in);
            if(previous!=null)for(var lod:previous.lod)for(Mesh m:lod)m.gpu.release();
        } catch(IOException|RuntimeException ex){SourceOfMystery.LOGGER.error("Invalid black dragon rig",ex);}
    }
    private BlackDragonRig(DataInputStream in)throws IOException {
        if(in.readInt()!=0x42445231 || in.readInt()!=BONE_COUNT)throw new IOException("Expected Prime BDR1 / 148 bones");
        bones=new Bone[BONE_COUNT];
        for(int i=0;i<bones.length;i++){
            bones[i]=new Bone(in.readUTF(),in.readInt(),in.readFloat(),in.readFloat(),in.readFloat(),new Matrix4f());
            if(bones[i].parent>=i)throw new IOException("Invalid bone tree");
        }
        int lt=-1,rt=-1,tt=-1,jaw=-1;
        for(int i=0;i<bones.length;i++){
            switch(bones[i].name){
                case "wing.ray1.05.L" -> lt=i;
                case "wing.ray1.05.R" -> rt=i;
                case "tail.17" -> tt=i;
                case "jaw" -> jaw=i;
            }
        }
        leftTipIndex=lt;rightTipIndex=rt;tailTipIndex=tt;jawIndex=jaw;
        footing=new BlackDragonFooting(bones);
        airChain=new BlackDragonAirChain(bones,tt);
        bindStreamline();
        for(int i=0;i<2;i++){
            int n=in.readInt();
            if(n<1||n>12)throw new IOException("Invalid mesh count");
            lod[i]=new Mesh[n];
            for(int k=0;k<n;k++)lod[i][k]=new Mesh(in);
        }
    }
    // Rest-space X points from pelvis to snout. Fold the wing as a Z: humerus
    // aft, forearm forward, fingers trailing along the tail. Aim each segment in
    // model space, then store its parent-relative rotation for blending at runtime.
    private void bindStreamline(){
        var world=new Quaternionf[BONE_COUNT];
        for(int i=0;i<bones.length;i++){
            Bone b=bones[i];
            String n=b.name;
            float side=n.endsWith(".L")?1:-1;
            Quaternionf parent=b.parent<0?new Quaternionf():world[b.parent];
            Quaternionf q=new Quaternionf(parent);
            switch(n){
                case "spine.01" -> q.rotationY(.88f);
                case "spine.02" -> q.rotationY(1.00f);
                case "neck.01","neck.02" -> q.rotationY(1.29f);
                case "neck.03" -> q.rotationY(1.07f);
                case "neck.04" -> q.rotationY(.52f);
                case "neck.05" -> q.rotationY(-.17f);
                case "head" -> q.rotationY(-.32f);
                case "jaw" -> q.rotateY(.04f);
                case "wing.root.L","wing.root.R" -> q.rotationY(.55f);
                case "wing.arm.L","wing.arm.R" -> aimBone(q,i,i+1,-1,.02f*side,.10f);
                case "wing.forearm.L","wing.forearm.R" -> aimBone(q,i,i+1,1,-.066f*side,.03f);
                case "wing.hook.L","wing.hook.R" -> q.rotationZ(-.48f*side).rotateY(-.12f);
                case "wing.web.L","wing.web.R" -> q.rotationZ(.67f*side).rotateY(-.49f);
                case "shoulder.L","shoulder.R" -> aimBone(q,i,i+1,-.4f,side,-.32f);
                case "arm.L","arm.R" -> aimBone(q,i,i+1,-1,-.16f*side,-.48f);
                case "forearm.L","forearm.R" -> aimBone(q,i,i+1,-1,-.095f*side,-.22f);
                case "hand.L","hand.R" -> aimBone(q,i,i+2,-1,-.15f*side,-.1f);
                case "thigh.L","thigh.R" -> aimBone(q,i,i+1,-.8f,.48f*side,-.65f);
                case "shin.L","shin.R" -> aimBone(q,i,i+1,-1,-.12f*side,-.11f);
                case "hock.L","hock.R" -> aimBone(q,i,i+1,-1,-.28f*side,.1f);
                case "foot.L","foot.R" -> aimBone(q,i,i+2,-1,.025f*side,.07f);
                default -> {
                    if(n.startsWith("wing.ray")){
                        int finger=n.charAt(8)-'1';
                        if(bones[i+1].name.startsWith("wing.ray") && bones[i+1].parent==i)
                            aimBone(q,i,i+1,-1,(.007f-.025f*finger)*side,-.071f-.067f*finger);
                        else if(finger<2){
                            // The terminal rays have no child joint. Aim the actual membrane tips.
                            Vector3f tip=finger==0?new Vector3f(-.22f,-2.71f*side,-4.58f)
                                    :new Vector3f(-2.07f,.21f*side,-5.58f);
                            q.transform(tip);
                            q.premul(new Quaternionf().rotationTo(tip.x,tip.y,tip.z,-1,-.21f*side,-.025f)).normalize();
                        }
                    }else if(n.startsWith("tail.") && i+1<bones.length && bones[i+1].name.startsWith("tail.")){
                        float k=(n.charAt(5)-'0')*10+n.charAt(6)-'0';
                        aimBone(q,i,i+1,-1,.055f*(float)Math.sin(k*.49f),-.015f);
                    }
                }
            }
            world[i]=q;
            closePose[i]=new Quaternionf(parent).conjugate().mul(q).normalize();
        }
    }
    private void aimBone(Quaternionf q,int start,int end,float x,float y,float z){
        Bone a=bones[start],b=bones[end];
        Vector3f v=q.transform(new Vector3f(b.x-a.x,b.y-a.y,b.z-a.z));
        q.premul(new Quaternionf().rotationTo(v.x,v.y,v.z,x,y,z)).normalize();
    }
    static void draw(PoseStack ps,MultiBufferSource out,float yaw,float pitch,float bank,float clock,
                     Move m,float t,float flight,float bend,float compression,float roar,boolean distant,int light,float gait,float stride,float turn,float pain,Vec3 ground) {
        pose(ps,out,yaw,pitch,bank,clock,m,t,flight,bend,compression,roar,distant,light,gait,stride,turn,pain,false,ground,null,null,0);
    }
    static void drawCast(PoseStack ps,MultiBufferSource out,BlackDragonCast cast,BlackDragonTurn history,float partial,float yaw,float pitch,float bank,float clock,
                     Move m,float t,float flight,float bend,float compression,float roar,boolean distant,int light,float gait,float stride,float turn,float pain,Vec3 ground) {
        pose(ps,out,yaw,pitch,bank,clock,m,t,flight,bend,compression,roar,distant,light,gait,stride,turn,pain,false,ground,cast,history,partial);
    }
    static void drawIntro(PoseStack ps,MultiBufferSource out,float yaw,float pitch,float bank,float clock,
                     Move m,float t,float flight,float bend,float compression,float roar,boolean distant,int light,float gait,float stride,float turn,float pain,Vec3 ground) {
        pose(ps,out,yaw,pitch,bank,clock,m,t,flight,bend,compression,roar,distant,light,gait,stride,turn,pain,true,ground,null,null,0);
    }
    private static void pose(PoseStack ps,MultiBufferSource out,float yaw,float pitch,float bank,float clock,
                     Move m,float t,float flight,float bend,float compression,float roar,boolean distant,int light,float gait,float stride,float turn,float pain,boolean intro,Vec3 ground,BlackDragonCast cast,BlackDragonTurn history,float partial) {
        var rig=active;
        if(rig==null)return;
        boolean flash=intro && clock>=RISE && clock<RELEASE+1;
        float streak=intro?(float)wake(clock):0;
        var view=ps.last().pose();
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-yaw));
        float scale=LegendaryBlackDragon.SCALE;
        ps.scale(scale,scale,scale);
        ps.translate(0,6,0);
        ps.mulPose(Axis.XP.rotationDegrees(-pitch));
        ps.mulPose(Axis.ZP.rotationDegrees(bank));
        ps.translate(0,-6,0);
        rig.history=history;
        rig.framePartial=partial;
        float vocal=rig.articulate(yaw,bank,clock,m,t,flight,bend,compression,roar,gait,stride,turn,pain,intro,ground,cast);
        rig.history=null;
        float shaderVocal=intro && clock>=BELLOW-22 && clock<BELLOW
                ?Math.max(vocal,.38f*(float)inhaleCharge(clock)):vocal;
        if(intro && clock>=RISE && clock<=IMPACT+8){
            sampleTip(rig,rig.leftTipIndex,ps.last().pose(),0);
            sampleTip(rig,rig.rightTipIndex,ps.last().pose(),1);
            sampleTip(rig,rig.tailTipIndex,ps.last().pose(),2);
        }
        var parts=rig.lod[distant ? 1 : 0];
        if(DragonSkin.supported(out)){
            // Bind positions are in Blender XYZ. Swizzle to game YZX once per bone.
            rig.basis.set(ps.last().pose()).rotate(new Quaternionf(-.5f,-.5f,-.5f,.5f));
            DragonSkin.start();
            for(Bone b:rig.bones)DragonSkin.joint(rig.basis.mul(b.mat,rig.joint));
            DragonSkin.finish();
            for(Mesh mesh:parts)
                mesh.gpu.draw(mesh.bind,mesh.index,mesh.ids,mesh.weights,mesh.color,MAP[mesh.kind],mesh.kind,shaderVocal,light);
        }else for(Mesh mesh:parts){
            mesh.skin(rig.bones,shaderVocal,ps.last());
            mesh.emit(out,light,1,0,0,0);
        }
        if(flash || streak>0){
            // Skin only the low-LOD body mesh for fast crimson-violet speed echoes.
            Mesh echo=rig.lod[1][0];
            echo.skin(rig.bones,shaderVocal,ps.last());
            for(int i=0;i<2;i++){
                Vec3 trail=i==0?nearTrail:farTrail;
                float x=(float)trail.x,y=(float)trail.y,z=(float)trail.z;
                float dx=view.m00()*x+view.m10()*y+view.m20()*z;
                float dy=view.m01()*x+view.m11()*y+view.m21()*z;
                float dz=view.m02()*x+view.m12()*y+view.m22()*z;
                float alpha=flash?(i==0?.28f:.13f):streak*(i==0?.34f:.16f);
                if(alpha>.02f){
                    if(i==0)echo.emitTinted(out,LightTexture.FULL_BRIGHT,alpha,dx,dy,dz,.85f,.22f,1f);
                    else echo.emitTinted(out,LightTexture.FULL_BRIGHT,alpha,dx,dy,dz,1f,.16f,.34f);
                }
            }
            ps.popPose();
            return;
        }
        if(intro && clock>=IMPACT && clock<CLEAR){ps.popPose();return;}
        glints(ps,out,rig,1,1);
        ps.popPose();
    }
    private static void sampleTip(BlackDragonRig rig,int index,Matrix4f pose,int slot){
        if(index<0){INTRO_TIPS[slot]=null;return;}
        Bone b=rig.bones[index];
        Vector3f p=b.mat.transformPosition(b.x,b.y,b.z,new Vector3f());
        Vector3f world=pose.transformPosition(p.y,p.z,p.x,new Vector3f());
        INTRO_TIPS[slot]=new Vec3(world.x,world.y,world.z);
    }
    private float articulate(float yaw,float bank,float clock,Move m,float t,float flight,float bend,float compression,
                             float roar,float gait,float stride,float turn,float pain,boolean intro,Vec3 ground,BlackDragonCast cast){
        float slim=intro?streamlined(clock):0;
        float closedWings=intro?fold(clock):0;
        float lumbarLag=intro?hipPitch(clock):0;
        float steer=intro?hipYaw(clock):0;
        float lead=intro?(float)Math.toRadians(verticalPitch(clock)-verticalPitch(clock+1.6)):0;
        float curve=intro?(float)pulse(clock,RISE,RISE+4,IMPACT-3,IMPACT+4):0;
        float hit=m.weight(t),wind=m.windup(t);
        var stance=intro?BlackDragonStance.landing(clock,bend):BlackDragonStance.combat(m,t);
        float low=stance.weight();
        // Reset the idle phase under the opaque impact cloud. Match the live boss on handoff.
        float motion=intro && clock>=IMPACT+10?clock-END:clock;
        float wave=(float)Math.sin(motion*.11);
        float idle=m==Move.REST?1:(float)(1-ease(t,0,9)+ease(t,m.duration-10,m.duration));
        var air=!intro && m.airborne()?(cast==null?new BlackDragonTurn.Air(m,t,history,framePartial):cast.curve()):null;
        float flex=air==null?0:air.weight;
        float load=flex*(history==null?0:history.airTurn(framePartial,3));
        var left=new BlackDragonWings(m,t,motion,flight,compression,bank,1,turn,intro);
        var right=new BlackDragonWings(m,t,motion,flight,compression,bank,-1,turn,intro);
        float hip=history==null?0:history.hips(framePartial);
        float pivot=turn*(1-flight);
        float sway=pivot*(float)Math.sin(motion*.48);
        // The hips lead a grounded sweep, the breastbone follows, then the skull.
        float sweepDrive=m==Move.TAIL?(float)(.19*pulse(t,1,22,30,45)-.24*pulse(t,31,47,52,74)):0;
        float step=m==Move.RUSH?BlackDragonCombatMotion.stride(t):stride*(float)Math.sin(gait);
        float drive=intro?0:BlackDragonCombatMotion.push(m,t);
        float slam=m==Move.SLAM?BlackDragonCombatMotion.lift(t):0;
        float stomp=m==Move.STOMP?(float)pulse(t,1,11,14,m.hit):0;
        float dive=BlackDragonCombatMotion.dive(m,t)*(1-low);
        float arrest=m.swoop()?(float)pulse(t,72,81,83,99):0;
        float beat=(left.drive+right.drive)*.5f;
        float reach=BlackDragonCombatMotion.extend(m,t)*(1-low);
        float recoil=m==Move.VOLLEY||m==Move.HOVER_FIRE?LegendaryBlackDragon.recoil(t-m.hit+38):0;
        boolean call=m==Move.ROAR || intro && clock>=BELLOW-22;
        float syllable=intro?clock-BELLOW:t-m.hit;
        float breath=call?(float)(ease(syllable,-20,-5)*(1-ease(syllable,-5,3))):0;
        float bark=!intro && (m==Move.BREATH || m==Move.VOLLEY || m.airborne())?voice(t,false):0;
        if(m==Move.ROAR)roar=voice(syllable,false);
        float vocal=call?roar:bark;
        float thrust=call?(float)(ease(syllable,-4,2)*(1-ease(syllable,7,18))):0;
        float sustain=intro?resonance(syllable):0;
        float flutter=vocal*(float)(.017*Math.sin(syllable*1.17)+.011*Math.sin(syllable*2.51));
        BlackDragonRake rake=m.claw()?BlackDragonRake.at(m,t):null;
        float frontL=0,frontR=0,rearL=0,rearR=0;
        float yawNeck=m==Move.DOUBLE_BITE?-LegendaryBlackDragon.biteYaw(m,t)*Mth.DEG_TO_RAD*1.62f*(hit+wind):
                m==Move.BREATH?LegendaryBlackDragon.breathYaw(t):0;
        float tuck=intro?streamlined(clock):0;
        float coil=intro?threat(clock):0;
        float brake=intro?flare(clock):0;
        float lunge=call?(float)pulse(syllable,-5,2,7,23):0;
        Vec3 facing=LegendaryBlackDragon.forward(yaw);
        float planted=intro?0:low;
        if(planted>0){
            double x=rake==null?6.74-.89*step:rake.wristX();
            frontL=Mth.clamp(floor(ground,facing,x,rake==null?4.02:rake.wristY()),-1.17f,1.33f);
            frontR=Mth.clamp(floor(ground,facing,6.30+.89*step,-4.02),-1.17f,1.33f);
            rearL=Mth.clamp(floor(ground,facing,.88+.77*step,4.04),-.75f,.75f);
            rearR=Mth.clamp(floor(ground,facing,.88-.77*step,-4.04),-.75f,.75f);
        }
        Arm leftArm=planted>0?null:arm(stance,step,1,m,clock,intro,wind,ground,facing);
        Arm rightArm=planted>0?null:arm(stance,step,-1,m,clock,intro,wind,ground,facing);
        float leftKnee=low<=0?0:knee(stance,planted>0?rearL:floor(ground,facing,.88,4.04));
        float rightKnee=low<=0?0:knee(stance,planted>0?rearR:floor(ground,facing,.88,-4.04));
        for(int boneIndex=0;boneIndex<this.bones.length;boneIndex++){
            Bone b=this.bones[boneIndex];
            var mat=b.mat;
            if(b.parent<0)mat.identity();else mat.set(this.bones[b.parent].mat);
            String name=b.name;
            float sign=name.endsWith(".L")?1:-1;
            var wing=sign>0?left:right;
            float rx=0,ry=0,rz=0;
            switch(name) {
                case "pelvis" -> {
                    mat.translate(0,0,(-.54f*compression-.48f*beat)*(1-low)*(1-slim)+.93f*slim-low*stance.sink()+.09f*Math.abs(step));
                    rx=.047f*step; rz=.061f*step;
                    if(!intro){
                        mat.translate(drive,-.27f*stomp-.13f*pivot+.08f*sway,.105f*step*step-.085f*pivot*pivot);
                        rx+=.054f*pivot+.027f*sway;
                        rx-=.065f*stomp;
                        if(m==Move.WING)rz=.12f*hit-.08f*wind;
                    }
                }
                case "ribs.L","ribs.R" -> mat.translate(0,sign*(.063f*wave+.17f*breath-.10f*thrust+.08f*sustain),
                        .035f*wave+.11f*breath+.045f*sustain);
                case "flank.L","flank.R" -> mat.translate(0,sign*.043f*wave,0);
                case "scapula.L","scapula.R" -> ry=wing.drive*.08f-.12f*compression;
                case "carpus.L","carpus.R" -> ry=.15f*flight-.2f*reach;
                case "ankle.L","ankle.R" -> ry=-.11f*flight+.12f*compression;
                case "lid_upper.L","lid_upper.R" -> rx=intro && clock>=IMPACT?-.16f*sign*(float)(1-eyes(clock)):0;
                case "spine.01" -> ry=.063f*beat-.08f*pain-.08f*breath+.075f*thrust;
                case "chest" -> rx=.025f*vocal*(float)Math.sin(syllable*.18f);
                case "spine.02" -> {
                    ry=.38f*bend+.018f*wave-.12f*wind+.25f*compression;
                    if(m==Move.WING)rz=.28f*hit-.17f*wind;
                }
                case "neck.01" -> {
                    ry=.32f*bend+.04f*wave+.12f*compression-.09f*recoil;
                    if(intro)rz=.5f*yawNeck;
                }
                case "neck.02","neck.04","neck.05" -> {
                    ry=.014f*(float)Math.sin(motion*.12f-name.charAt(6)*.53f)-.019f*roar+.18f*flutter;
                    if(intro)rz=yawNeck/6;
                }
                case "neck.03" -> ry=.30f*bend;
                case "head" -> {
                    ry=.12f+.04f*wave-.13f*roar-.07f*breath+.55f*flutter;
                    rx=.065f*vocal*(float)Math.sin(syllable*.145f);
                    rz=.045f*vocal*(float)Math.sin(syllable*.092f);
                    ry-=.18f*pain+.15f*recoil;
                    if(m==Move.BITE || m==Move.DOUBLE_BITE || m==Move.SKY_BITE)ry-=.27f*wind;
                    if(m==Move.ROAR)ry-=.12f*wind;
                    if(m==Move.BREATH || m==Move.HOVER_FIRE || m==Move.VOLLEY)ry-=.32f*wind;
                    if(m==Move.ECLIPSE)ry=-LegendaryBlackDragon.headLift(t);
                }
                case "jaw" -> ry=.042f+.021f*wave+.58f*roar+.068f*breath+flutter+.39f*recoil+switch(m){
                    case BITE, DOUBLE_BITE -> BlackDragonCombatMotion.gape(m,t);
                    case SKY_BITE -> (float)(.57*pulse(t,56,74,77,79)+.14*pulse(t,81,85,88,95));
                    case BREATH, CROSS, HOVER_FIRE, VOLLEY -> .42f*hit+.34f*wind;
                    case ROAR -> 0;
                    case ECLIPSE -> .64f*hit;
                    default -> 0;
                };
                case "wing.root.L","wing.root.R" -> rx=sign*(wing.root*.61f+.14f*breath-.22f*thrust-.076f*vocal);
                case "wing.arm.L","wing.arm.R" -> {
                    rx=sign*wing.root*.39f;
                    rz=sign*wing.sweep*.42f;
                }
                case "wing.forearm.L","wing.forearm.R" -> {
                    rx=sign*wing.elbow;
                    rz=sign*wing.sweep*.58f;
                }
                case "wing.hook.L","wing.hook.R" -> rx=sign*.49f*wing.wrist;
                case "wing.web.L","wing.web.R" -> rx=sign*(wing.web+.32f*wing.root);
                case "shoulder.L","shoulder.R" -> {
                    rx=sign*(.22f*flight+.23f*reach);
                    ry=sign*step*.34f-.54f*reach;
                }
                case "arm.L","arm.R" -> {
                    ry=.57f*flight-.86f*reach;
                    if(m==Move.SLAM)ry+=-.95f*wind+.46f*hit;
                }
                case "forearm.L","forearm.R" -> {
                    ry=-.36f*flight+.26f*reach;
                    if(m==Move.SLAM)ry+=-.38f*wind+.33f*hit;
                }
                case "hand.L","hand.R" -> {
                    ry=.39f*flight-.62f*reach;
                }
                case "thigh.L","thigh.R" -> ry=.67f*flight-1.29f*reach+sign*step*.61f-(m==Move.STOMP&&sign>0?.84f*wind:0);
                case "shin.L","shin.R" -> ry=.5f*flight-.46f*reach-.58f*compression-.42f*Math.max(0,step*sign);
                case "hock.L","hock.R" -> ry=-.41f*flight+.66f*compression;
                case "foot.L","foot.R" -> ry=.69f*flight-.84f*reach-.24f*step*sign;
                default -> {
                    if(name.startsWith("wing.ray")){
                        int digit=name.charAt(8)-'1',joint=name.charAt(11)-'1';
                        rx=sign*(joint==0?wing.wrist*(1-.16f*digit):wing.rays[joint]);
                        rz=sign*wing.fan*(joint==0?(1.6f-digit):.14f);
                    } else if(name.startsWith("toe.")||name.startsWith("talon.")){
                        ry=.34f*flight*(intro?1:1-low)-.59f*reach;
                    } else if(name.startsWith("tail.")) {
                        int idx=(name.charAt(5)-48)*10+name.charAt(6)-48;
                        rz=.021f*(float)Math.sin(motion*.092-idx*.28)-.086f*flight;
                        if(m==Move.SKY_TAIL)rz+=(idx<=6?.21f:.024f)*(hit-.62f*wind);
                        if(!intro){
                            float f=idx/17f;
                            // Root stays heavy. The loose tip curls and settles after the last footfall.
                            float lag=history==null?0:history.tail(idx,framePartial);
                            rz+=lag*(1-.51f*flight)-(idx>6?.60f*Math.max(0,lag):0)+(.007f+.020f*f)*(float)Math.sin(.129*motion-idx*.46);
                            if(idx<6)rz-=.12f*hip;
                            if(idx>6)rz+=.016f*f*(float)Math.sin(.071*motion-idx*.38);
                        }
                        ry=(idx==1?.395f:idx<=6?-.012f:0)*(1-flight)+(idx<=5?.089f*flight:0)+(m==Move.SKY_TAIL && idx<=6?.041f*wind-.05f*hit:0)+.055f*flight*(float)Math.sin(motion*.145-idx*.31);
                        if(!intro)ry+=(.006f+.009f*idx/17f)*(float)Math.sin(.113*motion-idx*.39);
                    }
                }
            }
            if(name.equals("jaw") && bark>0)ry=Math.max(ry,.045f+.50f*bark+flutter);
            if(call && name.startsWith("wing.ray")){
                int segment=name.charAt(11)-'0';
                rx+=sign*.049f*voice(syllable-segment*1.45f,intro)*(float)Math.sin(syllable*.28f-segment*.64f);
            }
            if(coil>0){
                if(name.equals("neck.01"))ry-=.25f*coil;
                if(name.equals("neck.03"))ry+=.17f*coil;
                if(name.equals("head"))ry+=.23f*coil;
                if(name.startsWith("thigh."))ry+=.26f*coil;
                if(name.startsWith("arm."))ry+=.30f*coil;
            }
            if(flex>0){
                // Inner limbs tuck, outside limbs trail behind the loaded shoulder.
                float side=sign*load;
                switch(name){
                    case "scapula.L","scapula.R" -> ry+=.12f*side;
                    case "shoulder.L","shoulder.R" -> rx-=.10f*load;
                    case "arm.L","arm.R" -> ry-=.17f*side;
                    case "forearm.L","forearm.R" -> ry+=.19f*side;
                    case "thigh.L","thigh.R" -> {rx-=.085f*load;ry-=.135f*side;}
                    case "shin.L","shin.R" -> ry+=.18f*side;
                    case "hock.L","hock.R" -> ry-=.09f*side;
                }
            }
            if(m==Move.CROSS && !intro){
                // Counter the constant thoracic bend at the wing attachment,
                // and fold the hind legs into the slipstream.
                if(name.startsWith("wing.root."))mat.translate(b.x,b.y,b.z).rotateY(-.66f*flight).translate(-b.x,-b.y,-b.z);
                if(name.startsWith("thigh."))ry+=.25f*flight;
                if(name.startsWith("arm."))ry-=.21f*flight;
            }
            if(m.swoop()){
                // Tuck the limbs before the dive. The claw pass opens from the
                // hindquarters, while the bite projects the neck past the chest.
                switch(name){
                    case "shoulder.L","shoulder.R" -> ry+=.28f*dive-.18f*arrest;
                    case "arm.L","arm.R" -> ry+=.26f*dive-.19f*arrest;
                    case "thigh.L","thigh.R" -> ry+=.23f*dive-.14f*arrest;
                    case "neck.01" -> ry+=.09f*dive-.12f*arrest;
                    case "head" -> ry+=m==Move.SKY_BITE?.22f*arrest:-.14f*dive;
                    case "wing.root.L","wing.root.R" -> rx+=sign*(.14f*arrest-.09f*dive);
                }
            }
            if(tuck>0 || brake>0){
                // Lead the dive with the skull. The wrists open before the legs take load.
                switch(name){
                    case "neck.01" -> ry+=.18f*tuck-.16f*brake;
                    case "head" -> ry-=.40f*tuck+.09f*brake;
                    case "shoulder.L","shoulder.R" -> ry+=.42f*tuck-.31f*brake;
                    case "arm.L","arm.R" -> ry+=.34f*tuck-.45f*brake;
                    case "thigh.L","thigh.R" -> ry+=.31f*tuck-.49f*brake;
                    case "foot.L","foot.R" -> ry-=.32f*brake;
                }
            }
            if(low>0){
                Arm arm=sign>0?leftArm:rightArm;
                float knee=sign>0?leftKnee:rightKnee;
                float target=switch(name){
                    case "spine.01" -> stance.lumbar();
                    case "spine.02" -> stance.thorax();
                    case "neck.01" -> stance.lowerNeck()-stance.trunk()+.019f*wave;
                    case "neck.03" -> stance.upperNeck()-stance.lowerNeck();
                    case "head" -> stance.skull()-stance.upperNeck()+.022f*wave+.64f*flutter-.12f*pain;
                    case "scapula.L","scapula.R","carpus.L","carpus.R" -> 0;
                    case "shoulder.L","shoulder.R" -> -stance.trunk();
                    case "arm.L","arm.R" -> arm==null?ry:arm.upper;
                    case "forearm.L","forearm.R" -> arm==null?ry:arm.lower;
                    case "hand.L","hand.R" -> arm==null?ry:arm.wrist;
                    case "thigh.L","thigh.R" -> -knee+.47f*sign*step-(m==Move.STOMP && sign>0?.83f*wind:0);
                    case "shin.L","shin.R" -> 1.63f*knee-.32f*Math.max(0,step*sign);
                    case "hock.L","hock.R" -> -1.13f*knee;
                    case "ankle.L","ankle.R" -> 0;
                    case "foot.L","foot.R" -> .50f*knee-.25f*step*sign;
                    default -> ry;
                };
                ry+=low*(target-ry);
                if(name.equals("wing.root.L")||name.equals("wing.root.R")){
                    // Wings are children of the chest. Keep their sweep in world space as it lowers.
                    mat.translate(b.x,b.y,b.z).rotateY(-low*stance.trunk()).translate(-b.x,-b.y,-b.z);
                    rx+=sign*low*(.26f+.14f*lunge+.12f*brake+(intro?.31f*crouch(clock):0));
                    rz+=sign*low*(.34f-.27f*vocal-.12f*brake);
                }
                if(call){
                    if(name.equals("neck.01"))rz+=.105f*low*vocal*(float)Math.sin(syllable*.096f-.7f);
                    if(name.equals("neck.03"))rz+=.077f*low*vocal*(float)Math.sin(syllable*.096f-1.2f);
                    if(name.equals("jaw"))ry+=low*(.14f*vocal+.034f*sustain*(float)Math.sin(syllable*.46f));
                    if(intro && name.startsWith("wing.root."))rx-=sign*low*.115f*resonance(syllable-4);
                }
            }
            if(!intro && low>0){
                if(rake!=null){
                    float twist=rake.twist(),rakeHip=BlackDragonRake.twist(m,t+2);
                    float shoulders=BlackDragonRake.twist(m,t-1);
                    switch(name){
                        case "pelvis" -> {
                            mat.translate(rake.drive(),-.35f*rake.lift()+.13f*rake.counter(),-.10f*rake.reach());
                            rz=.30f*rakeHip;rx=.072f*rakeHip;
                        }
                        case "spine.01" -> rz=.29f*twist;
                        case "spine.02" -> {
                            rz=.40f*shoulders;
                            rx=.118f*rake.lift()-.102f*rake.reach();
                        }
                        case "scapula.L","scapula.R" -> rz=sign*.11f*shoulders;
                        case "neck.01" -> rz=-.32f*shoulders;
                        case "neck.03" -> rz=-.24f*BlackDragonRake.twist(m,t-2);
                        case "head" -> rx=-.12f*shoulders;
                        case "jaw" -> ry+=.15f*rake.lift()+.21f*rake.reach();
                        case "wing.root.L","wing.root.R" -> {
                            rx+=sign*(.24f*rake.lift()+.18f*rake.counter())+.32f*BlackDragonRake.twist(m,t-2);
                            rz-=.31f*shoulders;
                        }
                        case "wing.forearm.L","wing.forearm.R" -> rx+=.21f*BlackDragonRake.twist(m,t-4);
                        default -> {
                            if(name.startsWith("wing.ray"))rx+=.064f*BlackDragonRake.twist(m,t-4-(name.charAt(11)-48));
                            if(name.startsWith("talon.") && sign>0)ry+=.40f*rake.curl()-.13f*rake.reach();
                            if(name.startsWith("tail.")){
                                int i=(name.charAt(5)-48)*10+name.charAt(6)-48;
                                rz-=(i<=5?.103f:.029f)*BlackDragonRake.twist(m,t-i*.66);
                                if(i<=5)ry+=.016f*rake.lift();
                            }
                        }
                    }
                }
                if(m==Move.TAIL){
                    float brace=(float)pulse(t,5,28,46,73);
                    if(name.equals("spine.02"))rz=brace*(.27f-.55f*(float)ease(t,34,51));
                    if(name.equals("wing.root.L")||name.equals("wing.root.R"))rx+=sign*.24f*brace;
                }
                if(m==Move.BITE || m==Move.DOUBLE_BITE){
                    if(name.equals("jaw"))ry+=.09f*BlackDragonCombatMotion.snap(m,t-3);
                    if(name.equals("head"))rx+=.072f*BlackDragonCombatMotion.recoil(m,t);
                }
                if(name.startsWith("tail.") && (m==Move.RUSH || m==Move.SLAM || m==Move.BITE || m==Move.DOUBLE_BITE)){
                    int i=(name.charAt(5)-48)*10+name.charAt(6)-48;
                    float lag=i*.49f;
                    float follow=BlackDragonCombatMotion.push(m,t-lag);
                    rz+=.019f*(follow-drive);
                    if(i<=5)ry+=.012f*follow;
                }
                if(m==Move.RUSH && (name.equals("wing.root.L")||name.equals("wing.root.R")))rz+=sign*.46f*hit;
            }
            if(intro && clock>=IMPACT && name.startsWith("tail.")){
                int i=(name.charAt(5)-48)*10+name.charAt(6)-48;
                float delayed=clock-i*.85f;
                // Pass the ground recoil out to the tip, then breathe with the live boss.
                ry+=.039f*(float)pulse(delayed,IMPACT,IMPACT+5,IMPACT+6,IMPACT+18);
                rz+=.022f*(float)pulse(delayed,IMPACT,IMPACT+7,IMPACT+8,IMPACT+26);
                float rest=(float)ease(clock,IMPACT+13,IMPACT+33);
                rz+=rest*((.007f+.020f*i/17f)*(float)Math.sin(.129*motion-i*.46)
                        +(i>6?.016f*i/17f*(float)Math.sin(.071*motion-i*.38):0));
                ry+=rest*(.006f+.009f*i/17f)*(float)Math.sin(.113*motion-i*.39);
            }
            if(!intro){
                switch(name){
                    case "jaw" -> ry=Mth.clamp(ry,.015f,.91f);
                    case "wing.root.L","wing.root.R" -> rx=Mth.clamp(rx,-1.05f,1.05f);
                    case "wing.forearm.L","wing.forearm.R" -> rx=Mth.clamp(rx,-.88f,.88f);
                    case "neck.01","neck.03" -> rz=Mth.clamp(rz,-.66f,.66f);
                    default -> {
                        if(name.startsWith("talon.")||name.startsWith("toe."))ry=Mth.clamp(ry,-.56f,.56f);
                    }
                }
            }
            if(!intro && idle>0){
                float inhale=idle*(float)Math.sin(motion*.104f);
                switch(name){
                    case "spine.01" -> ry-=.021f*inhale;
                    case "spine.02" -> ry-=.024f*idle*(float)Math.sin(motion*.104f-.45f);
                    case "neck.01","neck.03" -> ry+=.024f*idle*(float)Math.sin(motion*.104f-.83f);
                    case "head" -> rz+=.045f*idle*(float)Math.sin(motion*.062f);
                }
            }
            float airSpin=0;
            if(!intro && cast==null){
                float spin=BlackDragonTurn.yaw(name,turn,hip);
                if(name.startsWith("neck.")){
                    int i=name.charAt(6)-'1';
                    float sweepYaw=m==Move.TAIL?(float)(pulse(t,5,28,46,73)*(.74-1.48*ease(t-i*.68,37,56))):0;
                    spin+=BlackDragonNeck.yaw(i,history,framePartial,yawNeck+sweepYaw);
                    float base=stance.lowerNeck()-stance.trunk(),high=stance.upperNeck()-stance.lowerNeck();
                    float old=i==0?base:i==2?high:0;
                    ry+=low*(BlackDragonNeck.pitch(i,base,high)-old)+BlackDragonNeck.flex(i,m,t,motion);
                    rx+=.035f*turn*(i-2);
                    ry=Mth.clamp(ry,-.64f,.68f);
                }
                if(sweepDrive!=0){
                    if(name.equals("pelvis"))spin+=sweepDrive;
                    if(name.equals("spine.01"))spin-=.92f*sweepDrive;
                    if(name.equals("spine.02"))spin-=.45f*sweepDrive;
                    if(name.equals("tail.01"))spin-=sweepDrive;
                }
                if(flex>0)airSpin=spin;
                else BlackDragonTurn.pivot(mat,b.x,b.y,b.z,spin);
            }
            // The compact spine and legs no longer force the wings closed during a dive.
            float closed=name.startsWith("wing.")?closedWings:slim;
            if(m==Move.TAIL && name.startsWith("tail.")){
                int i=(name.charAt(5)-48)*10+name.charAt(6)-49;
                BlackDragonSweep.local(this.sweep,this.parentSweep,i,t);
                Quaternionf rot=this.blend.rotationXYZ(rx,ry,rz).slerp(this.sweep,BlackDragonSweep.load(t));
                mat.translate(b.x,b.y,b.z).rotate(rot).translate(-b.x,-b.y,-b.z);
            }else if(closed>0 || curve>0){
                Quaternionf rot=blend.rotationXYZ(rx,ry,rz).slerp(closePose[boneIndex],closed);
                mat.translate(b.x,b.y,b.z);
                if(curve>0){
                    // Pelvis follows through. The lumbar links unwind it by the
                    // chest, then the neck leads the next change in heading.
                    float lateral=0,nod=0;
                    switch(name){
                        case "pelvis" -> {lateral=steer;nod=-lumbarLag;}
                        case "spine.01" -> {lateral=-.46f*steer;nod=.43f*lumbarLag;}
                        case "spine.02" -> {lateral=-.54f*steer;nod=.57f*lumbarLag+.21f*lead;}
                        case "neck.01","neck.02","neck.03" -> {lateral=-.22f*steer;nod=.22f*lead;}
                        case "neck.04","neck.05" -> {lateral=.17f*steer;nod=-.11f*lead;}
                        case "head" -> {lateral=.32f*steer;nod=-.28f*lead;}
                    }
                    if(lateral!=0 || nod!=0)mat.rotateZ(curve*lateral).rotateY(curve*nod);
                }
                mat.rotate(rot).translate(-b.x,-b.y,-b.z);
            }else if(rx!=0||ry!=0||rz!=0)mat.translate(b.x,b.y,b.z).rotateXYZ(rx,ry,rz).translate(-b.x,-b.y,-b.z);
            if(cast!=null)cast.apply(name,mat);
            else if(flex>0)air.joint(mat,name,b.x,b.y,b.z,airSpin);
            if(planted>0){
                boolean rear=name.startsWith("thigh.")||name.startsWith("shin.")||name.startsWith("hock.")||name.startsWith("foot.");
                float terrain=rear?(sign>0?rearL:rearR):(sign>0?frontL:frontR);
                this.footing.apply(name,mat,b.x,b.y,b.z,sign,terrain,sign>0?leftKnee:rightKnee,rake,planted,step,slam,stomp,pivot,motion);
            }
        }
        if(intro){
            airChain.entrance(bones,clock,(float)(1-ease(clock,IMPACT+3,IMPACT+23)));
            if(clock>=IMPACT){
                normal.set(0,0,1);
                clear(tailTipIndex-10,-12.94f,-2.02f,-2.80f,.43f,1);
                clear(tailTipIndex,-7.70f,-17.02f,-3.14f,.74f,1);
            }
        }else{
            float pitch=LegendaryBlackDragon.pitch(m,t)*Mth.DEG_TO_RAD;
            float roll=bank*Mth.DEG_TO_RAD,cp=(float)Math.cos(pitch);
            normal.set((float)Math.sin(pitch),cp*(float)Math.sin(roll),cp*(float)Math.cos(roll));
            float near=m.swoop()?(float)pulse(t,64,76,83,101):0;
            float limit=6*(normal.z-1)-flight*(1-near)*6;
            if(m==Move.SKY_TAIL)limit-=1.35f*near;
            if(m==Move.BITE || m==Move.DOUBLE_BITE){
                // The chin and the forward tooth alternate as the lowest
                // skinned point. Lift the neck as a chain, never open the jaw.
                clear(jawIndex,7.72164f,.14316f,10.74991f,limit+.25f,1);
                clear(jawIndex,7.92191f,.09437f,11.12990f,limit+.25f,1);
            }
            clear(leftTipIndex,-6.18f,18.55f,.02f,limit+.64f,1);
            clear(rightTipIndex,-6.18f,-18.55f,.02f,limit+.64f,1);
            if(flex>0)airChain.solve(bones,history,framePartial,motion,pitch,roll,flex);
            float freeTail=m==Move.TAIL?1-BlackDragonSweep.load(t):1-flex;
            if(tailTipIndex>=10)clear(tailTipIndex-10,-12.94f,-2.02f,-2.80f,limit+.43f,freeTail);
            clear(tailTipIndex,-7.70f,-17.02f,-3.14f,limit+.74f,freeTail);
        }
        return vocal;
    }

    private final Vector3f normal=new Vector3f(),pivotPoint=new Vector3f(),ray=new Vector3f(),axis=new Vector3f();
    private final Matrix4f correction=new Matrix4f();
    // Prime stores each branch in contiguous parent-first order. Lift at the
    // socket, keeping the length and relative angle of every downstream joint.
    private void clear(int tip,float x,float y,float z,float height,float weight){
        if(tip<0 || weight<=0)return;
        bones[tip].mat.transformPosition(x,y,z,ray);
        if(normal.dot(ray)>=height)return;
        int root=tip;
        while(root>=0 && !bones[root].name.startsWith("wing.root.")
                && !bones[root].name.equals("tail.01") && !bones[root].name.equals("neck.01"))
            root=bones[root].parent;
        if(root<0)return;
        Bone b=bones[root];
        b.mat.transformPosition(b.x,b.y,b.z,pivotPoint);
        ray.sub(pivotPoint);
        float length=ray.length();
        if(ray.cross(normal,axis).lengthSquared()<1e-6f)return;
        float a=(float)(Math.asin(Mth.clamp((height-normal.dot(pivotPoint))/length,-.99f,.99f))
                -Math.asin(Mth.clamp(normal.dot(ray)/length,-.99f,.99f)));
        a=Math.min(.81f,a<.04f?a*a/.08f:a-.02f)*weight;
        correction.translation(pivotPoint).rotate(a,axis.normalize()).translate(-pivotPoint.x,-pivotPoint.y,-pivotPoint.z);
        for(int i=root;i<bones.length && (i==root || bones[i].parent>=root);i++)
            correction.mul(bones[i].mat,bones[i].mat);
    }
    // Bone transforms are still those from this frame's intro draw. Add the glints after the smoke.
    static void smokeEyes(PoseStack ps,MultiBufferSource out,float yaw,float time){
        var rig=active;
        float open=(float)eyes(time);
        if(rig==null || open<=0)return;
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-yaw));
        float scale=LegendaryBlackDragon.SCALE;
        ps.scale(scale,scale,scale);
        glints(ps,out,rig,open,(float)(1+1.14*(1-ease(time,STARE,BELLOW+8))+.28*roarBlast(time)));
        ps.popPose();
    }
    private static void glints(PoseStack ps,MultiBufferSource out,BlackDragonRig rig,float open,float size){
        // Two glints sit on the lateral sockets. Keep depth testing so the far
        // eye disappears behind the skull in profile.
        var glow=out.getBuffer(RenderType.eyes(GLOW));
        for(Bone b:rig.bones)if(b.name.equals("eye.L")||b.name.equals("eye.R")){
            float sign=Math.signum(b.y);
            for(int k=0;k<4;k++){
                int u=k==1||k==2?1:0,v=k<2?1:0;
                float dx=(2*u-1)*1.12f*size;
                var p=b.mat.transformPosition(b.x+.39f-sign*dx*.34f,b.y+sign*.17f+dx,
                        b.z+.045f+(1-2*v)*.78f*size*open+sign*dx*.16f,new org.joml.Vector3f());
                glow.vertex(ps.last().pose(),p.y,p.z,p.x).color((int)(178*open),(int)(48*open),(int)(255*open),(int)(255*open)).uv(u,v)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0,1,0).endVertex();
            }
        }
    }

    // Read the existing height map only. Smooth over adjacent columns as the boss
    // turns, and ignore cliffs, the void and the tops of obsidian pillars.
    private static float floor(Vec3 at,Vec3 dir,double forward,double side){
        var level=Minecraft.getInstance().level;
        if(at==null || level==null)return 0;
        double x=at.x+(dir.x*forward+dir.z*side)*LegendaryBlackDragon.SCALE-.5;
        double z=at.z+(dir.z*forward-dir.x*side)*LegendaryBlackDragon.SCALE-.5;
        int bx=Mth.floor(x),bz=Mth.floor(z);
        double height=0;
        for(int i=0;i<2;i++)for(int k=0;k<2;k++){
            int px=bx+i,pz=bz+k;
            var chunk=level.getChunkSource().getChunkNow(px>>4,pz>>4);
            if(chunk==null)continue;
            double delta=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,px&15,pz&15)+1-at.y;
            if(Math.abs(delta)<=4)
                height+=delta*(1-Math.abs(px-x))*(1-Math.abs(pz-z));
        }
        return (float)(height/LegendaryBlackDragon.SCALE);
    }
    private static float knee(BlackDragonStance pose,float height){
        if(pose.weight()<=0)return 0;
        // Invert the thigh/shin/hock chain for a level rear foot.
        float drop=pose.sink()+height;
        float q=Mth.clamp(.207f+.30f*(drop-.64f),-.13f,.69f);
        for(int i=0;i<2;i++){
            double dz=4.88+1.55*Math.sin(q)-1.44*Math.cos(q)+1.44*Math.sin(.63*q)
                    -1.83*Math.cos(.63*q)+.8*Math.sin(.5*q)-1.61*Math.cos(.5*q);
            q=Mth.clamp(q+(float)((drop-dz)/3.55),-.13f,.69f);
        }
        return q;
    }
    private record Arm(float upper,float lower,float wrist){}
    // Analytic two-link IK in the forward/up plane. The shoulder rides the spine
    // while the talons stay down. Each side reaches and takes weight separately.
    private static Arm arm(BlackDragonStance pose,float step,float side,Move m,float clock,boolean intro,float wind,Vec3 at,Vec3 facing){
        if(pose.weight()<=0)return null;
        double a=pose.trunk(),c=Math.cos(a),s=Math.sin(a);
        double x=pose.spineX()+1.01*c+2.21*s+.67;
        double z=pose.spineZ()+2.21*c-1.01*s-.45;
        double load=intro?1-ease(clock,IMPACT-4,IMPACT+(side>0?0:2)):0;
        double rake=m.claw() && side>0?wind:0;
        double lift=m==Move.SLAM?wind:rake;
        double dx=6.52+.22*side-.89*step*side+.31*load+.64*rake-x;
        float height=floor(at,facing,7.56+.22*side-.89*step*side,side*4.05);
        double dz=2.16+Mth.clamp(height,-1.17f,1.33f)+.58*load+Math.max(0,step*side)*.45+lift*3.38-z;
        double distance=Math.max(1.18,Math.min(4.397,Math.hypot(dx,dz)));
        double d=Math.atan2(dz,dx);
        double upper=Math.atan2(-1,-1.27)-d+Math.acos(Math.max(-1,Math.min(1,(distance*distance+2.6129-7.7909)/(3.23296*distance))));
        double fore=Math.atan2(-1.30,2.47)-d-Math.acos(Math.max(-1,Math.min(1,(distance*distance+7.7909-2.6129)/(5.58243*distance))));
        return new Arm((float)upper,(float)(fore-upper),(float)(-.49-fore+.42*lift));
    }

    private static final class Mesh {
        final DragonSkin gpu=new DragonSkin();
        final int kind;
        final float[] bind,posed,weights;
        final int[] ids,index,color,lit;
        Mesh(DataInputStream in)throws IOException {
            kind=in.readUnsignedByte();
            int n=in.readInt(),entries=in.readInt();
            if(kind>2||n<1||n>60000||entries<3||entries>300000||entries%3!=0)throw new IOException("Invalid geometry");
            bind=new float[n*8];posed=new float[n*6];weights=new float[4*n];ids=new int[4*n];color=new int[n];lit=new int[n];
            for(int i=0;i<n;i++){
                for(int k=0;k<8;k++)bind[i*8+k]=in.readFloat();
                color[i]=in.readUnsignedByte()<<16|in.readUnsignedByte()<<8|in.readUnsignedByte();
                int count=in.readUnsignedByte();
                if(count<1||count>4)throw new IOException("Invalid influences");
                for(int k=i*4;k<i*4+count;k++){
                    ids[k]=in.readUnsignedByte();weights[k]=in.readFloat();
                    if(ids[k]>=BONE_COUNT)throw new IOException("Invalid joint");
                }
            }
            index=new int[entries];
            for(int i=0;i<entries;i++){
                index[i]=in.readInt();
                if(index[i]<0||index[i]>=n)throw new IOException("Invalid index");
            }
        }
        void skin(Bone[] bones,float vocal,PoseStack.Pose pose){
            var normal=pose.normal();
            var model=pose.pose();
            for(int i=0;i<color.length;i++){
                int off=i*8;
                float x=bind[off],y=bind[off+1],z=bind[off+2],a=bind[off+3],b=bind[off+4],c=bind[off+5];
                float X=0,Y=0,Z=0,A=0,B=0,C=0;
                for(int j=i*4;j<i*4+4 && weights[j]>0;j++){
                    Matrix4f m=bones[ids[j]].mat;
                    float w=weights[j];
                    X+=w*(m.m00()*x+m.m10()*y+m.m20()*z+m.m30());
                    Y+=w*(m.m01()*x+m.m11()*y+m.m21()*z+m.m31());
                    Z+=w*(m.m02()*x+m.m12()*y+m.m22()*z+m.m32());
                    A+=w*(m.m00()*a+m.m10()*b+m.m20()*c);
                    B+=w*(m.m01()*a+m.m11()*b+m.m21()*c);
                    C+=w*(m.m02()*a+m.m12()*b+m.m22()*c);
                }
                int rgb=color[i];
                if(kind==1){
                    // Reuse the skinned normals. Cold grazing light on crest and scale edges,
                    // warm reflected light on the palate as the throat opens.
                    int red=rgb>>16,green=(rgb>>8)&255,blue=rgb&255;
                    float facing=Math.abs(normal.m02()*B+normal.m12()*C+normal.m22()*A);
                    float rim=Math.max(0,1-facing);
                    float glint=Math.max(0,.64f*C+.51f*A-.56f*B);
                    glint*=glint;glint*=glint;
                    float edge=17*rim*rim+24*glint;
                    if(red>green*3 && red>35){
                        red+=vocal*115;green+=vocal*13;
                    }else if(red<125){
                        red+=edge*.67f;green+=edge*.81f;blue+=edge*1.16f;
                    }
                    rgb=(Math.min(255,red)<<16)|(Math.min(255,green)<<8)|Math.min(255,blue);
                }
                lit[i]=rgb;
                int k=i*6;
                // Blender Y,Z,X -> game X,Y,Z. Transform once per unique vertex, not per quad corner.
                posed[k]  =model.m00()*Y+model.m10()*Z+model.m20()*X+model.m30();
                posed[k+1]=model.m01()*Y+model.m11()*Z+model.m21()*X+model.m31();
                posed[k+2]=model.m02()*Y+model.m12()*Z+model.m22()*X+model.m32();
                posed[k+3]=normal.m00()*B+normal.m10()*C+normal.m20()*A;
                posed[k+4]=normal.m01()*B+normal.m11()*C+normal.m21()*A;
                posed[k+5]=normal.m02()*B+normal.m12()*C+normal.m22()*A;
            }
        }
        void emit(MultiBufferSource buf,int light,float visible,float dx,float dy,float dz){
            emitTinted(buf,light,visible,dx,dy,dz,1,1,1);
        }
        void emitTinted(MultiBufferSource buf,int light,float visible,float dx,float dy,float dz,float tr,float tg,float tb){
            VertexConsumer vc=buf.getBuffer(visible<1?RenderType.entityTranslucent(MAP[kind]):RenderType.entityCutoutNoCull(MAP[kind]));
            vc=DragonSkin.begin(vc);
            int uv2=kind==2?LightTexture.FULL_BRIGHT:light;
            for(int j=0;j<index.length;j+=3){
                for(int k=0;k<4;k++){
                    int i=index[j+Math.min(2,k)],o=i*6,rgb=lit[i];
                    float r=((rgb>>16)/255f)*tr,g=(((rgb>>8)&255)/255f)*tg,b=((rgb&255)/255f)*tb;
                    if(tr!=1||tg!=1||tb!=1){r=Math.min(1f,r+.42f*tr);g=Math.min(1f,g+.20f*tg);b=Math.min(1f,b+.48f*tb);}
                    vc.vertex(posed[o]+dx,posed[o+1]+dy,posed[o+2]+dz,
                            r,g,b,visible,
                            bind[i*8+6],bind[i*8+7],OverlayTexture.NO_OVERLAY,uv2,
                            posed[o+3],posed[o+4],posed[o+5]);
                }
            }
            DragonSkin.end(vc);
        }
    }
}
