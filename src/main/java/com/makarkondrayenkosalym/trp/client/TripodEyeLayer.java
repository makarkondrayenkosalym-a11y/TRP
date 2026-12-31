package com.makarkondrayenkosalym.trp.client;

import com.makarkondrayenkosalym.trp.TRP;
import com.makarkondrayenkosalym.trp.entity.TripodEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** Full-bright amber optic overlay, kept separate so the lamp reads clearly in daylight and at night. */
public final class TripodEyeLayer extends RenderLayer<TripodEntity, TripodModel> {
    private static final ResourceLocation EYES =
            new ResourceLocation(TRP.MOD_ID, "textures/entity/tripod_eyes.png");

    public TripodEyeLayer(RenderLayerParent<TripodEntity, TripodModel> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                       TripodEntity entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        VertexConsumer consumer = buffer.getBuffer(RenderType.eyes(EYES));
        getParentModel().renderEye(poseStack, consumer, 0x00F000F0, OverlayTexture.NO_OVERLAY);
    }
}
