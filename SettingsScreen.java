package com.skyverdict.client;

import com.skyverdict.Lang;
import com.skyverdict.Settings;
import com.skyverdict.SkyVerdict;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.function.Supplier;

/**
 * Настройки. Иерархия: крупный заголовок, вкладки, строки "название - значение".
 * Всё выровнено по сетке 8 пикселей.
 */
public class SettingsScreen extends Screen {
    private static final String[] TABS = {"optimization", "explosions", "physics", "interface", "tab_croissant", "tab_blood"};
    private static final int ACCENT = 0x55AAFF;

    private final Screen parent;
    private int tab, row;
    private float time;

    public SettingsScreen(Screen parent) {
        super(Component.literal("Sky Verdict"));
        this.parent = parent;
    }

    private static float textScale() {
        return new float[]{0.8f, 1f, 1.2f}[Settings.TEXT_SIZE.get()];
    }

    private static Component word(String key) {
        return Lang.t("gui.skyverdict." + key);
    }

    private int column() {
        return Math.min(320, (width - 32) / 8 * 8);
    }

    @Override
    protected void init() {
        int w = column(), x = (width - w) / 2;
        for (int i = 0; i < TABS.length; i++) {
            int n = i;
            addRenderableWidget(new Flat(x + i % 3 * w / 3, 28 + i / 3 * 18, w / 3 - 4, 16, word(TABS[i]), null, () -> tab == n, () -> {
                tab = n;
                rebuildWidgets();
            }));
        }
        row = 0;
        switch (tab) {
            case 0 -> {
                option("preset", () -> word("preset" + Settings.PRESET.get()), () -> preset((Settings.PRESET.get() + 1) % 3));
                cycle("particles", SkyVerdict.PARTICLES, "%", 10, 30, 50, 70, 100);
                cycle("blocks", SkyVerdict.BLOCKS_PER_TICK, "", 2000, 5000, 15000, 30000, 60000);
                cycle("distance", Settings.DISTANCE, "", 64, 128, 256, 512);
                cycle("lifetime", Settings.LIFETIME, " s", 5, 10, 15, 30, 60);
            }
            case 1 -> {
                toggle("fx", Settings.FX);
                toggle("shake", Settings.SHAKE);
                toggle("flash", Settings.FLASH);
                toggle("slowmo", Settings.SLOWMO);
                cycle("slow_speed", Settings.SLOW_FACTOR, "%", 10, 25, 50, 75);
                cycle("slow_time", Settings.SLOW_SECONDS, " s", 2, 4, 6, 10);
            }
            case 2 -> {
                toggle("rigid", Settings.RIGID);
                toggle("voronoi", Settings.VORONOI);
                toggle("soft", Settings.SOFT);
                toggle("ragdoll", Settings.RAGDOLL);
                cycle("verlet", Settings.ITERATIONS, "", 1, 2, 4, 8);
            }
            case 4 -> {
                toggle("infect", SkyVerdict.CROISSANT_INFECT);
                toggle("mobs", SkyVerdict.CROISSANT_MOBS);
                option("croissant_gfx", () -> word("level" + Settings.CROISSANT_GRAPHICS.get()),
                        () -> set(Settings.CROISSANT_GRAPHICS, (Settings.CROISSANT_GRAPHICS.get() + 1) % 3));
                option("choco", () -> word("choco" + Settings.CHOCOLATE.get()),
                        () -> set(Settings.CHOCOLATE, (Settings.CHOCOLATE.get() + 1) % 3));
            }
            case 5 -> {
                toggle("blood", Settings.BLOOD);
                toggle("gerstner", Settings.GERSTNER);
                toggle("fresnel", Settings.FRESNEL);
                toggle("gpu", Settings.GPU_PARTICLES);
                toggle("triplanar", Settings.TRIPLANAR);
            }
            default -> {
                option("text_size", () -> word("size" + Settings.TEXT_SIZE.get()),
                        () -> set(Settings.TEXT_SIZE, (Settings.TEXT_SIZE.get() + 1) % 3));
                toggle("grid", Settings.GRID);
                toggle("light", Settings.LIGHT);
                toggle("outline", SkyVerdict.OUTLINE);
                toggle("rewards", SkyVerdict.REWARDS);
                option("menu_style", () -> word("menu" + Settings.MENU_STYLE.get()),
                        () -> set(Settings.MENU_STYLE, (Settings.MENU_STYLE.get() + 1) % 3));
                toggle("intro", Settings.INTRO);
            }
        }
        addRenderableWidget(new Flat((width - 160) / 2, height - 28, 160, 20, word("back"), null, () -> false, this::onClose));
    }

