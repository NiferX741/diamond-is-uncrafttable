package io.github.halffocused.diamond_is_uncraftable.block;

import io.github.halffocused.diamond_is_uncraftable.init.BlockInit;
import io.github.halffocused.diamond_is_uncraftable.init.ItemInit;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.ForgeHooks;

import java.util.Random;

/**
 * Two-block berry bush. Ages 0 and 1 stay small. Ages 2 and 3 fill the block above.
 * A ripe bush drops Rokakaka and stays large so it can fruit again.
 */
public class RokakakaBushBlock extends BushBlock implements BonemealableBlock {
    public static final int MAX_AGE = 3;
    public static final IntegerProperty AGE = BlockStateProperties.AGE_3;
    private static final VoxelShape SAPLING = Block.box(4.0D, 0.0D, 4.0D, 12.0D, 8.0D, 12.0D);
    private static final VoxelShape GROWING = Block.box(2.0D, 0.0D, 2.0D, 14.0D, 16.0D, 14.0D);
    private static final VoxelShape FULL = Block.box(1.0D, 0.0D, 1.0D, 15.0D, 16.0D, 15.0D);

    public RokakakaBushBlock(Properties properties) {
        super(properties.randomTicks());
        registerDefaultState(stateDefinition.any().setValue(AGE, 0));
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return new ItemStack(ItemInit.ROKAKAKA.get());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int age = state.getValue(AGE);
        if (age == 0) {
            return SAPLING;
        }
        return age < 2 ? GROWING : FULL;
    }

    @Override
    public OffsetType getOffsetType() {
        return OffsetType.NONE;
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return state.is(BlockTags.DIRT) || state.is(Blocks.FARMLAND);
    }

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return state.getValue(AGE) < MAX_AGE;
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, Random random) {
        int age = state.getValue(AGE);
        if (age >= MAX_AGE || level.getRawBrightness(pos.above(), 0) < 9) {
            return;
        }
        if (!canGrowUp(level, pos, age + 1)) {
            return;
        }
        if (ForgeHooks.onCropsGrowPre(level, pos, state, random.nextInt(5) == 0)) {
            growTo(level, pos, state, age + 1);
            ForgeHooks.onCropsGrowPost(level, pos, state);
        }
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (entity instanceof LivingEntity && state.getValue(AGE) > 0) {
            entity.makeStuckInBlock(state, new Vec3(0.85D, 0.9D, 0.85D));
        }
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        int age = state.getValue(AGE);
        if (age < MAX_AGE && player.getItemInHand(hand).is(Items.BONE_MEAL)) {
            return InteractionResult.PASS;
        }
        if (age < MAX_AGE) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            int count = 1 + level.random.nextInt(2);
            popResource(level, pos, new ItemStack(ItemInit.ROKAKAKA.get(), count));
            level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 1.0F, 0.8F + level.random.nextFloat() * 0.4F);
            growTo(level, pos, state, 2);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            BlockPos above = pos.above();
            if (level.getBlockState(above).is(BlockInit.ROKAKAKA_BUSH_TOP.get())) {
                level.removeBlock(above, false);
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public boolean isValidBonemealTarget(BlockGetter level, BlockPos pos, BlockState state, boolean isClient) {
        return state.getValue(AGE) < MAX_AGE && canGrowUp(level, pos, state.getValue(AGE) + 1);
    }

    @Override
    public boolean isBonemealSuccess(Level level, Random random, BlockPos pos, BlockState state) {
        return true;
    }

    @Override
    public void performBonemeal(ServerLevel level, Random random, BlockPos pos, BlockState state) {
        int next = Math.min(MAX_AGE, state.getValue(AGE) + 1);
        if (canGrowUp(level, pos, next)) {
            growTo(level, pos, state, next);
        }
    }

    public void growTo(Level level, BlockPos pos, BlockState state, int age) {
        level.setBlock(pos, state.setValue(AGE, age), 2);
        BlockPos above = pos.above();
        if (age >= 2) {
            BlockState top = BlockInit.ROKAKAKA_BUSH_TOP.get().defaultBlockState()
                    .setValue(RokakakaBushTopBlock.BERRIES, age >= MAX_AGE);
            level.setBlock(above, top, 2);
        } else if (level.getBlockState(above).is(BlockInit.ROKAKAKA_BUSH_TOP.get())) {
            level.removeBlock(above, false);
        }
    }

    private boolean canGrowUp(BlockGetter level, BlockPos pos, int nextAge) {
        if (nextAge < 2) {
            return true;
        }
        BlockState above = level.getBlockState(pos.above());
        return above.isAir() || above.is(BlockInit.ROKAKAKA_BUSH_TOP.get());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AGE);
    }
}
