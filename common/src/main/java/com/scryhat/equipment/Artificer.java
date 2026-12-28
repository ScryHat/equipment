package com.scryhat.equipment;

import com.scryhat.equipment.Equipment;
import com.scryhat.equipment.EquipmentState.Roll;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Optional;

import static com.scryhat.equipment.Stone.*;

public final class Artificer {
    public enum Reason {
        READY(""), GEAR("Place gear"), CURRENCY("Place currency"), INVALID("Ineligible gear"),
        LOCKED("Permanently locked"), UNIQUE("Unique: Divine or Blessed only"),
        COMMON("Requires Common gear"), MAGIC("Requires Magic gear"), RARE("Requires Rare gear"),
        SUPPORT("Needs Enchanting"), CAPACITY("All slots unlocked"), EMPTY("No explicit to modify"),
        POOL("No eligible family"), IMPLICIT("No variable implicit"), CAPPED("No eligible tier"),
        LOWER("Requires higher tier"), DIRTY("Requires clean Common gear"), XP("Not enough levels");

        public final String text;
        Reason(String text) { this.text = text; }
    }

    public record Quote(Reason reason, int affected) {
        public Quote(Reason reason) { this(reason, 0); }
    }

    private static final Identifier BINDINGS = Identifier.parse("wayward_realms_enchanting:bound_slots");

    private static <T> boolean bound(ItemStack item, DataComponentType<T> type) {
        T bindings = item.get(type);
        if (bindings == null) return false;
        // An empty Enchanting component is not an occupied slot. Unknown formats fail closed.
        return type.codecOrThrow().encodeStart(NbtOps.INSTANCE, bindings).result()
                .filter(tag -> tag instanceof CompoundTag slots && slots.isEmpty()).isEmpty();
    }

    public static Quote quote(EquipmentRules rules, ItemStack item, Stone stone, int levels) {
        if (item.isEmpty()) return new Quote(Reason.GEAR);
        if (stone == null) return new Quote(Reason.CURRENCY);
        var state = rules.inspect(item).orElse(null);
        if (state == null || item.getCount() != 1 || state.kind().equals("artifact")
                && (item.isDamageableItem() || item.isEnchanted())) return new Quote(Reason.INVALID);
        if (state.locked()) return new Quote(Reason.LOCKED);
        if (state.unique().isPresent() && stone != DIVINE && stone != BLESSED) return new Quote(Reason.UNIQUE);
        var rolls = state.explicit();
        int mask = (1 << rolls.size()) - 1;
        switch (stone) {
            case TRANSMUTATION, REGAL -> {
                if (stone == TRANSMUTATION && !rolls.isEmpty()) return new Quote(Reason.COMMON);
                if (stone == REGAL && rolls.size() != 1) return new Quote(Reason.MAGIC);
                if (EquipmentRoller.crafting(rules, state).compatible(rolls).isEmpty()) return new Quote(Reason.POOL);
            }
            case AUGMENTATION, CHAOS, ELEVATION -> {
                if (stone == AUGMENTATION && rolls.size() != 1) return new Quote(Reason.MAGIC);
                if (stone == CHAOS && rolls.size() != 2) return new Quote(Reason.RARE);
                mask = 0;
                for (int i = 0; i < rolls.size(); i++) {
                    var roll = rolls.get(i);
                    if (stone == ELEVATION) {
                        if (roll.tier() < state.tier() && rules.families().get(roll.family()).tiers().containsKey(roll.tier() + 1)) {
                            mask |= 1 << i;
                        }
                    } else {
                        var retained = new ArrayList<>(rolls);
                        retained.remove(i);
                        if (!EquipmentRoller.crafting(rules, state).compatible(retained).isEmpty()) mask |= 1 << i;
                    }
                }
                if (mask == 0) return new Quote(rolls.isEmpty() ? Reason.EMPTY : stone == ELEVATION ? Reason.CAPPED : Reason.POOL);
            }
            case JEWELLERS -> {
                if (state.kind().equals("artifact")) return new Quote(Reason.INVALID);
                int capacity = EnchantingSlots.capacity(item);
                if (capacity == 0) return new Quote(Reason.SUPPORT);
                if (capacity >= 3) return new Quote(Reason.CAPACITY);
                if (!EnchantingSlots.canAdd(item)) return new Quote(Reason.INVALID);
                mask = capacity;
            }
            case BLESSED -> {
                var roll = state.activeImplicit().orElse(null);
                if (roll == null) return new Quote(Reason.IMPLICIT);
                var range = rules.families().get(roll.family()).tiers().get(roll.tier());
                if (range.min() == range.max()) return new Quote(Reason.IMPLICIT);
            }
            case DIVINE, ANNULMENT, SCOURING -> {
                if (rolls.isEmpty()) return new Quote(Reason.EMPTY);
            }
            default -> {
                if (state.tier() >= stone.tier) return new Quote(Reason.LOWER);
                var bindings = BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(BINDINGS);
                if (!rolls.isEmpty() || item.isEnchanted() || bindings.filter(type -> bound(item, type)).isPresent()
                        || Equipment.resilienceApplications(item) != 0) return new Quote(Reason.DIRTY);
                var gear = rules.items().get(state.base());
                if (gear.armor() && gear.durability() == 0) return new Quote(Reason.INVALID);
                if (!EquipmentRoller.possible(rules, reinforced(state, stone))) return new Quote(Reason.POOL);
                mask = (gear.durability() > 0 && gear.durability() != item.getMaxDamage() ? 1 : 0) | (gear.implicit() != null
                        && rules.families().get(gear.implicit()).eligible(stone.tier) && state.activeImplicit().isEmpty() ? 2 : 0);
            }
        }
        return levels < stone.levels() ? new Quote(Reason.XP) : new Quote(Reason.READY, mask);
    }

