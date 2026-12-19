#!/usr/bin/env python3
"""Builds the mod's textures.

Most of them are vanilla copper textures redone in tin, so this needs the vanilla assets to read from:

    python3 tools/make_textures.py <vanilla assets/minecraft dir> [output assets/tingolems dir]

The vanilla directory is the `assets/minecraft` folder of an unpacked client jar.
"""
import sys
from pathlib import Path
from PIL import Image

VANILLA = Path(sys.argv[1])
OUT = Path(sys.argv[2]) if len(sys.argv) > 2 else Path(__file__).resolve().parent.parent / "src/main/resources/assets/tingolems"

# ----- palette -----

# Tin, dark to light. Cooler and bluer than iron so the two are not mistaken for each other.
TIN = [(36, 44, 56), (60, 74, 90), (90, 108, 126), (124, 142, 158), (160, 177, 190), (198, 212, 221), (234, 241, 245)]
REDSTONE = [(90, 8, 4), (150, 16, 8), (214, 30, 14), (255, 86, 54), (255, 170, 140)]
LAPIS = [(18, 38, 104), (30, 62, 150), (52, 96, 196), (96, 146, 232), (170, 204, 255)]
GLOW = [(40, 150, 170), (90, 220, 235), (190, 250, 255), (255, 255, 255)]
DARK = (24, 28, 34)


def ramp(colors, t):
    """A colour from a dark-to-light list, t from 0 to 1."""
    t = min(max(t, 0.0), 1.0) * (len(colors) - 1)
    i = min(int(t), len(colors) - 2)
    f = t - i
    a, b = colors[i], colors[i + 1]
    return tuple(round(a[k] + (b[k] - a[k]) * f) for k in range(3))


def load(name):
    return Image.open(VANILLA / "textures" / name).convert("RGBA")


def save(img, name):
    path = OUT / "textures" / name
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def to_tin(img, keep=lambda r, g, b: False):
    """Recolours a copper texture as tin, keeping its shading. Pixels `keep` accepts are left as they are."""
    out = img.copy()
    px = out.load()
    lums = []
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if a and not keep(r, g, b) and max(r, g, b) - min(r, g, b) > 24:
                lums.append(0.299 * r + 0.587 * g + 0.114 * b)
    lo, hi = min(lums), max(lums)
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if not a or keep(r, g, b) or max(r, g, b) - min(r, g, b) <= 24:
                continue
            t = (0.299 * r + 0.587 * g + 0.114 * b - lo) / (hi - lo)
            # Copper textures sit mostly in their upper half; squaring spreads them over the whole ramp, so tin reads as a
            # mid grey-blue with bright highlights instead of as near-white iron.
            px[x, y] = ramp(TIN, 0.04 + 0.84 * t ** 2.0) + (a,)
    return out


def box_faces(u, v, w, h, d):
    """The texture rectangles (x0, y0, x1, y1) of a model box's faces, laid out as Minecraft lays them out."""
    return {
        "down": (u + d, v, u + d + w, v + d),
        "up": (u + d + w, v, u + d + w + w, v + d),
        "west": (u, v + d, u + d, v + d + h),
        "north": (u + d, v + d, u + d + w, v + d + h),
        "east": (u + d + w, v + d, u + d + w + d, v + d + h),
        "south": (u + d + w + d, v + d, u + d + w + d + w, v + d + h),
    }


def fill(img, rect, color):
    for y in range(rect[1], rect[3]):
        for x in range(rect[0], rect[2]):
            img.putpixel((x, y), color + (255,) if len(color) == 3 else color)


def dots(img, points, color):
    for x, y in points:
        img.putpixel((x, y), color + (255,))


# ----- chests -----

