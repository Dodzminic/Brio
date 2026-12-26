"""Turns the masters of a Signature machine, or of its reels, into the app's pictures.

blender -b --factory-startup --python tools/signature/pack_machine.py -- <masters dir> <assets dir> <finish or -> <scale> [name ...]

Every picture is halved and cut to what it shows; index.txt says where each one belongs, in packed pixels from the
top left of the view, which is all the app needs to put the machine together again. With a finish, each picture is
added beside the graphite one under its own name.
"""
import os, sys
import numpy as np
args = sys.argv[sys.argv.index("--") + 1:]
RISE = int(os.environ.get("SIGNATURE_RISE", 0))  # rows of the masters above the app's own view
SIDE = int(os.environ.get("SIGNATURE_SIDE", 0))  # and to its left
SRC, OUT, FINISH, SCALE, ONLY = args[0], args[1], args[2], float(args[3]), args[4:]
sys.argv = [*sys.argv[:sys.argv.index("--") + 1], SRC, OUT]
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.dont_write_bytecode = True
import pack_tools as p

INDEX = os.path.join(OUT, "index.txt")
index = dict(l.split(" ", 1) for l in open(INDEX).read().splitlines() if l.strip()) if os.path.exists(INDEX) else {}


def add(name, a, quality=92, coarse=False):
    """`coarse` parts are seen through others: half their pixels are enough."""
    seen = a[..., 3] > 0.004
    ys, xs = np.where(seen.any(1))[0], np.where(seen.any(0))[0]
    y0, y1, x0, x1 = max(0, ys[0] - 1) // 2 * 2, min(a.shape[0], ys[-1] + 3) // 2 * 2, max(0, xs[0] - 1) // 2 * 2, min(a.shape[1], xs[-1] + 3) // 2 * 2
    c = a[y0:y1, x0:x1]
    if FINISH != "-":
        name += "_" + FINISH
    p.write(name, p.half(c) if coarse else c, quality)
    index[name] = f"{x0 - SIDE} {y0 - RISE} {x1 - x0} {y1 - y0}"


def patched(body):
    """[body] with the panel around a key that was added later, its edges melted into what was there."""
    a = p.read("patch")
    ys, xs = (np.where((a[..., 3] > 0.5).any(k))[0] for k in (1, 0))
    y, x = np.mgrid[0:a.shape[0], 0:a.shape[1]]
    edge = np.minimum(np.minimum(x - xs[0], xs[-1] - x), np.minimum(y - ys[0], ys[-1] - y))
    w = np.clip((edge - 2) / 12, 0, 1)[..., None].astype(np.float32)
    return body * (1 - w) + a * w


names = sorted(f[:-4] for f in os.listdir(SRC) if f.endswith(".png") and f not in ("full.png", "patch.png"))
for n in names:
    if not ONLY or n.rstrip("0123456789") in ONLY:
        a = p.read(n)
        if n == "body" and os.path.exists(os.path.join(SRC, "patch.png")):
            a = patched(a)
        add(n, p.half(a), coarse=n.startswith(("rear_", "cover_")))
for side in "lr":  # a reel at winding speed
    if f"plate_{side}0" in names and (not ONLY or "plate_l" in ONLY):
        frames = [p.half(p.read(f"plate_{side}{i}")) for i in range(8)]
        ys, xs = (np.where((frames[0][..., 3] > 0.5).any(k))[0] for k in (1, 0))
        cx, cy, r = (xs[0] + xs[-1] + 1) / 2, (ys[0] + ys[-1] + 1) / 2, int((xs[-1] - xs[0]) / 2) + 8
        x, y = int(cx) - r, int(cy) - r
        whole = np.zeros_like(frames[0])
        whole[y:y + 2 * r, x:x + 2 * r] = p.swirl([f[y:y + 2 * r, x:x + 2 * r] for f in frames], (cx - x, cy - y), 15)
        add(f"blur_{side}", whole, 88)
with open(INDEX, "w", newline="\n") as f:
    f.writelines(f"{k} {index[k]}\n" for k in sorted(index))
print("PACKED", sum(os.path.getsize(os.path.join(OUT, f)) for f in os.listdir(OUT)))
