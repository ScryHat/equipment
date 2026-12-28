package com.scryhat.equipment;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.function.Predicate;

public abstract class StationMenu extends AbstractContainerMenu {
    record Layout(int gearX, int gearY, int currencyX, int currencyY, int inventoryX, int inventoryY) {}
    record Terms(int reason, int affected, int levels) {}
    record Result(ItemStack item, int outcome) {}

    private final SimpleContainer inputs = new SimpleContainer(2);
    private final ContainerLevelAccess access;
    private final Identifier block;
    private final Predicate<ItemStack> currency;
    private final Player owner;
    private final DataSlot reason = addDataSlot(DataSlot.standalone());
    private final DataSlot affected = addDataSlot(DataSlot.standalone());
    private final MenuToken revision = new MenuToken(addDataSlot(DataSlot.standalone()), addDataSlot(DataSlot.standalone()));
    private final DataSlot uses = addDataSlot(DataSlot.standalone());
    private final DataSlot outcome = addDataSlot(DataSlot.standalone());
    private ItemStack quotedGear = ItemStack.EMPTY;
    private ItemStack quotedCurrency = ItemStack.EMPTY;
    private EquipmentRules quotedRules;
    private boolean quotedAccess;
    private int quotedLevels;
    private boolean closed;

    StationMenu(MenuType<?> type, int id, Inventory inventory, ContainerLevelAccess access, Identifier block,
                Predicate<ItemStack> currency, Layout layout) {
        super(type, id);
        this.access = access;
        this.block = block;
        this.currency = currency;
        owner = inventory.player;
        addSlot(new Slot(inputs, 0, layout.gearX, layout.gearY) {
            @Override public boolean mayPlace(ItemStack stack) { return !currency.test(stack); }
            @Override public int getMaxStackSize() { return 1; }
        });
        addSlot(new Slot(inputs, 1, layout.currencyX, layout.currencyY) {
            @Override public boolean mayPlace(ItemStack stack) { return currency.test(stack); }
        });
        addStandardInventorySlots(inventory, layout.inventoryX, layout.inventoryY);
    }

    abstract Terms terms(EquipmentRules rules, boolean allowed, int levels);
    abstract Result createResult(EquipmentRules rules, Terms terms, ServerPlayer player);

    public ItemStack gear() { return inputs.getItem(0); }
    public ItemStack currency() { return inputs.getItem(1); }
    public int affected() { return affected.get(); }
    public int uses() { return uses.get(); }
    int reasonIndex() { return reason.get(); }
    int outcomeIndex() { return outcome.get(); }
    public abstract String reason();
    public int token() { return revision.get(); }
    public boolean ready() { return token() != 0 && reason.get() == 0; }

    private void refresh() {
        if (closed || !(owner instanceof ServerPlayer player)) return;
        boolean allowed = !(this instanceof GildingMenu) || Equipment.canGild(player);
        var snapshot = EquipmentRules.snapshot(player.level().getServer());
        if (snapshot.rules == quotedRules && allowed == quotedAccess && quotedLevels == player.experienceLevel
                && ItemStack.matches(quotedGear, gear()) && ItemStack.matches(quotedCurrency, currency())) return;
        if (!ItemStack.matches(quotedGear, gear())) outcome.set(0);
        quotedRules = snapshot.rules;
        quotedAccess = allowed;
        quotedLevels = player.experienceLevel;
        quotedGear = gear().copy();
        quotedCurrency = currency().copy();
        var quote = terms(quotedRules, quotedAccess, quotedLevels);
        reason.set(quote.reason);
        affected.set(quote.affected);
        revision.renew();
    }

    @Override public void broadcastChanges() {
        refresh();
        super.broadcastChanges();
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof ServerPlayer serverPlayer) || player != owner || owner.containerMenu != this
                || !stillValid(player) || serverPlayer.hasDisconnected() || player.isSpectator() || !getCarried().isEmpty()) return false;
        refresh();
        if (button != token() || !ready()) return false;
        var quote = terms(quotedRules, quotedAccess, player.experienceLevel);
        if (quote.reason != 0 || !currency.test(currency()) || player.experienceLevel < quote.levels) return false;
        var result = createResult(quotedRules, quote, serverPlayer);
        if (result.item.isEmpty()) {
            quotedRules = null;
            broadcastChanges();
            return false;
        }
        revision.invalidate();
        serverPlayer.setExperienceLevels(quotedLevels - quote.levels);
        inputs.setItem(0, result.item);
        inputs.removeItem(1, 1);
        uses.set((short) (uses.get() + 1));
        refresh();
        outcome.set(result.outcome);
        broadcastChanges();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (closed || owner != player || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var original = stack.copy();
        int target = currency.test(stack) ? 1 : 0;
        if (index < 2 ? !moveItemStackTo(stack, 2, slots.size(), true)
                : !moveItemStackTo(stack, target, target + 1, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }

    @Override public boolean stillValid(Player player) {
        return !closed && player == owner && player.isAlive()
                && stillValid(access, player, BuiltInRegistries.BLOCK.getValue(block));
    }

    @Override public void removed(Player player) {
        if (closed || owner != player) return;
        closed = true;
        super.removed(player);
        if (player instanceof ServerPlayer server && server.hasDisconnected() && player.isAlive()) {
            for (int i = 0; i < 2; i++) player.getInventory().placeItemBackInInventory(inputs.removeItemNoUpdate(i), false);
        } else if (player instanceof ServerPlayer) clearContainer(player, inputs);
    }
}
