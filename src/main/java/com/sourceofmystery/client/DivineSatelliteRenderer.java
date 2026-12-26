package com.sourceofmystery.client;

import com.mojang.math.Axis;
import com.sourceofmystery.item.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

/** Persistent visual state; movement changes opacity only, never server combat or satellite lifetime. */
@Mod.EventBusSubscriber(modid="sourceofmystery",value=Dist.CLIENT)
public final class DivineSatelliteRenderer {
    private static final Map<UUID,State> STATES=new HashMap<>();
    private static final DivineSatelliteVisual[] INNER={new DivineSatelliteVisual("white_star",true),new DivineSatelliteVisual("black_star",true)};
    private static ClientLevel world;
    private static final DivineManifestation LIGHTS=new DivineManifestation();
    private static final ArmorParticlePattern.SatelliteRing RING=ArmorParticlePattern.attackRing(MysteryArmorMaterial.DIVINE_BLESSING);
    public static void receive(com.sourceofmystery.network.SatelliteSyncPacket packet){
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null)return;
        if(mc.player.getUUID().equals(packet.wearer()))ClientSatelliteCache.busyMask=packet.busyMask();
        Player wearer=mc.level.getPlayerByUUID(packet.wearer());
        if(wearer==null)return;
        State state=STATES.computeIfAbsent(packet.wearer(),id->new State(wearer.position()));
        state.updated=mc.level.getGameTime();
        for(int i=0;i<5;i++){
            Vec3 pos=packet.flight()[i];
            Vec3[] path=state.trail[i];
            Vec3 last=state.to[i];
            if(pos==null || last==null || last.distanceToSqr(pos)>16){
                Arrays.fill(path,null);
                if(pos!=null)path[0]=pos;
            }else{
                System.arraycopy(path,0,path,1,path.length-1);
                path[0]=last;
            }
            state.to[i]=pos;
        }
    }
    static int activeFlight(UUID id){
        State state=STATES.get(id);int mask=0;
        if(state!=null)for(int i=0;i<5;i++)if(state.to[i]!=null)mask|=1<<i;
        return mask;
    }
    static int visibleLights(UUID id){State state=STATES.get(id);return state==null?0:state.visible;}
    private static final class State {
        Vec3 last;float previous,alpha;int still,visible;long updated;
        final Vec3[] to=new Vec3[5],frame=new Vec3[5];
        // Samples are references to already received positions; no trail packets.
        final Vec3[][] trail=new Vec3[5][10];
        State(Vec3 position){last=position;}
    }
    public static float visibility(UUID player){State state=STATES.get(player);return state==null?0:state.alpha;}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;var mc=Minecraft.getInstance();
        if(world!=mc.level){STATES.clear();world=mc.level;}
        if(world==null||mc.isPaused())return;
        Set<UUID> present=new HashSet<>();
        for(Player player:world.players()){
            if(!wearsDivine(player))continue;present.add(player.getUUID());
            State state=STATES.computeIfAbsent(player.getUUID(),id->new State(player.position()));
            if(world.getGameTime()-state.updated>8 && activeFlight(player.getUUID())!=0){
                Arrays.fill(state.to,null);
                for(Vec3[] points:state.trail)Arrays.fill(points,null);
                if(player==mc.player)ClientSatelliteCache.busyMask=0;
            }
            boolean moving=player.position().distanceToSqr(state.last)>.0001;
            state.last=player.position();state.previous=state.alpha;state.still=moving?0:state.still+1;
            float target=state.still>=3?1:0;
            state.alpha=Mth.clamp(state.alpha+(target>state.alpha?1f/24:target<state.alpha?-1f/16:0),0,1);
        }
        STATES.keySet().removeIf(id->!present.contains(id));
    }
    private static boolean wearsDivine(Player player){return player.isAlive()&&!player.isSpectator()
            &&ChestplateEffectHandler.getChestplateMaterial(player)==MysteryArmorMaterial.DIVINE_BLESSING;}
    @SubscribeEvent public static void render(RenderLevelStageEvent event){
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES||DivineCGDirector.active()||OutsiderShaderCompat.shadowPass())return;
        var mc=Minecraft.getInstance();if(mc.level==null||STATES.isEmpty())return;
        var poses=event.getPoseStack();var buffers=mc.renderBuffers().bufferSource();var camera=event.getCamera().getPosition();
        float partial=event.getPartialTick();double time=mc.level.getGameTime()+partial;
        boolean rendered=false;
        poses.pushPose();
        try{
            for(Player player:mc.level.players()){
                if(!wearsDivine(player)||player.distanceToSqr(camera)>4096)continue;
                boolean first=player==mc.player&&mc.getCameraEntity()==player&&mc.options.getCameraType().isFirstPerson();
                State state=STATES.get(player.getUUID());if(state==null)continue;
                float alpha=Mth.lerp(partial,state.previous,state.alpha);
                if(first && ClientSatelliteCache.busyMask==0){state.visible=0;continue;}
                Vec3 origin=new Vec3(Mth.lerp(partial,player.xo,player.getX()),Mth.lerp(partial,player.yo,player.getY()),Mth.lerp(partial,player.zo,player.getZ()));
                state.visible=0;
                for(int i=0;i<5;i++){
                    Vec3 to=state.to[i];
                    if(to!=null)state.frame[i]=state.trail[i][0].lerp(to,partial);
                    else if(first || (player==mc.player&&(ClientSatelliteCache.busyMask&(1<<i))!=0))state.frame[i]=null;
                    else state.frame[i]=RING.idlePos(player,0,i).subtract(player.position()).add(origin);
                    if(state.frame[i]!=null)state.visible++;
                }
                if(state.visible>0)LIGHTS.satellites(poses,buffers,camera,state.frame,state.trail,time,partial);
                if(first||alpha<=.001f||origin.distanceToSqr(camera)>1024)continue;
                rendered=true;
                for(int i=0;i<2;i++){
                    double angle=time*.07+i*Math.PI;
                    Vec3 position=origin.add(Math.cos(angle),1.2+.09*Math.sin(time*.045+i*Math.PI),Math.sin(angle));
                    float twinkle=.66f+.34f*(float)Math.pow(.5+.5*Math.sin(time*.19+i*2.3),2);
                    poses.pushPose();poses.translate(position.x-camera.x,position.y-camera.y,position.z-camera.z);
                    poses.mulPose(Axis.YP.rotationDegrees((float)(time*1.8+i*90)));
                    INNER[i].render(poses,buffers,alpha*twinkle,time);poses.popPose();
                }
            }
            if(rendered)buffers.endBatch();
        }finally{poses.popPose();}
    }
}
