package com.scryhat.equipment;

import net.fabricmc.api.ModInitializer;

public final class EquipmentFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        Equipment.initialize();
    }
}
