package io.github.halffocused.diamond_is_uncraftable.item;

import io.github.halffocused.diamond_is_uncraftable.capability.Stand;
import io.github.halffocused.diamond_is_uncraftable.util.Util;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Pierces a stand user who already has a stand. Killer Queen becomes Bites the Dust.
 * Every stand then hits harder and recovers energy faster. One awakening per stand.
 */
public class RequiemArrowItem extends Item {
    public RequiemArrowItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Stand stand = Stand.getCapabilityFromPlayer(player);
        if (stand.getStandID() == 0) {
            player.displayClientMessage(new TextComponent("Tu n'as pas de stand."), true);
            return InteractionResultHolder.fail(stack);
        }
        if (stand.isRequiem()) {
            player.displayClientMessage(new TextComponent("Ton stand a déjà atteint le Requiem."), true);
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide && entity instanceof Player player) {
            Stand stand = Stand.getCapabilityFromPlayer(player);
            if (stand.getStandID() != 0 && !stand.isRequiem()) {
                if (stand.getStandID() == Util.StandID.KILLER_QUEEN) {
                    stand.removeStand(true);
                    stand.setStandID(Util.StandID.KILLER_QUEEN_BTD);
                    player.displayClientMessage(new TextComponent("Killer Queen devient Bites the Dust."), true);
                }
                stand.awakenRequiem();
                player.displayClientMessage(new TextComponent("Ton stand a atteint le Requiem."), true);
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
            }
        }
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 32;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(new TextComponent("Éveille le stand que tu possèdes déjà.").withStyle(ChatFormatting.GOLD));
        tooltip.add(new TextComponent("Les coups font plus mal, l'énergie revient plus vite.").withStyle(ChatFormatting.GRAY));
        tooltip.add(new TextComponent("Killer Queen devient Bites the Dust.").withStyle(ChatFormatting.DARK_PURPLE));
    }
}
