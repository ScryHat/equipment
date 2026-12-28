package com.scryhat.equipment;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;

public record Binding(Holder<Attribute> attribute, Operation operation) {
    boolean percentage() { return operation != Operation.ADD_VALUE; }

    Identifier modifierId() {
        var key = attribute.unwrapKey().orElseThrow().identifier();
        return Identifier.fromNamespaceAndPath(Equipment.MOD_ID,
                "gear/" + operation.getSerializedName() + "/" + key.getNamespace() + "/" + key.getPath());
    }

    void apply(ServerPlayer player, double amount) {
        var instance = player.getAttribute(attribute);
        if (instance != null) apply(instance, amount);
    }

    void apply(AttributeInstance instance, double amount) {
        var id = modifierId();
        var modifier = new AttributeModifier(id, percentage() ? amount / 100 : amount, operation);
        if (!modifier.equals(instance.getModifier(id))) instance.addOrUpdateTransientModifier(modifier);
    }

    void remove(ServerPlayer player) {
        var instance = player.getAttribute(attribute);
        if (instance != null) instance.removeModifier(modifierId());
    }
}
