package com.skyverdict.client;

import com.mojang.math.Axis;
import com.skyverdict.Settings;
import com.skyverdict.SkyVerdict;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Random;

/** Заставка после загрузки: бомба взрывает надпись, а взрыв превращается в главное меню. Клик пропускает. */
public class IntroScreen extends Screen {
    private static final String WORD = "MOJANG STUDIOS";
    private static final int HIT = 40, REVEAL = 70, END = 115;
    private static boolean shown;
    private final Screen title_;
    private int age;

    private IntroScreen(Screen title) {
        super(Component.literal("Sky Verdict"));
        this.title_ = title;
    }

    @Mod.EventBusSubscriber(modid = SkyVerdict.ID, value = Dist.CLIENT)
    public static class Hook {
        @SubscribeEvent
        public static void open(ScreenEvent.Opening e) {
            if (shown || !(e.getNewScreen() instanceof TitleScreen title)) return;
            shown = true; // один раз за запуск игры
            if (Settings.INTRO.get()) e.setNewScreen(new IntroScreen(title));
        }
    }

    @Override
    protected void init() {
        title_.init(minecraft, width, height);
    }

    @Override
    public void tick() {
        age++;
        if (age == HIT) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.GENERIC_EXPLODE, 0.8f));
        if (age == REVEAL) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_ACTIVATE, 1.2f));
        if (age >= END) onClose();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(title_);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        onClose();
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        onClose();
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        float t = age + partial, cx = width / 2f, cy = height / 2f;
        float diag = Mth.sqrt(cx * cx + cy * cy);
        if (t < REVEAL) {
            g.fill(0, 0, width, height, 0xFF07040F);
            Draw back = new Draw(g);
            back.stars(width, height, t, 3);
            back.end();
            letters(g, t, cx, cy);
            Draw d = new Draw(g);
            if (t < HIT) bomb(d, cx, -30 + (cy + 30) * (t / HIT) * (t / HIT), Math.max(1, height / 240f), t);
            else {
                float k = (t - HIT) / (REVEAL - HIT);
                d.disc(cx, cy, diag * 1.1f * k, 0xFF5A14, 0.9f);
                d.disc(cx, cy, diag * 0.8f * k, 0xFFB030, 0.9f);
                d.disc(cx, cy, diag * 0.45f * k * k, 0xFFF4D0, 1);
                Random r = new Random(9);
                for (int i = 0; i < 90; i++) {
                    float a = r.nextFloat() * Mth.TWO_PI, far = diag * (0.3f + r.nextFloat()) * Mth.sqrt(k);
                    d.line(cx + Mth.cos(a) * far * 0.8f, cy + Mth.sin(a) * far * 0.8f, cx + Mth.cos(a) * far,
                            cy + Mth.sin(a) * far, 1.5f, 0xFFE8A0, 1 - k * 0.5f);
                }
            }
            d.end();
        } else {
            title_.render(g, -1, -1, partial);
            // огонь расступается кругом из центра и открывает меню
            float k = Math.min(1, (t - REVEAL) / (END - REVEAL - 5));
            float inner = diag * 1.15f * k * k, outer = inner + diag * 0.25f, far = diag * 2.5f, alpha = 1 - k * 0.5f;
            Draw d = new Draw(g);
            for (int i = 0; i < 64; i++) {
                float a = i * Mth.TWO_PI / 64, b = (i + 1) * Mth.TWO_PI / 64;
                ring(d, cx, cy, a, b, inner, outer, 0xFFF4C0, k > 0.95f ? 0 : alpha, 0xFF7A20, alpha);
                ring(d, cx, cy, a, b, outer, far, 0xFF7A20, alpha, 0x2A0800, alpha);
            }
            d.end();
        }
        if (Settings.FLASH.get() && t >= HIT && t < HIT + 5)
            g.fill(0, 0, width, height, (int) (200 * (1 - (t - HIT) / 5)) << 24 | 0xFFFFFF);
    }

    private static void ring(Draw d, float cx, float cy, float a, float b, float r0, float r1, int c0, float a0, int c1, float a1) {
        d.v(cx + Mth.cos(a) * r0, cy + Mth.sin(a) * r0, c0, a0);
        d.v(cx + Mth.cos(a) * r1, cy + Mth.sin(a) * r1, c1, a1);
        d.v(cx + Mth.cos(b) * r1, cy + Mth.sin(b) * r1, c1, a1);
        d.v(cx + Mth.cos(b) * r0, cy + Mth.sin(b) * r0, c0, a0);
    }

    /** Надпись: до взрыва стоит на месте, потом буквы разлетаются. */
    private void letters(GuiGraphics g, float t, float cx, float cy) {
        int alpha = (int) (255 * Math.min(1, t / 15));
        if (alpha < 8) return;
        float scale = Math.min(5, width * 0.8f / font.width(WORD)), x = cx - font.width(WORD) * scale / 2;
        float blast = Math.max(0, t - HIT);
        Random r = new Random(4);
        for (char c : WORD.toCharArray()) {
            String s = String.valueOf(c);
            float w = font.width(s) * scale, mid = x + w / 2;
            float vx = (mid - cx) * 0.08f + (r.nextFloat() - 0.5f) * 8, vy = -3 - r.nextFloat() * 8, spin = (r.nextFloat() - 0.5f) * 40;
            g.pose().pushPose();
            g.pose().translate(mid + vx * blast, cy + vy * blast + 0.35f * blast * blast, 0);
            g.pose().mulPose(Axis.ZP.rotationDegrees(spin * blast));
            g.pose().scale(scale, scale, 1);
            g.drawString(font, s, -font.width(s) / 2, -4, alpha << 24 | 0xFFFFFF);
            g.pose().popPose();
            x += w;
        }
    }

    private static void bomb(Draw d, float x, float y, float s, float t) {
        d.line(x, y - 9 * s, x - 7 * s, y - 16 * s, 3 * s, 0x4A5238, 1);
        d.line(x, y - 9 * s, x + 7 * s, y - 16 * s, 3 * s, 0x4A5238, 1);
        d.disc(x, y - 4 * s, 7 * s, 0x6B7A4A, 1);
        d.disc(x, y + 1 * s, 6 * s, 0x6B7A4A, 1);
        d.disc(x - 2 * s, y - 6 * s, 2.2f * s, 0x9AAB72, 1);
        d.line(x - 6 * s, y - 1 * s, x + 6 * s, y - 1 * s, 2 * s, 0xFFCC33, 1);
        d.disc(x, y - 17 * s, (1.5f + Mth.sin(t * 2)) * s, 0xFFAA33, 1);
    }
}
