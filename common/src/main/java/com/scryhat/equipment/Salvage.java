package com.scryhat.equipment;

import com.scryhat.equipment.EquipmentRules.Goods;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class Salvage {
    private static final Identifier CAPACITY = Identifier.parse("wayward_realms_enchanting:enchantment_capacity");

    public enum Status {
        READY(""), EMPTY("Place items in Offer"),
        INVALID("Cannot salvage this item"), PENDING("Payout not defined for this equipment"),
        OVERFLOW("Payout exceeds nine slots"), FULL("Not enough inventory space"), DISABLED("Salvage unavailable");

        public final String text;
        Status(String text) { this.text = text; }
    }

    public record Quote(Status status, List<ItemStack> payout) {
        public Quote(Status status) { this(status, List.of()); }
    }

    public static Quote quote(EquipmentRules rules, List<ItemStack> inputs) {
        if (rules.materials().isEmpty()) return new Quote(Status.DISABLED);
        if (inputs.stream().allMatch(ItemStack::isEmpty)) return new Quote(Status.EMPTY);
        var totals = new LinkedHashMap<String, Long>();
        for (var stack : inputs) {
            if (stack.isEmpty()) continue;
            var state = rules.inspect(stack).orElse(null);
            if (state == null || stack.getCount() > stack.getMaxStackSize()) return new Quote(Status.INVALID);
            var materials = rules.materials().get(state.base());
            if (materials == null) return new Quote(Status.INVALID);
            add(totals, materials, stack.getCount());
            if (state.reinforced() && state.tier() >= 2 && rules.items().get(state.base()).armor()) {
                if (state.tier() != 2 || state.unique().isEmpty() && state.explicit().size() > 2) {
                    return new Quote(Status.PENDING);
                }
                fragments(totals, state, stack);
            }
        }
        var payout = new ArrayList<ItemStack>();
        for (var entry : totals.entrySet()) {
            Item item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(entry.getKey())).orElseThrow();
            var template = item.getDefaultInstance();
            long left = entry.getValue();
            while (left > 0) {
                if (payout.size() == 9) return new Quote(Status.OVERFLOW);
                int count = (int) Math.min(left, template.getMaxStackSize());
                payout.add(template.copyWithCount(count));
                left -= count;
            }
        }
        return payout.isEmpty() ? new Quote(Status.INVALID) : new Quote(Status.READY, List.copyOf(payout));
    }

    private static void add(Map<String, Long> totals, List<Goods> goods, int count) {
        for (var g : goods) totals.merge(g.item(), (long) g.count() * count, Long::sum);
    }

    private static void fragments(Map<String, Long> totals, EquipmentState state, ItemStack stack) {
        long n = stack.getCount();
        if (state.unique().isPresent()) {
            fragment(totals, "refinement", 3 * n);
            fragment(totals, "excision", 3 * n);
            fragment(totals, "attunement", 2 * n);
        } else if (state.explicit().size() == 2) {
            fragment(totals, "alteration", 2 * n);
            fragment(totals, "ascension", n);
            fragment(totals, "purification", n);
        } else {
            fragment(totals, "augmentation", n);
            if (!state.explicit().isEmpty()) fragment(totals, "alteration", n);
        }
        if (BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(CAPACITY)
                .filter(type -> Integer.valueOf(3).equals(stack.get(type))).isPresent()) fragment(totals, "refinement", n);
    }

    private static void fragment(Map<String, Long> totals, String name, long count) {
        totals.merge("scryhat_equipment:" + name + "_fragment", count, Long::sum);
    }

    // Simulate all merges before any live slot is changed. No partial awards or overflow drops.
    public static Optional<List<ItemStack>> deposit(List<ItemStack> inventory, List<ItemStack> payout) {
        var result = inventory.stream().map(ItemStack::copy).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        for (var stack : payout) {
            int left = stack.getCount();
            for (var target : result) {
                if (!ItemStack.isSameItemSameComponents(target, stack)) continue;
                int moved = Math.min(left, Math.max(0, target.getMaxStackSize() - target.getCount()));
                target.grow(moved);
                left -= moved;
                if (left == 0) break;
            }
            if (left > 0) {
                int empty = result.indexOf(ItemStack.EMPTY);
                if (empty < 0) return Optional.empty();
                result.set(empty, stack.copyWithCount(left));
            }
        }
        return Optional.of(result);
    }
}
