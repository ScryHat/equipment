package com.scryhat.equipment;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public enum Stone {
    // Keep old registry paths for saved stacks and their matching fragment lineages.
    TRANSMUTATION("augmentation_stone", "Add an affix to Common gear, making it Magic."),
    AUGMENTATION("alteration_stone", "Reroll the sole affix on Magic gear."),
    REGAL("ascension_stone", "Keep the first affix and add another, making Magic gear Rare."),
    CHAOS("chaos_orb", "Replace one random Rare affix. Keep the other."),
    ANNULMENT("excision_stone", "Remove one random affix. Lower rarity, not equipment tier."),
    DIVINE("refinement_stone", "Reroll explicit values within their families and tiers."),
    JEWELLERS("jewellers_orb", "Add one enchantment slot, up to three. Grants no enchantment."),
    SCOURING("purification_stone", "Remove all explicit affixes, returning gear to Common."),
    BLESSED("attunement_stone", "Reroll only the base implicit."),
    ELEVATION("elevation_stone", "Raise one eligible explicit by one tier."),
    REINFORCEMENT_II(2), REINFORCEMENT_III(3), REINFORCEMENT_IV(4), REINFORCEMENT_V(5);

    public final int tier;
    public final String effect;
    private final String path;

    Stone(String path, String effect) {
        this.path = path;
        this.effect = effect;
        tier = 0;
    }

    Stone(int tier) {
        this.tier = tier;
        path = "reinforcement_stone_" + tier;
        effect = "Reinforce clean, lower-tier Common gear to tier " + name().substring("REINFORCEMENT_".length()) + ".";
    }

    public String path() { return path; }

    public boolean isOrb() { return tier == 0 && this != ELEVATION; }

    public int levels() { return tier == 0 ? 1 : 2; }

    public static Stone of(ItemStack stack) {
        return stack.getItem() instanceof Currency item ? item.stone : null;
    }

    public static final class Currency extends Item {
        private final Stone stone;

        public Currency(Properties properties, Stone stone) {
            super(properties);
            this.stone = stone;
        }
    }
}
