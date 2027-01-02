package com.skyverdict;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(SkyVerdict.ID)
public class SkyVerdict {
    public static final String ID = "skyverdict";

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    public static final RegistryObject<Item> REMOTE = ITEMS.register("remote",
            () -> new RemoteItem(new Item.Properties().stacksTo(1).fireResistant()));

    public static final RegistryObject<Item> ANIMAL_REMOTE = ITEMS.register("animal_remote",
            () -> new AnimalRemoteItem(new Item.Properties().stacksTo(1).fireResistant()));

    public static final RegistryObject<Item> CROISSANT = ITEMS.register("croissant",
            () -> new CroissantItem(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<Item> KNIFE = ITEMS.register("knife", () -> new KnifeItem(new Item.Properties()));

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    public static final RegistryObject<EntityType<MiniCroissant>> MINI = ENTITIES.register("mini_croissant",
            () -> EntityType.Builder.<MiniCroissant>of(MiniCroissant::new, MobCategory.MISC).sized(0.7f, 0.45f).noSave()
                    .build("mini_croissant"));

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.skyverdict"))
            .icon(() -> new ItemStack(REMOTE.get()))
            .displayItems((params, out) -> {
                out.accept(REMOTE.get());
                out.accept(ANIMAL_REMOTE.get());
                out.accept(CROISSANT.get());
                out.accept(KNIFE.get());
            })
            .build());

    public static final ForgeConfigSpec CONFIG;
    public static final ForgeConfigSpec.DoubleValue RADIUS;
    public static final ForgeConfigSpec.IntValue BLOCKS_PER_TICK;

    public static final ForgeConfigSpec.BooleanValue ENABLED;
    public static final ForgeConfigSpec.BooleanValue OUTLINE, REWARDS, CROISSANT_INFECT, CROISSANT_MOBS;
    public static final ForgeConfigSpec.IntValue PARTICLES;

    public static final ForgeConfigSpec.ConfigValue<String> LANGUAGE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        RADIUS = b.comment("Множитель радиуса разрушений").defineInRange("radius", 1.0, 0.2, 2.0);
        BLOCKS_PER_TICK = b.comment("Блоков за тик (меньше = меньше лагов)").defineInRange("blocksPerTick", 15000, 1000, 100000);
        ENABLED = b.comment("Мод включён").define("enabled", true);
        LANGUAGE = b.comment("Язык мода: ru или en").define("language", "ru");
        OUTLINE = b.comment("Синяя обводка при наведении пультом для животных").define("blueOutline", true);
        PARTICLES = b.comment("Плотность частиц сервера, %").defineInRange("particles", 100, 10, 100);
        REWARDS = b.comment("Очки, комбо и ранги").define("rewards", true);
        CROISSANT_INFECT = b.comment("Круассаны заражают землю").define("croissantInfect", true);
        CROISSANT_MOBS = b.comment("Спавнить мини-круассанов").define("croissantMobs", true);
        CONFIG = b.build();
    }

    public SkyVerdict() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        TABS.register(bus);
        ENTITIES.register(bus);
        bus.addListener(this::attributes);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, CONFIG);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, Settings.SPEC);
        Net.register();
    }

    private void attributes(EntityAttributeCreationEvent e) {
        e.put(MINI.get(), Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 4).add(Attributes.MOVEMENT_SPEED, 0.25).build());
    }
}
