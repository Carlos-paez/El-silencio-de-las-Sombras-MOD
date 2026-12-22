package com.elsilente.client;

import com.elsilente.ElSilenteMod;
import com.elsilente.entity.UmbralEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class UmbralGeoModel extends GeoModel<UmbralEntity> {

    private static final ResourceLocation MODEL = new ResourceLocation(ElSilenteMod.MODID,
            "geo/models/entity/umbral.geo.json");
    private static final ResourceLocation TEXTURE = new ResourceLocation(ElSilenteMod.MODID,
            "textures/entity/umbral.png");
    private static final ResourceLocation ANIMATIONS = new ResourceLocation(ElSilenteMod.MODID,
            "animations/umbral.animation.json");

    @Override
    public ResourceLocation getModelResource(UmbralEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(UmbralEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(UmbralEntity animatable) {
        return ANIMATIONS;
    }
}
