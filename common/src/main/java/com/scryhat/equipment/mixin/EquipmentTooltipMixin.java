package com.scryhat.equipment.mixin;

import com.scryhat.equipment.client.EquipmentDisplay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(Screen.class)
abstract class EquipmentTooltipMixin {
    @Inject(method = "getTooltipFromItem", at = @At("RETURN"), cancellable = true)
    private static void equipment$equipment(Minecraft client, ItemStack stack, CallbackInfoReturnable<List<Component>> result) {
        result.setReturnValue(EquipmentDisplay.tooltip(client, stack, result.getReturnValue()));
    }
}
