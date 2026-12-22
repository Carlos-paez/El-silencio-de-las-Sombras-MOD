package com.elsilente.client;

import com.elsilente.entity.MadreCenizasEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Renderer de La Madre de Cenizas: jefa eterea (escala 1.15). */
public class MadreCenizasRenderer extends GeoEntityRenderer<MadreCenizasEntity> {

    public MadreCenizasRenderer(EntityRendererProvider.Context context) {
        super(context, new MadreCenizasGeoModel());
        this.shadowRadius = 0.7F;
    }

    @Override
    protected void applyRotations(MadreCenizasEntity animatable, PoseStack poseStack, float ageInTicks,
                                  float rotationYaw, float partialTick) {
        super.applyRotations(animatable, poseStack, ageInTicks, rotationYaw, partialTick);
        poseStack.scale(1.15F, 1.15F, 1.15F);
    }
}
