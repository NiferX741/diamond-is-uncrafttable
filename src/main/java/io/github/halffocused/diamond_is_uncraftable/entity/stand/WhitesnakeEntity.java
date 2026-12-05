package io.github.halffocused.diamond_is_uncraftable.entity.stand;

import io.github.halffocused.diamond_is_uncraftable.capability.Stand;
import io.github.halffocused.diamond_is_uncraftable.init.ItemInit;
import io.github.halffocused.diamond_is_uncraftable.init.SoundInit;
import io.github.halffocused.diamond_is_uncraftable.util.AttackFramedata;
import io.github.halffocused.diamond_is_uncraftable.util.Util;
import io.github.halffocused.diamond_is_uncraftable.util.movesets.HoveringMoveHandler;
import io.github.halffocused.diamond_is_uncraftable.util.movesets.MovementAnimationHolder;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Punch stand. Ability 1 steals a stand disc when Whitesnake touches that player.
 */
public class WhitesnakeEntity extends AbstractStandEntity {
    private int abilityDelay;
    private int seekTicks;

    private final AttackFramedata punchData = new AttackFramedata(19)
            .addDamageFrame(7, 3, Vec3.ZERO, 2.1, 2)
            .addDamageFrame(9, 4, Vec3.ZERO, 2.2, 2);

    private final AttackFramedata barrageData = new AttackFramedata(125)
            .generateInterval(10, 125, 2, 2, Vec3.ZERO, 1.7, 6);

    private final HoveringMoveHandler controller = new HoveringMoveHandler(this)
            .addMove("Jab", 1, punchData, "jab", 1.6)
            .addMove("Barrage", 2, barrageData, "MUDA", 1.6);

    public WhitesnakeEntity(EntityType<? extends AbstractStandEntity> type, Level level) {
        super(type, level);
    }

    @Override
    public HoveringMoveHandler getController() {
        return controller;
    }

    @Override
    public MovementAnimationHolder getMovementAnimations() {
        return new MovementAnimationHolder().create("idle", "foward", "right2", "right", "backwards");
    }

    @Override
    public SoundEvent getSpawnSound() {
        return SoundInit.SUMMON_STAND.get();
    }

    @Override
    public void tick() {
        super.tick();
        if (abilityDelay > 0) {
            abilityDelay--;
        }
        if (seekTicks > 0 && !level.isClientSide && getMaster() != null) {
            seekTicks--;
            int result = tryStealTouch();
            if (result == 1) {
                seekTicks = 0;
                abilityDelay = 60;
            } else if (result == 2) {
                seekTicks = 0;
                abilityDelay = 20;
            } else if (seekTicks == 0) {
                master.displayClientMessage(new TextComponent("Whitesnake n'a touché aucun joueur.").setStyle(Style.EMPTY.applyFormat(ChatFormatting.RED)), true);
            }
        }
    }

    /**
     * Opens a short window. A touch during that window takes the victim's stand onto a disc.
     * Holding the key keeps the window open.
     */
    public void extractDisc() {
        if (level.isClientSide || getMaster() == null || abilityDelay > 0) {
            return;
        }
        if (seekTicks <= 0) {
            master.displayClientMessage(new TextComponent("Whitesnake tend la main.").setStyle(Style.EMPTY.applyFormat(ChatFormatting.WHITE)), true);
        }
        seekTicks = 40;
    }

    /**
     * @return 1 if a disc was taken, 2 if a valid target was touched but the steal was blocked, 0 otherwise
     */
    private int tryStealTouch() {
        AABB reach = Util.getAttackHitbox(this, 2.2D, 0.6D);
        AABB body = getBoundingBox().inflate(0.8D);
        Player victim = closestStandUser(reach);
        Player bodyVictim = closestStandUser(body);
        if (victim == null || (bodyVictim != null && bodyVictim.distanceToSqr(this) < victim.distanceToSqr(this))) {
            victim = bodyVictim;
        }
        if (victim == null) {
            return 0;
        }
        Stand theirs = Stand.getCapabilityFromPlayer(victim);
        if (theirs.getStandID() == 0) {
            return 0;
        }
        if (master.getInventory().getFreeSlot() == -1) {
            master.displayClientMessage(new TextComponent("Ton inventaire est plein.").setStyle(Style.EMPTY.applyFormat(ChatFormatting.RED)), true);
            return 2;
        }
        if (!spendEnergy(45, true)) {
            master.displayClientMessage(new TextComponent("Pas assez d'énergie.").setStyle(Style.EMPTY.applyFormat(ChatFormatting.RED)), true);
            return 2;
        }
        ItemStack disc = new ItemStack(ItemInit.STAND_DISC.get());
        CompoundTag tag = disc.getOrCreateTag();
        tag.putInt("StandID", theirs.getStandID());
        master.getInventory().add(disc);
        despawnStand(victim);
        theirs.removeStand(false);
        master.displayClientMessage(new TextComponent("Le disque a pris le stand de " + victim.getDisplayName().getString() + ".").setStyle(Style.EMPTY.applyFormat(ChatFormatting.WHITE)), true);
        victim.displayClientMessage(new TextComponent("Whitesnake a pris ton stand. Utilise le disque pour le récupérer.").setStyle(Style.EMPTY.applyFormat(ChatFormatting.WHITE)), true);
        return 1;
    }

    private Player closestStandUser(AABB box) {
        Player best = null;
        double bestDistance = Double.MAX_VALUE;
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, box, entity -> entity != master && entity != this && entity.isAlive())) {
            Player victim = touchedPlayer(living);
            if (victim == null || victim == master) {
                continue;
            }
            if (Stand.getCapabilityFromPlayer(victim).getStandID() == 0) {
                continue;
            }
            double distance = victim.distanceToSqr(this);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = victim;
            }
        }
        return best;
    }

    private Player touchedPlayer(LivingEntity living) {
        if (living instanceof AbstractStandEntity stand) {
            return stand.getMaster();
        }
        if (living instanceof Player player) {
            return player;
        }
        return null;
    }

    private void despawnStand(Player victim) {
        if (!(victim.level instanceof ServerLevel server)) {
            return;
        }
        List<Entity> existing = new ArrayList<>();
        for (Entity entity : server.getAllEntities()) {
            if (entity instanceof AbstractStandEntity stand && victim.equals(stand.getMaster())) {
                existing.add(entity);
            }
        }
        existing.forEach(Entity::discard);
    }
}
