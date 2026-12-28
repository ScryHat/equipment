"""Regenerate original Equipment sprites, models, GUI panels and language keys with Pillow."""
import json
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1] / "common/src/main/resources"
NS = "scryhat_equipment"
ASSETS = ROOT / "assets" / NS
INK = "#211d31"
GOLD = "#f9c76d"
WHITE = "#fff3c9"


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def png(path, image):
    target = ASSETS / f"textures/{path}.png"
    target.parent.mkdir(parents=True, exist_ok=True)
    image.save(target)


def tint(hex_color, dest, amount):
    return tuple(round(int(hex_color[i:i+2], 16) * (1-amount) + int(dest[i:i+2], 16) * amount)
                 for i in (1, 3, 5))


def blank():
    return Image.new("RGBA", (16, 16))


names = {
    "block.scryhat_equipment.artificer_table": "Artificer's Table",
    "block.scryhat_equipment.gilding_altar": "Gilding Altar",
    "gui.scryhat_equipment.gilding.strike": "Strike to confirm",
    "gui.scryhat_equipment.gilding.cost": "One Gilding Bar and five levels",
    "gui.scryhat_equipment.gilding.gain": "25% add, 35% replace an affix",
    "gui.scryhat_equipment.gilding.loss": "25% unchanged, 15% lose an affix",
    "gui.scryhat_equipment.gilding.warning": "Every outcome permanently locks this item."
}


def item(key, label, icon):
    names[f"item.{NS}.{key}"] = label
    png("item/" + key, icon)
    write(ASSETS / f"models/item/{key}.json", {
        "parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/{key}"}})
    item_model(key, "item")


def item_model(key, folder, model=None):
    write(ASSETS / f"items/{key}.json", {"model": {
        "type": "minecraft:model", "model": f"{NS}:{folder}/{model or key}"}})


def currency(base, mark, shape="orb"):
    image = blank()
    draw = ImageDraw.Draw(image)
    shadow, light = tint(base, INK, .52), tint(base, WHITE, .56)
    if shape == "shard":
        draw.polygon([(2, 12), (6, 5), (13, 2), (12, 9), (7, 14)], shadow, INK)
        draw.polygon([(4, 11), (7, 6), (12, 4), (9, 9)], base)
        draw.line([(4, 11), (7, 6), (11, 4)], light)
        draw.line([(5, 12), (11, 6)], light)
        draw.point((7, 6), WHITE)
        return image
    if shape == "orb":
        draw.rounded_rectangle((1, 1, 14, 14), 5, shadow, INK)
        draw.rounded_rectangle((2, 2, 12, 12), 4, base)
        draw.line([(2, 8), (2, 5), (5, 2), (9, 2)], light)
        draw.line([(4, 4), (5, 3), (6, 3)], WHITE)
        draw.point((3, 6), WHITE)
        draw.line([(10, 13), (13, 10)], GOLD)
    else:
        draw.polygon([(1, 2), (7, 0), (14, 2), (13, 10), (8, 15), (2, 10)], shadow, INK)
        draw.polygon([(2, 3), (7, 1), (13, 3), (12, 9), (8, 13), (3, 9)], base, light)
        draw.line([(4, 4), (7, 3), (11, 4)], WHITE)
    for y, row in enumerate(mark.split("/"), 5):
        for x, bit in enumerate(row, 5):
            if bit == "#":
                draw.point((x, y + 1), INK)
    for y, row in enumerate(mark.split("/"), 5):
        for x, bit in enumerate(row, 5):
            if bit == "#":
                draw.point((x, y), WHITE)
    return image


