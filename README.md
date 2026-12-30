# ScryHat Equipment

Standalone, server-authoritative equipment for Minecraft 26.2. Install the matching
`scryhat_equipment` jar on the server and clients. Fabric requires Fabric API;
NeoForge uses its own events. No other ScryHat mod is required.

With JDK 25 installed, run `./gradlew :fabric:build :neoforge:build`
(`gradlew.bat :fabric:build :neoforge:build` on Windows). Use the JAR for
your loader from `fabric/build/libs/` or `neoforge/build/libs/`, not both.

Both builds run the shared gameplay tests. Add `-PequipmentPack=/absolute/path/to/pack`
to exercise an external pack's rules and salvage files with vanilla attributes
and optional providers absent. The optional test expects an enabled Luck binding
and a nonempty salvage table. Art is checked in; to regenerate, run
`python3 tools/generate_assets.py` with Pillow installed.

## Releases

Equipment is unreleased. Non-main branch pushes, tags and pull requests run read-only
checks. A push to `main` runs the same Java 25 Fabric and NeoForge builds and
tests before calling the pinned ScryHat release and catalog workflow.

Merge the shared catalog support first. Only a new release intent in root
`release.json` requests publication. Leave it absent for ordinary development.
For an approved release, provide exactly `version`, `channel` and a plain-text
`changelog`. Use `x.y.z-beta.N` with `beta` or `x.y.z` with `stable`. Update the
subprojects version in `build.gradle` in the same change: the pipeline does not
inject a version. Both built JAR descriptors must match `version` exactly.

## Try it

`/equipment` inspects the held item and active bonuses. Operators can use
`/equipment roll 0`, `1` or `2` on one eligible unlocked, non-Unique item,
or `/equipment give scryhat_equipment:sample` to generate a reinforced Rare
chestplate. The small fallback pool supports an iron chestplate and iron,
diamond and netherite swords. Hold Alt/Option over gear for ranges.
There is **no vanilla loot injection**, automatic recipe or merchant registration.
Use `/give` or a separate distribution pack for the following registry paths
under `scryhat_equipment:`.

* `artificer_table` accepts one item and a currency stack. Apply consumes
  one currency and one experience level, or two levels for reinforcement.
  The server checks the quote, player, station, access, costs and current
  inputs again before committing. Cancel returns the inputs.
* `gilding_altar` requires an eligible explicit, a compatible exclusive
  pool, one `gilding_bar` and five levels. Confirming adds (25%), replaces
  (35%), keeps (25%) or loses (15%) an explicit. **All outcomes lock the item.**
  This blocks further modification, enchanting, smithing upgrades and stripping
  the lock via grindstone or repair crafting. Normal anvil repairs and renames remain.

| Currency path | Effect |
| --- | --- |
| `augmentation_stone` | Transmutation: Common to Magic |
| `alteration_stone` | Augmentation: reroll the sole Magic explicit |
| `ascension_stone` | Regal: add a second explicit |
| `chaos_orb` | Replace one Rare explicit |
| `excision_stone` | Annulment: remove one explicit |
| `refinement_stone` | Divine: reroll explicit values only |
| `purification_stone` | Scouring: remove all explicits |
| `attunement_stone` | Blessed: reroll a variable base implicit |
| `elevation_stone` | Raise one eligible explicit one tier in its family |
| `jewellers_orb` | Add capacity up to three through the optional Enchanting API |
| `reinforcement_stone_2` through `_5` | Raise a clean Common item's tier; armor also receives configured durability and eligible implicit |

Uniques retain their signature and identity. They accept Divine and Blessed
only at the table. Non-Unique, unlocked rarity follows actual explicit count:
0 Common, 1 Magic, 2 Rare. Reinforcement rejects enchantments, occupied bindings,
resilience and equal/lower tiers; durability or tier alone does not imply reinforcement.

## Datapack contract

The highest-priority `data/scryhat_equipment/equipment/rules.json` replaces
the whole v1 document. Start by copying [defaults.json](common/src/main/resources/data/scryhat_equipment/equipment/defaults.json)
to that path; the built-in file is consulted **only if rules.json is absent**.
Use `/reload`. Invalid rules retain the last good snapshot. Missing or bad
salvage data disables new salvage offers. IDs must be unique, namespaced and stable.

Each `gear` selector names exact items and/or `#namespace:item_tag` entries
in its `items` array. Tags expand after reload. Selectors cannot overlap.
`optional:true` allows missing mod items/tags. `armor` and `robe` use
`head`, `chest`, `legs` or `feet`; `melee` and `magic` use `mainhand`,
`offhand` or `hand` (either); `shield` and `artifact` use `offhand`.
Vanilla pickaxes, shovels and hoes are excluded; axes are melee only.
An artifact needs a stored state or a registered passive-item predicate.
`families` is the ordinary pool, `implicit` the optional base family, and
`gilding_families` an exclusive pool. Armor implicits require reinforcement
at tier II+. Robes may list exact `replace_modifiers` to suppress native bonuses
only while the replacement implicit is active; armor and toughness are preserved.

