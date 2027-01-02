package com.skyverdict.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import com.skyverdict.SkyVerdict;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;
import java.util.function.Consumer;

/** Свои шейдеры. Если какой-то не загрузился, эффект рисуется упрощённо, а игра не падает. */
@Mod.EventBusSubscriber(modid = SkyVerdict.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class Shaders {
    static ShaderInstance pool, drops, triplanar;

    @SubscribeEvent
    public static void register(RegisterShadersEvent e) {
        pool = drops = triplanar = null;
        load(e, "blood_pool", DefaultVertexFormat.POSITION, s -> pool = s);
        load(e, "blood_drops", DefaultVertexFormat.POSITION_COLOR_TEX, s -> drops = s);
        load(e, "triplanar", DefaultVertexFormat.NEW_ENTITY, s -> triplanar = s);
    }

    private static void load(RegisterShadersEvent e, String name, VertexFormat format, Consumer<ShaderInstance> set) {
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), new ResourceLocation(SkyVerdict.ID, name), format), set);
        } catch (IOException | RuntimeException ex) {
            LogUtils.getLogger().error("Sky Verdict: shader {} failed to load, using the simple effect", name, ex);
        }
    }
}
