package com.example.examplemod;

import com.example.examplemod.entity.VillageDruidEntity;
import com.example.examplemod.entity.VillageMilitiaEntity;

import org.slf4j.Logger;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import com.mojang.serialization.Codec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.minecraft.world.inventory.MenuType;
import com.example.examplemod.menu.DruidCommandMenu;
import com.example.examplemod.menu.MilitiaEquipmentMenu;

@Mod("village_militia")
public class ExampleMod {
    public static final String MODID = "village_militia";
    public static final Logger LOGGER = LogUtils.getLogger();
    
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MODID);
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
        DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, MODID);
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> SUMMONED_IDLE_COMPANION =
        ATTACHMENT_TYPES.register(
            "summoned_idle_companion",
            () -> AttachmentType.builder(() -> false)
                .serialize(Codec.BOOL.fieldOf("summoned"))
                .sync(ByteBufCodecs.BOOL)
                .build()
        );
    public static final DeferredHolder<MenuType<?>, MenuType<MilitiaEquipmentMenu>> MILITIA_EQUIPMENT_MENU =
        MENUS.register("militia_equipment", () -> MilitiaEquipmentMenu.TYPE);
    public static final DeferredHolder<MenuType<?>, MenuType<DruidCommandMenu>> DRUID_COMMAND_MENU =
        MENUS.register("druid_command", () -> DruidCommandMenu.TYPE);

    public static final DeferredBlock<Block> EXAMPLE_BLOCK = BLOCKS.registerSimpleBlock("example_block", p -> p.mapColor(MapColor.STONE));
    public static final DeferredItem<BlockItem> EXAMPLE_BLOCK_ITEM = ITEMS.registerSimpleBlockItem("example_block", EXAMPLE_BLOCK);

    
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.SpawnEggItem> MILITIA_SPAWN_EGG = 
        ITEMS.registerItem("militia_spawn_egg",
            properties -> new net.minecraft.world.item.SpawnEggItem(
                properties.spawns(ModEntities.VILLAGE_MILITIA.get())
            )
    );

    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.SpawnEggItem> DRUID_SPAWN_EGG =
        ITEMS.registerItem("druid_spawn_egg",
            properties -> new net.minecraft.world.item.SpawnEggItem(
                properties.spawns(ModEntities.VILLAGE_DRUID.get())
            )
    );

    

    public ExampleMod(IEventBus modEventBus, ModContainer modContainer) {
        
        modEventBus.addListener(this::commonSetup);

        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        CREATIVE_MODE_TABS.register(modEventBus);
        MENUS.register(modEventBus);
        ATTACHMENT_TYPES.register(modEventBus);

        ModEntities.ENTITY_TYPES.register(modEventBus);
    
        modEventBus.addListener(this::registerEntityAttributes);
        modEventBus.addListener(this::registerSpawnPlacements);

        NeoForge.EVENT_BUS.register(this);

        modEventBus.addListener(this::addCreative);
    }

    private void registerEntityAttributes(net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent event) {
        event.put(ModEntities.VILLAGE_MILITIA.get(), VillageMilitiaEntity.createAttributes().build());
        event.put(ModEntities.VILLAGE_DRUID.get(), VillageDruidEntity.createAttributes().build());
    }

    private void registerSpawnPlacements(net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent event) {
        event.register(
            ModEntities.VILLAGE_DRUID.get(),
            net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS,
            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            (entityType, level, spawnReason, blockPos, random) -> true,
            net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent.Operation.REPLACE
        );
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("Village Militia common setup complete");
    }

    private void addCreative(BuildCreativeModeTabContentsEvent event) {
   
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(MILITIA_SPAWN_EGG.get());
            event.accept(DRUID_SPAWN_EGG.get());
        }
       
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        LOGGER.info("HELLO from server starting");
    }

    @net.neoforged.fml.common.EventBusSubscriber(modid = ExampleMod.MODID)
    public static class GameEvents {
        
        @net.neoforged.bus.api.SubscribeEvent
        public static void onIronGolemTarget(net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent event) {
            if (event.getEntity() instanceof net.minecraft.world.entity.animal.golem.IronGolem) {
                if (event.getNewAboutToBeSetTarget() instanceof VillageMilitiaEntity
                    || event.getNewAboutToBeSetTarget() instanceof VillageDruidEntity) {
                    event.setCanceled(true);
                }
            }
        }
    }

    
}

