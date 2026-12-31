package com.sourceofmystery.entity;

import com.sourceofmystery.item.ModItems;
import com.sourceofmystery.sound.ModSounds;
import com.sourceofmystery.guardian.GuardianShields;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import com.sourceofmystery.cinematic.BlackDragonStance;
import com.sourceofmystery.cinematic.BlackDragonTurn;
import com.sourceofmystery.cinematic.BlackDragonCombatMotion;
import com.sourceofmystery.cinematic.BlackDragonCast;
import com.sourceofmystery.cinematic.BlackDragonFlight;
import com.sourceofmystery.cinematic.BlackDragonSweep;
import com.sourceofmystery.cinematic.BlackDragonRake;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.ForgeEventFactory;
import org.joml.Vector3f;
import java.util.*;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;

public final class LegendaryBlackDragon extends Monster {
    public static final float SCALE=80f/33.744225f;
    public enum Move {
        REST(0,0,0), BITE(42,70,40), SLAM(38,82,50), WING(26,58,45), TAIL(46,83,45),
        STOMP(18,43,20), BREATH(38,116,60), CROSS(BlackDragonFlight.FIRST,BlackDragonFlight.DURATION,60),
        DOUBLE_BITE(42,106,40), RUSH(38,83,45), ROAR(44,83,20), VOLLEY(38,112,60),
        SWOOP(79,143,45), TALONS(79,143,45), SKY_BITE(79,143,40), SKY_TAIL(79,143,45), HOVER_FIRE(56,155,60),
        CLAW(46,76,45), ECLIPSE(200,300,60), REND(46,114,45);
        public boolean claw(){return this==CLAW || this==REND;}
        public boolean swoop(){return this==SWOOP||this==TALONS||this==SKY_BITE||this==SKY_TAIL;}
        // Hold the apex for 24 ticks. Flight, bank, pitch and wing folding use the same clock.
        public float passTime(float t){return swoop()?t-Mth.clamp(t-30,0,24):t;}
        public boolean airborne(){return swoop()||this==CROSS||this==HOVER_FIRE;}
        public final int hit,duration,damage;
        Move(int h,int d,int a){hit=h; duration=d; damage=a;}
        // At 20 TPS the claw rises for 12 ticks, holds for 30, then drops in 4.
        public int releaseTicks(){return claw()?4:this==TAIL?7:6;}
        public float windup(float t){
            if(this==REST||this==ECLIPSE)return 0;
            float rise=airborne()?16:12;
            float first=(float)(ease(t,0,rise)*(1-ease(t,hit-releaseTicks(),hit)));
            if(this==REND)first+=pulse(t,51,59,78,BlackDragonRake.RETURN_HIT);
            if(this==DOUBLE_BITE)first+=(float)(ease(t,hit+3,hit+11)*(1-ease(t,hit+27,hit+32)));
            return first;
        }
        public boolean meleeConnects(int t){return t==hit || this==DOUBLE_BITE && t==hit+32 || this==REND && t==BlackDragonRake.RETURN_HIT;}
        public float weight(float t) {
            if(this==REST)return 0;
            if(this==ECLIPSE)return (float)(ease(t,0,25)*(1-ease(t,260,292)));
            int hold=switch(this){
                case BREATH,VOLLEY,HOVER_FIRE -> hit+44;
                case DOUBLE_BITE -> hit+37;
                case CROSS -> BlackDragonFlight.LAST;
                case RUSH -> hit+20;
                default -> hit+6;
            };
            if(this==REND)return (float)(pulse(t,42,46,50,59)+pulse(t,78,82,87,111));
            if(this==DOUBLE_BITE)return (float)(ease(t,hit-5,hit)*(1-ease(t,hit+3,hit+11))
                    +ease(t,hit+27,hit+32)*(1-ease(t,hold,duration-3)));
            return (float)(ease(t,hit-releaseTicks(),hit)*(1-ease(t,hold,duration-3)));
        }
    }
    private static final EntityDataAccessor<Integer> ACTION=SynchedEntityData.defineId(LegendaryBlackDragon.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> START=SynchedEntityData.defineId(LegendaryBlackDragon.class,EntityDataSerializers.LONG);
    private static final DustParticleOptions TELL=new DustParticleOptions(new Vector3f(.93f,.025f,.015f),2);
    private final ServerBossEvent bar=new ServerBossEvent(getName(),BossEvent.BossBarColor.RED,BossEvent.BossBarOverlay.NOTCHED_10);
    private final HitPart[] parts={new HitPart(this),new HitPart(this),new HitPart(this),new HitPart(this),new HitPart(this),new HitPart(this)};
    private final Map<UUID,Integer> lastFire=new HashMap<>();
    private Vec3 locked=Vec3.ZERO, base=Vec3.ZERO;
    private static final EntityDataAccessor<Vector3f> BEAM_END=SynchedEntityData.defineId(LegendaryBlackDragon.class,EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> AIM=SynchedEntityData.defineId(LegendaryBlackDragon.class,EntityDataSerializers.VECTOR3);
    private UUID beamTarget;
    private int ultimateCooldown=600, roarCooldown=180, rushCooldown;
    static final int RUSH_TICKS=21;
    static final double RUSH_LENGTH=56;
    final BlackDragonRuin ruin=new BlackDragonRuin();
    private float heading;
    public final BlackDragonTurn turning=new BlackDragonTurn();
    private int delay=50, airCooldown=280, diveCooldown=160, roars;
    private final Set<UUID> struck=new HashSet<>();
    private Move last=Move.REST;

    public LegendaryBlackDragon(EntityType<? extends LegendaryBlackDragon> type, Level l) {
        super(type,l);
        setId(ENTITY_COUNTER.getAndAdd(parts.length+1)+1);
        setNoGravity(true); noCulling=true; noPhysics=true; xpReward=1000;
        setPersistenceRequired();
    }
    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH,10000).add(Attributes.ATTACK_DAMAGE,50)
                .add(Attributes.ARMOR,30).add(Attributes.FOLLOW_RANGE,144).add(Attributes.KNOCKBACK_RESISTANCE,1);
    }
    @Override protected void defineSynchedData() {
        super.defineSynchedData(); entityData.define(ACTION,0); entityData.define(START,0L);
        entityData.define(BEAM_END,new Vector3f());entityData.define(AIM,new Vector3f());
    }
    public Move move(){return Move.values()[entityData.get(ACTION)];}
    public float age(float partial){return level().getGameTime()-entityData.get(START)+partial;}
    @Override public boolean isMultipartEntity(){return true;}
    @Override public PartEntity<?>[] getParts(){return parts;}
    @Override public void setId(int id){
        super.setId(id);
        if(parts!=null)for(int i=0;i<parts.length;i++)parts[i].setId(id+i+1);
    }
    @Override public boolean isPushable(){return false;}
    @Override public void travel(Vec3 input){setDeltaMovement(Vec3.ZERO);}
    @Override public void startSeenByPlayer(ServerPlayer p){super.startSeenByPlayer(p);bar.addPlayer(p);}
    @Override public void stopSeenByPlayer(ServerPlayer p){super.stopSeenByPlayer(p);bar.removePlayer(p);}
    @Override public void die(DamageSource src){bar.removeAllPlayers();super.die(src);}
    @Override protected void dropCustomDeathLoot(DamageSource s,int luck,boolean hit){
        super.dropCustomDeathLoot(s,luck,hit);
        spawnAtLocation(new net.minecraft.world.item.ItemStack(ModItems.DRAGON_SOUL.get(),1+random.nextInt(2)));
        spawnAtLocation(new net.minecraft.world.item.ItemStack(Items.GOLDEN_APPLE,10));
        spawnAtLocation(Items.DRAGON_EGG);
    }
    boolean valid(Player p){return p.isAlive() && !p.isCreative() && !p.isSpectator() && !p.isRemoved() && !GuardianShields.shieldedFromBoss(p);}
    boolean canScorch(Player p) {
        if(tickCount-lastFire.getOrDefault(p.getUUID(),-100)<15)return false;
        lastFire.put(p.getUUID(),tickCount);return true;
    }
    private void begin(Move m) {
        entityData.set(ACTION,m.ordinal()); entityData.set(START,level().getGameTime());
        if(m==Move.REST){beamTarget=null;entityData.set(AIM,new Vector3f());entityData.set(BEAM_END,new Vector3f());delay=getHealth()<3500?12:24;return;}
        last=m;lastFire.clear();struck.clear();ruin.clear();
        if(m==Move.RUSH)rushCooldown=185;
        if(m==Move.ROAR){
            roarCooldown=260;
            playSound(ModSounds.BLACK_DRAW.get(),4,.83f);
        }else if(m==Move.ECLIPSE){
            playSound(ModSounds.BLACK_DRAW.get(),5,1);
        }else if(m==Move.BREATH||m==Move.VOLLEY||m.airborne()){
            playSound(ModSounds.BLACK_ATTACK_ROAR.get(),4,1);
        }else if(m==Move.BITE || m==Move.DOUBLE_BITE || m.claw() || m==Move.TAIL || m==Move.RUSH){
            playSound(ModSounds.BLACK_INHALE.get(),3,m==Move.TAIL?.72f:.92f);
        }else playSound(SoundEvents.ENDER_DRAGON_FLAP,4,.64f);
    }
    private int lastTurnTick=-2;
    private float turnSpeed;
    private void face(Vec3 v,float step) {
        float desired=(float)Math.toDegrees(Math.atan2(-v.x,v.z));
        float error=Mth.wrapDegrees(desired-getYRot());
        if(lastTurnTick!=tickCount-1)turnSpeed=0;
        lastTurnTick=tickCount;
        float speed=Mth.clamp(error*.46f,-step,step);
        turnSpeed=Mth.approach(turnSpeed,speed,step*.36f);
        if(Math.abs(error)<.12f || Math.abs(turnSpeed)>Math.abs(error))turnSpeed=error;
        setYRot(getYRot()+turnSpeed);
        setYHeadRot(getYRot());setYBodyRot(getYRot());
    }
    public static Vec3 forward(float yaw){return Vec3.directionFromRotation(0,yaw);}
    public static float breathYaw(float age){
        // The sign is reversed because the model's lateral axis points toward world +X at yaw 0.
        return (float)(-.42*Mth.clamp((age-60)/22.,-1,1)*pulse(age,12,36,82,104));
    }
    public static float biteYaw(Move m,float t){
        return m==Move.DOUBLE_BITE?-12+24*(float)ease(t,m.hit+4,m.hit+25):0;
    }
    public static float recoil(float t) {
        float d=Math.min(Math.abs(t-38),Math.min(Math.abs(t-57),Math.abs(t-76)));
        return (float)(1-ease(d,0,7));
    }
    public static float flight(Move m,float t){
        return m.airborne()?(float)(ease(t,6,23)*(1-ease(t,m.duration-17,m.duration))):0;
    }
    public static float pitch(Move m,float t){
        if(m==Move.CROSS || m==Move.HOVER_FIRE)return BlackDragonFlight.pitch(m,t);
        float p=m.passTime(t);
        if(!m.swoop())return 0;
        // Commit the snout before a bite. Level the shoulders for the talons.
        double angle=switch(m){
            case SKY_BITE -> -39;
            case TALONS -> 0;
            case SKY_TAIL -> -5;
            default -> -13;
        };
        return flight(m,t)*(float)(16-22*ease(p,16,30)-19*ease(p,31,44)
                +(angle+25)*ease(p,44,54)+(17-angle)*ease(p,56,69)
                -16*ease(p,70,89)+12*ease(t,m.duration-32,m.duration-9));
    }
    public static float lean(Move m,float t) {
        return switch(m){
            case BITE,SKY_BITE -> 1.14f*m.weight(t);
            case DOUBLE_BITE -> .98f*m.weight(t);
            case RUSH -> .83f*m.weight(t);
            case ROAR -> .43f*voice(t-m.hit,false)-.16f*m.windup(t);
            case CLAW,REND -> .58f*m.weight(t);
            case ECLIPSE -> (float)(-.08-.89*ease(t,0,34)+1.45*ease(t,180,200)) * m.weight(t);
            case SWOOP,SKY_TAIL,TALONS -> .47f*flight(m,t);
            case VOLLEY,HOVER_FIRE -> .52f*m.weight(t);
            case SLAM -> .82f*m.weight(t);
            case BREATH -> .55f*m.weight(t);
            case CROSS -> .12f+.33f*BlackDragonFlight.fire(m,t);
            default -> .08f;
        };
    }
    // Same two pivots as the client rig, in Blender's forward/up coordinates.
    public static Vec3 muzzle(Vec3 pos,float yaw,float bend,double x,double z) {
        double c=Math.cos(.38*bend),s=Math.sin(.38*bend);
        double u=x-2.32,v=z-9.04;
        double a=1.84+u*Math.cos(.62*bend)+v*Math.sin(.62*bend);
        double b=2.64-u*Math.sin(.62*bend)+v*Math.cos(.62*bend);
        return pos.add(forward(yaw).scale(SCALE*(.48+a*c+b*s))).add(0,SCALE*(6.4-a*s+b*c),0);
    }
    public BlackDragonCast casting(float t,float yaw){
        return casting(t,yaw,1);
    }
    public BlackDragonCast casting(float t,float yaw,float partial){
        return new BlackDragonCast(move(),t,yaw,new Vec3(entityData.get(AIM)),turning,partial);
    }
    private void breathe(ServerLevel level,Move m,int t,Vec3 target,Vec3 side,boolean release){
        entityData.set(AIM,target.subtract(position()).toVector3f());
        if(release)BlackDragonFire.cast(level,this,position().add(casting(t,getYRot()).lips),target,side);
    }
    private Vec3 mouth(Move move,float age,double x,double z){
        Vec3 offset=mouthOffset(move,age,getYRot(),x,z);
        // Only adjust part picking during locomotion. Attack origins remain locked.
        if(move==Move.REST)offset=offset.yRot(-(x>5?.205f:.11f)*turning.steer(1));
        return position().add(offset);
    }
    private static Vec3 mouthOffset(Move move,float age,float yaw,double x,double z) {
        var stance=BlackDragonStance.combat(move,age);
        if(stance.weight()==1){
            Vec3 point=stance.point(Vec3.ZERO,yaw,x,z);
            if(move==Move.BREATH && x>5)point=point.yRot(breathYaw(age)*.58f);
            if(move==Move.DOUBLE_BITE && x>5)point=point.yRot(-biteYaw(move,age)*(move.weight(age)+move.windup(age))*Mth.DEG_TO_RAD);
            if(move.claw()){
                BlackDragonRake r=BlackDragonRake.at(move,age);
                point=point.yRot(r.twist()*.45f).add(forward(yaw).scale(r.drive()*SCALE));
            }
            return point.add(forward(yaw).scale(BlackDragonCombatMotion.push(move,age)*SCALE));
        }
        Vec3 pivot=Vec3.ZERO.add(0,6*SCALE,0);
        Vec3 air=pivot.add(muzzle(Vec3.ZERO,yaw,lean(move,age),x,z).subtract(pivot)
                .yRot(yaw*Mth.DEG_TO_RAD).xRot(pitch(move,age)*Mth.DEG_TO_RAD).yRot(-yaw*Mth.DEG_TO_RAD));
        return air.lerp(stance.point(Vec3.ZERO,yaw,x,z),stance.weight());
    }
    private void updateParts() {
        float bend=lean(move(),age(0)),low=BlackDragonStance.combat(move(),age(0)).weight();
        Vec3 d=forward(getYRot()),side=new Vec3(d.z,0,-d.x);
        if(BlackDragonCast.uses(move())){
            var cast=casting(age(0),getYRot());
            parts[0].at(position().add(cast.head()),4,4);
            parts[1].at(position().add(cast.throat()),4.2,5);
        }else{
            parts[0].at(mouth(move(),age(0),7,12.45),4,4);
            parts[1].at(mouth(move(),age(0),3.5,10.9),4.2,5);
        }
        for(int i=0;i<2;i++) {
            double sign=i==0?1:-1;
            parts[2+i].at(position().add(side.scale(sign*7)).add(0,5,0),3.6,5.4);
            if(i==0 && move().claw()){
                parts[4].at(BlackDragonRake.at(move(),age(0)).wrist(position(),getYRot()),3.9,5.9);
                continue;
            }
            parts[4+i].at(position().add(side.scale(sign*(7+2*low))).add(d.scale(6+7*low))
                    .add(0,Mth.lerp(low,14-8*bend,6),0),3.9,5.9);
        }
    }
    @Override public void tick(){
        super.tick();
        if(!isAlive())return;
        if(level() instanceof ServerLevel l) {
            bar.setProgress(getHealth()/getMaxHealth());
            Player target=closest(l);
            // Do not bank a free ultimate while no survival player is present.
            if(target!=null){
                if(ultimateCooldown>0)ultimateCooldown--;
                if(roarCooldown>0)roarCooldown--;
                if(airCooldown>0)airCooldown--;
                if(diveCooldown>0)diveCooldown--;
                if(rushCooldown>0)rushCooldown--;
            }
            if(move()!=Move.REST)execute(l,move(),(int)age(0));
            else if(target!=null)choose(l,target);
            ruin.drain(l,this);
        }
        turning.record(getYRot(),position(),move().airborne());
        updateParts();
    }
    private Player closest(ServerLevel level){
        Player best=null;
        double range=144*144;
        for(Player p:level.players()){
            double d=p.distanceToSqr(this);
            if(d<range && valid(p)){range=d;best=p;}
        }
        return best;
    }
    private void choose(ServerLevel l,Player p) {
        Vec3 v=p.position().subtract(position());
        double dist=v.horizontalDistance(),dot=v.dot(forward(getYRot()))/Math.max(dist,.01);
        if(delay>0){
            delay--;
            if(dist>26 || dot>-.25)face(v,1.2f);
            if(delay<18 && dist>31 && dot>.94)advance(l,.39);
            return;
        }
        int phase=getHealth()<3500?2:getHealth()<7000?1:0;
        if(phase>roars && dist<=30 && last!=Move.ROAR){roars=phase;begin(Move.ROAR);return;}
        if(ultimateCooldown<=0 && dist<=105){
            beamTarget=p.getUUID();locked=p.getBoundingBox().getCenter();
            ultimateCooldown=1200;begin(Move.ECLIPSE);return;
        }
        if(roarCooldown<=0 && dist<=28 && last!=Move.ROAR){begin(Move.ROAR);return;}
        if(airCooldown<=0 && random.nextFloat()<.2 && dist<75 && p.position().horizontalDistance()<105) {
            locked=p.position(); base=position();
            heading=dist<1?getYRot():(float)Math.toDegrees(Math.atan2(-v.x,v.z));
            airCooldown=900;begin(Move.CROSS);return;
        }
        if(dist>=11 && dist<74 && dot<-.25 && last!=Move.TAIL){begin(Move.TAIL);return;}
        face(v,4);
        if(dist>=5 && dot<(dist>18?.96:.78))return;
        if(diveCooldown<=0 && dist>12 && dist<56 && p.position().horizontalDistance()<70 && random.nextFloat()<.42f){
            base=position();locked=p.position();heading=getYRot();diveCooldown=300;
            begin(switch(random.nextInt(5)){
                case 0 -> Move.SWOOP; case 1 -> Move.TALONS; case 2 -> Move.SKY_BITE;
                case 3 -> Move.SKY_TAIL; default -> Move.HOVER_FIRE;
            });
            return;
        }
        if(dist>68 && advance(l,.54))return;
        locked=p.position();
        heading=getYRot();
        base=position();
        if(dist>26 && dist<=68 && rushCooldown<=0 && dot>.98 && last!=Move.RUSH
                && (last==Move.BREATH || last==Move.VOLLEY || random.nextFloat()<.32f)){
            begin(Move.RUSH);return;
        }
        if(dist>26 || dist>19 && last!=Move.BREATH && random.nextFloat()<.17f){
            begin(last==Move.BREATH || last!=Move.VOLLEY && random.nextBoolean()?Move.VOLLEY:Move.BREATH);
        }else if(dist<12){
            begin(Move.SLAM);
        }else if(dist<19 || dot<.93){
            if(last.claw())begin(Move.SLAM);
            else begin(phase>0 || random.nextBoolean()?Move.REND:Move.CLAW);
        }else{
            begin(last==Move.BITE?Move.DOUBLE_BITE:last==Move.DOUBLE_BITE && dist<21?Move.CLAW:Move.BITE);
        }
    }
    // Height maps are read only in loaded columns. Never run out into the void.
    private boolean advance(ServerLevel l,double speed){
        Vec3 next=position().add(forward(getYRot()).scale(speed));
        if(next.horizontalDistance()>72 || !l.hasChunkAt(BlockPos.containing(next)))return false;
        int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING,Mth.floor(next.x),Mth.floor(next.z));
        if(y<35 || y>=90 || Math.abs(y-getY())>3)return false;
        setPos(next.x,Mth.approach((float)getY(),y,.6f),next.z);
        return true;
    }
    static boolean meleeArea(Move m,Vec3 offset,float yaw){
        double dist=offset.horizontalDistance(),dot=offset.dot(forward(yaw))/Math.max(.01,dist);
        if(offset.y< -4 || offset.y>7)return false;
        return switch(m){
            case WING -> dist<=27 && dot>.05;
            case STOMP -> dist<=16;
            case BITE,DOUBLE_BITE -> dist>=10 && dist<=32 && dot>.91;
            case SLAM -> dist<=26 && dot>.42 || dist<=16;
            default -> false;
        };
    }
    private void rake(ServerLevel level,Move move,int t){
        boolean back=move==Move.REND && t>=BlackDragonRake.RETURN_HIT-6;
        int dt=t-(back?BlackDragonRake.RETURN_HIT:move.hit);
        if(dt==-4){
            struck.clear();
            playSound(ModSounds.BLACK_CLAW.get(),5,back?1.08f:.88f);
        }
        if(dt<0 || dt>5)return;
        if(dt==0)playSound(SoundEvents.GENERIC_EXPLODE,4,back?.79f:.57f);
        Vec3 wrist=BlackDragonRake.at(move,t).wrist(position(),getYRot());
        Vec3 ground=new Vec3(wrist.x,getY(),wrist.z);
        if(dt%2==0)BlackDragonFire.scratch(level,this,ground,getYRot(),back);
        for(Player p:level.players()){
            if(!valid(p) || struck.contains(p.getUUID()))continue;
            Vec3 v=p.position().subtract(ground);
            if(v.horizontalDistanceSqr()>6.6*6.6 || v.y< -4 || v.y>8 || !hasLineOfSight(p))continue;
            struck.add(p.getUUID());
            Vec3 knock=forward(getYRot()+(back?-56:56));
            if(p.hurt(damageSources().mobAttack(this),move.damage))p.knockback(1.25,-knock.x,-knock.z);
        }
    }
    private void tail(ServerLevel level,int t){
        if(t==BlackDragonSweep.START-3)playSound(ModSounds.BLACK_CLAW.get(),5,.68f);
        if(t<BlackDragonSweep.START || t>BlackDragonSweep.END_SWEEP)return;
        Vec3[] chain=BlackDragonSweep.chain(position(),getYRot(),t);
        BlackDragonFire.tail(level,this,chain,t);
        if(t==Move.TAIL.hit)playSound(SoundEvents.GENERIC_EXPLODE,3,.62f);
        // The tip can cross more than a player's width per tick. Subdivide the
        // arc only if someone is near it, and damage each victim at most once.
        Vec3[][] samples=null;
        for(Player p:level.players()){
            if(!valid(p) || struck.contains(p.getUUID()) || p.distanceToSqr(this)>108*108)continue;
            if(samples==null){
                samples=new Vec3[9][];
                samples[0]=chain;
                for(int k=1;k<samples.length;k++)samples[k]=BlackDragonSweep.chain(position(),getYRot(),t-k/9.);
            }
            for(Vec3[] path:samples)if(BlackDragonSweep.touches(path,p.getBoundingBox())){
                if(hasLineOfSight(p)){
                    struck.add(p.getUUID());
                    Vec3 v=p.position().subtract(position());
                    if(p.hurt(damageSources().mobAttack(this),Move.TAIL.damage))p.knockback(1.6,-v.x,-v.z);
                }
                break;
            }
        }
    }
    static double rushDistance(int ticks){
        double u=Mth.clamp((double)ticks/RUSH_TICKS,0,1);
        return RUSH_LENGTH*(u-.55*Math.sin(2*Math.PI*u)/(2*Math.PI));
    }
    static boolean rushHit(Vec3 previous,Vec3 next,Vec3 dir,AABB box){
        return BlackDragonSweep.band(previous.add(dir.scale(4)),next.add(dir.scale(16)),box,BlackDragonSweep.RADIUS,4,9);
    }
    private void rush(ServerLevel l,int t){
        int frame=t-Move.RUSH.hit;
        Vec3 dir=forward(heading);
        if(frame==-6)playSound(ModSounds.BLACK_DIVE.get(),4,.86f);
        if(frame<0 && frame>=-24 && frame%4==0){
            Vec3 side=forward(heading+90);
            for(int i=8;i<=72;i+=8)for(int s=-1;s<=1;s+=2){
                Vec3 p=position().add(dir.scale(i)).add(side.scale(BlackDragonSweep.RADIUS*s));
                if(!l.hasChunkAt(BlockPos.containing(p)))continue;
                int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING,Mth.floor(p.x),Mth.floor(p.z));
                if(Math.abs(y-getY())<=6)l.sendParticles(TELL,p.x,y+.2,p.z,2,.27,.16,.27,0);
            }
        }
        if(frame<0 || frame>=RUSH_TICKS)return;
        Vec3 previous=position();
        double travel=rushDistance(frame+1)-rushDistance(frame);
        // Never skip an unloaded column or a void gap at peak speed.
        int steps=(int)Math.ceil(travel/.75);
        for(int i=0;i<steps;i++)if(!advance(l,travel/steps))break;
        Vec3 next=position();
        Vec3 front=next.add(dir.scale(16));
        if(ForgeEventFactory.getMobGriefingEvent(l,this)){
            ruin.mark(front,Move.RUSH);
            if(frame==0)for(int i=4;i<16;i+=4)ruin.mark(next.add(dir.scale(i)),Move.RUSH);
        }
        for(Player p:l.players()){
            if(!valid(p)||struck.contains(p.getUUID())||!rushHit(previous,next,dir,p.getBoundingBox())
                    ||!hasLineOfSight(p))continue;
            struck.add(p.getUUID());
            if(p.hurt(damageSources().mobAttack(this),Move.RUSH.damage))p.knockback(1.8,-dir.x,-dir.z);
        }
        if(previous.distanceToSqr(next)<1e-6 || frame==RUSH_TICKS-1){
            playSound(ModSounds.BLACK_IMPACT.get(),3,.83f);
            // A ledge cancels the damaging run, not the braking animation.
            // Skip the remaining active ticks. Keep the recovery/cooldown.
            if(frame<RUSH_TICKS-1)entityData.set(START,level().getGameTime()-Move.RUSH.hit-RUSH_TICKS);
        }
    }
    @Override public void handleEntityEvent(byte id){
        if(level().isClientSide && BlackDragonFlight.strength(id)>0){
            com.sourceofmystery.client.BlackDragonPressure.land(this,id);
            return;
        }
        super.handleEntityEvent(id);
    }
    private void execute(ServerLevel l,Move m,int t) {
        if(m==Move.ROAR && t==m.hit-20)playSound(ModSounds.BLACK_INHALE.get(),4,1);
        // Queue the vocal one tick ahead for delivery and mixing. Impact and damage stay on the strike.
        if(m==Move.ROAR && t==m.hit-1)playSound(ModSounds.BLACK_ATTACK_ROAR.get(),6,1);
        if((m==Move.BITE || m==Move.DOUBLE_BITE) && m.meleeConnects(t+4))
            playSound(ModSounds.BLACK_CLAW.get(),4,1.22f);
        if(m.airborne() && t%24==15 && t<m.duration-15)playSound(SoundEvents.ENDER_DRAGON_FLAP,4,.68f);
        if(m.claw())rake(l,m,t);
        else if(m==Move.TAIL)tail(l,t);
        else if(m==Move.ECLIPSE)eclipse(l,t);
        else if(m==Move.CROSS)fly(l,t);
        else if(m==Move.ROAR){
            if(t==m.hit){
                playSound(ModSounds.BLACK_IMPACT.get(),2,1.14f);
                BlackDragonFire.impact(l,this,m,position(),getYRot());
                for(Player p:l.players()){
                    Vec3 v=p.position().subtract(position());
                    if(valid(p)&&v.lengthSqr()<=28*28&&hasLineOfSight(p)
                            &&p.hurt(damageSources().mobAttack(this),m.damage))p.knockback(1.6,-v.x,-v.z);
                }
            }
        } else if(m==Move.VOLLEY||m==Move.HOVER_FIRE){
            if(m==Move.HOVER_FIRE){
                float a=flight(m,t);
                double breath=BlackDragonFlight.fire(m,t);
                double height=a*(14+1.18*Math.sin((t-7)*.26)-2.4*breath);
                Vec3 side=forward(heading+90);
                setPos(base.add(forward(heading).scale((-7+4*breath)*a))
                        .add(side.scale(5*a*Math.sin((t-10)*.061))).add(0,height,0));
                face(locked.subtract(position()),3.8f);
            }
            Vec3 side=forward(getYRot()+90);
            int shot=Mth.clamp(Math.round((t-m.hit)/19f),0,2);
            boolean release=t==m.hit+19*shot;
            if(release)playSound(SoundEvents.ENDER_DRAGON_SHOOT,5,.68f);
            if(t>=m.hit-12 && t<=m.hit+45)
                breathe(l,m,t,locked.add(side.scale((shot-1)*6.84)),side,release);
        } else if(m.swoop())swoop(l,m,t);
        else if(m==Move.RUSH)rush(l,t);
        else if(m==Move.BREATH) {
            if(t==m.hit-4)playSound(SoundEvents.ENDER_DRAGON_SHOOT,5,.55f);
            Vec3 side=forward(getYRot()+90);
            if(t>=m.hit-12 && t<=93) {
                double swing=Mth.clamp((t-60)/22.0,-1,1);
                Vec3 target=locked.add(side.scale(swing*15));
                breathe(l,m,t,target,side,t>=m.hit && t<=82);
            }
        } else if(m.meleeConnects(t)) {
            if(m==Move.BITE || m==Move.DOUBLE_BITE)playSound(SoundEvents.IRON_GOLEM_ATTACK,4,.62f);
            else playSound(SoundEvents.GENERIC_EXPLODE,4,.63f);
            float arc=getYRot()+biteYaw(m,t);
            BlackDragonFire.impact(l,this,m,position(),arc);
            for(Player p:l.players()) {
                if(!valid(p))continue;
                Vec3 v=p.position().subtract(position());
                boolean hit=meleeArea(m,v,arc) && hasLineOfSight(p);
                if(hit && p.hurt(damageSources().mobAttack(this),m.damage))p.knockback(1.2,-v.x,-v.z);
            }
        }
        if(t>=m.duration && move()==m){
            // Transient event, never replayed on tracking or loading a save.
            byte event=BlackDragonFlight.contact(m,t);
            if(event!=0)l.broadcastEntityEvent(this,event);
            begin(Move.REST);
        }
    }
    private static Vec3 passArc(Vec3 a,Vec3 b,double horizontal,double vertical){
        return new Vec3(Mth.lerp(horizontal,a.x,b.x),Mth.lerp(vertical,a.y,b.y),Mth.lerp(horizontal,a.z,b.z));
    }
    // Lock the pass before takeoff. Climb, bank into the dive, strike once,
    // then swing wide on the return so the dragon never backs up through the target.
    private void swoop(ServerLevel l,Move m,int age){
        int t=(int)m.passTime(age);
        if(age>=30 && age<54 && age%4==2){
            for(int n=0;n<16;n++){
                Vec3 mark=locked.add(forward(n*22.5f).scale(m==Move.SKY_TAIL?20:16));
                l.sendParticles(TELL,mark.x,mark.y+.3,mark.z,1,0,0,0,0);
            }
        }
        Vec3 dir=forward(heading),side=forward(heading+90);
        // Lock the target on takeoff. Hold position through the warning,
        // banking to the attacking side before dropping onto the same mark.
        double lead=m==Move.SKY_BITE?13:m==Move.TALONS?15:0;
        double height=m==Move.TALONS?.25:m==Move.SKY_TAIL?4.7:m==Move.SWOOP?3.5:1;
        double lateral=switch(m){
            case SKY_TAIL -> 8;
            case SKY_BITE -> -4;
            case TALONS -> 2;
            default -> 0;
        };
        Vec3 high=base.add(0,m==Move.SKY_BITE?26:23,0).subtract(dir.scale(6)).add(side.scale(lateral));
        Vec3 hit=locked.subtract(dir.scale(lead)).add(0,height,0);
        Vec3 far=locked.add(dir.scale(22)).add(0,20,0);
        Vec3 next;
        if(t<30)next=base.lerp(high,ease(t,6,30));
        else if(t==30){
            double u=ramp(age,30,54);
            next=high.add(0,1.16*Math.pow(Math.sin(Math.PI*u),2),0);
        }else if(t<55){
            double u=ramp(t,30,55);
            next=passArc(high,hit,u*u*(1.65-.65*u),ease(u*u,0,1));
        }else if(t<77){
            double u=ramp(t,55,77);
            next=passArc(hit,far,1-Math.pow(1-u,1.5),ease(u,0,1));
        }else{
            // Continue forward through the turn, then flare in the original
            // direction. The same curve drives heading, so the dragon cannot
            // reverse in place while the body is still travelling sideways.
            double u=ramp(t,77,119);
            double v=u+u*u*(1-u);
            double a=2*Math.PI*v;
            next=far.lerp(base,ease(v,0,1)).add(dir.scale(8*Math.sin(a))).add(side.scale(12*(1-Math.cos(a))));
            double tangent=16*Math.PI*Math.cos(a)-6*v*(1-v)*far.subtract(base).dot(dir);
            double across=24*Math.PI*Math.sin(a)-6*v*(1-v)*far.subtract(base).dot(side);
            float yaw=(float)Math.toDegrees(Math.atan2(across,tangent));
            if(v>.5 && yaw<0)yaw+=360;
            setYRot(heading+yaw);
        }
        if(!l.hasChunkAt(BlockPos.containing(next))){
            setPos(base);setYRot(heading);begin(Move.REST);return;
        }
        if(age>=m.duration){setPos(base);setYRot(heading);return;}
        if(m==Move.SKY_TAIL && t>=38 && t<=76)setYRot(heading+360*(float)ease(t,38,76));
        setPos(next);
        if(t==48)playSound(ModSounds.BLACK_CLAW.get(),5,.76f);
        if(age>=m.hit && age<=m.hit+7){
            strike(m,next.add(dir.scale(lead)),m==Move.SKY_TAIL?20:16);
        }
    }
    private void strike(Move m,Vec3 center,double radius){
        if(((int)age(0)-m.hit)%3==0)
            BlackDragonFire.impact((ServerLevel)level(),this,m,center,getYRot());
        for(Player p:((ServerLevel)level()).players()){
            if(!valid(p)||!BlackDragonSweep.band(center,center,p.getBoundingBox(),radius,6,8)
                    ||!hasLineOfSight(p)||!struck.add(p.getUUID()))continue;
            Vec3 away=p.position().subtract(position());
            if(p.hurt(damageSources().mobAttack(this),m.damage))p.knockback(1.3,-away.x,-away.z);
        }
    }
    public Vec3 beamEnd(){
        Vector3f v=entityData.get(BEAM_END);
        return new Vec3(v.x,v.y,v.z);
    }
    public static float headLift(float t){
        return (float)(.72*ease(t,0,36)*(1-ease(t,180,200)));
    }
    static Vec3 pursuit(Vec3 current,Vec3 target){
        Vec3 d=target.subtract(current);
        return d.lengthSqr()<=.0144?target:current.add(d.normalize().scale(.12));
    }
    private void eclipse(ServerLevel l,int t){
        if(t>=260)return;
        Player p=beamTarget==null?null:l.getPlayerByUUID(beamTarget);
        if(p==null || !valid(p) || p.distanceToSqr(this)>144*144){
            begin(Move.REST);return;
        }
        Vec3 desired=p.getBoundingBox().getCenter();
        if(t<180){
            locked=desired;
            face(desired.subtract(position()),2.25f);
            if(t%20==0)playSound(ModSounds.BLACK_DRAW.get(),5+t*.012f,1);
            return;
        }
        // Freeze the warned line for one second before launch and half a second after.
        if(t==180)playSound(ModSounds.BLACK_STING.get(),6,1);
        if(t>=210)locked=pursuit(locked,desired);
        if(t==200)playSound(ModSounds.BLACK_BEAM.get(),7,1);
        entityData.set(AIM,locked.subtract(position()).toVector3f());
        Vec3 start=position().add(casting(Math.max(t,200),getYRot()).lips);
        Vec3 dir=locked.subtract(start).normalize();
        Vec3 end=BlackDragonFire.beamStop(l,this,start,dir,t>=200 && t%4==0);
        entityData.set(BEAM_END,end.subtract(position()).toVector3f());
        if(t<200)return;
        for(Player victim:l.players()){
            if(!valid(victim))continue;
            AABB box=victim.getBoundingBox().inflate(.63);
            if((box.contains(start)||box.clip(start,end).isPresent()) && canScorch(victim)){
                victim.hurt(damageSources().mobAttack(this),Move.ECLIPSE.damage);
            }
        }
    }
    private void fly(ServerLevel l,int t) {
        int pass=BlackDragonFlight.pass(t);
        double phase=BlackDragonFlight.cycle(t);
        Vec3 d=BlackDragonFlight.line(heading,pass);
        Vec3 next=BlackDragonFlight.position(base,locked,heading,t);
        if(!l.hasChunkAt(BlockPos.containing(next))){
            setPos(base);setYRot(heading);begin(Move.REST);return;
        }
        if(t>=Move.CROSS.duration){setPos(base);setYRot(heading);return;}
        if(t>=BlackDragonFlight.FIRST-1 && t<=BlackDragonFlight.LAST){
            float wanted=BlackDragonFlight.heading(heading,t);
            setYRot(getYRot()+Mth.wrapDegrees(wanted-getYRot()));
            setYHeadRot(getYRot());setYBodyRot(getYRot());
        }else{
            Vec3 velocity=BlackDragonFlight.position(base,locked,heading,t+.5)
                    .subtract(BlackDragonFlight.position(base,locked,heading,t-.5));
            if(t>BlackDragonFlight.DURATION-9)face(forward(heading),12);
            else if(t>=BlackDragonFlight.FIRST-9 && t<BlackDragonFlight.FIRST)face(d,13);
            else if(velocity.horizontalDistanceSqr()>.001)face(velocity,13);
        }
        setPos(next);
        if(phase>=-24 && phase<0 && (phase+24)%5==0){
            for(int n=-27;n<=27;n+=3){
                Vec3 mark=locked.add(d.scale(n));
                BlockPos pos=BlockPos.containing(mark);
                if(l.hasChunkAt(pos)){
                    int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING,pos.getX(),pos.getZ());
                    l.sendParticles(TELL,mark.x,y+.45,mark.z,2,.15,.12,.15,0);
                }
            }
        }
        if(phase==0)playSound(SoundEvents.ENDER_DRAGON_SHOOT,5,.7f);
        if(phase>=-12 && phase<=BlackDragonFlight.RUN+8){
            // Extend the target along the lane through opening and closing.
            // The jaw never has to look backwards to chase a fixed endpoint.
            Vec3 mark=BlackDragonFlight.mark(locked,heading,t);
            breathe(l,Move.CROSS,t,mark,new Vec3(d.z,0,-d.x),phase>=0 && phase<=BlackDragonFlight.RUN);
        }
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Roars",roars);
        tag.putInt("EclipseCooldown",ultimateCooldown);
        if(move().airborne())tag.putLong("ReturnTo",BlockPos.containing(base).asLong());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        roars=tag.getInt("Roars");
        if(tag.contains("EclipseCooldown"))ultimateCooldown=Mth.clamp(tag.getInt("EclipseCooldown"),0,1200);
        if(tag.contains("ReturnTo"))setPos(Vec3.atBottomCenterOf(BlockPos.of(tag.getLong("ReturnTo"))));
    }
    static final class HitPart extends PartEntity<LegendaryBlackDragon> {
        HitPart(LegendaryBlackDragon p){super(p);}
        void at(Vec3 at,double width,double height){
            setPos(at);setBoundingBox(new AABB(at,at).inflate(width,height,width));
        }
        @Override public boolean isPickable(){return getParent().isAlive();}
        @Override public boolean hurt(DamageSource s,float damage){return getParent().hurt(s,damage);}
        @Override public boolean is(Entity e){return e==this||e==getParent();}
        @Override public boolean shouldBeSaved(){return false;}
        @Override protected void defineSynchedData(){}
        @Override protected void addAdditionalSaveData(CompoundTag t){}
        @Override protected void readAdditionalSaveData(CompoundTag t){}
    }
}
