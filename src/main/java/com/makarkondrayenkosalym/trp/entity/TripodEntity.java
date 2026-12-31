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
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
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

    /** Keep the extended feet visible even though the pathfinding hitbox is kept compact. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(18.0D, 0.0D, 18.0D);
    }

    private static final class FollowVisiblePlayerGoal extends Goal {
        private static final double SEARCH_RANGE = 72.0D;
        private static final double STOP_DISTANCE = 7.0D;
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

            this.target = nearestVisible;
            return this.target != null;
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

            tripod.getLookControl().setLookAt(target, 18.0F, 18.0F);

            if (--repathTicks <= 0) {
                double distance = tripod.distanceToSqr(target);
                PathNavigation navigation = tripod.getNavigation();

                if (distance > STOP_DISTANCE * STOP_DISTANCE) {
                    navigation.moveTo(target, 0.32D);
                } else {
                    navigation.stop();
                }

                repathTicks = 8;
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