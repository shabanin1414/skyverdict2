package com.skyverdict;

/** Все виды ударов. radius - радиус воронки, color - цвет катсцены. */
public enum Strike {
    SPEAR("spear", 7, 0x66CCFF),
    METEORS("meteors", 45, 0xFF7722),
    BLACK_STAR("black_star", 28, 0xAA44FF),
    COMET("comet", 20, 0x99EEFF),
    ATOMIC("atomic", 32, 0xFFCC33),
    HYDROGEN("hydrogen", 55, 0xFF4433),
    NEUTRON("neutron", 70, 0x55FF88),
    TESSERACT("tesseract", 20, 0x55DDFF),
    BLACK_HOLE("black_hole", 40, 0xFF66CC),
    SINGULARITY("singularity", 18, 0x3366FF),
    QUASAR("quasar", 48, 0x55FFEE);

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

    public boolean isBomb() {
        return this == ATOMIC || this == HYDROGEN || this == NEUTRON;
    }

    public boolean isHole() {
        return this == BLACK_STAR || this == BLACK_HOLE || this == SINGULARITY || this == QUASAR;
    }

    /** Сколько тиков дыра затягивает всё перед взрывом. */
    public int pullTicks() {
        return switch (this) {
            case SINGULARITY -> 60;
            case BLACK_HOLE -> 180;
            case QUASAR -> 240;
            default -> 100;
        };
    }

    public static Strike byIndex(int i) {
        return values()[Math.floorMod(i, values().length)];
    }
}