orbs = [
    ("augmentation_stone", "Transmutation", "#308ea8", "..#../.#.#./#...#/.#.#./..#.."),
    ("alteration_stone", "Augmentation", "#389e70", "..#../..#../#####/..#../..#.."),
    ("ascension_stone", "Regal", "#bd743e", "#.#.#/#.#.#/.###./...../.###."),
    ("chaos_orb", "Chaos", "#c74559", "##..#/..##./..#../.##../#..##"),
    ("excision_stone", "Annulment", "#825cc7", "#...#/.#.#./..#../.#.#./#...#"),
    ("refinement_stone", "Divine", "#c68a2b", "..#../.###./#####/.###./..#.."),
    ("jewellers_orb", "Jeweller's", "#5b72bf", ".###./#...#/#.#.#/#...#/.###."),
    ("purification_stone", "Scouring", "#537184", "....#/...#./..#../.#.../####."),
    ("attunement_stone", "Blessed", "#aa589b", "..#../.#.#./..#../..#../.###."),
    ("elevation_stone", "Elevation", "#c77236", "..#../.###./#.#.#/..#../..#..")
]
for key, label, color, mark in orbs:
    item(key, label + (" Stone" if label == "Elevation" else " Orb"), currency(color, mark))
    if key.endswith("_stone") and label != "Elevation":
        item(key.replace("_stone", "_fragment"), label + " Fragment", currency(color, "", "shard"))
for i, (roman, color, rune) in enumerate([
        ("II", "#588995", ".#.#./.#.#./.#.#./.#.#./.#.#."),
        ("III", "#437aab", "#.#.#/#.#.#/#.#.#/#.#.#/#.#.#"),
        ("IV", "#9264ba", "#.#.#/#.#.#/#.#.#/#..#./#..#."),
        ("V", "#c77542", "#...#/#...#/#...#/.#.#./..#..")], 2):
    item(f"reinforcement_stone_{i}", "Reinforcement Stone " + roman, currency(color, rune, "shield"))
for key, color in [("diamond", "#42daca"), ("netherite", "#76616a")]:
    item(key + "_fragment", key.title() + " Fragment", currency(color, "", "shard"))

bar = blank()
d = ImageDraw.Draw(bar)
d.polygon([(0, 8), (4, 3), (13, 3), (15, 6), (15, 9), (11, 13), (2, 13), (0, 11)], "#823e30", INK)
d.polygon([(1, 8), (5, 4), (12, 4), (14, 6), (11, 10), (2, 10)], "#cb773e")
d.line([(1, 8), (5, 4), (11, 4)], GOLD)
d.line([(2, 11), (10, 11), (14, 7)], "#eca057")
d.line([(5, 12), (5, 10), (6, 9)], INK)
d.polygon([(9, 2), (10, 5), (13, 6), (10, 7), (9, 10), (8, 7), (5, 6), (8, 5)], WHITE)
item("gilding_bar", "Gilding Bar", bar)
write(ASSETS / "lang/en_us.json", names)


def panel(size, x, y, slots, accent):
    image = Image.new("RGBA", size, INK)
    d = ImageDraw.Draw(image)
    w, h = size
    d.rectangle((1, 1, w-2, h-2), "#3c384e", accent)
    d.rectangle((4, 4, w-5, h-5), "#302e42", "#63576b")
    for a in (5, w-10):
        for b in (5, h-10):
            d.rectangle((a, b, a+4, b+4), INK)
            d.rectangle((a+1, b+1, a+3, b+3), accent)
            d.point((a+1, b+1), WHITE)
    for row in range(4):
        for col in range(9):
            i, j = x + col*18, y + row*18 + (4 if row == 3 else 0)
            d.rectangle((i-1, j-1, i+16, j+16), "#746a80")
            d.rectangle((i-1, j-1, i+15, j+15), "#524b62", INK)
    for a, b in slots:
        d.rectangle((a-3, b-3, a+18, b+18), INK, accent)
        d.rectangle((a-1, b-1, a+16, b+16), "#534758")
    return image


def button(size, color):
    image = Image.new("RGBA", size, INK)
    w, h = size
    d = ImageDraw.Draw(image)
    d.rectangle((1, 1, w-2, h-2), color)
    d.line([(1, h-3), (1, 1), (w-3, 1)], tint(color, WHITE, .42))
    d.line([(2, h-2), (w-2, h-2), (w-2, 2)], tint(color, INK, .5))
    return image


