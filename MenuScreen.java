package com.skyverdict.client;

import com.skyverdict.Lang;
import com.skyverdict.SkyVerdict;
import net.minecraft.Util;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Меню мода (кнопка с тремя точками). */
public class MenuScreen extends Screen {
    private final Screen parent;
    private float time;

    public MenuScreen(Screen parent) {
        super(Component.literal("Sky Verdict"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = width / 2 - 100, y = height / 2 - 30;
        addRenderableWidget(Button.builder(Lang.t(SkyVerdict.ENABLED.get() ? "gui.skyverdict.mod_on" : "gui.skyverdict.mod_off"), b -> {
            SkyVerdict.ENABLED.set(!SkyVerdict.ENABLED.get());
            SkyVerdict.ENABLED.save();
            rebuildWidgets();
        }).bounds(x, y, 200, 20).build());
        addRenderableWidget(Button.builder(Lang.t("gui.skyverdict.language"), b -> {
            SkyVerdict.LANGUAGE.set(SkyVerdict.LANGUAGE.get().equals("ru") ? "en" : "ru");
            SkyVerdict.LANGUAGE.save();
            rebuildWidgets();
        }).bounds(x, y + 26, 200, 20).build());
        addRenderableWidget(Button.builder(Lang.t("gui.skyverdict.back"), b -> onClose())
                .bounds(x, y + 102, 200, 20).build());
        addRenderableWidget(Button.builder(Lang.t("gui.skyverdict.settings"), b -> minecraft.setScreen(new SettingsScreen(this)))
                .bounds(x, y + 52, 200, 20).build());
        addRenderableWidget(Button.builder(Lang.t("gui.skyverdict.site"), b -> openSite())
                .bounds(x, y + 76, 200, 20).build());
    }

    private void openSite() {
        String url = "https://www.curseforge.com/minecraft/mc-mods/skyverdict";
        minecraft.setScreen(new ConfirmLinkScreen(yes -> {
            if (yes) Util.getPlatform().openUri(url);
            minecraft.setScreen(this);
        }, url, true));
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
        g.fill(0, 0, width, height, 0xFF02020A);
        Draw d = new Draw(g);
        d.stars(width, height, time + partial, 3);
        d.blackHole(width / 2f, height * 0.2f, height * 0.07f, time + partial, 0.3f, 0xAA44FF);
        d.end();
        g.drawCenteredString(font, Lang.t("itemGroup.skyverdict"), width / 2, height / 2 - 48, 0xFFFFFF);
        g.drawCenteredString(font, Lang.t("gui.skyverdict.developer"), width / 2, height / 2 + 98, 0xFFCC55);
        super.render(g, mouseX, mouseY, partial);
    }
}
