"""Reading, halving and writing the pictures of the Signature assets; the folders come after -- on the command line."""
import bpy, os, sys
import numpy as np

SRC, OUT = sys.argv[sys.argv.index("--") + 1:][:2]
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
