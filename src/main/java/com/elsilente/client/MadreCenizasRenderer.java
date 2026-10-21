package com.elsilente.client;

import com.elsilente.ElSilenteMod;
import com.elsilente.entity.MadreCenizasEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Renderer de La Madre de Cenizas: jefa etérea (hitbox 2.4 bloques, escala 1.15). */
public class MadreCenizasRenderer extends MobRenderer<MadreCenizasEntity, MadreCenizasModel> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(ElSilenteMod.MODID, "textures/entity/madre_cenizas.png");

    public MadreCenizasRenderer(EntityRendererProvider.Context context) {
        super(context, new MadreCenizasModel(context.bakeLayer(MadreCenizasModel.LAYER)), 0.7F);
    }

    @Override
    public ResourceLocation getTextureLocation(MadreCenizasEntity entity) {
        return TEXTURE;
    }

    @Override
    protected void scale(MadreCenizasEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(1.15F, 1.15F, 1.15F);
    }
}
