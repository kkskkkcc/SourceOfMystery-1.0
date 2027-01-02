package com.sourceofmystery.entity;

import com.sourceofmystery.cinematic.BlackDragonTimeline;
import com.sourceofmystery.cinematic.BlackDragonFlight;
import com.sourceofmystery.cinematic.BlackDragonSweep;
import com.sourceofmystery.cinematic.BlackDragonRake;
import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import net.minecraft.world.phys.AABB;
import com.sourceofmystery.cinematic.BlackDragonStance;
import com.sourceofmystery.network.BlackDragonPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("sourceofmystery")
@PrefixGameTestTemplate(false)
public class BlackDragonGameTests {
    @GameTest(template="outsider_test",timeoutTicks=80)
    public static void dragonSoulDrops(GameTestHelper h){
        var dragon=ModEntities.BLACK_DRAGON.get().create(h.getLevel());
        var drops=new java.util.ArrayList<net.minecraft.world.entity.item.ItemEntity>();
        dragon.getRandom().setSeed(20261228L);
        var old=dragon.captureDrops(drops);
        int singles=0;
        try{
            for(int i=0;i<64;i++){
                drops.clear();
                dragon.dropCustomDeathLoot(dragon.damageSources().generic(),i%4,true);
                int souls=0,apples=0,eggs=0;
                for(var drop:drops){
                    var stack=drop.getItem();
                    if(stack.is(com.sourceofmystery.item.ModItems.DRAGON_SOUL.get()))souls+=stack.getCount();
                    if(stack.is(net.minecraft.world.item.Items.GOLDEN_APPLE))apples+=stack.getCount();
                    if(stack.is(net.minecraft.world.item.Items.DRAGON_EGG))eggs+=stack.getCount();
                }
                h.assertTrue(souls==1 || souls==2,"dragon soul count "+souls);
                h.assertTrue(apples==10 && eggs==1,"other dragon drops changed");
                if(souls==1)singles++;
            }
        }finally{dragon.captureDrops(old);}
        h.assertTrue(singles>0 && singles<64,"expected both soul counts");
        System.out.println("DRAGON_DROPS singles="+singles+" doubles="+(64-singles));
        h.succeed();
    }