table = panel((176, 188), 8, 107, [(36, 49), (90, 27)], "#70bfbb")
d = ImageDraw.Draw(table)
d.polygon([(44, 25), (75, 57), (44, 89), (13, 57)], outline="#78748a")
d.rounded_rectangle((24, 37, 64, 77), 14, outline="#51898e")
d.line([(55, 57), (69, 57), (91, 35)], "#70bfbb")
png("gui/artificer/table", table)
altar = panel((192, 178), 16, 94, [(76, 25), (105, 25)], GOLD)
d = ImageDraw.Draw(altar)
for x in (35, 157):
    d.polygon([(x, 23), (x+15, 45), (x, 67), (x-15, 45)], outline="#ae7550")
    d.polygon([(x, 31), (x+4, 42), (x+10, 45), (x+4, 48), (x, 59), (x-4, 48), (x-10, 45), (x-4, 42)], GOLD)
png("gui/gilding/iron", altar)
for name, color in [("apply", "#266864"), ("hover", "#418d85"), ("disabled", "#494455")]:
    png("gui/artificer/" + name, button((78, 15), color))
for name, color in [("mallet", "#8e4d35"), ("hover", "#ca813c"), ("disabled", "#494455")]:
    image = button((23, 23), color)
    d = ImageDraw.Draw(image)
    d.line([(6, 17), (14, 9)], INK, 4)
    d.line([(6, 17), (14, 9)], GOLD, 2)
    d.polygon([(7, 8), (12, 3), (20, 11), (15, 16)], WHITE if name != "disabled" else "#8d8396", INK)
    png("gui/gilding/" + name, image)
for name, glyph in {
    "gear": ["##...##", "#######", "#######", ".#####.", ".#####.", ".#####."],
    "stone": ["..###..", ".#...#.", "#..#..#", "#.###.#", "#..#..#", ".#...#.", "..###.."],
    "bar": [".......", "..#####", ".#...##", "#######", "#....#.", "######."],
    "trash": ["..###..", "#######", ".#.#.#.", ".#.#.#.", ".#.#.#.", ".#####."],
    "die": ["#######", "#.....#", "#.#...#", "#..#..#", "#...#.#", "#.....#", "#######"]
}.items():
    image = blank()
    d = ImageDraw.Draw(image)
    for y, row in enumerate(glyph):
        for x, pixel in enumerate(row):
            if pixel == "#":
                d.rectangle((1+x*2, 1+y*2, 2+x*2, 2+y*2), "#8b8096" if name in ("gear", "stone", "bar") else GOLD)
    for folder in (["artificer", "gilding"] if name == "gear" else ["gilding" if name == "bar" else "artificer"]):
        png(f"gui/{folder}/{name}", image)


def material(key, color, trim=False):
    image = Image.new("RGB", (16, 16), color)
    d = ImageDraw.Draw(image)
    dark, light = tint(color, INK, .34), tint(color, WHITE, .17)
    d.rectangle((0, 0, 15, 15), outline=dark)
    d.line([(1, 14), (1, 1), (14, 1)], light)
    for x, y in [(3, 4), (9, 7), (5, 12)]:
        d.line([(x, y), (x+2, y)], light)
        d.line([(x+2, y+1), (x+4, y+1)], dark)
    if trim:
        d.rectangle((1, 1, 14, 14), outline="#c68b4c")
        for x in (2, 12):
            for y in (2, 12):
                d.rectangle((x, y, x+1, y+1), GOLD)
                d.point((x, y), WHITE)
        d.polygon([(7, 3), (9, 6), (12, 8), (9, 9), (8, 12), (6, 9), (3, 7), (6, 6)], INK, GOLD)
        d.rectangle((7, 7, 8, 8), WHITE)
    png("block/" + key, image)


