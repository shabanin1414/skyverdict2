package com.skyverdict.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.skyverdict.AnimalRemoteItem;
import com.skyverdict.Net;
import com.skyverdict.RemoteItem;
import com.skyverdict.SkyVerdict;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import org.lwjgl.glfw.GLFW;
import com.skyverdict.Strike;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Кнопка "Мод: ДА/НЕТ", открытие меню оружия и 3D-оружие, падающее в мире. */
@Mod.EventBusSubscriber(modid = SkyVerdict.ID, value = Dist.CLIENT)
public class ClientExtras {
    static final KeyMapping WEAPONS = new KeyMapping("key.skyverdict.weapons", GLFW.GLFW_KEY_G, "itemGroup.skyverdict");

    @Mod.EventBusSubscriber(modid = SkyVerdict.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Keys {
        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent e) {
            e.register(WEAPONS);
        }
    }

    @SubscribeEvent
    public static void keys(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;
        ItemStack stack = mc.player.getMainHandItem();
        while (WEAPONS.consumeClick())
            if (stack.getItem() instanceof RemoteItem) openWeapons(RemoteItem.mode(stack));
        // F (смена рук) с пультом для животных помечает цель вместо обычного действия
        if (stack.getItem() instanceof AnimalRemoteItem)
            while (mc.options.keySwapOffhand.consumeClick()) Net.mark();
    }

    @SubscribeEvent
    public static void addButton(ScreenEvent.Init.Post e) {
        if (!(e.getScreen() instanceof TitleScreen) && !(e.getScreen() instanceof PauseScreen)) return;
        e.addListener(Button.builder(Component.literal("\u22EE"),
                b -> Minecraft.getInstance().setScreen(new MenuScreen(e.getScreen())))
                .bounds(6, 6, 20, 20).build());
    }

    @SubscribeEvent
    public static void renderWorld(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Vec3 target = Cutscene.target();
        if (target == null) return;
        float t = Cutscene.age + e.getPartialTick();
        if (t < Cutscene.SPACE_END || t >= Strike.CUTSCENE) return;
        float k = (t - Cutscene.SPACE_END) / (Strike.CUTSCENE - Cutscene.SPACE_END);
        Strike s = Cutscene.strike;
        Scene scene = Models.falling(s, t);
        Vec3 cam = e.getCamera().getPosition();
        float size = Mth.clamp(s.radius * 0.25f, 4, 10);

        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        pose.translate(target.x - cam.x, target.y + 60 * (1 - k * k) + 2 - cam.y, target.z - cam.z);
        Matrix4f m = pose.last().pose();
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Scene.Face f : scene.faces) {
            float[] v = f.v();
            int c = f.color();
            for (int i = 0; i < 4; i++)
                buf.vertex(m, v[i * 3] * size, v[i * 3 + 1] * size, v[i * 3 + 2] * size)
                        .color((c >> 16) & 255, (c >> 8) & 255, c & 255, 255)
                        .endVertex();
        }
        BufferUploader.drawWithShader(buf.end());
        RenderSystem.enableCull();
        pose.popPose();
    }

    private static void openWeapons(Strike selected) {
        if (com.skyverdict.Settings.MENU_STYLE.get() == 0) Hologram.toggle(selected);
        else net.minecraft.client.Minecraft.getInstance().setScreen(new WeaponScreen(selected));
    }
}
