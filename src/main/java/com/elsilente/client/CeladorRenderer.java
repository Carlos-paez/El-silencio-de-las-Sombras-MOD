package com.elsilente.client;

import com.elsilente.entity.CeladorEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Renderer de El Celador: jefe encorazado (escala 1.25). */
public class CeladorRenderer extends GeoEntityRenderer<CeladorEntity> {

    public CeladorRenderer(EntityRendererProvider.Context context) {
        super(context, new CeladorGeoModel());
        this.shadowRadius = 0.7F;
    }

    @Override
    protected void applyRotations(CeladorEntity animatable, PoseStack poseStack, float ageInTicks,
                                  float rotationYaw, float partialTick) {
        super.applyRotations(animatable, poseStack, ageInTicks, rotationYaw, partialTick);
        poseStack.scale(1.25F, 1.25F, 1.25F);
    }
}
