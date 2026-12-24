package com.example.examplemod.client;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.ModEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;

@Mod(value = ExampleMod.MODID, dist = Dist.CLIENT)
public class VillageMilitiaClient {
    private static final DependentDeferredRegister.EntityRenderers ENTITY_RENDERERS =
        DependentDeferredRegister.createEntityRenderers(ExampleMod.MODID);
    private static final DependentDeferredRegister.MenuScreen MENU_SCREENS =
        DependentDeferredRegister.createMenuScreens(ExampleMod.MODID);

    static {
        ENTITY_RENDERERS.registerRenderer(ModEntities.VILLAGE_MILITIA, VillageMilitiaRenderer::new);
        ENTITY_RENDERERS.registerRenderer(ModEntities.VILLAGE_DRUID, VillageDruidRenderer::new);
        MENU_SCREENS.registerScreen(ExampleMod.MILITIA_EQUIPMENT_MENU, MilitiaEquipmentScreen::new);
        MENU_SCREENS.registerScreen(ExampleMod.DRUID_COMMAND_MENU, DruidCommandScreen::new);
    }

    public VillageMilitiaClient(IEventBus modEventBus) {
        ENTITY_RENDERERS.register(modEventBus);
        MENU_SCREENS.register(modEventBus);
    }
}
