package io.github.halffocused.diamond_is_uncraftable.world;

import com.mojang.serialization.Codec;
import io.github.halffocused.diamond_is_uncraftable.block.RokakakaBushBlock;
import io.github.halffocused.diamond_is_uncraftable.block.RokakakaBushTopBlock;
import io.github.halffocused.diamond_is_uncraftable.init.BlockInit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.Random;

/** A small patch of full Rokakaka bushes on grass or dirt. */
public class RokakakaBushFeature extends Feature<NoneFeatureConfiguration> {
    public RokakakaBushFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        Random random = context.random();
        BlockPos origin = context.origin();
        boolean placed = false;
        for (int attempt = 0; attempt < 4; attempt++) {
            BlockPos start = origin.offset(random.nextInt(7) - random.nextInt(7), 0, random.nextInt(7) - random.nextInt(7));
            if (placeColumn(level, start, random)) {
                placed = true;
            }
        }
        return placed;
    }

    private boolean placeColumn(WorldGenLevel level, BlockPos start, Random random) {
        BlockPos.MutableBlockPos pos = start.mutable();
        for (int step = 0; step < 16 && pos.getY() > level.getMinBuildHeight() + 2; step++) {
            if (plant(level, pos, random)) {
                return true;
            }
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.DIRT)) {
                return plant(level, pos.above(), random);
            }
            if (!state.isAir() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS) && !state.getMaterial().isReplaceable()) {
                return false;
            }
            pos.move(Direction.DOWN);
        }
        return false;
    }

    private boolean plant(WorldGenLevel level, BlockPos pos, Random random) {
        if (!isOpen(level, pos) || !isOpen(level, pos.above())) {
            return false;
        }
        if (!level.getBlockState(pos.below()).is(BlockTags.DIRT)) {
            return false;
        }
        int age = random.nextInt(4) == 0 ? 2 : RokakakaBushBlock.MAX_AGE;
        level.setBlock(pos, BlockInit.ROKAKAKA_BUSH.get().defaultBlockState().setValue(RokakakaBushBlock.AGE, age), 2);
        level.setBlock(pos.above(), BlockInit.ROKAKAKA_BUSH_TOP.get().defaultBlockState().setValue(RokakakaBushTopBlock.BERRIES, age == RokakakaBushBlock.MAX_AGE), 2);
        return true;
    }

    private static boolean isOpen(WorldGenLevel level, BlockPos pos) {
        return level.getBlockState(pos).isAir() && level.getFluidState(pos).isEmpty();
    }
}
