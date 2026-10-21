package com.elsilente.client;

import com.elsilente.ElSilenteMod;
import com.elsilente.entity.CeladorEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Renderer de El Celador: jefe encorazado (hitbox 2.6 bloques, escala 1.25). */
public class CeladorRenderer extends MobRenderer<CeladorEntity, CeladorModel> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(ElSilenteMod.MODID, "textures/entity/celador.png");

    public CeladorRenderer(EntityRendererProvider.Context context) {
        super(context, new CeladorModel(context.bakeLayer(CeladorModel.LAYER)), 0.7F);
    }

    @Override
    public ResourceLocation getTextureLocation(CeladorEntity entity) {
        return TEXTURE;
    }

    @Override
    protected void scale(CeladorEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(1.25F, 1.25F, 1.25F);
    }
}
