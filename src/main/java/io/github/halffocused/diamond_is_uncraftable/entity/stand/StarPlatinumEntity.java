package io.github.halffocused.diamond_is_uncraftable.entity.stand;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * Star Platinum uses The World's moves for now. Only the model and the stand id differ.
 */
public class StarPlatinumEntity extends TheWorldEntity {
    public StarPlatinumEntity(EntityType<? extends AbstractStandEntity> type, Level level) {
        super(type, level);
    }
}
