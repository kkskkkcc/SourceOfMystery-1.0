package com.sourceofmystery.client;

import com.google.gson.*;
import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.cinematic.DivineCinematic;
import com.sourceofmystery.config.MysteryConfig;
import com.sourceofmystery.energy.MysteryEnergy;
import com.sourceofmystery.item.ModItems;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import java.nio.file.Files;
import java.util.Arrays;
import org.lwjgl.opengl.GL11;

@Mod.EventBusSubscriber(modid="sourceofmystery", value=Dist.CLIENT)
public final class GearPerfCheck {
    private static final String[] NAMES = {"empty","inventory","armor","shield","icons","divine","preview","dragon","dark","staff","mixed","repeat"};
    private static final JsonObject report = new JsonObject();
    private static final double[] samples = new double[180];
    private static int stage = -1, ticks, frames;
    private static volatile int applied = -1;
    private static long start, last;
    private static double warmPeak, firstFrame;
    private static boolean active;
    private static boolean inventory() {return switch(stage){case 1,2,3,6,10 -> true; default -> false;};}

    // Development-only exporter. Capture the real GUI transforms, colors and glow on transparent black.
    private static void bakeIcons(Minecraft mc) throws Exception {
        var root=mc.gameDirectory.toPath().resolve("icons");
        Files.createDirectories(root);
        var target=mc.getMainRenderTarget();
        com.mojang.blaze3d.systems.RenderSystem.setProjectionMatrix(
                new org.joml.Matrix4f().setOrtho(0,target.width/2f,target.height/2f,0,1000,21000),
                com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);
        var mv=com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        mv.setIdentity();
        mv.translate(0,0,-11000);
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
        var gui=new net.minecraft.client.gui.GuiGraphics(mc,mc.renderBuffers().bufferSource());
        for(var entry:ModItems.ITEMS.getEntries()){
            Item item=entry.get();
            if(!(item instanceof com.sourceofmystery.item.MysterySwordItem
              || item instanceof com.sourceofmystery.item.MysteryChestplateItem
              || item instanceof com.sourceofmystery.item.DimensionBreakerStaffItem))continue;
            target.setClearColor(0,0,0,0);
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            gui.pose().pushPose();
            float scale=item instanceof com.sourceofmystery.item.DimensionBreakerStaffItem?2.82f:3.6f;
            gui.pose().scale(scale,scale,1);
            gui.pose().translate(32/scale,32/scale,0);
            gui.renderItem(new ItemStack(item),-8,-8);
            gui.flush();
            gui.pose().popPose();
            com.mojang.blaze3d.systems.RenderSystem.bindTexture(target.getColorTextureId());
            try(var shot=new com.mojang.blaze3d.platform.NativeImage(target.width,target.height,false);
                var image=new com.mojang.blaze3d.platform.NativeImage(128,128,false)){
                shot.downloadTexture(0,false);
                shot.flipY();
                if(shot.getPixelRGBA(0,0)!=0) throw new AssertionError("nontransparent background");
                for(int y=0;y<128;y++)for(int x=0;x<128;x++)image.setPixelRGBA(x,y,shot.getPixelRGBA(x,y));
                image.writeToFile(root.resolve(entry.getId().getPath()+".png"));
                if(item==ModItems.DIVINE_PUNISHMENT_SWORD.get())shot.writeToFile(root.resolveSibling("atlas-check.png"));
            }
        }
        Files.writeString(mc.gameDirectory.toPath().resolve("perf.json"),"{}");
    }

