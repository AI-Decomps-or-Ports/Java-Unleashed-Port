#!/usr/bin/env python3
"""Makes the "Unleashed Advance" launcher icon (app/src/advance/res/mipmap-*) from the classic one.

Our own pixel art, no game art. The classic icon (app/src/main/res) is an azure bar with a yellow "SU"
over a banded night sky with a column of light. The Advance sibling keeps the bar and the letters,
turns the sky into a sunset (the same bands, warm colors; the column becomes a sun ray) and adds a red
"ADV" tag over the bar's top edge, inside the adaptive icon's safe circle.

    python3 app/icon/make_advance_icon.py [--check] [--preview /tmp/advance-icon.png]

The art is drawn on the mdpi grid (108 x 108 dp layers) and scaled with nearest neighbour to every
density, and the legacy icon is the middle 72 dp of the two layers, as the classic icon was made
(--check confirms that this pipeline gives the classic icon's files back from its mdpi layers).
Needs Pillow.
"""
import os
import sys

from PIL import Image

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
MAIN = os.path.join(ROOT, 'src', 'main', 'res')
ADV = os.path.join(ROOT, 'src', 'advance', 'res')
DENSITIES = {'mdpi': 1.0, 'hdpi': 1.5, 'xhdpi': 2.0, 'xxhdpi': 3.0, 'xxxhdpi': 4.0}

# Night sky -> sunset, band by band (top to the horizon; below it the bands repeat, like water).
SKY = {
    (1, 3, 51): (46, 12, 78),        # top: deep plum
    (10, 12, 90): (96, 22, 104),     # purple
    (26, 16, 128): (150, 34, 106),   # magenta
    (48, 16, 136): (206, 58, 82),    # rose
    (58, 28, 160): (238, 104, 50),   # orange
    (72, 48, 176): (252, 158, 42),   # amber, the horizon
    # the column of light becomes a sun ray
    (128, 104, 232): (255, 196, 92),
    (168, 152, 248): (255, 226, 150),
    (244, 240, 255): (255, 251, 228),
    # stars become warm sparkles
    (180, 237, 255): (255, 236, 214),
    (253, 242, 76): (255, 250, 190),
}

NAVY = (2, 6, 98, 255)          # the bar's outline
RED = (222, 38, 34, 255)
RED_LIGHT = (255, 120, 104, 255)  # top highlight, like the bar's
RED_DARK = (160, 20, 30, 255)     # bottom row
WHITE = (255, 255, 255, 255)

# 3 x 5 letters on the foreground's 2 dp cells
LETTERS = {
    'A': ['.#.', '#.#', '###', '#.#', '#.#'],
    'D': ['##.', '#.#', '#.#', '#.#', '##.'],
    'V': ['#.#', '#.#', '#.#', '#.#', '.#.'],
}


def recolor(img, table):
    out = img.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if (r, g, b) in table:
                px[x, y] = table[(r, g, b)] + (a,)
    return out


def cell(px, cx, cy, color):
    """One 2 x 2 dp cell of the foreground grid."""
    for dy in (0, 1):
        for dx in (0, 1):
            px[2 * cx + dx, 2 * cy + dy] = color


def add_tag(fg, text='ADV'):
    """A red tag with white letters, centered, over the bar's top edge (cells 12..20, y 24..41 dp)."""
    out = fg.copy()
    px = out.load()
    width = len(text) * 4 - 1 + 2 * 1 + 2   # letters and gaps, padding, outline
    height = 5 + 2 * 1 + 2
    left = 27 - width // 2                  # 54 dp / 2 = cell 27 is the middle
    top = 12
    for y in range(height):
        for x in range(width):
            edge = x in (0, width - 1) or y in (0, height - 1)
            corner = x in (0, width - 1) and y in (0, height - 1)
            if corner:
                continue                    # rounded off, like a tab
            if edge:
                color = NAVY
            elif y == 1:
                color = RED_LIGHT
            elif y == height - 2:
                color = RED_DARK
            else:
                color = RED
            cell(px, left + x, top + y, color)
    x0 = left + 2
    for i, ch in enumerate(text):
        rows = LETTERS[ch]
        for ry, row in enumerate(rows):
            for rx, c in enumerate(row):
                if c == '#':
                    cell(px, x0 + i * 4 + rx, top + 2 + ry, WHITE)
    return out


