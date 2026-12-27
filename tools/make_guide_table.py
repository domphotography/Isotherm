#!/usr/bin/env python3
"""Rewrites the biome table in GUIDE.md from the balance file, so that the two always agree. Run from the project root."""
import re

text = open("src/main/resources/hotcoldwhat-balance.json5").read()
name = lambda s: s.replace("_", " ").capitalize()
num = lambda s: ("%g" % float(s)).replace("-", "−")
rows = re.findall(r'"minecraft:(\w+)": \[([-\d.]+), ([-\d.]+), ([-\d.]+)\]', text)
constant = re.findall(r'"minecraft:(\w+)": ([-\d.]+)[,\n]', text[text.index('"constantBiomes"'):text.index('"biomeCurve"')])
out = ["| Biome | Day °C | Night °C | Seasons ± |", "|---|--:|--:|--:|"]
out += [f"| {name(b)} | {num(d)} | {num(n)} | {num(s)} |" for b, d, n, s in sorted(rows, key=lambda r: -float(r[1]))]
out += ["", "| Cave, Nether and End biomes | Always °C |", "|---|--:|"]
out += [f"| {name(b)} | {num(t)} |" for b, t in constant]
assert len(rows) + len(constant) == 68
guide = open("GUIDE.md").read()
start, end = "<!-- biomes -->\n", "<!-- /biomes -->"
a, b = guide.index(start) + len(start), guide.index(end)
open("GUIDE.md", "w").write(guide[:a] + "\n".join(out) + "\n" + guide[b:])
