package com.scryhat.equipment;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.io.Reader;
import java.util.*;

import static com.scryhat.equipment.EquipmentState.Roll;

public record EquipmentRules(Map<String, Gear> items, Map<String, Family> families, List<List<Integer>> weights,
                             Map<String, Unique> uniques, Map<String, Loot> loot, Map<String, List<Goods>> materials) {
    public static final EquipmentRules EMPTY = new EquipmentRules(Map.of(), Map.of(), List.of(), Map.of(), Map.of(), Map.of());
    public static final Identifier PATH = Identifier.parse("scryhat_equipment:equipment/rules.json");
    private static final Identifier DEFAULTS = Identifier.parse("scryhat_equipment:equipment/defaults.json");
    public static final Identifier SALVAGE = Identifier.parse("scryhat_equipment:equipment/salvage.json");
    // Keep persisted v1 rolls integral, including fractional rates and half-point hits.
    public static int scale(String stat) {
        return switch (stat) {
            case "energy_regen" -> 10;
            case "energy_on_hit" -> 2;
            default -> 1;
        };
    }
    private static final Map<MinecraftServer, Snapshot> SERVERS = new WeakHashMap<>();

    public record Gear(String id, String kind, String slot, List<String> families, String implicit, int durability,
                List<String> replace, List<String> gildingFamilies, List<String> smithingTargets) {
        public Gear(String id, String kind, String slot, List<String> families, String implicit, int durability,
                    List<String> replace, List<String> gildingFamilies) {
            this(id, kind, slot, families, implicit, durability, replace, gildingFamilies, List.of());
        }

        public boolean armor() { return kind.equals("armor") || kind.equals("robe"); }
    }
    public record Range(String id, int tier, double min, double max) {}
    public record Family(String id, String stat, boolean enabled, int weight, List<String> conflicts,
                         Map<Integer, Range> tiers, Binding binding, int scale, String unit,
                         int minGearTier, int maxGearTier, boolean doubleTwoHanded) {
        public boolean eligible(int gearTier) {
            return enabled && gearTier >= minGearTier && gearTier <= maxGearTier;
        }

        public boolean conflicts(Family other) {
            return id.equals(other.id) || conflicts.contains(other.id) || other.conflicts.contains(id);
        }
    }
    public record Unique(String gear, List<String> families, String signature) {}
    public record Loot(String item, int tier, int count, int guarantee, String unique, boolean reinforced) {
        public Loot(String item, int tier, int count, int guarantee, String unique) {
            this(item, tier, count, guarantee, unique, false);
        }
    }
    public record Goods(String item, int count) {}
    public static final class Snapshot {
        private ResourceManager resources;
        public EquipmentRules rules = EMPTY;

        void refresh(ResourceManager next) {
            if (resources == next) return;
            resources = next;
            var path = next.getResource(PATH).isPresent() ? PATH : DEFAULTS;
            var file = next.getResource(path);
            if (file.isEmpty()) {
                rules = EMPTY;
                return;
            }
            try (var reader = file.get().openAsReader()) {
                rules = parse(reader);
                LogUtils.getLogger().info("Loaded {} equipment items from {}", rules.items.size(), path);
            } catch (IOException | IllegalArgumentException | com.google.gson.JsonParseException e) {
                LogUtils.getLogger().error("Rejected data/{}/{} from {}; retaining previous equipment rules: {}",
                        path.getNamespace(), path.getPath(), file.get().sourcePackId(), e.getMessage());
                return;
            }
            var salvage = next.getResource(SALVAGE);
            if (salvage.isEmpty()) return;
            try (var reader = salvage.get().openAsReader()) {
                rules = rules.withSalvage(reader);
                LogUtils.getLogger().info("Loaded {} salvage materials", rules.materials.size());
            } catch (IOException | IllegalArgumentException | com.google.gson.JsonParseException e) {
                LogUtils.getLogger().error("Rejected {} from {}; salvage disabled: {}", SALVAGE, salvage.get().sourcePackId(), e.getMessage());
            }
        }
    }

    public static EquipmentRules current(MinecraftServer server) {
        return snapshot(server).rules;
    }

    public static Snapshot snapshot(MinecraftServer server) {
        Snapshot snapshot;
        synchronized (SERVERS) {
            snapshot = SERVERS.computeIfAbsent(server, ignored -> new Snapshot());
        }
        snapshot.refresh(server.getResourceManager());
        return snapshot;
    }

    // SmithingTransformRecipe.assemble has no level argument. Never use a different server's snapshot.
    public static EquipmentRules smithingRules() {
        synchronized (SERVERS) {
            for (var server : SERVERS.keySet()) {
                if (server.getRunningThread() == Thread.currentThread() && server.isRunning()) return current(server);
            }
        }
        return EMPTY;
    }

    public Optional<EquipmentState> inspect(ItemStack stack) {
        var gear = items.get(EquipmentState.itemId(stack));
        if (gear == null) return Optional.empty();
        boolean artifact = gear.kind.equals("artifact");
        if (artifact && (stack.isDamageableItem() || stack.isEnchanted())) return Optional.empty();
        return EquipmentState.read(stack).result()
                .filter(stored -> stored.isPresent() || !artifact || Equipment.isArtifact(stack)).map(stored ->
                stored.orElseGet(() -> EquipmentState.plain(stack, gear.id, gear.kind))).filter(this::available);
    }

    public boolean available(EquipmentState state) {
        var gear = items.get(state.base());
        if (gear == null || !gear.id.equals(state.gear()) || !gear.kind.equals(state.kind())) return false;
        if (state.activeImplicit().isPresent() && !known(state.activeImplicit().get(), gear.implicit)) return false;
        if (state.unique().isPresent()) {
            var unique = uniques.get(state.unique().get());
            if (unique == null || !unique.gear.equals(gear.id) || !known(state.signature().orElseThrow(), unique.signature)
                    || (!state.locked() && !state.explicit().stream().map(Roll::family).toList().containsAll(unique.families))) return false;
        }
        boolean hasGildedRoll = false;
        for (var roll : state.explicit()) {
            if (!gear.families.contains(roll.family())) {
                if (!state.locked() || hasGildedRoll || !gear.gildingFamilies.contains(roll.family())) return false;
                hasGildedRoll = true;
            }
            if (!known(roll, roll.family())) return false;
            for (var other : state.explicit()) {
                if (other != roll && families.get(roll.family()).conflicts.contains(other.family())) return false;
            }
        }
        return true;
    }

    private boolean known(Roll roll, String family) {
        var f = families.get(roll.family());
        var range = f == null ? null : f.tiers.get(roll.tier());
        return roll.family().equals(family) && range != null && f.enabled && range.id.equals(roll.id());
    }

    private static JsonObject document(Reader reader) throws IOException {
        var input = new JsonReader(reader);
        input.setStrictness(Strictness.STRICT);
        var root = object(read(input, 0));
        require(input.peek() == JsonToken.END_DOCUMENT, "Trailing JSON");
        integer(root, "version", 1, 1);
        return root;
    }

    public EquipmentRules withSalvage(Reader reader) throws IOException {
        var root = document(reader);
        var materials = new HashMap<String, List<Goods>>();
        for (var element : array(root, "materials")) {
            var entry = object(element);
            String item = id(text(entry, "item"));
            require(items.containsKey(item) && validItem(item), "Unknown salvage base " + item);
            var returns = goods(entry, "outputs");
            for (var output : returns) {
                require(Set.of("minecraft:leather", "minecraft:copper_ingot", "minecraft:iron_nugget", "minecraft:gold_nugget",
                        "scryhat_equipment:diamond_fragment", "scryhat_equipment:netherite_fragment").contains(output.item)
                        || output.item.matches("minecraft:[a-z_]+_wool"), "Unsupported salvage material " + output.item);
            }
            require(materials.put(item, returns) == null, "Duplicate salvage base " + item);
        }
        return new EquipmentRules(items, families, weights, uniques, loot, Map.copyOf(materials));
    }

    public static EquipmentRules parse(Reader reader) throws IOException {
        var root = document(reader);
        var ids = new HashSet<String>();
        var families = new HashMap<String, Family>();
        var stats = new HashMap<String, Family>();
        for (var element : array(root, "families")) {
            var json = object(element);
            String id = define(json, ids);
            String stat = text(json, "stat");
            require(stat.matches("[a-z0-9_.-]+"), "Invalid stat label " + stat);
            boolean enabled = bool(json, "enabled");
            int scale = json.has("scale") ? integer(json, "scale", 1, 1000000) : 1;
            int minTier = json.has("min_gear_tier") ? integer(json, "min_gear_tier", 1, 5) : 1;
            int maxTier = json.has("max_gear_tier") ? integer(json, "max_gear_tier", minTier, 5) : 5;
            boolean doubleTwoHanded = !json.has("double_two_handed") || bool(json, "double_two_handed");
            Binding binding = enabled || json.has("attribute") ? binding(json) : null;
            String unit = json.has("unit") ? text(json, "unit") : binding != null && binding.percentage() ? "%" : "";
            var tiers = new TreeMap<Integer, Range>();
            for (var t : array(json, "tiers")) {
                var entry = object(t);
                String key = define(entry, ids);
                int tier = integer(entry, "tier", 1, 5);
                double min = scaled(entry.get("min"), scale), max = scaled(entry.get("max"), scale);
                require(min >= 0 && min <= max && max < Integer.MAX_VALUE
                        && (!enabled || min == Math.rint(min) && max == Math.rint(max)), key + ": invalid range");
                require(tiers.put(tier, new Range(key, tier, min, max)) == null, id + ": duplicate tier " + tier);
            }
            require(!tiers.isEmpty() && tiers.lastKey() == tiers.size(), id + ": missing tier");
            families.put(id, new Family(id, stat, enabled && binding != null, integer(json, "weight", 1, Integer.MAX_VALUE),
                    refs(json, "conflicts"), Map.copyOf(tiers), binding, scale, unit, minTier, maxTier, doubleTwoHanded));
            if (families.get(id).enabled()) {
                var previous = stats.putIfAbsent(stat, families.get(id));
                require(previous == null || previous.binding.equals(binding) && previous.scale == scale
                        && previous.unit.equals(unit), "Conflicting bindings for " + stat);
            }
        }
        for (var family : families.values()) for (var conflict : family.conflicts) {
            require(families.containsKey(conflict) && !family.id.equals(conflict), family.id + ": invalid conflict " + conflict);
        }
        var weights = new ArrayList<List<Integer>>();
        for (var element : array(root, "tier_weights")) {
            require(element.isJsonArray() && element.getAsJsonArray().size() == 5, "Expected five tier weights");
            var row = new ArrayList<Integer>();
            for (var w : element.getAsJsonArray()) {
                double value = number(w);
                require(value == Math.rint(value) && value >= 0 && value <= Integer.MAX_VALUE
                        && (row.size() <= weights.size() || value == 0), "Invalid tier weight row " + (weights.size() + 1));
                row.add((int) value);
            }
            require(row.stream().anyMatch(w -> w > 0), "Empty tier weight row");
            weights.add(List.copyOf(row));
        }
        require(weights.size() == 5, "Expected five equipment tiers");
        var selectors = new HashMap<String, Gear>();
        var items = new HashMap<String, Gear>();
        for (var element : array(root, "gear")) {
            var json = object(element);
            String id = define(json, ids);
            var gear = new Gear(id, text(json, "kind"), text(json, "slot"), refs(json, "families"),
                    json.has("implicit") ? id(text(json, "implicit")) : null,
                    json.has("reinforced_durability") ? integer(json, "reinforced_durability", 1, Integer.MAX_VALUE) : 0,
                    json.has("replace_modifiers") ? refs(json, "replace_modifiers") : List.of(),
                    json.has("gilding_families") ? refs(json, "gilding_families") : List.of(),
                    json.has("smithing_targets") ? refs(json, "smithing_targets") : List.of());
            require(EquipmentState.KINDS.contains(gear.kind) && (gear.armor()
                    ? Set.of("head", "chest", "legs", "feet").contains(gear.slot)
                    : gear.durability == 0 && (Set.of("melee", "magic").contains(gear.kind)
                    ? Set.of("hand", "mainhand", "offhand").contains(gear.slot) : gear.slot.equals("offhand"))),
                    id + ": invalid kind/slot");
            require(gear.replace.isEmpty() || gear.kind.equals("robe") && gear.implicit != null, id + ": invalid replacement");
            for (String ref : gear.families) validateFamily(families, gear, ref);
            for (String ref : gear.gildingFamilies) validateFamily(families, gear, ref);
            if (gear.implicit != null) {
                validateFamily(families, gear, gear.implicit);
                require(!gear.families.contains(gear.implicit), id + ": implicit in explicit pool");
            }
            boolean optional = json.has("optional") && bool(json, "optional");
            var bases = bases(json, optional);
            require(optional || !bases.isEmpty(), id + ": empty selector");
            for (String base : bases) {
                require(!base.equals("minecraft:air") && (optional || validItem(base)), id + ": unknown item " + base);
                require(!base.matches("minecraft:.*_(pickaxe|hoe|shovel)") && (!base.matches("minecraft:.*_axe") || gear.kind.equals("melee")),
                        id + ": ineligible tool " + base);
                require(items.put(base, gear) == null, "Overlapping selector " + base);
            }
            selectors.put(id, gear);
        }
        for (var source : selectors.values()) {
            for (String targetId : source.smithingTargets) {
                var target = selectors.get(targetId);
                require(target != null && target != source && source.kind.equals(target.kind)
                        && source.slot.equals(target.slot) && source.durability == target.durability
                        && new HashSet<>(source.families).equals(new HashSet<>(target.families))
                        && new HashSet<>(source.gildingFamilies).equals(new HashSet<>(target.gildingFamilies))
                        && compatibleImplicit(source, target, families),
                        source.id + ": incompatible smithing target " + targetId);
            }
        }
        var uniques = new HashMap<String, Unique>();
        for (var element : array(root, "uniques")) {
            var json = object(element);
            String id = define(json, ids);
            var gear = selectors.get(text(json, "gear"));
            var fixed = refs(json, "families");
            var signature = text(json, "signature");
            require(gear != null && fixed.size() == 2 && gear.families.containsAll(fixed)
                    && fixed.stream().allMatch(f -> families.get(f).enabled)
                    && !families.get(fixed.getFirst()).conflicts(families.get(fixed.getLast()))
                    && !gear.families.contains(signature) && !signature.equals(gear.implicit), id + ": invalid unique");
            validateFamily(families, gear, signature);
            require(families.get(signature).enabled, id + ": disabled signature");
            uniques.put(id, new Unique(gear.id, fixed, signature));
        }
        var ordinary = new HashSet<String>();
        selectors.values().forEach(gear -> {
            ordinary.addAll(gear.families);
            if (gear.implicit != null) ordinary.add(gear.implicit);
        });
        uniques.values().forEach(unique -> ordinary.add(unique.signature));
        for (var gear : selectors.values()) {
            for (var ref : gear.gildingFamilies) require(!ordinary.contains(ref), gear.id + ": nonexclusive Gilding family " + ref);
        }
        var loot = new HashMap<String, Loot>();
        for (var element : array(root, "loot")) {
            var json = object(element);
            String id = define(json, ids);
            int count = integer(json, "count", 0, 2);
            var entry = new Loot(text(json, "item"), integer(json, "tier", 1, 5), count,
                    integer(json, "guarantee", 0, count), json.has("unique") ? text(json, "unique") : null,
                    json.has("reinforced") && bool(json, "reinforced"));
            var gear = items.get(entry.item);
            require(!entry.reinforced || entry.tier >= 2, id + ": reinforcement requires equipment tier II+");
            require(gear != null && validItem(entry.item) && (entry.unique == null || count == 2
                    && uniques.containsKey(entry.unique) && uniques.get(entry.unique).gear.equals(gear.id)), id + ": invalid loot target");
            loot.put(id, entry);
        }
        var result = new EquipmentRules(Map.copyOf(items), Map.copyOf(families), List.copyOf(weights),
                Map.copyOf(uniques), Map.copyOf(loot), Map.of());
        loot.forEach((id, entry) -> require(EquipmentRoller.possible(result, entry), id + ": impossible loot guarantee or pool"));
        return result;
    }

    private static void validateFamily(Map<String, Family> families, Gear gear, String ref) {
        var f = families.get(ref);
        require(f != null, gear.id + ": unresolved family " + ref);
    }

    private static boolean compatibleImplicit(Gear source, Gear target, Map<String, Family> families) {
        if (Objects.equals(source.implicit, target.implicit)) return true;
        if (source.implicit == null || target.implicit == null) return false;
        var before = families.get(source.implicit);
        var after = families.get(target.implicit);
        return !before.enabled && !after.enabled && before.stat.equals(after.stat);
    }

    private static Binding binding(JsonObject json) {
        var key = Identifier.parse(id(text(json, "attribute")));
        String operation = text(json, "operation");
        var op = Arrays.stream(Operation.values()).filter(o -> o.getSerializedName().equals(operation))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Invalid operation " + operation));
        boolean optional = json.has("optional") && bool(json, "optional");
        var holder = BuiltInRegistries.ATTRIBUTE.get(key);
        require(optional || holder.isPresent(), "Unknown attribute " + key);
        if (holder.isEmpty()) {
            LogUtils.getLogger().info("Inactive optional attribute {}", key);
            return null;
        }
        return new Binding(holder.get(), op);
    }

    private static Set<String> bases(JsonObject json, boolean optional) {
        var result = new LinkedHashSet<String>();
        var selectors = array(json, "items");
        require(!selectors.isEmpty(), "Empty item selector");
        for (var element : selectors) {
            require(element.isJsonPrimitive() && element.getAsJsonPrimitive().isString(), "Invalid item selector");
            String selector = element.getAsString();
            if (!selector.startsWith("#")) {
                require(result.add(id(selector)), "Repeated item " + selector);
                continue;
            }
            var key = TagKey.create(Registries.ITEM, Identifier.parse(id(selector.substring(1))));
            var tag = BuiltInRegistries.ITEM.get(key);
            require(optional || tag.isPresent() && tag.get().size() > 0, "Missing or empty item tag " + selector);
            tag.ifPresent(entries -> entries.forEach(entry -> {
                String item = BuiltInRegistries.ITEM.getKey(entry.value()).toString();
                require(result.add(item), "Overlapping item " + item);
            }));
        }
        return result;
    }

    private static boolean validItem(String item) {
        return !item.equals("minecraft:air") && BuiltInRegistries.ITEM.containsKey(Identifier.parse(id(item)));
    }

    private static List<Goods> goods(JsonObject json, String key) {
        var result = new ArrayList<Goods>();
        for (var element : array(json, key)) {
            var entry = object(element);
            String item = text(entry, "item");
            require(validItem(item), key + ": missing " + item);
            result.add(new Goods(item, integer(entry, "count", 1, Integer.MAX_VALUE)));
        }
        require(!result.isEmpty() && result.size() <= 9, "Invalid payout " + key);
        return List.copyOf(result);
    }

    // Gson's tree parser normally overwrites duplicate keys before validation.
    private static JsonElement read(JsonReader in, int depth) throws IOException {
        require(depth < 16, "Excess nesting at " + in.getPath());
        if (in.peek() == JsonToken.BEGIN_OBJECT) {
            var object = new JsonObject();
            in.beginObject();
            while (in.hasNext()) {
                String key = in.nextName();
                require(!object.has(key), "Duplicate key " + in.getPath());
                object.add(key, read(in, depth + 1));
            }
            in.endObject();
            return object;
        }
        if (in.peek() == JsonToken.BEGIN_ARRAY) {
            var array = new JsonArray();
            in.beginArray();
            while (in.hasNext()) array.add(read(in, depth + 1));
            in.endArray();
            return array;
        }
        return JsonParser.parseReader(in);
    }

    private static JsonObject object(JsonElement e) {
        require(e.isJsonObject(), "Expected object: " + e);
        return e.getAsJsonObject();
    }
    private static JsonArray array(JsonObject o, String key) {
        require(o.has(key) && o.get(key).isJsonArray(), "Expected array " + key);
        return o.getAsJsonArray(key);
    }
    private static String text(JsonObject o, String key) {
        var v = o.get(key);
        require(v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isString() && !v.getAsString().isBlank(), "Expected string " + key);
        return v.getAsString();
    }
    private static boolean bool(JsonObject o, String key) {
        var v = o.get(key);
        require(v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isBoolean(), "Expected boolean " + key);
        return v.getAsBoolean();
    }
    private static double number(JsonElement v) {
        require(v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber() && Double.isFinite(v.getAsDouble()), "Expected number: " + v);
        return v.getAsDouble();
    }
    private static double scaled(JsonElement value, int scale) {
        double n = number(value);
        return java.math.BigDecimal.valueOf(n).multiply(java.math.BigDecimal.valueOf(scale)).doubleValue();
    }
    private static int integer(JsonObject o, String key, int min, int max) {
        double n = number(o.get(key));
        require(n >= min && n <= max && n == Math.rint(n), "Invalid " + key + ": " + n);
        return (int) n;
    }
    private static String id(String id) {
        require(id.indexOf(':') > 0 && !id.endsWith(":") && Identifier.tryParse(id) != null, "Invalid ID " + id);
        return id;
    }
    private static String define(JsonObject o, Set<String> ids) {
        String key = id(text(o, "id"));
        require(ids.add(key), "Duplicate ID " + key);
        return key;
    }
    private static List<String> refs(JsonObject o, String key) {
        var result = new LinkedHashSet<String>();
        for (var v : array(o, key)) {
            require(v.isJsonPrimitive() && v.getAsJsonPrimitive().isString() && result.add(id(v.getAsString())), "Invalid or duplicate " + key + ": " + v);
        }
        return List.copyOf(result);
    }
    private static void require(boolean valid, String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }
}
