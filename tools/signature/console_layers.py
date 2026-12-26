"""Renders the Brio tuning console, or the plainer Analog equalizer, as separate layers.

CONSOLE_MODEL=<console|analogeq> blender -b --factory-startup --python tools/signature/console_layers.py -- <out dir> <draft|final> [layer ...]

Everything on the front is something the equalizer in Brio really has. DesktopConsoleMachines.kt holds the same numbers.
The camera follows machine_kit.py. One fader cap and one knob are rendered and used for all: the camera stands far
enough away for them to look the same everywhere.
"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from machine_kit import *

MODEL = os.environ.get("CONSOLE_MODEL", "console")
EYE = (0.0, 24.0, 420.0)
R = 1.65                                     # every knob
row = lambda y, w, h, names, xs: {n: (x, y, w, h) for n, x in zip(names, xs)}
if MODEL == "console":
    W, H, VIEW = 63.0, 39.0, (64.6, 40.6, 0.0)
    DISPLAYS = [(0, 10.45, 32.6, 12.0), (0, -9.65, 32.6, 2.0), (-23.6, 1.15, 13.6, 5.2), (23.6, 13.4, 13.6, 5.7), (23.6, 7.3, 13.6, 5.7),
                (23.6, 1.15, 13.6, 5.2), (-9.9, -16.5, 41.0, 4.2)]
    METERS = [(-23.6, 13.4, 13.0, 5.2, "L"), (-23.6, 7.3, 13.0, 5.2, "R")]
    FADERS = (3.2, -3.55, 4.0)               # apart, middle, travel either way
    KNOBS = {"preamp": (-26.6, -5.0), "balance": (-20.6, -5.0), "frequency": (19.0, -5.0), "gain": (23.6, -5.0), "q": (28.2, -5.0), "volume": (28.2, -16.4)}
    ROWS = [row(17.75, 4.3, 1.5, ("finish", "window", "full"), (18.6, 23.25, 27.9)),
            row(2.75, 7.6, 1.7, ("graphic", "parametric", "analyzer", "monitor"), (-12, -4, 4, 12)),
            {**row(-9.9, 4.0, 1.7, ("eq", "headroom", "pure"), (-27.9, -23.6, -19.3)), **row(-9.9, 3.0, 1.7, ("type", "filter", "add", "remove"), (18.55, 21.9, 25.25, 28.6))},
            row(-12.6, 5.7, 1.7, ("a", "b", "copy", "hold", "presets", "save", "profiles", "import", "export", "reset"), [6.1 * (i - 4.5) for i in range(10)]),
            row(-16.5, 4.4, 2.5, ("previous", "play", "next"), (13.2, 17.9, 22.6)),
            row(17.75, 5.4, 1.5, ("motion",), (13.4,))]
    MARK, TITLE, LINES = (-27.7, 17.75, 4.6), "SIGNATURE CONSOLE", (-14.0,)
else:
    W, H, VIEW = 54.0, 22.0, (55.4, 23.4, 0.0)
    DISPLAYS = [(0, -5.0, 30.6, 2.0)]
    METERS = [(-20.8, 4.4, 9.2, 5.2, "L"), (20.8, 4.4, 9.2, 5.2, "R")]
    FADERS = (3.0, 2.0, 4.6)
    KNOBS = {"preamp": (-20.8, -3.2), "balance": (20.8, -3.2)}
    ROWS = [row(-8.3, 6.4, 1.8, ("eq", "graphic", "headroom", "presets", "save", "reset"), [6.9 * (i - 2.5) for i in range(6)]),
            row(9.2, 5.4, 1.5, ("motion",), (22.7,))]
    MARK, TITLE, LINES = (-22.6, 9.2, 4.2), "GRAPHIC EQUALIZER", (-6.7,)
FX = [FADERS[0] * (i - 4.5) for i in range(10)]
INK = "ink" if FINISH in ("GRAPHITE", "BLACK") else "dark"
kit.LIB["recess"] = lambda: kit._mat("Recess", (0.006, 0.006, 0.007), Roughness=0.8)
kit.LIB["obsidian"] = lambda: kit._mat("Display glass", (0.006, 0.0065, 0.0075), Roughness=0.22, Specular_IOR_Level=0.12)  # the app writes on it: no light may stand there


def cap(f, x, y):
    """A fader's cap: a turned-metal saddle, hollow where the finger rests, with a line across to read it by."""
    g = group("Cap", f, (x, y, 1.0))
    s = group("Cap side", g, (-0.86, 0, 0.32), (pi / 2, 0, pi / 2), part=False)
    top = [(1.02 - 2.04 * i / 24, 0.86 - 0.34 * math.cos(pi * (i / 24 - 0.5)) ** 2) for i in range(25)]
    plate(s, "Saddle", [[(-1.17, 0), (1.17, 0), (1.17, 0.62), (1.10, 0.80)] + top + [(-1.10, 0.80), (-1.17, 0.62)]], 0, 1.72, "platinum" if FINISH in ("GRAPHITE", "BLACK") else "gunmetal", 0.07)
    for i in (-3, -2, 2, 3):
        rbox(g, "Grip", (1.60, 0.045, 0.05), (0, i * 0.17, 0.32 + 0.86 - 0.34 * math.cos(pi * i * 0.17 / 2.04) ** 2), "dark", 0.01)
    rbox(g, "Line", (1.725, 0.13, 0.07), (0, 0, 0.84), "champagne", 0.012)
    rbox(g, "Stem", (0.2, 0.9, 0.7), (0, 0, 0), "steel", 0.02)


