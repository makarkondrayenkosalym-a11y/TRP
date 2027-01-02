package com.makarkondrayenkosalym.trp.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.BlockTags;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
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
    private static final EntityDataAccessor<Float> OPTIC_YAW =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> OPTIC_PITCH =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> STEP_IMPACT_SERIAL =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STEP_IMPACT_LEG =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Float> FOOT_GROUND_A =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> FOOT_GROUND_B =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> FOOT_GROUND_C =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT);

    // Centres of the three legs in the model's local ground plane, in blocks.
    private static final float[][] LEG_OFFSETS = {
            {-2.48F, -0.82F},
            { 2.69F, -1.10F},
            {-0.29F,  5.81F}
    };

    private final LegHitbox[] legHitboxes;
    private final PartEntity<?>[] multipartParts;
    private boolean opticTrackingTarget;
    private boolean pursuitMoving;
    private int obstacleBreakCooldown;

    public TripodEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.setPersistenceRequired();
        this.setMaxUpStep(2.0F);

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
                .add(Attributes.MOVEMENT_SPEED, 0.38D)
                .add(Attributes.FOLLOW_RANGE, 256.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(WALK_PHASE, 0.0F);
        this.entityData.define(WALK_AMOUNT, 0.0F);
        this.entityData.define(OPTIC_YAW, 0.0F);
        this.entityData.define(OPTIC_PITCH, 0.0F);
        this.entityData.define(STEP_IMPACT_SERIAL, 0);
        this.entityData.define(STEP_IMPACT_LEG, -1);
        this.entityData.define(FOOT_GROUND_A, 0.0F);
        this.entityData.define(FOOT_GROUND_B, 0.0F);
        this.entityData.define(FOOT_GROUND_C, 0.0F);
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
            if (this.tickCount % 4 == 0) {
                updateFootGroundOffsets();
            }

            // Keep the cinematic gait running while the pursuit controller is actively
            // pushing through a blocked route, even before physical velocity builds up.
            boolean moving = this.pursuitMoving
                    || !this.getNavigation().isDone()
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

            // When no player is being tracked, the optic slowly searches the horizon.
            if (!this.opticTrackingTarget) {
                float idleYaw = Mth.sin(this.tickCount * 0.014F) * 21.0F
                        + Mth.sin(this.tickCount * 0.006F + 1.7F) * 5.0F;
                float idlePitch = Mth.sin(this.tickCount * 0.009F + 0.8F) * 3.2F;
                this.entityData.set(OPTIC_YAW,
                        Mth.approachDegrees(this.entityData.get(OPTIC_YAW), idleYaw, 1.1F));
                this.entityData.set(OPTIC_PITCH,
                        Mth.approach(this.entityData.get(OPTIC_PITCH), idlePitch, 0.45F));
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

    public float getOpticYaw() {
        return this.entityData.get(OPTIC_YAW);
    }

    public float getOpticPitch() {
        return this.entityData.get(OPTIC_PITCH);
    }

    /** Smoothly aim only the optic assembly at a point in world space. */
    private void setOpticTarget(Vec3 target) {
        if (this.level().isClientSide) {
            return;
        }

        this.opticTrackingTarget = true;
        Vec3 origin = new Vec3(this.getX(), this.getY() + OPTIC_HEIGHT, this.getZ());
        Vec3 direction = target.subtract(origin);
        double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        float worldYaw = (float) Math.toDegrees(Math.atan2(direction.z, direction.x)) - 90.0F;
        float relativeYaw = Mth.clamp(Mth.wrapDegrees(worldYaw - this.getYRot()), -62.0F, 62.0F);
        float pitch = Mth.clamp((float) -Math.toDegrees(Math.atan2(direction.y, horizontal)),
                -25.0F, 32.0F);

        this.entityData.set(OPTIC_YAW,
                Mth.approachDegrees(this.entityData.get(OPTIC_YAW), relativeYaw, 4.5F));
        this.entityData.set(OPTIC_PITCH,
                Mth.approach(this.entityData.get(OPTIC_PITCH), pitch, 3.2F));
    }

    private void releaseOpticTarget() {
        this.opticTrackingTarget = false;
    }

    public int getStepImpactSerial() {
        return this.entityData.get(STEP_IMPACT_SERIAL);
    }

    public int getStepImpactLeg() {
        return this.entityData.get(STEP_IMPACT_LEG);
    }

    /**
     * Height of the sampled terrain directly beneath one visual foot, relative to the chassis.
     * Positive values mean that the foot is standing on higher ground than the entity origin.
     */
    public float getFootGroundOffset(int leg) {
        return this.entityData.get(footGroundAccessor(leg));
    }

    /** World-space position used for impact sounds, particles, and camera-distance falloff. */
    public Vec3 getFootfallPosition(int leg) {
        int index = Mth.clamp(leg, 0, LEG_OFFSETS.length - 1);
        Vec3 foot = getFootPosition(index);
        return new Vec3(foot.x, this.getY() + getFootGroundOffset(index), foot.z);
    }

    private static EntityDataAccessor<Float> footGroundAccessor(int leg) {
        return switch (Mth.clamp(leg, 0, 2)) {
            case 0 -> FOOT_GROUND_A;
            case 1 -> FOOT_GROUND_B;
            default -> FOOT_GROUND_C;
        };
    }

    private Vec3 getFootPosition(int leg) {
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

    /**
     * Sample each foot's terrain column on the server and synchronize a damped
     * height offset. Unloaded neighbouring chunks are deliberately not forced.
     */
    private void updateFootGroundOffsets() {
        for (int leg = 0; leg < LEG_OFFSETS.length; leg++) {
            Vec3 foot = getFootPosition(leg);
            BlockPos samplePos = BlockPos.containing(foot.x, this.getY(), foot.z);
            if (!this.level().hasChunkAt(samplePos)) {
                continue;
            }

            int surfaceY = this.level().getHeight(
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, samplePos.getX(), samplePos.getZ());
            float target = Mth.clamp((float) (surfaceY - this.getY()), -6.0F, 6.0F);
            EntityDataAccessor<Float> accessor = footGroundAccessor(leg);
            float current = this.entityData.get(accessor);
            float smoothed = Mth.lerp(0.24F, current, target);
            if (Math.abs(smoothed - current) > 0.01F) {
                this.entityData.set(accessor, smoothed);
            }
        }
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

    /**
     * Clear a narrow, three-block-high corridor in front of the chassis.
     * The walker can push through forests, ordinary stone/wood walls and terrain
     * instead of remaining permanently blocked when ground pathfinding fails.
     * Unbreakable blocks, fluids and block-entity containers are preserved.
     */
    private void clearObstaclesAhead(Vec3 destination) {
        if (this.level().isClientSide || this.obstacleBreakCooldown-- > 0) {
            return;
        }
        this.obstacleBreakCooldown = 2;

        Vec3 direction = destination.subtract(this.position());
        double horizontalLength = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        if (horizontalLength < 0.01D) {
            return;
        }

        double forwardX = direction.x / horizontalLength;
        double forwardZ = direction.z / horizontalLength;
        double sideX = -forwardZ;
        double sideZ = forwardX;
        int baseY = Mth.floor(this.getY() + 0.05D);
        int broken = 0;

        // Start close to the nose and progressively clear the lane ahead.
        double[] forwardSteps = {0.95D, 1.65D, 2.35D};
        double[] sideSteps = {0.0D, -0.55D, 0.55D};
        for (double forward : forwardSteps) {
            for (double side : sideSteps) {
                int blockX = Mth.floor(this.getX() + forwardX * forward + sideX * side);
                int blockZ = Mth.floor(this.getZ() + forwardZ * forward + sideZ * side);

                for (int y = 0; y < 3; y++) {
                    BlockPos pos = new BlockPos(blockX, baseY + y, blockZ);
                    if (!this.level().hasChunkAt(pos)) {
                        continue;
                    }

                    BlockState state = this.level().getBlockState(pos);
                    if (!canBreakThrough(state, pos)) {
                        continue;
                    }

                    // Use the vanilla block-break world event, but do not spawn drops:
                    // a giant walker should not fill the ground with thousands of items.
                    this.level().levelEvent(2001, pos, Block.getId(state));
                    if (this.level().destroyBlock(pos, false, this) && ++broken >= 3) {
                        return;
                    }
                }
            }
        }
    }

    private boolean canBreakThrough(BlockState state, BlockPos pos) {
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
            return false;
        }

        float hardness = state.getDestroySpeed(this.level(), pos);
        return hardness >= 0.0F && hardness <= 12.0F;
    }

    /**
     * The optic can see through foliage and tree trunks, but not through solid
     * terrain or buildings. Sampling is bounded to already-loaded chunks.
     */
    private boolean canSeeFromOptic(Player player) {
        Vec3 origin = new Vec3(this.getX(), this.getY() + OPTIC_HEIGHT, this.getZ());
        Vec3 target = player.getEyePosition();
        Vec3 ray = target.subtract(origin);
        double length = ray.length();
        int samples = Math.max(1, (int) Math.ceil(length * 1.75D));

        for (int sample = 1; sample < samples; sample++) {
            double progress = (double) sample / samples;
            BlockPos pos = BlockPos.containing(
                    origin.x + ray.x * progress,
                    origin.y + ray.y * progress,
                    origin.z + ray.z * progress
            );
            if (!this.level().hasChunkAt(pos)) {
                return false;
            }

            BlockState state = this.level().getBlockState(pos);
            if (state.isAir()
                    || state.is(BlockTags.LEAVES)
                    || state.is(BlockTags.LOGS)
                    || state.canBeReplaced()
                    || state.getCollisionShape(this.level(), pos).isEmpty()) {
                continue;
            }

            return false;
        }

        return true;
    }

    private static final class FollowVisiblePlayerGoal extends Goal {
        private static final double SEARCH_RANGE = 256.0D;
        private static final double STOP_DISTANCE = 5.5D;
        private static final int MEMORY_TICKS = 1200;

        private final TripodEntity tripod;
        private Player target;
        private int repathTicks;
        private int lostSightTicks;
        private int scanCooldown;

        private FollowVisiblePlayerGoal(TripodEntity tripod) {
            this.tripod = tripod;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (this.tripod.level().isClientSide || this.scanCooldown-- > 0) {
                return false;
            }
            this.scanCooldown = 10;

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
        @Override
        public void tick() {
            if (this.target == null) {
                this.tripod.pursuitMoving = false;
                return;
            }

            boolean visible = this.tripod.canSeeFromOptic(this.target);
            if (visible) {
                this.lostSightTicks = 0;
            } else {
                this.lostSightTicks++;
            }

            // Keep the optic locked on the last known target while the chassis
            // follows the player's live position through forests and around cover.
            this.tripod.setOpticTarget(this.target.getEyePosition());

            double distance = this.tripod.distanceToSqr(this.target);
            boolean needsMove = distance > STOP_DISTANCE * STOP_DISTANCE;
            this.tripod.pursuitMoving = needsMove;

            if (!needsMove) {
                this.tripod.getNavigation().stop();
                return;
            }

            // Clear vegetation and ordinary obstacles in the actual direction of pursuit.
            this.tripod.clearObstaclesAhead(this.target.position());

            if (--this.repathTicks <= 0) {
                PathNavigation navigation = this.tripod.getNavigation();
                boolean pathFound = navigation.moveTo(this.target, 1.15D);

                if (!pathFound) {
                    // Do not wait for line of sight: the target can be temporarily
                    // hidden behind a hill or building while the one-minute memory runs.
                    navigation.stop();
                    MoveControl moveControl = this.tripod.getMoveControl();
                    moveControl.setWantedPosition(
                            this.target.getX(),
                            this.tripod.getY(),
                            this.target.getZ(),
                            1.15D
                    );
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
            this.tripod.pursuitMoving = false;
            this.tripod.releaseOpticTarget();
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
