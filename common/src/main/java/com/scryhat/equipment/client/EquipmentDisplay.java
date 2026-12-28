package com.scryhat.equipment.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.scryhat.equipment.Equipment;
import com.scryhat.equipment.EquipmentState;
import com.scryhat.equipment.EquipmentView;
import com.scryhat.equipment.Equipped;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.lang.ref.WeakReference;
import java.util.*;

public final class EquipmentDisplay {
    private static final Identifier CAPACITY = Identifier.parse("wayward_realms_enchanting:enchantment_capacity");
    private static final Map<String, EquipmentView.Base> ITEMS = new HashMap<>();
    private static final Map<String, EquipmentView.Range> RANGES = new HashMap<>();
    private static WeakReference<ClientPacketListener> connection = new WeakReference<>(null);
    private static List<String> uniques = List.of();
    private static List<String> lines = List.of();
    private EquipmentDisplay() {}

    public static void receive(EquipmentView view) {
        if (view.refresh()) {
            connection = new WeakReference<>(Minecraft.getInstance().getConnection());
            ITEMS.clear();
            RANGES.clear();
            view.items().forEach(base -> ITEMS.put(base.item(), base));
            view.ranges().forEach(range -> RANGES.put(range.id(), range));
            uniques = view.uniques();
        }
        lines = view.lines();
    }

    public static List<String> lines() {
        return connection.get() == Minecraft.getInstance().getConnection() ? lines : List.of();
    }

    private static String capacity(ItemStack stack) {
        var component = BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(CAPACITY).orElse(null);
        if (component == null || !stack.has(DataComponents.ENCHANTABLE)) return "-";
        return stack.get(component) instanceof Integer n ? n.toString() : "1";
    }

    public static List<Component> tooltip(Minecraft client, ItemStack stack, List<Component> original) {
        if (original.isEmpty() || lines().isEmpty() || stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY,
                net.minecraft.world.item.component.TooltipDisplay.DEFAULT).hideTooltip()) return original;
        var base = ITEMS.get(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        var parsed = EquipmentState.read(stack);
        var state = parsed.result().flatMap(s -> s).orElse(null);
        boolean artifact = Equipment.isArtifact(stack);
        if (state == null && parsed.isSuccess() && !artifact && (base == null || base.kind().equals("artifact"))) return original;
        var lines = new ArrayList<>(original);
        if (parsed.isError() || base == null || state != null && (!state.gear().equals(base.gear())
                || !state.kind().equals(base.kind()) || state.unique().filter(id -> !uniques.contains(id)).isPresent())) {
            lines.add(Component.literal("Equipment unavailable").withStyle(ChatFormatting.RED));
            return lines;
        }
        lines.removeIf(c -> c.getContents() instanceof TranslatableContents tr && tr.getKey().startsWith("item.modifiers."));
        boolean weapon = base.kind().equals("melee") || base.kind().equals("magic");
        boolean two = weapon && Equipped.twoHanded(stack);
        var window = client.getWindow();
        boolean alt = InputConstants.isKeyDown(window, InputConstants.KEY_LALT) || InputConstants.isKeyDown(window, InputConstants.KEY_RALT);
        String rarity = state == null ? "Common" : state.rarity();
        int color = switch (rarity) {
            case "Unique" -> 0xc68b30;
            case "Magic" -> 0x659aff;
            case "Rare" -> 0xffe357;
            default -> 0xaaaaaa;
        };
        String grip = !weapon ? "" : two ? "  Two-handed" : "  One-handed";
        lines.add(1, Component.literal(rarity + "  " + roman(state == null ? 1 : state.tier()) + grip).withColor(color));
        if (state != null) {
            if (state.locked()) lines.add(Component.literal("Permanently locked").withStyle(ChatFormatting.GOLD));
            state.unique().ifPresent(id -> lines.add(Component.literal(name(id)).withColor(0xc68b30)));
            state.signature().ifPresent(r -> detail(lines, "Signature", r, alt, two));
            state.activeImplicit().ifPresent(r -> detail(lines, "Implicit", r, alt, two));
            state.explicit().forEach(r -> detail(lines, "", r, alt, two));
        }
        if (!base.kind().equals("artifact")) {
            if (stack.isDamageableItem() && lines.stream().noneMatch(c -> c.getContents() instanceof TranslatableContents tr
                    && tr.getKey().equals("item.durability"))) {
                lines.add(Component.translatable("item.durability", stack.getMaxDamage() - stack.getDamageValue(), stack.getMaxDamage()));
            }
            lines.add(Component.literal("Resilience " + Equipment.resilienceApplications(stack)
                    + "   Capacity " + capacity(stack)).withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(Component.literal("Passive offhand / no enchanting").withStyle(ChatFormatting.GRAY));
            if (!base.inactiveStat().isEmpty()) {
                lines.add(Component.literal("Inactive: " + base.inactiveStat().replace('_', ' ')).withStyle(ChatFormatting.DARK_GRAY));
            }
            if (client.player != null && Equipped.twoHanded(client.player.getMainHandItem())) {
                lines.add(Component.literal("Suppressed by two-handed grip").withStyle(ChatFormatting.GOLD));
            }
        }
        if (!alt && state != null) lines.add(Component.literal("Alt / Option: roll details").withStyle(ChatFormatting.DARK_GRAY));
        return lines;
    }

    private static String roman(int tier) { return List.of("I", "II", "III", "IV", "V").get(tier - 1); }

    public static String statLine(EquipmentState.Roll roll, boolean tier) {
        var range = RANGES.get(roll.id());
        if (range == null) return "Unavailable";
        String label = switch (range.stat()) {
            case "max_hp" -> "Max HP";
            case "attack_speed" -> "Atk Speed";
            case "movement_speed" -> "Move Spd";
            case "magic_find" -> "Magic Find";
            default -> name(range.stat());
        };
        return "+" + EquipmentView.format(range.scale(), roll.value()) + range.unit() + " " + label + (tier ? " " + roman(roll.tier()) : "");
    }

    private static String name(String id) {
        String path = id.substring(id.indexOf(':') + 1).replace('_', ' ');
        return Character.toUpperCase(path.charAt(0)) + path.substring(1);
    }

    private static void detail(List<Component> lines, String label, EquipmentState.Roll roll, boolean alt, boolean two) {
        var range = RANGES.get(roll.id());
        if (range == null || !range.family().equals(roll.family())) {
            lines.add(Component.literal("Unavailable: " + roll.id()).withStyle(ChatFormatting.RED));
            return;
        }
        long scale = two && range.doubleTwoHanded() ? 2 : 1;
        String unit = range.unit();
        String prefix = label.isEmpty() ? "" : label + ": ";
        if (alt) lines.add(Component.literal(prefix + name(roll.family()) + " " + roman(roll.tier())).withStyle(ChatFormatting.GOLD));
        String bounds = alt ? " [" + EquipmentView.format(range.scale(), range.min() * scale) + "-"
                + EquipmentView.format(range.scale(), range.max() * scale) + unit + "]" : "";
        lines.add(Component.literal((alt ? "  " : prefix) + "+" + EquipmentView.format(range.scale(), roll.value() * scale) + unit + " "
                + name(range.stat()) + bounds).withStyle(ChatFormatting.AQUA));
    }
}