def build():
    root = group("Root")
    rbox(root, "Chassis", (W - 0.6, 18, H - 0.6), (0, 9.4, 0), "satin", 0.05)
    f = group("Front", root, (0, 0, 0), (rad(90), 0, 0), part=False)
    pitch, fy, travel = FADERS
    holes = [rrect(w, h, 0.22, x, y) for x, y, w, h in DISPLAYS] + [rrect(w + 0.4, h + 0.4, 0.2, x, y) for x, y, w, h, _ in METERS]
    holes += [rrect(0.36, 2 * travel + 1.0, 0.17, x, fy) for x in FX]
    plate(f, "Faceplate", [rrect(W, H, 0.55)] + holes, 0, 1.0, "graphite", 0.10)
    plate(f, "Under plate", [rrect(W - 0.5, H - 0.5, 0.5)], -0.7, -0.02, "satin", 0.05)
    rbox(f, "Recess back", (W - 1.4, H - 1.4, 0.05), (0, 0, 0.16), "recess", 0)
    for x, y, w, h in DISPLAYS:
        rbox(f, "Read-out", (w + 0.2, h + 0.2, 0.2), (x, y, 0.5), "obsidian", 0.03)
        plate(f, "Read-out frame", [rrect(w + 0.36, h + 0.36, 0.34, x, y), rrect(w, h, 0.22, x, y)], 0.99, 1.09, "gunmetal", 0.04)
    for x, y, w, h, tag in METERS:
        vu(f, tag, w, h, (x, y, 1.0), tag)
    db = lambda g: fy + travel * g / 12
    for x in FX:
        plate(f, "Slot rim", [rrect(0.62, 2 * travel + 1.26, 0.3, x, fy), rrect(0.36, 2 * travel + 1.0, 0.17, x, fy)], 0.99, 1.045, "gunmetal", 0.02)
        for g in range(-12, 13, 3):
            l = 0.42 if g % 6 == 0 else 0.24
            for s in (-1, 1):
                rbox(f, "Mark", (l, 0.06 if g == 0 else 0.035, 0.008), (x + s * (0.98 + l / 2), db(g), 1.003), "champagne" if g == 0 else INK, 0)
    for g in (12, 6, 0, -6, -12):
        for s in (-1, 1):
            text(f, f"{g:+d}" if g else "0", (s * (FX[-1] + 1.95), db(g), 1.003), 0.42, INK)
    cap(f, FX[4], fy)
    for n, (x, y) in KNOBS.items():
        k = R / 2.55
        lathe(f, "Dial ring", [(3.15 * k, 0), (3.15 * k, 0.12), (2.85 * k, 0.12), (2.85 * k, 0)], "champagne", (x, y, 1.0))
        knob(f, "Knob_" + n, R, 1.9 * k, (x, y, 1.0), 0)
        for i in range(11):
            a = rad(225 - 27 * i)
            rbox(f, "Dial tick", (0.22, 0.045, 0.01), (x + 3.5 * k * math.cos(a), y + 3.5 * k * math.sin(a), 1.005), INK, 0, (0, 0, a))
        text(f, n.upper(), (x, y - (2.25 if n == "volume" else 2.75), 1.003), 0.46 if n == "volume" else 0.52, INK)
    for r in ROWS:
        for n, (x, y, w, h) in r.items():
            panel_key(f, n, x, y, w, h)
    for y in LINES:
        plate(f, "Base line", [rrect(W - 2.2, 0.06, 0.03, 0, y)], 1.0, 1.013, "champagne", 0.004)
    x, y, w = MARK
    wordmark(f, w, (x, y, 1.004))
    text(f, TITLE, (x + w / 2 + 0.7, y - 0.05, 1.003), 0.62, INK, "LEFT")
    for sx in (-1, 1):
        for sy in (-1, 1):
            screw(f, sx * (W / 2 - 0.62), sy * (H / 2 - 0.62), 1.0, 0.24, sx + sy)


