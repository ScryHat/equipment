package com.scryhat.equipment;

import java.util.function.Predicate;
import com.scryhat.equipment.EquipmentState.Roll;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.*;
import java.util.stream.Stream;

public final class Equipped {
    private static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND);

    private static Predicate<ItemStack> grip = stack -> false;

    public static synchronized void registerTwoHanded(Predicate<ItemStack> predicate) {
        grip = grip.or(predicate);
    }

    public static boolean twoHanded(ItemStack stack) {
        return !stack.isEmpty() && grip.test(stack);
    }

    public record Replacement(EquipmentSlot slot, Holder<Attribute> attribute, AttributeModifier modifier) {}
    public record Result(Map<String, Long> totals, List<String> sources, boolean twoHanded, Set<Replacement> replaced, Map<Binding, Double> amounts) {
        public long total(String stat) { return totals.getOrDefault(stat, 0L); }

        public List<String> summary(EquipmentRules rules) {
            var lines = new ArrayList<String>();
            new TreeMap<>(totals).forEach((stat, value) -> {
                var family = rules.families().values().stream().filter(f -> f.enabled() && f.stat().equals(stat))
                        .findFirst().orElseThrow();
                lines.add(stat.replace('_', ' ') + ": +" + EquipmentView.format(family.scale(), value) + family.unit());
            });
            return List.copyOf(lines);
        }
    }

    public static Result resolve(ServerPlayer player) {
        return resolve(player, EquipmentRules.current(player.level().getServer()), twoHanded(player.getMainHandItem()));
    }

    public static Result resolve(ServerPlayer player, EquipmentRules rules, boolean twoHanded) {
        return resolve(player::getItemBySlot, rules, twoHanded);
    }

    static Result resolve(java.util.function.Function<EquipmentSlot, ItemStack> slots, EquipmentRules rules, boolean twoHanded) {
        var amounts = new HashMap<Binding, Double>();
        var totals = new HashMap<String, Long>();
        var sources = new ArrayList<String>();
        var replaced = new HashSet<Replacement>();
        for (var slot : SLOTS) {
            if (twoHanded && slot == EquipmentSlot.OFFHAND) continue;
            var stack = slots.apply(slot);
            if (stack.isEmpty()) continue;
            var state = rules.inspect(stack).orElse(null);
            if (state == null) continue;
            var gear = rules.items().get(state.base());
            if (!gear.slot().equals(slot.getName()) && !(gear.slot().equals("hand") && slot.getType() == EquipmentSlot.Type.HAND)) continue;
            if (state.activeImplicit().isPresent() && !gear.replace().isEmpty()) {
                stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).forEach(slot, (attr, modifier) -> {
                    if (!attr.equals(Attributes.ARMOR) && !attr.equals(Attributes.ARMOR_TOUGHNESS)
                            && gear.replace().contains(modifier.id().toString())) replaced.add(new Replacement(slot, attr, modifier));
                });
            }
            int scale = twoHanded && slot == EquipmentSlot.MAINHAND ? 2 : 1;
            Stream.of(state.activeImplicit().stream(), state.explicit().stream(), state.signature().stream())
                    .flatMap(s -> s).forEach(roll -> add(rules, amounts, totals, sources, slot, scale, roll));
        }
        return new Result(Map.copyOf(totals), List.copyOf(sources), twoHanded, Set.copyOf(replaced), Map.copyOf(amounts));
    }

    private static void add(EquipmentRules rules, Map<Binding, Double> amounts, Map<String, Long> totals, List<String> sources,
                            EquipmentSlot slot, int scale, Roll roll) {
        var family = rules.families().get(roll.family());
        String stat = family.stat();
        long value = (long) roll.value() * (family.doubleTwoHanded() ? scale : 1);
        amounts.merge(family.binding(), (double) value / family.scale(), Double::sum);
        totals.merge(stat, value, Long::sum);
        sources.add(slot.getName() + " / " + roll.family().substring(roll.family().indexOf(':') + 1)
                + ": +" + EquipmentView.format(family.scale(), value) + family.unit() + " " + stat.replace('_', ' '));
    }

    private final Map<ServerPlayer, Set<Binding>> applied = new WeakHashMap<>();
    private final Map<ServerPlayer, Set<Replacement>> suppressed = new WeakHashMap<>();

    public void apply(ServerPlayer player, Result result) {
        float previousMaximum = player.getMaxHealth();
        for (var old : suppressed.getOrDefault(player, Set.of())) {
            if (result.replaced.contains(old)) continue;
            var instance = player.getAttribute(old.attribute);
            if (instance == null || instance.hasModifier(old.modifier.id())) continue;
            player.getItemBySlot(old.slot).forEachModifier(old.slot, (attribute, modifier) -> {
                if (old.attribute.equals(attribute) && old.modifier.id().equals(modifier.id())) {
                    instance.addOrUpdateTransientModifier(modifier);
                }
            });
        }
        suppressed.put(player, result.replaced);
        for (var replacement : result.replaced) {
            var instance = player.getAttribute(replacement.attribute);
            if (instance != null && replacement.modifier.equals(instance.getModifier(replacement.modifier.id()))) {
                instance.removeModifier(replacement.modifier.id());
            }
        }
        for (var binding : applied.getOrDefault(player, Set.of())) {
            if (!result.amounts.containsKey(binding)) binding.remove(player);
        }
        result.amounts.forEach((binding, value) -> binding.apply(player, value));
        applied.put(player, result.amounts.keySet());
        if (player.getMaxHealth() < previousMaximum && player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }
}
