"""Renders the Brio boombox as separate layers for the Signature machine.

blender -b --factory-startup --python tools/signature/boombox_layers.py -- <out dir> <draft|final> [layer ...]

The website's boombox with its front laid out around the controls Brio really has. The drivers are rendered over their
travel, the rubber surround rolling out with the cone, so the app can put each one where the bass has it.
"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from machine_kit import *

W, H, D = 56, 27, 13
SX, SY, SR = 18.4, -3.4, 7.4                 # drivers
WW, WH, WY, TAPE = 15.5, 10.5, -2.2, 1.17    # cassette bay, and the cassette against its real size
MX, MY, MW, MH = (-21.2, -12.9), 9.4, 7.0, 4.4
READ = (2.0, 9.4, 20.6, 4.6)
KNOB = (20.6, 9.2, 2.15)
KEYS = {
    **{n: (3.25 * (i - 2.5), 4.75, 2.95, 1.6) for i, n in enumerate(("favorite", "lyrics", "queue", "output", "more", "standard"))},
    **{n: (6.5 * (i - 1), -8.75, 6.2, 1.75) for i, n in enumerate(("previous", "play", "next"))},
    **{n: (4.875 * (i - 1.5), -11.1, 4.575, 1.6) for i, n in enumerate(("eject", "shuffle", "repeat", "mute"))},
}
CONES, REST, THROW = 7, -0.6, 1.7            # pictures of a driver from rest to all the way out, where it rests and how far that is
COVERS, OPEN = 8, 34
VIEW = (59.0, 34.4, 2.0)
EYE = (0.0, 16.0, 120.0)


def driver(f, side, x, step):
    """A cone [step] of the way out: its surround is a half roll of rubber held at the rim, flatter the further it is pulled."""
    d = REST + THROW * step / (CONES - 1)
    g = group(f"Cone_{side}_{step}", f, (x, SY, 0))
    roll = 0.62 * math.sqrt(1 - (d / 1.35) ** 2)
    lathe(g, "Surround", [(SR, 0.3)] + [(SR - 1.5 * i / 16, 0.3 + d * i / 16 + roll * math.sin(pi * i / 16)) for i in range(1, 17)], "rubber", seg=160)
    cone = [(SR - 1.5, 0.3 + d)]
    for i in range(1, 25):
        cone.append((SR - 1.5 - (SR - 3.9) * i / 24, d + 0.3 - 2.5 * (i / 24) ** 0.8 + (0.05 if i % 4 == 0 else 0)))
    lathe(g, "Cone", cone, "cone", seg=160)
    lathe(g, "Dust cap", [(2.45, d - 2.25), (2.3, d - 1.75), (1.7, d - 1.3), (0.9, d - 1.08), (0, d - 1.0)], "spun", seg=96)


def grilles(f, side, x):
    c = group("Classic_" + side, f, (x, SY, 0))
    R, Z, pitch = SR + 0.55, 1.75, 0.46
    n = int(R / pitch)
    for i in range(-n, n + 1):
        q = i * pitch
        chord = 2 * math.sqrt(max(0.01, (R - 0.1) ** 2 - q * q))
        rbox(c, "Wire", (chord, 0.13, 0.10), (0, q, Z), "satin", 0.03)
        rbox(c, "Wire", (0.13, chord, 0.10), (q, 0, Z + 0.07), "satin", 0.03)
    s = group("Metal_" + side, f, (x, SY, 0))
    for i in range(12):
        r = 1.35 + 0.53 * i
        lathe(s, "Ring", [(r - 0.10, Z - 0.09), (r - 0.10, Z + 0.05), (r - 0.05, Z + 0.10), (r + 0.05, Z + 0.10), (r + 0.10, Z + 0.05), (r + 0.10, Z - 0.09)], "spun", seg=160)
    for i in range(6):
        a = rad(60 * i + 30)
        rbox(s, "Spoke", (R - 1.1, 0.24, 0.14), ((R + 1.0) / 2 * math.cos(a), (R + 1.0) / 2 * math.sin(a), Z - 0.10), "platinum", 0.05, (0, 0, a))
    lathe(s, "Badge", [(1.12, Z - 0.1), (1.12, Z + 0.10), (1.02, Z + 0.18), (0, Z + 0.18)], "gunmetal", seg=96)
    lathe(s, "Badge line", [(1.18, Z), (1.18, Z + 0.15), (1.08, Z + 0.17)], "champagne", seg=96)
    for g in (c, s):
        lathe(g, "Frame", [(R + 0.12, 1.1), (R + 0.12, Z + 0.10), (R + 0.02, Z + 0.20), (R - 0.18, Z + 0.20), (R - 0.24, Z + 0.10), (R - 0.24, 1.2)], "platinum" if g == s else "satin", seg=160)


def build():
    root = group("Root")
    f = group("Front", root, (0, 0, 0), (rad(90), 0, 0), part=False)
    rx, ry, rw, rh = READ
    round_ = [circle(s * SX, SY, SR + 0.3, 128) for s in (-1, 1)]
    square = [rrect(WW, WH, 0.45, 0, WY)] + [rrect(MW + 0.4, MH + 0.4, 0.2, x, MY) for x in MX] + [rrect(rw, rh, 0.2, rx, ry)]
    plate(f, "Body", [rrect(W, H, 3.2, n=20)], -D, -2.9, "graphite", 0.7)
    plate(f, "Body front", [rrect(W, H, 3.2, n=20)] + round_ + square, -2.88, 0, "graphite", 0.05)
    plate(f, "Band", [rrect(W + 0.24, H + 0.24, 3.3, n=20), rrect(W - 0.2, H - 0.2, 3.1, n=20)], -0.45, 0.1, "platinum", 0.1)
    plate(f, "Baffle", [rrect(W - 1.3, H - 1.3, 2.7, n=20)] + round_ + square, 0, 0.5, "graphite", 0.12)
    rbox(f, "Backs", (46, 6, 0.2), (0, MY, -0.75), "satin", 0)
    for s, side in ((-1, "L"), (1, "R")):
        x = s * SX
        lathe(f, "Speaker trim", [(SR + 0.9, 0.5), (SR + 0.9, 0.95), (SR + 0.6, 1.15), (SR + 0.1, 1.15), (SR, 0.95), (SR, 0.2)], "spun", (x, SY, 0), seg=160)
        lathe(f, "Speaker line", [(SR + 0.98, 0.5), (SR + 0.98, 0.72), (SR + 0.88, 0.72)], "champagne", (x, SY, 0), seg=160)
        for i in range(6):
            a = rad(60 * i)
            screw(f, x + (SR + 0.48) * math.cos(a), SY + (SR + 0.48) * math.sin(a), 1.12, 0.17, a)
        lathe(f, "Speaker back", [(SR + 0.2, -2.6), (0, -2.6)], "dark", (x, SY, 0), seg=64)
        for i in range(CONES):
            driver(f, side, x, i)
        grilles(f, side, x)
        k = 0.62
        lathe(f, "Tweeter", [(1.75 * k, 0.5), (1.75 * k, 0.70), (1.5 * k, 0.8), (1.25 * k, 0.7), (0.95 * k, 0.45), (0.85 * k, 0.5), (0.5 * k, 0.75), (0, 0.82)], "spun", (s * 11.35, -11.35, 0))
        rbox(root, "Foot", (8, 9, 0.9), (s * 17, D / 2, -H / 2 - 0.3), "rubber", 0.2)
        screw(f, s * 25.6, 10.9 if s > 0 else 11.4, 0.5, 0.24, s)
    # cassette bay
    rbox(f, "Bay back", (WW + 0.5, WH + 0.5, 0.2), (0, WY, -2.7), "satin", 0)
    for s in (-1, 1):
        rbox(f, "Bay side", (0.3, WH + 0.6, 2.6), (s * (WW / 2 + 0.16), WY, -1.4), "satin", 0)
        rbox(f, "Bay side", (WW + 0.6, 0.3, 2.6), (0, WY + s * (WH / 2 + 0.16), -1.4), "satin", 0)
        lathe(f, "Spindle", [(0, -2.4), (0.33, -2.4), (0.33, -0.9), (0.18, -0.5), (0, -0.5)], "steel", (s * 2.125 * TAPE, WY + 0.2 + 0.35 * TAPE, 0), seg=32)
    rbox(f, "Bay light", (WW - 1.6, 0.16, 0.3), (0, WY + WH / 2 - 0.1, -0.5), "lamp", 0.02)
    rbox(f, "Head", (2.0, 0.9, 1.3), (0, WY - 3.7, -1.6), "steel", 0.1)
    cassette(f, "", (0, WY + 0.2, -1.2), full=False).scale = (TAPE,) * 3
    lamp(f, (0, WY + WH / 2 - 0.2, -0.2), (rad(-38), 0, 0), WW - 2, 0.6, 3200)
    d = group("Door", f, (0, WY - WH / 2 + 0.1, 0.1))
    plate(d, "Door frame", [rrect(WW - 0.12, WH - 0.12, 0.4, 0, WH / 2 - 0.1), rrect(WW - 0.9, WH - 1.6, 0.25, 0, WH / 2 + 0.3)], 0, 0.50, "platinum", 0.07)
    plate(d, "Door glass", [rrect(WW - 0.8, WH - 1.5, 0.25, 0, WH / 2 + 0.3)], 0.12, 0.30, "door glass", 0.03)
    wordmark(d, 2.1, (0, 0.47, 0.51))
    vu(f, "L", MW, MH, (MX[0], MY, 0.5), "L")
    vu(f, "R", MW, MH, (MX[1], MY, 0.5), "R")
    rbox(f, "Read-out", (rw + 0.2, rh + 0.2, 0.2), (rx, ry, 0.0), "obsidian", 0.03)
    for n, (x, y, w, h) in KEYS.items():
        panel_key(f, n, x, y, w, h, 0.5)
    dial(f, *KNOB, 0.5)
    for o in kit.sc.objects:  # the key light stands right on it
        if o.name.startswith("Cap") and under(o, "Knob"):
            o.data.materials[0] = M("gunmetal")
    # handle, carried upright, and the aerial folded along the back
    h = group("Handle", f, (0, H / 2 - 4.2, -6.5), part=False)
    hw, hh = W / 2 + 0.75, 8.4
    pts = [(-hw, 0, 0), (-hw, hh - 2.6, 0)] + [(-hw + 2.6 - 2.6 * math.cos(rad(9 * i)), hh - 2.6 + 2.6 * math.sin(rad(9 * i)), 0) for i in range(1, 11)]
    pipe(h, "Bail", pts + [(-x, y, z) for x, y, z in pts[::-1]], 0.55, "platinum", 6)
    lathe(h, "Grip", [(0.6, -11), (0.86, -10.8), (0.86, 10.8), (0.6, 11)], "rubber", (0, hh, 0), (0, pi / 2, 0), 48)
    for s in (-1, 1):
        lathe(h, "Hinge", [(0, 0), (1.3, 0), (1.3, 0.7), (1.15, 0.85), (0, 0.85)], "spun", (s * (W / 2 - 0.1), 0, 0), (0, s * pi / 2, 0), 64)
    ant = group("Antenna", f, (21, H / 2 + 0.35, -11.0), (0, 0, rad(90)), part=False)
    for r, a, b in ((0.26, 0, 8), (0.19, 8, 15), (0.13, 15, 21)):
        lathe(ant, "Mast", [(0, a), (r, a), (r, b), (0, b)], "steel", rot=(-pi / 2, 0, 0), seg=24)


sc = new_scene("signature-boombox")
build()
studio(W, (0, 3, 0), None, 1.3)
camera_on(*VIEW, EYE, 45)
has = lambda *n: (lambda o: under(o, *n))
gone = [has("Cassette", "Door", "Cone_", "Classic_", "Metal_")]
if want("look"):  # everything in its place, to look at
    for name, ghost in (("look_open", ("Classic_", "Metal_")), ("look_metal", ("Classic_",))):
        layer(ghost=[has(*ghost, *(f"Cone_{s}_{i}" for s in "LR" for i in range(1, CONES)))]); shot(name)
bodies(gone, (-10, -12.6, 10, 5.9))
grips(KNOB[2], (KNOB[0] - 3, KNOB[1] - 3, KNOB[0] + 3, KNOB[1] + 3), gone)
box = lambda s, r: (s * SX - r, SY - r, s * SX + r, SY + r)
for s, side in ((-1, "L"), (1, "R")):
    if want("cones"):
        for i in range(CONES):
            others = [f"Cone_{q}_{j}" for q in "LR" for j in range(CONES) if (q, j) != (side, i)]
            layer(has(f"Cone_{side}_{i}"), hold=[lambda o: o.name.startswith("Speaker trim")], ghost=[has("Classic_", "Metal_", *others)])
            shot(f"cone_{side.lower()}{i}", box(s, SR + 0.4))
    if want("grilles"):
        for g in ("Classic", "Metal"):
            layer(has(f"{g}_{side}"), ghost=[has("Metal_" if g == "Classic" else "Classic_")])
            shot(f"{g.lower()}_{side.lower()}", box(s, SR + 1.2))
if want("door"):
    layer(has("Door"), ghost=[has("Cassette")])
    for i in range(COVERS):
        part("Door").rotation_euler.x = rad(OPEN * i / (COVERS - 1)); shot(f"door_{i}", (-WW / 2 - 1.8, WY - WH / 2 - 1, WW / 2 + 1.8, WY + WH / 2 + 1.4))
