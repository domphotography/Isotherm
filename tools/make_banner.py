#!/usr/bin/env python3
"""Draws docs/banner.png (pixel art, 400x100 enlarged to 1600x400). Run from the project root, after make_icon.py."""
import math, struct, zlib

W, H, SCALE = 400, 100, 4
FONT = {
    "A": "01110 10001 10001 11111 10001 10001 10001", "B": "11110 10001 10001 11110 10001 10001 11110", "C": "01111 10000 10000 10000 10000 10000 01111",
    "E": "11111 10000 10000 11110 10000 10000 11111", "H": "10001 10001 10001 11111 10001 10001 10001", "I": "11111 00100 00100 00100 00100 00100 11111",
    "K": "10001 10010 10100 11000 10100 10010 10001", "L": "10000 10000 10000 10000 10000 10000 11111", "M": "10001 11011 10101 10101 10001 10001 10001",
    "O": "01110 10001 10001 10001 10001 10001 01110", "P": "11110 10001 10001 11110 10000 10000 10000", "R": "11110 10001 10001 11110 10100 10010 10001",
    "S": "01111 10000 10000 01110 00001 00001 11110", "T": "11111 00100 00100 00100 00100 00100 00100", "U": "10001 10001 10001 10001 10001 10001 01110",
    "V": "10001 10001 10001 10001 10001 01010 00100", "Y": "10001 10001 01010 00100 00100 00100 00100", " ": "00000 " * 6 + "00000"}
RAMP = [(40, 84, 176), (86, 156, 232), (176, 224, 250), (250, 244, 214), (255, 200, 84), (246, 124, 32), (204, 52, 26)]

def mix(a, b, f): return tuple(round(p + (q - p) * f) for p, q in zip(a, b))
def ramp(f):
    f = max(0, min(0.9999, f)) * (len(RAMP) - 1)
    return mix(RAMP[int(f)], RAMP[int(f) + 1], f % 1)
def noise(x, y): return ((x * 73 + y * 151 + x * y * 31) % 17) / 17 - 0.5

# Night sky with isotherms: bands of equal temperature, cold on the left and hot on the right.
px = []
for y in range(H):
    row = []
    for x in range(W):
        base = mix((20, 22, 42), (44, 24, 36), x / W)
        band = x / 13 + 2.2 * math.sin(y / 17 + x / 60) + 0.9 * math.sin(y / 8 - x / 45)
        row.append(mix(base, ramp(x / W), 0.42 if band % 2 < 0.16 else 0.07 * (1 + math.floor(band) % 2)))
    px.append(row)

# Ground in blocks of 8 pixels: snow, then grass, then rock that glows more and more, then lava.
for bx in range(W // 8):
    f = bx * 8 / W
    top = 84 + round(3 * math.sin(bx * 0.7) + 2 * math.sin(bx * 0.23)) // 4 * 4
    for y in range(top, H):
        for x in range(bx * 8, bx * 8 + 8):
            edge = 0.86 if x % 8 == 7 or (y - top) % 8 == 7 else 1
            if f < 0.3: c = (232, 242, 252) if y < top + 4 else (92, 78, 78)
            elif f < 0.6: c = (92, 142, 66) if y < top + 3 else (112, 82, 58)
            else: c = mix((74, 68, 76), ramp(0.75 + f * 0.25), max(0, (f - 0.62) * 2.4) * (0.75 + noise(x, y) * 0.5))
            n = 1 + noise(x, y) * 0.12
            px[y][x] = tuple(min(255, round(v * edge * n)) for v in c)

def text(s, x, y, size, color):
    """color(px, py) gives the colour of a pixel; every letter gets a dark outline first."""
    dots = [(x + (i * 6 + cx) * size + a, y + cy * size + b) for i, ch in enumerate(s) for cy, line in enumerate(FONT[ch].split())
            for cx, bit in enumerate(line) if bit == "1" for a in range(size) for b in range(size)]
    pad = 2 if size > 2 else 1
    for dx, dy in dots:
        for a in range(-pad, pad + 1):
            for b in range(-pad, pad + 1): px[dy + b][dx + a] = (14, 13, 24)
    for dx, dy in dots: px[dy][dx] = color(dx, dy)

title, size = "ISOTHERM", 5
left = 118
text(title, left, 18, size, lambda x, y: mix(ramp((x - left) / (len(title) * 6 * size)), (255, 255, 255), 0.25 if (y - 18) < 12 else 0))
text("EVERY BLOCK HAS A TEMPERATURE", left + 1, 63, 1, lambda x, y: (240, 236, 226))

# The icon's pixels, read back from the 8x enlarged file.
data = open("src/main/resources/assets/isotherm/icon.png", "rb").read()
at, idat = 8, b""
while at < len(data):
    n, kind = struct.unpack(">I4s", data[at:at + 8])
    if kind == b"IDAT": idat += data[at + 8:at + 8 + n]
    at += 12 + n
raw, stride = zlib.decompress(idat), 256 * 4 + 1
for y in range(32):
    for x in range(32):
        p = raw[y * 8 * stride + 1 + x * 32:][:4]
        if p[3]:
            for a in range(2):
                for b in range(2): px[12 + y * 2 + b][34 + x * 2 + a] = tuple(p[:3])

out = b"".join((b"\0" + b"".join(bytes(p) * SCALE for p in row)) * SCALE for row in px)
chunk = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
open("docs/banner.png", "wb").write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", W * SCALE, H * SCALE, 8, 2, 0, 0, 0))
                                    + chunk(b"IDAT", zlib.compress(out, 9)) + chunk(b"IEND", b""))