    private static EquipmentRules.Loot reinforced(EquipmentState state, Stone stone) {
        return new EquipmentRules.Loot(state.base(), stone.tier, 0, 0, null, true);
    }

    private static Roll reroll(EquipmentRules rules, Roll roll, int tier, RandomSource random) {
        var family = rules.families().get(roll.family());
        return EquipmentRoller.rollRange(family, family.tiers().get(tier), random);
    }

    // Only called after revalidation. All writes go to a detached stack until the menu commits.
    public static ItemStack result(EquipmentRules rules, ItemStack input, Stone stone, Quote quote, RandomSource random) {
        if (quote.reason != Reason.READY) throw new IllegalArgumentException("Ineligible Artificer operation");
        var state = rules.inspect(input).orElseThrow();
        var output = input.copy();
        var rolls = new ArrayList<>(state.explicit());
        Optional<Roll> implicit = state.activeImplicit();
        switch (stone) {
            case TRANSMUTATION, REGAL -> rolls.add(EquipmentRoller.crafting(rules, state).add(rolls, random));
            case AUGMENTATION, CHAOS, ELEVATION -> {
                int index = quote.affected == 3 ? random.nextInt(2) : Integer.numberOfTrailingZeros(quote.affected);
                Roll old = rolls.remove(index);
                rolls.add(index, stone == ELEVATION ? reroll(rules, old, old.tier() + 1, random)
                        : EquipmentRoller.crafting(rules, state).add(rolls, random));
            }
            case DIVINE -> rolls.replaceAll(roll -> reroll(rules, roll, roll.tier(), random));
            case ANNULMENT -> rolls.remove(random.nextInt(rolls.size()));
            case SCOURING -> rolls.clear();
            case BLESSED -> implicit = implicit.map(roll -> reroll(rules, roll, roll.tier(), random));
            case JEWELLERS -> {
                return EnchantingSlots.add(input, output) ? output : ItemStack.EMPTY;
            }
            default -> {
                var gear = rules.items().get(state.base());
                if (gear.armor()) {
                    output.set(DataComponents.MAX_DAMAGE, gear.durability());
                    implicit = implicit.or(() -> EquipmentRoller.generate(rules, reinforced(state, stone), random).implicit());
                }
            }
        }
        if (state.kind().equals("artifact")) output.set(DataComponents.MAX_STACK_SIZE, 1);
        new EquipmentState(1, state.base(), state.gear(), state.kind(), stone.tier > 0 ? stone.tier : state.tier(),
                stone.tier > 0 || state.reinforced(), false, rolls, implicit, state.unique(), state.signature()).write(output);
        return output;
    }
}
