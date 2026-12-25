"""Renders the Brio cassette as separate layers for the Signature player.

blender -b --factory-startup --python tools/signature/cassette_layers.py -- <out dir> <draft|final> [layer ...]

The camera looks straight on from up and to the left through a shifted lens, the way a product
photographer keeps lines square: depth shows, yet every plane parallel to the cassette stays
undistorted, so circles stay circles and the app can turn a reel or draw a label with a plain
scale and offset. DesktopSignatureGeometry.kt holds the same numbers.
"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.dont_write_bytecode = True
import kit
from kit import *

EYE = (-4.0, 6.5, 36.0)          # camera in cassette centimetres
VIEW_W, VIEW_H = 10.8, 7.2       # what the picture covers at z = 0
HX, HY, HUB, FULL = 2.125, 0.35, 1.06, 1.97
FLANGE = (8, 120)                # steps and degrees: the flange repeats every third of a turn,
TEETH = (16, 60)                 # the drive teeth every sixth

args = sys.argv[sys.argv.index("--") + 1:]
OUT, MODE, ONLY = args[0], args[1], args[2:]
SCALE = 288 if MODE == "final" else 100   # pixels per centimetre
SAMPLES = 128 if MODE == "final" else 48

# What each finish is made of; anything not named keeps the original material.
FINISHES = {
    "platinum": {},
    "graphite": {"spun": dict(color=(0.115, 0.12, 0.13)), "champagne": dict(color=(0.42, 0.425, 0.44))},
    "champagne": {"spun": dict(color=(0.80, 0.60, 0.40)), "champagne": dict(color=(0.86, 0.80, 0.70)), "graphite": dict(color=(0.42, 0.30, 0.19))},
    "black": {"spun": dict(color=(0.028, 0.029, 0.032)), "graphite": dict(color=(0.022, 0.023, 0.026))},
    "frosted": {"clear": dict(Roughness=0.32)},
}
FINISH = os.environ.get("SIGNATURE_FINISH", "platinum")


def finish():
    for key, change in FINISHES[FINISH].items():
        m = M(key)
        b = next(n for n in m.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
        if "color" in change:
            b.inputs["Base Color"].default_value = (*change["color"], 1)
        if "Roughness" in change:
            b.inputs["Roughness"].default_value = change["Roughness"]


def build():
    finish()
    root = group("Root", None, (0, 0, 0), (rad(90), 0, 0))
    c = cassette(root)
    mech = bpy.data.objects["Mechanism"]
    gone = [o for o in sc.objects if o.name.startswith(("Tape pack", "Tape run", "Text 60", "Text A"))]
    for o in gone:
        bpy.data.objects.remove(o)
    # The run between the rollers never moves; the app draws the two lengths that follow the packs.
    pts = belt([(-HX, HY, 1.7), (-3.95, -2.42, 0.25), (3.95, -2.42, 0.25), (HX, HY, 1.7)])
    ribbon(mech, "Tape run", pts[1:-1], -0.3, 0.3)
    for s, side in ((-1, "L"), (1, "R")):
        prof, k = [(HUB, -0.31), (FULL, -0.31), (FULL, 0.31)], 34
        prof += [(FULL - (FULL - HUB) * (i + 0.5) / k, 0.31 - (0.005 if i % 2 else 0)) for i in range(k)]
        lathe(group("Pack_" + side, c, (s * HX, HY, 0)), "Tape pack", prof + [(HUB, 0.31)], "tape", seg=192)
    for side in "LR":  # the teeth turn on their own, so the deep hub keeps its true perspective
        reel, teeth = part("Reel_" + side), group("Teeth_" + side, part("Reel_" + side))
        for o in list(reel.children):
            if o.name.startswith("Tooth"):
                o.parent = teeth
    # A printed card behind the reels carries the cover; it sits between the corner screws.
    kit.LIB["paper"] = lambda: kit._mat("Inlay card", (0.80, 0.80, 0.80), "molded", 0.03, Roughness=0.42)
    holes = [circle(s * HX, HY, 0.62, 96) for s in (-1, 1)] + [circle(0, -1.45, 0.30, 48)]
    plate(c, "Inlay", [rrect(9.3, 4.82, 0.14)] + holes, -0.462, -0.440, "paper", 0.004)
    return root


def rig():
    """The site's clear-shell softboxes, with the key brought forward so a straight-on view is lit too."""
    S = 11
    boxes = [((-0.15, -1.15, 1.75), 2.3, 0.9, 40, SOFT), ((-1.5, -1.2, 1.0), 0.5, 1.8, 22, SOFT),
             ((-1.35, 0.9, 0.0), 0.22, 1.7, 30, WARM), ((1.4, 0.7, 0.4), 0.22, 1.8, 34, COOL),
             ((0, 1.5, -0.7), 1.6, 0.5, 12, SOFT), ((0.7, -1.9, 0.5), 0.8, 0.5, 9, SOFT)]
    for i, (v, w, h, power, color) in enumerate(boxes):
        area(f"Softbox {i + 1}", tuple(a * S for a in v), (0, 0, 0), w * S, h * S, power * S * S, color)


