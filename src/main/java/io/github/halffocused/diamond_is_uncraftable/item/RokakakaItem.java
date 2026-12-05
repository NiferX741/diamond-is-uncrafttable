package io.github.halffocused.diamond_is_uncraftable.item;

import io.github.halffocused.diamond_is_uncraftable.capability.Stand;
import io.github.halffocused.diamond_is_uncraftable.init.BlockInit;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Eating a Rokakaka removes the player's stand. One eat in ten is fatal.
 */
public class RokakakaItem extends Item {
    private static final DamageSource ROKAKAKA = new DamageSource("rokakaka").bypassArmor().bypassMagic();

    public RokakakaItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getClickedFace() != Direction.UP) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        BlockPos soil = context.getClickedPos();
        BlockState ground = level.getBlockState(soil);
        if (!ground.is(BlockTags.DIRT) && !ground.is(Blocks.FARMLAND)) {
            return InteractionResult.PASS;
        }
        BlockPos place = soil.above();
        if (!level.getBlockState(place).isAir() || !level.getBlockState(place.above()).isAir()) {
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide) {
            level.setBlock(place, BlockInit.ROKAKAKA_BUSH.get().defaultBlockState(), 3);
            level.playSound(null, place, SoundEvents.SWEET_BERRY_BUSH_PLACE, SoundSource.BLOCKS, 1.0F, 0.9F + level.random.nextFloat() * 0.2F);
            Player player = context.getPlayer();
            if (player == null || !player.getAbilities().instabuild) {
                context.getItemInHand().shrink(1);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        ItemStack result = super.finishUsingItem(stack, level, entity);
        if (level.isClientSide || !(entity instanceof Player player)) {
            return result;
        }
        Stand.getLazyOptional(player).ifPresent(stand -> {
            if (stand.getStandID() != 0) {
                stand.removeStand(false);
                player.displayClientMessage(new TextComponent("Le Rokakaka t'a retiré ton stand."), true);
            }
        });
        if (level.random.nextInt(10) == 0) {
            player.hurt(ROKAKAKA, player.getMaxHealth() + player.getAbsorptionAmount() + 1000.0F);
        }
        return result;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(new TextComponent("Retire ton stand."));
        tooltip.add(new TextComponent("Une chance sur dix de mourir.").withStyle(ChatFormatting.DARK_RED));
        tooltip.add(new TextComponent("Clic droit sur de la terre pour le planter.").withStyle(ChatFormatting.GRAY));
    }
}
