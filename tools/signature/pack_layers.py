"""Turns the rendered masters into the app's Signature assets.

blender -b --factory-startup --python tools/signature/pack_layers.py -- <masters dir> <assets dir>

Everything is halved (four rendered pixels to one), the reel steps are cut out around their hubs, and
the still parts are flattened, so the app only ever draws a handful of pictures.
"""
import bpy, os, sys
import numpy as np

SRC, OUT = sys.argv[sys.argv.index("--") + 1:]
SCALE = 144                                  # app pixels per centimetre; the masters hold twice that
VIEW_W, VIEW_H = 10.8, 7.2
EYE = (-4.0, 6.5, 36.0)
HUBS = ((-2.125, 0.35), (2.125, 0.35))
FRONT, PACK, REAR, TEETH = 0.365, 0.31, -0.33, 0.0       # the depth each cut-out is centred on
os.makedirs(OUT, exist_ok=True)


def read(name):
    im = bpy.data.images.load(os.path.join(SRC, name + ".png"))
    im.colorspace_settings.name = "Non-Color"
    im.alpha_mode = "CHANNEL_PACKED"
    w, h = im.size
    a = np.empty(w * h * 4, np.float32); im.pixels.foreach_get(a)
    bpy.data.images.remove(im)
    a = a.reshape(h, w, 4)[::-1].copy()
    a[..., :3] *= a[..., 3:]                 # premultiplied from here on
    return a


def half(a):
    h, w = a.shape[0] // 2 * 2, a.shape[1] // 2 * 2
    a = a[:h, :w]
    return (a[0::2, 0::2] + a[1::2, 0::2] + a[0::2, 1::2] + a[1::2, 1::2]) / 4


def over(top, under):
    return top + under * (1 - top[..., 3:])


def write(name, a, quality=92):
    h, w = a.shape[:2]
    a = np.clip(a, 0, 1)
    b = a.copy(); b[..., :3] = np.where(a[..., 3:] > 1e-4, a[..., :3] / np.maximum(a[..., 3:], 1e-4), 0)
    im = bpy.data.images.new(name, w, h, alpha=True)
    im.colorspace_settings.name = "Non-Color"
    im.alpha_mode = "CHANNEL_PACKED"
    im.pixels.foreach_set(np.clip(b, 0, 1)[::-1].astype(np.float32).ravel())
    im.file_format = "WEBP"
    im.filepath_raw = os.path.join(OUT, name + ".webp")
    im.save(quality=quality)
    bpy.data.images.remove(im)


def centre(hub, z):
    k = EYE[2] / (EYE[2] - z)
    x, y = (EYE[i] + (hub[i] - EYE[i]) * k for i in (0, 1))
    return (x + VIEW_W / 2) * SCALE, (VIEW_H / 2 - y) * SCALE


def cut(a, hub, z, size):
    """A square around the hub. Its corner is a whole pixel; the app works out the same corner."""
    cx, cy = centre(hub, z)
    x, y = round(cx - size / 2), round(cy - size / 2)
    return a[y:y + size, x:x + size]


def swirl(frames, centres, step, sub=9):
    """What a camera sees of a reel at winding speed: every step, turned through the angles between it and the next."""
    n, total = frames[0].shape[0], 0
    yy, xx = np.mgrid[0:n, 0:n].astype(np.float32)
    dx, dy = xx + 0.5 - centres[0], yy + 0.5 - centres[1]
    for f in frames:
        lin = f ** 2.2
        for j in range(sub):
            t = np.radians(step * (j / sub - 0.5))
            u = np.clip(dx * np.cos(t) - dy * np.sin(t) + centres[0] - 0.5, 0, n - 1.001)
            v = np.clip(dx * np.sin(t) + dy * np.cos(t) + centres[1] - 0.5, 0, n - 1.001)
            iu, iv = u.astype(int), v.astype(int)
            fu, fv = (u - iu)[..., None], (v - iv)[..., None]
            total = total + (lin[iv, iu] * (1 - fu) * (1 - fv) + lin[iv, iu + 1] * fu * (1 - fv)
                             + lin[iv + 1, iu] * (1 - fu) * fv + lin[iv + 1, iu + 1] * fu * fv)
    return (total / (len(frames) * sub)) ** (1 / 2.2)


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
