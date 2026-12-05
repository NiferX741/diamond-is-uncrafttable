package io.github.halffocused.diamond_is_uncraftable.entity.stand;

import com.mojang.math.Vector3f;
import io.github.halffocused.diamond_is_uncraftable.util.AttackFramedata;
import io.github.halffocused.diamond_is_uncraftable.util.IOnHit;
import io.github.halffocused.diamond_is_uncraftable.util.movesets.HoveringMoveHandler;
import io.github.halffocused.diamond_is_uncraftable.util.movesets.MovementAnimationHolder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import io.github.halffocused.diamond_is_uncraftable.init.SoundInit;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Hovering stand. Basic attacks use The World's jab and barrage timing.
 * Ability 1 drops a poison cloud. Ability 2 sends it out to hunt hostiles.
 */
public class PurpleHazeEntity extends AbstractStandEntity implements IOnHit {
    private static final double HUNT_RANGE = 24.0D;
    private static final double ZONE_RADIUS = 4.0D;
    private static final int ZONE_LIFE = 160;
    private static final DustParticleOptions POISON_DUST = new DustParticleOptions(new Vector3f(0.72F, 0.05F, 1.0F), 2.2F);

    private final List<PoisonZone> zones = new ArrayList<>();
    private boolean hunting;
    private LivingEntity prey;
    private int abilityDelay;

    private final AttackFramedata punchData = new AttackFramedata(19)
            .addDamageFrame(7, 3, Vec3.ZERO, 2.1, 2)
            .addDamageFrame(9, 4, Vec3.ZERO, 2.2, 2);

    private final AttackFramedata barrageData = new AttackFramedata(125)
            .generateInterval(10, 125, 2, 2, Vec3.ZERO, 1.7, 6);

    private final HoveringMoveHandler controller = new HoveringMoveHandler(this)
            .addMove("Jab", 1, punchData, "jab", 1.6)
            .addMove("Barrage", 2, barrageData, "MUDA", 1.6);

    public PurpleHazeEntity(EntityType<? extends AbstractStandEntity> type, Level level) {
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
    public void onHit(LivingEntity entity, float damage) {
        if (level.isClientSide || entity == this || entity == master) {
            return;
        }
        poison(entity);
        if (entity instanceof AbstractStandEntity stand) {
            LivingEntity owner = stand.getMaster();
            if (owner != null && owner != master && owner != entity) {
                poison(owner);
            }
        }
    }

    private void poison(LivingEntity entity) {
        entity.addEffect(new MobEffectInstance(MobEffects.POISON, 140, 1, false, true));
        if (level instanceof ServerLevel server) {
            puff(server, POISON_DUST, entity.getX(), entity.getY() + entity.getBbHeight() * 0.6D, entity.getZ(), 22, 0.35D, 0.45D, 0.35D);
            puff(server, ParticleTypes.WITCH, entity.getX(), entity.getY() + entity.getBbHeight() * 0.5D, entity.getZ(), 10, 0.25D, 0.35D, 0.25D);
        }
    }

    public void poisonZone() {
        if (level.isClientSide || getMaster() == null || abilityDelay > 0) {
            return;
        }
        if (!spendEnergy(40, true)) {
            master.displayClientMessage(new TextComponent("Pas assez d'énergie.").setStyle(Style.EMPTY.applyFormat(ChatFormatting.RED)), true);
            return;
        }
        abilityDelay = 20;
        Vec3 look = master.getLookAngle();
        double x = master.getX() + look.x * 4.0D;
        double y = master.getY();
        double z = master.getZ() + look.z * 4.0D;
        if (zones.size() >= 3) {
            zones.remove(0);
        }
        PoisonZone zone = new PoisonZone(x, y, z);
        zones.add(zone);
        if (level instanceof ServerLevel server) {
            showZone(server, zone);
        }
        affectZone(zone, true);
        level.playSound(null, x, y, z, SoundEvents.SPLASH_POTION_BREAK, SoundSource.NEUTRAL, 1.2F, 0.6F);
        master.displayClientMessage(new TextComponent("Zone de poison.").setStyle(Style.EMPTY.applyFormat(ChatFormatting.DARK_PURPLE)), true);
    }

    public void toggleHunt() {
        if (level.isClientSide || getMaster() == null || abilityDelay > 0) {
            return;
        }
        abilityDelay = 12;
        if (!hunting && !spendEnergy(20, true)) {
            master.displayClientMessage(new TextComponent("Pas assez d'énergie.").setStyle(Style.EMPTY.applyFormat(ChatFormatting.RED)), true);
            return;
        }
        hunting = !hunting;
        prey = null;
        controller.cancelActiveMoves();
        if (hunting) {
            level.playSound(null, blockPosition(), SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.NEUTRAL, 0.8F, 0.6F);
            master.displayClientMessage(new TextComponent("Purple Haze part chasser.").setStyle(Style.EMPTY.applyFormat(ChatFormatting.LIGHT_PURPLE)), true);
        } else {
            master.displayClientMessage(new TextComponent("Purple Haze revient.").setStyle(Style.EMPTY.applyFormat(ChatFormatting.GRAY)), true);
        }
    }

    @Override
    public void followMaster() {
        if (master == null) {
            return;
        }
        if (hunting) {
            LivingEntity target = lockedPrey();
            if (target != null) {
                chase(target);
                return;
            }
        }
        super.followMaster();
    }

    @Override
    public void goToAttackPosition(double distanceIn) {
        if (hunting && prey != null && prey.isAlive()) {
            Vec3 away = position().subtract(prey.position());
            if (away.lengthSqr() < 0.04D) {
                away = new Vec3(0.0D, 0.0D, 1.0D);
            }
            Vec3 spot = prey.position().add(away.normalize().scale(1.4D));
            setPos(spot.x, prey.getY(), spot.z);
            face(prey);
            return;
        }
        super.goToAttackPosition(distanceIn);
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide || getMaster() == null) {
            return;
        }
        abilityDelay = Math.max(0, abilityDelay - 1);
        tickZones();
        if (!hunting) {
            return;
        }
        if (!spendEnergy(8.0D / 20.0D, true)) {
            hunting = false;
            prey = null;
            controller.cancelActiveMoves();
            master.displayClientMessage(new TextComponent("Purple Haze n'a plus d'énergie.").setStyle(Style.EMPTY.applyFormat(ChatFormatting.RED)), true);
            return;
        }
        LivingEntity target = lockedPrey();
        if (target == null) {
            return;
        }
        if (controller.isMoveActive()) {
            chase(target);
        }
        face(target);
        if (!controller.isMoveActive() && distanceTo(target) < 2.8D) {
            controller.setMoveActive(hostilesNear(target, 4.0D) >= 2 ? 2 : 1);
        }
    }

