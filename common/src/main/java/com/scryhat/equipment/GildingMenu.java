package com.scryhat.equipment;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerLevelAccess;

public final class GildingMenu extends StationMenu {
    public GildingMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public GildingMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(GildingBlock.menu(), id, inventory, access, GildingBlock.ID, GildingBlock::isBar,
                new Layout(76, 25, 105, 25, 16, 94));
        broadcastChanges();
    }

    @Override public String reason() { return Gilding.Reason.values()[reasonIndex()].text; }

    public String outcome() {
        return outcomeIndex() == 0 ? "" : Gilding.Outcome.values()[outcomeIndex() - 1].text + " · Locked";
    }

    @Override Terms terms(EquipmentRules rules, boolean allowed, int levels) {
        return new Terms(Gilding.quote(rules, allowed, gear(), GildingBlock.isBar(currency()), levels).ordinal(), 0, Gilding.LEVELS);
    }

    @Override Result createResult(EquipmentRules rules, Terms terms, ServerPlayer player) {
        var random = player.getRandom();
        var outcome = Gilding.Outcome.draw(random.nextInt(100));
        var state = rules.inspect(gear()).orElseThrow();
        var result = gear().copy();
        Gilding.apply(rules, state, outcome, random).write(result);
        return new Result(result, outcome.ordinal() + 1);
    }
}
