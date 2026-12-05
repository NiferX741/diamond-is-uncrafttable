package io.github.halffocused.diamond_is_uncraftable.init;

import io.github.halffocused.diamond_is_uncraftable.DiamondIsUncraftable;
import io.github.halffocused.diamond_is_uncraftable.world.RokakakaBushFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class FeatureInit {
    public static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(ForgeRegistries.FEATURES, DiamondIsUncraftable.MOD_ID);

    public static final RegistryObject<Feature<NoneFeatureConfiguration>> ROKAKAKA_BUSH = FEATURES.register("rokakaka_bush",
            () -> new RokakakaBushFeature(NoneFeatureConfiguration.CODEC));
}
