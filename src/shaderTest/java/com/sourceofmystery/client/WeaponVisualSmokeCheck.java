package com.sourceofmystery.client;

import com.google.gson.*;
import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.item.ModItems;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.nio.file.Files;

/** Uses the real first/third-person item renderer, standard equip/swing and client handedness. */
@Mod.EventBusSubscriber(modid = "sourceofmystery", value = Dist.CLIENT)
public final class WeaponVisualSmokeCheck {
    private static int ticks, stage, age, configuredStage = -1;
    private static volatile boolean started, finished;
    private static volatile Throwable failure;
    private static volatile String shot;
    private static volatile int capturedStage = -1;
    private static final JsonArray frames = new JsonArray();
    private static void referenceGeometry(Minecraft mc) throws Exception {
        var model=mc.getItemRenderer().getModel(new ItemStack(Items.DIAMOND_SWORD),mc.level,mc.player,0);
        JsonArray faces=new JsonArray();
        for(var quad:model.getQuads(null,null,net.minecraft.util.RandomSource.create(0))){
            if(quad.getDirection()!=net.minecraft.core.Direction.SOUTH&&quad.getDirection()!=net.minecraft.core.Direction.NORTH)continue;
            JsonArray points=new JsonArray();var sprite=quad.getSprite();int[] data=quad.getVertices();int stride=data.length/4;
            for(int i=0;i<4;i++){
                JsonArray v=new JsonArray();for(int j=0;j<3;j++)v.add(Float.intBitsToFloat(data[i*stride+j]));
                v.add((Float.intBitsToFloat(data[i*stride+4])-sprite.getU0())/(sprite.getU1()-sprite.getU0())*16);
                v.add((Float.intBitsToFloat(data[i*stride+5])-sprite.getV0())/(sprite.getV1()-sprite.getV0())*16);points.add(v);
            }faces.add(points);if(faces.size()==2)break;
        }
        Files.writeString(mc.gameDirectory.toPath().resolve("vanilla-quad-reference.json"),new GsonBuilder().setPrettyPrinting().create().toJson(faces));
    }
    private static final String[] SWORDS = {"mystery","spirit","dark","dragon","divine"};
    private static boolean enabled() { return Boolean.getBoolean("sourceofmystery.weaponVisualCheck"); }
    private static Item sword(int i) { return switch (i) {
        case 0 -> ModItems.MYSTERY_SWORD.get(); case 1 -> ModItems.SPIRIT_SOURCE_SWORD.get();
        case 2 -> ModItems.DARK_SOURCE_SWORD.get(); case 3 -> ModItems.ORIGIN_DRAGON_SWORD.get();
        default -> ModItems.DIVINE_PUNISHMENT_SWORD.get();
    }; }
    private static void setup(ServerPlayer p) {
        var l = p.serverLevel();
        l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, p.server);
        l.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, p.server); l.setDayTime(6000);
        for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++)
            l.setBlock(new BlockPos(x,199,z), Blocks.SMOOTH_STONE.defaultBlockState(),2);
        p.setGameMode(GameType.CREATIVE); p.setNoGravity(true); p.getInventory().clearContent();
        p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
        p.teleportTo(l,.5,200,.5,180,0);
        for (int i=0;i<5;i++) p.getInventory().setItem(i,new ItemStack(sword(i)));
        p.getInventory().setItem(5,new ItemStack(ModItems.DIMENSION_BREAKER_STAFF.get()));
        p.getInventory().selected=0; started=true;
    }
    private static boolean leftHanded() { return stage>=6&&stage<=10 || stage==13 || stage==20 || stage==23 || stage==25 || stage==27; }
    private static Item expectedItem() {
        if (stage==28) return Items.AIR;
        if (stage>=24) return Items.DIAMOND_SWORD;
        return stage>=1&&stage<=5?sword(stage-1):stage>=6&&stage<=10?sword(stage-6)
                :stage>=14&&stage<=18?sword(stage-14):stage==19?sword(3)
                :stage==20||stage>=22?sword(4):stage==12||stage==13?ModItems.DIMENSION_BREAKER_STAFF.get():stage==11?sword(0):Items.AIR;
    }
    private static String name() {
        if (stage==0) return "00-empty";
        if (stage<=5) return String.format("%02d-first-right-%s",stage,SWORDS[stage-1]);
        if (stage<=10) return String.format("%02d-first-left-%s",stage,SWORDS[stage-6]);
        if (stage==11) return "11-dual-swords";
        if (stage==12) return "12-staff-right";
        if (stage==13) return "13-staff-left";
        if (stage<=18) return String.format("%02d-third-front-%s",stage,SWORDS[stage-14]);
        if (stage==19) return "19-third-back-dragon";
        if (stage==20) return "20-third-left-divine";
        if (stage==21) return "21-inventory";
        if(stage==22)return "22-swing-right"; if(stage==23)return "23-swing-left";
        return switch(stage){case 24->"24-vanilla-first-right";case 25->"25-vanilla-first-left";
            case 26->"26-vanilla-third-right";case 27->"27-vanilla-third-left";default->"28-side-grip-vanilla-left-mod-right";};
    }
    @SubscribeEvent public static void server(TickEvent.ServerTickEvent e) {
        if (!enabled() || e.phase!=TickEvent.Phase.END || !started || finished || failure!=null) return;
        try {
            ServerPlayer p=Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0); age++;
            p.yBodyRot=180;p.yBodyRotO=180;p.yHeadRot=180;p.yHeadRotO=180;
            if (age==1) {
                boolean left=leftHanded();
                p.setMainArm(left?HumanoidArm.LEFT:HumanoidArm.RIGHT);
                p.getInventory().selected=0;
                p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
                Item item=expectedItem();
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(item));
                if (stage==11) p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(sword(4)));
                p.teleportTo(p.serverLevel(),.5,200,.5,180,0); p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                if(stage==28){
                    p.teleportTo(p.serverLevel(),.5,200.5,.5,180,16);
                    for(int i=0;i<2;i++){
                        var stand=new net.minecraft.world.entity.decoration.ArmorStand(p.level(),-1.2+i*3.4,200,-4);
                        stand.setShowArms(true);stand.setNoBasePlate(true);stand.setNoGravity(true);
                        stand.setYRot(270);stand.setYBodyRot(270);stand.setYHeadRot(270);
                        stand.setRightArmPose(new net.minecraft.core.Rotations(-18,0,0));
                        stand.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(i==0?Items.DIAMOND_SWORD:sword(4)));
                        p.serverLevel().addFreshEntity(stand);
                    }
                }
            }
            if (age==20) shot=name()+".png";
            if (age>=26 && capturedStage==stage) { if(stage==28)finished=true; else {stage++;age=0;} }
        } catch(Throwable t) { failure=t; }
    }
    @SubscribeEvent public static void client(TickEvent.ClientTickEvent e) {
        if (!enabled() || e.phase!=TickEvent.Phase.END) return;
        var mc=Minecraft.getInstance(); if(mc.player==null||mc.getSingleplayerServer()==null)return;
        if(failure!=null)throw new AssertionError("Weapon visual scene failed",failure);
        if(++ticks>1800)throw new AssertionError("Weapon visual timeout");
        if(ticks==60){
            mc.setScreen(null);mc.options.pauseOnLostFocus=false;mc.options.hideGui=false;
            mc.options.fov().set(70);mc.options.bobView().set(false);mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0d);
            try{referenceGeometry(mc);}catch(Exception error){throw new RuntimeException(error);}
            mc.getSingleplayerServer().execute(()->{try{setup(mc.getSingleplayerServer().getPlayerList().getPlayers().get(0));}catch(Throwable t){failure=t;}});
        }
        if(started){mc.player.yBodyRot=180;mc.player.yBodyRotO=180;mc.player.yHeadRot=180;mc.player.yHeadRotO=180;}
        if(started&&age>=8&&configuredStage!=stage){
            configuredStage=stage;mc.player.getInventory().selected=0;
            mc.gui.getChat().clearMessages(true);mc.getToasts().clear();
            mc.options.setCameraType(stage>=14&&stage<=18||stage==20||stage==26||stage==27?CameraType.THIRD_PERSON_FRONT:stage==19?CameraType.THIRD_PERSON_BACK:CameraType.FIRST_PERSON);
            if(stage==21)mc.setScreen(new InventoryScreen(mc.player));else mc.setScreen(null);
        }
        if((stage==22||stage==23)&&age==17)mc.player.swing(InteractionHand.MAIN_HAND);
        if(finished){
            JsonObject report=new JsonObject();report.add("frames",frames);
            report.addProperty("master_volume",mc.options.getSoundSourceVolume(SoundSource.MASTER));
            report.addProperty("shader_enabled",OutsiderShaderCompat.active());report.addProperty("fov",mc.options.fov().get());
            report.addProperty("physical_input_acceptance",false);
            try{Files.writeString(mc.gameDirectory.toPath().resolve("weapon-visual-verification.json"),new GsonBuilder().setPrettyPrinting().create().toJson(report));}
            catch(Exception error){throw new RuntimeException(error);}
            SourceOfMystery.LOGGER.info("WEAPON_VISUAL_OK");mc.stop();finished=false;started=false;
        }
    }
    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent e){
        if(!enabled()||e.phase!=TickEvent.Phase.END||shot==null)return;var mc=Minecraft.getInstance();
        if(mc.player.getMainHandItem().getItem()!=expectedItem() || mc.player.getMainArm()!=(leftHanded()?HumanoidArm.LEFT:HumanoidArm.RIGHT))return;
        Screenshot.grab(mc.gameDirectory,shot,mc.getMainRenderTarget(),m->{});
        JsonObject frame=new JsonObject();frame.addProperty("file",shot);frame.addProperty("main_arm",mc.player.getMainArm().toString());
        frame.addProperty("main_item",mc.player.getMainHandItem().getItem().toString());frames.add(frame);capturedStage=stage;shot=null;
        if(org.lwjgl.opengl.GL11.glGetError()!=0)throw new AssertionError("Weapon visual OpenGL error");
    }
}
