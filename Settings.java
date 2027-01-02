package com.skyverdict;

import net.minecraftforge.common.ForgeConfigSpec;

/** Настройки вида и физики (config/skyverdict-client.toml). */
public class Settings {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue QUALITY, DISTANCE, LIFETIME, ITERATIONS, TEXT_SIZE, SLOW_FACTOR, SLOW_SECONDS,
            PRESET, CROISSANT_GRAPHICS, CHOCOLATE, MENU_STYLE;
    public static final ForgeConfigSpec.BooleanValue FX, SHAKE, FLASH, SLOWMO, RIGID, VORONOI, SOFT, RAGDOLL, GRID, LIGHT,
            BLOOD, GERSTNER, FRESNEL, GPU_PARTICLES, TRIPLANAR, INTRO;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        QUALITY = b.defineInRange("quality", 1, 0, 2);
        DISTANCE = b.defineInRange("effectDistance", 256, 64, 512);
        LIFETIME = b.defineInRange("debrisSeconds", 15, 5, 60);
        ITERATIONS = b.defineInRange("verletIterations", 4, 1, 10);
        TEXT_SIZE = b.defineInRange("textSize", 1, 0, 2);
        SLOW_FACTOR = b.defineInRange("slowPercent", 25, 10, 75);
        SLOW_SECONDS = b.defineInRange("slowSeconds", 4, 1, 10);
        FX = b.define("explosionEffects", true);
        SHAKE = b.define("screenShake", true);
        FLASH = b.define("flashes", true);
        SLOWMO = b.define("slowMotion", true);
        RIGID = b.define("rigidBodies", true);
        VORONOI = b.define("voronoi", true);
        SOFT = b.define("softBodies", true);
        RAGDOLL = b.define("ragdoll", true);
        GRID = b.define("grid", false);
        LIGHT = b.define("livingLight", true);
        PRESET = b.defineInRange("preset", 0, 0, 2);
        CROISSANT_GRAPHICS = b.defineInRange("croissantGraphics", 1, 0, 2);
        CHOCOLATE = b.defineInRange("chocolatePhysics", 2, 0, 2);
        MENU_STYLE = b.comment("Меню оружия: 0 - окно в мире (VR), 1 - карточки, 2 - старое").defineInRange("menuStyle", 0, 0, 2);
        BLOOD = b.define("npcBlood", true);
        GERSTNER = b.define("gerstnerWaves", true);
        FRESNEL = b.define("fresnel", true);
        GPU_PARTICLES = b.define("gpuParticles", true);
        TRIPLANAR = b.define("triplanarTextures", true);
        INTRO = b.define("intro", true);
        SPEC = b.build();
    }
}
