package com.sourceofmystery.client;

import com.google.gson.*;
import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.cinematic.DivineCinematic;
import com.sourceofmystery.config.MysteryConfig;
import com.sourceofmystery.energy.MysteryEnergy;
import com.sourceofmystery.entity.*;
import com.sourceofmystery.item.*;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import java.nio.file.Files;
import java.util.*;

/** Real integrated-server damage, equipment, satellite and projectile regression; always silent. */
@Mod.EventBusSubscriber(modid="sourceofmystery",value=Dist.CLIENT)
public final class CombatExpansionSmokeCheck {
    private static int ticks,stage,clock;
    private static volatile boolean started,finished;
    private static volatile Throwable failure;
    private static volatile String shot;
    private static float measuredHurt;
    private static boolean measuring;
    private static double baselineExplosion;
    private static LivingEntity attacker,primary,nearby,outside,passive,pet,ally;
    private static OutsiderEntity boss;
    private static final List<LivingEntity> targets=new ArrayList<>();
    private static final JsonObject report=new JsonObject();
    private static final JsonArray armour=new JsonArray(),satellites=new JsonArray();
    private static boolean enabled(){return Boolean.getBoolean("sourceofmystery.combatExpansionCheck");}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static Object get(Object object,String field)throws Exception {var f=object.getClass().getDeclaredField(field);f.setAccessible(true);return f.get(object);}
    private static void put(Object object,String field,Object value)throws Exception {var f=object.getClass().getDeclaredField(field);f.setAccessible(true);f.set(object,value);}
    private static void state(OutsiderEntity boss,int value)throws Exception {var m=OutsiderEntity.class.getDeclaredMethod("state",int.class);m.setAccessible(true);m.invoke(boss,value);}
    private static void enter(int next){stage=next;clock=0;}
    private static Item gear(int index){return index==0?Items.AIR:index==1?ModItems.DARK_SOURCE_CHESTPLATE.get():index==2?ModItems.ORIGIN_DRAGON_CHESTPLATE.get():ModItems.DIVINE_BLESSING_CHESTPLATE.get();}
    private static <T extends LivingEntity> T dummy(ServerLevel level,EntityType<T> type,double x,double z){
        T mob=type.create(level);mob.setPos(x,200,z);mob.setNoGravity(true);mob.setSilent(true);
        if(mob instanceof net.minecraft.world.entity.Mob m)m.setNoAi(true);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(2000);mob.setHealth(2000);level.addFreshEntity(mob);targets.add(mob);return mob;
    }
    private static void clear(){for(var target:targets)target.discard();targets.clear();}
    private static void setup(ServerPlayer p){
        var l=p.serverLevel();l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,p.server);
        l.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,p.server);l.getGameRules().getRule(GameRules.RULE_FALL_DAMAGE).set(false,p.server);
        l.getGameRules().getRule(GameRules.RULE_MOBGRIEFING).set(false,p.server);l.setDayTime(6000);
        for(int x=-28;x<=28;x++)for(int z=-28;z<=60;z++)l.setBlock(new BlockPos(x,199,z),Blocks.SMOOTH_STONE.defaultBlockState(),2);
        MysteryConfig.DAILY_REFRESH.set(false);MysteryConfig.ENERGY_REGEN_FRACTION.set(0d);MysteryEnergy.setEnergyAndMax(p,0);
        MysteryEnergy.getPlayerData(p).putBoolean(DivineCinematic.SEEN,true);
        p.getInventory().clearContent();p.setGameMode(GameType.SURVIVAL);p.setNoGravity(true);p.fallDistance=0;
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(2000);p.setHealth(2000);
        p.teleportTo(l,-20,200,-20,0,0);attacker=dummy(l,EntityType.COW,-24,-20);started=true;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void hurt(LivingHurtEvent e){
        if(enabled()&&measuring&&e.getEntity() instanceof ServerPlayer)measuredHurt=e.getAmount();
    }
    private static float probe(ServerPlayer p,net.minecraft.world.damagesource.DamageSource source){
        p.invulnerableTime=0;p.setHealth(p.getMaxHealth());p.setAbsorptionAmount(0);measuredHurt=Float.NaN;measuring=true;
        p.hurt(source,40);measuring=false;return measuredHurt;
    }
    private static void armorProbe(ServerPlayer p)throws Exception{
        double expected=stage==0?0:stage==1?.25:stage==2?.5:1;
        check(Math.abs(p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)-expected)<1e-6,"Equipment knockback resistance mismatch stage="+stage);
        float melee=probe(p,p.damageSources().mobAttack(attacker));var arrow=new Arrow(p.level(),attacker);
        float ranged=probe(p,p.damageSources().arrow(arrow,attacker));
        double ratio=stage==3?0:ranged/melee;
        check(stage==3?Float.isNaN(ranged):Math.abs(ratio-(1-expected))<.0001,"Ranged reduction mismatch stage="+stage+" ratio="+ratio);
        check(MysteryEnergy.getEnergy(p)==0,"Passive ranged protection consumed energy");
        p.setDeltaMovement(Vec3.ZERO);p.setOnGround(false);p.knockback(1,1,0);
        double kb=p.getDeltaMovement().horizontalDistance();check(Math.abs(kb-(1-expected))<.0001,"Melee knockback mismatch "+kb);
        p.teleportTo(p.serverLevel(),-20,200,-20,0,0);p.setDeltaMovement(Vec3.ZERO);p.invulnerableTime=0;
        var explosion=p.serverLevel().explode(null,-20,201,-22,2,Level.ExplosionInteraction.NONE);
        var impulse=explosion.getHitPlayers().get(p);check(impulse!=null,"Explosion omitted survival test player");
        if(stage==0)baselineExplosion=impulse.length();
        check(baselineExplosion>.01,"Explosion baseline was empty");
        check(Math.abs(impulse.length()/baselineExplosion-(1-expected))<.0001,"Explosion packet resistance mismatch stage="+stage);
        if(stage==3)check(p.getDeltaMovement().lengthSqr()<1e-8,"Divine armor accepted server explosion impulse");
        p.setDeltaMovement(Vec3.ZERO);p.teleportTo(p.serverLevel(),-20,200,-20,0,0);
        JsonObject row=new JsonObject();row.addProperty("tier",stage);row.addProperty("ranged_hurt_ratio",ratio);row.addProperty("knockback_resistance",expected);row.addProperty("explosion_packet_scale",impulse.length()/baselineExplosion);armour.add(row);
    }
    @SuppressWarnings({"unchecked","rawtypes"}) private static void satellitePrepare(ServerPlayer p)throws Exception{
        var f=SatelliteAttackHandler.class.getDeclaredField("STATES");f.setAccessible(true);Map<UUID,?> states=(Map<UUID,?>)f.get(null);Object group=states.get(p.getUUID());check(group!=null,"Satellite controller not created");
        Object[] sats=(Object[])get(group,"satellites");int expected=stage==10?1:stage==11?2:5;check(sats.length==expected,"Satellite count changed");
        for(var mob:targets)mob.setHealth(mob.getMaxHealth());
        for(Object satellite:sats){var field=satellite.getClass().getDeclaredField("phase");field.setAccessible(true);field.set(satellite,Enum.valueOf((Class)field.getType(),"ORBIT"));put(satellite,"phaseTicks",0);put(satellite,"target",primary);put(satellite,"pos",primary.getBoundingBox().getCenter());}
    }
    private static void satelliteResult(ServerPlayer p){
        int count=stage==10?1:stage==11?2:5;double damage=stage==10?10:stage==11?15:20;
        check(Math.abs(primary.getHealth()-(2000-damage*count))<.01,"Primary satellite damage mismatch");
        check(Math.abs(nearby.getHealth()-(2000-damage*count))<.01,"Nearby hostile did not receive exactly one splash per satellite");
        check(outside.getHealth()==outside.getMaxHealth()&&passive.getHealth()==passive.getMaxHealth()&&pet.getHealth()==pet.getMaxHealth()&&ally.getHealth()==ally.getMaxHealth(),"Satellite splash damaged outside/passive/pet/ally: "+outside.getHealth()+","+passive.getHealth()+","+pet.getHealth()+","+ally.getHealth());
        JsonObject row=new JsonObject();row.addProperty("satellites",count);row.addProperty("damage_per_victim",damage*count);row.addProperty("nearby_hostile_hit",true);row.addProperty("outside_passive_pet_ally_protected",true);satellites.add(row);
    }
    private static void aimCamera(ServerPlayer p,Vec3 eye,Vec3 target){Vec3 d=target.subtract(eye.add(0,p.getEyeHeight(),0));p.teleportTo(p.serverLevel(),eye.x,eye.y,eye.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),(float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));}
    private static void aiChecks(ServerLevel l)throws Exception {
        boss=new OutsiderEntity(ModEntities.OUTSIDER.get(),l);boss.setPos(0,200,0);boss.setHealth(5000);l.addFreshEntity(boss);
        var target=dummy(l,EntityType.COW,0,6);boss.setTarget(target);var choose=OutsiderEntity.class.getDeclaredMethod("chooseSkill");choose.setAccessible(true);Set<Integer> seen=new HashSet<>();
        for(int i=0;i<800;i++)seen.add((Integer)choose.invoke(boss));check(seen.contains(OutsiderEntity.SPATIAL_SWEEP)&&seen.contains(OutsiderEntity.METEOR),"Close AI cannot choose sweep/meteor");
        target.setPos(0,200,16);for(int i=0;i<800;i++)seen.add((Integer)choose.invoke(boss));check(seen.containsAll(Set.of(OutsiderEntity.GRASP,OutsiderEntity.SILENCE,OutsiderEntity.VOID_BLADE,OutsiderEntity.METEOR)),"Expanded AI lost old/ranged skills");
        put(boss,"lastSkill",OutsiderEntity.VOID_BLADE);for(int i=0;i<100;i++)check((Integer)choose.invoke(boss)!=OutsiderEntity.VOID_BLADE,"Blade repeated consecutively");
        put(boss,"lastSkill",-1);boss.setHealth(boss.getMaxHealth());for(int i=0;i<100;i++)check((Integer)choose.invoke(boss)!=OutsiderEntity.METEOR,"Meteor health gate changed");
        boss.setHealth(5000);put(boss,"meteorReadyAt",l.getGameTime()+2400);for(int i=0;i<100;i++)check((Integer)choose.invoke(boss)!=OutsiderEntity.METEOR,"Meteor cooldown bypassed");put(boss,"meteorReadyAt",0L);
        report.addProperty("ai_old_and_new_skills_and_meteor_gates",true);clear();
    }
    @SubscribeEvent public static void serverTick(TickEvent.ServerTickEvent e){
        if(!enabled()||e.phase!=TickEvent.Phase.END||!started||finished||failure!=null)return;
        try{var srv=Minecraft.getInstance().getSingleplayerServer();var p=srv.getPlayerList().getPlayers().get(0);var l=p.serverLevel();clock++;
            if(stage<=3){
                if(clock==1)p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(gear(stage)));
                if(clock==10)armorProbe(p);
                if(clock>=24){if(stage==3){report.add("armor_defence",armour);clear();p.setGameMode(GameType.CREATIVE);MysteryEnergy.setEnergyAndMax(p,10000);enter(10);}else enter(stage+1);}return;
            }
            if(stage>=10&&stage<=12){
                if(clock==1){
                    clear();p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(gear(stage-9)));p.teleportTo(l,-5,200,0,0,0);
                    primary=dummy(l,EntityType.HUSK,0,0);nearby=dummy(l,EntityType.HUSK,2.5,0);outside=dummy(l,EntityType.HUSK,3.4,0);passive=dummy(l,EntityType.COW,1,1);
                    var wolf=dummy(l,EntityType.WOLF,1,-1);wolf.tame(p);pet=wolf;ally=dummy(l,EntityType.HUSK,-1,1);
                    var board=l.getScoreboard();var team=board.getPlayerTeam("combat_check");if(team==null)team=board.addPlayerTeam("combat_check");board.addPlayerToTeam(p.getScoreboardName(),team);board.addPlayerToTeam(ally.getScoreboardName(),team);
                }
                if(clock==8)satellitePrepare(p);
                if(clock==9)satelliteResult(p);
                if(clock>=11){clear();p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);if(stage==12){report.add("satellite_aoe",satellites);enter(20);}else enter(stage+1);}return;
            }
            if(stage==20){
                if(clock==1){
                    aiChecks(l);primary=dummy(l,EntityType.COW,0,4);nearby=dummy(l,EntityType.COW,3,2);outside=dummy(l,EntityType.COW,0,-4);passive=dummy(l,EntityType.COW,0,9);
                    boss.setTarget(primary);put(boss,"cooldown",10000);state(boss,OutsiderEntity.SPATIAL_SWEEP);aimCamera(p,new Vec3(9,201,10),new Vec3(0,201.3,2));
                }
                if(clock==15){check(primary.getHealth()==2000,"Sweep hit before release");shot="01-spatial-sweep-warning.png";}
                if(clock==23)shot="02-spatial-sweep-impact.png";
                if(clock==34){check(primary.getHealth()==1900&&nearby.getHealth()==1900,"Frontal spatial sweep did not deal100 once");check(outside.getHealth()==2000&&passive.getHealth()==2000,"Sweep hit rear/outside targets");report.addProperty("sweep_warning_frontal_100_once_rear_and_range",true);}
                if(clock==43){check(!boss.attacking(),"Sweep never recovered");clear();enter(21);}return;
            }
            if(stage==21){
                if(clock==1){
                    boss.setPos(0,200,0);primary=dummy(l,EntityType.COW,0,12);nearby=dummy(l,EntityType.COW,0,20);outside=dummy(l,EntityType.COW,0,31);passive=dummy(l,EntityType.COW,4,16);
                    for(int x=-4;x<=4;x++)for(int y=200;y<=205;y++)l.setBlockAndUpdate(new BlockPos(x,y,27),Blocks.STONE.defaultBlockState());
                    boss.setTarget(nearby);state(boss,OutsiderEntity.VOID_BLADE);aimCamera(p,new Vec3(10,201,14),new Vec3(0,201,12));
                }
                if(clock==20){check(l.getEntitiesOfClass(OutsiderSpell.class,boss.getBoundingBox().inflate(60),s->s.kind()==OutsiderSpell.VOID_BLADE).isEmpty(),"Blade launched before warning");shot="03-void-blade-charge.png";}
                if(clock==32)shot="04-void-blade-flight.png";
                if(clock==51){
                    check(primary.getHealth()==1920&&nearby.getHealth()==1920,"Blade did not pierce two targets with80 damage once: "+primary.getHealth()+","+nearby.getHealth());
                    check(outside.getHealth()==2000&&passive.getHealth()==2000,"Blade crossed wall or hit off-axis target");
                    check(l.getBlockState(new BlockPos(0,201,27)).is(Blocks.STONE),"Blade broke terrain");report.addProperty("blade_warning_piercing_80_once_wall_and_width",true);
                }
                if(clock==55){check(!boss.attacking(),"Blade attack never recovered");clear();enter(22);}return;
            }
            if(stage==22){
                if(clock==1){
                    boss.setPos(0,205.5,0);primary=dummy(l,EntityType.COW,0,3);outside=dummy(l,EntityType.COW,0,-3);
                    boss.setTarget(primary);state(boss,OutsiderEntity.SPATIAL_SWEEP);aimCamera(p,new Vec3(9,204,10),new Vec3(0,204,1));
                }
                if(clock==23)shot="05-airborne-frontal-sweep.png";
                if(clock==35){check(primary.getHealth()==1900&&outside.getHealth()==2000,"Downward aerial sweep hit a rear target or missed front");report.addProperty("airborne_sweep_horizontal_front_and_back",true);}
                if(clock==44){boss.discard();clear();enter(23);}return;
            }
            if(stage==23&&clock==5){
                p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);report.addProperty("equipment_removal_clears_resistance",p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)==0);
                check(report.get("equipment_removal_clears_resistance").getAsBoolean(),"Armor attribute remained after unequipping");finished=true;
            }
        }catch(Throwable t){
            failure=t;
            try{report.addProperty("failed_stage",stage);report.addProperty("failure",t.toString());Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("combat-partial.json"),new GsonBuilder().setPrettyPrinting().create().toJson(report));}catch(Exception ignored){}
        }
    }
    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent e){
        if(!enabled()||e.phase!=TickEvent.Phase.END||shot==null)return;var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,shot,mc.getMainRenderTarget(),m->{});shot=null;
        check(org.lwjgl.opengl.GL11.glGetError()==0,"Native combat rendering OpenGL error");
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(!enabled()||e.phase!=TickEvent.Phase.END)return;var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.getSingleplayerServer()==null)return;
        if(failure!=null)throw new AssertionError("Combat expansion server check stage="+stage+" tick="+clock,failure);
        if(++ticks>2400)throw new AssertionError("Combat expansion timeout stage="+stage);
        if(ticks==80){mc.setScreen(null);mc.options.pauseOnLostFocus=false;mc.options.hideGui=true;mc.options.cloudStatus().set(CloudStatus.OFF);mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0d);mc.getSingleplayerServer().execute(()->{try{setup(mc.getSingleplayerServer().getPlayerList().getPlayers().get(0));}catch(Throwable t){failure=t;}});}
        if(finished){
            report.addProperty("master_volume",mc.options.getSoundSourceVolume(SoundSource.MASTER));report.addProperty("shader_enabled",OutsiderShaderCompat.active());report.addProperty("real_two_client_multiplayer",false);
            try{Files.writeString(mc.gameDirectory.toPath().resolve("combat-verification.json"),new GsonBuilder().setPrettyPrinting().create().toJson(report));}catch(Exception error){throw new RuntimeException(error);}
            SourceOfMystery.LOGGER.info("COMBAT_EXPANSION_OK");mc.stop();finished=false;started=false;
        }
    }
}