    /** Один переключатель на все настройки графики: 0 - NORMAL, 1 - EASY, 2 - MAX. */
    private static void preset(int p) {
        set(Settings.PRESET, p);
        set(Settings.QUALITY, new int[]{1, 0, 2}[p]);
        set(Settings.ITERATIONS, new int[]{4, 2, 8}[p]);
        set(Settings.LIFETIME, new int[]{15, 8, 40}[p]);
        set(Settings.DISTANCE, new int[]{256, 128, 512}[p]);
        set(Settings.CROISSANT_GRAPHICS, new int[]{1, 0, 2}[p]);
        set(Settings.CHOCOLATE, new int[]{2, 1, 2}[p]);
        set(SkyVerdict.PARTICLES, new int[]{70, 30, 100}[p]);
        set(SkyVerdict.BLOCKS_PER_TICK, new int[]{15000, 5000, 30000}[p]);
        set(Settings.FX, true);
        set(Settings.RIGID, true);
        set(Settings.RAGDOLL, true);
        set(Settings.SOFT, p != 1);
        set(Settings.SLOWMO, p != 1);
        set(Settings.LIGHT, p != 1);
        set(Settings.GERSTNER, p != 1);
        set(Settings.FRESNEL, p != 1);
        set(Settings.GPU_PARTICLES, p != 1);
        set(Settings.TRIPLANAR, p != 1);
    }

    private static <T> void set(ForgeConfigSpec.ConfigValue<T> value, T next) {
        value.set(next);
        value.save();
    }

    private void option(String key, Supplier<Component> value, Runnable click) {
        int w = column(), step = Math.min(24, (height - 100) / 7);
        addRenderableWidget(new Flat((width - w) / 2, 68 + row++ * step, w, step - 4, word(key), value, () -> false, () -> {
            click.run();
            rebuildWidgets();
        }));
    }

    private void toggle(String key, ForgeConfigSpec.BooleanValue v) {
        option(key, () -> word(v.get() ? "on" : "off"), () -> set(v, !v.get()));
    }

