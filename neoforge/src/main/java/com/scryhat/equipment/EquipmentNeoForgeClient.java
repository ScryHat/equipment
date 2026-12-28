package com.scryhat.equipment;

import com.scryhat.equipment.client.ArtificerScreen;
import com.scryhat.equipment.client.EquipmentDisplay;
import com.scryhat.equipment.client.GildingScreen;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

final class EquipmentNeoForgeClient {
    static void register(IEventBus bus) {
        bus.addListener((RegisterMenuScreensEvent event) -> {
            event.register(ArtificerBlock.menu(), ArtificerScreen::new);
            event.register(GildingBlock.menu(), GildingScreen::new);
        });
    }

    static void receive(EquipmentView view) { EquipmentDisplay.receive(view); }
}
