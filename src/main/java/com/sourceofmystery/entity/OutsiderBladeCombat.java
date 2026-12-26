package com.sourceofmystery.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

/** Server hit geometry and public timing constants also used by the native crescent visuals. */
public final class OutsiderBladeCombat {
    public static final double SWEEP_RANGE=7.5, SWEEP_HALF_ANGLE=75, BLADE_SPEED=1.25, BLADE_RANGE=56, BLADE_RADIUS=1.25;
    public static final int SWEEP_HIT=20, SWEEP_VISUAL_END=32, SWEEP_END=42, BLADE_RELEASE=24, BLADE_END=52;
    public static final float SWEEP_DAMAGE=100, BLADE_DAMAGE=80;
    private OutsiderBladeCombat(){}
    public static Vec3 bladeOrigin(LivingEntity caster){
        Vec3 center=caster.getBoundingBox().getCenter();
        return new Vec3(center.x,Math.max(center.y,caster.getY()+BLADE_RADIUS+.2),center.z);
    }
    public static Vec3 bladeAim(LivingEntity target){
        Vec3 center=target.getBoundingBox().getCenter();
        return new Vec3(center.x,Math.max(center.y,target.getY()+BLADE_RADIUS+.2),center.z);
    }
    public static Vec3 right(Vec3 direction){
        Vec3 axis=Math.abs(direction.y)>.96?new Vec3(0,0,1):new Vec3(0,1,0);
        return direction.cross(axis).normalize();
    }
    public static boolean inSweep(Vec3 origin, Vec3 direction, AABB box){
        Vec3 delta=box.getCenter().subtract(origin);
        Vec3 flat=new Vec3(delta.x,0,delta.z),facing=new Vec3(direction.x,0,direction.z);
        return delta.lengthSqr()<=SWEEP_RANGE*SWEEP_RANGE
                && (flat.lengthSqr()<.01 || (facing.lengthSqr()>1e-8
                    && flat.normalize().dot(facing.normalize())>=Math.cos(Math.toRadians(SWEEP_HALF_ANGLE))));
    }
    private static boolean allowed(LivingEntity owner,LivingEntity victim){
        return owner instanceof OutsiderEntity boss?boss.canAffect(victim):victim!=owner&&victim.isAlive()&&!victim.isSpectator();
    }
    private static boolean clear(ServerLevel level,Vec3 from,Vec3 to,OutsiderSpell spell){
        return level.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,spell)).getType()!=HitResult.Type.BLOCK;
    }
    static void tick(OutsiderSpell spell, LivingEntity owner){
        ServerLevel level=(ServerLevel)spell.level();int age=(int)spell.age(0);
        if(spell.kind()==OutsiderSpell.SPATIAL_CLEAVE){
            if(age>=SWEEP_HIT&&!spell.bladeReleased){
                spell.bladeReleased=true;
                for(var victim:level.getEntitiesOfClass(LivingEntity.class,spell.getBoundingBox().inflate(SWEEP_RANGE),
                        e->allowed(owner,e)&&inSweep(spell.position(),spell.bladeDirection(),e.getBoundingBox())))
                    if(clear(level,spell.position(),victim.getBoundingBox().getCenter(),spell))
                        hit(spell,owner,victim,SWEEP_DAMAGE);
                level.playSound(null,spell.blockPosition(),SoundEvents.PLAYER_ATTACK_SWEEP,SoundSource.HOSTILE,2,.6f);
                level.playSound(null,spell.blockPosition(),SoundEvents.AMETHYST_BLOCK_BREAK,SoundSource.HOSTILE,1.2f,.55f);
            }
            if(age>=SWEEP_VISUAL_END)spell.discard();return;
        }
        Vec3 from=spell.position(),to=spell.trajectoryPosition(0),direction=spell.bladeDirection();
        Vec3 right=right(direction),up=right.cross(direction).normalize();boolean blocked=false;
        double length=from.distanceTo(to),fraction=1;
        // Nine rays cover the blade's full cross-section, including grazing a wall.
        for(double x:new double[]{-BLADE_RADIUS,0,BLADE_RADIUS})for(double y:new double[]{-BLADE_RADIUS,0,BLADE_RADIUS}){
            Vec3 offset=right.scale(x).add(up.scale(y));
            var clip=level.clip(new ClipContext(from.add(offset),to.add(offset),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,spell));
            if(clip.getType()==HitResult.Type.BLOCK){blocked=true;fraction=Math.min(fraction,length<1e-8?0:clip.getLocation().distanceTo(from.add(offset))/length);}
        }
        to=from.lerp(to,Math.max(0,Math.min(1,fraction)));
        for(var victim:level.getEntitiesOfClass(LivingEntity.class,new AABB(from,to).inflate(BLADE_RADIUS),e->allowed(owner,e)&&!spell.bladeVictims.contains(e.getUUID()))){
            AABB expanded=victim.getBoundingBox().inflate(BLADE_RADIUS);
            var crossing=expanded.clip(from,to);
            if((expanded.contains(from)||crossing.isPresent())&&clear(level,crossing.orElse(from).subtract(direction.scale(.01)),victim.getBoundingBox().getCenter(),spell)){
                spell.bladeVictims.add(victim.getUUID());hit(spell,owner,victim,BLADE_DAMAGE);
            }
        }
        spell.setPos(to);
        if(blocked||age*BLADE_SPEED>=BLADE_RANGE){
            level.sendParticles(ParticleTypes.REVERSE_PORTAL,to.x,to.y,to.z,16,.4,.5,.4,.06);spell.discard();
        }
    }
    private static void hit(OutsiderSpell spell,LivingEntity owner,LivingEntity victim,float amount){
        if(!victim.hurt(spell.damage(spell.kind()==OutsiderSpell.SPATIAL_CLEAVE?"outsider_spatial_slash":"outsider_void_blade"),amount))return;
        Vec3 away=victim.position().subtract(spell.position());
        victim.knockback(.8,-away.x,-away.z);
        Vec3 p=victim.getBoundingBox().getCenter();
        ((ServerLevel)spell.level()).sendParticles(ParticleTypes.ENCHANTED_HIT,p.x,p.y,p.z,12,.3,.4,.3,.08);
    }
}
