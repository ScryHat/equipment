package com.scryhat.equipment;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public final class EquipmentSmithing {
    private EquipmentSmithing() {}

    /** Rebind only a valid stamp copied by a successful smithing transform. */
    public static ItemStack upgrade(EquipmentRules rules, ItemStack base, ItemStack result) {
        if (result.isEmpty()) return ItemStack.EMPTY;
        var parsed = EquipmentState.read(base);
        if (parsed.isError()) return ItemStack.EMPTY;
        var state = parsed.getOrThrow().orElse(null);
        if (state == null) return result;
        if (state.locked() || base.getCount() != 1 || result.getCount() != 1 || rules.inspect(base).isEmpty()
                || !base.get(DataComponents.CUSTOM_DATA).equals(result.get(DataComponents.CUSTOM_DATA))) {
            return ItemStack.EMPTY;
        }
        var source = rules.items().get(state.base());
        var target = rules.items().get(EquipmentState.itemId(result));
        if (target == null || !source.id().equals(target.id()) && !source.smithingTargets().contains(target.id())) {
            return ItemStack.EMPTY;
        }
        var upgraded = result.copy();
        CustomData.update(DataComponents.CUSTOM_DATA, upgraded, tag -> {
            var stamp = (CompoundTag) tag.get(EquipmentState.KEY);
            stamp.putString("base", EquipmentState.itemId(upgraded));
            stamp.putString("gear", target.id());
        });
        return rules.inspect(upgraded).isPresent() ? upgraded : ItemStack.EMPTY;
    }
}
