package com.makarkondrayenkosalym.trp.client;

import com.makarkondrayenkosalym.trp.TRP;
import com.makarkondrayenkosalym.trp.entity.TripodEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class TripodRenderer extends MobRenderer<TripodEntity, TripodModel> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(TRP.MOD_ID, "textures/entity/tripod.png");

    private static final float MODEL_SCALE = 2.45F;

    public TripodRenderer(EntityRendererProvider.Context context) {
        super(context, new TripodModel(context.bakeLayer(TripodModel.LAYER_LOCATION)), 3.2F);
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
