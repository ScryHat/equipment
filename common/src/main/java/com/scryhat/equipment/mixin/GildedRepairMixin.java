package com.scryhat.equipment.mixin;

import com.scryhat.equipment.EquipmentState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RepairItemRecipe.class)
abstract class GildedRepairMixin {
    // This recipe creates a fresh, unmarked stack. Use the anvil or a repair kit instead.
    @Inject(method = "canCombine", at = @At("HEAD"), cancellable = true)
    private static void equipment$preventLockStripping(ItemStack first, ItemStack second, CallbackInfoReturnable<Boolean> ci) {
        if (EquipmentState.lockedOrInvalid(first) || EquipmentState.lockedOrInvalid(second)) ci.setReturnValue(false);
    }
}
