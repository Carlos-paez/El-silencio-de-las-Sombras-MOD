package com.elsilente.client;

import com.elsilente.ElSilenteMod;
import com.elsilente.entity.MadreCenizasEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class MadreCenizasGeoModel extends GeoModel<MadreCenizasEntity> {

    private static final ResourceLocation MODEL = new ResourceLocation(ElSilenteMod.MODID,
            "geo/models/entity/madre_cenizas.geo.json");
    private static final ResourceLocation TEXTURE = new ResourceLocation(ElSilenteMod.MODID,
            "textures/entity/madre_cenizas.png");
    private static final ResourceLocation ANIMATIONS = new ResourceLocation(ElSilenteMod.MODID,
            "animations/madre_cenizas.animation.json");

    @Override
    public ResourceLocation getModelResource(MadreCenizasEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(MadreCenizasEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(MadreCenizasEntity animatable) {
        return ANIMATIONS;
    }
}
