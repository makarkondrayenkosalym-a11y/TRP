package com.makarkondrayenkosalym.trp;

import com.makarkondrayenkosalym.trp.client.TripodModel;
import com.makarkondrayenkosalym.trp.client.TripodRenderer;
import com.makarkondrayenkosalym.trp.entity.TripodEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(TRP.MOD_ID)
public final class TRP {
    public static final String MOD_ID = "trp";

    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MOD_ID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);

    public static final RegistryObject<EntityType<TripodEntity>> TRIPOD =
            ENTITY_TYPES.register("tripod", () -> EntityType.Builder
                    .of(TripodEntity::new, MobCategory.MONSTER)
                    .sized(10.0F, 55.0F)
                    .clientTrackingRange(32)
                    .updateInterval(2)
                    .build("trp:tripod"));

    public static final RegistryObject<Item> TRIPOD_SPAWN_EGG =
            ITEMS.register("tripod_spawn_egg", () -> new ForgeSpawnEggItem(
                    TRIPOD, 0x34383A, 0x806344, new Item.Properties()
            ));

    public TRP() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITY_TYPES.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(this::registerEntityAttributes);
        modBus.addListener(this::addCreativeTabItems);
    }

    private void registerEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(TRIPOD.get(), TripodEntity.createAttributes().build());
    }

    private void addCreativeTabItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.SPAWN_EGGS)) {
            event.accept(TRIPOD_SPAWN_EGG);
        }
    }

    @Mod.EventBusSubscriber(modid = MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ClientEvents {
        private ClientEvents() {
        }

        @SubscribeEvent
        public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(TripodModel.LAYER_LOCATION, TripodModel::createBodyLayer);
        }

        @SubscribeEvent
        public static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(TRIPOD.get(), TripodRenderer::new);
        }
    }
}