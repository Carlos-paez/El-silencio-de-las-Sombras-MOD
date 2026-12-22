package com.elsilente.client;

import com.elsilente.entity.UmbralEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Renderer de El Umbral: jefe enorme (escala 1.3). */
public class UmbralRenderer extends GeoEntityRenderer<UmbralEntity> {

    public UmbralRenderer(EntityRendererProvider.Context context) {
        super(context, new UmbralGeoModel());
        this.shadowRadius = 0.7F;
    }

    @Override
    protected void applyRotations(UmbralEntity animatable, PoseStack poseStack, float ageInTicks,
                                  float rotationYaw, float partialTick) {
        super.applyRotations(animatable, poseStack, ageInTicks, rotationYaw, partialTick);
        poseStack.scale(1.3F, 1.3F, 1.3F);
    }
}