def shoot():
    cam = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
    sc.collection.objects.link(cam); sc.camera = cam
    cam.location, cam.rotation_euler = (EYE[0], -EYE[2], EYE[1]), (rad(90), 0, 0)
    d = cam.data
    d.sensor_width, d.sensor_fit, d.clip_end = 36, "HORIZONTAL", 5000
    d.lens = 36 * EYE[2] / VIEW_W
    d.shift_x, d.shift_y = -EYE[0] / VIEW_W, -EYE[1] / VIEW_W


def under(o, *names):
    while o:
        if o.name in names:
            return True
        o = o.parent
    return False


def layer(show, hold=(), ghost=()):
    """Only `show` reaches the lens; the rest still shades and reflects, except `ghost`, which is not there at all."""
    for o in sc.objects:
        if o.type in {"MESH", "CURVE", "FONT"}:
            seen, held = show(o), any(h(o) for h in hold)
            o.hide_render = any(g(o) for g in ghost)
            o.visible_camera = o.visible_transmission = seen or held
            o.is_holdout = held and not seen


def crop(box=None):
    """Renders only this part of the picture (left, bottom, right, top in centimetres); the rest stays empty."""
    r = sc.render
    r.use_border, r.use_crop_to_border = box is not None, False
    if box:
        r.border_min_x, r.border_max_x = (box[0] + VIEW_W / 2) / VIEW_W, (box[2] + VIEW_W / 2) / VIEW_W
        r.border_min_y, r.border_max_y = (box[1] + VIEW_H / 2) / VIEW_H, (box[3] + VIEW_H / 2) / VIEW_H


def shot(name, samples=None):
    still(os.path.join(OUT, name + ".png"), samples or SAMPLES, round(VIEW_W * SCALE), round(VIEW_H * SCALE))


packs = lambda o: under(o, "Pack_L", "Pack_R")
front = lambda o: under(o, "ShellFront")
card = lambda o: o.name.startswith("Inlay")
hub = lambda o: o.name.startswith("Hub")
teeth = lambda o: under(o, "Teeth_L", "Teeth_R")
flange = lambda back: lambda o: o.name.startswith("Flange") and (o.location.z < 0) == back
back_side = lambda o: under(o, "ShellBack", "Mechanism") or card(o)


def turn(plate_deg, teeth_deg=0):
    for o in sc.objects:
        if o.name.startswith("Flange"):
            o.rotation_euler.z = rad(plate_deg)
        elif o.name.startswith("Teeth_"):
            o.rotation_euler.z = rad(teeth_deg)


def want(n):
    return not ONLY or n in ONLY


new = new_scene("signature")
sc = new
build()
rig()
shoot()
sc.view_settings.exposure = 0.75
os.makedirs(OUT, exist_ok=True)
if want("full"):
    layer(lambda o: True); shot("full")
if want("base"):  # the turning flanges' shadow, averaged over a period when the layers are packed
    layer(back_side, ghost=[packs])
    for i in range(4):
        turn(FLANGE[1] * i / 4); shot(f"base_{i}")
    turn(0)
if want("mask"):
    layer(card, hold=[lambda o: under(o, "Mechanism")]); shot("mask", 32)
if want("pack"):
    layer(packs, ghost=[flange(False)]); shot("pack")
if want("haze") and FINISH == "frosted":  # solid, as Blender cuts rough glass out: the milk in the frost, thinned when packed
    layer(front); shot("haze")
if want("front"):
    sc.cycles.film_transparent_roughness = 1.0  # what is behind frosted glass shows through it too
    layer(front); shot("front")
if want("hub"):
    crop((-4.5, -2.1, 4.5, 2.75))
    layer(hub, hold=[flange(False), packs]); shot("hub")
    crop()
METAL = SAMPLES * 3 // 4  # opaque metal settles sooner than glass
if want("reel"):
    crop((-4.5, -2.1, 4.5, 2.75))
    for i in range(FLANGE[0]):
        turn(FLANGE[1] * i / FLANGE[0])
        layer(flange(False)); shot(f"plate_{i}", METAL)
        layer(flange(True), ghost=[packs]); shot(f"rear_{i}", SAMPLES // 2)
if want("teeth"):
    crop((-2.9, -0.4, 2.9, 1.1))
    layer(teeth, hold=[hub])
    for i in range(TEETH[0]):
        turn(0, TEETH[1] * i / TEETH[0]); shot(f"teeth_{i}", METAL)
crop()
if want("blend"):
    turn(0); layer(lambda o: True)
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(OUT, "signature-cassette.blend"))