sc = new_scene("signature-" + MODEL)
build()
studio(W, (0, 5, 0), None, 1.35)
if INK == "dark":  # the lettering has to be read against the metal, also where the softboxes do not reach
    next(n for n in sc.world.node_tree.nodes if n.type == "BACKGROUND").inputs[1].default_value = 0.45
camera_on(*VIEW, EYE, 40)
caps, knobs = (lambda o: under(o, "Cap")), (lambda o: under(o, "Knob_"))
if want("full"):
    layer(); shot("full")
around = lambda r, side, top: (min(x - w / 2 for x, y, w, h in r) - side, min(y - h / 2 for x, y, w, h in r) - side, max(x + w / 2 for x, y, w, h in r) + side, max(y + h / 2 for x, y, w, h in r) + top)
still_part = lambda o: not (caps(o) or knobs(o))
if want("body"):  # the knobs are drawn apart, but what they shade and reflect stays
    layer(still_part, ghost=[needle, index, caps]); shot("body")
if "patch" in ONLY:  # a key added later: the panel around it alone, which pack_machine.py lays into the body it has
    layer(still_part, ghost=[needle, index, caps]); shot("patch", around(ROWS[-1].values(), 0.3, 0.3))
pressed = [i for i in range(len(ROWS)) if want("pressed") or f"pressed_{i}" in ONLY]
if pressed:
    press_keys(True); layer(still_part, ghost=[needle, index, caps])
    for i in pressed:
        shot(f"pressed_{i}", around(ROWS[i].values(), 0.4, 0.6))
    press_keys(False)
if want("knob"):
    n = "gain" if MODEL == "console" else "balance"
    (x, y), k = KNOBS[n], part("Knob_" + n)
    layer(lambda o: under(o, "Knob_" + n), ghost=[index, caps])
    for i in range(KNURL):
        k.rotation_euler.z = rad(360 / max(56, int(R * 72)) * i / KNURL); shot(f"knob_{i}", (x - 2.4, y - 2.4, x + 2.4, y + 2.4))
if want("cap"):
    layer(caps, ghost=[knobs]); shot("cap", (FX[4] - 1.5, FADERS[1] - 1.8, FX[4] + 1.5, FADERS[1] + 1.8))
