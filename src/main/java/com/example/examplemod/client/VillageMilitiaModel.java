package com.example.examplemod.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.MeshTransformer;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.monster.illager.IllagerModel;
import net.minecraft.util.Mth;

public class VillageMilitiaModel extends IllagerModel<VillageMilitiaRenderer.MyRenderState> {
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart crossedArms;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart coat;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;

    public VillageMilitiaModel(ModelPart root) {
        super(root);
        this.rightArm = root.getChild("right_arm");
        this.leftArm = root.getChild("left_arm");
        this.crossedArms = root.getChild("arms");
        this.head = root.getChild("head");
        this.body = root.getChild("body");
        this.coat = this.body.getChild("coat");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild(
            "head",
            CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -10.0F, -4.0F, 8.0F, 10.0F, 8.0F),
            PartPose.offset(0.0F, 0.0F, 0.0F)
        );
        head.addOrReplaceChild(
            "hat",
            CubeListBuilder.create().texOffs(32, 0).addBox(-4.0F, -10.0F, -4.0F, 8.0F, 12.0F, 8.0F, new CubeDeformation(0.45F)),
            PartPose.ZERO
        );
        head.addOrReplaceChild(
            "nose",
            CubeListBuilder.create().texOffs(24, 0).addBox(-1.0F, -1.0F, -6.0F, 2.0F, 4.0F, 2.0F),
            PartPose.offset(0.0F, -2.0F, 0.0F)
        );
        PartDefinition body = root.addOrReplaceChild(
            "body",
            CubeListBuilder.create().texOffs(16, 20).addBox(-4.0F, 0.0F, -3.0F, 8.0F, 12.0F, 6.0F),
            PartPose.offset(0.0F, 0.0F, 0.0F)
        );
        body.addOrReplaceChild(
            "coat",
            CubeListBuilder.create().texOffs(0, 38).addBox(-4.0F, 0.0F, -3.0F, 8.0F, 20.0F, 6.0F, new CubeDeformation(0.5F)),
            PartPose.ZERO
        );
        PartDefinition arms = root.addOrReplaceChild(
            "arms",
            CubeListBuilder.create()
                .texOffs(44, 22).addBox(-8.0F, -2.0F, -2.0F, 4.0F, 8.0F, 4.0F)
                .texOffs(40, 38).addBox(-4.0F, 2.0F, -2.0F, 8.0F, 4.0F, 4.0F),
            PartPose.offsetAndRotation(0.0F, 3.0F, -1.0F, -0.75F, 0.0F, 0.0F)
        );
        arms.addOrReplaceChild(
            "left_shoulder",
            CubeListBuilder.create().texOffs(44, 22).mirror().addBox(4.0F, -2.0F, -2.0F, 4.0F, 8.0F, 4.0F),
            PartPose.ZERO
        );
        root.addOrReplaceChild(
            "right_leg",
            CubeListBuilder.create().texOffs(0, 22).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
            PartPose.offset(-2.0F, 12.0F, 0.0F)
        );
        root.addOrReplaceChild(
            "left_leg",
            CubeListBuilder.create().texOffs(0, 22).mirror().addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
            PartPose.offset(2.0F, 12.0F, 0.0F)
        );
        root.addOrReplaceChild(
            "right_arm",
            CubeListBuilder.create().texOffs(40, 46).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F),
            PartPose.offset(-5.0F, 2.0F, 0.0F)
        );
        root.addOrReplaceChild(
            "left_arm",
            CubeListBuilder.create().texOffs(40, 46).mirror().addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F),
            PartPose.offset(5.0F, 2.0F, 0.0F)
        );
        return LayerDefinition.create(mesh, 64, 64).apply(MeshTransformer.scaling(0.9375F));
    }

    @Override
    public void setupAnim(VillageMilitiaRenderer.MyRenderState state) {
        if (state.swingAnimation <= 0.0F
            && !state.shouldCrossArms
            && state.armPose == net.minecraft.world.entity.monster.illager.AbstractIllager.IllagerArmPose.CROSSED) {
            state.armPose = net.minecraft.world.entity.monster.illager.AbstractIllager.IllagerArmPose.NEUTRAL;
        }
        super.setupAnim(state);

        // 持近戰武器進入戰鬥時，維持自然持武預備姿勢（與原版 HumanoidModel.ArmPose.ITEM 一致）
        if (state.isHoldingMeleeWeapon
            && (state.isInCombat || state.swingAnimation > 0.0F)
            && !state.isHoldingBow
            && !state.isHoldingCrossbow
            && !state.isHoldingSpear) {
            this.rightArm.xRot = this.rightArm.xRot * 0.5F - (float) (Math.PI / 10.0D);
            this.rightArm.yRot = 0.0F;
        }

        if (state.isHoldingSpear) {
            this.rightArm.xRot = state.isUsingItem ? -1.15F : -0.85F;
            this.rightArm.yRot = -0.35F;
            this.rightArm.zRot = 0.0F;
        }

        // 平滑右手揮砍動畫（與原版玩家 HumanoidModel.setupAttackAnimation 同步，避免 Illager 舉過頭瞬移）
        if (state.swingAnimation > 0.0F && !state.isHoldingBow && !state.isHoldingCrossbow) {
            float swing = state.swingAnimation;
            this.body.yRot = Mth.sin(Mth.sqrt(swing) * (float) (Math.PI * 2.0D)) * 0.2F;
            this.rightArm.z = Mth.sin(this.body.yRot) * 5.0F;
            this.rightArm.x = -Mth.cos(this.body.yRot) * 5.0F;
            this.leftArm.z = -Mth.sin(this.body.yRot) * 5.0F;
            this.leftArm.x = Mth.cos(this.body.yRot) * 5.0F;
            this.rightArm.yRot += this.body.yRot;
            this.leftArm.yRot += this.body.yRot;
            this.leftArm.xRot += this.body.yRot;

            float inv = 1.0F - swing;
            float easeOutQuart = 1.0F - inv * inv * inv * inv;
            float aa = Mth.sin(easeOutQuart * (float) Math.PI);
            float bb = Mth.sin(swing * (float) Math.PI) * -(this.head.xRot - 0.7F) * 0.75F;
            this.rightArm.xRot -= aa * 1.2F + bb;
            this.rightArm.yRot += this.body.yRot * 2.0F;
            this.rightArm.zRot += Mth.sin(swing * (float) Math.PI) * -0.4F;
        }

        if (state.isCrouching && !state.isRiding) {
            this.body.xRot = 0.5F;
            this.rightArm.xRot += 0.4F;
            this.leftArm.xRot += 0.4F;
            this.rightLeg.z += 4.0F;
            this.leftLeg.z += 4.0F;
            this.head.y += 4.2F;
            this.body.y += 3.2F;
            this.rightArm.y += 3.2F;
            this.leftArm.y += 3.2F;
        }

        this.crossedArms.visible = state.shouldCrossArms && state.swingAnimation <= 0.0F;
        this.rightArm.visible = !this.crossedArms.visible;
        this.leftArm.visible = !this.crossedArms.visible;
        this.coat.visible = !state.hasChestplate;

        if (state.isBlocking) {
            this.leftArm.xRot = -1.25F;
            this.leftArm.yRot = 0.35F;
            this.leftArm.zRot = -0.08F;
        }

        if (state.isEatingFood) {
            float chew = Mth.sin(state.eatingAnimTicks * 1.4F) * 0.14F;
            this.leftArm.xRot = -1.35F + chew;
            this.leftArm.yRot = 0.55F;
            this.leftArm.zRot = -0.15F;
        }

        if (state.isCelebrating && !state.isAggressive) {
            float wave = Mth.sin(state.ageInTicks * 0.45F) * 0.28F;
            this.rightArm.xRot = -2.65F;
            this.rightArm.yRot = 0.15F;
            this.rightArm.zRot = 0.2F + wave;
            if (!state.isEatingFood) {
                this.leftArm.xRot = -2.45F;
                this.leftArm.yRot = -0.15F;
                this.leftArm.zRot = -0.2F - wave;
            }
        }
    }
}