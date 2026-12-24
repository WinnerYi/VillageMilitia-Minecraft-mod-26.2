package com.example.examplemod.client;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.entity.VillageDruidEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Map;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.monster.illager.IllagerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.IllagerRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.monster.illager.AbstractIllager;

public class VillageDruidRenderer extends MobRenderer<
    VillageDruidEntity,
    VillageDruidRenderer.MyRenderState,
    IllagerModel<VillageDruidRenderer.MyRenderState>
> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        ExampleMod.MODID,
        "textures/entity/druid_man.png"
    );
    private static final Identifier ELDER_STAFF_TEXTURE = Identifier.fromNamespaceAndPath(
        ExampleMod.MODID,
        "textures/entity/elder_staff.png"
    );
    private static final Map<String, Identifier> BIOME_TEXTURES = Map.of(
        "desert", Identifier.fromNamespaceAndPath(ExampleMod.MODID, "textures/entity/druid_desert.png"),
        "snow", Identifier.fromNamespaceAndPath(ExampleMod.MODID, "textures/entity/druid_snow.png"),
        "taiga", Identifier.fromNamespaceAndPath(ExampleMod.MODID, "textures/entity/druid_taiga.png"),
        "savanna", Identifier.fromNamespaceAndPath(ExampleMod.MODID, "textures/entity/druid_savanna.png"),
        "jungle", Identifier.fromNamespaceAndPath(ExampleMod.MODID, "textures/entity/druid_jungle.png"),
        "swamp", Identifier.fromNamespaceAndPath(ExampleMod.MODID, "textures/entity/druid_swamp.png")
    );

    public VillageDruidRenderer(EntityRendererProvider.Context context) {
        super(
            context,
            new VillageDruidModel(context.bakeLayer(ModelLayers.EVOKER)),
            0.5F
        );
        this.addLayer(new DruidItemInHandLayer(this));
        this.addLayer(new ElderStaffLayer(this));
    }

    public static class MyRenderState extends IllagerRenderState {
        public boolean isCasting;
        public float castProgress;
        public int spellType;
        public boolean isCelebrating;
        public boolean isEatingFood;
        public boolean isEatingOffhand;
        public float eatingAnimTicks;
        public boolean isElder;
        public String biomeType = "plains";
    }

    @Override
    public MyRenderState createRenderState() {
        return new MyRenderState();
    }

    @Override
    public void extractRenderState(
        VillageDruidEntity entity,
        MyRenderState state,
        float partialTick
    ) {
        super.extractRenderState(entity, state, partialTick);
        HumanoidMobRenderer.extractHumanoidRenderState(
            entity,
            state,
            partialTick,
            this.itemModelResolver
        );
        state.mainArm = HumanoidArm.RIGHT;
        state.isCasting = entity.isCasting();
        state.castProgress = entity.getCastProgress(partialTick);
        state.spellType = entity.getSpellType();
        state.isCelebrating = entity.isCelebrating();
        state.isEatingFood = entity.isEatingFood();
        state.isEatingOffhand = entity.isEatingOffhand();
        state.eatingAnimTicks = entity.getEatingAnimationTicks() + partialTick;
        state.isElder = entity.isElder();
        if (state.isEatingFood) {
            if (state.isEatingOffhand) {
                state.rightHandItemState.clear();
            } else {
                state.leftHandItemState.clear();
            }
        } else {
            state.rightHandItemState.clear();
            state.leftHandItemState.clear();
        }
        boolean shouldCrossArms = !state.isElder
            && !state.isCasting
            && !state.isCelebrating
            && !state.isEatingFood;
        state.armPose = shouldCrossArms
            ? AbstractIllager.IllagerArmPose.CROSSED
            : AbstractIllager.IllagerArmPose.NEUTRAL;
        state.biomeType = entity.getBiomeType();
    }

    @Override
    public Identifier getTextureLocation(MyRenderState state) {
        if (state.biomeType == null) {
            return TEXTURE;
        }
        return BIOME_TEXTURES.getOrDefault(state.biomeType, TEXTURE);
    }

    private static final class DruidItemInHandLayer
        extends ItemInHandLayer<MyRenderState, IllagerModel<MyRenderState>> {
        private DruidItemInHandLayer(VillageDruidRenderer renderer) {
            super(renderer);
        }

        @Override
        public void submit(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int packedLight,
            MyRenderState state,
            float yRot,
            float xRot
        ) {
            if (!state.isInvisible && state.isEatingFood) {
                super.submit(poseStack, collector, packedLight, state, yRot, xRot);
            }
        }
    }

    private static final class ElderStaffLayer
        extends RenderLayer<MyRenderState, IllagerModel<MyRenderState>> {
        private final ElderStaffModel staffModel;

        private ElderStaffLayer(VillageDruidRenderer renderer) {
            super(renderer);
            this.staffModel = new ElderStaffModel(ElderStaffModel.createLayer().bakeRoot());
        }

        @Override
        public void submit(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int packedLight,
            MyRenderState state,
            float yRot,
            float xRot
        ) {
            boolean eatingMainHand = state.isEatingFood && !state.isEatingOffhand;
            if (state.isInvisible || !state.isElder || state.isCasting || state.isCelebrating || eatingMainHand) {
                return;
            }

            poseStack.pushPose();
            this.getParentModel().translateToHand(state, HumanoidArm.RIGHT, poseStack);
            // 對齊右手掌前緣握持點，避免穿進袖子
            poseStack.translate(-1.0F / 16.0F, 9.0F / 16.0F, -1.9F / 16.0F);
            // 精準抵銷右手前伸角度（-0.45 rad ≈ -25.8°），使拐杖端正直立撐地
            poseStack.rotateDegrees(Axis.XP, 25.8F);
            poseStack.scale(0.85F, 0.85F, 0.85F);
            collector.submitModel(
                this.staffModel,
                state,
                poseStack,
                RenderTypes.entitySolid(ELDER_STAFF_TEXTURE),
                packedLight,
                OverlayTexture.NO_OVERLAY,
                state.outlineColor
            );
            poseStack.popPose();
        }
    }

    private static final class ElderStaffModel extends EntityModel<MyRenderState> {
        private ElderStaffModel(ModelPart root) {
            super(root);
        }

        private static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            // 筆直木杖主幹（底部觸地，上方露出自然彎柄）
            root.addOrReplaceChild(
                "shaft",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 20.0F, 2.0F),
                PartPose.ZERO
            );
            // 拐杖彎柄頂端（往前自然彎出，不穿袖子）
            root.addOrReplaceChild(
                "crook_top",
                CubeListBuilder.create().texOffs(10, 0).addBox(-1.0F, -6.0F, -4.0F, 2.0F, 2.0F, 5.0F),
                PartPose.ZERO
            );
            // 拐杖彎勾前端
            root.addOrReplaceChild(
                "crook_tip",
                CubeListBuilder.create().texOffs(10, 10).addBox(-1.0F, -4.0F, -4.0F, 2.0F, 2.0F, 2.0F),
                PartPose.ZERO
            );
            // 德魯伊苔蘚木環裝飾
            root.addOrReplaceChild(
                "moss_collar",
                CubeListBuilder.create().texOffs(10, 16).addBox(
                    -1.0F, -3.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.2F)
                ),
                PartPose.ZERO
            );
            return LayerDefinition.create(mesh, 32, 32);
        }
    }
}
