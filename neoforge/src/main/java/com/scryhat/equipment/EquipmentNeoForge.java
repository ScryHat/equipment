package com.scryhat.equipment;

import net.neoforged.fml.common.Mod;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Equipment.MOD_ID)
public final class EquipmentNeoForge {
    public EquipmentNeoForge(IEventBus bus) {
        var blocks = DeferredRegister.createBlocks(Equipment.MOD_ID);
        var items = DeferredRegister.createItems(Equipment.MOD_ID);
        var menus = DeferredRegister.create(Registries.MENU, Equipment.MOD_ID);
        items.registerSimpleBlockItem(blocks.registerBlock(ArtificerBlock.ID.getPath(), ArtificerBlock::new));
        items.registerSimpleBlockItem(blocks.registerBlock(GildingBlock.ID.getPath(), GildingBlock::new));
        items.registerSimpleItem(GildingBlock.BAR.getPath());
        for (var stone : Stone.values()) items.registerItem(stone.path(), props -> new Stone.Currency(props, stone));
        for (String name : Equipment.FRAGMENTS) items.registerSimpleItem(name + "_fragment");
        ArtificerBlock.bind(menus.register(ArtificerBlock.ID.getPath(),
                () -> IMenuTypeExtension.create((id, inv, data) -> new ArtificerMenu(id, inv))));
        GildingBlock.bind(menus.register(GildingBlock.ID.getPath(),
                () -> IMenuTypeExtension.create((id, inv, data) -> new GildingMenu(id, inv))));
        blocks.register(bus);
        items.register(bus);
        menus.register(bus);
        if (FMLEnvironment.getDist().isClient()) EquipmentNeoForgeClient.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1")
                .playToClient(EquipmentView.TYPE, EquipmentView.CODEC, (view, context) ->
                        context.enqueueWork(() -> EquipmentNeoForgeClient.receive(view))));
        var sync = new EquipmentView.Sync();
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> sync.tick(event.getServer(), PacketDistributor::sendToPlayer));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> EquipmentCommands.register(event.getDispatcher()));
    }
}
