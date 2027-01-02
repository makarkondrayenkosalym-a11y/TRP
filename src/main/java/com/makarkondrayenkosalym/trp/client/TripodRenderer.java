package com.makarkondrayenkosalym.trp.client;

import com.makarkondrayenkosalym.trp.TRP;
import com.makarkondrayenkosalym.trp.entity.TripodEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class TripodRenderer extends MobRenderer<TripodEntity, TripodModel> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(TRP.MOD_ID, "textures/entity/tripod_v130.png");

    // 63.8 model units / 16 units per block * 13.75 ≈ 55 blocks tall.
    private static final float MODEL_SCALE = 13.75F;

    public TripodRenderer(EntityRendererProvider.Context context) {
        super(context, new TripodModel(context.bakeLayer(TripodModel.LAYER_LOCATION)), 16.0F);
        this.addLayer(new TripodEyeLayer(this));
    }

    @Override
    protected void scale(TripodEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
    }

    @Override
    public ResourceLocation getTextureLocation(TripodEntity entity) {
        return TEXTURE;
    }
}