    private static void next(Minecraft mc) throws Exception {
        if(mc.screen!=null) mc.player.closeContainer();
        active=false;
        if(++stage==NAMES.length){
            report.addProperty("mods",ModList.get().size());
            report.addProperty("gpu",GL11.glGetString(GL11.GL_RENDERER));
            report.addProperty("shader",OutsiderShaderCompat.active());
            report.addProperty("cap",mc.options.framerateLimit().get());
            report.addProperty("resolution",mc.getWindow().getWidth()+"x"+mc.getWindow().getHeight());
            Files.writeString(mc.gameDirectory.toPath().resolve("perf.json"),new GsonBuilder().setPrettyPrinting().create().toJson(report));
            SourceOfMystery.LOGGER.info("GEAR_PERF_OK");
            mc.stop();
            return;
        }
        var server=mc.getSingleplayerServer();
        mc.player.getInventory().selected=0;
        server.execute(()->{
            var p=server.getPlayerList().getPlayers().get(0);
            p.getInventory().selected=0;
            p.getInventory().clearContent();
            Item[] gear={ModItems.DIVINE_PUNISHMENT_SWORD.get(),ModItems.ORIGIN_DRAGON_SWORD.get(),
                    ModItems.DARK_SOURCE_SWORD.get(),ModItems.DIMENSION_BREAKER_STAFF.get(),
                    ModItems.SPIRIT_SOURCE_SWORD.get(),ModItems.MYSTERY_SWORD.get()};
            if(stage==4 || stage==10) {
                for(int k=0;k<gear.length;k++)p.getInventory().setItem(k+(stage==4?1:0),new ItemStack(gear[k]));
            } else if(stage>=5) p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(gear[switch(stage){case 7->1;case 8->2;case 9->3;default->0;}]));
            if(stage==2||stage==3||stage==6||stage==10)
                p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(ModItems.DIVINE_BLESSING_CHESTPLATE.get()));
            MysteryEnergy.setEnergyAndMax(p,stage==2?0:10000);
            p.inventoryMenu.broadcastChanges();
            applied=stage;
        });
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) throws Exception {
        if(!Boolean.getBoolean("sourceofmystery.gearPerf") || event.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.getSingleplayerServer()==null)return;
        if(++ticks==6){
            mc.options.pauseOnLostFocus=false;
            var server=mc.getSingleplayerServer();
            server.execute(()->{
                var p=server.getPlayerList().getPlayers().get(0);
                p.setNoGravity(true);p.setDeltaMovement(Vec3.ZERO);
                p.teleportTo(p.serverLevel(),.5,200,.5,180,0);
                MysteryEnergy.getPlayerData(p).putBoolean(DivineCinematic.SEEN,true);
                MysteryConfig.ENERGY_REGEN_FRACTION.set(0d);
                for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++)p.serverLevel().setBlock(new BlockPos(x,199,z),Blocks.STONE.defaultBlockState(),2);
                p.setGameMode(GameType.SURVIVAL);
                p.fallDistance=0;
            });
        }
        if(ticks==120){
            mc.setScreen(null);mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.framerateLimit().set(260);
            mc.options.enableVsync().set(false);
            mc.getToasts().clear();mc.gui.getChat().clearMessages(true);
            next(mc);
        }
        if(stage<0||stage>=NAMES.length||active||applied!=stage)return;
        if((stage==3||stage==6||stage==10)!=EnergyShieldLayer.visible(mc.player))return;
        if((stage>=5)!=!mc.player.getMainHandItem().isEmpty())return;
        if(stage==2&&mc.player.getItemBySlot(EquipmentSlot.CHEST).isEmpty())return;
        if(stage==4&&mc.player.getInventory().getItem(1).isEmpty())return;
        if(inventory())mc.setScreen(new InventoryScreen(mc.player));
        start=last=System.nanoTime();frames=0;warmPeak=firstFrame=0;active=true;
    }

    @SubscribeEvent public static void render(TickEvent.RenderTickEvent e) throws Exception {
        if(!active || e.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        long now=System.nanoTime();
        double delta=(now-last)*1e-6;
        last=now;
        if(Boolean.getBoolean("sourceofmystery.bakeIcons")){
            bakeIcons(mc);
            active=false;
            SourceOfMystery.LOGGER.info("GEAR_PERF_OK");
            mc.stop();
            return;
        }
        if(now-start<1_100_000_000L) {
            if (firstFrame==0) firstFrame=delta;
            warmPeak=Math.max(warmPeak,delta);
            return;
        }
        if(frames<samples.length){samples[frames++]=delta;return;}
        if(inventory()!=(mc.screen instanceof InventoryScreen)||!mc.player.isAlive()||GL11.glGetError()!=0)
            throw new AssertionError(NAMES[stage]+" "+mc.screen);
        Arrays.sort(samples);
        var data=new JsonObject();
        data.addProperty("p50",samples[90]);data.addProperty("p95",samples[170]);
        data.addProperty("max",samples[179]);data.addProperty("frames",frames);
        data.addProperty("firstRenderMs",firstFrame);data.addProperty("warmupPeakMs",warmPeak);
        report.add(NAMES[stage],data);
        SourceOfMystery.LOGGER.info("GEAR_SCENE {} {}",NAMES[stage],data);
        Screenshot.grab(mc.gameDirectory,NAMES[stage]+".png",mc.getMainRenderTarget(),msg->{});
        next(mc);
    }
}
