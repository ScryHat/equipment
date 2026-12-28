package com.scryhat.equipment.mixin;

import com.scryhat.equipment.EquipmentState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
abstract class GildedEnchantingMixin {
    @Inject(method = "isEnchantable", at = @At("HEAD"), cancellable = true)
    private void equipment$preventEnchanting(CallbackInfoReturnable<Boolean> ci) {
        if (EquipmentState.lockedOrInvalid((ItemStack) (Object) this)) ci.setReturnValue(false);
    }
}
