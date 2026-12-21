package com.example.examplemod.client;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.entity.VillageDruidEntity;

import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.model.monster.illager.IllagerModel;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.IllagerRenderState;
import net.minecraft.resources.Identifier;
import java.util.Map;

public class VillageDruidRenderer extends MobRenderer<
    VillageDruidEntity,
    VillageDruidRenderer.MyRenderState,
    IllagerModel<VillageDruidRenderer.MyRenderState>
> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        ExampleMod.MODID,
        "textures/entity/druid_man.png"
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
    }

    public static class MyRenderState extends IllagerRenderState {
        public boolean isCasting;
        public float castProgress;
        public int spellType;
        public boolean isCelebrating;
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
        state.isCasting = entity.isCasting();
        state.castProgress = entity.getCastProgress(partialTick);
        state.spellType = entity.getSpellType();
        state.isCelebrating = entity.isCelebrating();
        state.biomeType = entity.getBiomeType();
    }

    @Override
    public Identifier getTextureLocation(MyRenderState state) {
        if (state.biomeType == null) {
            return TEXTURE;
        }
        return BIOME_TEXTURES.getOrDefault(state.biomeType, TEXTURE);
    }
}