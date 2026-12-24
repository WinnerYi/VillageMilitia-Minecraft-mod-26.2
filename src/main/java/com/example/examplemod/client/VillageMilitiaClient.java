package com.example.examplemod.client;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.ModEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@Mod(value = ExampleMod.MODID, dist = Dist.CLIENT)
public class VillageMilitiaClient {
    public VillageMilitiaClient(IEventBus modEventBus) {
        modEventBus.addListener(this::registerRenderers);
        modEventBus.addListener(this::registerMenuScreens);
    }

    private void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.VILLAGE_MILITIA.get(), VillageMilitiaRenderer::new);
        event.registerEntityRenderer(ModEntities.VILLAGE_DRUID.get(), VillageDruidRenderer::new);
    }

    private void registerMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ExampleMod.MILITIA_EQUIPMENT_MENU.get(), MilitiaEquipmentScreen::new);
        event.register(ExampleMod.DRUID_COMMAND_MENU.get(), DruidCommandScreen::new);
    }
}
