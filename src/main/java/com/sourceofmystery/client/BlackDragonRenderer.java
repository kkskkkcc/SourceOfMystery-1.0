package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sourceofmystery.entity.LegendaryBlackDragon;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import com.sourceofmystery.cinematic.BlackDragonCast;
import com.sourceofmystery.cinematic.BlackDragonFlight;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.ease;

public final class BlackDragonRenderer extends EntityRenderer<LegendaryBlackDragon> {
    public BlackDragonRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=5;}
    @Override public ResourceLocation getTextureLocation(LegendaryBlackDragon e){return BlackDragonRig.BODY;}
    @Override public void render(LegendaryBlackDragon e,float yaw,float partial,PoseStack ps,MultiBufferSource out,int light){
        var m=e.move(); float t=e.age(partial);
        float fly=LegendaryBlackDragon.flight(m,t);
        float pitch=LegendaryBlackDragon.pitch(m,t);
        float turn=e.turning.steer(partial);
        float bank=BlackDragonFlight.banking(m,t);
        float heading=Mth.rotLerp(partial,e.yRotO,e.getYRot());
        var cast=BlackDragonCast.uses(m)?e.casting(t,heading,partial):null;
        float stride=(1-fly)*Mth.clamp((float)Math.hypot(e.getX()-e.xo,e.getZ()-e.zo)*2,0,1);
        if(m==LegendaryBlackDragon.Move.RUSH)stride=0; // The rig drives this gait from the dash clock.
        float crush=m.airborne()?(float)(ease(t,0,6)*(1-ease(t,6,16))+.67*ease(t,m.duration-13,m.duration-6)*(1-ease(t,m.duration-6,m.duration))):0;
        float bend=LegendaryBlackDragon.lean(m,t);
        float fall=(float)ease(e.deathTime+partial,1,20);
        BlackDragonRig.drawCast(ps,out,cast,e.turning,partial,heading,pitch,bank+fall*70,e.tickCount+partial,
                m,t,fly,bend+fall*.67f,fall+crush,0,OutsiderShaderCompat.shadowPass() || entityRenderDispatcher.distanceToSqr(e)>72*72,
                LightTexture.pack(Math.max(10,LightTexture.block(light)),Math.max(10,LightTexture.sky(light))),
                (e.tickCount+partial)*.29f,stride,turn,Math.max(0,e.hurtTime-partial)/10,e.getPosition(partial));
        if(e.isAlive())BlackDragonCombatEffects.anticipation(e,m,t,partial,heading,cast,ps,out);
        if(e.isAlive() && m==LegendaryBlackDragon.Move.ROAR && t>=m.hit && t<m.hit+com.sourceofmystery.cinematic.BlackDragonTimeline.ATTACK_END)
            BlackDragonPressure.report(e);
        if(e.isAlive() && m==LegendaryBlackDragon.Move.ECLIPSE)
            BlackDragonEclipse.render(e,t,cast,ps,out);
        super.render(e,yaw,partial,ps,out,light);
    }
}
