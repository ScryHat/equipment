package com.scryhat.equipment;

import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Optional;

/** Enchanting remains optional and is the sole writer of its capacity component. */
public final class EnchantingSlots {
    private static final Identifier CAPACITY = Identifier.parse("wayward_realms_enchanting:enchantment_capacity");
    private record Api(Method canAdd, Method tryAdd) {}
    private static final Optional<Api> API = lookup();

    private static Optional<Api> lookup() {
        try {
            var owner = Class.forName("dev.waywardrealms.enchanting.data.EquipmentCapacity", false,
                    EnchantingSlots.class.getClassLoader());
            return Optional.of(new Api(owner.getMethod("canAddSlot", ItemStack.class),
                    owner.getMethod("tryAddSlot", ItemStack.class)));
        } catch (ClassNotFoundException absent) {
            return Optional.empty();
        } catch (NoSuchMethodException | LinkageError incompatible) {
            LogUtils.getLogger().warn("Jeweller's Orb needs a compatible Enchanting build", incompatible);
            return Optional.empty();
        }
    }

    private static boolean invoke(Method method, ItemStack stack) {
        try {
            return Boolean.TRUE.equals(method.invoke(null, stack));
        } catch (IllegalAccessException | InvocationTargetException | LinkageError error) {
            LogUtils.getLogger().error("Enchanting refused a slot operation; no payment taken", error);
            return false;
        }
    }

    public static int capacity(ItemStack stack) {
        var type = BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(CAPACITY);
        if (API.isEmpty() || type.isEmpty()) return 0;
        return stack.get(type.get()) instanceof Integer count ? count : 1;
    }

    public static boolean canAdd(ItemStack item) {
        return API.filter(api -> invoke(api.canAdd, item)).isPresent();
    }

    public static boolean add(ItemStack original, ItemStack copy) {
        var type = BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(CAPACITY);
        if (type.isEmpty() || API.isEmpty() || !invoke(API.get().tryAdd, copy)) return false;
        // matchesIgnoringComponents rejects unequal map sizes before filtering (implicit 1 -> explicit 2).
        if (capacity(copy) != capacity(original) + 1 || capacity(copy) > 3
                || !ItemStack.isSameItem(original, copy) || original.getCount() != copy.getCount()
                || !original.getComponentsPatch().forget(type.get()::equals).equals(copy.getComponentsPatch().forget(type.get()::equals))) {
            LogUtils.getLogger().error("Unexpected Enchanting slot result; no payment taken");
            return false;
        }
        return true;
    }
}
