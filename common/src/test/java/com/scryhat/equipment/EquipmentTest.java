package com.scryhat.equipment;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.TransmuteRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class EquipmentTest {
    private static String json;
    private static EquipmentRules rules;
    private final RandomSource random = RandomSource.create(17);

    @BeforeAll static void bootstrap() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(ServerPacksSource.createVanillaPackSource()))) {
            var base = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
            TagLoader.loadTagsForExistingRegistries(resources, base).forEach(t -> t.apply());
            var dynamic = RegistryDataLoader.load(resources, base.listRegistries().toList(),
                    RegistryDataLoader.WORLDGEN_REGISTRIES, Runnable::run).join();
            var lookup = HolderLookup.Provider.create(java.util.stream.Stream.concat(base.listRegistries(), dynamic.listRegistries()));
            BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach(p -> p.apply());
        }
        try (var in = EquipmentTest.class.getResourceAsStream("/data/scryhat_equipment/equipment/defaults.json")) {
            json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        rules = parse(json);
    }

    private static EquipmentRules parse(String source) throws IOException {
        return EquipmentRules.parse(new StringReader(source));
    }

    @Test void strictBindingsAndSelectors() throws IOException {
        var tagged = parse(json.replace("\"minecraft:iron_sword\", \"minecraft:diamond_sword\", \"minecraft:netherite_sword\"", "\"#minecraft:swords\""));
        assertTrue(tagged.items().containsKey("minecraft:stone_sword"));
        for (String invalid : List.of(json.replace("add_value", "multiply"),
                json.replace("minecraft:luck", "unknown:missing"),
                json.replace("\"chest\"", "\"hand\""),
                json.replace("minecraft:iron_sword", "minecraft:iron_chestplate"),
                json.replace("minecraft:iron_sword", "#absent:weapons"),
                json.replace("\"min\":1", "\"min\":100"),
                json.replace("\"version\": 1", "\"version\":1,\"version\":1"))) {
            assertThrows(IllegalArgumentException.class, () -> parse(invalid));
        }
        var optional = parse(json.replace("\"minecraft:attack_speed\"", "\"unknown:missing\", \"optional\":true"));
        assertFalse(optional.families().get("scryhat_equipment:haste").enabled());
        var custom = parse(json.replace("minecraft:attack_speed", "minecraft:knockback_resistance")
                .replace("add_multiplied_base", "add_multiplied_total"));
        var instance = new AttributeInstance(Attributes.KNOCKBACK_RESISTANCE, ignored -> {});
        instance.setBaseValue(.5);
        var binding = custom.families().get("scryhat_equipment:haste").binding();
        binding.apply(instance, 10);
        binding.apply(instance, 10);
        assertEquals(.55, instance.getValue(), 1e-8);
        assertEquals(1, instance.getModifiers().size());
    }

    @Test void guaranteeStableSerializationAndModifierAggregation() throws IOException {
        var item = new ItemStack(Items.IRON_CHESTPLATE);
        var state = EquipmentRoller.generate(rules, rules.loot().get("scryhat_equipment:sample"), random);
        assertEquals("Rare", state.rarity());
        assertEquals(2, state.explicit().getFirst().tier());
        assertNotEquals(state.explicit().getFirst().family(), state.explicit().getLast().family());
        state.write(item);
        var updated = parse(json.replace("\"min\":3,\"max\":4", "\"min\":8,\"max\":9"));
        assertEquals(state, updated.inspect(item.copy()).orElseThrow());
        assertTrue(parse(json.replace("vigor_2", "other_2")).inspect(item).isEmpty());
        assertEquals(state, EquipmentState.read(item).getOrThrow().orElseThrow());
        var active = Equipped.resolve(slot -> slot == EquipmentSlot.CHEST ? item : ItemStack.EMPTY, updated, false);
        assertEquals(2, active.amounts().size());
        var hp = new AttributeInstance(Attributes.MAX_HEALTH, ignored -> {});
        var modifier = updated.families().get("scryhat_equipment:vigor").binding();
        double bonus = state.activeImplicit().orElseThrow().value() + state.explicit().getFirst().value();
        modifier.apply(hp, active.amounts().get(modifier));
        modifier.apply(hp, active.amounts().get(modifier));
        assertEquals(hp.getBaseValue() + bonus, hp.getValue());
        assertEquals(1, hp.getModifiers().size());
        assertTrue(Equipped.resolve(slot -> slot == EquipmentSlot.HEAD ? item : ItemStack.EMPTY, rules, false).amounts().isEmpty());
    }

    @Test void tierFiltersAndGripScalingUseTheConfiguredFamily() throws IOException {
        var configured = parse(json.replace("\"stat\": \"luck\"", """
                "stat": "luck", "min_gear_tier": 2, "double_two_handed": false"""));
        var sword = new ItemStack(Items.IRON_SWORD);
        var offhand = new ItemStack(Items.DIAMOND_SWORD);
        var common = configured.inspect(sword).orElseThrow();
        assertEquals(1, EquipmentRoller.crafting(configured, common).compatible(List.of()).size());
        var request = new EquipmentRules.Loot(common.base(), 2, 2, 1, null);
        var state = EquipmentRoller.generate(configured, request, random);
        state.write(sword);
        EquipmentRoller.generate(configured, new EquipmentRules.Loot("minecraft:diamond_sword", 2, 2, 1, null), random).write(offhand);
        var two = Equipped.resolve(slot -> switch (slot) {
            case MAINHAND -> sword;
            case OFFHAND -> offhand;
            default -> ItemStack.EMPTY;
        }, configured, true);
        assertEquals(2 * state.explicit().getFirst().value(), two.total("max_hp"));
        assertEquals(state.explicit().getLast().value(), two.total("luck"));
    }

    private static String smithingFixture() {
        var root = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
        var selectors = root.getAsJsonArray("gear");
        var source = selectors.get(0).getAsJsonObject();
        source.addProperty("kind", "robe");
        var target = source.deepCopy();
        target.addProperty("id", "test:upgraded");
        target.add("items", com.google.gson.JsonParser.parseString("[\"minecraft:netherite_chestplate\"]"));
        selectors.add(target);
        source.add("smithing_targets", com.google.gson.JsonParser.parseString("[\"test:upgraded\"]"));
        return root.toString();
    }

    private static ItemStack transform(ItemStack input) {
        return TransmuteRecipe.createWithOriginalComponents(new ItemStackTemplate(Items.NETHERITE_CHESTPLATE), input);
    }

    @Test void authorizedSmithingChangesOnlyItemAndSelectorOnTheCopiedStamp() throws IOException {
        var configured = parse(smithingFixture());
        var base = new ItemStack(Items.IRON_CHESTPLATE);
        base.set(DataComponents.MAX_DAMAGE, 655);
        base.setDamageValue(31);
        base.set(DataComponents.CUSTOM_NAME, Component.literal("Keeper"));
        CustomData.update(DataComponents.CUSTOM_DATA, base, tag -> tag.putInt("other", 17));
        var stamp = EquipmentRoller.generate(configured, configured.loot().get("scryhat_equipment:sample"), random);
        stamp.write(base);
        var raw = transform(base);
        var result = EquipmentSmithing.upgrade(configured, base, raw);
        assertEquals(stamp, configured.inspect(base).orElseThrow());
        assertEquals(new EquipmentState(1, "minecraft:netherite_chestplate", "test:upgraded", stamp.kind(), stamp.tier(),
                true, false, stamp.explicit(), stamp.implicit(), stamp.unique(), stamp.signature()),
                configured.inspect(result).orElseThrow());
        assertEquals(655, result.getMaxDamage());
        assertEquals(31, result.getDamageValue());
        assertEquals(base.getHoverName(), result.getHoverName());
        assertEquals(17, result.get(DataComponents.CUSTOM_DATA).copyTag().getIntOr("other", 0));
        assertEquals(base.get(DataComponents.CUSTOM_DATA), raw.get(DataComponents.CUSTOM_DATA));
        var reverse = TransmuteRecipe.createWithOriginalComponents(new ItemStackTemplate(Items.IRON_CHESTPLATE), result);
        assertTrue(EquipmentSmithing.upgrade(configured, result, reverse).isEmpty());
        var locked = Gilding.apply(configured, stamp, Gilding.Outcome.UNCHANGED, random);
        locked.write(base);
        assertTrue(EquipmentSmithing.upgrade(configured, base, transform(base)).isEmpty());
    }

    @Test void invalidOrUnmappedSmithingCannotLaunderStamps() throws IOException {
        String fixture = smithingFixture();
        var configured = parse(fixture);
        var base = new ItemStack(Items.IRON_CHESTPLATE);
        var vanilla = transform(base);
        assertSame(vanilla, EquipmentSmithing.upgrade(configured, base, vanilla));
        EquipmentRoller.generate(configured, configured.loot().get("scryhat_equipment:sample"), random).write(base);
        var unmapped = parse(fixture.replace("\"smithing_targets\":[\"test:upgraded\"]", "\"smithing_targets\":[]"));
        assertTrue(EquipmentSmithing.upgrade(unmapped, base, transform(base)).isEmpty());
        assertTrue(EquipmentSmithing.upgrade(configured, base, vanilla).isEmpty());
        assertTrue(EquipmentSmithing.upgrade(EquipmentRules.EMPTY, base, transform(base)).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> parse(fixture.replace("\"id\":\"test:upgraded\"", "\"id\":\"test:missing\"")));
        assertThrows(IllegalArgumentException.class, () -> parse(fixture.replaceFirst("\"slot\":\"chest\"", "\"slot\":\"head\"")));
        CustomData.update(DataComponents.CUSTOM_DATA, base, tag ->
                tag.getCompoundOrEmpty(EquipmentState.KEY).putString("gear", "test:upgraded"));
        assertTrue(EquipmentSmithing.upgrade(configured, base, transform(base)).isEmpty());
        CustomData.update(DataComponents.CUSTOM_DATA, base, tag -> tag.putInt(EquipmentState.KEY, 3));
        assertTrue(EquipmentSmithing.upgrade(configured, base, transform(base)).isEmpty());
    }

    @Test void uniqueSignatureSurvivesModificationAndGilding() throws IOException {
        var configured = parse(json.replace("\"uniques\": []", """
                "uniques": [{"id":"test:relic","gear":"scryhat_equipment:blade",
                "families":["scryhat_equipment:vigor","scryhat_equipment:fortune"],"signature":"scryhat_equipment:plate"}]"""));
        var request = new EquipmentRules.Loot("minecraft:iron_sword", 2, 2, 0, "test:relic");
        var state = EquipmentRoller.generate(configured, request, random);
        var sword = new ItemStack(Items.IRON_SWORD);
        state.write(sword);
        assertEquals(Artificer.Reason.UNIQUE, Artificer.quote(configured, sword, Stone.SCOURING, 1).reason());
        var quote = Artificer.quote(configured, sword, Stone.DIVINE, 1);
        var refined = Artificer.result(configured, sword, Stone.DIVINE, quote, random);
        var locked = Gilding.apply(configured, configured.inspect(refined).orElseThrow(), Gilding.Outcome.LOSE, random);
        assertEquals("Unique", locked.rarity());
        assertEquals(state.signature(), locked.signature());
        assertEquals(1, locked.explicit().size());
    }

    private static MultiPackResourceManager resources(Path root) {
        var info = new PackLocationInfo("test", Component.literal("Test"), PackSource.DEFAULT, Optional.empty());
        return new MultiPackResourceManager(PackType.SERVER_DATA, List.of(new PathPackResources(info, root)));
    }

    @Test void reloadPrefersExplicitRulesAndRetainsLastGoodSnapshot(@TempDir Path root) throws IOException {
        var dir = Files.createDirectories(root.resolve("data/scryhat_equipment/equipment"));
        Files.writeString(dir.resolve("defaults.json"), json);
        var snapshot = new EquipmentRules.Snapshot();
        try (var first = resources(root)) {
            snapshot.refresh(first);
            assertTrue(snapshot.rules.items().containsKey("minecraft:iron_sword"));
        }
        Files.writeString(dir.resolve("rules.json"), json.replace("minecraft:iron_sword", "minecraft:stone_sword"));
        try (var override = resources(root)) {
            snapshot.refresh(override);
            assertTrue(snapshot.rules.items().containsKey("minecraft:stone_sword"));
        }
        var previous = snapshot.rules;
        Files.writeString(dir.resolve("rules.json"), json.replace("minecraft:luck", "unknown:missing"));
        try (var broken = resources(root)) {
            snapshot.refresh(broken);
            assertSame(previous, snapshot.rules);
        }
    }

    private ItemStack apply(ItemStack stack, Stone stone) {
        var quote = Artificer.quote(rules, stack, stone, 2);
        assertEquals(Artificer.Reason.READY, quote.reason());
        return Artificer.result(rules, stack, stone, quote, random);
    }

    @Test void reinforceModifyAndPermanentlyLockEveryOutcome() {
        var plain = new ItemStack(Items.IRON_CHESTPLATE);
        plain.set(DataComponents.CUSTOM_NAME, Component.literal("Test"));
        assertEquals(Artificer.Reason.XP, Artificer.quote(rules, plain, Stone.REINFORCEMENT_II, 1).reason());
        var reinforced = apply(plain, Stone.REINFORCEMENT_II);
        assertFalse(plain.has(DataComponents.CUSTOM_DATA));
        assertEquals(592, reinforced.getMaxDamage());
        var magic = apply(reinforced, Stone.TRANSMUTATION);
        assertEquals("Magic", rules.inspect(magic).orElseThrow().rarity());
        assertEquals(Artificer.Reason.DIRTY, Artificer.quote(rules, magic, Stone.REINFORCEMENT_V, 2).reason());
        var rare = apply(magic, Stone.REGAL);
        assertEquals(plain.getHoverName(), rare.getHoverName());
        assertEquals("Common", rules.inspect(apply(rare, Stone.SCOURING)).orElseThrow().rarity());
        assertEquals(Gilding.Reason.STAGE, Gilding.quote(rules, false, rare, true, 5));
        assertEquals(Gilding.Reason.READY, Gilding.quote(rules, true, rare, true, 5));
        var original = rules.inspect(rare).orElseThrow();
        for (var outcome : Gilding.Outcome.values()) {
            var locked = Gilding.apply(rules, original, outcome, random);
            var result = rare.copy();
            locked.write(result);
            assertEquals(original.activeImplicit(), locked.activeImplicit());
            assertTrue(rules.inspect(result).orElseThrow().locked());
            assertThrows(IllegalArgumentException.class, () -> original.write(result));
            for (var stone : Stone.values()) assertEquals(Artificer.Reason.LOCKED, Artificer.quote(rules, result, stone, 10).reason());
        }
    }

    @Test void salvageIsAtomicAndUndefinedTiersFailClosed() throws IOException {
        var configured = rules.withSalvage(new StringReader("""
                {"version":1,"materials":[{"item":"minecraft:iron_chestplate",
                "outputs":[{"item":"minecraft:iron_nugget","count":2}]}]}
                """));
        var plate = new ItemStack(Items.IRON_CHESTPLATE);
        var quote = Salvage.quote(configured, List.of(plate, plate.copy()));
        assertEquals(Salvage.Status.READY, quote.status());
        assertEquals(4, quote.payout().getFirst().getCount());
        var stack = new ItemStack(Items.IRON_NUGGET, 63);
        assertTrue(Salvage.deposit(List.of(stack), quote.payout()).isEmpty());
        assertEquals(63, stack.getCount());
        assertEquals(3, Salvage.deposit(List.of(stack, ItemStack.EMPTY), quote.payout()).orElseThrow().getLast().getCount());
        assertEquals(Salvage.Status.PENDING, Salvage.quote(configured, List.of(apply(plate, Stone.REINFORCEMENT_III))).status());
    }

    @Test @EnabledIfSystemProperty(named = "equipmentPack", matches = ".+")
    void externalPack() throws IOException {
        var dir = Path.of(System.getProperty("equipmentPack"), "data/scryhat_equipment/equipment");
        var pack = parse(Files.readString(dir.resolve("rules.json")))
                .withSalvage(new StringReader(Files.readString(dir.resolve("salvage.json"))));
        assertFalse(pack.materials().isEmpty());
        assertTrue(pack.families().values().stream().anyMatch(f -> f.enabled() && f.binding().attribute().equals(Attributes.LUCK)));
    }
}
