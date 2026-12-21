package com.example.examplemod.client;
import net.minecraft.client.model.monster.illager.IllagerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

public class VillageDruidModel extends IllagerModel<VillageDruidRenderer.MyRenderState> {
    private final ModelPart arms;
    private final ModelPart rightArm;
    private final ModelPart leftArm;

    public VillageDruidModel(ModelPart root) {
        super(root);
        root.getChild("head").getChild("hat").visible = true;
        this.arms = root.getChild("arms");
        this.rightArm = root.getChild("right_arm");
        this.leftArm = root.getChild("left_arm");
    }

    @Override
    public void setupAnim(VillageDruidRenderer.MyRenderState state) {
        super.setupAnim(state);

        if (!state.isCasting) {
            if (state.isCelebrating) {
                this.arms.visible = false;
                this.rightArm.visible = true;
                this.leftArm.visible = true;
                float wave = Mth.sin(state.ageInTicks * 0.45F) * 0.25F;
                this.rightArm.xRot = -2.5F;
                this.leftArm.xRot = -2.5F;
                this.rightArm.yRot = -0.2F;
                this.leftArm.yRot = 0.2F;
                this.rightArm.zRot = 0.25F + wave;
                this.leftArm.zRot = -0.25F - wave;
                return;
            }
            this.arms.visible = true;
            this.rightArm.visible = false;
            this.leftArm.visible = false;
            return;
        }

        this.arms.visible = false;
        this.rightArm.visible = true;
        this.leftArm.visible = true;

        float pulse = Mth.sin(state.castProgress * Mth.PI);

        switch (state.spellType) {
            case 1 -> setupNatureBurst(pulse);
            case 2 -> setupNatureBurst(pulse);
            case 4, 6 -> setupHealingLight(pulse);
            case 5 -> setupNatureSummon(pulse);
            default -> setupThornBinding(pulse);
        }
    }

    private void setupThornBinding(float pulse) {
        this.rightArm.xRot = -1.3F - pulse * 0.25F;
        this.rightArm.yRot = -0.18F;
        this.rightArm.zRot = 0.05F;

        this.leftArm.xRot = -0.35F;
        this.leftArm.yRot = 0.35F;
        this.leftArm.zRot = -0.2F;
    }

    private void setupNatureBurst(float pulse) {
        float armPitch = -1.35F - pulse * 0.45F;

        this.rightArm.xRot = armPitch;
        this.leftArm.xRot = armPitch;
        this.rightArm.yRot = -0.4F - pulse * 0.15F;
        this.leftArm.yRot = 0.4F + pulse * 0.15F;
        this.rightArm.zRot = 0.12F;
        this.leftArm.zRot = -0.12F;
    }

    private void setupHealingLight(float pulse) {
        this.rightArm.xRot = -0.75F - pulse * 0.15F;
        this.leftArm.xRot = -0.75F - pulse * 0.15F;
        this.rightArm.yRot = -0.55F;
        this.leftArm.yRot = 0.55F;
        this.rightArm.zRot = 0.18F;
        this.leftArm.zRot = -0.18F;
    }

    private void setupNatureSummon(float pulse) {
        this.rightArm.xRot = -1.15F - pulse * 0.3F;
        this.leftArm.xRot = -1.15F - pulse * 0.3F;
        this.rightArm.yRot = -0.65F;
        this.leftArm.yRot = 0.65F;
        this.rightArm.zRot = 0.22F;
        this.leftArm.zRot = -0.22F;
    }

    
}