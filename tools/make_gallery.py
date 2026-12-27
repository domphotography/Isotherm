#!/usr/bin/env python3
"""Fills docs/images/gallery with the pictures for a mod page and lists them in images_info.txt. Run from the project root."""
import os, shutil

SOURCE, TARGET = "docs/images/", "docs/images/gallery/"
IMAGES = [
    ("heat_pipe_overlay", "Build a heat pipe",
     "Copper carries heat from a pool of lava into a hut in the snow. The numbers show the temperature of every block and of the air."),
    ("room", "Hot air rises",
     "Shortly after lighting a campfire: warm air climbs and spreads under the ceiling while the floor is still cool."),
    ("glow_fresh_obsidian", "Hot rock and metal glow",
     "Obsidian that was lava a moment ago glows bright orange, next to a copper chain that fades to dull red as it gets cooler."),
    ("freezing", "Survive the cold",
     "Frozen solid on the frozen peaks at night. Warm clothes, shelter and a fire keep you alive."),
    ("thermal", "Soar on hot air",
     "Rising hot air over a lava lake lifts a player gliding with an elytra."),
    ("thermometers", "Three thermometers",
     "A mercury and a digital thermometer on the wall, and an infrared thermometer in the hand."),
    ("thaw_after", "Fire thaws snow",
     "A campfire has melted a bare patch into the snow. The rest of the snow stays."),
    ("mobs_warm", "Animals look for warmth",
     "In a cold pen, chickens gather towards the wall that is heated by lava behind it."),
]

os.makedirs(TARGET, exist_ok=True)
blocks = []
for index, (name, title, description) in enumerate(IMAGES, 1):
    file = f"{index:02d}_{name}.png"
    shutil.copyfile(f"{SOURCE}{name}.png", TARGET + file)
    blocks.append(f"File: {file}\nTitle: {title}\nDescription: {description}\nOrder: {index}\n")
with open(TARGET + "images_info.txt", "w") as f:
    f.write("\n".join(blocks))
