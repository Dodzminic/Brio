"""Renders the Brio reel-to-reel as separate layers for the Signature machine.

blender -b --factory-startup --python tools/signature/reel_layers.py -- <out dir> <draft|final> [layer ...]

The website's reel deck, its transport laid out wider on the lines of DesktopReelGeometry so every reel skin fits it,
its keys, meters and knob moved to a panel of their own where each one does something in Brio.
"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from machine_kit import *

K = 0.05776                                  # centimetres in a DesktopReelGeometry unit
at = lambda x, y: ((x - 360) * K, (220 - y) * K)
W, H, D = 42.6, 27.0, 15
TX, CX = -11.25, 21.55                       # middles of the transport and of the panel
HUBS = (at(181, 176), at(539, 176))
RR, FULL = 161 * K, 144 * K
GUIDES = [(*at(170, 369), 10 * K), (*at(274, 393), 15 * K), (*at(446, 393), 15 * K), (*at(550, 369), 10 * K)]
STEPS = 8
VIEW = (66.7, 29.8, -0.1)
EYE = (0.0, 20.0, 120.0)


def chassis(root, x, w):
    rbox(root, "Chassis", (w - 0.6, D, H - 0.6), (x, D / 2, 0), "satin", 0.05)
    rbox(root, "Lid", (w - 0.3, D - 0.4, 0.25), (x, D / 2, H / 2 - 0.2), "graphite", 0.08)
    for s in (-1, 1):
        foot(root, x + s * (w / 2 - 4), 2.5, 1.7, 1.0, -H / 2 + 0.2)


def reel(f, side, s):
    r = group(f"Reel_{side}", f, (*HUBS[s > 0], 1.0), part=True)
    cut = [sector(3.75, 8.25, a, a + 82, n=48) for a in (0, 120, 240)]
    rear = group(f"Rear_{side}", r)
    front = group(f"Plate_{side}", r)
    for g, z in ((rear, 0), (front, 1.02)):
        plate(g, "Flange", [circle(0, 0, RR, 192), circle(0, 0, 1.0)] + cut, z, z + 0.14, "platinum" if z else "spun", 0.035)
        plate(g, "Rim", [circle(0, 0, RR, 192), circle(0, 0, RR - 0.22, 192)], z + 0.13, z + 0.17, "steel", 0.012)
    for a in (101, 221, 341):  # rivets on the arms
        for q in (4.35, 7.75):
            disc(front, "Rivet", 0.16, 0.06, "champagne", (q * math.cos(rad(a)), q * math.sin(rad(a)), 1.16), 0.02, 24)
        lathe(front, "Eyelet", [(0.30, 1.155), (0.30, 1.2), (0.18, 1.2), (0.18, 1.1)], "steel", (6.05 * math.cos(rad(a)), 6.05 * math.sin(rad(a)), 0), seg=32)
    p = group(f"Pack_{side}", r)
    prof = [(2.6, 0.22), (FULL, 0.22), (FULL, 0.92)]
    for i in range(60):
        prof.append((FULL - (FULL - 2.7) * (i + 0.5) / 60, 0.92 - (0.012 if i % 2 else 0)))
    lathe(p, "Tape pack", prof + [(2.6, 0.92)], "tape", seg=192)
    lathe(front, "Hub ring", [(3.28, 1.16), (3.28, 1.26), (3.2, 1.3), (3.08, 1.26), (3.06, 1.16)], "champagne", seg=128)
    c = group(f"Card_{side}", r)
    lathe(c, "Card", [(3.06, 1.17), (3.06, 1.21), (1.0, 1.21)], "card", seg=128)
    k = group(f"Lock_{side}", r)
    lathe(k, "Lock", [(0, 1.15), (1.38, 1.15), (1.38, 1.5), (1.26, 1.62), (0.78, 1.62), (0.7, 2.2), (0.58, 2.35), (0, 2.35)], "spun")
    for i in range(3):
        a = rad(120 * i + 30)
        rbox(k, "Lock wing", (0.62, 0.30, 0.45), (0.98 * math.cos(a), 0.98 * math.sin(a), 1.82), "steel", 0.08, (0, 0, a))


def build():
    root = group("Root")
    chassis(root, TX, W); chassis(root, CX, PANEL[0])
    for s in (-1, 1):
        rbox(root, "Cheek", (0.35, D + 1.0, H + 0.2), (TX + s * (W / 2 + 0.02), D / 2 - 0.45, 0), "platinum", 0.12)
    front = group("Front", root, (0, 0, 0), (rad(90), 0, 0), part=False)
    control_panel(front, CX, 0, 1.0, ("shuffle", "repeat", "mute", "standard"))
    f = group("Transport", front, (TX, 0, 0), part=False)
    plate(f, "Deck plate", [rrect(W, H, 0.45)], 0, 0.6, "graphite", 0.09)
    plate(f, "Seam", [rrect(W - 0.8, 0.07, 0.03, 0, -7.35), rrect(W - 0.9, 0.01, 0.004, 0, -7.35)], 0.6, 0.612, "dark", 0.003)
    plate(f, "Trim", [rrect(W - 2.0, 0.07, 0.03, 0, -12.85)], 0.6, 0.62, "champagne", 0.004)
    for x in (-20.3, 20.3):
        for y in (-12.5, 12.5):
            screw(f, x, y, 0.6, 0.3, x + y)
    wordmark(f, 3.4, (-16.6, -11.4, 0.606))
    for s, side in ((-1, "L"), (1, "R")):
        lathe(f, "Turntable", [(0, 0.6), (4.0, 0.6), (4.0, 0.88), (3.85, 0.96), (3.4, 0.96), (3.35, 0.90), (0, 0.90)], "spun", (*HUBS[s > 0], 0))
        lathe(f, "Spindle", [(0.92, 0.9), (0.92, 2.0), (0.8, 2.12), (0, 2.12)], "steel", (*HUBS[s > 0], 0), seg=48)
        reel(f, side, s)
    roller = lambda g, r: lathe(g, "Roller", [(0, 0.5), (r * 1.5, 0.5), (r * 1.5, 0.64), (r, 0.68), (r, 1.46), (r * 1.5, 1.5), (r * 1.5, 1.64), (r * 1.42, 1.70), (r * 0.6, 1.72), (0.12, 1.72), (0.1, 1.62), (0, 1.62)], "steel", seg=96)
    for i, (x, y, r) in enumerate(GUIDES):
        g = group(f"Over_roller{i}", f, (x, y, 0.45)); roller(g, r)
        lathe(f, "Guide seat", [(r * 1.95, 0.6), (r * 1.95, 0.72), (r * 1.8, 0.8), (r * 1.55, 0.8), (r * 1.55, 0.6)], "gunmetal", (x, y, 0), seg=96)
        if i in (0, 3):  # tension arms
            s = -1 if i == 0 else 1
            px, py = x + s * -2.9, y + 0.5
            lathe(f, "Arm pivot", [(0, 0.6), (0.75, 0.6), (0.75, 0.86), (0.6, 0.94), (0, 0.94)], "spun", (px, py, 0), seg=64)
            rbox(f, "Arm", (3.0, 0.42, 0.16), ((px + x) / 2, (py + y) / 2, 0.80), "platinum", 0.06, (0, 0, math.atan2(y - py, x - px)))
    h = group("Over_head", f)
    plate(h, "Head cover", [[(-3.3, -12.0), (3.3, -12.0), (3.3, -8.6), (2.6, -7.75), (-2.6, -7.75), (-3.3, -8.6)]], 0.6, 2.6, "platinum", 0.16)
    plate(h, "Head cover line", [rrect(5.6, 0.06, 0.02, 0, -11.35)], 2.6, 2.62, "champagne", 0.004)
    wordmark(h, 2.6, (0, -9.7, 2.615))
    for s in (-1, 1):
        screw(h, s * 2.55, -8.75, 2.6, 0.13, s)
    lathe(f, "Capstan", [(0, 0.6), (0.24, 0.6), (0.24, 2.3), (0, 2.35)], "steel", (3.75, -10.55, 0), seg=48)


sc = new_scene("signature-reel")
build()
studio(W, (0, 5, 0), None, 1.35)
camera_on(*VIEW, EYE, 40)
has = lambda *n: (lambda o: under(o, *n))
bodies([has("Reel_", "Over_")], (CX - 10.5, -13, CX + 10.6, -0.4))
grips(2.2, (CX - 6.4 - 3, -9.5 - 3.2, CX - 6.4 + 3, -9.5 + 2.8))
if want("over"):
    layer(has("Over_"), ghost=[has("Reel_")]); shot("over", (TX - 13, -12.8, TX + 13, -7.0))
for s, side in ((0, "L"), (1, "R")):
    hx, hy = TX + HUBS[s][0], HUBS[s][1]
    other = has("Reel_" + "RL"[s])
    big, small = (hx - 10, hy - 10, hx + 10, hy + 10), (hx - 2, hy - 2, hx + 2, hy + 2)
    low = side.lower()
    if want("pack"):
        layer(has("Pack_" + side), ghost=[other, has("Plate_", "Lock_", "Card_")]); shot(f"pack_{low}", big)
    if want("card"):
        layer(has("Card_" + side), ghost=[other, has("Lock_")]); shot(f"card_{low}", (hx - 3.6, hy - 3.6, hx + 3.6, hy + 3.6))
    for i in range(STEPS):
        part("Reel_" + side).rotation_euler.z = rad(120 / STEPS * i)
        if want("plate"):
            layer(has("Plate_" + side), ghost=[other, has("Lock_", "Card_")]); shot(f"plate_{low}{i}", big)
        if want("rear"):
            layer(has("Rear_" + side), ghost=[other, has("Plate_", "Lock_", "Card_", "Pack_")]); shot(f"rear_{low}{i}", big)
        if want("lock"):
            layer(has("Lock_" + side), ghost=[other]); shot(f"lock_{low}{i}", small)
    part("Reel_" + side).rotation_euler.z = 0
