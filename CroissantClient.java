package com.skyverdict.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.skyverdict.CroissantItem;
import com.skyverdict.MiniCroissant;
import com.skyverdict.SkyVerdict;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.List;

@Mod.EventBusSubscriber(modid = SkyVerdict.ID, value = Dist.CLIENT)
public class CroissantClient {
    /** E с круассаном в руке открывает его меню; Shift+E - обычный инвентарь. */
    @SubscribeEvent
    public static void open(ScreenEvent.Opening e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getCurrentScreen() != null || !(e.getNewScreen() instanceof InventoryScreen) || mc.player == null) return;
        if (mc.player.getMainHandItem().getItem() instanceof CroissantItem && !mc.player.isShiftKeyDown())
            e.setNewScreen(new CroissantScreen());
    }

    @SubscribeEvent
    public static void hideHud(RenderGuiOverlayEvent.Pre e) {
        if (Minecraft.getInstance().screen instanceof CroissantScreen) e.setCanceled(true);
    }

    @Mod.EventBusSubscriber(modid = SkyVerdict.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Setup {
        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(SkyVerdict.MINI.get(), Renderer::new);
        }
    }

    static class Renderer extends EntityRenderer<MiniCroissant> {
        private static final ResourceLocation WHITE = new ResourceLocation(SkyVerdict.ID, "textures/entity/white.png");
        private static final List<CroissantMesh.Quad> MESH = CroissantMesh.build(-1, 1, 14, 8);

        Renderer(EntityRendererProvider.Context ctx) {
            super(ctx);
            shadowRadius = 0.35f;
        }

        @Override
        public ResourceLocation getTextureLocation(MiniCroissant e) {
            return WHITE;
        }

        @Override
        public void render(MiniCroissant e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            float t = e.tickCount + partial;
            pose.pushPose();
            pose.translate(0, 0.2 + Math.abs(Mth.sin(t * 0.35f)) * 0.07, 0);
            Matrix4f m = pose.last().pose();
            Matrix3f n = pose.last().normal();
            VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
            double turn = -yaw * Math.PI / 180;
            for (CroissantMesh.Quad q : MESH) {
                int c = q.color();
                for (double[] p : q.p()) {
                    double[] r = CroissantMesh.turn(p, turn, 0);
                    out.vertex(m, (float) r[0] * 0.33f, (float) r[1] * 0.33f, (float) r[2] * 0.33f)
                            .color((c >> 16) & 255, (c >> 8) & 255, c & 255, 255).uv(0.5f, 0.5f)
                            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 1, 0).endVertex();
                }
            }
            pose.popPose();
            super.render(e, yaw, partial, pose, buffers, light);
        }
    }
}
