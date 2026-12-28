package com.scryhat.equipment;

import com.scryhat.equipment.EquipmentRules.Family;
import com.scryhat.equipment.EquipmentRules.Loot;
import com.scryhat.equipment.EquipmentRules.Range;
import com.scryhat.equipment.EquipmentState.Roll;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;

public final class EquipmentRoller {
    private final EquipmentRules rules;
    private final Loot request;
    private final List<Family> pool;
    private final Optional<Family> implicit;

    private EquipmentRoller(EquipmentRules rules, Loot request) {
        this(rules, request, request.unique() == null ? rules.items().get(request.item()).families()
                : rules.uniques().get(request.unique()).families());
    }

    private EquipmentRoller(EquipmentRules rules, Loot request, List<String> ids) {
        this.rules = rules;
        this.request = request;
        var gear = rules.items().get(request.item());
        implicit = Optional.ofNullable(gear.implicit())
                .filter(id -> EquipmentState.permitsImplicit(gear.kind(), request.tier(), request.reinforced()))
                .map(rules.families()::get).filter(f -> f.eligible(request.tier()));
        var signature = Optional.ofNullable(request.unique()).map(rules.uniques()::get)
                .map(EquipmentRules.Unique::signature).map(rules.families()::get);
        pool = ids.stream().map(rules.families()::get).filter(f -> f.eligible(request.tier()))
                .filter(f -> implicit.filter(f::conflicts).isEmpty() && signature.filter(f::conflicts).isEmpty()).toList();
    }

    public static boolean possible(EquipmentRules rules, Loot request) {
        var generator = new EquipmentRoller(rules, request);
        if (generator.implicit.isPresent() && !generator.legal(generator.implicit.get(), false)) {
            return false;
        }
        if (request.unique() != null) {
            var signature = rules.families().get(rules.uniques().get(request.unique()).signature());
            if (!signature.eligible(request.tier()) || !generator.legal(signature, false)
                    || generator.implicit.filter(signature::conflicts).isPresent()) return false;
        }
        return request.count() == 0 || !generator.candidates(null).isEmpty();
    }

    private int weight(Family family, Range range) {
        if (family.tiers().size() == 1) return 1;
        return rules.weights().get(request.tier() - 1).get(range.tier() - 1);
    }

    private boolean legal(Family family, boolean guaranteed) {
        return guaranteed ? family.tiers().containsKey(request.tier())
                : family.tiers().values().stream().anyMatch(r -> weight(family, r) > 0);
    }

    private List<Family> candidates(Family first) {
        // Avoid a first draw that strands a required second roll.
        return pool.stream().filter(f -> legal(f, request.guarantee() > (first == null ? 0 : 1)))
                .filter(f -> first != null ? !f.conflicts(first) : request.count() < 2
                        || pool.stream().anyMatch(other -> !other.conflicts(f) && legal(other, request.guarantee() == 2)))
                .toList();
    }

    private static <T> T pick(List<T> choices, ToIntFunction<T> weight, RandomSource random) {
        long total = choices.stream().mapToLong(weight::applyAsInt).sum();
        double draw = random.nextDouble() * total;
        for (T choice : choices) {
            draw -= weight.applyAsInt(choice);
            if (draw < 0) return choice;
        }
        throw new IllegalArgumentException("No eligible equipment roll");
    }

    private Roll value(Family family, boolean guaranteed, RandomSource random) {
        var range = guaranteed ? family.tiers().get(request.tier())
                : pick(family.tiers().values().stream().sorted(java.util.Comparator.comparingInt(Range::tier)).toList(),
                        r -> weight(family, r), random);
        return rollRange(family, range, random);
    }

    public static Roll rollRange(Family family, Range range, RandomSource random) {
        return new Roll(family.id(), range.id(), range.tier(),
                random.nextIntBetweenInclusive((int) range.min(), (int) range.max()));
    }

    public static EquipmentRoller crafting(EquipmentRules rules, EquipmentState state) {
        return new EquipmentRoller(rules, new Loot(state.base(), state.tier(), 1, 0, null, state.reinforced()));
    }

    public static EquipmentRoller gilding(EquipmentRules rules, EquipmentState state) {
        return new EquipmentRoller(rules, new Loot(state.base(), state.tier(), 1, 0, null, state.reinforced()),
                rules.items().get(state.base()).gildingFamilies());
    }

    public List<Family> compatible(List<Roll> retained) {
        return pool.stream().filter(f -> legal(f, false))
                .filter(f -> retained.stream().noneMatch(r -> f.conflicts(rules.families().get(r.family())))).toList();
    }

    public Roll add(List<Roll> retained, RandomSource random) {
        return value(pick(compatible(retained), Family::weight, random), false, random);
    }

    public static EquipmentState generate(EquipmentRules rules, Loot request, RandomSource random) {
        var gear = rules.items().get(request.item());
        var generator = new EquipmentRoller(rules, request);
        var explicit = new ArrayList<Roll>();
        Family first = null;
        for (int i = 0; i < request.count(); i++) {
            var choices = generator.candidates(first);
            if (choices.isEmpty()) throw new IllegalArgumentException("Insufficient compatible equipment families");
            first = request.unique() == null ? pick(choices, Family::weight, random) : choices.getFirst();
            explicit.add(generator.value(first, i < request.guarantee(), random));
        }
        var implicit = generator.implicit.map(f -> generator.value(f, false, random));
        var unique = Optional.ofNullable(request.unique());
        var signature = unique.map(id -> rules.uniques().get(id).signature())
                .map(id -> generator.value(rules.families().get(id), false, random));
        return new EquipmentState(1, request.item(), gear.id(), gear.kind(), request.tier(), request.reinforced(), false,
                explicit, implicit, unique, signature);
    }
}
