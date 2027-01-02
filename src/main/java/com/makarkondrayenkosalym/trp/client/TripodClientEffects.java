package com.makarkondrayenkosalym.trp.client;

import com.makarkondrayenkosalym.trp.entity.TripodEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Client-only presentation for the tripod's synchronized footfall pulses.
 * Camera shake is strongest near the impact and falls off rapidly with distance.
 */
@Mod.EventBusSubscriber(modid = "trp", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class TripodClientEffects {
    private static final Map<TripodEntity, Integer> LAST_IMPACT = new WeakHashMap<>();
    private static ClientLevel trackedLevel;
    private static float cameraShake;

    private TripodClientEffects() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) {
            LAST_IMPACT.clear();
            trackedLevel = null;
            cameraShake = 0.0F;
            return;
        }

        if (trackedLevel != level) {
            LAST_IMPACT.clear();
            trackedLevel = level;
            cameraShake = 0.0F;
        }

        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof TripodEntity tripod)) {
                continue;
            }

            int serial = tripod.getStepImpactSerial();
            Integer previous = LAST_IMPACT.put(tripod, serial);
            if (previous == null || previous == serial) {
                continue;
            }

            int leg = tripod.getStepImpactLeg();
            Vec3 foot = tripod.getFootfallPosition(leg);
            spawnFootfall(level, tripod, foot);

            double distance = Math.sqrt(minecraft.player.distanceToSqr(foot.x, foot.y, foot.z));
            float proximity = 1.0F - Mth.clamp((float) distance / 96.0F, 0.0F, 1.0F);
            float pulse = 4.2F * (float) Math.pow(proximity, 1.65D);
            cameraShake = Math.max(cameraShake, pulse);
        }

        cameraShake *= 0.84F;
        if (cameraShake < 0.006F) {
            cameraShake = 0.0F;
        }
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (cameraShake <= 0.0F) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }

        float time = minecraft.player.tickCount + (float) event.getPartialTick();
        float strength = cameraShake;
        event.setPitch(event.getPitch() + Mth.sin(time * 0.92F) * strength * 0.34F);
        event.setYaw(event.getYaw() + Mth.cos(time * 0.68F) * strength * 0.20F);
        event.setRoll(event.getRoll() + Mth.sin(time * 0.61F + 1.2F) * strength * 0.42F);
    }

    private static void spawnFootfall(ClientLevel level, TripodEntity tripod, Vec3 foot) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.player.distanceToSqr(foot.x, foot.y, foot.z) > 96.0D * 96.0D) {
            return;
        }

        int blockX = Mth.floor(foot.x);
        int blockZ = Mth.floor(foot.z);
        int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, blockX, blockZ);
        if (surfaceY <= level.getMinBuildHeight()) {
            surfaceY = Mth.floor(tripod.getY());
        }

        BlockPos groundPos = new BlockPos(blockX, surfaceY - 1, blockZ);
        BlockState ground = level.getBlockState(groundPos);
        if (ground.isAir()) {
            ground = level.getBlockState(BlockPos.containing(foot.x, tripod.getY(), foot.z).below());
        }

        double y = surfaceY + 0.06D;
        // A broad low dust ring makes the foot feel large even when viewed from above.
        for (int i = 0; i < 26; i++) {
            double angle = Math.random() * Math.PI * 2.0D;
            double radius = 0.85D + Math.random() * 2.65D;
            double x = foot.x + Math.cos(angle) * radius;
            double z = foot.z + Math.sin(angle) * radius;
            double speed = 0.10D + Math.random() * 0.22D;
            level.addParticle(ParticleTypes.CLOUD, x, y + Math.random() * 0.38D, z,
                    Math.cos(angle) * speed, 0.04D + Math.random() * 0.13D,
                    Math.sin(angle) * speed);
        }

        if (!ground.isAir() && ground.getFluidState().isEmpty()) {
            BlockParticleOption debris = new BlockParticleOption(ParticleTypes.BLOCK, ground);
            for (int i = 0; i < 15; i++) {
                double angle = Math.random() * Math.PI * 2.0D;
                double speed = 0.12D + Math.random() * 0.20D;
                level.addParticle(debris,
                        foot.x + (Math.random() - 0.5D) * 1.8D, y,
                        foot.z + (Math.random() - 0.5D) * 1.8D,
                        Math.cos(angle) * speed, 0.08D + Math.random() * 0.14D,
                        Math.sin(angle) * speed);
            }
        }

        for (int i = 0; i < 6; i++) {
            level.addParticle(ParticleTypes.SMOKE,
                    foot.x + (Math.random() - 0.5D) * 1.2D, y + 0.12D,
                    foot.z + (Math.random() - 0.5D) * 1.2D,
                    (Math.random() - 0.5D) * 0.035D, 0.035D + Math.random() * 0.07D,
                    (Math.random() - 0.5D) * 0.035D);
        }

        // Keep the impact short and deep rather than a metallic clang.
        level.playLocalSound(foot.x, y, foot.z, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS,
                0.78F, 0.42F + (float) Math.random() * 0.06F, false);
    }
}