    private void cycle(String key, ForgeConfigSpec.IntValue v, String unit, int... steps) {
        option(key, () -> Component.literal(v.get() + unit), () -> {
            int next = steps[0];
            for (int s : steps)
                if (s > v.get()) {
                    next = s;
                    break;
                }
            set(v, next);
        });
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void tick() {
        time++;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        background(g, width, height, mouseX, mouseY, time + partial);
        float big = 2 * Math.min(1, textScale());
        g.pose().pushPose();
        g.pose().translate(width / 2f, 8, 0);
        g.pose().scale(big, big, 1);
        g.drawCenteredString(font, word("settings"), 0, 0, 0xFFFFFF);
        g.pose().popPose();
        super.render(g, mouseX, mouseY, partial);
    }

    /** Картинка на весь экран: небо, звёзды, чёрная дыра, горы и живой свет за курсором. */
    static void background(GuiGraphics g, int width, int height, int mouseX, int mouseY, float t) {
        g.fillGradient(0, 0, width, height, 0xFF05061A, 0xFF1C0F38);
        Draw d = new Draw(g);
        d.stars(width, height, Settings.LIGHT.get() ? t : 0, 5);
        float lt = Settings.LIGHT.get() ? t : 0;
        d.blackHole(width * 0.84f, height * 0.2f, height * 0.07f, lt, 0.3f, 0xAA44FF);
        if (Settings.LIGHT.get()) {
            light(d, width * (0.25f + 0.1f * Mth.sin(t * 0.02f)), height * 0.6f, height * 0.5f, 0x2255CC);
            light(d, width * (0.75f + 0.1f * Mth.cos(t * 0.017f)), height * 0.8f, height * 0.45f, 0xCC4488);
            light(d, mouseX, mouseY, height * 0.22f, 0x66AAFF);
        }
        for (int layer = 0; layer < 2; layer++) {
            int color = layer == 0 ? 0x161030 : 0x08060F;
            float base = height * (layer == 0 ? 0.82f : 0.9f);
            for (int i = 0; i < width; i += 8) {
                float y0 = base + Mth.sin(i * 0.021f + layer * 3) * height * 0.05f + Mth.sin(i * 0.057f) * height * 0.025f;
                float y1 = base + Mth.sin((i + 8) * 0.021f + layer * 3) * height * 0.05f + Mth.sin((i + 8) * 0.057f) * height * 0.025f;
                d.v(i, y0, color, 1);
                d.v(i, height, color, 1);
                d.v(i + 8, height, color, 1);
                d.v(i + 8, y1, color, 1);
            }
        }
        d.end();
        if (Settings.GRID.get()) {
            for (int x = width / 2 % 8; x < width; x += 8) g.fill(x, 0, x + 1, height, 0x18FFFFFF);
            for (int y = 0; y < height; y += 8) g.fill(0, y, width, y + 1, 0x18FFFFFF);
        }
    }

    /** Мягкое пятно света: яркий центр, прозрачные края. */
    private static void light(Draw d, float cx, float cy, float r, int color) {
        for (int i = 0; i < 24; i++) {
            float a = i * Mth.TWO_PI / 24, b = (i + 1) * Mth.TWO_PI / 24;
            d.v(cx, cy, color, 0.28f);
            d.v(cx + Mth.cos(a) * r, cy + Mth.sin(a) * r, color, 0);
            d.v(cx + Mth.cos(b) * r, cy + Mth.sin(b) * r, color, 0);
            d.v(cx, cy, color, 0.28f);
        }
    }

    /** Плоская кнопка со своим размером шрифта. */
    static class Flat extends AbstractButton {
        private final Supplier<Component> value;
        private final Supplier<Boolean> active_;
        private final Runnable click;

        Flat(int x, int y, int w, int h, Component label, Supplier<Component> value, Supplier<Boolean> selected, Runnable click) {
            super(x, y, w, h, label);
            this.value = value;
            this.active_ = selected;
            this.click = click;
        }

        @Override
        public void onPress() {
            click.run();
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
            boolean hot = isHoveredOrFocused(), selected = active_.get();
            g.fill(getX(), getY(), getX() + width, getY() + height, selected ? 0xCC1D4A80 : hot ? 0xB0303060 : 0x90000000);
            if (hot || selected) g.fill(getX(), getY() + height - 1, getX() + width, getY() + height, 0xFF000000 | ACCENT);
            var font = Minecraft.getInstance().font;
            float scale = textScale();
            int right = value == null ? 0 : font.width(value.get()) + 8;
            int room = width - 16 - (int) (right * scale);
            float labelScale = Math.min(scale, room / (float) Math.max(1, font.width(getMessage())));
            if (value == null) {
                text(g, getMessage(), getX() + (width - font.width(getMessage()) * labelScale) / 2, labelScale, 0xFFFFFF);
            } else {
                text(g, getMessage(), getX() + 8, labelScale, 0xDDDDEE);
                text(g, value.get(), getX() + width - 8 - font.width(value.get()) * scale, scale, ACCENT);
            }
        }

        private void text(GuiGraphics g, Component c, float x, float scale, int color) {
            g.pose().pushPose();
            g.pose().translate(x, getY() + (height - 8 * scale) / 2, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(Minecraft.getInstance().font, c, 0, 0, color);
            g.pose().popPose();
        }

        @Override
        public void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
}
