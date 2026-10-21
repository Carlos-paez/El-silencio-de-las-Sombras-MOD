package com.elsilente.client;

import com.elsilente.ElSilenteMod;
import com.elsilente.entity.MadreCenizasEntity;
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
 * Modelo de La Madre de Cenizas: figura eterea con capa larga y aura de ceniza.
 *
 * Atlas UV (64x64), DEBE coincidir con scripts/generate_assets.py:
 *   cabeza 8x8x8       : (0,0)-(32,16)   -> cara frontal en (8,8)-(16,16)
 *   manto 12x20x1      : (32,0)-(58,21)  -> frontal en (33,1)-(45,21)
 *   torso 12x16x6      : (0,16)-(30,38)  -> tunica frontal en (6,22)-(18,38)
 *   brazo der. 4x16x4  : (32,22)-(48,42)
 *   brazo izq. 4x16x4  : (48,22)-(64,42)
 *   pierna der. 4x16x4 : (32,42)-(48,62)
 *   pierna izq. 4x16x4 : (48,42)-(64,62)
 */
public class MadreCenizasModel extends HumanoidModel<MadreCenizasEntity> {

    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(new ResourceLocation(ElSilenteMod.MODID, "madre_cenizas"), "main");

    public MadreCenizasModel(ModelPart root) {
        super(root);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Cabeza pequena y alargada.
        root.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-4.0F, -8.0F, -4.0F, 8, 8, 8),
                PartPose.ZERO);

        // El manto largo ocupa el hueco "hat" de HumanoidModel: cuelga a la espalda.
        root.addOrReplaceChild("hat",
                CubeListBuilder.create()
                        .texOffs(32, 0)
                        .addBox(-6.0F, 0.0F, -3.0F, 12, 20, 1, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 2.0F, 3.0F, 0.06F, 0.0F, 0.0F));

        root.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(0, 16)
                        .addBox(-6.0F, 0.0F, -3.0F, 12, 16, 6),
                PartPose.ZERO);

        root.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(32, 22)
                        .addBox(-2.0F, -2.0F, -2.0F, 4, 16, 4),
                PartPose.offset(-8.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(48, 22)
                        .addBox(-2.0F, -2.0F, -2.0F, 4, 16, 4),
                PartPose.offset(8.0F, 2.0F, 0.0F));

        root.addOrReplaceChild("right_leg",
                CubeListBuilder.create()
                        .texOffs(32, 42)
                        .addBox(-2.0F, 0.0F, -2.0F, 4, 16, 4),
                PartPose.offset(-3.0F, 8.0F, 0.0F));
        root.addOrReplaceChild("left_leg",
                CubeListBuilder.create()
                        .texOffs(48, 42)
                        .addBox(-2.0F, 0.0F, -2.0F, 4, 16, 4),
                PartPose.offset(3.0F, 8.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(MadreCenizasEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

        // Flotar etereo: subtly eleva el manto y balancea los brazos.
        this.body.yRot = Mth.cos(ageInTicks * 0.03F) * 0.04F;
        this.rightArm.zRot += 0.10F;
        this.leftArm.zRot -= 0.10F;
        this.hat.xRot = 0.06F + Mth.cos(ageInTicks * 0.05F) * 0.03F;
    }
}
