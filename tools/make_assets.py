#!/usr/bin/env python3
"""Draws the mod's small pixel-art textures and writes its models, recipes and other data files. Run from the project root."""
import json, os, struct, zlib

A = "src/main/resources/assets/isotherm/"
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
    lines = text.split()
    assert all(len(l) == len(lines[0]) for l in lines), (path, [len(l) for l in lines])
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
    "textures": {"0": "isotherm:block/mercury_thermometer", "particle": "isotherm:block/mercury_thermometer", "m": "isotherm:block/mercury"},
    "elements": [
        box([5, 1, 15], [11, 15, 16], uv={"north": [5, 1, 11, 15], "south": [0, 0, 4, 4], "east": [0, 1, 1, 15], "west": [0, 1, 1, 15], "up": [0, 0, 6, 1], "down": [0, 0, 6, 1]}),
        box([7, 2, 14.25], [9, 4, 15], "#m", "north east west up down")]})
write(A + "models/block/digital_thermometer.json", {
    "ambientocclusion": False,
    "textures": {"0": "isotherm:block/digital_thermometer", "particle": "isotherm:block/digital_thermometer"},
    "elements": [box([2, 5, 14], [14, 11, 16], uv={"north": [2, 5, 14, 11], "south": [2, 0, 14, 5], "east": [0, 0, 2, 5], "west": [0, 0, 2, 5], "up": [2, 0, 14, 2], "down": [2, 0, 14, 2]})]})
for name in ("mercury_thermometer", "digital_thermometer"):
    write(A + f"blockstates/{name}.json", {"variants": {
        f"facing={d}": {"model": f"isotherm:block/{name}", **({"y": r} if r else {})} for d, r in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    write(D + f"isotherm/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{
        "condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": f"isotherm:{name}"}], "rolls": 1}]})
for name in ("mercury_thermometer", "digital_thermometer", "infrared_thermometer"):
    parent = "minecraft:item/handheld" if name.startswith("infrared") else "minecraft:item/generated"
    write(A + f"models/item/{name}.json", {"parent": parent, "textures": {"layer0": f"isotherm:item/{name}"}})
    write(A + f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"isotherm:item/{name}"}})

# --- Recipes, each unlocked in the recipe book by its characteristic ingredient.
def recipe(name, pattern, key, unlock, count=1):
    write(D + f"isotherm/recipe/{name}.json", {"type": "minecraft:crafting_shaped", "category": "equipment", "key": key, "pattern": pattern,
                                                  "result": {"id": f"isotherm:{name}", **({"count": count} if count > 1 else {})}})
    write(D + f"isotherm/advancement/recipes/{name}.json", {
        "parent": "minecraft:recipes/root",
        "criteria": {"has_item": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": unlock}]}},
                     "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipes": f"isotherm:{name}"}}},
        "requirements": [["has_the_recipe", "has_item"]], "rewards": {"recipes": [f"isotherm:{name}"]}})
recipe("mercury_thermometer", ["G", "C", "S"], {"G": "minecraft:glass_pane", "C": ["minecraft:cinnabar", "minecraft:redstone"], "S": "minecraft:stick"}, "minecraft:glass_pane")
recipe("digital_thermometer", ["III", "RGQ", "III"], {"I": "minecraft:iron_nugget", "R": "minecraft:redstone", "G": "minecraft:glass_pane", "Q": "minecraft:quartz"}, "minecraft:quartz")
recipe("infrared_thermometer", ["CCA", " RC"], {"C": "minecraft:copper_ingot", "A": "minecraft:amethyst_shard", "R": "minecraft:redstone"}, "minecraft:amethyst_shard")

# --- Damage types
write(D + "isotherm/damage_type/hot_block.json", {"effects": "burning", "exhaustion": 0.1, "message_id": "isotherm.hot_block", "scaling": "never"})
write(D + "isotherm/damage_type/dehydration.json", {"exhaustion": 0.0, "message_id": "isotherm.dehydration", "scaling": "never"})
write(D + "minecraft/tags/damage_type/is_fire.json", {"values": ["isotherm:hot_block"]})
write(D + "minecraft/tags/damage_type/bypasses_armor.json", {"values": ["isotherm:hot_block", "isotherm:dehydration"]})
write(D + "minecraft/tags/damage_type/no_knockback.json", {"values": ["isotherm:hot_block", "isotherm:dehydration"]})

