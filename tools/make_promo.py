#!/usr/bin/env python3
"""Draws the promo banner: a pixel-art landscape, the goggles block with its head axes, the title
and the main features. 1280x640, the size GitHub uses for social previews.

Standard library only; reuses the icon art and PNG writer from make_icon.py.

    python3 tools/make_promo.py                     # writes docs/images/promo.png
    python3 tools/make_promo.py --out /tmp/promo.png
"""

import argparse
import math
import random
from pathlib import Path

import make_icon
import pixel_font

WIDTH, HEIGHT = 1280, 640
DEFAULT_OUT = Path(__file__).resolve().parent.parent / "docs/images/promo.png"
SEED = 263  # fixed so the banner is the same on every run

TEXEL = 4  # pixel-art unit for terrain and arrows
BLOCK = 32  # terrain block size
GROUND_TOP = HEIGHT - 2 * BLOCK
ICON_SCALE = 8  # the 32x32 icon becomes a 256x256 block
ICON_X = 112
ICON_SIZE = make_icon.GRID * ICON_SCALE
# The icon has a transparent margin around the block; stand the block itself on the ground.
BLOCK_LEFT = ICON_X + make_icon.BLOCK[0] * ICON_SCALE
BLOCK_RIGHT = ICON_X + (make_icon.BLOCK[2] + 1) * ICON_SCALE
ICON_Y = GROUND_TOP - (make_icon.BLOCK[3] + 1) * ICON_SCALE
BLOCK_TOP = ICON_Y + make_icon.BLOCK[1] * ICON_SCALE
AXIS_RADIUS = 190
ARROW_WIDTH = 3 * TEXEL
ARROW_HEAD = 8 * TEXEL
OUTLINE_WIDTH = TEXEL
LABEL_SCALE = 3
TEXT_X = 480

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
YAW = (255, 96, 88)
PITCH = (96, 230, 96)
ROLL = (88, 176, 255)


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


def snap(value):
    """Rounds down to the texel grid, so arrows stay pixel art."""
    return int(value) // TEXEL * TEXEL


def texel_square(canvas, x, y, size, colour):
    canvas.rect(snap(x - size / 2), snap(y - size / 2), size, size, colour)


def arrow_head(canvas, tip, direction, size, colour):
    """A filled triangle pointing along {@code direction}, rasterised on the texel grid."""
    dx, dy = direction
    px, py = -dy, dx
    base = (tip[0] - dx * size, tip[1] - dy * size)
    corners = [tip, (base[0] + px * size * 0.7, base[1] + py * size * 0.7),
               (base[0] - px * size * 0.7, base[1] - py * size * 0.7)]
    xs, ys = [c[0] for c in corners], [c[1] for c in corners]
    for y in range(int(min(ys)) // TEXEL * TEXEL, int(max(ys)) + TEXEL, TEXEL):
        for x in range(int(min(xs)) // TEXEL * TEXEL, int(max(xs)) + TEXEL, TEXEL):
            if inside_triangle((x + TEXEL / 2, y + TEXEL / 2), corners):
                canvas.rect(x, y, TEXEL, TEXEL, colour)


def inside_triangle(point, corners):
    def side(a, b):
        return (point[0] - b[0]) * (a[1] - b[1]) - (a[0] - b[0]) * (point[1] - b[1])

    signs = [side(corners[i], corners[(i + 1) % 3]) for i in range(3)]
    return all(s >= 0 for s in signs) or all(s <= 0 for s in signs)


def ellipse_point(centre, radii, degrees):
    angle = math.radians(degrees)
    return centre[0] + radii[0] * math.cos(angle), centre[1] + radii[1] * math.sin(angle)


def tangent(centre, radii, degrees, towards):
    """Unit direction of the arc at {@code degrees}, pointing as the angle moves {@code towards}."""
    angle = math.radians(degrees)
    sign = 1 if towards > degrees else -1
    dx, dy = -radii[0] * math.sin(angle) * sign, radii[1] * math.cos(angle) * sign
    length = math.hypot(dx, dy)
    return dx / length, dy / length


def draw_arc_arrow(canvas, centre, radii, start, end, colour):
    """A double-headed arc with a dark outline, from {@code start} to {@code end} degrees."""
    for width, head, fill in [(ARROW_WIDTH + 2 * OUTLINE_WIDTH, ARROW_HEAD + 3 * OUTLINE_WIDTH, OUTLINE),
                              (ARROW_WIDTH, ARROW_HEAD, colour)]:
        steps = int(abs(end - start) * 3)
        for i in range(steps + 1):
            x, y = ellipse_point(centre, radii, start + (end - start) * i / steps)
            texel_square(canvas, x, y, width, fill)
        for at, away in [(start, end), (end, start)]:
            direction = tangent(centre, radii, at, at - (away - at))
            x, y = ellipse_point(centre, radii, at)
            reach = ARROW_HEAD * 0.6 + (head - ARROW_HEAD) / 3  # the outline head pokes out evenly
            arrow_head(canvas, (x + direction[0] * reach, y + direction[1] * reach), direction, head, fill)


def draw_head(canvas):
    """The goggles block on the ground with arrows for the three head axes it follows."""
    centre = ((BLOCK_LEFT + BLOCK_RIGHT) / 2, (BLOCK_TOP + GROUND_TOP) / 2)
    circle = (AXIS_RADIUS, AXIS_RADIUS)
    canvas.paste(make_icon.scaled(make_icon.draw(), ICON_SCALE), ICON_X, ICON_Y)
    draw_arc_arrow(canvas, (centre[0], BLOCK_TOP + 8), (140, 40), 15, 165, YAW)
    draw_arc_arrow(canvas, centre, circle, 240, 300, ROLL)
    draw_arc_arrow(canvas, centre, circle, 158, 202, PITCH)
    roll_top = int(centre[1]) - AXIS_RADIUS
    draw_label(canvas, "ROLL", int(centre[0]) - pixel_font.text_width("ROLL", LABEL_SCALE) // 2, roll_top - 52, ROLL)
    draw_label(canvas, "YAW", BLOCK_RIGHT + 12, BLOCK_TOP + 48, YAW)
    draw_label(canvas, "PITCH", 16, int(centre[1]) - 144, PITCH)


def draw_label(canvas, text, x, y, colour):
    draw_text(canvas, text, x, y, LABEL_SCALE, colour, OUTLINE)


def draw_copy(canvas):
    draw_text(canvas, "GOGGLES", TEXT_X, 64, 10, title_colour, TITLE_DEPTH, depth=8)
    draw_text(canvas, "HEAD TRACKING", TEXT_X, 156, 10, title_colour, TITLE_DEPTH, depth=8)
    draw_text(canvas, "LOOK AROUND BY TURNING YOUR HEAD", TEXT_X, 264, 4, TEXT, TEXT_SHADOW)
    draw_text(canvas, "ANY OPENTRACK UDP TRACKER: FPV GOGGLES, WEBCAM, PHONE", TEXT_X, 316, 2, TEXT, TEXT_SHADOW)
    rows = [["FABRIC", "NEOFORGE", "MINECRAFT 26.3"], ["PLAYER + CAMERA MODES", "PER-AXIS LIMITS"]]
    for index, labels in enumerate(rows):
        x = TEXT_X
        for label in labels:
            x += draw_button(canvas, label, x, 368 + index * 64, 3) + 20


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
