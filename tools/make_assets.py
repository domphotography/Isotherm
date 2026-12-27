#!/usr/bin/env python3
"""Draws the mod's small pixel-art textures and writes its models, recipes and other data files. Run from the project root."""
import json, os, struct, zlib

A = "src/main/resources/assets/hotcoldwhat/"
D = "src/main/resources/data/"

def png(path, rows):
    h, w = len(rows), len(rows[0])
    raw = b"".join(b"\0" + b"".join(bytes(p) for p in r) for r in rows)
    def chunk(t, d): return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))

def art(path, palette, text):
    colors = {k: tuple(int(v[i:i + 2], 16) for i in range(0, 6, 2)) + (255,) for k, v in palette.items()}
    colors["."] = (0, 0, 0, 0)
    png(A + "textures/" + path + ".png", [[colors[c] for c in line] for line in text.split()])

def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")

# --- Mercury thermometer. Front plate uses x 5-11, y 1-15; one pixel of height = 10 degrees, long tick at 0 (y = 8).
rows = []
for py in range(16):                       # py 0 = top of the texture, i.e. block height 16 - py
    height = 15 - py                       # bottom edge of this pixel row
    row = ""
    for x in range(16):
        if x < 5 or x > 10 or height < 1 or height > 14: row += "w"
        elif x in (5, 10) or height in (1, 14): row += "f"
        elif x in (7, 8): row += "g" if height >= 3 else "p"
        elif 4 <= height <= 13: row += "k" if x == 9 and height % 2 == 0 or height == 8 else "p"
        else: row += "p"
    rows.append(row)
art("block/mercury_thermometer", {"w": "7a5a34", "f": "8f6b3f", "p": "ece6d4", "g": "b9c4c9", "k": "3a3a40"}, "\n".join(rows))
# Light of glowing blocks: nearly white, slightly uneven; colour and strength are added by the renderer.
import random
random.seed(4)
png(A + "textures/misc/glow.png", [[(255, 255, 255, random.choice((205, 220, 235, 255))) for _ in range(16)] for _ in range(16)])
art("block/mercury", {"a": "c8202a", "b": "e8505a"}, "ab\nab")

art("block/digital_thermometer", {"c": "d8dcdf", "d": "a9b0b5", "s": "10201a", "t": "183026", "r": "c84040"}, """
dddddddddddddddd dddddddddddddddd dddddddddddddddd dddddddddddddddd dddddddddddddddd
ddccccccccccccdd ddcssssssssssrdd ddcssssssssssrdd ddcssssssssssrdd ddcttttttttttrdd ddddddddddddddrd
dddddddddddddddd dddddddddddddddd dddddddddddddddd dddddddddddddddd dddddddddddddddd""".replace("ddddddddddddddrd", "dddddddddddddddd").replace("rdd", "cdd"))

art("item/mercury_thermometer", {"f": "8f6b3f", "p": "ece6d4", "g": "b9c4c9", "r": "d02a34", "h": "f07880", "k": "3a3a40", "o": "5c4224"}, """
................ .....oooooo..... .....ofpgpo..... .....opggpo..... .....opggko..... .....opggpo..... .....opggko..... .....oprrpo.....
.....oprrko..... .....oprrpo..... .....oprrko..... .....oprrpo..... .....orhrro..... .....orrrro..... .....oooooo..... ................""")
art("item/digital_thermometer", {"o": "5f676c", "c": "d8dcdf", "d": "a9b0b5", "s": "10201a", "n": "7cffb0", "b": "c84040"}, """
................ ................ ................ .oooooooooooooo. .occcccccccccco. .ocssssssssssco. .ocsnnsnsnnssco. .ocssnsnsnsssco.
.ocsnnsnsnnssco. .ocsnssnssnnsco. .ocsnnsnsnnssco. .ocssssssssssco. .odddddddddbbdo. .oooooooooooooo. ................ ................""")
art("item/infrared_thermometer", {"o": "4a2a18", "c": "e07850", "l": "f8a880", "d": "a04c30", "g": "2c2c34", "h": "484854", "r": "ff3030", "s": "10201a", "n": "7cffb0"}, """
................ ................ ................ ..oooooooooo.... .rgllllllllssoo. .rgcccccccccnnso ..gddddddddcssoo ..oooooodcdooo..
.......ghhgo.... .......oghhgo... ........ghhgo... ........oghhgo.. .........ghhgo.. .........oggo... ................ ................""".replace("ssoo.", "csoo.").replace(".rgcccccccccnnso", ".rgccccccccnnso.").replace("..gddddddddcssoo", "..gddddddddssoo."))

