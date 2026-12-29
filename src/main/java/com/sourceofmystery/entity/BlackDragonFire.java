package com.sourceofmystery.entity;

import com.sourceofmystery.guardian.GuardianShields;
import com.sourceofmystery.cinematic.BlackDragonSweep;
import com.sourceofmystery.network.BlackFlamePacket;
import com.sourceofmystery.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult;
import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import static com.sourceofmystery.entity.LegendaryBlackDragon.forward;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.network.PacketDistributor;
import java.util.HashSet;
import java.util.Set;

/** Resolve the jet and the impact wave against the same first surface. */
final class BlackDragonFire {
    private BlackDragonFire() {}
    static boolean protectedBlock(BlockState b) {
        return b.is(Blocks.BEDROCK) || b.is(Blocks.END_PORTAL) || b.is(Blocks.END_PORTAL_FRAME)
                || b.is(Blocks.END_GATEWAY) || b.is(Blocks.NETHER_PORTAL);
    }
    static void cast(ServerLevel l, LegendaryBlackDragon dragon, Vec3 mouth, Vec3 target, Vec3 side) {
        Set<BlockPos> contacts=new HashSet<>();
        Vec3 delta=target.subtract(mouth);
        int steps=Math.min(384,(int)Math.ceil(delta.length()*3)+(dragon.move()==Move.CROSS?60:30));
        boolean grief=ForgeEventFactory.getMobGriefingEvent(l,dragon);
        for(int ray=-1;ray<=1;ray++) {
            Vec3 aim=target.add(side.scale(ray*.97));
            Vec3 dir=aim.subtract(mouth).normalize();
            Vec3 end=mouth;
            BlockPos.MutableBlockPos cursor=new BlockPos.MutableBlockPos();
            boolean contact=false;
            for(int i=0;i<=steps;i++) {
                end=mouth.add(dir.scale(i/3.0));
                cursor.set(end.x,end.y,end.z);
                if(!l.hasChunkAt(cursor) || l.isOutsideBuildHeight(cursor)) break;
                BlockState state=l.getBlockState(cursor);
                if(!state.isAir() && !(state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock)) {
                    contact=true;
                    contacts.add(cursor.immutable());
                    break;
                }
            }
            if(ray==0) {
                // Air bursts stop at the aim point, never beyond unloaded terrain.
                if(!contact && end.distanceToSqr(mouth)>delta.lengthSqr())end=target;
                send(l,mouth,end,false);
                if(contact && grief && !protectedBlock(l.getBlockState(cursor)) && !GuardianShields.isProtected(l,cursor))
                    dragon.ruin.mark(end,dragon.move());
                for(Player p:l.players()){
                    if(!dragon.valid(p))continue;
                    var box=p.getBoundingBox();
                    var core=box.inflate(1.25);
                    boolean direct=core.contains(mouth) || core.clip(mouth,end).isPresent();
                    boolean splash=contact && BlackDragonSweep.band(end,end,box,BlackDragonSweep.RADIUS,4,6)
                            && clearBlast(l,end,mouth,p);
                    if((direct || splash) && dragon.canScorch(p)){
                        p.hurt(dragon.damageSources().mobAttack(dragon),60);
                        p.setSecondsOnFire(4);
                    }
                }
            }
        }
        // Resolve after all rays stop, so overlapping rays never tunnel through the contact surface.
        if(grief)for(BlockPos pos:contacts)destroy(l,dragon,pos,true);
    }

    private static boolean clearBlast(ServerLevel level,Vec3 hit,Vec3 mouth,Player player){
        Vec3 from=hit.add(mouth.subtract(hit).normalize().scale(.5)).add(0,.65,0);
        Vec3 to=player.getBoundingBox().getCenter();
        int steps=(int)Math.ceil(from.distanceTo(to)*3);
        BlockPos.MutableBlockPos pos=new BlockPos.MutableBlockPos();
        for(int i=0;i<steps;i++){
            Vec3 at=from.lerp(to,(double)i/steps);
            pos.set(at.x,at.y,at.z);
            if(!level.hasChunkAt(pos) || level.getBlockState(pos).isSolidRender(level,pos))return false;
        }
        return true;
    }
    private static boolean destroy(ServerLevel level,LegendaryBlackDragon dragon,BlockPos pos,boolean smoke){
        return destroy(level,dragon,pos,smoke,false);
    }
    static boolean destroy(ServerLevel level,LegendaryBlackDragon dragon,BlockPos pos,boolean smoke,boolean quiet){
        if(level.isOutsideBuildHeight(pos)||!level.hasChunkAt(pos))return false;
        BlockState state=level.getBlockState(pos);
        if(state.isAir() || state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock
                || protectedBlock(state) || GuardianShields.isProtected(level,pos)
                || !ForgeEventFactory.onEntityDestroyBlock(dragon,pos,state)
                || !(quiet?level.removeBlock(pos,false):level.destroyBlock(pos,false,dragon)))return false;
        if(smoke)send(level,Vec3.atCenterOf(pos),Vec3.atCenterOf(pos),true);
        return true;
    }

