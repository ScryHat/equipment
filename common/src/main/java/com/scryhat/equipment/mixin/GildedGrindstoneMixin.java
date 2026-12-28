package com.scryhat.equipment.mixin;

import com.scryhat.equipment.EquipmentState;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GrindstoneMenu.class)
abstract class GildedGrindstoneMixin {
    @Inject(method = "computeResult", at = @At("HEAD"), cancellable = true)
    private void equipment$preventDisenchanting(ItemStack first, ItemStack second, CallbackInfoReturnable<ItemStack> ci) {
        if (EquipmentState.lockedOrInvalid(first) || EquipmentState.lockedOrInvalid(second)) ci.setReturnValue(ItemStack.EMPTY);
    }
}