    @GameTest(template="outsider_test",timeoutTicks=80)
    public static void eclipseWarningAndCover(GameTestHelper h){
        var level=h.getLevel();
        var dragon=ModEntities.BLACK_DRAGON.get().create(level);
        var ultimate=LegendaryBlackDragon.Move.ECLIPSE;
        h.assertTrue(ultimate.hit==200 && ultimate.duration==300,"ten second windup plus beam and recovery");
        h.assertTrue(LegendaryBlackDragon.lean(ultimate,110)<-.9 && LegendaryBlackDragon.lean(ultimate,200)>.4,"raise then release");
        h.assertTrue(LegendaryBlackDragon.Move.ROAR.damage>0 && LegendaryBlackDragon.Move.CLAW.damage>0,"melee damage");
        var lock=Vec3.ZERO;
        for(int i=1;i<=50;i++){
            Vec3 next=LegendaryBlackDragon.pursuit(lock,new Vec3(.21*i,0,0));
            h.assertTrue(next.distanceTo(lock)<=.120001,"tracking exceeded dodge speed");
            lock=next;
        }
        h.assertTrue(lock.x>5.99 && lock.x<6.01,"laser should follow but lag behind lateral movement");
        var shortStep=lock.add(.05,0,0);
        h.assertTrue(LegendaryBlackDragon.pursuit(lock,shortStep).equals(shortStep),"tracking overshoot");
        BlockPos wall=h.absolutePos(new BlockPos(4,3,4));
        dragon.setPos(Vec3.atCenterOf(wall.above(3)));
        for(int i=1;i<=3;i++)level.setBlockAndUpdate(wall.above(i),Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(wall,Blocks.OBSIDIAN.defaultBlockState());
        Vec3 hit=BlackDragonFire.beamStop(level,dragon,dragon.position(),new Vec3(0,-1,0),false);
        h.assertTrue(Math.abs(hit.y-wall.getY()-1)<.001 && level.getBlockState(wall).is(Blocks.OBSIDIAN),"beam crossed or broke cover");
        var rule=level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING);
        boolean old=rule.get();
        try{
            rule.set(false,level.getServer());
            BlackDragonFire.beamStop(level,dragon,dragon.position(),new Vec3(0,-1,0),true);
            h.assertTrue(level.getBlockState(wall).is(Blocks.OBSIDIAN),"beam ignored mobGriefing");
            rule.set(true,level.getServer());
            level.setBlockAndUpdate(wall.below(),Blocks.END_STONE.defaultBlockState());
            BlackDragonFire.beamStop(level,dragon,dragon.position(),new Vec3(0,-1,0),true);
            h.assertTrue(level.isEmptyBlock(wall)&&level.getBlockState(wall.below()).is(Blocks.END_STONE),"beam must break first surface only");
            BlackDragonFire.beamStop(level,dragon,dragon.position(),new Vec3(0,-1,0),true);
            h.assertTrue(level.getBlockState(wall.below()).is(Blocks.END_STONE),"repeated beam drilled through surface");
            // Test a known surface of each strike without relying on any player in the test world.
            for(var m:new LegendaryBlackDragon.Move[]{LegendaryBlackDragon.Move.ROAR,LegendaryBlackDragon.Move.SLAM,
                    LegendaryBlackDragon.Move.BITE,LegendaryBlackDragon.Move.DOUBLE_BITE,LegendaryBlackDragon.Move.SWOOP,
                    LegendaryBlackDragon.Move.TALONS,LegendaryBlackDragon.Move.SKY_BITE,LegendaryBlackDragon.Move.SKY_TAIL}){
                dragon.ruin.clear();
                double distance=switch(m){case ROAR -> 3;case SLAM -> 4;case BITE,DOUBLE_BITE -> 13;default -> 0;};
                float angle=switch(m){case SLAM -> -49.5f;case BITE,DOUBLE_BITE -> -12.5f;default -> 0;};
                var spot=Vec3.atCenterOf(wall).subtract(LegendaryBlackDragon.forward(angle).scale(distance));
                level.setBlockAndUpdate(wall,Blocks.OBSIDIAN.defaultBlockState());
                BlackDragonFire.impact(level,dragon,m,spot,0);
                h.assertTrue(level.isEmptyBlock(wall),"no impact from "+m);
                BlackDragonFire.impact(level,dragon,m,spot,0);
                h.assertTrue(level.getBlockState(wall.below()).is(Blocks.END_STONE),"overlapping impact "+m);
            }
            var claw=LegendaryBlackDragon.Move.CLAW;
            for(int t=12;t<=42;t++)h.assertTrue(claw.windup(t)==1 && claw.weight(t)==0 && !claw.meleeConnects(t),"claw must hold");
            h.assertTrue(claw.meleeConnects(46)&&claw.windup(46)==0&&claw.weight(46)==1,"claw timing");
            for(var m:LegendaryBlackDragon.Move.values()){
                if(m==LegendaryBlackDragon.Move.REST||m==ultimate)continue;
                if(m.swoop())h.assertTrue(m.passTime(30)==m.passTime(54)&&m.passTime(m.hit)==55,"dive hold");
                if(m.hit>=38)h.assertTrue(m.windup(16)==1 && m.windup(m.hit)==0 && m.weight(m.hit)==1,"telegraph "+m);
            }
            var origin=Vec3.atCenterOf(wall);
            for(var b:new net.minecraft.world.level.block.Block[]{Blocks.BEDROCK,Blocks.END_GATEWAY,Blocks.END_PORTAL,Blocks.OBSIDIAN}){
                dragon.ruin.clear();
                level.setBlockAndUpdate(wall,b.defaultBlockState());
                BlackDragonFire.scratch(level,dragon,origin,0,false);
                h.assertTrue(b==Blocks.OBSIDIAN?level.isEmptyBlock(wall):level.getBlockState(wall).is(b),"claw protection "+b);
            }
            dragon.ruin.clear();
            var sweep=BlackDragonSweep.chain(Vec3.atCenterOf(wall),0,46);
            int active=4+46%14;
            Vec3 shift=Vec3.atCenterOf(wall).subtract(sweep[active]);
            for(int i=0;i<sweep.length;i++)sweep[i]=sweep[i].add(shift);
            level.setBlockAndUpdate(wall,Blocks.OBSIDIAN.defaultBlockState());
            BlackDragonFire.tail(level,dragon,sweep,46);
            for(int i=0;dragon.ruin.pending() && i<50 && !level.isEmptyBlock(wall);i++)
                dragon.ruin.drain(level,dragon);
            h.assertTrue(level.isEmptyBlock(wall),"tail must break a block on the swing path");
        }finally{rule.set(old,level.getServer());}
        level.setBlockAndUpdate(wall,Blocks.AIR.defaultBlockState());
        h.succeed();
    }