    static void scratch(ServerLevel level,LegendaryBlackDragon dragon,Vec3 ground,float yaw,boolean back){
        if(!ForgeEventFactory.getMobGriefingEvent(level,dragon))return;
        Vec3 cut=forward(yaw+(back?-20:20));
        for(int i=-2;i<=2;i++){
            BlockPos top=BlockPos.containing(ground.add(cut.scale(i*1.65))).above(2);
            if(!level.hasChunkAt(top))continue;
            for(int depth=0;depth<=5;depth++){
                BlockPos at=top.below(depth);
                if(level.isOutsideBuildHeight(at))break;
                if(level.getBlockState(at).isAir())continue;
                destroy(level,dragon,at,i==0);
                break;
            }
        }
    }
    static void tail(ServerLevel level,LegendaryBlackDragon dragon,Vec3[] chain,int tick){
        if(!ForgeEventFactory.getMobGriefingEvent(level,dragon))return;
        // Stamp the whole length, not just the last sampled position of the whip.
        for(int i=2;i<chain.length;i++){
            dragon.ruin.mark(chain[i],Move.TAIL);
            if(i>=8 && chain[i].distanceToSqr(chain[i-1])>25)
                dragon.ruin.mark(chain[i].lerp(chain[i-1],.5),Move.TAIL);
        }
    }

    // Retain the immediate contact sparks while heavier terrain damage resolves in batches.
    static void impact(ServerLevel level,LegendaryBlackDragon dragon,Move move,Vec3 center,float yaw){
        if(!ForgeEventFactory.getMobGriefingEvent(level,dragon))return;
        if(move==Move.SLAM || move==Move.ROAR || move.swoop() || move==Move.WING || move==Move.STOMP)
            dragon.ruin.mark(center,move);
        else if(move==Move.BITE || move==Move.DOUBLE_BITE)
            dragon.ruin.mark(center.add(forward(yaw).scale(21)),move);
        int budget=move.swoop()?9:move==Move.ROAR?24:18;
        int broken=0;
        BlockPos.MutableBlockPos pos=new BlockPos.MutableBlockPos();
        Set<Long> columns=new HashSet<>();
        for(int sample=0;sample<48 && broken<budget;sample++){
            // Step through all 48 contacts in a permutation so flat ground cannot
            // exhaust the budget on the innermost arc before the tip lands.
            int i=sample*13%48;
            float angle=yaw;
            double dist;
            switch(move){
                case ROAR -> {angle+=i*137.51f;dist=3+i%12*1.6;}
                case SLAM -> {angle+=(i%12-5.5f)*9;dist=4+i/12*5;}
                case BITE,DOUBLE_BITE -> {angle+=(i%6-2.5f)*5;dist=13+i/6*1.85;}
                default -> {angle+=i*137.51f;dist=i%6;}
            }
            Vec3 point=center.add(forward(angle).scale(dist));
            pos.set(point.x,point.y,point.z);
            if(!columns.add(pos.asLong())||!level.hasChunkAt(pos))continue;
            for(int dy=3;dy>=-3;dy--){
                pos.set(point.x,point.y+dy,point.z);
                BlockState state=level.getBlockState(pos);
                if(state.isAir() || state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock)continue;
                if(destroy(level,dragon,pos.immutable(),broken<3))broken++;
                break;
            }
        }
    }

    // The current pulse stops at first contact. The next pulse can advance through a newly opened hole.
    static Vec3 beamStop(ServerLevel level,LegendaryBlackDragon dragon,Vec3 start,Vec3 dir,boolean burn){
        BlockPos.MutableBlockPos pos=new BlockPos.MutableBlockPos();
        Vec3 end=start;
        for(int i=0;i<=280;i++){
            Vec3 next=start.add(dir.scale(i*.5));
            pos.set(next.x,next.y,next.z);
            if(level.isOutsideBuildHeight(pos)||!level.hasChunkAt(pos))break;
            end=next;
        }
        if(start.equals(end))return start;
        var hit=level.clip(new net.minecraft.world.level.ClipContext(start,end,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE,dragon));
        if(burn && hit.getType()==HitResult.Type.BLOCK && ForgeEventFactory.getMobGriefingEvent(level,dragon))
            destroy(level,dragon,hit.getBlockPos(),true);
        return hit.getLocation();
    }
    private static void send(ServerLevel l,Vec3 from,Vec3 to,boolean hit) {
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(()->new PacketDistributor.TargetPoint(
                to.x,to.y,to.z,160,l.dimension())),new BlackFlamePacket(from,to,hit));
    }
}
