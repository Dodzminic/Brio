"""Renders the Brio turntable as separate layers for the Signature machine, seen from above.

blender -b --factory-startup --python tools/signature/turntable_layers.py -- <out dir> <draft|final> [layer ...]

The website's turntable with its record, label, tonearm and dust cover as layers of their own, and the controls on
machine_kit.py's panel. The speed and pitch controls are left out: they would suggest changing the music.
"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from machine_kit import *

W, D = 46, 36
TX, CX, CS = -14.5, 23.2, 1.3                # middles of the plinth and of the panel, and the panel's size
PX, PY = -4.6, 0.6                           # platter, against the plinth's middle
AX, AY = 17.2, 10.2                          # the arm's pivot
ARMS, SWING = 11, 50                         # pictures of the arm, from its rest to the last groove
COVERS, OPEN = 8, 80
VIEW = (76.4, 43.0, 2.2)                     # the machine itself fills 39 of these; the rest is for the open cover
EYE = (0.0, -60.0, 500.0)


def build():
    root = group("Root")
    t = group("Deck", root, (TX, 0, 0), part=False)
    for g, x, w, d in ((t, 0, W, D), (group("Side", root, (CX, 0, 0), part=False), 0, 22 * CS, 27 * CS)):
        plate(g, "Plinth", [rrect(w, d, 1.0, n=16)], -4.2, 0, "graphite", 0.16)
        plate(g, "Waist", [rrect(w - 0.7, d - 0.7, 0.8, n=16)], -4.55, -4.15, "champagne", 0.02)
        plate(g, "Sub-plinth", [rrect(w, d, 1.0, n=16)], -5.7, -4.5, "platinum", 0.12)
    control_panel(root, CX, 0, CS, ("shuffle", "repeat", "mute", "standard", "cover", "cue"))
    for x in (-21.6, 21.6):
        for y in (-16.6, 16.6):
            screw(t, x, y, 0, 0.3, x + y)
    plate(t, "Trim", [rrect(W - 5, 0.07, 0.03, 0, -16.6)], 0, 0.015, "champagne", 0.004)
    wordmark(t, 4.4, (17.0, -14.4, 0.01))
    lathe(t, "Platter well", [(16.4, 0), (16.4, 0.05), (16.0, 0.05), (15.9, -0.3)], "dark", (PX, PY, 0), seg=192)
    p = group("Platter", t, (PX, PY, 0))
    lathe(p, "Platter plate", [(0, 0.15), (15.5, 0.15), (15.6, 0.25), (15.6, 1.35), (15.4, 1.55), (15.05, 1.6), (0, 1.6)], "spun", seg=256)
    mat = [(0, 1.6), (14.9, 1.6), (14.9, 1.78)]
    for i in range(34):
        r = 14.6 - i * 0.4
        mat += [(r, 1.78), (r - 0.04, 1.72), (r - 0.14, 1.72), (r - 0.18, 1.78)]
    lathe(p, "Mat", mat + [(0, 1.78)], "rubber", seg=192)
    lathe(p, "Spindle", [(0.34, 1.7), (0.34, 2.5), (0.25, 2.8), (0, 2.85)], "steel", seg=64)
    rec = group("Disc", p)
    prof, r, gaps = [(0.40, 1.80), (15.0, 1.80), (15.05, 1.90), (15.0, 2.0), (14.75, 1.985)], 14.6, {12.3, 10.1, 8.4}
    while r > 6.2:
        prof += [(r, 2.0), (r - 0.05, 1.984)]
        r -= 0.1
        if any(abs(r - g) < 0.05 for g in gaps):
            prof += [(r, 1.99), (r - 0.28, 1.99)]; r -= 0.3
    lathe(rec, "Record", prof + [(5.9, 1.99), (5.15, 1.99), (5.1, 2.0), (0.40, 2.0), (0.40, 1.80)], "vinyl", seg=256)
    l = group("Paper", p)
    lathe(l, "Label", [(5.12, 2.0), (5.05, 2.015), (0.42, 2.015)], "card", seg=128)
    # tonearm
    lathe(t, "Arm base", [(0, 0), (3.1, 0), (3.1, 0.35), (2.9, 0.5), (1.9, 0.5), (1.9, 2.0), (1.7, 2.2), (0, 2.2)], "spun", (AX, AY, 0))
    lathe(t, "Arm base ring", [(3.35, 0), (3.35, 0.12), (3.1, 0.12)], "champagne", (AX, AY, 0))
    a = group("Tonearm", t, (AX, AY, 3.15))
    rbox(a, "Yoke", (3.1, 1.0, 1.5), (0, 0, -0.35), "platinum", 0.2)
    for s in (-1, 1):
        lathe(a, "Bearing", [(0, 0), (0.36, 0), (0.36, 0.2), (0, 0.25)], "champagne", (s * 1.55, 0, 0), (0, s * pi / 2, 0), seg=32)
    fr = (pi / 2, 0, 0)
    lathe(a, "Tube", [(0.34, -2.6), (0.34, 2), (0.25, 20.6), (0, 20.6)], "platinum", rot=fr, seg=64)
    lathe(a, "Collar", [(0.44, 0.9), (0.44, 1.6), (0.35, 1.7)], "champagne", rot=fr, seg=48)
    lathe(a, "Collar", [(0.40, 19.7), (0.40, 20.5), (0.28, 20.6)], "spun", rot=fr, seg=48)
    lathe(a, "Counterweight", [(0, -5.4), (1.35, -5.4), (1.45, -5.3), (1.45, -3.0), (1.35, -2.9), (0.3, -2.9)], "satin", rot=fr)
    lathe(a, "Weight dial", [(1.3, -2.9), (1.3, -2.45), (0.3, -2.45)], "spun", rot=fr)
    h = group("Headshell", a, (0, -20.6, -0.05), (0, 0, rad(-22)), part=False)
    plate(h, "Shell", [[(-0.75, 0.2), (-0.75, -2.6), (-0.4, -3.1), (0.4, -3.1), (0.75, -2.6), (0.75, 0.2), (0.35, 0.7), (-0.35, 0.7)], circle(0, -0.9, 0.17, 24), circle(0, -1.7, 0.17, 24)], -0.12, 0.1, "platinum", 0.04)
    rbox(h, "Cartridge", (1.15, 1.9, 0.85), (0, -1.85, -0.55), "champagne", 0.1)
    rbox(h, "Stylus", (0.12, 0.5, 0.12), (0, -2.85, -1.0), "steel", 0.02, (rad(24), 0, 0))
    pipe(h, "Finger lift", [(0.7, -2.0, 0), (1.3, -2.1, 0.05), (1.75, -2.4, 0.3)], 0.07, "steel")
    rbox(t, "Arm rest", (0.5, 0.5, 2.7), (AX, AY - 9.0, 1.35), "platinum", 0.08)
    plate(t, "Rest clip", [sector(0.42, 0.62, 170, 370, AX, AY - 9.0)], 2.6, 3.1, "satin", 0.03)
    # dust cover
    hx, hy, hh = W - 1.0, D - 1.4, 5.4
    c = group("DustCover", t, (0, D / 2 - 0.7, 0.25))
    plate(c, "Cover top", [rrect(hx, hy, 0.9, 0, -hy / 2, n=12)], hh - 0.32, hh, "door glass", 0.08)
    plate(c, "Cover wall", [rrect(hx, hy, 0.9, 0, -hy / 2, n=12), rrect(hx - 0.7, hy - 0.7, 0.6, 0, -hy / 2, n=12)], 0, hh - 0.34, "door glass", 0.06)
    for x in (-14, 14):
        rbox(t, "Hinge", (2.4, 1.0, 1.6), (x, D / 2 - 0.5, 0.1), "platinum", 0.15)


kit.LIB["vinyl"] = lambda: kit._mat("Vinyl", (0.007, 0.007, 0.008), "spun", 0.16, Roughness=0.17, Anisotropic=0.9, Specular_IOR_Level=0.45)
sc = new_scene("signature-turntable")
build()
studio(60, (0, 0, 0), None, 1.3, "top")
camera_on(*VIEW, EYE, 40, flat=True)
has = lambda *n: (lambda o: under(o, *n))
gone = [has("Disc", "Paper", "Tonearm", "DustCover")]
bodies(gone, (CX - 14, -17, CX + 14, -0.6))
grips(2.2, (CX - 6.4 * CS - 3.6, -9.5 * CS - 3.8, CX - 6.4 * CS + 3.6, -9.5 * CS + 3.8), gone)
x, y = TX + PX, PY
if want("record"):
    layer(has("Disc"), ghost=[has("Paper", "Tonearm", "DustCover")]); shot("record", (x - 16, y - 16, x + 16, y + 16))
if want("label"):
    layer(has("Paper"), ghost=[has("Tonearm", "DustCover")]); shot("label", (x - 6, y - 6, x + 6, y + 6))
if want("arm"):
    layer(has("Tonearm"), ghost=[has("DustCover")])
    for i in range(ARMS):
        part("Tonearm").rotation_euler.z = -rad(SWING * i / (ARMS - 1))
        shot(f"arm_{i}", (TX + AX - 22, AY - 26, TX + AX + 6, AY + 8))
    part("Tonearm").rotation_euler.z = 0
if want("cover"):  # on its way up its corners reach past the machine: 2 cm more on both sides
    camera_on(VIEW[0] + 4, *VIEW[1:], EYE, 40, flat=True)
    layer(has("DustCover"))
    for i in range(COVERS):
        part("DustCover").rotation_euler.x = -rad(OPEN * i / (COVERS - 1)); shot(f"cover_{i}")
