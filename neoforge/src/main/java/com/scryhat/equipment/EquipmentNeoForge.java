package com.scryhat.equipment;

import net.neoforged.fml.common.Mod;

@Mod(Equipment.MOD_ID)
public final class EquipmentNeoForge {
    public EquipmentNeoForge() {
        Equipment.initialize();
    }
}
