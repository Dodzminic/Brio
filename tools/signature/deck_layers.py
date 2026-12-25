"""Renders the Brio cassette deck as separate layers for the Signature deck.

blender -b --factory-startup --python tools/signature/deck_layers.py -- <out dir> <draft|final> [layer ...]

The website's deck, laid out again so that every key, meter and knob on it does something in Brio: no bass,
treble, record or headphone parts. DesktopSignatureMachines.kt holds the same numbers. The camera
follows the rule in cassette_layers.py: straight on, raised through a shifted lens.
"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.dont_write_bytecode = True
import kit
from kit import *
import machine_kit  # dresses the kit metal in SIGNATURE_FINISH

EYE = (0.0, 20.0, 120.0)
VIEW_W, VIEW_H, VIEW_Y = 44.6, 23.0, 0.6     # the picture at z = 0, and how far its middle sits above the front's
W, H, D = 43, 18.6, 27
WX, WY, WW, WH = -11.9, 1.6, 17.2, 11.7      # cassette well
TAPE = 1.3                                   # the cassette, against its real size
MX, MY, MW, MH = (1.65, 9.35), 5.1, 6.9, 4.3 # meters
READ = (5.5, -0.4, 15.4, 5.0)                # display
KNOB = (17.3, 2.6)
KEYS = {                                     # x, y, width, height
    "eject": (-17.9, -6.4, 5.0, 1.9), "shuffle": (-11.9, -6.4, 5.0, 1.9), "repeat": (-5.9, -6.4, 5.0, 1.9),
    "previous": (0.2, -6.4, 4.8, 1.9), "play": (5.5, -6.4, 4.8, 1.9), "next": (10.8, -6.4, 4.8, 1.9),
    "mute": (15.7, -6.4, 2.9, 1.9), "standard": (18.9, -6.4, 2.9, 1.9),
    **{n: (5.5 + (i - 2) * 3.175, -4.2, 2.7, 1.5) for i, n in enumerate(("favorite", "lyrics", "queue", "output", "more"))},
}
KEY_D, KEY_IN = 0.75, 0.36                   # how far a key stands out, and how far it goes in
DOOR = (8, 34)                               # steps and degrees
KNURL = 4                                    # pictures over one tooth of the knob's grip

args = sys.argv[sys.argv.index("--") + 1:]
OUT, MODE, ONLY = args[0], args[1], args[2:]
SCALE = 110 if MODE == "final" else 36
SAMPLES = 160 if MODE == "final" else 48


def vu(parent, name, w, h, loc, tag):
    """kit.meter, its marks moved to where VuBallistics.travel really puts the needle for each reading."""
    meter(parent, name, w, h, loc, tag)
    g = next(o for o in sc.objects if o.name == name)
    for o in list(g.children):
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


def build():
    # Clear, so the listener's own choice of glass can tint it in the app.
    kit.LIB["door glass"] = lambda: kit._mat("Door glass", (0.97, 0.97, 0.98), see_through=(0.95, 0.95, 0.96), Transmission_Weight=1.0, Roughness=0.0, IOR=1.49)
    root = group("Root")
    rbox(root, "Chassis", (W - 0.8, D - 3.2, H - 0.7), (0, D / 2 + 1.6, 0), "satin", 0.02)
    rbox(root, "Lid", (W - 0.4, D - 0.6, 0.25), (0, D / 2 + 0.2, H / 2 - 0.2), "graphite", 0.08)
    for i in range(22):
        for s in (-1, 1):
            rbox(root, "Vent", (0.32, 6.5, 0.06), (s * 9.5 + (i - 10.5) * 0.72, 18, H / 2 - 0.07), "dark", 0.02)
    for x in (-17, 17):
        foot(root, x, 3, 1.9, 1.1, -H / 2 + 0.2)
    f = group("Front", root, (0, 0, 0), (rad(90), 0, 0), part=False)
    rx, ry, rw, rh = READ
    holes = [rrect(WW, WH, 0.45, WX, WY)] + [rrect(MW + 0.4, MH + 0.4, 0.2, x, MY) for x in MX] + [rrect(rw, rh, 0.2, rx, ry)]
    plate(f, "Faceplate", [rrect(W, H, 0.45)] + holes, 0, 1.0, "graphite", 0.09)
    plate(f, "Base line", [rrect(W - 2.6, 0.07, 0.03, 0, -8.3)], 1.0, 1.015, "champagne", 0.004)
    for x in (-20.7, 20.7):
        for y in (-8.5, 8.5):
            screw(f, x, y, 1.0, 0.27, x)
    plate(f, "Sleeve", [rrect(W - 0.8, H - 0.7, 0.12), rrect(W - 1.8, H - 1.7, 0.1)], -3.3, 0, "satin", 0.02)
    rbox(f, "Well back", (WW + 0.6, WH + 0.6, 0.3), (WX, WY, -2.6), "satin", 0)
    for s in (-1, 1):
        rbox(f, "Well side", (0.3, WH + 0.6, 3.2), (WX + s * (WW / 2 + 0.16), WY, -1.0), "satin", 0)
        rbox(f, "Well side", (WW + 0.6, 0.3, 3.2), (WX, WY + s * (WH / 2 + 0.16), -1.0), "satin", 0)
        lathe(f, "Spindle", [(0, -2.4), (0.36, -2.4), (0.36, -0.9), (0.2, -0.5), (0, -0.5)], "steel", (WX + s * 2.125 * TAPE, WY + 0.2 + 0.35 * TAPE, 0), seg=32)
    rbox(f, "Well light", (WW - 1.4, 0.16, 0.3), (WX, WY + WH / 2 - 0.1, -0.25), "lamp", 0.02)
    rbox(f, "Head", (2.2, 1.0, 1.4), (WX, WY - 4.1, -1.6), "steel", 0.1)
    cassette(f, "", (WX, WY + 0.2, -1.2)).scale = (TAPE,) * 3
    lamp(f, (WX, WY + WH / 2 - 0.2, 0.0), (rad(-38), 0, 0), WW - 2, 0.6, 3200)
    d = group("Door", f, (WX, WY - WH / 2 + 0.1, 0.35))
    plate(d, "Door frame", [rrect(WW - 0.12, WH - 0.12, 0.4, 0, WH / 2 - 0.1), rrect(WW - 0.9, WH - 1.75, 0.25, 0, WH / 2 + 0.35)], 0, 0.42, "platinum", 0.06)
    plate(d, "Door glass", [rrect(WW - 0.8, WH - 1.65, 0.25, 0, WH / 2 + 0.35)], 0.1, 0.28, "door glass", 0.03)
    wordmark(d, 2.3, (0, 0.52, 0.43))
    vu(f, "L", MW, MH, (MX[0], MY, 1.0), "L")
    vu(f, "R", MW, MH, (MX[1], MY, 1.0), "R")
    rbox(f, "Read-out", (rw + 0.2, rh + 0.2, 0.2), (rx, ry, 0.5), "obsidian", 0.03)
    for name, (x, y, w, h) in KEYS.items():
        g = group("Key_" + name, f, (x, y, 0.95))
        rbox(g, "Key", (w, h, KEY_D), (0, 0, KEY_D / 2), "satin", 0.11, seg=5)
        plate(f, "Key well", [rrect(w + 0.14, h + 0.14, 0.14), rrect(w + 0.03, h + 0.03, 0.10)], 0.99, 1.025, "gunmetal", 0.012, (x, y))
    kx, ky = KNOB
    lathe(f, "Dial ring", [(3.15, 0), (3.15, 0.12), (2.85, 0.12), (2.85, 0)], "champagne", (kx, ky, 1.0))
    knob(f, "Knob", 2.55, 1.9, (kx, ky, 1.0), 0)
    for i in range(11):
        a = rad(225 - 27 * i)
        rbox(f, "Dial tick", (0.32, 0.05, 0.01), (kx + 3.45 * math.cos(a), ky + 3.45 * math.sin(a), 1.005), "ink" if machine_kit.FINISH in ("GRAPHITE", "BLACK") else "dark", 0, (0, 0, a))


def shoot():
    cam = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
    sc.collection.objects.link(cam); sc.camera = cam
    cam.location, cam.rotation_euler = (EYE[0], -EYE[2], EYE[1]), (rad(90), 0, 0)
    c = cam.data
    c.sensor_width, c.sensor_fit, c.clip_end = 36, "HORIZONTAL", 5000
    c.lens = 36 * EYE[2] / VIEW_W
    c.shift_x, c.shift_y = -EYE[0] / VIEW_W, (VIEW_Y - EYE[1]) / VIEW_W


def under(o, *names):
    while o:
        if o.name.startswith(names):
            return True
        o = o.parent
    return False


def layer(show, hold=(), ghost=()):
    """As in cassette_layers.py: `ghost` is not there at all; the rest still shades and reflects."""
    for o in sc.objects:
        if o.type in {"MESH", "CURVE", "FONT"}:
            seen, held = show(o), any(h(o) for h in hold)
            o.hide_render = any(g(o) for g in ghost)
            o.visible_camera = o.visible_transmission = seen or held
            o.is_holdout = held and not seen


def crop(box=None):
    r = sc.render
    r.use_border, r.use_crop_to_border = box is not None, False
    if box:
        r.border_min_x, r.border_max_x = (box[0] + VIEW_W / 2) / VIEW_W, (box[2] + VIEW_W / 2) / VIEW_W
        r.border_min_y, r.border_max_y = (box[1] - VIEW_Y + VIEW_H / 2) / VIEW_H, (box[3] - VIEW_Y + VIEW_H / 2) / VIEW_H


def shot(name):
    still(os.path.join(OUT, name + ".png"), SAMPLES, round(VIEW_W * SCALE), round(VIEW_H * SCALE))


tape, door, dial = (lambda o: under(o, "Cassette")), (lambda o: under(o, "Door")), (lambda o: under(o, "Knob"))
needle, index = (lambda o: under(o, "Needle")), (lambda o: o.name.startswith("Index"))
want = lambda n: not ONLY or n in ONLY

sc = new_scene("signature-deck")
build()
studio(W, (0, 5, 0), None, 1.35)
shoot()
os.makedirs(OUT, exist_ok=True)
if want("full"):
    layer(lambda o: True); shot("full")
if want("body"):
    layer(lambda o: True, ghost=[tape, door, needle, index]); shot("body")
if want("pressed"):
    for o in sc.objects:
        if o.name.startswith("Key_"):
            o.location.z = 0.95 - KEY_IN
    crop((-21, -8.0, 21, -3.0)); layer(lambda o: True, ghost=[tape, door, needle, index]); shot("pressed")
    for o in sc.objects:
        if o.name.startswith("Key_"):
            o.location.z = 0.95
if want("knob"):
    crop((KNOB[0] - 3.4, KNOB[1] - 3.6, KNOB[0] + 3.4, KNOB[1] + 3.2)); layer(dial, ghost=[index])
    teeth = max(56, int(2.55 * 72))
    for i in range(KNURL):
        part("Knob").rotation_euler.z = rad(360 / teeth * i / KNURL); shot(f"knob_{i}")
    part("Knob").rotation_euler.z = 0
if want("door"):
    crop((WX - 10.2, WY - 6.6, WX + 9.3, WY + 6.8)); layer(door, ghost=[tape])
    for i in range(DOOR[0]):
        part("Door").rotation_euler.x = rad(DOOR[1] * i / (DOOR[0] - 1)); shot(f"door_{i}")
    part("Door").rotation_euler.x = 0
crop()
if want("blend"):
    layer(lambda o: True)
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(OUT, "signature-deck.blend"))
