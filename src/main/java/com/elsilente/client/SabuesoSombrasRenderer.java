package com.elsilente.client;

import com.elsilente.ElSilenteMod;
import com.elsilente.entity.SabuesoTerrorEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Renderer del Sabueso de las Sombras.
 */
public class SabuesoSombrasRenderer extends MobRenderer<SabuesoTerrorEntity, SabuesoSombrasModel> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(ElSilenteMod.MODID, "textures/entity/sabueso_sombras.png");

    public SabuesoSombrasRenderer(EntityRendererProvider.Context context) {
        super(context, new SabuesoSombrasModel(context.bakeLayer(SabuesoSombrasModel.LAYER)), 0.45F);
    }

    @Override
    public ResourceLocation getTextureLocation(SabuesoTerrorEntity entity) {
        return TEXTURE;
    }

    @Override
    protected void scale(SabuesoTerrorEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(1.05F, 1.0F, 1.05F);
    }
}
