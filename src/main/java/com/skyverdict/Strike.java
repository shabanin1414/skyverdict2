package com.skyverdict;

/** Все виды ударов. radius - радиус воронки, color - цвет катсцены. */
public enum Strike {
    SPEAR("spear", 7, 0x66CCFF),
    METEORS("meteors", 45, 0xFF7722),
    BLACK_STAR("black_star", 28, 0xAA44FF),
    COMET("comet", 20, 0x99EEFF),
    ATOMIC("atomic", 32, 0xFFCC33),
    HYDROGEN("hydrogen", 55, 0xFF4433),
    NEUTRON("neutron", 70, 0x55FF88);

    /** Длина катсцены в тиках (20 тиков = 1 секунда). */
    public static final int CUTSCENE = 220;

    public final String id;
    public final int radius;
    public final int color;

    Strike(String id, int radius, int color) {
        this.id = id;
        this.radius = radius;
        this.color = color;
    }

    public static Strike byIndex(int i) {
        return values()[Math.floorMod(i, values().length)];
    }
}
