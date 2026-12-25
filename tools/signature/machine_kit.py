"""What the Signature machines share: their camera, their layers, their finishes and the control panel beside the works.

A machine is seen straight on through a shifted lens, as in cassette_layers.py, so its front plane is undistorted
and a depth is only a scale about the camera's axis. DesktopSignatureMachines.kt holds the same numbers.
"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.dont_write_bytecode = True
import kit
from kit import *

FINISH = os.environ.get("SIGNATURE_FINISH", "GRAPHITE")
METALS = {  # the body's own metal; graphite is what the original models have
    "PLATINUM": ((0.56, 0.565, 0.575), 0.30), "CHAMPAGNE": ((0.72, 0.53, 0.35), 0.29), "BLACK": ((0.022, 0.023, 0.026), 0.34),
}
if FINISH in METALS:
    _c, _r = METALS[FINISH]
    kit.LIB["graphite"] = lambda: kit._mat("Graphite", _c, "brushed", 0.16, Metallic=1.0, Roughness=_r, Anisotropic=0.55)
kit.LIB["door glass"] = lambda: kit._mat("Door glass", (0.97, 0.97, 0.98), see_through=(0.95, 0.95, 0.96), Transmission_Weight=1.0, Roughness=0.0, IOR=1.49)
kit.LIB["meter glass"] = lambda: kit._mat("Meter glass faint", (0.99, 0.99, 0.99), see_through=(0.98, 0.98, 0.98), Transmission_Weight=1.0, Roughness=0.0, IOR=1.12)
kit.LIB["card"] = lambda: kit._mat("Label card", (0.80, 0.80, 0.80), Roughness=0.55)

KEY_D, KEY_IN = 0.75, 0.36                   # how far a key stands out, and how far it goes in
KNURL = 4                                    # pictures over one tooth of a knob's grip

args = sys.argv[sys.argv.index("--") + 1:]
OUT, MODE, ONLY = args[0], args[1], args[2:]
os.makedirs(OUT, exist_ok=True)
view = {}


def camera_on(w, h, y, eye, scale, flat=False):
    """[flat] machines lie on their back and are seen from above; the others stand up."""
    cam = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
    kit.sc.collection.objects.link(cam); kit.sc.camera = cam
    cam.location, cam.rotation_euler = (eye, (0, 0, 0)) if flat else ((eye[0], -eye[2], eye[1]), (rad(90), 0, 0))
    c = cam.data
    c.sensor_width, c.sensor_fit, c.clip_end = 36, "HORIZONTAL", 9000
    c.lens = 36 * eye[2] / w
    c.shift_x, c.shift_y = -eye[0] / w, (y - eye[1]) / w
    view.update(w=w, h=h, y=y, scale=scale * 2 if MODE == "final" else scale * 0.6)
    for o in kit.sc.objects:
        if o.type == "LIGHT":
            o.visible_camera = False


def under(o, *names):
    while o:
        if o.name.startswith(names):
            return True
        o = o.parent
    return False


def layer(show=lambda o: True, hold=(), ghost=()):
    """The camera sees `show`, `hold` cuts out of it, `ghost` is not there at all; the rest still shades and reflects."""
    for o in kit.sc.objects:
        if o.type in {"MESH", "CURVE", "FONT"}:
            seen, held = show(o), any(h(o) for h in hold)
            o.hide_render = any(g(o) for g in ghost)
            o.visible_camera = o.visible_transmission = seen or held
            o.is_holdout = held and not seen


def shot(name, box=None):
    r, v = kit.sc.render, view
    r.use_border, r.use_crop_to_border = box is not None, False
    if box:
        r.border_min_x, r.border_max_x = (max(0, min(1, (b + v["w"] / 2) / v["w"])) for b in (box[0], box[2]))
        r.border_min_y, r.border_max_y = (max(0, min(1, (b - v["y"] + v["h"] / 2) / v["h"])) for b in (box[1], box[3]))
    still(os.path.join(OUT, name + ".png"), 160 if MODE == "final" else 40, round(v["w"] * v["scale"]), round(v["h"] * v["scale"]))


want = lambda n: not ONLY or n in ONLY


def vu(parent, name, w, h, loc, tag):
    """kit.meter, its marks moved to where VuBallistics.travel really puts the needle for each reading."""
    meter(parent, name, w, h, loc, tag)
    g = next(o for o in kit.sc.objects if o.name == name)
    for o in list(g.children):
        if o.name.startswith("Meter glass"):  # coated, or the key light stands on the scale
            o.data.materials[0] = M("meter glass")
        if o.name.startswith(("Tick", "Arc", "Red zone")) or (o.type == "FONT" and o.data.body not in ("VU", tag)):
            bpy.data.objects.remove(o)
    volts = lambda v: 10 ** (v / 20)
    ang = lambda v: 132 - 84 * (volts(v) - volts(-20)) / (volts(3) - volts(-20))
    py, R, zero = -h * 0.60, h * 0.93, ang(0)
    P = lambda a, q: (q * math.cos(rad(a)), py + q * math.sin(rad(a)))
    plate(g, "Arc", [sector(R, R + h * 0.012, zero, 132, 0, py)], -0.5, -0.494, "dark", 0.001)
    plate(g, "Red zone", [sector(R, R + h * 0.034, 48, zero, 0, py)], -0.5, -0.492, "red", 0.001)
    for v in (-20, -15, -10, -7, -5, -4, -3, -2, -1, 0, 1, 2, 3):
        a, major, ink = ang(v), v not in (-15, -4), "red" if v > 0 else "dark"
        l = h * (0.07 if major else 0.04)
        rbox(g, "Tick", (l, h * 0.012, 0.006), (*P(a, R + l / 2), -0.492), ink, 0, (0, 0, rad(a)))
        if major:
            text(g, str(abs(v)), (*P(a, R + h * 0.115), -0.492), h * 0.062, ink, rot=rad(a - 90))


def panel_key(f, name, x, y, w, h, z=1.0):
    g = group("Key_" + name, f, (x, y, z - 0.05))
    rbox(g, "Key", (w, h, KEY_D), (0, 0, KEY_D / 2), "satin", 0.11, seg=5)
    plate(f, "Key well", [rrect(w + 0.14, h + 0.14, 0.14), rrect(w + 0.03, h + 0.03, 0.10)], z - 0.01, z + 0.025, "gunmetal", 0.012, (x, y))


def dial(f, x, y, r, z=1.0):
    k = r / 2.55
    ink = "ink" if FINISH in ("GRAPHITE", "BLACK") else "dark"
    lathe(f, "Dial ring", [(3.15 * k, 0), (3.15 * k, 0.12), (2.85 * k, 0.12), (2.85 * k, 0)], "champagne", (x, y, z))
    knob(f, "Knob", r, 1.9 * k, (x, y, z), 0)
    for i in range(11):
        a = rad(225 - 27 * i)
        rbox(f, "Dial tick", (0.32 * k, 0.05, 0.01), (x + 3.45 * k * math.cos(a), y + 3.45 * k * math.sin(a), z + 0.005), ink, 0, (0, 0, a))


PANEL = (22.0, 27.0)
PANEL_KEYS = {**{n: (4.1 * (i - 2), -1.7, 3.7, 1.7) for i, n in enumerate(("favorite", "lyrics", "queue", "output", "more"))},
              **{n: (6.85 * (i - 1), -4.5, 6.4, 2.1) for i, n in enumerate(("previous", "play", "next"))}}


def control_panel(parent, x, y, s, corner):
    """The controls beside a machine's works, 22 by 27 before it is scaled by `s`; `corner` names the keys beside the knob, two a row."""
    f = group("Panel", parent, (x, y, 0), part=False)
    f.scale = (s, s, s)
    W, H = PANEL
    holes = [rrect(9.6, 5.6, 0.2, q * 5.1, 9.4) for q in (-1, 1)] + [rrect(20, 5.6, 0.2, 0, 2.9)]
    plate(f, "Faceplate", [rrect(W, H, 0.45)] + holes, 0, 1.0, "graphite", 0.09)
    plate(f, "Base line", [rrect(W - 2.0, 0.07, 0.03, 0, -12.85)], 1.0, 1.015, "champagne", 0.004)
    for sx in (-1, 1):
        for sy in (-1, 1):
            screw(f, sx * 10.4, sy * 12.85, 1.0, 0.25, sx)
    rbox(f, "Panel back", (W - 0.4, H - 0.4, 0.3), (0, 0, -0.2), "satin", 0.05)
    vu(f, "L", 9.2, 5.2, (-5.1, 9.4, 1.0), "L")
    vu(f, "R", 9.2, 5.2, (5.1, 9.4, 1.0), "R")
    rbox(f, "Read-out", (20.2, 5.8, 0.2), (0, 2.9, 0.5), "obsidian", 0.03)
    keys = dict(PANEL_KEYS)
    rows = (len(corner) + 1) // 2
    for i, n in enumerate(corner):
        keys[n] = (3.0 + 4.95 * (i % 2), corner_row(i // 2, rows), 4.4, 2.3 if rows == 2 else 1.8)
    for n, (kx, ky, w, h) in keys.items():
        panel_key(f, n, kx, ky, w, h)
    dial(f, -6.4, -9.5, 2.2)
    return f


def corner_row(row, rows):
    return (-8.0, -11.0)[row] if rows == 2 else (-7.3, -9.35, -11.4)[row]


def press_keys(inwards):
    for o in kit.sc.objects:
        if o.name.startswith("Key_"):
            o["rest"] = o.get("rest", o.location.z)
            o.location.z = o["rest"] - (KEY_IN if inwards else 0)


needle, index = (lambda o: under(o, "Needle")), (lambda o: o.name.startswith("Index"))


def bodies(gone, keys, extra=()):
    """The machine without what moves, and the same with every key pushed in."""
    if want("full"):
        layer(); shot("full")
    if want("body"):
        layer(ghost=[needle, index] + list(gone)); shot("body")
    if want("pressed"):
        press_keys(True); layer(ghost=[needle, index] + list(gone))
        shot("pressed", keys); press_keys(False)


def grips(r, box, gone=()):
    if want("knob"):
        layer(lambda o: under(o, "Knob"), ghost=[index] + list(gone))
        for i in range(KNURL):
            part("Knob").rotation_euler.z = rad(360 / max(56, int(r * 72)) * i / KNURL); shot(f"knob_{i}", box)
        part("Knob").rotation_euler.z = 0
