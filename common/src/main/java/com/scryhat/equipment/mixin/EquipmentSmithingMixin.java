package com.scryhat.equipment.mixin;

import com.scryhat.equipment.EquipmentState;
import com.scryhat.equipment.EquipmentRules;
import com.scryhat.equipment.EquipmentSmithing;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SmithingTransformRecipe.class)
abstract class EquipmentSmithingMixin {
    @Inject(method = "assemble(Lnet/minecraft/world/item/crafting/SmithingRecipeInput;)Lnet/minecraft/world/item/ItemStack;",
            at = @At("RETURN"), cancellable = true)
    private void equipment$preserveEquipment(SmithingRecipeInput input, CallbackInfoReturnable<ItemStack> callback) {
        var result = callback.getReturnValue();
        if (result.isEmpty() || !input.base().has(DataComponents.CUSTOM_DATA)) return;
        if (input.template().is(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE)) {
            callback.setReturnValue(EquipmentSmithing.upgrade(EquipmentRules.smithingRules(), input.base(), result));
        } else if (EquipmentState.lockedOrInvalid(input.base())) {
            callback.setReturnValue(ItemStack.EMPTY);
        }
    }
}
