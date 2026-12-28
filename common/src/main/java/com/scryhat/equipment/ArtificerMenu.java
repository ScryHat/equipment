package com.scryhat.equipment;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerLevelAccess;

public final class ArtificerMenu extends StationMenu {
    public ArtificerMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public ArtificerMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(ArtificerBlock.menu(), id, inventory, access, ArtificerBlock.ID,
                stack -> Stone.of(stack) != null, new Layout(36, 49, 90, 27, 8, 107));
        broadcastChanges();
    }

    public Stone stone() { return Stone.of(currency()); }

    @Override public String reason() { return Artificer.Reason.values()[reasonIndex()].text; }

    @Override Terms terms(EquipmentRules rules, boolean allowed, int levels) {
        var quote = Artificer.quote(rules, gear(), stone(), levels);
        return new Terms(quote.reason().ordinal(), quote.affected(), stone() == null ? 0 : stone().levels());
    }

    @Override Result createResult(EquipmentRules rules, Terms terms, ServerPlayer player) {
        var quote = new Artificer.Quote(Artificer.Reason.READY, terms.affected());
        return new Result(Artificer.result(rules, gear(), stone(), quote, player.getRandom()), 0);
    }
}