# --- Linen clothing
write(A + "equipment/linen.json", {"layers": {"humanoid": [{"texture": "isotherm:linen"}], "humanoid_leggings": [{"texture": "isotherm:linen"}]}})
CLOTH = ((236, 226, 200), (226, 214, 184), (214, 200, 168))
def weave(x, y): return CLOTH[0 if (x + y) % 4 == 0 else 1 if (x * 3 + y) % 5 else 2] + (255,)
def layer(path, areas):
    px = [[(0, 0, 0, 0)] * 64 for _ in range(32)]
    for x0, y0, x1, y1, color in areas:
        for y in range(y0, y1):
            for x in range(x0, x1): px[y][x] = weave(x, y) if color is None else color + (255,)
    png(A + "textures/entity/equipment/" + path + "/linen.png", px)
BAND, ROPE = (176, 72, 52), (150, 112, 70)
# Hat: top of the head, a red band, cloth hanging down at the back and sides. Shirt: body and arms. Sandals: soles and straps.
layer("humanoid", [(8, 0, 16, 8, None), (0, 8, 32, 11, None), (0, 10, 32, 11, BAND), (0, 11, 8, 15, None), (16, 11, 32, 16, None),
                   (20, 16, 36, 20, None), (16, 20, 40, 32, None), (23, 20, 25, 23, BAND), (16, 29, 40, 30, ROPE),
                   (44, 16, 48, 20, None), (40, 20, 56, 28, None), (40, 27, 56, 28, BAND),
                   (8, 16, 12, 20, ROPE), (0, 31, 16, 32, ROPE), (0, 28, 16, 29, ROPE), (5, 28, 7, 32, ROPE)])
layer("humanoid_leggings", [(16, 27, 40, 32, None), (16, 27, 40, 28, ROPE), (4, 16, 8, 20, None), (0, 20, 16, 30, None)])

L = {"o": "8a7a58", "c": "ece2c8", "d": "d6c8a8", "b": "b04834", "r": "967046"}
art("item/linen_cloth", L, """
................ ................ ................ ...oooooooooo... ..occcdcccdcoo.. ..ocdcccdcccdco. ..occcdcccdccco. ..odcccdcccdcco.
..occdcccdcccdo. ..odddddddddddo. ..occcdcccdccco. ...ooooooooooo.. ................ ................ ................ ................""")
art("item/linen_hat", L, """
................ ................ ................ .....oooooo..... ....occcccco.... ...occdccdcco... ...occccccdco... ..obbbbbbbbbbo..
..occcccccccco.. .occdccccccdcco. .oddddddddddddo. ..oooooooooooo.. ................ ................ ................ ................""")
art("item/linen_shirt", L, """
................ ...ooo....ooo... ..occco..occco.. .occccoooocccco. .ocdcccbbcccdco. .occcccbbccccco. .obbcccccccccbbo .ooocdccccdcooo.
...occccccccco.. ...occdccccdco.. ...occccccccco.. ...orrrrrrrrro.. ...occcdccccco.. ...odddddddddo.. ....ooooooooo... ................""".replace(".obbcccccccccbbo", ".obbccccccccbbo.").replace("...occccccccco..", "...occcccccco...").replace("...occdccccdco..", "...ocdccccdco...").replace("...orrrrrrrrro..", "...orrrrrrrro...").replace("...occcdccccco..", "...occcdcccco...").replace("...odddddddddo..", "...oddddddddo...").replace("....ooooooooo...", "....oooooooo...."))
art("item/linen_trousers", L, """
................ ................ ....oooooooo.... ....orrrrrro.... ....occcccco.... ....occdccco.... ....cccooccc.... ....ccdoocdc....
....occoocco.... ....odcoocdo.... ....occoocco.... ....occoocco.... ....oddooddo.... ....oooooooo.... ................ ................""".replace("....cccooccc....", "....occoocco....").replace("....ccdoocdc....", "....ocdoocdo...."))
art("item/linen_sandals", L, """
................ ................ ................ ................ ...rr......rr... ...rcr....rcr... ...rr......rr... ..rrrr....rrrr..
..rccr....rccr.. ..rrrr....rrrr.. .occcco..occcco. .orrrro..orrrro. ..oooo....oooo.. ................ ................ ................""")
for name in ("linen_cloth", "linen_hat", "linen_shirt", "linen_trousers", "linen_sandals"):
    write(A + f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"isotherm:item/{name}"}})
    write(A + f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"isotherm:item/{name}"}})
