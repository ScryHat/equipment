package com.scryhat.equipment;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class Gilding {
    public static final int LEVELS = 5;

    public enum Reason {
        READY(""), GEAR("Place equipment first."), LOCKED("Permanently Gilded."),
        INVALID("Equipment unavailable."), COMMON("Requires Magic, Rare or Unique gear."),
        BAR("Insert a Gilding Bar."), STAGE("Gilding unavailable."), XP("Not enough levels."),
        POOL("No compatible Gilding effect.");

        public final String text;
        Reason(String text) { this.text = text; }
    }

    public enum Outcome {
        ADD("Added an explicit"), REPLACE("Replaced an explicit"), UNCHANGED("No change"), LOSE("Lost an explicit");

        public final String text;
        Outcome(String text) { this.text = text; }

        public static Outcome draw(int roll) {
            if (roll < 25) return ADD;
            if (roll < 60) return REPLACE;
            return roll < 85 ? UNCHANGED : LOSE;
        }
    }

    private static List<EquipmentState.Roll> protectedAndCurrent(EquipmentState state) {
        var retained = new ArrayList<>(state.explicit());
        state.activeImplicit().ifPresent(retained::add);
        state.signature().ifPresent(retained::add);
        return retained;
    }

    public static Reason quote(EquipmentRules rules, boolean allowed, ItemStack gear, boolean validBar, int levels) {
        if (gear.isEmpty()) return Reason.GEAR;
        var state = rules.inspect(gear).orElse(null);
        if (state == null || gear.getCount() != 1) return Reason.INVALID;
        if (state.locked()) return Reason.LOCKED;
        if (state.explicit().isEmpty()) return Reason.COMMON;
        if (!validBar) return Reason.BAR;
        if (!allowed) return Reason.STAGE;
        if (levels < LEVELS) return Reason.XP;
        // All advertised outcomes must be possible before drawing or charging.
        return EquipmentRoller.gilding(rules, state).compatible(protectedAndCurrent(state)).isEmpty()
                ? Reason.POOL : Reason.READY;
    }

    public static EquipmentState apply(EquipmentRules rules, EquipmentState state, Outcome outcome, RandomSource random) {
        if (state.locked() || state.explicit().isEmpty() || !rules.available(state)) {
            throw new IllegalArgumentException("Invalid Gilding target");
        }
        var rolls = new ArrayList<>(state.explicit());
        switch (outcome) {
            case ADD -> rolls.add(EquipmentRoller.gilding(rules, state).add(protectedAndCurrent(state), random));
            case REPLACE -> rolls.set(random.nextInt(rolls.size()),
                    EquipmentRoller.gilding(rules, state).add(protectedAndCurrent(state), random));
            case LOSE -> rolls.remove(random.nextInt(rolls.size()));
            case UNCHANGED -> { }
        }
        return new EquipmentState(1, state.base(), state.gear(), state.kind(), state.tier(), state.reinforced(),
                true, rolls, state.implicit(), state.unique(), state.signature());
    }
}
