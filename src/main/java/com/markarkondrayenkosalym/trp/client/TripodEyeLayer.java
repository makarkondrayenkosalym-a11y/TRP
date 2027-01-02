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

/** Layered amber optic: a soft outer halo and a much brighter central lens. */
public final class TripodEyeLayer extends RenderLayer<TripodEntity, TripodModel> {
    private static final ResourceLocation EYES =
            new ResourceLocation(TRP.MOD_ID, "textures/entity/tripod_eyes.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(TRP.MOD_ID, "textures/entity/tripod_glow.png");

    public TripodEyeLayer(RenderLayerParent<TripodEntity, TripodModel> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                       TripodEntity entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        int fullBright = 0x00F000F0;
        VertexConsumer halo = buffer.getBuffer(RenderType.eyes(GLOW));
        getParentModel().renderEyeGlow(poseStack, halo, fullBright, OverlayTexture.NO_OVERLAY);

        VertexConsumer core = buffer.getBuffer(RenderType.eyes(EYES));
        getParentModel().renderEye(poseStack, core, fullBright, OverlayTexture.NO_OVERLAY);
    }
}
