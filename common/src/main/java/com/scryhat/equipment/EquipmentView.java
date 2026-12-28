package com.scryhat.equipment;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.*;
import java.util.function.BiConsumer;

public record EquipmentView(boolean refresh, List<Base> items, List<Range> ranges, List<String> uniques,
                            List<String> lines) implements CustomPacketPayload {
    public record Base(String item, String gear, String kind, String inactiveStat) {
        static final StreamCodec<RegistryFriendlyByteBuf, Base> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Base::item, ByteBufCodecs.STRING_UTF8, Base::gear,
                ByteBufCodecs.STRING_UTF8, Base::kind, ByteBufCodecs.STRING_UTF8, Base::inactiveStat, Base::new);
    }
    public record Range(String id, String family, String stat, int min, int max, int scale, String unit, boolean doubleTwoHanded) {
        static final StreamCodec<RegistryFriendlyByteBuf, Range> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Range::id, ByteBufCodecs.STRING_UTF8, Range::family,
                ByteBufCodecs.STRING_UTF8, Range::stat, ByteBufCodecs.VAR_INT, Range::min,
                ByteBufCodecs.VAR_INT, Range::max, ByteBufCodecs.VAR_INT, Range::scale,
                ByteBufCodecs.STRING_UTF8, Range::unit, ByteBufCodecs.BOOL, Range::doubleTwoHanded, Range::new);
    }
    public static final Type<EquipmentView> TYPE = new Type<>(Identifier.parse("scryhat_equipment:equipment_view_v6"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EquipmentView> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, EquipmentView::refresh, Base.CODEC.apply(ByteBufCodecs.list()), EquipmentView::items,
            Range.CODEC.apply(ByteBufCodecs.list()), EquipmentView::ranges,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), EquipmentView::uniques,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), EquipmentView::lines, EquipmentView::new);
    @Override public Type<EquipmentView> type() { return TYPE; }

    public static final class Sync {
        private record Previous(EquipmentRules rules, List<String> lines) {}
        private final Map<ServerPlayer, Previous> sent = new WeakHashMap<>();
        private final Equipped equipped = new Equipped();

        public void tick(net.minecraft.server.MinecraftServer server, BiConsumer<ServerPlayer, EquipmentView> send) {
            EquipmentRules.current(server);
            for (var player : server.getPlayerList().getPlayers()) update(player, Equipped.resolve(player), send);
        }

        private void update(ServerPlayer player, Equipped.Result result,
                           BiConsumer<ServerPlayer, EquipmentView> send) {
            equipped.apply(player, result);
            var rules = EquipmentRules.current(player.level().getServer());
            var old = sent.get(player);
            boolean refresh = old == null || old.rules != rules;
            var lines = new ArrayList<String>();
            lines.add(result.twoHanded() ? "Two-handed / offhand inactive" : "One-handed / both hands available");
            lines.add("Max HP: " + player.getMaxHealth());
            lines.add("Armor: " + player.getArmorValue());
            lines.add(String.format(Locale.ROOT, "Attack speed: %.2f", player.getAttributeValue(Attributes.ATTACK_SPEED)));
            lines.add(String.format(Locale.ROOT, "Movement speed: %.3f", player.getAttributeValue(Attributes.MOVEMENT_SPEED)));
            lines.add("Equipment bonuses");
            lines.addAll(result.summary(rules));
            lines.addAll(result.sources());
            if (!refresh && lines.equals(old.lines)) return;
            var bases = new ArrayList<Base>();
            var ranges = new ArrayList<Range>();
            if (refresh) {
                rules.items().forEach((item, gear) -> {
                    var implicit = gear.implicit() == null ? null : rules.families().get(gear.implicit());
                    bases.add(new Base(item, gear.id(), gear.kind(), implicit != null && !implicit.enabled() ? implicit.stat() : ""));
                });
                rules.families().values().stream().filter(EquipmentRules.Family::enabled).forEach(f ->
                        f.tiers().values().forEach(t -> ranges.add(new Range(t.id(), f.id(), f.stat(),
                                (int) t.min(), (int) t.max(), f.scale(), f.unit(), f.doubleTwoHanded()))));
            }
            send.accept(player, new EquipmentView(refresh, bases, ranges,
                    refresh ? List.copyOf(rules.uniques().keySet()) : List.of(), lines));
            sent.put(player, new Previous(rules, lines));
        }
    }

    public static String format(String stat, long value) {
        return format(EquipmentRules.scale(stat), value);
    }

    public static String format(int scale, long value) {
        return value % scale == 0 ? Long.toString(value / scale) : Double.toString((double) value / scale);
    }

    public static String unit(String stat) {
        return switch (stat) {
            case "max_hp", "luck", "max_energy", "energy_on_hit", "energy_on_kill" -> "";
            case "energy_regen" -> "/s";
            default -> "%";
        };
    }
}
