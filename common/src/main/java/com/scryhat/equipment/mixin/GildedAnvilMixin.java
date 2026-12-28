package com.scryhat.equipment.mixin;

import com.scryhat.equipment.EquipmentState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AnvilMenu.class)
abstract class GildedAnvilMixin {
    @Inject(method = "createResult", at = @At("HEAD"), cancellable = true)
    private void equipment$protectEnchantments(CallbackInfo ci) {
        var menu = (AnvilMenu) (Object) this;
        var input = menu.getSlot(AnvilMenu.INPUT_SLOT).getItem();
        var addition = menu.getSlot(AnvilMenu.ADDITIONAL_SLOT).getItem();
        if (EquipmentState.lockedOrInvalid(addition) || (EquipmentState.lockedOrInvalid(input) || com.scryhat.equipment.Equipment.isArtifact(input))
                && (addition.isEnchanted() || addition.has(DataComponents.STORED_ENCHANTMENTS))) {
            menu.getSlot(AnvilMenu.RESULT_SLOT).set(ItemStack.EMPTY);
            ci.cancel();
        }
    }
}
