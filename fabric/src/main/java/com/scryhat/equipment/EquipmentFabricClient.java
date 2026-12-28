package com.scryhat.equipment;

import com.scryhat.equipment.client.ArtificerScreen;
import com.scryhat.equipment.client.GildingScreen;
import com.scryhat.equipment.client.EquipmentDisplay;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screens.MenuScreens;

public final class EquipmentFabricClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        MenuScreens.register(ArtificerBlock.menu(), ArtificerScreen::new);
        MenuScreens.register(GildingBlock.menu(), GildingScreen::new);
        ClientPlayNetworking.registerGlobalReceiver(EquipmentView.TYPE, (view, context) ->
                context.client().execute(() -> EquipmentDisplay.receive(view)));
    }
}
