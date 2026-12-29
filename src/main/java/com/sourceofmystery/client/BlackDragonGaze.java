package com.sourceofmystery.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.io.IOException;

@Mod.EventBusSubscriber(modid="sourceofmystery",bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class BlackDragonGaze {
    private static final ResourceLocation PORTRAIT=BlackDragonRig.asset("abyss.png");
    private static ShaderInstance gaze;

    @SubscribeEvent public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                new ResourceLocation("sourceofmystery","dragon_storm"),DefaultVertexFormat.POSITION),shader->BlackDragonStorm.shader=shader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                new ResourceLocation("sourceofmystery","dragon_pressure"),DefaultVertexFormat.POSITION),shader->BlackDragonPressure.shader=shader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                new ResourceLocation("sourceofmystery","dragon_gaze"),DefaultVertexFormat.POSITION),shader->gaze=shader);
    }

    static void render(GuiGraphics g,float ticks,int w,int h){
        if(gaze==null)return;
        g.flush();
        var old=RenderSystem.getShader();
        int oldTexture=RenderSystem.getShaderTexture(0);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        try {
            RenderSystem.setShader(()->gaze);
            RenderSystem.setShaderTexture(0,PORTRAIT);
            gaze.safeGetUniform("Lens").set(ticks/20f,(float)w/h,(float)net.minecraft.client.Minecraft.getInstance().options.screenEffectScale().get().doubleValue());
            var v=Tesselator.getInstance().getBuilder();
            v.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
            v.vertex(-1,-1,0).endVertex(); v.vertex(1,-1,0).endVertex();
            v.vertex(1,1,0).endVertex(); v.vertex(-1,1,0).endVertex();
            BufferUploader.drawWithShader(v.end());
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.setShaderTexture(0,oldTexture);
            RenderSystem.setShader(()->old);
        }
    }
}
