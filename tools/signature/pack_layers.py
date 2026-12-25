"""Turns the rendered masters into the app's Signature assets.

blender -b --factory-startup --python tools/signature/pack_layers.py -- <masters dir> <assets dir>

Everything is halved (four rendered pixels to one), the reel steps are cut out around their hubs, and
the still parts are flattened, so the app only ever draws a handful of pictures.
"""
import os, sys
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.dont_write_bytecode = True
from pack_tools import *

SCALE = 144                                  # app pixels per centimetre; the masters hold twice that
VIEW_W, VIEW_H = 10.8, 7.2
EYE = (-4.0, 6.5, 36.0)
HUBS = ((-2.125, 0.35), (2.125, 0.35))
FRONT, PACK, REAR, TEETH = 0.365, 0.31, -0.33, 0.0       # the depth each cut-out is centred on


def centre(hub, z):
    k = EYE[2] / (EYE[2] - z)
    x, y = (EYE[i] + (hub[i] - EYE[i]) * k for i in (0, 1))
    return (x + VIEW_W / 2) * SCALE, (VIEW_H / 2 - y) * SCALE


def cut(a, hub, z, size):
    """A square around the hub. Its corner is a whole pixel; the app works out the same corner."""
    cx, cy = centre(hub, z)
    x, y = round(cx - size / 2), round(cy - size / 2)
    return a[y:y + size, x:x + size]


def pack_deck():
    """The deck of deck_layers.py: whole pictures and three cut-outs, each at the pixels SignatureDeckGeometry.Cut works out."""
    s, w, h, vy = 55, 44.6, 23.0, 0.6
    r = lambda v: int(np.floor(v + 0.501))  # leans up like Cut does, so half pixels agree
    def box(a, x0, y0, x1, y1):
        left, top = r((x0 + w / 2) * s), r((h / 2 + vy - y1) * s)
        return a[top:r((h / 2 + vy - y0) * s), left:r((x1 + w / 2) * s)]
    write("body", half(read("body")))
    write("pressed", box(half(read("pressed")), -21, -8, 21, -3))
    for i in range(4):
        write(f"knob_{i}", box(half(read(f"knob_{i}")), 17.3 - 3.4, 2.6 - 3.6, 17.3 + 3.4, 2.6 + 3.2))
    for i in range(8):
        write(f"door_{i}", box(half(read(f"door_{i}")), -11.9 - 10.2, 1.6 - 6.6, -11.9 + 9.3, 1.6 + 6.8))


if os.path.exists(os.path.join(SRC, "body.png")):
    pack_deck()
    print("PACKED", sum(os.path.getsize(os.path.join(OUT, f)) for f in os.listdir(OUT)))
    sys.exit()

base = sum(half(read(f"base_{i}")) for i in range(4)) / 4
m = half(read("mask"))[..., 3:]
base[..., :3] *= 1 + 0.28 * m                # paper white where the card is brightest, so covers keep their colour
write("base", base)
write("mask", np.concatenate([m, m, m, np.ones_like(m)], -1), 95)
glass = half(read("front"))
if os.path.exists(os.path.join(SRC, "haze.png")):  # frosted: some of its light is scattered on the way
    glass = glass * 0.68 + half(read("haze")) * 0.32
write("front", over(glass, half(read("hub"))))
pack = half(read("pack"))
P, T = 612, 172
for side, hub in zip("lr", HUBS):
    write(f"pack_{side}", cut(pack, hub, PACK, P))
    for name, z, count, size, coarse in (("plate", FRONT, 8, P, 1), ("rear", REAR, 8, P, 2), ("teeth", TEETH, 16, T, 1)):
        frames = [cut(half(read(f"{name}_{i}")), hub, z, size) for i in range(count)]
        if name == "plate":
            cx, cy = centre(hub, z)
            write(f"blur_{side}", swirl(frames, (cx - round(cx - size / 2), cy - round(cy - size / 2)), 15), 88)
        if coarse == 2:
            frames = [half(f) for f in frames]
        for i, f in enumerate(frames):
            write(f"{name}_{side}{i}", f, 90)
print("PACKED", sum(os.path.getsize(os.path.join(OUT, f)) for f in os.listdir(OUT)))