C = {"X": "isotherm:linen_cloth"}
recipe("linen_cloth", ["WS", "SW"], {"W": "minecraft:wheat", "S": "minecraft:string"}, "minecraft:string", 2)
recipe("linen_hat", ["XXX", "X X"], C, "isotherm:linen_cloth")
recipe("linen_shirt", ["X X", "XXX", "XXX"], C, "isotherm:linen_cloth")
recipe("linen_trousers", ["XXX", "X X", "X X"], C, "isotherm:linen_cloth")
recipe("linen_sandals", ["X X", "X X"], C, "isotherm:linen_cloth")
write(D + "isotherm/tags/item/repairs_linen_armor.json", {"values": ["isotherm:linen_cloth"]})
for tag, name in (("head", "hat"), ("chest", "shirt"), ("leg", "trousers"), ("foot", "sandals")):
    write(D + f"minecraft/tags/item/{tag}_armor.json", {"values": [f"isotherm:linen_{name}"]})

write(A + "lang/en_us.json", {
    "item.isotherm.linen_cloth": "Linen Cloth",
    "item.isotherm.linen_hat": "Linen Hat",
    "item.isotherm.linen_shirt": "Linen Shirt",
    "item.isotherm.linen_trousers": "Linen Trousers",
    "item.isotherm.linen_sandals": "Linen Sandals",
    "gamerule.isotherm.melting": "Isotherm: melting",
    "isotherm.settings.melting": "Melting",
    "isotherm.settings.melting.tooltip": "Ice and snow thaw near heat and in warm biomes, and hot sand turns into glass.",
    "block.isotherm.mercury_thermometer": "Mercury Thermometer",
    "block.isotherm.digital_thermometer": "Digital Thermometer",
    "item.isotherm.infrared_thermometer": "Infrared Thermometer",
    "isotherm.infrared.out_of_range": "Out of range",
    "death.attack.isotherm.hot_block": "%1$s stood on something far too hot",
    "death.attack.isotherm.hot_block.player": "%1$s stood on something far too hot while fighting %2$s",
    "death.attack.isotherm.dehydration": "%1$s died of thirst",
    "death.attack.isotherm.dehydration.player": "%1$s died of thirst while fighting %2$s",
    "gamerule.isotherm.thirst": "Isotherm: thirst",
    "gamerule.isotherm.temperature_damage": "Isotherm: temperature damage",
    "gamerule.isotherm.thermals": "Isotherm: thermals",
    "gamerule.isotherm.seasons": "Isotherm: seasons",
    "gamerule.isotherm.season_length": "Isotherm: days per season",
    "isotherm.season.0": "Spring",
    "isotherm.season.1": "Summer",
    "isotherm.season.2": "Autumn",
    "isotherm.season.3": "Winter",
    "isotherm.settings.season.now": "It is %s, day %s of %s",
    "isotherm.settings.season.off": "Seasons are off",
    "isotherm.settings.seasons": "Seasons",
    "isotherm.settings.seasons.tooltip": "Summers are warmer and winters colder. Only the temperature changes, not the look of the world.",
    "isotherm.settings.season_length": "Season length",
    "isotherm.settings.season_length.value": "%s days",
    "isotherm.settings.season_length.tooltip": "In-game days per season. A change keeps your place in the current season.",
    "key.category.isotherm.keys": "Isotherm",
    "key.isotherm.settings": "Open settings",
    "key.isotherm.overlay": "Show or hide block temperatures",
    "isotherm.settings.open": "Isotherm...",
    "isotherm.settings.title": "Isotherm",
    "isotherm.settings.display": "Display (only for you)",
    "isotherm.settings.world": "World rules (for everyone)",
    "isotherm.settings.overlay": "Block temperatures",
    "isotherm.settings.overlay.tooltip": "Writes the temperature on every nearby block and into the air.",
    "isotherm.settings.radius": "Distance",
    "isotherm.settings.radius.value": "%s blocks",
    "isotherm.settings.radius.tooltip": "How far around you block temperatures are shown.",
    "isotherm.settings.unit": "Unit",
    "isotherm.settings.thirst": "Thirst",
    "isotherm.settings.thirst.tooltip": "You need to drink, more so in the heat.",
    "isotherm.settings.damage": "Temperature damage",
    "isotherm.settings.damage.tooltip": "Cold air freezes you and hot blocks burn you.",
    "isotherm.settings.thermals": "Thermals",
    "isotherm.settings.thermals.tooltip": "Rising hot air lifts gliders and sinking cold air pushes them down.",
    "isotherm.settings.locked.tooltip": "Only the world's owner or an operator can change this."})