def chest(kind, wireless):
    """kind: '' for a single chest, '_left' or '_right' for the halves of a pair."""
    img = to_tin(load(f"entity/chest/copper{kind}.png"))
    # No lock: the label frame takes its place.
    fill(img, (0, 0, 6, 5), (0, 0, 0, 0))
    width = 14 if kind == "" else 15
    front_x = 14 + width + 14  # where the front face starts in the texture, for the lid and the body alike
    max_x = {"": 15, "_left": 15, "_right": 16}[kind]

    def front(x, y, color, lid=False):
        """Paints the pixel at model position (x, y) on the chest's front. The face is drawn turned half round."""
        if lid:
            img.putpixel((front_x + (max_x - 1 - x), 14 + (y - 9)), color + (255,))
        else:
            img.putpixel((front_x + (max_x - 1 - x), 33 + y), color + (255,))

    # The frame painted flat on the front, for the item icon; in the world the raised rim covers its edge.
    centre = {"": 8, "_left": 0, "_right": 16}[kind]
    # The backing is a mid slate, not black: coal, obsidian and other dark labels have to show against it as well as
    # pale ones do. It is darker under the rim's upper and left sides, where the rim shades it.
    rim, rim_light, backing, backing_shade = TIN[1], TIN[3], ramp(TIN, 0.25), TIN[1]
    accent = REDSTONE[2] if wireless else TIN[5]
    for x in range(centre - 4, centre + 4):
        if not (max_x - width <= x < max_x):
            continue
        for y in range(1, 9):
            edge_x = x in (centre - 4, centre + 3)
            edge_y = y in (1, 8)
            if edge_x and edge_y:
                front(x, y, accent)
            elif edge_y:
                front(x, y, rim_light if y == 8 else rim)
            elif edge_x:
                front(x, y, rim_light if x == centre - 4 else rim)
            else:
                front(x, y, backing_shade if y == 7 or x == centre - 3 else backing)

    # The raised rim's own patch of texture, in the unused strip under the chest's faces.
    def bar(u, v, w, h, corner_at):
        faces = box_faces(u, v, w, h, 1)
        fill(img, faces["south"], TIN[4])
        fill(img, faces["north"], TIN[2])
        fill(img, faces["down"], TIN[1])
        fill(img, faces["up"], TIN[5])
        fill(img, faces["west"], TIN[2])
        fill(img, faces["east"], TIN[3])
        s = faces["south"]
        for end in corner_at:
            # The south face is drawn turned half round: its left end in the texture is the box's high-x end.
            x = s[0] if end == "high" else s[2] - 1
            for y in range(s[1], s[3]):
                img.putpixel((x, y), accent + (255,))

    if kind == "":
        bar(0, 44, 8, 1, ("low", "high"))
        bar(0, 47, 8, 1, ("low", "high"))
        bar(0, 50, 1, 6, ())
        bar(6, 50, 1, 6, ())
    else:
        outer = "high" if kind == "_left" else "low"
        bar(0, 44, 4, 1, (outer,))
        bar(0, 47, 4, 1, (outer,))
        bar(0, 50, 1, 6, ())

    if wireless:
        # A redstone band along the lid's lower edge on every side, and a stud in the middle of the front.
        lid_row = 14  # the lid's lowest row of pixels, on all four side faces
        for x in range(0, 14 + width + 14 + width):
            r, g, b, a = img.getpixel((x, lid_row + 1))
            if a:
                t = (0.299 * r + 0.587 * g + 0.114 * b) / 255
                img.putpixel((x, lid_row + 1), ramp(REDSTONE, 0.25 + 0.6 * t) + (255,))
        if kind == "":
            for x in (7, 8):
                front(x, 11, REDSTONE[3], lid=True)
                front(x, 12, REDSTONE[4] if x == 7 else REDSTONE[3], lid=True)
        else:
            x = 0 if kind == "_left" else 15
            front(x, 11, REDSTONE[3], lid=True)
            front(x, 12, REDSTONE[4] if kind == "_right" else REDSTONE[3], lid=True)
    save(img, f"entity/chest/{'wireless_tin' if wireless else 'tin'}{kind}.png")


# ----- golem -----

