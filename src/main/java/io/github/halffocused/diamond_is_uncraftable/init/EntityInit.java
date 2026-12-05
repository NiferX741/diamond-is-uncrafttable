package io.github.halffocused.diamond_is_uncraftable.init;

import io.github.halffocused.diamond_is_uncraftable.DiamondIsUncraftable;
import io.github.halffocused.diamond_is_uncraftable.entity.StandArrowEntity;
import io.github.halffocused.diamond_is_uncraftable.entity.stand.*;
import io.github.halffocused.diamond_is_uncraftable.entity.stand.attack.*;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

public class EntityInit {
    public static DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(ForgeRegistries.ENTITIES, DiamondIsUncraftable.MOD_ID);

    public static final RegistryObject<EntityType<KingCrimsonEntity>> KING_CRIMSON = ENTITY_TYPES
            .register("king_crimson",
                    () -> EntityType.Builder.of(KingCrimsonEntity::new, MobCategory.CREATURE)
                            .noSummon().sized(1.2f, 2.7f)
                            .build(new ResourceLocation(DiamondIsUncraftable.MOD_ID, "king_crimson").toString()));

    public static final RegistryObject<EntityType<KillerQueenEntity>> KILLER_QUEEN = ENTITY_TYPES
            .register("killer_queen",
                    () -> EntityType.Builder.of(KillerQueenEntity::new, MobCategory.CREATURE)
                            .noSummon().sized(1.2f, 2.7f)
                            .build(new ResourceLocation(DiamondIsUncraftable.MOD_ID, "killer_queen").toString()));

    public static final RegistryObject<EntityType<KillerQueenBitesTheDustEntity>> KILLER_QUEEN_BTD = ENTITY_TYPES
            .register("killer_queen_btd",
                    () -> EntityType.Builder.of(KillerQueenBitesTheDustEntity::new, MobCategory.CREATURE)
                            .noSummon().sized(1.2f, 2.7f)
                            .build(new ResourceLocation(DiamondIsUncraftable.MOD_ID, "killer_queen_btd").toString()));

    public static final RegistryObject<EntityType<PurpleHazeEntity>> PURPLE_HAZE = ENTITY_TYPES
            .register("purple_haze",
                    () -> EntityType.Builder.of(PurpleHazeEntity::new, MobCategory.CREATURE)
                            .noSummon().sized(0.9f, 2.0f)
                            .build(new ResourceLocation(DiamondIsUncraftable.MOD_ID, "purple_haze").toString()));

    public static final RegistryObject<EntityType<TheWorldEntity>> THE_WORLD = ENTITY_TYPES
            .register("the_world",
                    () -> EntityType.Builder.of(TheWorldEntity::new, MobCategory.CREATURE)
                            .noSummon().sized(1.2f, 2.7f)
                            .build(new ResourceLocation(DiamondIsUncraftable.MOD_ID, "the_world").toString()));

    public static final RegistryObject<EntityType<StarPlatinumEntity>> STAR_PLATINUM = ENTITY_TYPES
            .register("star_platinum",
                    () -> EntityType.Builder.of(StarPlatinumEntity::new, MobCategory.CREATURE)
                            .noSummon().sized(0.9f, 2.0f)
                            .build(new ResourceLocation(DiamondIsUncraftable.MOD_ID, "star_platinum").toString()));

    public static final RegistryObject<EntityType<WhitesnakeEntity>> WHITESNAKE = ENTITY_TYPES
            .register("whitesnake",
                    () -> EntityType.Builder.of(WhitesnakeEntity::new, MobCategory.CREATURE)
                            .noSummon().sized(0.9f, 2.0f)
                            .build(new ResourceLocation(DiamondIsUncraftable.MOD_ID, "whitesnake").toString()));

    public static final RegistryObject<EntityType<SilverChariotEntity>> SILVER_CHARIOT = ENTITY_TYPES
            .register("silver_chariot",
                    () -> EntityType.Builder.of(SilverChariotEntity::new, MobCategory.CREATURE)
                            .noSummon().sized(1.2f, 2.7f)
                            .build(new ResourceLocation(DiamondIsUncraftable.MOD_ID, "silver_chariot").toString()));

    public static final RegistryObject<EntityType<SilverChariotSwordEntity>> SILVER_CHARIOT_SWORD = ENTITY_TYPES
            .register("silver_chariot_sword",
                    () -> EntityType.Builder.<SilverChariotSwordEntity>of(SilverChariotSwordEntity::new, MobCategory.MISC)
                            .noSummon().sized(0.3f, 0.2f)
                            .build(new ResourceLocation(DiamondIsUncraftable.MOD_ID, "silver_chariot_sword").toString()));

    public static final RegistryObject<EntityType<SheerHeartAttackEntity>> SHEER_HEART_ATTACK = ENTITY_TYPES
            .register("sheer_heart_attack",
                    () -> EntityType.Builder.<SheerHeartAttackEntity>of(SheerHeartAttackEntity::new, MobCategory.MISC)
                            .noSummon().sized(0.3f, 0.2f)
                            .build(new ResourceLocation(DiamondIsUncraftable.MOD_ID, "sheer_heart_attack").toString()));

    public static final RegistryObject<EntityType<StandArrowEntity>> STAND_ARROW = ENTITY_TYPES
            .register("stand_arrow",
                    () -> EntityType.Builder.<StandArrowEntity>of(StandArrowEntity::new, MobCategory.MISC)
                            .noSummon().sized(0.5f, 0.5f)
                            .build(new ResourceLocation(DiamondIsUncraftable.MOD_ID, "stand_arrow").toString()));

    public static final RegistryObject<EntityType<EmeraldSplashEntity>> EMERALD_SPLASH = ENTITY_TYPES
            .register("emerald_splash",
                    () -> EntityType.Builder.<EmeraldSplashEntity>of(EmeraldSplashEntity::new, MobCategory.MISC)
                            .noSummon().sized(0.2f, 0.2f)
                            .build(new ResourceLocation(DiamondIsUncraftable.MOD_ID, "emerald_splash").toString()));

    public static final RegistryObject<EntityType<StickyFingersEntity>> STICKY_FINGERS = ENTITY_TYPES
            .register("sticky_fingers",
                    () -> EntityType.Builder.of(StickyFingersEntity::new, MobCategory.CREATURE)
                            .noSummon().sized(1.2f, 2.7f)
                            .build(new ResourceLocation(DiamondIsUncraftable.MOD_ID, "sticky_fingers").toString()));
}