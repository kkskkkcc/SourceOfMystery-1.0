package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sourceofmystery.block.ModBlocks;
import com.sourceofmystery.network.AltarRitualPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

import static com.sourceofmystery.client.AltarLight.*;
import static com.sourceofmystery.network.AltarRitualPacket.RELEASE;
import static java.lang.Math.*;

/** A client clock interpolates the offerings. The last impact waits for the server's actual release. */
@Mod.EventBusSubscriber(modid="sourceofmystery",value=Dist.CLIENT)
public final class AltarRitualRenderer {
    private static final Map<BlockPos,Rite> ACTIVE = new HashMap<>();
    private static ClientLevel world;
    private static final RenderType GLOW=texture("cinematic/divine/flare_01");
    private static final RenderType SCRIPT=texture("entity/divine_blessing_halo_ring_2");
    private static final RenderType SEAL=texture("effect/staff/arcane_circle_cc0");
    private static final RenderType SUN=texture("entity/heaven_sigil");
    private static final Vec3 FLOOR=new Vec3(0,.54,0), HEART=new Vec3(0,1.60,0);
    private static final int[] COLORS={0xff8036,0xffbd55,0x27d7bc,0x65e5ff,0x924cff,0xe051ff,0xff4b17,0xff9822,0x81afff,0xffcf70};
    private static final int[] ACCENTS={0xffdb80,0xffe7bb,0x91ffb5,0xb2d7ff,0x598cff,0xff87c0,0xffbd44,0xff4733,0xc6a3ff,0xfff9e1};

    private static final class Buffers {
        // Foil items emit their base and glint vertices simultaneously.
        static final MultiBufferSource.BufferSource LOCAL=createBuffers();
        private static MultiBufferSource.BufferSource createBuffers() {
            Map<RenderType,BufferBuilder> foil=new java.util.LinkedHashMap<>();
            for (RenderType layer : new RenderType[]{RenderType.glint(), RenderType.glintDirect(),
                    RenderType.glintTranslucent(), RenderType.entityGlint(), RenderType.entityGlintDirect(),
                    RenderType.armorGlint(), RenderType.armorEntityGlint()}) {
                foil.put(layer,new BufferBuilder(8192));
            }
            return MultiBufferSource.immediateWithBuffers(foil,new BufferBuilder(262144));
        }
    }

    private static void checkLevel(ClientLevel level) {
        if(world!=level){ACTIVE.clear();world=level;}
    }

