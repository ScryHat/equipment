package com.scryhat.equipment;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class EquipmentCommands {
    private EquipmentCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        register(dispatcher, "equipment");
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, String name) {
        dispatcher.register(Commands.literal(name)
                .executes(ctx -> {
                    var source = ctx.getSource();
                    var player = source.getPlayerOrException();
                    var rules = EquipmentRules.current(source.getServer());
                    var held = rules.inspect(player.getMainHandItem());
                    var active = Equipped.resolve(player);
                    source.sendSuccess(() -> Component.literal(held.map(s -> s.rarity() + " tier " + s.tier()
                            + " / " + s.explicit().size() + " explicit" + (s.locked() ? " / locked" : "")).orElse("No eligible held item")
                            + "\nActive equipment: " + String.join(", ", active.summary(rules))), false);
                    return 1;
                })
                .then(Commands.literal("roll").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("count", IntegerArgumentType.integer(0, 2)).executes(ctx ->
                                roll(ctx.getSource(), ctx.getSource().getPlayerOrException(),
                                        IntegerArgumentType.getInteger(ctx, "count")))))
                .then(Commands.literal("give").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("loot", IdentifierArgument.id()).executes(ctx ->
                                give(ctx.getSource(), ctx.getSource().getPlayerOrException(), IdentifierArgument.getId(ctx, "loot"))))));
    }

    private static int roll(CommandSourceStack source, ServerPlayer player, int count) {
        var rules = EquipmentRules.current(source.getServer());
        var stack = player.getMainHandItem();
        var old = rules.inspect(stack).orElse(null);
        if (stack.getCount() != 1 || old == null || old.locked() || old.unique().isPresent()
                || (old.kind().equals("artifact") && (stack.isEnchanted() || stack.isDamageableItem()))) {
            source.sendFailure(Component.literal("Hold one eligible, unlocked, non-Unique item."));
            return 0;
        }
        var request = new EquipmentRules.Loot(old.base(), old.tier(), count, 0, null, old.reinforced());
        if (!EquipmentRoller.possible(rules, request)) {
            source.sendFailure(Component.literal("Not enough compatible families for this tier."));
            return 0;
        }
        var rolled = EquipmentRoller.generate(rules, request, player.getRandom());
        var next = new EquipmentState(1, old.base(), old.gear(), old.kind(), old.tier(), old.reinforced(), false, rolled.explicit(),
                old.activeImplicit().or(rolled::implicit), old.unique(), old.signature());
        next.write(stack);
        if (next.kind().equals("artifact")) stack.set(DataComponents.MAX_STACK_SIZE, 1);
        source.sendSuccess(() -> Component.literal("Rolled " + next.rarity() + " tier " + next.tier()), false);
        return 1;
    }

    private static int give(CommandSourceStack source, ServerPlayer player, Identifier id) {
        var rules = EquipmentRules.current(source.getServer());
        var request = rules.loot().get(id.toString());
        if (request == null) {
            source.sendFailure(Component.literal("Unknown equipment loot definition " + id));
            return 0;
        }
        var stack = new ItemStack(BuiltInRegistries.ITEM.getOptional(Identifier.parse(request.item())).orElseThrow());
        if (!stack.isItemEnabled(player.level().enabledFeatures())) {
            source.sendFailure(Component.literal("Disabled item " + request.item()));
            return 0;
        }
        var state = EquipmentRoller.generate(rules, request, player.getRandom());
        state.write(stack);
        if (state.kind().equals("artifact")) stack.set(DataComponents.MAX_STACK_SIZE, 1);
        int durability = rules.items().get(request.item()).durability();
        if (state.reinforced() && state.tier() > 1 && durability > 0) stack.set(DataComponents.MAX_DAMAGE, durability);
        player.getInventory().placeItemBackInInventory(stack);
        return 1;
    }
}
