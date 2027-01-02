package com.makarkondrayenkosalym.trp.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

import java.util.EnumSet;

/**
 * Giant tripod walker.
 *
 * The visible 55-block model is deliberately separated from the compact
 * navigation body. Three independent multipart hitboxes follow the legs;
 * these are targetable hit regions, not extra block-collision obstacles.
 */
public final class TripodEntity extends PathfinderMob {
    private static final float TWO_PI = (float) (Math.PI * 2.0D);
    private static final double OPTIC_HEIGHT = 47.0D;

    private static final EntityDataAccessor<Float> WALK_PHASE =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> WALK_AMOUNT =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> STEP_IMPACT_SERIAL =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STEP_IMPACT_LEG =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);

    // Centres of the three legs in the model's local ground plane, in blocks.
    private static final float[][] LEG_OFFSETS = {
            {-2.48F, -0.82F},
            { 2.69F, -1.10F},
            {-0.29F,  5.81F}
    };

    private final LegHitbox[] legHitboxes;
    private final PartEntity<?>[] multipartParts;

    public TripodEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.setPersistenceRequired();
        this.setMaxUpStep(1.0F);

        this.legHitboxes = new LegHitbox[]{
                new LegHitbox(this, "leg_a", 3.4F, 45.0F),
                new LegHitbox(this, "leg_b", 3.4F, 45.0F),
                new LegHitbox(this, "leg_c", 3.4F, 45.0F)
        };
        this.multipartParts = this.legHitboxes;
        updateLegHitboxes();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 200.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.32D)
                .add(Attributes.FOLLOW_RANGE, 128.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(WALK_PHASE, 0.0F);
        this.entityData.define(WALK_AMOUNT, 0.0F);
        this.entityData.define(STEP_IMPACT_SERIAL, 0);
        this.entityData.define(STEP_IMPACT_LEG, -1);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        GroundPathNavigation navigation = new GroundPathNavigation(this, level);
        navigation.setCanPassDoors(true);
        navigation.setCanFloat(true);
        navigation.setMaxVisitedNodesMultiplier(8.0F);
        return navigation;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FollowVisiblePlayerGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        updateLegHitboxes();

        if (!this.level().isClientSide) {
            boolean moving = !this.getNavigation().isDone()
                    || this.getDeltaMovement().horizontalDistanceSqr() > 0.0004D;
            float amount = this.entityData.get(WALK_AMOUNT);
            amount = Mth.approach(amount, moving ? 1.0F : 0.0F, moving ? 0.22F : 0.14F);
            this.entityData.set(WALK_AMOUNT, amount);

            if (moving) {
                float previousPhase = this.entityData.get(WALK_PHASE);
                float phase = previousPhase + 0.19F;
                if (phase >= TWO_PI) {
                    phase -= TWO_PI;
                }

                int landedLeg = detectFootfall(previousPhase, phase);
                if (landedLeg >= 0) {
                    this.entityData.set(STEP_IMPACT_LEG, landedLeg);
                    this.entityData.set(STEP_IMPACT_SERIAL,
                            this.entityData.get(STEP_IMPACT_SERIAL) + 1);
                }
                this.entityData.set(WALK_PHASE, phase);
            }
        }
    }

    public float getWalkAmount() {
        return this.entityData.get(WALK_AMOUNT);
    }

    public float getWalkPhase(float partialTick) {
        float phase = this.entityData.get(WALK_PHASE);
        return phase + 0.19F * Mth.clamp(partialTick, 0.0F, 1.0F) * getWalkAmount();
    }

    public int getStepImpactSerial() {
        return this.entityData.get(STEP_IMPACT_SERIAL);
    }

    public int getStepImpactLeg() {
        return this.entityData.get(STEP_IMPACT_LEG);
    }

    /**
     * Approximate ground contact point for one of the three legs.
     * The direction follows the same local tripod layout used by its hit regions.
     */
    public Vec3 getFootfallPosition(int leg) {
        int index = Mth.clamp(leg, 0, LEG_OFFSETS.length - 1);
        double localX = LEG_OFFSETS[index][0];
        double localZ = LEG_OFFSETS[index][1];
        double length = Math.sqrt(localX * localX + localZ * localZ);
        if (length < 0.001D) {
            length = 1.0D;
        }

        // The visual legs extend well beyond the compact navigation body.
        double radius = 18.0D;
        localX = localX / length * radius;
        localZ = localZ / length * radius;

        double yaw = Math.toRadians(-this.getYRot());
        double cos = Math.cos(yaw);
        double sin = Math.sin(yaw);
        double worldX = localX * cos - localZ * sin;
        double worldZ = localX * sin + localZ * cos;
        return this.position().add(worldX, 0.0D, worldZ);
    }

    private static int detectFootfall(float previous, float current) {
        // Leg C lands at 120°, leg B at 240°, and leg A at the phase wrap.
        if (crossedPhase(previous, current, TWO_PI / 3.0F)) {
            return 2;
        }
        if (crossedPhase(previous, current, TWO_PI * 2.0F / 3.0F)) {
            return 1;
        }
        if (crossedPhase(previous, current, 0.0F)) {
            return 0;
        }
        return -1;
    }

    private static boolean crossedPhase(float previous, float current, float marker) {
        if (previous <= current) {
            return marker > previous && marker <= current;
        }
        // The phase wrapped through zero.
        return marker > previous || marker <= current;
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return this.multipartParts;
    }

    /** Keep the complete oversized visual rig inside the renderer's culling box. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling()
                .inflate(14.0D, 0.0D, 14.0D)
                .expandTowards(0.0D, 55.0D, 0.0D);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    private void updateLegHitboxes() {
        // Match the hit regions to the model's three-leg layout as the body turns.
        double yaw = Math.toRadians(-this.getYRot());
        double cos = Math.cos(yaw);
        double sin = Math.sin(yaw);

        for (int i = 0; i < this.legHitboxes.length; i++) {
            double localX = LEG_OFFSETS[i][0];
            double localZ = LEG_OFFSETS[i][1];
            double worldX = localX * cos - localZ * sin;
            double worldZ = localX * sin + localZ * cos;
            this.legHitboxes[i].setPos(
                    this.getX() + worldX,
                    this.getY(),
                    this.getZ() + worldZ
            );
        }
    }

    private boolean canSeeFromOptic(Player player) {
        Vec3 origin = new Vec3(this.getX(), this.getY() + OPTIC_HEIGHT, this.getZ());
        Vec3 target = player.getEyePosition();
        BlockHitResult hit = this.level().clip(new ClipContext(
                origin, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
        ));
        return hit.getType() == HitResult.Type.MISS;
    }

    private static final class FollowVisiblePlayerGoal extends Goal {
        private static final double SEARCH_RANGE = 128.0D;
        private static final double STOP_DISTANCE = 5.5D;
        private static final int MEMORY_TICKS = 240;

        private final TripodEntity tripod;
        private Player target;
        private int repathTicks;
        private int lostSightTicks;

        private FollowVisiblePlayerGoal(TripodEntity tripod) {
            this.tripod = tripod;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (this.tripod.level().isClientSide) {
                return false;
            }

            Player nearest = null;
            double nearestDistance = SEARCH_RANGE * SEARCH_RANGE;
            for (Player player : this.tripod.level().players()) {
                if (!player.isAlive() || player.isSpectator() || player.isCreative()) {
                    continue;
                }

                double distance = this.tripod.distanceToSqr(player);
                if (distance <= nearestDistance && this.tripod.canSeeFromOptic(player)) {
                    nearest = player;
                    nearestDistance = distance;
                }
            }

            this.target = nearest;
            return this.target != null;
        }

        @Override
        public boolean canContinueToUse() {
            return this.target != null
                    && this.target.isAlive()
                    && !this.target.isSpectator()
                    && !this.target.isCreative()
                    && !this.target.isRemoved()
                    && this.tripod.distanceToSqr(this.target) <= SEARCH_RANGE * SEARCH_RANGE
                    && this.lostSightTicks < MEMORY_TICKS;
        }

        @Override
        public void start() {
            this.repathTicks = 0;
            this.lostSightTicks = 0;
        }

        @Override
        public void tick() {
            if (this.target == null) {
                return;
            }

            boolean visible = this.tripod.canSeeFromOptic(this.target);
            if (visible) {
                this.lostSightTicks = 0;
            } else {
                this.lostSightTicks++;
            }

            this.tripod.getLookControl().setLookAt(this.target, 8.0F, 30.0F);

            if (--this.repathTicks <= 0) {
                PathNavigation navigation = this.tripod.getNavigation();
                double distance = this.tripod.distanceToSqr(this.target);

                if (distance > STOP_DISTANCE * STOP_DISTANCE) {
                    boolean pathFound = navigation.moveTo(this.target, 1.0D);

                    // If the small ground navigator cannot produce a path while the
                    // giant's optic still sees the player, keep walking toward them.
                    // Ordinary block collision still prevents walking through walls.
                    if (!pathFound && visible) {
                        MoveControl moveControl = this.tripod.getMoveControl();
                        moveControl.setWantedPosition(
                                this.target.getX(),
                                this.tripod.getY(),
                                this.target.getZ(),
                                1.0D
                        );
                    }
                } else {
                    navigation.stop();
                }

                this.repathTicks = 8;
            }
        }

        @Override
        public void stop() {
            this.target = null;
            this.lostSightTicks = 0;
            this.repathTicks = 0;
            this.tripod.getNavigation().stop();
        }
    }

    private static final class LegHitbox extends PartEntity<TripodEntity> {
        private final String partName;
        private final EntityDimensions dimensions;

        private LegHitbox(TripodEntity parent, String partName, float width, float height) {
            super(parent);
            this.partName = partName;
            this.dimensions = EntityDimensions.scalable(width, height);
            this.refreshDimensions();
        }

        @Override
        protected void defineSynchedData() {
        }

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {
        }

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {
        }

        @Override
        public EntityDimensions getDimensions(Pose pose) {
            return this.dimensions;
        }

        @Override
        public boolean isPickable() {
            return true;
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            TripodEntity parent = this.getParent();
            return !parent.isInvulnerableTo(source) && parent.hurt(source, amount);
        }

        @Override
        public boolean is(Entity entity) {
            return this == entity || this.getParent() == entity;
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }

        @Override
        public String toString() {
            return "TripodLegHitbox[" + this.partName + "]";
        }
    }
}