DROP = """
....o....
...obo...
..obbbo..
..obbbo..
.obwbbbo.
.obwbbbo.
.obbbbbo.
..obbbo..
...ooo..."""
pal = {"o": "12284a", "b": "3c9cf0", "w": "c8ecff", "e": "28303c"}
art("gui/sprites/hud/thirst_full", pal, DROP)
art("gui/sprites/hud/thirst_empty", pal, DROP.replace("b", "e").replace("w", "e"))
art("gui/sprites/hud/thirst_half", pal, "\n".join("." * 4 + l[4:] for l in DROP.split()))

# --- Models. Front faces north; the wall is to the south.
def box(a, b, tex="#0", faces="north south east west up down", uv=None):
    f = {}
    for name in faces.split():
        f[name] = {"texture": tex}
        if uv and name in uv: f[name]["uv"] = uv[name]
    return {"from": a, "to": b, "faces": f}

front = lambda x0, y0, x1, y1: {"north": [x0, y0, x1, y1]}
write(A + "models/block/mercury_thermometer.json", {
    "ambientocclusion": False,
    "textures": {"0": "hotcoldwhat:block/mercury_thermometer", "particle": "hotcoldwhat:block/mercury_thermometer", "m": "hotcoldwhat:block/mercury"},
    "elements": [
        box([5, 1, 15], [11, 15, 16], uv={"north": [5, 1, 11, 15], "south": [0, 0, 4, 4], "east": [0, 1, 1, 15], "west": [0, 1, 1, 15], "up": [0, 0, 6, 1], "down": [0, 0, 6, 1]}),
        box([7, 2, 14.25], [9, 4, 15], "#m", "north east west up down")]})
write(A + "models/block/digital_thermometer.json", {
    "ambientocclusion": False,
    "textures": {"0": "hotcoldwhat:block/digital_thermometer", "particle": "hotcoldwhat:block/digital_thermometer"},
    "elements": [box([2, 5, 14], [14, 11, 16], uv={"north": [2, 5, 14, 11], "south": [2, 0, 14, 5], "east": [0, 0, 2, 5], "west": [0, 0, 2, 5], "up": [2, 0, 14, 2], "down": [2, 0, 14, 2]})]})
for name in ("mercury_thermometer", "digital_thermometer"):
    write(A + f"blockstates/{name}.json", {"variants": {
        f"facing={d}": {"model": f"hotcoldwhat:block/{name}", **({"y": r} if r else {})} for d, r in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    write(D + f"hotcoldwhat/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{
        "condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": f"hotcoldwhat:{name}"}], "rolls": 1}]})
for name in ("mercury_thermometer", "digital_thermometer", "infrared_thermometer"):
    parent = "minecraft:item/handheld" if name.startswith("infrared") else "minecraft:item/generated"
    write(A + f"models/item/{name}.json", {"parent": parent, "textures": {"layer0": f"hotcoldwhat:item/{name}"}})
    write(A + f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"hotcoldwhat:item/{name}"}})

# --- Recipes, each unlocked in the recipe book by its characteristic ingredient.
def recipe(name, pattern, key, unlock):
    write(D + f"hotcoldwhat/recipe/{name}.json", {"type": "minecraft:crafting_shaped", "category": "equipment", "key": key, "pattern": pattern,
                                                  "result": {"id": f"hotcoldwhat:{name}"}})
    write(D + f"hotcoldwhat/advancement/recipes/{name}.json", {
        "parent": "minecraft:recipes/root",
        "criteria": {"has_item": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": unlock}]}},
                     "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipes": f"hotcoldwhat:{name}"}}},
        "requirements": [["has_the_recipe", "has_item"]], "rewards": {"recipes": [f"hotcoldwhat:{name}"]}})
recipe("mercury_thermometer", ["G", "C", "S"], {"G": "minecraft:glass_pane", "C": ["minecraft:cinnabar", "minecraft:redstone"], "S": "minecraft:stick"}, "minecraft:glass_pane")
recipe("digital_thermometer", ["III", "RGQ", "III"], {"I": "minecraft:iron_nugget", "R": "minecraft:redstone", "G": "minecraft:glass_pane", "Q": "minecraft:quartz"}, "minecraft:quartz")
recipe("infrared_thermometer", ["CCA", " RC"], {"C": "minecraft:copper_ingot", "A": "minecraft:amethyst_shard", "R": "minecraft:redstone"}, "minecraft:amethyst_shard")