To add an attribute, add a family and reference its ID from the appropriate
selector. For example, with a provider that registers this player attribute:

```json
{
  "id": "example:heat_guard", "stat": "fire_resistance", "enabled": true,
  "attribute": "damagetypes:fire_resistance", "operation": "add_value",
  "optional": true, "unit": "%", "weight": 25, "conflicts": [],
  "tiers": [{"id":"example:heat_guard_1","tier":1,"min":1,"max":3}]
}
```

* `stat` is a display/summary key, not a stat implementation. Families sharing
  it must agree on binding, unit and scale. `add_value` uses native units;
  `add_multiplied_base` and `add_multiplied_total` consume percentage points
  (5 means 0.05). `unit` is display-only. Use `add_value` for percentage-point
  attributes such as Damage Types 0.3.0 resistance or `scryhat_treasure:magic_find`.
  Equipment never computes mitigation, energy, triggers or reward chances.
* Set `optional:true` on a family to log and exclude an absent attribute before
  weighting. Unknown required IDs or operations reject the document. A disabled
  family may omit its binding. A registered attribute must also exist on players.
  Qualifying contributions sum into one transient modifier per attribute and
  operation. Unequipping removes only Equipment's modifier. A registered two-handed
  grip suppresses offhand bonuses and doubles main-hand values unless the family
  sets `double_two_handed:false`.
* `weight` is a positive integer. `conflicts` are symmetric; a family conflicts
  with itself. `min_gear_tier` and `max_gear_tier` default to 1 and 5 for future
  draws. Tiers are contiguous starting at 1. Inclusive, nonnegative finite
  bounds multiplied by `scale` (default 1, maximum 1000000) must be integral
  below 2147483647. Use scale 10 for tenths and 2 for half-points.
* `tier_weights` has five nonempty rows of five relative integer weights.
  No tier may exceed gear tier. A one-tier family normally rolls tier I.
  Named `loot` entries define `item`, `tier`, `count` (0–2), `guarantee`
  (0–count rolls at exactly the item tier), and optionally `reinforced` and
  `unique`. `uniques` use `id`, `gear` selector ID, two fixed `families` and
  a separate `signature`. Impossible guarantees invalidate the document.

## Integration and migration

`com.scryhat.equipment.EquipmentRules.current(server).inspect(stack)` reads
without stamping ordinary items. `EquipmentState.read` and `write` retain
`minecraft:custom_data.wr_equipment` v1, including integer rolls, explicit
reinforcement, locks and unrelated components. **Do not repurpose IDs or change
their scale**. New ranges affect future rolls only. Unknown versions, missing
families and incompatible selectors are unavailable, not rerolled.

Netherite smithing accepts a destination in the same selector. For a different
selector, put `"smithing_targets": ["example:upgraded_chest"]` on the **source**
gear row. This authorizes only the named direction, not a new recipe. Kind,
slot, reinforced durability and ordinary and Gilding family sets must match.
Implicits must match too, except for two disabled families with the same stat.
Both the original stamp and the result must validate. The upgrade only changes
`base` and `gear` on the copied stamp; locked, malformed, unavailable or
incompatible inputs cannot be upgraded. Already mismatched stacks are not
repaired automatically. No world or registry-ID conversion is performed.

Use `EquipmentRoller.possible/generate`, `Artificer.quote/result`,
`Gilding.quote/apply` and `Equipped.resolve` from server adapters. Only Equipment
applies modifiers each tick. Integrators may register `Equipped.registerTwoHanded`,
`Equipment.registerArtifact`, `registerResilience`, `registerGildingGate` and
`registerGildingBar`. Register legacy currencies as `Stone.Currency`; old
namespace items, blocks and fragments still need their owning registrations.
The optional Jeweller's operation fails closed without compatible Enchanting.

Supply `data/scryhat_equipment/equipment/salvage.json`, for example:

```json
{"version":1,"materials":[{"item":"minecraft:iron_chestplate","outputs":[{"item":"minecraft:iron_nugget","count":2}]}]}
```

`Salvage.quote(rules, inputs)` consolidates materials and eligible reinforced
tier II armor fragments into at most nine stacks. Three-capacity eligible
items gain one extra Refinement fragment. Undefined higher-tier reinforced
armor or non-Unique three-affix splits return `PENDING`, not partial payments.
`Salvage.deposit(inventory, payout)` simulates the complete exchange on copies.
The caller owns the access check, stale-quote rejection, inventory commit and
input removal. Salvage is API-only: no progression, NPC or command bypass.