    @GameTest(template="outsider_test",timeoutTicks=100)
    public static void oneLayer(GameTestHelper h){
        var level=h.getLevel();
        var dragon=ModEntities.BLACK_DRAGON.get().create(level);
        var floor=h.absolutePos(new BlockPos(4,0,4)).atY(level.getMaxBuildHeight()-25);
        var rule=level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING);
        boolean old=rule.get();
        try{
            rule.set(true,level.getServer());
            dragon.setPos(Vec3.atCenterOf(floor.above(4)));
            for(var move:Move.values()){
                if(move==Move.REST)continue;
                dragon.ruin.clear();
                for(int i=0;i<5;i++)level.setBlock(floor.below(i),Blocks.OBSIDIAN.defaultBlockState(),2);
                var point=Vec3.atCenterOf(floor);
                boolean flame=move==Move.BREATH || move==Move.CROSS || move==Move.HOVER_FIRE || move==Move.VOLLEY;
                for(int n=0;n<3;n++){
                    if(move==Move.ECLIPSE)BlackDragonFire.beamStop(level,dragon,dragon.position(),new Vec3(0,-1,0),true);
                    else if(move.claw())BlackDragonFire.scratch(level,dragon,point,0,n==1);
                    else if(flame || move==Move.TAIL || move==Move.RUSH)dragon.ruin.mark(point,move);
                    else{
                        double dist=switch(move){case ROAR -> 3;case SLAM -> 4;case BITE,DOUBLE_BITE -> 13;default -> 0;};
                        float yaw=switch(move){case SLAM -> -49.5f;case BITE,DOUBLE_BITE -> -12.5f;default -> 0;};
                        BlackDragonFire.impact(level,dragon,move,point.subtract(LegendaryBlackDragon.forward(yaw).scale(dist)),0);
                    }
                    while(dragon.ruin.pending())dragon.ruin.drain(level,dragon);
                }
                if(flame){
                    h.assertTrue(!dragon.ruin.flame(level,dragon,floor.below(2),false,true),"ray after burst "+move);
                    dragon.ruin.clear();
                    for(int j=0;j<5;j++)level.setBlock(floor.below(j),Blocks.OBSIDIAN.defaultBlockState(),2);
                    h.assertTrue(dragon.ruin.flame(level,dragon,floor,false,true),"initial jet "+move);
                    dragon.ruin.mark(point,move);
                    while(dragon.ruin.pending())dragon.ruin.drain(level,dragon);
                    h.assertTrue(!dragon.ruin.flame(level,dragon,floor.below(2),false,true),"continued jet "+move);
                    dragon.ruin.mark(point.add(0,-2,0),move);
                    while(dragon.ruin.pending())dragon.ruin.drain(level,dragon);
                }
                h.assertTrue(level.isEmptyBlock(floor),"no surface hit "+move);
                for(int i=1;i<5;i++)h.assertTrue(level.isEmptyBlock(floor.below(i))==(flame && i<2),"wrong depth "+move+" layer "+i);
            }
        }finally{
            rule.set(old,level.getServer());
            for(int i=0;i<5;i++)level.setBlock(floor.below(i),Blocks.AIR.defaultBlockState(),2);
        }
        h.succeed();
    }

    @GameTest(template="outsider_test",timeoutTicks=80)
    public static void broadAttacks(GameTestHelper h){
        var level=h.getLevel();
        var dragon=ModEntities.BLACK_DRAGON.get().create(level);
        Vec3 zero=Vec3.ZERO,forward=new Vec3(0,0,1);
        var atEdge=new AABB(16,0,-.3,16.6,1.8,.3);
        var outside=atEdge.move(.05,0,0);
        h.assertTrue(BlackDragonSweep.band(zero,zero,atEdge,16,4,6)
                && !BlackDragonSweep.band(zero,zero,outside,16,4,6)
                && !BlackDragonSweep.band(zero,zero,atEdge.move(0,8,0),16,4,6),"ground wave boundary");
        Vec3[] path=new Vec3[BlackDragonSweep.COUNT+1];
        for(int i=0;i<path.length;i++)path[i]=new Vec3(0,2,(i-8)*5);
        h.assertTrue(BlackDragonSweep.touches(path,atEdge) && !BlackDragonSweep.touches(path,outside),"tail width");
        h.assertTrue(Math.abs(LegendaryBlackDragon.rushDistance(21)-56)<.001
                && LegendaryBlackDragon.rushHit(new Vec3(0,0,51),new Vec3(0,0,56),forward,atEdge.move(0,0,64))
                && !LegendaryBlackDragon.rushHit(new Vec3(0,0,51),new Vec3(0,0,56),forward,outside.move(0,0,64)),
                "rush length and edge");
        var rule=level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING);
        boolean old=rule.get();
        BlockPos center=h.absolutePos(new BlockPos(4,0,4)).atY(level.getMaxBuildHeight()-30);
        Vec3 origin=Vec3.atCenterOf(center);
        dragon.setPos(origin);
        try{
            rule.set(true,level.getServer());
            for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++)for(int y=0;y<4;y++)
                level.setBlock(center.offset(x,-y,z),Blocks.OBSIDIAN.defaultBlockState(),2);
            level.setBlock(center.east(16),Blocks.OBSIDIAN.defaultBlockState(),2);
            level.setBlock(center.east(17),Blocks.OBSIDIAN.defaultBlockState(),2);
            level.setBlock(center.west(),Blocks.BEDROCK.defaultBlockState(),2);
            level.setBlock(center.north(),Blocks.END_GATEWAY.defaultBlockState(),2);
            level.setBlock(center.south(),Blocks.END_PORTAL.defaultBlockState(),2);
            h.assertTrue(level.isEmptyBlock(center.above()) && level.isEmptyBlock(center.above(2))
                    && level.getBlockState(center.east(16)).is(Blocks.OBSIDIAN)
                    && level.getBlockState(center.east(17)).is(Blocks.OBSIDIAN),"test platform obstructed");
            dragon.ruin.mark(origin,Move.BREATH);
            int total=0;
            for(int i=0;dragon.ruin.pending() && i<20;i++){
                int count=dragon.ruin.drain(level,dragon);
                h.assertTrue(count<=BlackDragonRuin.LIMIT,"destruction tick budget");
                total+=count;
            }
            System.out.println("WIDE_TEST blocks="+total+" at="+center+" core="+level.getBlockState(center.below(3))
                    +" edge="+level.getBlockState(center.east(16))+" beyond="+level.getBlockState(center.east(17)));
            h.assertTrue(total>=150 && level.isEmptyBlock(center.below()) && level.getBlockState(center.below(2)).is(Blocks.OBSIDIAN),"crater depth "+total);
            h.assertTrue(level.isEmptyBlock(center.east(16)),"16 block edge intact");
            h.assertTrue(!level.isEmptyBlock(center.east(17)),"17 block marker destroyed");
            h.assertTrue(level.getBlockState(center.west()).is(Blocks.BEDROCK)
                    && level.getBlockState(center.north()).is(Blocks.END_GATEWAY)
                    && level.getBlockState(center.south()).is(Blocks.END_PORTAL)
                    && !level.isEmptyBlock(center.west().below()),"protected block or underlying layer damaged");
            dragon.ruin.clear();
            dragon.ruin.mark(Vec3.atCenterOf(center.east(17)),Move.RUSH);
            rule.set(false,level.getServer());
            h.assertTrue(dragon.ruin.drain(level,dragon)==0 && !dragon.ruin.pending()
                    && !level.isEmptyBlock(center.east(17)),"pending damage ignored mobGriefing");
        }finally{
            rule.set(old,level.getServer());
            for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++)for(int y=0;y<4;y++)
                level.setBlock(center.offset(x,-y,z),Blocks.AIR.defaultBlockState(),2);
            level.setBlock(center.east(16),Blocks.AIR.defaultBlockState(),2);
            level.setBlock(center.east(17),Blocks.AIR.defaultBlockState(),2);
        }
        h.succeed();
    }

    @GameTest(template="outsider_test",timeoutTicks=80)
    public static void flightLandings(GameTestHelper h){
        int total=0;
        for(var m:Move.values()){
            int count=0;
            for(int t=0;t<=m.duration+1;t++){
                byte id=BlackDragonFlight.contact(m,t);
                if(id==0)continue;
                count++;
                h.assertTrue(BlackDragonFlight.strength(id)>0 && LegendaryBlackDragon.flight(m,t)==0
                        && LegendaryBlackDragon.flight(m,t-1)>0,"landing timing "+m);
            }
            h.assertTrue(count==(m.airborne()?1:0),"landing count "+m);
            total+=count;
        }
        h.assertTrue(total==6,"all six airborne attacks");
        h.assertTrue(BlackDragonFlight.tremor(0,20)>BlackDragonFlight.tremor(0,72)
                && BlackDragonFlight.tremor(0,128)==0 && BlackDragonFlight.tremor(21,1)==0
                && BlackDragonFlight.tremor(18,20)>0 && BlackDragonFlight.tremor(-1,20)==0,"quake falloff");
        h.succeed();
    }

    @GameTest(template="outsider_test",timeoutTicks=80)
    public static void attackWindows(GameTestHelper h){
        var turn=new com.sourceofmystery.cinematic.BlackDragonTurn();
        turn.record(179);
        turn.record(-177);
        h.assertTrue(turn.steer(1)>0 && turn.steer(1)<.5f && turn.tail(17,1)==0,"turn wrap or tip response");
        for(int i=1;i<=20;i++)turn.record(-177+4*i);
        h.assertTrue(turn.tail(17,1)>.04f && turn.hips(1)>.1f,"turn did not reach hips and tail");
        for(int i=1;i<=5;i++)turn.record(-97-4*i);
        h.assertTrue(turn.steer(1)<0 && turn.tail(17,1)>0,"tail reversed with head");
        for(int i=0;i<32;i++)turn.record(-117);
        h.assertTrue(turn.steer(1)==0 && turn.hips(1)==0 && turn.tail(17,1)==0,"residual turn");
        var flightTurn=new com.sourceofmystery.cinematic.BlackDragonTurn();
        flightTurn.record(179,Vec3.ZERO,true);
        for(int i=1;i<=34;i++){
            flightTurn.record((179+8*i+180)%360-180,new Vec3(i*2.7,i*.5,0),true);
            for(int j=1;j<17;j++){
                h.assertTrue(Math.abs(flightTurn.trailing(j,1)-flightTurn.trailing(j-1,1))<.19f,
                        "air tail curvature "+j);
            }
        }
        // Test the actual projected links, not just the overall turn of the
        // skeleton. A straight waist with one hinge at the hip used to pass.
        var orbit=new com.sourceofmystery.cinematic.BlackDragonTurn();
        for(int tick=72;tick<=127;tick++){
            orbit.record(BlackDragonFlight.heading(0,tick),
                    BlackDragonFlight.position(Vec3.ZERO,Vec3.ZERO,0,tick),true);
        }
        var orbitCast=new com.sourceofmystery.cinematic.BlackDragonCast(Move.CROSS,127,
                BlackDragonFlight.heading(0,127),Vec3.ZERO,orbit,1);
        var basis=new org.joml.Matrix4f().rotateY((float)Math.toRadians(-LegendaryBlackDragon.pitch(Move.CROSS,127)))
                .rotateX((float)Math.toRadians(BlackDragonFlight.banking(Move.CROSS,127)));
        var frame=new org.joml.Matrix4f();
        float[] x={-1.94f,-.205198f,.482244f,1.237121f,2.314182f};
        float[] z={4.94f,5.228009f,6.395661f,7.728373f,9.043965f};
        String[] links={"pelvis","spine.01","spine.02","chest"};
        double prior=0;
        for(int i=0;i<links.length;i++){
            orbitCast.apply(links[i],frame);
            var segment=frame.transformDirection(new org.joml.Vector3f(x[i+1]-x[i],0,z[i+1]-z[i]));
            basis.transformDirection(segment);
            double bearing=Math.toDegrees(Math.atan2(segment.y,segment.x));
            if(i>0)h.assertTrue(bearing-prior>12 && bearing-prior<39,"airborne waist "+links[i]);
            prior=bearing;
        }
        float tip=flightTurn.trailing(16,1);
        h.assertTrue(tip>1.4f && tip<2.57f && flightTurn.slope(10,1)>.05f,"air tail under load");
        flightTurn.record(83,new Vec3(94.5,17,0),true);
        h.assertTrue(Math.abs(flightTurn.trailing(16,0)-tip)<.0001f,"subtick continuity");
        for(int i=1;i<=7;i++)flightTurn.record(83-i*8,new Vec3(94.5+i*2.7,17,0),true);
        h.assertTrue(flightTurn.trailing(0,1)<0 && flightTurn.trailing(16,1)>0,"tip inertia on reversal");
        flightTurn.record(27,Vec3.ZERO,true);
        h.assertTrue(flightTurn.trailing(16,1)==0 && flightTurn.slope(16,1)==0,"teleport reset");
        for(int bite:new int[]{42,74}){
            h.assertTrue(com.sourceofmystery.cinematic.BlackDragonCombatMotion.gape(Move.DOUBLE_BITE,bite-3)>.5f
                    && com.sourceofmystery.cinematic.BlackDragonCombatMotion.gape(Move.DOUBLE_BITE,bite)<.05f,"bite closure");
        }
        h.assertTrue(BlackDragonStance.combat(Move.TALONS,79).weight()==1
                && LegendaryBlackDragon.pitch(Move.SKY_BITE,79)<-35,"pass contact");
        h.assertTrue(Move.REND.meleeConnects(46) && Move.REND.meleeConnects(82)
                && !Move.REND.meleeConnects(70) && !Move.CLAW.meleeConnects(82),"backhand timing");
        var apex=BlackDragonRake.at(Move.REND,28);
        var brace=BlackDragonRake.at(Move.REND,65);
        var back=BlackDragonRake.at(Move.REND,86);
        h.assertTrue(apex.wristZ()>5 && apex.drive()<0 && apex.twist()>0
                && brace.wristY()>=1 && brace.wristY()<1.5f && brace.wristX()>7.35 && brace.twist()<0 && back.wristY()>4 && back.twist()>0,"weight transfer");
        for(Move m:new Move[]{Move.CLAW,Move.REND}){
            var end=BlackDragonRake.at(m,m.duration);
            h.assertTrue(end.mix()==0 && end.drive()==0 && end.twist()==0,"residual motion");
        }
        for(int i=0;i<=300;i++){
            var cast=new com.sourceofmystery.cinematic.BlackDragonCast(Move.ECLIPSE,i,0,new Vec3(2,3,42));
            h.assertTrue(cast.opening>0 && cast.opening<.91f && cast.lips.distanceTo(cast.top.lerp(cast.bottom,.51))<.001,
                    "mouth hinge and beam origin");
        }
        var base=new Vec3(0,76,0);
        var goal=base.add(0,0,35);
        var previous=base;
        for(int i=0;i<=Move.CROSS.duration*4;i++){
            var at=com.sourceofmystery.cinematic.BlackDragonFlight.position(base,goal,0,i*.25);
            h.assertTrue(at.distanceTo(previous)<1.4,"flight discontinuity "+i);
            previous=at;
        }
        h.assertTrue(previous.distanceTo(base)<.01,"flight return");
        for(int lane=0;lane<3;lane++){
            int start=BlackDragonFlight.FIRST+lane*BlackDragonFlight.PERIOD;
            var forward=BlackDragonFlight.line(0,lane);
            for(int i=0;i<=BlackDragonFlight.RUN;i++){
                int t=start+i;
                Vec3 pos=BlackDragonFlight.position(base,goal,0,t);
                Vec3 target=BlackDragonFlight.mark(goal,0,t);
                float yaw=BlackDragonFlight.heading(0,t);
                Vec3 aim=target.subtract(pos);
                var mouth=new com.sourceofmystery.cinematic.BlackDragonCast(Move.CROSS,t,yaw,aim).lips;
                h.assertTrue(aim.subtract(mouth).dot(forward)>8 && mouth.y>aim.y,"backwards fire "+t);
                h.assertTrue(BlackDragonFlight.pitch(Move.CROSS,t)==0 && BlackDragonFlight.banking(Move.CROSS,t)==0,"body tilt "+t);
                if(i>0)h.assertTrue(pos.subtract(BlackDragonFlight.position(base,goal,0,t-1))
                        .distanceTo(forward.scale(BlackDragonFlight.SPEED))<.002,"speed change "+t);
            }
            if(lane==2)break;
            int end=start+BlackDragonFlight.RUN;
            for(int t=end;t<start+BlackDragonFlight.PERIOD;t++){
                Vec3 delta=BlackDragonFlight.position(base,goal,0,t+1).subtract(BlackDragonFlight.position(base,goal,0,t));
                h.assertTrue(delta.horizontalDistance()>2.58 && delta.normalize().dot(
                        LegendaryBlackDragon.forward(BlackDragonFlight.heading(0,t+.5)))>.78,"orbit speed or tangent "+t);
            }
        }
        var grounded=BlackDragonStance.combat(Move.BITE,Move.BITE.hit);
        double muzzle=grounded.point(Vec3.ZERO,0,7.82,11.23).y;
        h.assertTrue(muzzle>0 && muzzle<3,"bite should reach the ground");
        h.assertTrue(LegendaryBlackDragon.meleeArea(Move.BITE,new Vec3(0,0,22),0)
                && !LegendaryBlackDragon.meleeArea(Move.BITE,new Vec3(0,0,5),0)
                && !LegendaryBlackDragon.meleeArea(Move.BITE,new Vec3(12,0,20),0)
                && !LegendaryBlackDragon.meleeArea(Move.BITE,new Vec3(0,12,20),0),"bite dodge window");
        var middle=BlackDragonSweep.chain(Vec3.ZERO,0,48);
        Vec3 at=middle[8];
        var target=new AABB(at,at).inflate(.3,1,.3);
        h.assertTrue(!BlackDragonSweep.touches(BlackDragonSweep.chain(Vec3.ZERO,0,39),target)
                && BlackDragonSweep.touches(middle,target)
                && !BlackDragonSweep.touches(BlackDragonSweep.chain(Vec3.ZERO,0,57),target),"tail arc timing");
        for(int t=39;t<=57;t++){
            Vec3[] chain=BlackDragonSweep.chain(Vec3.ZERO,0,t);
            for(int i=1;i<chain.length;i++)h.assertTrue(chain[i].y>0 && Math.abs(chain[i].distanceTo(chain[i-1])
                    -middle[i].distanceTo(middle[i-1]))<.001,"tail length or floor");
        }
        h.succeed();
    }

    @GameTest(template="outsider_test",timeoutTicks=80)
    public static void legendaryDragon(GameTestHelper h){
        var level=h.getLevel();
        var dragon=ModEntities.BLACK_DRAGON.get().create(level);
        h.assertTrue(dragon!=null && dragon.getMaxHealth()==10000 && dragon.getHealth()==10000,"health cap");
        var soul=ModEntities.DRAGON_SOUL_BOSS.get().create(level);
        h.assertTrue(soul!=null && soul.getMaxHealth()==480 && !soul.isInvisible(),"elite spawn");
        var center=h.absolutePos(new BlockPos(5,3,5));
        var top=Vec3.atCenterOf(center.above(3));
        dragon.setPos(top);
        h.assertTrue(dragon.getParts().length==6,"missing multipart hitboxes");
        for(int i=0;i<6;i++)h.assertTrue(dragon.getParts()[i].getId()==dragon.getId()+i+1,"part ID");
        var packet=new BlackDragonPacket(4321,290,top,-70);
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try{
            BlackDragonPacket.encode(packet,buf);
            h.assertTrue(packet.equals(BlackDragonPacket.decode(buf)),"timeline sync");
        }finally{buf.release();}
        h.assertTrue(BlackDragonTimeline.DROP-BlackDragonTimeline.PULLBACK==40
                && BlackDragonTimeline.descent(BlackDragonTimeline.DROP)==0
                && BlackDragonTimeline.descent(BlackDragonTimeline.DARK)==1,"back portrait and fall");
        h.assertTrue(BlackDragonTimeline.EYES-BlackDragonTimeline.DARK==40 &&
                BlackDragonTimeline.QUAKE-BlackDragonTimeline.RETURN==60 &&
                BlackDragonTimeline.LOCK-BlackDragonTimeline.QUAKE==60,"timing");
        h.assertTrue(BlackDragonTimeline.SPIRAL<BlackDragonTimeline.DIVE
                && BlackDragonTimeline.plunge(BlackDragonTimeline.DIVE)==0
                && BlackDragonTimeline.plunge(BlackDragonTimeline.IMPACT)==1
                && BlackDragonTimeline.plunge(BlackDragonTimeline.IMPACT-10)<.60,"accelerating dive");
        h.assertTrue(BlackDragonTimeline.cloud(BlackDragonTimeline.OPEN)==1
                && BlackDragonTimeline.eyes(BlackDragonTimeline.OPEN)==0
                && BlackDragonTimeline.eyes(BlackDragonTimeline.OPEN+8)>.4
                && BlackDragonTimeline.eyes(BlackDragonTimeline.OPEN+8)<.7
                && BlackDragonTimeline.cloud(BlackDragonTimeline.BELLOW)>.30
                && BlackDragonTimeline.cloud(BlackDragonTimeline.BELLOW+17)==0,"dust, eyes and roar");
        h.assertTrue(BlackDragonTimeline.pressure(-1,40,5,true)==0 && BlackDragonTimeline.pressure(0,40,5,true)==0
                && BlackDragonTimeline.pressure(1,40,5,true)>.95 && BlackDragonTimeline.pressure(1,40,21,true)>.7
                && BlackDragonTimeline.pressure(1,40,25,false)>.48
                && BlackDragonTimeline.pressure(1,40,39,false)==0
                && BlackDragonTimeline.pressure(1,40,42,true)==0
                && BlackDragonTimeline.pressure(1,140,5,false)==0,"roar view gating");
        h.assertTrue(BlackDragonTimeline.RELEASE-BlackDragonTimeline.RISE==8
                && BlackDragonTimeline.ascent(BlackDragonTimeline.RISE+3)<.5
                && BlackDragonTimeline.ascent(BlackDragonTimeline.RISE+6)>.75
                && BlackDragonTimeline.ascent(BlackDragonTimeline.SPIRAL)==1,"rapid first-person reveal");
        int align=BlackDragonTimeline.ALIGN, dive=BlackDragonTimeline.DIVE;
        h.assertTrue(dive-align==20 && BlackDragonTimeline.revolution(align)==1
                && BlackDragonTimeline.revolution(dive)==1 && BlackDragonTimeline.verticalPitch(dive)==-90,"one second realignment");
        for(int t=BlackDragonTimeline.RISE;t<=align;t++)
            h.assertTrue(BlackDragonTimeline.verticalPitch(t)==90 && BlackDragonTimeline.streamlined(t)==1,"opened on ascent");
        for(int t=dive;t<=BlackDragonTimeline.IMPACT-3;t++)
            h.assertTrue(BlackDragonTimeline.verticalPitch(t)==-90 && BlackDragonTimeline.streamlined(t)==1,"opened on descent");
        for(int t=BlackDragonTimeline.SPIRAL;t<align;t++)
            h.assertTrue(BlackDragonTimeline.revolution(t+1)>BlackDragonTimeline.revolution(t),"reversed spiral");
        h.assertTrue(BlackDragonTimeline.wake(dive)==0 && BlackDragonTimeline.wake(dive+9)==1
                && BlackDragonTimeline.wake(BlackDragonTimeline.IMPACT)==0,"dive afterimage lifetime");
        for(boolean intro:new boolean[]{true,false}){
            h.assertTrue(BlackDragonTimeline.voice(-6,intro)==0 && BlackDragonTimeline.voice(0,intro)==1
                    && BlackDragonTimeline.voice(intro?BlackDragonTimeline.END-BlackDragonTimeline.BELLOW:39,intro)==0,"roar attack and release");
        }
        for(int t=1;t<=BlackDragonTimeline.END-BlackDragonTimeline.BELLOW;t++)h.assertTrue(BlackDragonTimeline.voice(t,true)<=BlackDragonTimeline.voice(t-1,true),"second cry");
        var idle=BlackDragonStance.combat(LegendaryBlackDragon.Move.REST,0);
        var end=BlackDragonStance.landing(BlackDragonTimeline.END,.28f);
        h.assertTrue(idle.equals(end) && idle.weight()==1,"stand-up on handoff");
        h.assertTrue(idle.point(Vec3.ZERO,0,7.82,11.23).y<15,"resting head too high");
        for(int t=BlackDragonTimeline.IMPACT;t<=BlackDragonTimeline.END;t++)
            h.assertTrue(BlackDragonStance.landing(t,0).weight()==1,"left ground after landing");
        h.assertTrue(BlackDragonTimeline.fold(align)==1 && BlackDragonTimeline.fold(dive+8)==0 && BlackDragonTimeline.flare(BlackDragonTimeline.IMPACT-1)>.9
                && BlackDragonTimeline.settle(BlackDragonTimeline.IMPACT+2)>.9,"fold, flare and compression");
        int hit=BlackDragonTimeline.IMPACT;
        h.assertTrue(BlackDragonTimeline.threat(BlackDragonTimeline.DIVE-5)>.98
                && hit-BlackDragonTimeline.DIVE==12 && BlackDragonTimeline.plunge(hit-1)<.94
                && BlackDragonTimeline.impactKick(-.01)==0 && BlackDragonTimeline.impactKick(0)>.5
                && BlackDragonTimeline.impactKick(14)==0,"hang, fast contact and recoil");
        for(int t=align;t<=hit;t++)
            h.assertTrue(BlackDragonTimeline.revolution(t)==1 && BlackDragonTimeline.spiralRadius(t)==0
                    && (t<align+9 || BlackDragonTimeline.fold(t)==0)
                    && (t>hit-3 || BlackDragonTimeline.streamlined(t)==1),"roll, fold or limb spread during dive");
        h.assertTrue(BlackDragonTimeline.fold(hit)==0
                && BlackDragonTimeline.streamlined(dive+4)==1 && BlackDragonTimeline.streamlined(hit)==0
                && BlackDragonTimeline.plunge(dive+3)>.17 && BlackDragonTimeline.cloud(hit)==1,"open-wing slam");
        double rest=idle.point(Vec3.ZERO,0,7.82,11.23).y;
        for(int tick=hit;tick<=BlackDragonTimeline.OPEN+6;tick++){
            var low=BlackDragonStance.landing(tick,BlackDragonTimeline.landingLook(tick));
            double muzzle=low.point(Vec3.ZERO,0,7.82,11.23).y;
            h.assertTrue(muzzle>1.9 && muzzle<rest*.45 && low.weight()==1,"prone landing");
        }
        h.assertTrue(BlackDragonTimeline.crouch(hit+20)>.8 && BlackDragonTimeline.crouch(hit+31)<.7
                && BlackDragonTimeline.crouch(hit+51)==0 && BlackDragonTimeline.landingLook(BlackDragonTimeline.END)==.28f,"recovery");
        h.assertTrue(BlackDragonTimeline.cloud(hit+4)==1 && BlackDragonTimeline.BELLOW-hit==32
                && BlackDragonTimeline.cloud(BlackDragonTimeline.CLEAR)==0
                && BlackDragonTimeline.voice(42,true)>.8f
                && BlackDragonTimeline.voice(104,true)>.5f
                && BlackDragonTimeline.landingLook(hit+32+94)<.13f
                && BlackDragonTimeline.END-BlackDragonTimeline.BELLOW==115,"sustain the 5.25 s call and settle");
        for(int tick=BlackDragonTimeline.RELEASE;tick<=BlackDragonTimeline.END;tick++)
            h.assertTrue(BlackDragonTimeline.free(tick),"camera re-locked after emergence");
        for(var m:LegendaryBlackDragon.Move.values())if(m.airborne()){
            h.assertTrue(LegendaryBlackDragon.flight(m,0)==0 && LegendaryBlackDragon.flight(m,m.duration)==0,"air transition");
            h.assertTrue(LegendaryBlackDragon.flight(m,m.hit)==1,"wing extension");
        }
        for(var b:new net.minecraft.world.level.block.Block[]{Blocks.BEDROCK,Blocks.NETHER_PORTAL,Blocks.END_PORTAL,Blocks.END_PORTAL_FRAME,Blocks.END_GATEWAY})
            h.assertTrue(BlackDragonFire.protectedBlock(b.defaultBlockState()),"unprotected "+b);
        for(int y=1;y<=3;y++)level.setBlockAndUpdate(center.above(y),Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(center.below(),Blocks.END_STONE.defaultBlockState());
        level.setBlockAndUpdate(center,Blocks.OBSIDIAN.defaultBlockState());
        var grief=level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING);
        boolean previous=grief.get();
        try {
            grief.set(false,level.getServer());
            BlackDragonFire.cast(level,dragon,top,Vec3.atCenterOf(center),Vec3.ZERO);
            h.assertTrue(level.getBlockState(center).is(Blocks.OBSIDIAN),"mobGriefing ignored");
            grief.set(true,level.getServer());
            BlackDragonFire.cast(level,dragon,top,Vec3.atCenterOf(center),Vec3.ZERO);
            h.assertTrue(level.isEmptyBlock(center) && level.getBlockState(center.below()).is(Blocks.END_STONE),"first surface only");
            level.setBlockAndUpdate(center,Blocks.BEDROCK.defaultBlockState());
            BlackDragonFire.cast(level,dragon,top,Vec3.atCenterOf(center),Vec3.ZERO);
            h.assertTrue(level.getBlockState(center).is(Blocks.BEDROCK),"bedrock destroyed");
            level.setBlockAndUpdate(center,Blocks.AIR.defaultBlockState());
        } finally { grief.set(previous,level.getServer()); }
        h.succeed();
    }

    @GameTest(template="outsider_test",timeoutTicks=80)
    public static void entranceUpgradeCurves(GameTestHelper h){
        h.assertTrue(BlackDragonTimeline.veilOut(BlackDragonTimeline.DARK)==0
                && BlackDragonTimeline.veilOut(BlackDragonTimeline.RETURN)==1
                && BlackDragonTimeline.veilOut(BlackDragonTimeline.RETURN+18)==0,"smooth veil fade");
        h.assertTrue(BlackDragonTimeline.cinemaBars(0)==0
                && BlackDragonTimeline.cinemaBars(20)>.09f
                && BlackDragonTimeline.cinemaBars(BlackDragonTimeline.RETURN)>.09f
                && BlackDragonTimeline.cinemaBars(BlackDragonTimeline.RETURN+16)==0
                && BlackDragonTimeline.cinemaBars(BlackDragonTimeline.LOCK)==0
                && BlackDragonTimeline.cinemaBars(BlackDragonTimeline.RISE)>.08f
                && BlackDragonTimeline.cinemaBars(BlackDragonTimeline.RELEASE+26)==0,"cinema bar continuity");
        h.assertTrue(BlackDragonTimeline.omen(BlackDragonTimeline.QUAKE+20)>.9
                && BlackDragonTimeline.omen(BlackDragonTimeline.END)==0
                && BlackDragonTimeline.implode(BlackDragonTimeline.RISE-1)>.9
                && BlackDragonTimeline.eruption(BlackDragonTimeline.RISE+6)>.9
                && BlackDragonTimeline.eruption(BlackDragonTimeline.IMPACT)==0,"breach and eruption windows");
        h.assertTrue(BlackDragonTimeline.spiralRadius(BlackDragonTimeline.RISE)==0
                && BlackDragonTimeline.spiralRadius(BlackDragonTimeline.SPIRAL)>5
                && BlackDragonTimeline.spiralRadius(BlackDragonTimeline.DIVE+6)==0,"aerial spiral tapers before impact");
        h.assertTrue(BlackDragonTimeline.inhaleCharge(BlackDragonTimeline.BELLOW-20)==0
                && BlackDragonTimeline.inhaleCharge(BlackDragonTimeline.BELLOW-3)>.9
                && BlackDragonTimeline.inhaleCharge(BlackDragonTimeline.BELLOW+4)==0,"inhale ember charge");
        h.assertTrue(BlackDragonTimeline.roarBlast(BlackDragonTimeline.BELLOW)==0
                && BlackDragonTimeline.roarBlast(BlackDragonTimeline.BELLOW+2)>.9
                && BlackDragonTimeline.roarBlast(BlackDragonTimeline.BELLOW+24)==0,"roar sonic blast");
        for(int degrees=0;degrees<360;degrees+=15){
            var coast=BlackDragonTimeline.offshore(new net.minecraft.world.phys.Vec3(29.5,63,-16.5),degrees);
            h.assertTrue(Math.abs(coast.horizontalDistance()-116)<.001,"breach must be outside the main island");
        }
        h.assertTrue(BlackDragonTimeline.inbound(BlackDragonTimeline.RELEASE)==0
                && BlackDragonTimeline.inbound(BlackDragonTimeline.DIVE)==1,"cross the rim only aloft");
        h.succeed();
    }
}
