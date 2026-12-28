package com.scryhat.equipment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public record EquipmentState(int version, String base, String gear, String kind, int tier, boolean reinforced, boolean locked,
                             List<Roll> explicit, Optional<Roll> implicit, Optional<String> unique,
                             Optional<Roll> signature) {
    public static final String KEY = "wr_equipment";
    public static final Set<String> KINDS = Set.of("armor", "robe", "melee", "magic", "shield", "artifact");
    public static final Codec<String> ID = Codec.STRING.validate(id -> id.indexOf(':') > 0 && Identifier.tryParse(id) != null
            && !id.endsWith(":") ? DataResult.success(id) : DataResult.error(() -> "Invalid equipment ID " + id));
    public static final Codec<Integer> TIER = Codec.intRange(1, 5);

    public record Roll(String family, String id, int tier, int value) {
        static final Codec<Roll> CODEC = RecordCodecBuilder.create(i -> i.group(
                ID.fieldOf("family").forGetter(Roll::family), ID.fieldOf("id").forGetter(Roll::id),
                TIER.fieldOf("tier").forGetter(Roll::tier), Codec.intRange(0, Integer.MAX_VALUE).fieldOf("value").forGetter(Roll::value)
        ).apply(i, Roll::new));
    }

    public static final Codec<EquipmentState> CODEC = RecordCodecBuilder.<EquipmentState>create(i -> i.group(
            Codec.intRange(1, 1).fieldOf("version").forGetter(EquipmentState::version),
            ID.fieldOf("base").forGetter(EquipmentState::base), ID.fieldOf("gear").forGetter(EquipmentState::gear),
            Codec.STRING.fieldOf("kind").forGetter(EquipmentState::kind), TIER.fieldOf("tier").forGetter(EquipmentState::tier),
            Codec.BOOL.optionalFieldOf("reinforced", false).forGetter(EquipmentState::reinforced),
            Codec.BOOL.fieldOf("locked").forGetter(EquipmentState::locked),
            Roll.CODEC.listOf(0, 3).fieldOf("explicit").forGetter(EquipmentState::explicit),
            Roll.CODEC.optionalFieldOf("implicit").forGetter(EquipmentState::implicit),
            ID.optionalFieldOf("unique").forGetter(EquipmentState::unique),
            Roll.CODEC.optionalFieldOf("signature").forGetter(EquipmentState::signature)
    ).apply(i, EquipmentState::new)).validate(s -> KINDS.contains(s.kind)
            && (!s.reinforced || s.tier >= 2)
            && s.unique.isPresent() == s.signature.isPresent()
            && (s.locked || (s.unique.isPresent() ? s.explicit.size() == 2 : s.explicit.size() <= 2))
            && s.explicit.stream().map(Roll::family).distinct().count() == s.explicit.size()
            && s.explicit.stream().allMatch(r -> r.tier <= s.tier)
            && s.implicit.stream().allMatch(r -> r.tier <= s.tier)
            && s.signature.stream().allMatch(r -> r.tier <= s.tier)
            ? DataResult.success(s) : DataResult.error(() -> "Invalid equipment state"));

    public EquipmentState {
        explicit = List.copyOf(explicit);
    }

    public static boolean permitsImplicit(String kind, int equipmentTier, boolean reinforced) {
        return !kind.equals("armor") || (reinforced && equipmentTier >= 2);
    }

    // Pre-flag armor rolls may contain a material perk. Never infer reinforcement from tier or durability.
    public Optional<Roll> activeImplicit() {
        return permitsImplicit(kind, tier, reinforced) ? implicit : Optional.empty();
    }

    public String rarity() {
        if (unique.isPresent()) return "Unique";
        if (locked) return "Locked";
        return switch (explicit.size()) {
            case 0 -> "Common";
            case 1 -> "Magic";
            default -> "Rare";
        };
    }

    public static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    public static DataResult<Optional<EquipmentState>> read(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return DataResult.success(Optional.empty());
        var raw = data.copyTag().get(KEY);
        if (raw == null) return DataResult.success(Optional.empty());
        if (!(raw instanceof CompoundTag tag) || !(tag.get("version") instanceof IntTag)
                || !(tag.get("tier") instanceof IntTag) || !(tag.get("locked") instanceof ByteTag)
                || (tag.getByteOr("locked", (byte) -1) & ~1) != 0
                || tag.contains("reinforced") && !ByteTag.ZERO.equals(tag.get("reinforced")) && !ByteTag.ONE.equals(tag.get("reinforced"))
                || !(tag.get("explicit") instanceof ListTag rolls) || rolls.size() > 3
                || !rolls.stream().allMatch(EquipmentState::validNumbers)
                || tag.contains("implicit") && !validNumbers(tag.get("implicit"))
                || tag.contains("signature") && !validNumbers(tag.get("signature"))) {
            return DataResult.error(() -> "Malformed wr_equipment header");
        }

        return CODEC.parse(NbtOps.INSTANCE, tag).flatMap(state -> state.base.equals(itemId(stack))
                ? DataResult.success(Optional.of(state)) : DataResult.error(() -> "Equipment base mismatch"));
    }

    public static boolean lockedOrInvalid(ItemStack stack) {
        if (!stack.has(DataComponents.CUSTOM_DATA)) return false;
        var parsed = read(stack);
        return parsed.isError() || parsed.getOrThrow().filter(EquipmentState::locked).isPresent();
    }

    private static boolean validNumbers(Tag roll) {
        return roll instanceof CompoundTag tag && tag.get("tier") instanceof IntTag && tag.get("value") instanceof IntTag;
    }

    public static EquipmentState plain(ItemStack stack, String gear, String kind) {
        return new EquipmentState(1, itemId(stack), gear, kind, 1, false, false, List.of(),
                Optional.empty(), Optional.empty(), Optional.empty());
    }

    public void write(ItemStack stack) {
        if (!base.equals(itemId(stack)) || read(stack).getOrThrow().filter(EquipmentState::locked).isPresent()) {
            throw new IllegalArgumentException("Cannot replace locked or mismatched equipment");
        }
        var encoded = CODEC.encodeStart(NbtOps.INSTANCE, this).getOrThrow();
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.put(KEY, encoded));
    }
}
