package com.scryhat.equipment;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class Equipment {
    public static final String MOD_ID = "scryhat_equipment";
    public static final List<String> FRAGMENTS = List.of("augmentation", "ascension", "alteration",
            "refinement", "excision", "purification", "attunement", "diamond", "netherite");
    private static Predicate<ServerPlayer> gildingGate = player -> true;
    private static Predicate<ItemStack> bars = stack -> false;
    private static Predicate<ItemStack> artifacts = stack -> false;
    private static ToIntFunction<ItemStack> resilience = stack -> 0;

    private Equipment() {}

    public static synchronized void registerGildingGate(Predicate<ServerPlayer> gate) {
        gildingGate = gildingGate.and(gate);
    }

    public static boolean canGild(ServerPlayer player) { return gildingGate.test(player); }

    public static synchronized void registerGildingBar(Predicate<ItemStack> predicate) {
        bars = bars.or(predicate);
    }

    static boolean extraBar(ItemStack stack) { return bars.test(stack); }

    public static synchronized void registerArtifact(Predicate<ItemStack> predicate) {
        artifacts = artifacts.or(predicate);
    }

    public static boolean isArtifact(ItemStack stack) { return artifacts.test(stack); }

    public static void registerResilience(ToIntFunction<ItemStack> reader) {
        resilience = Objects.requireNonNull(reader);
    }

    public static int resilienceApplications(ItemStack stack) { return resilience.applyAsInt(stack); }
}