def box(start, end, texture):
    return {"from": start, "to": end, "faces": {face: {"texture": "#" + texture}
            for face in ("down", "up", "west", "east", "north", "south")}}


def model(key, elements, textures):
    write(ASSETS / f"models/block/{key}.json", {
        "parent": "minecraft:block/block",
        "textures": {k: f"{NS}:block/{v}" for k, v in textures.items()},
        "elements": elements})


for key, color in [("walnut", "#734739"), ("brass", "#d6914a"), ("slate", "#514958"),
                   ("linen", "#ebce97"), ("ink", INK), ("patina", "#347779"), ("basalt", "#433750")]:
    material(key, color, key in ("patina", "basalt"))

altar_key = "gilding_altar"
table_key = "artificer_table"
model(altar_key, [box([0, 0, 0], [16, 16, 16], "seal")], {"seal": "basalt", "particle": "basalt"})
write(ASSETS / f"blockstates/{altar_key}.json", {"variants": {"": {"model": f"{NS}:block/{altar_key}"}}})
item_model(altar_key, "block")
pedestal = [box([a, low, a], [16-a, high, 16-a], texture) for a, low, high, texture in [
    (2, 0, 1, "slate"), (3, 1, 2, "brass"), (5, 2, 5, "walnut"),
    (3, 5, 6, "brass"), (1, 6, 8, "walnut"), (0, 8, 9, "patina")]]
pedestal.extend([
    box([6, 9, 10], [14, 10, 16], "walnut"),
    box([7, 10, 10], [13, 11, 15], "linen"),
    box([13, 9, 7], [16, 11, 10], "ink"),
    box([14, 11, 8], [15, 12, 9], "brass")
])
wax = {
    "plain": "#efcf94", "white": "#f8ecda", "orange": "#e78742", "magenta": "#c454a4",
    "light_blue": "#6ec0d2", "yellow": "#ffda61", "lime": "#98ce4f", "pink": "#eb91ae",
    "gray": "#535560", "light_gray": "#aaadb0", "cyan": "#349f9d", "purple": "#89409e",
    "blue": "#40539d", "brown": "#844c37", "green": "#617934", "red": "#b53c3a", "black": "#302c3a"
}
for color, value in wax.items():
    material("wax_" + color, value)
variants = {}
for count, wicks in enumerate([
        [(3, 16, 12)], [(1, 15, 12), (5, 16, 13)],
        [(3, 13, 10), (1, 15, 12), (4, 16, 13)],
        [(2, 13, 11), (5, 15, 11), (1, 15, 14), (4, 16, 14)]], 1):
    parts = pedestal.copy()
    for x, y, z in wicks:
        parts.append(box([x-1, 9, z-1], [x+1, y-1, z+1], "wax"))
        parts.append(box([x-.5, y-1, z-.5], [x+.5, y, z+.5], "ink"))
    parent = f"table_{count}_plain"
    textures = {k: k for k in ("walnut", "brass", "slate", "patina", "linen", "ink")}
    model(parent, parts, dict(textures, particle="walnut", wax="wax_plain"))
    for color in wax:
        key = f"table_{count}_{color}"
        if color != "plain":
            write(ASSETS / f"models/block/{key}.json", {
                "parent": f"{NS}:block/{parent}", "textures": {"wax": f"{NS}:block/wax_{color}"}})
        for turn, facing in enumerate(("north", "east", "south", "west")):
            variants[f"candle_color={color},candles={count},facing={facing}"] = {
                "model": f"{NS}:block/{key}", "y": 90 * turn}
write(ASSETS / f"blockstates/{table_key}.json", {"variants": variants})
item_model(table_key, "block", "table_1_plain")
for key in (table_key, altar_key):
    write(ROOT / f"data/{NS}/loot_table/blocks/{key}.json", {
        "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
            {"type": "minecraft:item", "name": f"{NS}:{key}"}],
            "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