def golem():
    img = to_tin(load("entity/copper_golem/copper_golem.png"))
    # The pack on its back. The face away from the body is 'south'; the entity model is drawn upside down, so the
    # top of each face in the texture is the top of the box.
    f = box_faces(0, 40, 6, 5, 2)
    for name, shade in (("south", TIN[3]), ("north", TIN[1]), ("west", TIN[2]), ("east", TIN[2]), ("down", TIN[4]), ("up", TIN[1])):
        fill(img, f[name], shade)
    x0, y0, x1, y1 = f["south"]
    for x in range(x0, x1):
        img.putpixel((x, y0), TIN[5] + (255,))          # lid edge
        img.putpixel((x, y1 - 1), TIN[1] + (255,))      # bottom edge
        img.putpixel((x, y0 + 2), TIN[1] + (255,))      # strap
    for y in range(y0, y1):
        img.putpixel((x0, y), TIN[2] + (255,))
        img.putpixel((x1 - 1, y), TIN[2] + (255,))
    dots(img, [(x0 + 2, y0 + 2), (x0 + 3, y0 + 2)], TIN[5])   # buckle
    dots(img, [(x0 + 4, y0 + 3)], REDSTONE[1])                 # lamp, dark until the golem is on
    tx0, ty0, tx1, ty1 = f["down"]
    for x in range(tx0, tx1):
        img.putpixel((x, ty0), TIN[5] + (255,))
    # Shoulder plates.
    for u in (18, 38):
        f = box_faces(u, 40, 4, 3, 5)
        for name, shade in (("down", TIN[5]), ("up", TIN[1]), ("north", TIN[4]), ("south", TIN[3]), ("west", TIN[4]), ("east", TIN[4])):
            fill(img, f[name], shade)
        for name in ("north", "south", "west", "east"):
            x0, y0, x1, y1 = f[name]
            for x in range(x0, x1):
                img.putpixel((x, y1 - 1), TIN[2] + (255,))
            img.putpixel(((x0 + x1) // 2, y0 + 1), TIN[6] + (255,))   # rivet
        x0, y0, x1, y1 = f["down"]
        for x in range(x0, x1):
            for y in range(y0, y1):
                if x in (x0, x1 - 1) or y in (y0, y1 - 1):
                    img.putpixel((x, y), TIN[4] + (255,))
    # What lights up while the golem is on: the eyes, and the lamp on the pack. Under the glow the eyes are dark, so
    # they are plainly out while the golem is off.
    eyes = load("entity/copper_golem/copper_golem_eyes.png")
    for y in range(64):
        for x in range(64):
            if eyes.getpixel((x, y))[3]:
                img.putpixel((x, y), DARK + (255,))
    save(img, "entity/tin_golem/tin_golem.png")
    glow = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    for y in range(64):
        for x in range(64):
            r, g, b, a = eyes.getpixel((x, y))
            if a:
                glow.putpixel((x, y), ramp(GLOW, 0.1 + 0.75 * (r + g + b) / 765) + (255,))
    sx0, sy0, _, _ = box_faces(0, 40, 6, 5, 2)["south"]
    glow.putpixel((sx0 + 4, sy0 + 3), GLOW[2] + (255,))
    save(glow, "entity/tin_golem/tin_golem_glow.png")


# ----- blocks -----

def plate():
    return to_tin(load("block/copper_block.png"))


def blocks():
    base = plate()
    save(base, "block/tin_plate.png")

    # Home dock: a plate with a round contact pad in the middle and a notch showing which way the golem faces.
    for on in (False, True):
        img = base.copy()
        for y in range(16):
            for x in range(16):
                edge = x in (0, 15) or y in (0, 15)
                d2 = (x - 7.5) ** 2 + (y - 7.5) ** 2
                if edge:
                    img.putpixel((x, y), TIN[1] + (255,))
                elif x in (1, 14) or y in (1, 14):
                    img.putpixel((x, y), TIN[4] + (255,))
                elif 20 <= d2 <= 30:
                    img.putpixel((x, y), (REDSTONE[3] if on else REDSTONE[0]) + (255,))
                elif d2 < 20:
                    # The pad is one flat disc pressed a little into the plate: shaded under its upper left edge and
                    # lit along its lower right.
                    img.putpixel((x, y), TIN[3 if d2 < 12 else 2 if x + y < 15 else 4] + (255,))
        for x, y in ((7, 2), (8, 2), (7, 3), (8, 3)):   # the notch, at the dock's front (north in the model)
            img.putpixel((x, y), (REDSTONE[4] if on else REDSTONE[1]) + (255,))
        for x, y in ((3, 3), (12, 3), (3, 12), (12, 12)):
            img.putpixel((x, y), TIN[6] + (255,))
        save(img, f"block/home_dock_top{'_on' if on else ''}.png")
        if on:
            # Only the lit ring and notch, for a layer of the model that ignores the dark.
            glow = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
            for y in range(16):
                for x in range(16):
                    if img.getpixel((x, y))[:3] in (REDSTONE[3], REDSTONE[4]):
                        glow.putpixel((x, y), img.getpixel((x, y)))
            save(glow, "block/home_dock_glow.png")
    side = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for x in range(16):
        side.putpixel((x, 15), (TIN[1] if x in (0, 15) else TIN[3]) + (255,))
    save(side, "block/home_dock_side.png")

    # Retrieval block.
    def casing():
        img = base.copy()
        for i in range(16):
            for x, y in ((i, 0), (i, 15), (0, i), (15, i)):
                img.putpixel((x, y), TIN[1] + (255,))
        for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
            img.putpixel((x, y), TIN[6] + (255,))
        return img

    for on in (False, True):
        img = casing()
        # A dark screen with a round lens in it, and three small drawers beneath.
        for y in range(2, 10):
            for x in range(3, 13):
                img.putpixel((x, y), (DARK if 3 < x < 12 and 2 < y < 9 else TIN[1]) + (255,))
        # Out of fuel the lens is dull, dark lapis; burning, it is bright.
        lens = [DARK, LAPIS[0], LAPIS[1]] if not on else GLOW
        glow = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for y in range(3, 9):
            for x in range(5, 11):
                d2 = (x - 7.5) ** 2 + (y - 5.5) ** 2
                if d2 <= 7.5:
                    t = 0.25 + (0.75 if on else 0.6) * (1 - d2 / 7.5)
                    img.putpixel((x, y), ramp(lens, t) + (255,))
                    glow.putpixel((x, y), ramp(lens, t) + (255,))
        img.putpixel((7, 4), (GLOW[3] if on else LAPIS[2]) + (255,))
        for k, x in enumerate((3, 7, 11)):
            for dx in range(3 if k != 1 else 2):
                xx = x + dx
                if xx > 12:
                    continue
                img.putpixel((xx, 11), TIN[1] + (255,))
                img.putpixel((xx, 12), TIN[5] + (255,))
                img.putpixel((xx, 13), TIN[1] + (255,))
        for x in range(3, 13):
            img.putpixel((x, 11), TIN[1] + (255,))
            img.putpixel((x, 13), TIN[1] + (255,))
            img.putpixel((x, 12), (TIN[1] if x in (3, 6, 9, 12) else TIN[5]) + (255,))
        dots(img, [(13, 3)], REDSTONE[3] if on else REDSTONE[0])
        save(img, f"block/retrieval_block_front{'_on' if on else ''}.png")
        if on:
            # The lens and the lamp alone, for a layer of the model that ignores the dark.
            glow.putpixel((7, 4), GLOW[3] + (255,))
            glow.putpixel((13, 3), REDSTONE[3] + (255,))
            save(glow, "block/retrieval_block_front_glow.png")

    img = casing()
    for y in range(4, 12):
        for x in (4, 7, 8, 11):
            img.putpixel((x, y), (LAPIS[1] if x in (4, 11) else LAPIS[2]) + (255,))
    for x in range(4, 12):
        img.putpixel((x, 4), LAPIS[3] + (255,))
        img.putpixel((x, 11), LAPIS[0] + (255,))
    save(img, "block/retrieval_block_side.png")

    img = casing()
    for y in range(3, 13):
        for x in range(3, 13):
            d2 = (x - 7.5) ** 2 + (y - 7.5) ** 2
            if 12 <= d2 <= 22:
                img.putpixel((x, y), LAPIS[2 if (x + y) % 2 else 1] + (255,))
            elif d2 < 5:
                img.putpixel((x, y), ramp(LAPIS, 0.3 + 0.5 * (1 - d2 / 5)) + (255,))
    save(img, "block/retrieval_block_top.png")


# ----- items -----

def cards():
    cores = {1: REDSTONE, 2: [(120, 84, 10), (190, 140, 20), (240, 196, 50), (255, 232, 110), (255, 250, 200)],
             3: [(20, 90, 80), (30, 150, 120), (70, 210, 170), (150, 245, 215), (230, 255, 245)],
             # IV is the nether star's card: star white on a dark face, where I to III are a colour on bare tin.
             4: [(70, 96, 104), (128, 170, 172), (214, 238, 232), (255, 255, 255), (255, 250, 140)]}
    for tier, core in cores.items():
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for y in range(1, 15):
            for x in range(3, 13):
                corner = (x in (3, 12)) and (y in (1, 14))
                if corner:
                    continue
                edge = x in (3, 12) or y in (1, 14)
                if edge:
                    img.putpixel((x, y), (TIN[1] if x == 12 or y == 14 else TIN[5]) + (255,))
                else:
                    img.putpixel((x, y), TIN[3 if (x + y) % 3 else 4] + (255,))
        if tier == 4:
            # III already lights every arc, so IV sets them in a dark window, as a screen rather than a print.
            for y in range(3, 11):
                for x in range(4, 12):
                    img.putpixel((x, y), (TIN[0] if y == 3 or x == 4 else DARK) + (255,))
        # A contact strip along the bottom.
        for x in range(5, 11):
            img.putpixel((x, 12), ((120, 84, 10) if x % 2 else (240, 196, 50)) + (255,))
        # The signal: a dot and one arc per tier.
        img.putpixel((7, 9), core[4] + (255,))
        img.putpixel((8, 9), core[3] + (255,))
        arcs = [[(6, 7), (7, 7), (8, 7), (9, 7)], [(5, 5), (6, 5), (7, 5), (8, 5), (9, 5), (10, 5), (5, 6), (10, 6)],
                [(5, 3), (6, 3), (7, 3), (8, 3), (9, 3), (10, 3), (4, 4), (11, 4)]]
        for k in range(3):
            for x, y in arcs[k]:
                img.putpixel((x, y), (core[2 if k < tier else 0] if k < tier else TIN[2]) + (255,))
        if tier == 4:
            # The source is the star itself: a four-point glint with the nether star's yellow heart.
            for x, y in ((7, 8), (8, 8), (6, 9), (9, 9), (7, 10), (8, 10)):
                img.putpixel((x, y), core[1] + (255,))
            img.putpixel((7, 9), core[4] + (255,))
            img.putpixel((8, 9), core[4] + (255,))
        save(img, f"item/range_card_tier_{tier}.png")


# ----- screens -----

PANEL, PANEL_LIGHT, PANEL_DARK, SLOT, SLOT_DARK = (198, 198, 198), (255, 255, 255), (85, 85, 85), (139, 139, 139), (55, 55, 55)


def panel(img, x0, y0, x1, y1):
    """A vanilla-style window: black outline with clipped corners, white bevel top-left, grey bevel bottom-right."""
    fill(img, (x0, y0, x1, y1), PANEL)
    for x in range(x0 + 2, x1 - 3):
        img.putpixel((x, y0), (0, 0, 0, 255))
    for x in range(x0 + 3, x1 - 2):
        img.putpixel((x, y1 - 1), (0, 0, 0, 255))
    for y in range(y0 + 2, y1 - 3):
        img.putpixel((x0, y), (0, 0, 0, 255))
    for y in range(y0 + 3, y1 - 2):
        img.putpixel((x1 - 1, y), (0, 0, 0, 255))
    for x, y in ((x0 + 1, y0 + 1), (x1 - 3, y0 + 1), (x1 - 2, y0 + 2), (x0 + 1, y1 - 3), (x0 + 2, y1 - 2), (x1 - 2, y1 - 2)):
        img.putpixel((x, y), (0, 0, 0, 255))
    for x, y in ((x0, y0), (x0 + 1, y0), (x0, y0 + 1), (x1 - 1, y0), (x1 - 2, y0), (x1 - 1, y0 + 1), (x1 - 1, y0 + 2),
                 (x0, y1 - 1), (x0, y1 - 2), (x0 + 1, y1 - 1), (x0 + 2, y1 - 1), (x0, y1 - 3),
                 (x1 - 1, y1 - 1), (x1 - 2, y1 - 1), (x1 - 1, y1 - 2)):
        img.putpixel((x, y), (0, 0, 0, 0))
    for x in range(x0 + 2, x1 - 3):
        img.putpixel((x, y0 + 1), PANEL_LIGHT + (255,))
        img.putpixel((x, y0 + 2), PANEL_LIGHT + (255,))
    for y in range(y0 + 2, y1 - 3):
        img.putpixel((x0 + 1, y), PANEL_LIGHT + (255,))
        img.putpixel((x0 + 2, y), PANEL_LIGHT + (255,))
    img.putpixel((x0 + 3, y0 + 3), PANEL_LIGHT + (255,))
    for x in range(x0 + 3, x1 - 2):
        img.putpixel((x, y1 - 2), PANEL_DARK + (255,))
        img.putpixel((x, y1 - 3), PANEL_DARK + (255,))
    for y in range(y0 + 3, y1 - 2):
        img.putpixel((x1 - 2, y), PANEL_DARK + (255,))
        img.putpixel((x1 - 3, y), PANEL_DARK + (255,))
    img.putpixel((x1 - 4, y1 - 4), PANEL_DARK + (255,))
    img.putpixel((x1 - 3, y0 + 2), PANEL + (255,))
    img.putpixel((x0 + 2, y1 - 3), PANEL + (255,))


def slot(img, x, y, w=18, h=18):
    """A slot's sunken frame; (x, y) is the frame's corner, one pixel up and left of the item."""
    fill(img, (x, y, x + w, y + h), SLOT)
    for i in range(w - 1):
        img.putpixel((x + i, y), SLOT_DARK + (255,))
    for i in range(h - 1):
        img.putpixel((x, y + i), SLOT_DARK + (255,))
    for i in range(1, w):
        img.putpixel((x + i, y + h - 1), PANEL_LIGHT + (255,))
    for i in range(1, h):
        img.putpixel((x + w - 1, y + i), PANEL_LIGHT + (255,))


def grid(img, x, y, columns, rows):
    for r in range(rows):
        for c in range(columns):
            slot(img, x + c * 18 - 1, y + r * 18 - 1)


def tab(img, x0, y0, x1, y1, side):
    """A tab stuck on the side of a panel; it joins the panel on `side`'s opposite edge."""
    panel(img, x0, y0, x1, y1)
    if side == "right":   # the panel is to the tab's left
        fill(img, (x0, y0 + 3, x0 + 3, y1 - 3), PANEL)
    else:
        fill(img, (x1 - 3, y0 + 3, x1, y1 - 3), PANEL)


def stepped_panel(img, width, step, x0, x1, height):
    """A window that is `width` wide down to `step` and runs from x0 to x1 below it, for a wide grid over a narrow one."""
    panel(img, x0, 0, x1, height)
    top = Image.new("RGBA", img.size, (0, 0, 0, 0))
    panel(top, 0, 0, width, step)
    img.alpha_composite(top)
    # Where the two meet, the wide part's lower edge stops at the narrow part's sides and the grey runs through.
    fill(img, (x0 + 3, step - 3, x1 - 3, step), PANEL)
    for y in (step - 3, step - 2):
        for x in (x0 + 1, x0 + 2, x1 - 3, x1 - 2):
            img.putpixel((x, y), PANEL_DARK + (255,))
    for x in (x0 + 1, x0 + 2):
        img.putpixel((x, step - 1), PANEL_LIGHT + (255,))
    for x in (x1 - 3, x1 - 2):
        img.putpixel((x, step - 1), PANEL_DARK + (255,))
    for x in (x0, x1 - 1):
        for y in range(step - 1, step + 3):
            img.putpixel((x, y), (0, 0, 0, 255))


def chest_screens():
    for rows, name in ((3, "tin_chest"), (6, "tin_chest_double")):
        img = Image.new("RGBA", (512, 256), (0, 0, 0, 0))
        inventory_y = 18 + rows * 18 + 13
        height = inventory_y + 83
        stepped_panel(img, 230, inventory_y - 7, 27, 203, height)
        grid(img, 8, 18, 12, rows)
        grid(img, 35, inventory_y, 9, 3)
        grid(img, 35, inventory_y + 58, 9, 1)
        save(img, f"gui/container/{name}.png")


def retrieval_screen():
    img = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    tab_w = 26
    tab(img, 0, 14, tab_w + 3, 112, "left")
    panel(img, tab_w, 0, tab_w + 194, 222)
    fill(img, (tab_w, 17, tab_w + 3, 109), PANEL)
    gx = tab_w + 8
    grid(img, gx, 18, 9, 6)
    grid(img, gx, 140, 9, 3)
    grid(img, gx, 198, 9, 1)
    slot(img, 5, 23)       # range card
    slot(img, 5, 63)       # fuel
    # The unlit flame between them, as the furnace screen draws it.
    img.paste(load("gui/container/furnace.png").crop((56, 36, 70, 50)), (7, 46))
    # The sort button goes at (5, 87); the screen draws it, as a vanilla button.
    # Scrollbar track.
    sx = gx + 9 * 18 + 4
    slot(img, sx - 1, 17, 14, 110)
    # Search field.
    fx = tab_w + 100
    fill(img, (fx, 4, fx + 84, 16), (0, 0, 0))
    fill(img, (fx + 1, 5, fx + 83, 15), (60, 60, 60))
    for i in range(fx, fx + 84):
        img.putpixel((i, 15), (160, 160, 160, 255))
    save(img, "gui/container/retrieval.png")


def sprites():
    def ghost(points, name, size=16):
        img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        for x, y, shade in points:
            img.putpixel((x, y), (shade, shade, shade, 255))
        save(img, name)

    # A lump of coal.
    pts = []
    for y in range(4, 13):
        for x in range(3, 13):
            if (x - 7.5) ** 2 / 26 + (y - 8) ** 2 / 18 <= 1:
                pts.append((x, y, 104 if (x * 3 + y * 5) % 7 else 118))
    ghost(pts, "gui/sprites/container/retrieval/empty_fuel.png")
    # A card.
    pts = []
    for y in range(1, 15):
        for x in range(3, 13):
            if (x in (3, 12)) and (y in (1, 14)):
                continue
            pts.append((x, y, 104 if x in (3, 12) or y in (1, 14) else 122))
    for x, y in ((7, 9), (8, 9), (6, 7), (7, 7), (8, 7), (9, 7), (5, 5), (6, 5), (7, 5), (8, 5), (9, 5), (10, 5)):
        pts.append((x, y, 104))
    ghost(pts, "gui/sprites/container/retrieval/empty_card.png")

    save(load("gui/sprites/container/furnace/lit_progress.png"), "gui/sprites/container/retrieval/flame.png")

    # Sort buttons: "A" over "Z", and a falling bar chart. White with a shadow, as the lettering on a vanilla button.
    ink, shadow = (255, 255, 255), (63, 63, 63)

    def stamp(img, points):
        for x, y in points:
            img.putpixel((x + 1, y + 1), shadow + (255,))
        for x, y in points:
            img.putpixel((x, y), ink + (255,))

    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    a = ["..#..", ".#.#.", "#...#", "#####", "#...#"]
    z = ["#####", "...#.", "..#..", ".#...", "#####"]
    stamp(img, [(ox + x, oy + y) for glyph, ox, oy in ((a, 2, 2), (z, 9, 8)) for y, line in enumerate(glyph) for x, c in enumerate(line) if c == "#"])
    save(img, "gui/sprites/container/retrieval/sort_name.png")
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    stamp(img, [(x, y) for k, h in enumerate((10, 7, 4, 2)) for y in range(13 - h, 13) for x in range(2 + k * 3, 4 + k * 3)])
    save(img, "gui/sprites/container/retrieval/sort_count.png")


for wireless in (False, True):
    for kind in ("", "_left", "_right"):
        chest(kind, wireless)
golem()
blocks()
cards()
chest_screens()
retrieval_screen()
sprites()
print("textures written to", OUT)
