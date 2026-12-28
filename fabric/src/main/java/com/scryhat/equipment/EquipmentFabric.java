package com.scryhat.equipment;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import java.util.function.Function;

public final class EquipmentFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        station(ArtificerBlock.ID, ArtificerBlock::new);
        station(GildingBlock.ID, GildingBlock::new);
        var table = Registry.register(BuiltInRegistries.MENU, ArtificerBlock.ID,
                new MenuType<ArtificerMenu>(ArtificerMenu::new, FeatureFlags.VANILLA_SET));
        ArtificerBlock.bind(() -> table);
        var altar = Registry.register(BuiltInRegistries.MENU, GildingBlock.ID,
                new MenuType<GildingMenu>(GildingMenu::new, FeatureFlags.VANILLA_SET));
        GildingBlock.bind(() -> altar);
        item(GildingBlock.BAR.getPath(), Item::new);
        for (var stone : Stone.values()) item(stone.path(), props -> new Stone.Currency(props, stone));
        for (String name : Equipment.FRAGMENTS) item(name + "_fragment", Item::new);
        PayloadTypeRegistry.clientboundPlay().register(EquipmentView.TYPE, EquipmentView.CODEC);
        var sync = new EquipmentView.Sync();
        ServerTickEvents.END_SERVER_TICK.register(server -> sync.tick(server, ServerPlayNetworking::send));
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> EquipmentCommands.register(dispatcher));
    }

    private static void station(Identifier id, Function<BlockBehaviour.Properties, Block> create) {
        var block = Registry.register(BuiltInRegistries.BLOCK, id,
                create.apply(BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, id))));
        item(id.getPath(), props -> new BlockItem(block, props.useBlockDescriptionPrefix()));
    }

    private static void item(String path, Function<Item.Properties, Item> create) {
        var id = Identifier.fromNamespaceAndPath(Equipment.MOD_ID, path);
        Registry.register(BuiltInRegistries.ITEM, id, create.apply(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id))));
    }
}
