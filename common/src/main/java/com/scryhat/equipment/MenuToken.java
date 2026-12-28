package com.scryhat.equipment;

import net.minecraft.world.inventory.DataSlot;

import java.util.concurrent.atomic.AtomicInteger;

// Vanilla menu properties are signed shorts; button IDs are full varints.
record MenuToken(DataSlot low, DataSlot high) {
    private static final AtomicInteger NEXT = new AtomicInteger();

    int get() { return (low.get() & 0xffff) | (high.get() << 16); }

    void renew() {
        int value = NEXT.updateAndGet(i -> i == Integer.MAX_VALUE ? 1 : i + 1);
        low.set((short) value);
        high.set((short) (value >>> 16));
    }

    void invalidate() {
        low.set(0);
        high.set(0);
    }
}
