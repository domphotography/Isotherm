#!/usr/bin/env python3
"""Draws the mod icon (32x32 pixel art, enlarged) into the jar and docs/icon.png. Run from the project root."""
import math, struct, zlib

N = 32
HOT = [(255, 236, 150), (255, 190, 64), (246, 122, 28), (206, 58, 22), (128, 26, 24)]
COLD = [(240, 252, 255), (176, 226, 250), (104, 176, 236), (58, 112, 200), (34, 60, 132)]
BACK = [(30, 28, 46), (38, 35, 58)]

def mix(a, b, f): return tuple(round(x + (y - x) * f) for x, y in zip(a, b))
def ramp(colors, f):
    f = max(0, min(0.9999, f)) * (len(colors) - 1)
    return mix(colors[int(f)], colors[int(f) + 1], round((f % 1) * 3) / 3)
def noise(x, y): return ((x * 73 + y * 151 + x * y * 31) % 17) / 17 - 0.5

px = [[None] * N for _ in range(N)]
for y in range(N):
    for x in range(N):
        corner = min(x, N - 1 - x) + min(y, N - 1 - y)
        if corner >= 4 and min(x, N - 1 - x, y, N - 1 - y) >= 0:
            px[y][x] = BACK[(x + y) % 2 if y > 22 else 0]
# Isolines: wavy bands around the block, warm on the right and cold on the left.
for y in range(N):
    for x in range(N):
        if px[y][x]:
            d = math.hypot(x - 15.5, (y - 16.5) * 1.05) + 0.8 * math.sin(math.atan2(y - 16, x - 15.5) * 5)
            if abs(d - 14.4) < 0.5 or abs(d - 17.2) < 0.5:
                px[y][x] = mix(px[y][x], HOT[2] if x > 15 else COLD[2], 0.55 if d < 15 else 0.3)
# An isometric block: left side frozen, right side glowing, each half of the top belonging to its side.
cx, top, half, height = 15.5, 3, 11.5, 12
for y in range(N):
    for x in range(N):
        dx = x - cx
        if abs(dx) > half: continue
        rise = abs(dx) / 2
        upper, middle, lower = top + rise, top + half - rise, top + half - rise + height
        at, colors = y + 0.5, COLD if dx < 0 else HOT
        if upper <= at < middle:
            px[y][x] = ramp(colors, 0.12 + noise(x, y) * 0.16)
        elif middle <= at < lower:
            # The edge below the top catches the light; the rest darkens downwards.
            depth = (at - middle) / height
            px[y][x] = colors[1] if at < middle + 1 else ramp(colors, 0.5 + depth * 0.35 + noise(x, y) * 0.2)
# A thermometer in front of the edge between the two.
for y in range(11, 29):
    for x in range(12, 20):
        tube = y < 23 and 14 <= x <= 17
        bulb = math.hypot(x - 15.5, y - 24.5) < 3.2
        if tube or bulb: px[y][x] = (22, 20, 32)
for y in range(12, 24):
    for x in (15, 16): px[y][x] = (236, 232, 222) if y < 16 else (226, 40, 44) if x == 16 else (255, 112, 104)
for y in range(22, 28):
    for x in range(13, 19):
        if math.hypot(x - 15.5, y - 24.5) < 2.3: px[y][x] = (226, 40, 44)
px[23][15] = px[24][14] = (255, 150, 140)

def save(path, scale):
    raw = b"".join((b"\0" + b"".join(bytes((px[y][x] + (255,)) if px[y][x] else (0, 0, 0, 0)) * scale for x in range(N))) * scale for y in range(N))
    chunk = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    open(path, "wb").write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", N * scale, N * scale, 8, 6, 0, 0, 0))
                           + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))
save("src/main/resources/assets/isotherm/icon.png", 8)
save("docs/icon.png", 16)
