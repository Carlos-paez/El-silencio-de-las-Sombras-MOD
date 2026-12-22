package com.elsilente.client;

import com.elsilente.ElSilenteMod;
import com.elsilente.entity.CeladorEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class CeladorGeoModel extends GeoModel<CeladorEntity> {

    private static final ResourceLocation MODEL = new ResourceLocation(ElSilenteMod.MODID,
            "geo/models/entity/celador.geo.json");
    private static final ResourceLocation TEXTURE = new ResourceLocation(ElSilenteMod.MODID,
            "textures/entity/celador.png");
    private static final ResourceLocation ANIMATIONS = new ResourceLocation(ElSilenteMod.MODID,
            "animations/celador.animation.json");

    @Override
    public ResourceLocation getModelResource(CeladorEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(CeladorEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(CeladorEntity animatable) {
        return ANIMATIONS;
    }
}
