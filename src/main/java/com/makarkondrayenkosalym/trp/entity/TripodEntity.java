package com.makarkondrayenkosalym.trp.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

public final class TripodEntity extends PathfinderMob {
    public TripodEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 200.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.20D)
                .add(Attributes.FOLLOW_RANGE, 72.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FollowVisiblePlayerGoal(this));
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    /** Keep the huge visual rig in view while the compact pathfinding box navigates terrain. */
    @Override
    public AABB getBoundingBoxForCulling() {
        AABB box = super.getBoundingBoxForCulling();
        return new AABB(
                box.minX - 6.0D, box.minY, box.minZ - 13.0D,
                box.maxX + 6.0D, box.maxY + 51.0D, box.maxZ + 13.0D
        );
    }

    private static final class FollowVisiblePlayerGoal extends Goal {
        private static final double SEARCH_RANGE = 72.0D;
        private static final double STOP_DISTANCE = 4.0D;
        private static final int FORGET_AFTER_TICKS = 50;

        private final TripodEntity tripod;
        private Player target;
        private int repathTicks;
        private int unseenTicks;

        private FollowVisiblePlayerGoal(TripodEntity tripod) {
            this.tripod = tripod;
            this.setFlags(java.util.EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (tripod.level().isClientSide) {
                return false;
            }

            Player nearestVisible = null;
            double nearestDistance = SEARCH_RANGE * SEARCH_RANGE;
            for (Player player : tripod.level().players()) {
                if (!player.isAlive() || player.isSpectator()) {
                    continue;
                }
                double distance = tripod.distanceToSqr(player);
                if (distance <= nearestDistance && tripod.hasLineOfSight(player)) {
                    nearestVisible = player;
                    nearestDistance = distance;
                }
            }
            target = nearestVisible;
            return target != null;
        }

        @Override
        public boolean canContinueToUse() {
            return target != null
                    && target.isAlive()
                    && !target.isSpectator()
                    && !target.isRemoved()
                    && tripod.distanceToSqr(target) <= SEARCH_RANGE * SEARCH_RANGE
                    && unseenTicks < FORGET_AFTER_TICKS;
        }

        @Override
        public void start() {
            repathTicks = 0;
            unseenTicks = 0;
        }

        @Override
        public void tick() {
            if (target == null) {
                return;
            }
            if (tripod.hasLineOfSight(target)) {
                unseenTicks = 0;
            } else {
                unseenTicks++;
            }
            tripod.getLookControl().setLookAt(target, 12.0F, 12.0F);

            if (--repathTicks <= 0) {
                PathNavigation navigation = tripod.getNavigation();
                if (tripod.distanceToSqr(target) > STOP_DISTANCE * STOP_DISTANCE) {
                    navigation.moveTo(target, 0.24D);
                } else {
                    navigation.stop();
                }
                repathTicks = 10;
            }
        }

        @Override
        public void stop() {
            target = null;
            unseenTicks = 0;
            repathTicks = 0;
            tripod.getNavigation().stop();
        }
    }
}
