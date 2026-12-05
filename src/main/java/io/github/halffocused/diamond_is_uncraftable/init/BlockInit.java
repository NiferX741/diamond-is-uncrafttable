package io.github.halffocused.diamond_is_uncraftable.init;

import io.github.halffocused.diamond_is_uncraftable.DiamondIsUncraftable;
import io.github.halffocused.diamond_is_uncraftable.block.RokakakaBushBlock;
import io.github.halffocused.diamond_is_uncraftable.block.RokakakaBushTopBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Material;
import net.minecraft.world.level.material.MaterialColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class BlockInit {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, DiamondIsUncraftable.MOD_ID);

    public static final RegistryObject<RokakakaBushBlock> ROKAKAKA_BUSH = BLOCKS.register("rokakaka_bush",
            () -> new RokakakaBushBlock(plant()));
    public static final RegistryObject<RokakakaBushTopBlock> ROKAKAKA_BUSH_TOP = BLOCKS.register("rokakaka_bush_top",
            () -> new RokakakaBushTopBlock(plant()));

    private static BlockBehaviour.Properties plant() {
        return BlockBehaviour.Properties.of(Material.PLANT, MaterialColor.COLOR_MAGENTA)
                .noCollission()
                .instabreak()
                .sound(SoundType.SWEET_BERRY_BUSH)
                .noOcclusion();
    }
}
