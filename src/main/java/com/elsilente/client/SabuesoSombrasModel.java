package com.elsilente.client;

import com.elsilente.ElSilenteMod;
import com.elsilente.entity.SabuesoTerrorEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Modelo del Sabueso de las Sombras: humanoide encorvado, de brazos largos,
 * con hocico y orejas. Usa layout 64x64.
 */
public class SabuesoSombrasModel extends HumanoidModel<SabuesoTerrorEntity> {

    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(new ResourceLocation(ElSilenteMod.MODID, "sabueso_sombras"), "main");

    public SabuesoSombrasModel(ModelPart root) {
        super(root);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition head = root.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-4.0F, -8.0F, -4.0F, 8, 8, 8)
                        // Hocico (UV libre)
                        .texOffs(0, 32)
                        .addBox(-2.0F, -4.0F, -7.0F, 4, 3, 3)
                        // Orejas (UV libre)
                        .texOffs(0, 39)
                        .addBox(-4.5F, -10.0F, -2.0F, 2, 3, 1)
                        .texOffs(6, 39)
                        .addBox(2.5F, -10.0F, -2.0F, 2, 3, 1),
                PartPose.offset(0.0F, 2.0F, -2.0F));

        // HumanoidModel exige "hat".
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);

        root.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(16, 16)
                        .addBox(-4.0F, 0.0F, -2.0F, 8, 12, 4),
                PartPose.offsetAndRotation(0.0F, 2.0F, 0.0F, 0.35F, 0.0F, 0.0F));

        root.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(40, 16)
                        .addBox(-3.0F, -2.0F, -2.0F, 4, 14, 4),
                PartPose.offset(-5.0F, 4.0F, -1.0F));

        root.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(32, 48)
                        .addBox(-1.0F, -2.0F, -2.0F, 4, 14, 4),
                PartPose.offset(5.0F, 4.0F, -1.0F));

        root.addOrReplaceChild("right_leg",
                CubeListBuilder.create()
                        .texOffs(0, 16)
                        .addBox(-2.0F, 0.0F, -2.0F, 4, 10, 4),
                PartPose.offset(-2.0F, 14.0F, 0.0F));

        root.addOrReplaceChild("left_leg",
                CubeListBuilder.create()
                        .texOffs(16, 48)
                        .addBox(-2.0F, 0.0F, -2.0F, 4, 10, 4),
                PartPose.offset(2.0F, 14.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(SabuesoTerrorEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        // Postura encorvada de acechador.
        this.body.xRot = 0.35F;
        this.head.xRot += 0.15F;
        this.head.y = 2.0F;
        this.head.z = -2.0F;
        // Brazos largos colgando, se balancean al moverse.
        this.rightArm.xRot += 0.25F;
        this.leftArm.xRot += 0.25F;
        this.rightArm.zRot = 0.08F;
        this.leftArm.zRot = -0.08F;
        // Respiracion/amenaza leve.
        this.head.zRot = Mth.sin(ageInTicks * 0.08F) * 0.03F;
        this.rightArm.xRot += Mth.sin(ageInTicks * 0.12F) * 0.04F;
        this.leftArm.xRot -= Mth.sin(ageInTicks * 0.12F) * 0.04F;
    }
}