def scaled(img, k):
    n = int(round(img.width * k))
    return img.resize((n, n), Image.NEAREST)


def legacy(bg, fg, k):
    """The legacy (pre-adaptive) icon: the middle 72 dp of both layers, 48 dp at this density."""
    comp = Image.alpha_composite(scaled(bg, k), scaled(fg, k))
    s = comp.width
    crop = int(round(72 * k))
    o = (s - crop) // 2
    n = int(round(48 * k))
    return comp.crop((o, o, o + crop, o + crop)).resize((n, n), Image.NEAREST)


def outputs(bg, fg):
    for name, k in DENSITIES.items():
        yield name, 'ic_launcher_background.png', scaled(bg, k)
        yield name, 'ic_launcher_foreground.png', scaled(fg, k)
        yield name, 'ic_launcher.png', legacy(bg, fg, k)


def load_main():
    d = os.path.join(MAIN, 'mipmap-mdpi')
    bg = Image.open(os.path.join(d, 'ic_launcher_background.png')).convert('RGBA')
    fg = Image.open(os.path.join(d, 'ic_launcher_foreground.png')).convert('RGBA')
    return bg, fg


def check_pipeline():
    """The classic icon's files at every density come out of its mdpi layers with this pipeline."""
    bg, fg = load_main()
    bad = 0
    for name, file, img in outputs(bg, fg):
        ref = Image.open(os.path.join(MAIN, 'mipmap-' + name, file)).convert('RGBA')
        if ref.size != img.size or ref.tobytes() != img.tobytes():
            print('differs:', name, file)
            bad += 1
    print('pipeline check:', 'ok' if bad == 0 else '%d files differ' % bad)
    return bad == 0


def preview(path, bg, fg):
    """Classic and Advance side by side: legacy icons at every density (4x), full layers, round mask."""
    from PIL import ImageDraw
    mbg, mfg = load_main()
    sheet = Image.new('RGBA', (1500, 760), (60, 60, 60, 255))
    for row, (b, f) in enumerate(((mbg, mfg), (bg, fg))):
        x = 10
        for name, k in DENSITIES.items():
            icon = legacy(b, f, k).resize((int(48 * k) * 2,) * 2, Image.NEAREST)
            sheet.alpha_composite(icon, (x, 10 + row * 380))
            x += icon.width + 10
        full = Image.alpha_composite(scaled(b, 4), scaled(f, 4)).resize((324, 324), Image.NEAREST)
        mask = Image.new('L', full.size, 0)
        ImageDraw.Draw(mask).ellipse((0, 0, full.width - 1, full.height - 1), fill=255)
        round_icon = Image.new('RGBA', full.size, (0, 0, 0, 0))
        round_icon.paste(full, (0, 0), mask)
        sheet.alpha_composite(round_icon, (x, 10 + row * 380))
    sheet.save(path)
    print('preview:', path)


def main(argv):
    if '--check' in argv:
        if not check_pipeline():
            return 1
    bg, fg = load_main()
    abg = recolor(bg, SKY)
    afg = add_tag(fg)
    for name, file, img in outputs(abg, afg):
        d = os.path.join(ADV, 'mipmap-' + name)
        os.makedirs(d, exist_ok=True)
        img.save(os.path.join(d, file), optimize=True)
    d = os.path.join(ADV, 'mipmap-anydpi-v26')
    os.makedirs(d, exist_ok=True)
    with open(os.path.join(d, 'ic_launcher.xml'), 'w') as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n'
                '<!-- Unleashed Advance: made by app/icon/make_advance_icon.py -->\n'
                '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
                '    <background android:drawable="@mipmap/ic_launcher_background" />\n'
                '    <foreground android:drawable="@mipmap/ic_launcher_foreground" />\n'
                '</adaptive-icon>\n')
    print('wrote', ADV)
    if '--preview' in argv:
        preview(argv[argv.index('--preview') + 1], abg, afg)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