    public static void receive(AltarRitualPacket packet) {
        checkLevel(Minecraft.getInstance().level);
        if(world==null || !world.dimension().location().equals(packet.dimension()))return;
        if(packet.age()<0) ACTIVE.remove(packet.altar());
        else ACTIVE.put(packet.altar(),new Rite(packet));
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END)return;
        Minecraft mc=Minecraft.getInstance();
        checkLevel(mc.level);
        if(world==null || mc.isPaused() || ACTIVE.isEmpty())return;
        ACTIVE.values().removeIf(rite -> ++rite.age > (rite.released ? RELEASE+33 : RELEASE+60)
                || !world.hasChunkAt(rite.packet.altar())
                || !world.getBlockState(rite.packet.altar()).is(ModBlocks.MYSTERY_ALTAR.get()));
    }

    @SubscribeEvent public static void shake(ViewportEvent.ComputeCameraAngles event) {
        var mc=Minecraft.getInstance();
        if(ACTIVE.isEmpty() || world!=mc.level || mc.player==null || mc.isPaused())return;
        double strength=0, phase=0;
        for(Rite rite:ACTIVE.values()){
            if(!AltarRitualPacket.usesChaosCore(rite.packet.tier()))continue;
            double t=rite.age+event.getPartialTick()-AltarRitualPacket.BURST;
            if(t<0 || t>18)continue;
            double distance=event.getCamera().getPosition().distanceTo(rite.packet.altar().getCenter());
            double weight=(1-ease(distance,4,18))*exp(-t*.173)*(1-ease(t,14,18));
            if(weight>strength){strength=weight;phase=t;}
        }
        if(strength<=0)return;
        double scale=strength*mc.options.screenEffectScale().get();
        event.setPitch(event.getPitch()+(float)(scale*(4.25*cos(phase*1.96)+.9*sin(phase*3.6))));
        event.setYaw(event.getYaw()+(float)(scale*2.54*sin(phase*2.65)));
        event.setRoll(event.getRoll()+(float)(scale*2.0*cos(phase*1.35)));
    }

    // Capture the world matrix before Forge switches to the final level pass.
    // Draw after clouds so distant clouds cannot cut holes in transparent ribbons.
    private static final PoseStack VIEW = new PoseStack();
    private static boolean pending;
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if(ACTIVE.isEmpty() || world!=Minecraft.getInstance().level || OutsiderShaderCompat.shadowPass())return;
        if(event.getStage()==RenderLevelStageEvent.Stage.AFTER_ENTITIES){
            VIEW.last().pose().set(event.getPoseStack().last().pose());
            VIEW.last().normal().set(event.getPoseStack().last().normal());
            pending=true;
            return;
        }
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL || !pending)return;
        pending=false;
        var pose=VIEW;
        var camera=event.getCamera();
        for(Rite rite:ACTIVE.values()){
            Vec3 eye=camera.getPosition().subtract(rite.packet.altar().getCenter());
            if(eye.lengthSqr()>48*48 || !event.getFrustum().isVisible(rite.bounds))continue;
            pose.pushPose();
            try {
                pose.translate(-eye.x,-eye.y,-eye.z);
                var light=new AltarLight(pose,Buffers.LOCAL,eye,camera.rotation());
                rite.render(pose,light,event.getPartialTick());
            } finally {
                Buffers.LOCAL.endBatch();
                pose.popPose();
            }
        }
    }

    static double ease(double t,double from,double to){
        double u=max(0,min(1,(t-from)/(to-from)));
        return u*u*(3-2*u);
    }
    private static Vec3 polar(double angle,double radius,double height){
        return new Vec3(cos(angle)*radius,height,sin(angle)*radius);
    }

    static final class Rite {
        final AltarRitualPacket packet;
        final AABB bounds;
        final ItemStack[] items;
        final ItemStack result;
        final boolean released,plus;
        final int rank,group,col,accent;
        final double radius;
        int age;

        Rite(AltarRitualPacket packet) {
            this.packet=packet;
            age=packet.age();
            released=age>=RELEASE;
            rank=packet.tier().getPriority();
            group=rank/2;
            plus=rank%2==1;
            col=COLORS[rank]; accent=ACCENTS[rank];
            radius=1.16+rank*.135;
            bounds=new AABB(packet.altar()).inflate(6,2,6).expandTowards(0,14,0);
            items=packet.offerings().stream().map(o->new ItemStack(o.item())).toArray(ItemStack[]::new);
            result=new ItemStack(packet.result());
        }

        private Vec3 path(int i,double t){
            double delay=10.0*i/items.length;
            double rise=ease(t,delay,29+delay), orbit=max(0,t-20);
            double fuse=ease(t,78+delay*.55,108);
            double spin=orbit*(.026+.004*rank)+orbit*orbit*(.00048+.00005*rank);
            double theta=i*TAU/items.length+spin;
            double y=.10*sin(theta*2),r=radius;
            switch(group){
                case 0 -> {
                    theta=i*TAU/items.length+spin*.54;
                    y=(plus?.32:.13)*sin(theta*2)+.17*abs(sin(orbit*.131));
                    r*=1-.13*pow(abs(cos(orbit*.131)),8);
                }
                case 1 -> {
                    if(plus && i%2==1)theta=-theta;
                    y=.57*sin(theta+(plus && i%2==1?PI:0));
                    r*=.9+.12*cos(orbit*.14);
                }
                case 2 -> {
                    double tilt=plus?1.17:.74;
                    y=r*sin(theta)*sin(tilt);
                    double axis=(plus && i%2==1?-1:1)*orbit*.036;
                    theta=atan2(sin(theta)*cos(tilt),cos(theta))+axis;
                    r=sqrt(r*r-y*y);
                    y=.39+y*.72;
                }
                case 3 -> {
                    y=.5+.57*sin(2*theta+orbit*.06);
                    r*=.9+.11*sin(orbit*.085);
                }
            }
            Vec3 target=polar(theta,r*(1-fuse),1.60+y*(1-fuse));
            return packet.offerings().get(i).offset().lerp(target,rise).add(0,.42*sin(rise*PI),0);
        }

        void display(PoseStack pose,ItemStack item,Vec3 pos,double angle,double size){
            if(size<.01)return;
            pose.pushPose();
            pose.translate(pos.x,pos.y,pos.z);
            pose.mulPose(Axis.YP.rotation((float)angle));
            pose.scale((float)size,(float)size,(float)size);
            Minecraft.getInstance().getItemRenderer().renderStatic(item,ItemDisplayContext.GROUND,
                    LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,pose,Buffers.LOCAL,world,0);
            pose.popPose();
        }

        void render(PoseStack pose,AltarLight fx,float partial){
            double t=released?age+partial:min(RELEASE-.1,age+partial);
            if(AltarRitualPacket.usesChaosCore(packet.tier())){
                DivineForgeRitual.draw(this,pose,fx,Buffers.LOCAL,t);
                return;
            }
            double show=ease(t,0,23), veil=show*(1-ease(t,100,115));
            double charge=ease(t,33,97), arrival=ease(t,105,115);
            double after=max(0,t-RELEASE), blast=released?1-ease(after,0,21+group*2):0;
            double fade=1-ease(after,2,17+group*3);
            double facing=atan2(fx.eye.x,fx.eye.z);
            Vec3 side=UP.cross(fx.eye).normalize();
            Vec3 behind=UP.cross(side);
            boolean near=fx.eye.lengthSqr()<20*20;
            if(t<109)for(int i=0;i<items.length;i++){
                display(pose,items[i],path(i,t),facing+.67*sin(t*.093+i),1.04*(1-ease(t,96,109)));
            }
            if(arrival>0 && !released) {
                double scale=(1.85+.13*rank)*arrival*(1-.59*ease(t,124,128));
                display(pose,result,HEART.add(0,.24*sin(arrival*PI),0),facing+(1-arrival)*PI*1.5+.16*sin(t*.16),scale);
            }
            Buffers.LOCAL.endBatch();

            double surge=show*fade;
            double sealSize=(radius+.43)*(.36+.64*show)*(1+.34*(1-blast)*(released?1:0));
            if(rank>0)fx.stamp(group>=3?SUN:SCRIPT,FLOOR,EAST,SOUTH,.014*t,sealSize,col,surge*.89);
            if(group>=2)fx.stamp(SCRIPT,FLOOR.add(0,.05,0),EAST,SOUTH,-t*.021,sealSize*1.17,accent,surge);
            if(group>=3)fx.stamp(SEAL,HEART.add(behind.scale(.95)).add(0,.32,0),side,UP,-t*.012,
                    (plus?2.27:1.9)*ease(t,38,83),accent,ease(t,38,83)*fade*.72);
            double flash=ease(t,90,106)*(1-ease(t,106,114));
            fx.stamp(GLOW,HEART,fx.right,fx.up,0,(1.25+group*.66)*(1+flash+blast),accent,
                    .52*veil+flash+.85*blast);
            fx.stamp(GLOW,FLOOR,fx.right,fx.up,0,2.6,col,.51*surge);
            fx.begin();
            if(t<110){
                for(int i=0;i<items.length;i++){
                    Vec3 p=path(i,t);
                    int samples=near?16:7;
                    for(int k=1;k<=samples;k++){
                        double u=1-k/(double)samples;
                        Vec3 q=path(i,max(0,t-(1-u)*(5+group*2)));
                        fx.ray(p,q,.088*u+.011,.088*u,col,(.30+.47*charge)*u*veil);
                        fx.ray(p,q,.016*u+.002,.016*u,WHITE,.70*veil*u);
                        p=q;
                    }
                }
            }
            fx.ring(FLOOR,EAST,SOUTH,sealSize*.8,.032+.014*group,col,surge*.76);
            fx.ring(FLOOR,EAST,SOUTH,sealSize*.8,.011,WHITE,surge*.92);
            switch(group){
                case 0 -> smith(fx,t,veil);
                case 1 -> helix(fx,t,veil);
                case 2 -> eclipse(fx,t,veil);
                case 3 -> dragons(fx,t,veil,near);
            }
            sparks(fx,t,surge,near);
            if(flash>0)fx.star(HEART,flash*(.48+.16*group),accent,flash);
            if(released)impact(fx,after,blast,near);
            fx.finish();
        }
        private void smith(AltarLight fx,double t,double a){
            if(a<=0)return;
            double cycle=(t+12)%24/24;
            double strike=pow(1-cycle,3);
            fx.star(HEART,.15+.33*strike,accent,a);
            fx.ring(FLOOR,EAST,SOUTH,.26+cycle*1.2,.075,col,a*(1-cycle));
            if(plus){
                for(int i=0;i<6;i++){
                    Vec3 p=polar(i*TAU/6+t*.016,1.27,.52);
                    fx.ray(p,p.add(0,.23+.56*strike,0),.095,0,accent,a);
                }
            }
        }

        private void helix(AltarLight fx,double t,double a){
            if(a<=0)return;
            for(int i=0;i<(plus?4:2);i++){
                double angle=t*.089+i*PI;
                Vec3 prev=null;
                for(int j=0;j<=42;j++){
                    double u=j/42.,r=1.57*(1-u)+.17;
                    double theta=(angle+u*TAU)*(i<2?1:-1)+(i>=2?PI/2:0);
                    Vec3 p=polar(theta,r,i>=2?3.12-u*1.52:.58+u*1.02);
                    if(prev!=null)fx.ray(prev,p,.084,.085,i>=2?accent:col,a*sin(PI*u)*.95);
                    prev=p;
                }
            }
            fx.star(HEART,.33+.08*sin(t*.12),WHITE,a);
        }

        private void eclipse(AltarLight fx,double t,double a){
            if(a<=0)return;
            double lift=ease(t,18,53),fold=1-ease(t,83,110);
            for(int i=0;i<(plus?3:2);i++){
                double theta=t*.043+i*PI/3;
                Vec3 axis=polar(theta,1,0),second=polar(theta+PI/2,.49,(i%2==0?.87:-.87)*lift);
                double r=(1.24+i*.24)*fold;
                fx.ring(HEART,axis,second,r,.10,i==1?accent:col,.53*a);
                fx.ring(HEART,axis,second,r,.014,WHITE,.85*a);
                for(int j=0;j<2;j++){
                    double k=t*.126+j*PI+i;
                    Vec3 tip=HEART.add(axis.scale(r*cos(k))).add(second.scale(r*sin(k)));
                    fx.star(tip,.14,accent,a);
                }
            }
            if(plus)for(int i=0;i<8;i++){
                double k=i*PI/4-t*.027;
                Vec3 p=polar(k,2.18*fold,.57);
                fx.ray(p,p.add(0,lift*(1.06+.45*cos(t*.1+i)),0),.15,.006,col,.6*a);
            }
        }

        private Vec3 dragonPoint(double t,double u,int dragon){
            double wind=ease(t,30,92),end=ease(t,82+u*10,105+u*6);
            double theta=dragon*PI+t*.081+wind*2.2-u*4.8;
            double r=(2.15+.25*sin(u*8+t*.09))*(1-end);
            double h=.72+wind*1.45+.76*sin(theta*1.85-u*3+t*.053)-.46*u;
            return polar(theta,r,h+(1.6-h)*end);
        }

        private void dragons(AltarLight fx,double t,double a,boolean near){
            a*=ease(t,18,44);
            if(a<.01)return;
            int n=near?66:34;
            for(int d=0;d<(plus?2:1);d++){
                int tint=d==0?col:accent;
                Vec3 head=dragonPoint(t,0,d),p=head;
                Vec3 front=head.subtract(dragonPoint(t,.016,d)).normalize();
                Vec3 lateral=front.cross(UP).normalize(),normal=lateral.cross(front);
                for(int j=1;j<=n;j++){
                    double u=j/(double)n, width=.21*pow(1-u,.72);
                    Vec3 q=dragonPoint(t,u,d);
                    fx.ray(p,q,width*1.95,width*1.95,tint,a*.58);
                    fx.ray(p,q,width*.65,width*.65,accent,a);
                    fx.ray(p,q,width*.18,width*.18,WHITE,a);
                    if(j%3==1)fx.ray(q,q.add(UP.scale(width*1.72)).add(q.subtract(p).scale(.72)),width*.45,0,tint,a);
                    p=q;
                }
                Vec3 jaw=head.add(front.scale(.52));
                fx.ray(head,jaw,.31,.075,tint,a);
                for(int s:new int[]{-1,1}){
                    Vec3 cheek=head.add(lateral.scale(.148*s));
                    Vec3 horn=cheek.add(lateral.scale(.18*s)).add(normal.scale(.42)).add(front.scale(-.48));
                    fx.ray(cheek,horn,.083,0,accent,a);
                    fx.ray(cheek,jaw,.12,.018,WHITE,a);
                    fx.star(cheek.add(front.scale(.18)).add(normal.scale(.07)),.112,WHITE,a);
                }
            }
        }

        private void sparks(AltarLight fx,double t,double a,boolean near){
            int n=near?10+rank*6:9;
            for(int i=0;i<n;i++){
                double u=(t/(43+i%17)+i*.61803)%1;
                double r=(radius+.43)*(.45+.6*abs(cos(i*33.7)))*(1-u*.46);
                Vec3 p=polar(i*2.40+t*.024+u,r,.56+u*(1.4+group*.67));
                double brightness=sin(u*PI)*a;
                if(i%3==0)fx.star(p,.055+.025*sin(t*.15+i),accent,brightness);
                else fx.ray(p,p.add(0,.12+.06*group,0),.021,0,col,brightness);
            }
        }

        private void impact(AltarLight fx,double t,double a,boolean near){
            double travel=1-pow(1-min(1,t/(16+group*3)),3);
            double r=.23+travel*(1.66+.79*group);
            fx.ring(FLOOR,EAST,SOUTH,r,.046+.14*a,col,a);
            fx.ring(FLOOR,EAST,SOUTH,r,.022,WHITE,a);
            if(plus)fx.ring(FLOOR.add(0,.24,0),EAST,SOUTH,r*.78,.084,accent,a*.71);
            if(group>1)fx.ring(HEART,fx.right,fx.up,r*.78,.12,col,a*.57);
            int n=near?14+rank*5:10;
            for(int i=0;i<n;i++){
                double theta=i*2.39996, k=.46+.54*abs(cos(i*14.27));
                double h=.72*sin(i*42.81)+.37;
                Vec3 dir=polar(theta,1,h).normalize().scale(k*r*.87);
                Vec3 p=HEART.add(dir).add(0,-.0029*t*t,0);
                fx.ray(p,p.subtract(dir.scale(.27*a)),.033,0,i%3==0?WHITE:col,a);
                if(i%3==0)fx.star(p,.09,accent,a);
            }
        }
    }
}