    private void chase(LivingEntity target) {
        if (distanceTo(master) > 32.0D) {
            setPos(master.getX(), master.getY(), master.getZ());
            prey = null;
            return;
        }
        double distance = distanceTo(target);
        if (distance > 1.8D) {
            Vec3 step = target.position().subtract(position());
            double length = step.length();
            double speed = Math.min(0.75D, length - 1.4D);
            if (speed > 0.0D && length > 0.001D) {
                step = step.scale(speed / length);
                setPos(getX() + step.x, target.getY(), getZ() + step.z);
            }
        }
    }

    private void face(LivingEntity target) {
        lookAt(target, 360.0F, 360.0F);
        yBodyRot = getYRot();
        yHeadRot = getYRot();
    }

    private LivingEntity lockedPrey() {
        if (prey != null && isPrey(prey) && prey.distanceToSqr(master) <= HUNT_RANGE * HUNT_RANGE) {
            return prey;
        }
        prey = findPrey();
        return prey;
    }

    private LivingEntity findPrey() {
        AABB box = master.getBoundingBox().inflate(HUNT_RANGE);
        LivingEntity nearest = null;
        double nearestDistance = HUNT_RANGE * HUNT_RANGE;
        for (Entity entity : level.getEntities(this, box, this::isPrey)) {
            double distance = entity.distanceToSqr(master);
            if (distance < nearestDistance) {
                nearest = (LivingEntity) entity;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    private int hostilesNear(LivingEntity center, double radius) {
        int count = 0;
        for (Entity entity : level.getEntities(this, center.getBoundingBox().inflate(radius), this::isPrey)) {
            count++;
        }
        return count;
    }

    private boolean isPrey(Entity entity) {
        return entity instanceof LivingEntity
                && entity instanceof Enemy
                && entity.isAlive()
                && entity != this
                && entity != master
                && !(entity instanceof AbstractStandEntity);
    }

    private void tickZones() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        Iterator<PoisonZone> iterator = zones.iterator();
        while (iterator.hasNext()) {
            PoisonZone zone = iterator.next();
            zone.ticks--;
            if (zone.ticks <= 0) {
                iterator.remove();
                continue;
            }
            showZone(server, zone);
            if (zone.ticks % 10 == 0) {
                affectZone(zone, false);
            }
        }
    }

    private void affectZone(PoisonZone zone, boolean burst) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        AABB cloud = new AABB(zone.x, zone.y, zone.z, zone.x, zone.y, zone.z).inflate(ZONE_RADIUS, 2.2D, ZONE_RADIUS);
        for (LivingEntity living : server.getEntitiesOfClass(LivingEntity.class, cloud)) {
            if (living == this || living == master || living instanceof AbstractStandEntity) {
                continue;
            }
            living.addEffect(new MobEffectInstance(MobEffects.POISON, 120, 1, false, true));
            living.hurt(DamageSource.MAGIC, burst ? 4.0F : 2.0F);
            living.invulnerableTime = 0;
        }
        if (burst) {
            showZone(server, zone);
        }
    }

    private void showZone(ServerLevel server, PoisonZone zone) {
        puff(server, POISON_DUST, zone.x, zone.y + 1.1D, zone.z, 70, ZONE_RADIUS * 0.7D, 1.2D, ZONE_RADIUS * 0.7D);
        puff(server, ParticleTypes.WITCH, zone.x, zone.y + 1.0D, zone.z, 36, ZONE_RADIUS * 0.65D, 1.0D, ZONE_RADIUS * 0.65D);
        puff(server, ParticleTypes.DRAGON_BREATH, zone.x, zone.y + 0.25D, zone.z, 20, ZONE_RADIUS * 0.6D, 0.35D, ZONE_RADIUS * 0.6D);
    }

    private void puff(ServerLevel server, ParticleOptions particle, double x, double y, double z, int count, double spreadX, double spreadY, double spreadZ) {
        server.sendParticles(particle, x, y, z, count, spreadX, spreadY, spreadZ, 0.01D);
        if (master instanceof ServerPlayer player) {
            server.sendParticles(player, particle, true, x, y, z, count, spreadX, spreadY, spreadZ, 0.01D);
        }
    }

    private static final class PoisonZone {
        private final double x;
        private final double y;
        private final double z;
        private int ticks = ZONE_LIFE;

        private PoisonZone(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }
}
