#!/usr/bin/env python3
"""Draws the promo banner: a pixel-art landscape, the goggles block, the title and the main
features. 1280x640, the size GitHub uses for social previews.

Standard library only; reuses the icon art and PNG writer from make_icon.py.

    python3 tools/make_promo.py                     # writes docs/images/promo.png
    python3 tools/make_promo.py --out /tmp/promo.png
"""

import argparse
import random
from pathlib import Path

import make_icon
import pixel_font

WIDTH, HEIGHT = 1280, 640
DEFAULT_OUT = Path(__file__).resolve().parent.parent / "docs/images/promo.png"
SEED = 263  # fixed so the banner is the same on every run

TEXEL = 4  # pixel-art unit for the terrain
BLOCK = 32  # terrain block size
GROUND_TOP = HEIGHT - 2 * BLOCK
TEXT_X = 480
ICON_SCALE = 10  # the 32x32 icon becomes a 320x320 image
# The icon has a transparent margin around the block: centre the block itself left of the text
# and stand it on the ground.
BLOCK_WIDTH = (make_icon.BLOCK[2] - make_icon.BLOCK[0] + 1) * ICON_SCALE
ICON_X = (TEXT_X - BLOCK_WIDTH) // 2 - make_icon.BLOCK[0] * ICON_SCALE
ICON_Y = GROUND_TOP - (make_icon.BLOCK[3] + 1) * ICON_SCALE

SKY_TOP = (104, 160, 255)
SKY_HORIZON = (196, 226, 255)
SKY_BAND = 16
CLOUD = (255, 255, 255)
CLOUD_SHADE = (226, 236, 248)
HILL = (112, 168, 116)
HILL_TOP = (134, 190, 128)
TITLE_LIGHT = (255, 238, 150)
TITLE_TOP = (255, 214, 72)
TITLE_BOTTOM = (240, 150, 32)
TITLE_DEPTH = (78, 46, 14)
TEXT = (255, 255, 255)
TEXT_SHADOW = (52, 52, 60)
OUTLINE = (24, 24, 28)
BUTTON = (112, 112, 116)
BUTTON_LIGHT = (168, 168, 172)
BUTTON_DARK = (60, 60, 64)


class Canvas:
    """Opaque RGB raster; rows are lists so rectangles can be filled by slice assignment."""

    def __init__(self, width, height):
        self.width = width
        self.height = height
        self.rows = [[(0, 0, 0)] * width for _ in range(height)]

    def rect(self, x, y, w, h, colour):
        left, right = max(0, x), min(self.width, x + w)
        if left >= right:
            return
        for row in self.rows[max(0, y) : min(self.height, y + h)]:
            row[left:right] = [colour] * (right - left)

    def paste(self, image, x, y):
        """Copies the non-transparent pixels of an RGBA image."""
        for dy, line in enumerate(image):
            for dx, (r, g, b, a) in enumerate(line):
                if a and 0 <= x + dx < self.width and 0 <= y + dy < self.height:
                    self.rows[y + dy][x + dx] = (r, g, b)

    def rgba(self):
        return [[(r, g, b, 255) for (r, g, b) in row] for row in self.rows]


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def draw_sky(canvas):
    bands = GROUND_TOP // SKY_BAND
    for band in range(bands):
        canvas.rect(0, band * SKY_BAND, WIDTH, SKY_BAND, mix(SKY_TOP, SKY_HORIZON, band / (bands - 1)))