# --- Damage types
write(D + "hotcoldwhat/damage_type/hot_block.json", {"effects": "burning", "exhaustion": 0.1, "message_id": "hotcoldwhat.hot_block", "scaling": "never"})
write(D + "hotcoldwhat/damage_type/dehydration.json", {"exhaustion": 0.0, "message_id": "hotcoldwhat.dehydration", "scaling": "never"})
write(D + "minecraft/tags/damage_type/is_fire.json", {"values": ["hotcoldwhat:hot_block"]})
write(D + "minecraft/tags/damage_type/bypasses_armor.json", {"values": ["hotcoldwhat:hot_block", "hotcoldwhat:dehydration"]})
write(D + "minecraft/tags/damage_type/no_knockback.json", {"values": ["hotcoldwhat:hot_block", "hotcoldwhat:dehydration"]})

write(A + "lang/en_us.json", {
    "block.hotcoldwhat.mercury_thermometer": "Mercury Thermometer",
    "block.hotcoldwhat.digital_thermometer": "Digital Thermometer",
    "item.hotcoldwhat.infrared_thermometer": "Infrared Thermometer",
    "hotcoldwhat.infrared.out_of_range": "Out of range",
    "death.attack.hotcoldwhat.hot_block": "%1$s stood on something far too hot",
    "death.attack.hotcoldwhat.hot_block.player": "%1$s stood on something far too hot while fighting %2$s",
    "death.attack.hotcoldwhat.dehydration": "%1$s died of thirst",
    "death.attack.hotcoldwhat.dehydration.player": "%1$s died of thirst while fighting %2$s",
    "gamerule.hotcoldwhat.thirst": "Hot Cold What: thirst",
    "gamerule.hotcoldwhat.temperature_damage": "Hot Cold What: temperature damage",
    "gamerule.hotcoldwhat.thermals": "Hot Cold What: thermals",
    "gamerule.hotcoldwhat.seasons": "Hot Cold What: seasons",
    "gamerule.hotcoldwhat.season_length": "Hot Cold What: days per season",
    "hotcoldwhat.season.0": "Spring",
    "hotcoldwhat.season.1": "Summer",
    "hotcoldwhat.season.2": "Autumn",
    "hotcoldwhat.season.3": "Winter",
    "hotcoldwhat.settings.season.now": "It is %s, day %s of %s",
    "hotcoldwhat.settings.season.off": "Seasons are off",
    "hotcoldwhat.settings.seasons": "Seasons",
    "hotcoldwhat.settings.seasons.tooltip": "Summers are warmer and winters colder. Only the temperature changes, not the look of the world.",
    "hotcoldwhat.settings.season_length": "Season length",
    "hotcoldwhat.settings.season_length.value": "%s days",
    "hotcoldwhat.settings.season_length.tooltip": "In-game days per season. A change keeps your place in the current season.",
    "key.category.hotcoldwhat.keys": "Hot Cold What",
    "key.hotcoldwhat.settings": "Open settings",
    "key.hotcoldwhat.overlay": "Show or hide block temperatures",
    "hotcoldwhat.settings.open": "Hot Cold What...",
    "hotcoldwhat.settings.title": "Hot Cold What",
    "hotcoldwhat.settings.display": "Display (only for you)",
    "hotcoldwhat.settings.world": "World rules (for everyone)",
    "hotcoldwhat.settings.overlay": "Block temperatures",
    "hotcoldwhat.settings.overlay.tooltip": "Writes the temperature on every nearby block and into the air.",
    "hotcoldwhat.settings.radius": "Distance",
    "hotcoldwhat.settings.radius.value": "%s blocks",
    "hotcoldwhat.settings.radius.tooltip": "How far around you block temperatures are shown.",
    "hotcoldwhat.settings.unit": "Unit",
    "hotcoldwhat.settings.thirst": "Thirst",
    "hotcoldwhat.settings.thirst.tooltip": "You need to drink, more so in the heat.",
    "hotcoldwhat.settings.damage": "Temperature damage",
    "hotcoldwhat.settings.damage.tooltip": "Cold air freezes you and hot blocks burn you.",
    "hotcoldwhat.settings.thermals": "Thermals",
    "hotcoldwhat.settings.thermals.tooltip": "Rising hot air lifts gliders and sinking cold air pushes them down.",
    "hotcoldwhat.settings.locked.tooltip": "Only the world's owner or an operator can change this."})
