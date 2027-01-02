package com.skyverdict.client;

import com.skyverdict.Lang;
import com.skyverdict.Net;
import com.skyverdict.Settings;
import com.skyverdict.Strike;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/** Меню выбора оружия: список слева, 3D-модель и описание справа. */
public class WeaponScreen extends Screen {
    private Strike selected;
    private float time;
    private final List<SettingsScreen.Flat> cards = new ArrayList<>();

    public WeaponScreen(Strike current) {
        super(Lang.t("gui.skyverdict.title"));
        selected = current;
    }

    @Override
    protected void init() {
        if (Settings.MENU_STYLE.get() == 1) {
            floating();
            return;
        }
        int y = 30;
        int step = step();
        for (Strike s : Strike.values()) {
            addRenderableWidget(Button.builder(Lang.t("strike.skyverdict." + s.id), b -> selected = s)
                    .bounds(12, y, 130, step - 2).build());
            y += step;
        }
        addRenderableWidget(Button.builder(Lang.t("gui.skyverdict.select"), b -> {
            Net.select(selected.ordinal());
            onClose();
        }).bounds(width - 142, height - 28, 130, 20).build());
    }

    /** Новое меню: карточки двумя столбцами висят в воздухе вокруг модели. */
    private void floating() {
        cards.clear();
        Strike[] all = Strike.values();
        int rows = (all.length + 1) / 2, step = Math.min(28, (height - 72) / rows), w = Math.min(120, width / 3 - 8);
        for (int i = 0; i < all.length; i++) {
            Strike s = all[i];
            int x = i < rows ? 12 : width - 12 - w;
            var card = new SettingsScreen.Flat(x, 28 + i % rows * step, w, step - 4, Lang.t("strike.skyverdict." + s.id),
                    null, () -> selected == s, () -> selected = s);
            cards.add(card);
            addRenderableWidget(card);
        }
        addRenderableWidget(new SettingsScreen.Flat(width / 2 - 60, height - 28, 120, 20, Lang.t("gui.skyverdict.select"),
                null, () -> false, () -> {
            Net.select(selected.ordinal());
            onClose();
        }));
    }

    private int step() {
        return Math.min(23, (height - 36) / Strike.values().length);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        time++;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        float t = time + partial;
        if (!cards.isEmpty()) {
            SettingsScreen.background(g, width, height, mouseX, mouseY, t);
            float mid = width / 2f, up = height * 0.42f + Mth.sin(t * 0.06f) * 4;
            Draw d = new Draw(g);
            d.blackHole(mid, up, height * 0.12f, t, 0.3f, selected.color);
            Models.build(selected, t, 1, false).draw(d, mid, up, height * 0.1f);
            d.end();
            for (int i = 0; i < cards.size(); i++)
                cards.get(i).setY(28 + i % ((cards.size() + 1) / 2) * Math.min(28, (height - 72) / ((cards.size() + 1) / 2))
                        + Math.round(Mth.sin(t * 0.08f + i) * 2));
            g.drawCenteredString(font, title, width / 2, 10, 0xFFFFFF);
            g.drawCenteredString(font, Lang.t("strike.skyverdict." + selected.id), width / 2, height - 52, 0xFF000000 | selected.color);
            g.drawCenteredString(font, Lang.t("desc.skyverdict." + selected.id), width / 2, height - 40, 0xCCCCCC);
            super.render(g, mouseX, mouseY, partial);
            return;
        }
        float cx = (150 + width) / 2f, cy = height * 0.45f;
        g.fill(0, 0, width, height, 0xFF02020A);
        Draw d = new Draw(g);
        d.stars(width, height, t, 3);
        d.blackHole(cx, cy, height * 0.13f, t, 0.3f, selected.color);
        Models.build(selected, t, 1, false).draw(d, cx, cy, height * 0.11f);
        d.end();

        g.fill(6, 24, 148, 30 + step() * Strike.values().length, 0x90000000);
        g.drawCenteredString(font, title, width / 2, 10, 0xFFFFFF);
        g.drawCenteredString(font, Lang.t("strike.skyverdict." + selected.id),
                (int) cx, height - 52, 0xFF000000 | selected.color);
        g.drawCenteredString(font, Lang.t("desc.skyverdict." + selected.id),
                (int) cx, height - 40, 0xCCCCCC);
        super.render(g, mouseX, mouseY, partial);
    }
}
