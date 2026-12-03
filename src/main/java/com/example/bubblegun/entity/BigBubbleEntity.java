package com.example.bubblegun.entity;

import com.example.bubblegun.ModEntities;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.world.World;

/**
 * The big bubble: flies slowly and pops into a wide splash that damages, soaks,
 * pushes away and lifts everybody around (see {@link BubbleProfile#BIG}).
 */
public class BigBubbleEntity extends BubbleProjectileEntity {

    /** Constructor used by the entity type factory (and when the entity is loaded or synced). */
    public BigBubbleEntity(EntityType<? extends BigBubbleEntity> type, World world) {
        super(type, world);
    }

    /** Constructor used when a living entity fires a big bubble. */
    public BigBubbleEntity(World world, LivingEntity owner) {
        super(ModEntities.BIG_BUBBLE, world, owner);
    }

    @Override
    protected BubbleProfile getProfile() {
        return BubbleProfile.BIG;
    }
}
