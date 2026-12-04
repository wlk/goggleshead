#!/usr/bin/env python3
"""Draws the mod icon: a pixel-art grass block wearing FPV goggles.

Standard library only. The art is a 32x32 grid scaled up without smoothing.

    python3 tools/make_icon.py                       # writes the mod's icon.png
    python3 tools/make_icon.py --out /tmp/icon.png --scale 8
"""

import argparse
import random
import struct
import zlib
from pathlib import Path

GRID = 32
DEFAULT_SCALE = 4
DEFAULT_OUT = Path(__file__).resolve().parent.parent / "common/src/main/resources/assets/goggleshead/icon.png"
TEXTURE_SEED = 4242  # fixed so the icon is the same on every run

CLEAR = (0, 0, 0, 0)
OUTLINE = (24, 20, 16, 255)
GRASS = [(92, 168, 60, 255), (106, 186, 70, 255), (78, 148, 52, 255), (120, 198, 82, 255)]
DIRT = [(134, 96, 67, 255), (121, 85, 58, 255), (150, 108, 76, 255), (108, 76, 52, 255)]
STRAP = (36, 38, 44, 255)
STRAP_STITCH = (64, 68, 78, 255)
FRAME = (52, 56, 64, 255)
FRAME_LIGHT = (92, 98, 110, 255)
FRAME_DARK = (30, 32, 38, 255)
LENS_TOP = (120, 228, 255, 255)
LENS_MID = (40, 176, 222, 255)
LENS_BOTTOM = (16, 104, 150, 255)
GLINT = (240, 252, 255, 255)

# Block: a square with a 1-pixel outline.
BLOCK = (3, 3, 28, 28)  # left, top, right, bottom (inclusive)
GRASS_BOTTOM = 8  # grass rows end here, drips hang lower
DRIPS = {5: 10, 6: 11, 9: 9, 13: 10, 14: 12, 18: 9, 21: 11, 22: 10, 25: 9}  # column -> last grass row
# Goggles: strap across the whole block, a frame with two lenses and a nose cut-out.
STRAP_ROWS = (14, 18)
FRAME_BOX = (6, 11, 25, 21)
LENSES = [(8, 13, 14, 19), (17, 13, 23, 19)]
NOSE = (14, 19, 17, 21)


def blank():
    return [[CLEAR] * GRID for _ in range(GRID)]


def inside(box, x, y):
    left, top, right, bottom = box
    return left <= x <= right and top <= y <= bottom


def rounded(box, x, y):
    """Inside the box, minus its four corner pixels."""
    left, top, right, bottom = box
    corner = x in (left, right) and y in (top, bottom)
    return inside(box, x, y) and not corner


def block_colour(rng, x, y):
    grass_until = DRIPS.get(x, GRASS_BOTTOM)
    palette = GRASS if y <= grass_until else DIRT
    return rng.choice(palette)


def shade(colour, amount):
    r, g, b, a = colour
    return (max(0, min(255, r + amount)), max(0, min(255, g + amount)), max(0, min(255, b + amount)), a)


def draw_block(pixels, rng):
    left, top, right, bottom = BLOCK
    for y in range(top, bottom + 1):
        for x in range(left, right + 1):
            edge = x in (left, right) or y in (top, bottom)
            if edge:
                pixels[y][x] = OUTLINE
                continue
            colour = block_colour(rng, x, y)
            lit = x == left + 1 or y == top + 1
            dark = x == right - 1 or y == bottom - 1
            pixels[y][x] = shade(colour, 24) if lit else shade(colour, -24) if dark else colour


def draw_strap(pixels):
    left, _, right, _ = BLOCK
    first, last = STRAP_ROWS
    for y in range(first, last + 1):
        for x in range(left, right + 1):
            stitch = y in (first, last) and x % 2 == 0
            pixels[y][x] = STRAP_STITCH if stitch else STRAP


def lens_colour(lens, x, y):
    left, top, _, bottom = lens
    glint = (x, y) in {(left + 1, top + 1), (left + 2, top + 1), (left + 1, top + 2)}
    if glint:
        return GLINT
    third = (bottom - top + 1) / 3
    if y < top + third:
        return LENS_TOP
    return LENS_MID if y < top + 2 * third else LENS_BOTTOM


def frame_colour(x, y):
    left, top, right, bottom = FRAME_BOX
    if y == top or x == left:
        return FRAME_LIGHT
    if y == bottom or x == right:
        return FRAME_DARK
    return FRAME


def draw_goggles(pixels):
    for y in range(GRID):
        for x in range(GRID):
            if not rounded(FRAME_BOX, x, y) or inside(NOSE, x, y):
                continue
            lens = next((box for box in LENSES if rounded(box, x, y)), None)
            pixels[y][x] = lens_colour(lens, x, y) if lens else frame_colour(x, y)


def draw():
    rng = random.Random(TEXTURE_SEED)
    pixels = blank()
    draw_block(pixels, rng)
    draw_strap(pixels)
    draw_goggles(pixels)
    return pixels


def scaled(pixels, scale):
    return [[pixel for pixel in row for _ in range(scale)] for row in pixels for _ in range(scale)]


def png(pixels):
    height, width = len(pixels), len(pixels[0])
    raw = b"".join(b"\x00" + b"".join(struct.pack("4B", *pixel) for pixel in row) for row in pixels)

    def chunk(kind, data):
        body = kind + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    header = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)  # 8-bit RGBA
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT, help="PNG file to write")
    parser.add_argument("--scale", type=int, default=DEFAULT_SCALE, help="pixels per grid cell (default 4: 128x128)")
    args = parser.parse_args()
    if args.scale < 1:
        parser.error("--scale must be at least 1")
    args.out.write_bytes(png(scaled(draw(), args.scale)))
    print(f"wrote {args.out} ({GRID * args.scale}x{GRID * args.scale})")


if __name__ == "__main__":
    main()
