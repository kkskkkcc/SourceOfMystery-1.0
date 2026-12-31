package com.sourceofmystery.entity;

import com.sourceofmystery.cinematic.BlackDragonSweep;
import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;

/** Per-dragon ground scars. Prioritize the stroke, then break up the surrounding
 * surface over several ticks. A repeated flame cannot drill the same column forever. */
final class BlackDragonRuin {
    static final int LIMIT=96;
    private static final int MAX_PENDING=3072;
    private record Offset(int x,int z,int distance2){}
    private record Column(long key,int y,int depth,int above,int below,boolean fire,byte priority){}
    private static final Offset[] DISK;
    static {
        var offsets=new ArrayList<Offset>();
        int r=BlackDragonSweep.RADIUS;
        for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++)
            if(x*x+z*z<=r*r)offsets.add(new Offset(x,z,x*x+z*z));
        offsets.sort(Comparator.comparingInt(Offset::distance2));
        DISK=offsets.toArray(Offset[]::new);
    }
    private final ArrayDeque<Column> core=new ArrayDeque<>(),rim=new ArrayDeque<>();
    private final Long2ByteOpenHashMap scheduled=new Long2ByteOpenHashMap();
    private final BlockPos.MutableBlockPos cursor=new BlockPos.MutableBlockPos();
    // Immediate hits, repeated pulses and queued terrain stamps share one
    // surface budget for the whole attack. A new move resets it in begin().
    private static final int SPENT=Integer.MIN_VALUE;
    private final Long2IntOpenHashMap nextLayer=new Long2IntOpenHashMap();
    private void cancelPending(){core.clear();rim.clear();scheduled.clear();}
    void clear(){cancelPending();nextLayer.clear();}
    boolean surface(ServerLevel level,LegendaryBlackDragon dragon,BlockPos pos,boolean smoke,boolean quiet){
        return breakLayer(level,dragon,pos,smoke,quiet,false);
    }
    boolean flame(ServerLevel level,LegendaryBlackDragon dragon,BlockPos pos,boolean smoke,boolean quiet){
        return breakLayer(level,dragon,pos,smoke,quiet,true);
    }
    private boolean breakLayer(ServerLevel level,LegendaryBlackDragon dragon,BlockPos pos,boolean smoke,boolean quiet,boolean fire){
        long key=BlockPos.asLong(pos.getX(),0,pos.getZ());
        boolean first=!nextLayer.containsKey(key);
        // Rays and queued stamps may arrive in either order. Only the block
        // immediately below the first hit can become the second flame hit.
        if(!first && (!fire || nextLayer.get(key)!=pos.getY()))return false;
        if(!BlackDragonFire.destroy(level,dragon,pos,smoke,quiet))return false;
        nextLayer.put(key,first && fire?pos.getY()-1:SPENT);
        return true;
    }
    boolean pending(){return !core.isEmpty() || !rim.isEmpty();}
    void mark(Vec3 point,Move move){
        int cx=Mth.floor(point.x),cz=Mth.floor(point.z),cy=Mth.floor(point.y);
        boolean rush=move==Move.RUSH,tail=move==Move.TAIL;
        boolean fire=move==Move.BREATH||move==Move.CROSS||move==Move.VOLLEY||move==Move.HOVER_FIRE;
        int inner=tail?3:rush?4:fire?5:6;
        for(Offset o:DISK){
            int x=cx+o.x,z=cz+o.z;
            boolean direct=o.distance2<=inner*inner;
            // Stable fractures between overlapping stamps, with a few long radial cracks.
            int hash=Mth.murmurHash3Mixer(x*73428767 ^ z*912931);
            if(!direct && (hash&31)>=(tail?3:o.distance2<=100?16:6)
                    && !((o.x==0 || o.z==0) && (o.distance2==256 || (hash&3)==0)))continue;
            int depth=fire && direct?2:1;
            long key=BlockPos.asLong(x,0,z);
            // A direct strike must still supersede a delayed outer crack,
            // even when both remove exactly one block.
            byte priority=(byte)(direct?2:1);
            if(scheduled.get(key)>=priority)continue;
            if(core.size()+rim.size()>=MAX_PENDING){
                if(!direct||rim.isEmpty())continue;
                Column evicted=rim.removeLast();
                scheduled.remove(evicted.key,evicted.priority);
            }
            scheduled.put(key,priority);
            var column=new Column(key,cy,depth,rush?6:2,tail?8:fire?4:5,fire,priority);
            (direct?core:rim).addLast(column);
        }
    }
    int drain(ServerLevel level,LegendaryBlackDragon dragon){
        if(!pending())return 0;
        if(!ForgeEventFactory.getMobGriefingEvent(level,dragon)){cancelPending();return 0;}
        int broken=0,examined=0,smoke=0;
        while(pending() && examined++<180){
            var queue=core.isEmpty()?rim:core;
            Column c=queue.getFirst();
            if(broken+c.depth>LIMIT)break;
            queue.removeFirst();
            if(scheduled.get(c.key)!=c.priority)continue;
            int x=BlockPos.getX(c.key),z=BlockPos.getZ(c.key);
            cursor.set(x,c.y,z);
            if(!level.hasChunkAt(cursor))continue;
            int left=c.depth;
            for(int y=Math.min(level.getMaxBuildHeight()-1,c.y+c.above);
                    y>=Math.max(level.getMinBuildHeight(),c.y-c.below) && left>0;y--){
                cursor.setY(y);
                var state=level.getBlockState(cursor);
                if(state.isAir()||state.getBlock() instanceof LiquidBlock){
                    if(left!=c.depth)break;
                    continue;
                }
                // A protected/vetoed surface also protects the layer beneath it.
                boolean puff=smoke<3 && left==c.depth && (broken==0 || broken>=smoke*28);
                boolean removed=c.fire?flame(level,dragon,cursor.immutable(),puff,true)
                        :surface(level,dragon,cursor.immutable(),puff,true);
                if(!removed)break;
                if(puff)smoke++;
                broken++;left--;
            }
        }
        return broken;
    }
}