def draw_clouds(canvas):
    cell = 16
    for x, y, length in [(24, 40, 9), (272, 168, 6), (1008, 24, 8)]:
        canvas.rect(x + 2 * cell, y - cell, (length - 4) * cell, cell, CLOUD)
        canvas.rect(x, y, length * cell, cell, CLOUD)
        canvas.rect(x, y + cell, length * cell, cell // 2, CLOUD_SHADE)


def draw_hills(canvas, rng):
    height = 1
    for x in range(0, WIDTH, BLOCK):
        height = max(0, min(3, height + rng.choice((-1, 0, 0, 1))))
        top = GROUND_TOP - height * BLOCK
        canvas.rect(x, top, BLOCK, GROUND_TOP - top, HILL)
        canvas.rect(x, top, BLOCK, TEXEL, HILL_TOP)


def draw_ground(canvas, rng):
    for y in range(GROUND_TOP, HEIGHT, TEXEL):
        for x in range(0, WIDTH, TEXEL):
            depth = (y - GROUND_TOP) // TEXEL
            drip = (x // TEXEL) % 7 in (2, 3) and depth == 2
            palette = make_icon.GRASS if depth < 2 or drip else make_icon.DIRT
            canvas.rect(x, y, TEXEL, TEXEL, rng.choice(palette)[:3])


def draw_text(canvas, text, x, y, scale, colour, shadow=None, depth=0):
    """Pixel-font text; {@code depth} extrudes it down-right in the shadow colour like a block."""
    pixels = list(pixel_font.ink(text))
    for step in range(depth, 0, -1):
        for column, row in pixels:
            canvas.rect(x + column * scale + step, y + row * scale + step, scale, scale, shadow)
    if shadow and not depth:
        for column, row in pixels:
            canvas.rect(x + (column + 1) * scale, y + (row + 1) * scale, scale, scale, shadow)
    for column, row in pixels:
        fill = colour(row) if callable(colour) else colour
        canvas.rect(x + column * scale, y + row * scale, scale, scale, fill)


def title_colour(row):
    if row == 0:
        return TITLE_LIGHT
    return TITLE_TOP if row < pixel_font.GLYPH_HEIGHT // 2 + 1 else TITLE_BOTTOM


def draw_button(canvas, text, x, y, scale):
    """A bevelled stone button with a label; returns its width."""
    padding = 4 * scale
    width = pixel_font.text_width(text, scale) + 2 * padding
    height = pixel_font.GLYPH_HEIGHT * scale + 2 * padding
    canvas.rect(x - 2, y - 2, width + 4, height + 4, OUTLINE)
    canvas.rect(x, y, width, height, BUTTON)
    canvas.rect(x, y, width, scale, BUTTON_LIGHT)
    canvas.rect(x, y, scale, height, BUTTON_LIGHT)
    canvas.rect(x, y + height - scale, width, scale, BUTTON_DARK)
    canvas.rect(x + width - scale, y, scale, height, BUTTON_DARK)
    draw_text(canvas, text, x + padding, y + padding, scale, TEXT, TEXT_SHADOW)
    return width


def draw_head(canvas):
    """The goggles block, standing on the ground."""
    canvas.paste(make_icon.scaled(make_icon.draw(), ICON_SCALE), ICON_X, ICON_Y)


def draw_copy(canvas):
    draw_text(canvas, "GOGGLES", TEXT_X, 64, 10, title_colour, TITLE_DEPTH, depth=8)
    draw_text(canvas, "HEAD TRACKING", TEXT_X, 156, 10, title_colour, TITLE_DEPTH, depth=8)
    draw_text(canvas, "LOOK AROUND BY TURNING YOUR HEAD", TEXT_X, 264, 4, TEXT, TEXT_SHADOW)
    draw_text(canvas, "ANY OPENTRACK UDP TRACKER: FPV GOGGLES, WEBCAM, PHONE", TEXT_X, 316, 2, TEXT, TEXT_SHADOW)
    x = TEXT_X
    for label in ["PLAYER + CAMERA MODES", "PER-AXIS LIMITS"]:
        x += draw_button(canvas, label, x, 368, 3) + 20


def draw():
    rng = random.Random(SEED)
    canvas = Canvas(WIDTH, HEIGHT)
    draw_sky(canvas)
    draw_clouds(canvas)
    draw_hills(canvas, rng)
    draw_ground(canvas, rng)
    draw_head(canvas)
    draw_copy(canvas)
    return canvas.rgba()


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT, help="PNG file to write")
    args = parser.parse_args()
    args.out.write_bytes(make_icon.png(draw()))
    print(f"wrote {args.out} ({WIDTH}x{HEIGHT})")


if __name__ == "__main__":
    main()
