"""Shared procedural kit for the Brio hardware library. 1 unit = 1 cm; every helper works on its
parent's local XY plane with +Z facing outwards. Movable pieces are empties flagged with ["part"]."""
import bpy, math, os, sys
from mathutils import Vector, Matrix

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
rad, pi = math.radians, math.pi
sc = None


# ---------------------------------------------------------------- materials
EXPORT = "export" in sys.argv  # glTF can't carry procedural detail, so exports get the plain values


def _nodes(nt):
    def add(kind, **inp):
        n = nt.nodes.new("ShaderNode" + kind)
        for k, v in inp.items():
            if hasattr(n, k):
                setattr(n, k, v)
            else:
                n.inputs[int(k[1:]) if k[1:].isdigit() else k.replace("_", " ")].default_value = v
        return n
    return add, lambda a, b: nt.links.new(a, b)


def _surface(nt, b, finish, depth, rough):
    """Micro-rounded edges plus the marks a real finish leaves: in the relief, the roughness and the glint direction."""
    add, link = _nodes(nt)
    co = add("TexCoord").outputs["Object"]
    edge = add("Bevel", samples=6, Radius=0.035)
    if finish in ("brushed", "spun"):
        if finish == "brushed":
            m = add("Mapping"); m.inputs["Scale"].default_value = (0.45, 34, 34); link(co, m.inputs[0]); vec = m.outputs[0]
            c = add("CombineXYZ", Y=1.0); d = add("VectorTransform", vector_type="VECTOR", convert_from="OBJECT", convert_to="WORLD")
            link(c.outputs[0], d.inputs[0]); link(d.outputs[0], b.inputs["Tangent"])
        else:
            x = add("SeparateXYZ"); link(co, x.inputs[0]); f = add("CombineXYZ"); link(x.outputs[0], f.inputs[0]); link(x.outputs[1], f.inputs[1])
            r = add("VectorMath", operation="LENGTH"); link(f.outputs[0], r.inputs[0]); q = add("CombineXYZ")
            k = add("Math", operation="MULTIPLY", _1=42.0); link(r.outputs["Value"], k.inputs[0]); link(k.outputs[0], q.inputs[0])
            vec = q.outputs[0]
            t = add("Tangent", direction_type="RADIAL", axis="Z"); link(t.outputs[0], b.inputs["Tangent"])
            b.inputs["Anisotropic Rotation"].default_value = 0.25
        detail = 6
    else:
        m = add("Mapping"); k = {"blast": 58, "powder": 30, "molded": 80}.get(finish, 40); m.inputs["Scale"].default_value = (k, k, k)
        link(co, m.inputs[0]); vec, detail = m.outputs[0], 2
    n = add("TexNoise", Detail=detail, Roughness=0.6, Scale=1.0); link(vec, n.inputs["Vector"])
    if finish != "polished":
        bu = add("Bump", Strength=depth, Distance=0.006)
        link(n.outputs[0], bu.inputs["Height"]); link(edge.outputs[0], bu.inputs["Normal"]); link(bu.outputs[0], b.inputs["Normal"])
    else:
        link(edge.outputs[0], b.inputs["Normal"])
    wide = add("TexNoise", Scale=0.22, Detail=3.0); link(co, wide.inputs["Vector"])
    a = add("MapRange", From_Min=0.3, From_Max=0.7, To_Min=rough * 0.86, To_Max=rough * 1.14); link(n.outputs[0], a.inputs[0])
    w = add("MapRange", From_Min=0.3, From_Max=0.7, To_Min=0.985, To_Max=1.015); link(wide.outputs[0], w.inputs[0])
    mu = add("Math", operation="MULTIPLY"); link(a.outputs[0], mu.inputs[0]); link(w.outputs[0], mu.inputs[1]); link(mu.outputs[0], b.inputs["Roughness"])


def _mat(name, color, finish=None, depth=0.1, see_through=None, emit=0, absorb=None, **inp):
    m = bpy.data.materials.get(name)
    if m:
        return m
    m = bpy.data.materials.new(name)
    if m.node_tree is None:
        m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    add, link = _nodes(nt)
    out, b = add("OutputMaterial"), add("BsdfPrincipled")
    b.inputs["Base Color"].default_value = (*color, 1)
    for k, v in inp.items():
        b.inputs[k.replace("_", " ")].default_value = v
    if emit:
        b.inputs["Emission Color"].default_value = (*color, 1)
        b.inputs["Emission Strength"].default_value = emit
    link(b.outputs[0], out.inputs[0])
    if finish and not EXPORT:
        _surface(nt, b, finish, depth, inp.get("Roughness", 0.5))
    if see_through:  # light reaches what is behind the glass without caustics
        lp, t, mix = add("LightPath"), add("BsdfTransparent"), add("MixShader")
        t.inputs[0].default_value = (*see_through, 1)
        link(lp.outputs["Is Shadow Ray"], mix.inputs[0]); link(b.outputs[0], mix.inputs[1]); link(t.outputs[0], mix.inputs[2])
        link(mix.outputs[0], out.inputs[0])
        if not EXPORT:
            e = add("Bevel", samples=4, Radius=0.02); link(e.outputs[0], b.inputs["Normal"])
    if absorb and not EXPORT:  # long paths through acrylic pick up a tint, so its edges read as solid
        v = add("VolumeAbsorption", Density=absorb[1]); v.inputs["Color"].default_value = (*absorb[0], 1); link(v.outputs[0], out.inputs["Volume"])
    m.diffuse_color = (*color, 1)
    return m


def _lit_paper():
    """A VU scale lit by a small lamp below: bright and warm low down, falling away to the corners."""
    m = _mat("Meter face", (1.0, 0.66, 0.34), emit=0.85, Roughness=0.6)
    if EXPORT or m.get("lit"):
        return m
    m["lit"] = 1
    nt = m.node_tree; add, link = _nodes(nt)
    b = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
    b.inputs["Base Color"].default_value = (0.42, 0.34, 0.24, 1)
    g = add("TexCoord").outputs["Generated"]
    d = add("VectorMath", operation="DISTANCE"); mp = add("Mapping"); mp.inputs["Scale"].default_value = (1, 0.85, 0)
    link(g, mp.inputs[0]); link(mp.outputs[0], d.inputs[0]); d.inputs[1].default_value = (0.5, 0.10, 0)
    r = add("ValToRGB"); link(d.outputs["Value"], r.inputs[0])
    e = r.color_ramp.elements
    e[0].position, e[0].color = 0.0, (1.0, 0.72, 0.40, 1)
    e[1].position, e[1].color = 0.80, (0.20, 0.070, 0.016, 1)
    k = e.new(0.38); k.color = (0.80, 0.42, 0.15, 1)
    link(r.outputs[0], b.inputs["Emission Color"]); b.inputs["Emission Strength"].default_value = 0.62
    return m


LIB = {
    # anodised and bare metals
    "graphite": lambda: _mat("Graphite", (0.105, 0.109, 0.117), "brushed", 0.16, Metallic=1.0, Roughness=0.36, Anisotropic=0.55),
    "anodised": lambda: _mat("Black anodised", (0.030, 0.031, 0.034), "blast", 0.10, Metallic=1.0, Roughness=0.42),
    "platinum": lambda: _mat("Brushed platinum", (0.60, 0.605, 0.615), "brushed", 0.14, Metallic=1.0, Roughness=0.27, Anisotropic=0.6),
    "spun": lambda: _mat("Spun platinum", (0.66, 0.665, 0.675), "spun", 0.12, Metallic=1.0, Roughness=0.23, Anisotropic=0.72),
    "gunmetal": lambda: _mat("Spun gunmetal", (0.16, 0.165, 0.175), "spun", 0.12, Metallic=1.0, Roughness=0.27, Anisotropic=0.7),
    "steel": lambda: _mat("Polished steel", (0.70, 0.71, 0.73), "polished", Metallic=1.0, Roughness=0.10),
    "champagne": lambda: _mat("Champagne", (0.78, 0.56, 0.35), "spun", 0.08, Metallic=1.0, Roughness=0.21, Anisotropic=0.5),
    # moulded and coated parts
    "obsidian": lambda: _mat("Obsidian", (0.008, 0.009, 0.010), "polished", Roughness=0.10, Coat_Weight=0.6, Coat_Roughness=0.03),
    "satin": lambda: _mat("Satin black", (0.016, 0.017, 0.019), "molded", 0.07, Roughness=0.38),
    "powder": lambda: _mat("Powder coat", (0.022, 0.023, 0.026), "powder", 0.22, Roughness=0.52),
    "rubber": lambda: _mat("Rubber", (0.011, 0.011, 0.012), "molded", 0.16, Roughness=0.68),
    "felt": lambda: _mat("Felt", (0.10, 0.075, 0.055), "powder", 0.6, Roughness=0.95),
    "cone": lambda: _mat("Speaker cone", (0.026, 0.027, 0.030), "powder", 0.35, Roughness=0.60),
    # glass, tape and record
    "smoked": lambda: _mat("Smoked glass", (0.62, 0.62, 0.64), see_through=(0.70, 0.70, 0.72), Transmission_Weight=1.0, Roughness=0.0, IOR=1.49),
    "clear": lambda: _mat("Clear shell", (0.97, 0.985, 0.99), see_through=(0.90, 0.93, 0.945), absorb=((0.62, 0.80, 0.88), 0.16),
                          Transmission_Weight=1.0, Roughness=0.006, IOR=1.49),
    "tape": lambda: _mat("Tape", (0.050, 0.029, 0.019), "spun", 0.10, Roughness=0.22, Anisotropic=0.7),
    "vinyl": lambda: _mat("Vinyl", (0.009, 0.009, 0.010), "spun", 0.16, Roughness=0.20, Anisotropic=0.88, Specular_IOR_Level=0.8),
    # light and print
    "face": _lit_paper,
    "glow": lambda: _mat("Amber light", (1.0, 0.50, 0.17), emit=4.0),
    "lamp": lambda: _mat("Well lamp", (1.0, 0.70, 0.40), emit=5.0),
    "red": lambda: _mat("Meter red", (0.50, 0.03, 0.015), Roughness=0.5),
    "ink": lambda: _mat("Light ink", (0.62, 0.63, 0.65), Roughness=0.45),
    "dark": lambda: _mat("Dark ink", (0.010, 0.010, 0.011), Roughness=0.5),
}


def M(k):
    return LIB[k]()


# ---------------------------------------------------------------- objects
def _add(o, parent, loc=(0, 0, 0), rot=(0, 0, 0)):
    o.parent, o.location, o.rotation_euler = parent, loc, rot
    sc.collection.objects.link(o)
    return o


def group(name, parent=None, loc=(0, 0, 0), rot=(0, 0, 0), part=True):
    o = bpy.data.objects.new(name, None)
    o.empty_display_size = 0.5
    if part:
        o["part"] = True
    return _add(o, parent, loc, rot)


def mesh(parent, name, verts, faces, mat, loc=(0, 0, 0), rot=(0, 0, 0), sharp=32):
    me = bpy.data.meshes.new(name)
    me.from_pydata(verts, [], faces)
    me.materials.append(M(mat))
    if sharp:
        me.shade_smooth()
        me.set_sharp_from_angle(angle=rad(sharp))
    return _add(bpy.data.objects.new(name, me), parent, loc, rot)


def rbox(parent, name, size, loc, mat, r=0.08, rot=(0, 0, 0), seg=4):
    x, y, z = (s / 2 for s in size)
    v = [(sx * x, sy * y, sz * z) for sx in (-1, 1) for sy in (-1, 1) for sz in (-1, 1)]
    o = mesh(parent, name, v, [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)], mat, loc, rot)
    if r:
        b = o.modifiers.new("Edge", "BEVEL")
        b.width, b.segments, b.harden_normals = r, seg, True
    return o


def lathe(parent, name, prof, mat, loc=(0, 0, 0), rot=(0, 0, 0), seg=96):
    """Revolves (radius, z) points about local Z. Radius 0 closes the end."""
    v, f, rings = [], [], []
    for r, z in prof:
        if r < 1e-6:
            rings.append([len(v)] * seg); v.append((0, 0, z))
        else:
            rings.append(list(range(len(v), len(v) + seg)))
            v += [(r * math.cos(2 * pi * i / seg), r * math.sin(2 * pi * i / seg), z) for i in range(seg)]
    for a, b in zip(rings, rings[1:]):
        for i in range(seg):
            j = (i + 1) % seg
            q = list(dict.fromkeys((a[i], a[j], b[j], b[i])))
            if len(q) > 2:
                f.append(q)
    return mesh(parent, name, v, f, mat, loc, rot)


def disc(parent, name, r, h, mat, loc=(0, 0, 0), e=0.05, seg=96, rot=(0, 0, 0)):
    return lathe(parent, name, [(0, 0), (r, 0), (r, h - e), (r - e * 0.3, h - e * 0.3), (r - e, h), (0, h)], mat, loc, rot, seg)


def circle(cx, cy, r, n=96):
    return [(cx + r * math.cos(2 * pi * i / n), cy + r * math.sin(2 * pi * i / n)) for i in range(n)]


def rrect(w, h, r, cx=0, cy=0, n=8):
    p = []
    for sx, sy, a0 in ((1, 1, 0), (-1, 1, 90), (-1, -1, 180), (1, -1, 270)):
        p += [(cx + sx * (w / 2 - r) + r * math.cos(rad(a0 + 90 * i / n)),
               cy + sy * (h / 2 - r) + r * math.sin(rad(a0 + 90 * i / n))) for i in range(n + 1)]
    return p


def sector(r0, r1, a0, a1, cx=0, cy=0, n=24):
    arc = lambda r, s, e: [(cx + r * math.cos(rad(s + (e - s) * i / n)), cy + r * math.sin(rad(s + (e - s) * i / n))) for i in range(n + 1)]
    return arc(r1, a0, a1) + arc(r0, a1, a0)


def plate(parent, name, loops, z0, z1, mat, bevel=0.03, loc=(0, 0), rot=0):
    """Extruded outline; loops after the first are holes."""
    cu = bpy.data.curves.new(name, "CURVE")
    cu.dimensions, cu.fill_mode = "2D", "BOTH"
    bevel = min(bevel, (z1 - z0) * 0.45)
    cu.extrude, cu.bevel_depth, cu.bevel_resolution, cu.offset = (z1 - z0) / 2 - bevel, bevel, 1 if EXPORT else 3, -bevel
    for lp in loops:
        s = cu.splines.new("POLY")
        s.points.add(len(lp) - 1)
        for p, (x, y) in zip(s.points, lp):
            p.co = (x, y, 0, 1)
        s.use_cyclic_u = True
    cu.materials.append(M(mat))
    return _add(bpy.data.objects.new(name, cu), parent, (*loc, (z0 + z1) / 2), (0, 0, rot))


def pipe(parent, name, pts, r, mat, res=5):
    cu = bpy.data.curves.new(name, "CURVE")
    cu.dimensions, cu.bevel_depth, cu.bevel_resolution, cu.use_fill_caps = "3D", r, res, True
    s = cu.splines.new("POLY")
    s.points.add(len(pts) - 1)
    for p, c in zip(s.points, pts):
        p.co = (*c, 1)
    s.use_smooth = True
    cu.materials.append(M(mat))
    return _add(bpy.data.objects.new(name, cu), parent)


def text(parent, body, loc, size, mat="ink", align="CENTER", rot=0):
    t = bpy.data.curves.new("Text " + body, "FONT")
    t.body, t.size, t.extrude, t.align_x, t.align_y, t.resolution_u = body, size, 0.003, align, "CENTER", 3 if EXPORT else 8
    t.materials.append(M(mat))
    return _add(bpy.data.objects.new("Text " + body, t), parent, loc, (0, 0, rot))


def wordmark(parent, w, loc, rot=0):
    """Brio's own wordmark, as a decal."""
    m = bpy.data.materials.get("Brio wordmark")
    if not m:
        m = _mat("Brio wordmark", (1, 1, 1), Roughness=0.4)
        nt = m.node_tree
        b = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
        im = nt.nodes.new("ShaderNodeTexImage")
        im.image = bpy.data.images.load(os.path.join(os.path.dirname(os.path.abspath(__file__)), "brio-wordmark.png"))
        im.image.pack()
        nt.links.new(im.outputs["Color"], b.inputs["Base Color"])
        nt.links.new(im.outputs["Alpha"], b.inputs["Alpha"])
    im = next(n for n in m.node_tree.nodes if n.type == "TEX_IMAGE").image
    x, y = w / 2, w / 2 * im.size[1] / im.size[0]
    me = bpy.data.meshes.new("Wordmark")
    me.from_pydata([(-x, -y, 0), (x, -y, 0), (x, y, 0), (-x, y, 0)], [], [(0, 1, 2, 3)])
    uv = me.uv_layers.new(name="UVMap")
    for i, c in enumerate(((0, 0), (1, 0), (1, 1), (0, 1))):
        uv.data[i].uv = c
    me.materials.append(m)
    return _add(bpy.data.objects.new("Wordmark", me), parent, loc, (0, 0, rot))


# ---------------------------------------------------------------- hardware
def screw(parent, x, y, z, r=0.17, a=0.4, mat="steel"):
    """Countersunk hex-socket cap screw in a machined seat."""
    lathe(parent, "Seat", [(r * 1.32, 0), (r * 1.32, 0.012), (r * 1.22, 0.012), (r * 1.10, -0.004), (r, -0.004)], "gunmetal", (x, y, z), seg=48)
    hexa = [(0.50 * r * math.cos(rad(60 * i) + a), 0.50 * r * math.sin(rad(60 * i) + a)) for i in range(6)]
    plate(parent, "Screw", [circle(0, 0, r, 48), hexa], 0, max(0.05, r * 0.42), mat, r * 0.12, (x, y, z)[:2]).location.z += z
    lathe(parent, "Socket", [(r * 0.55, 0.004), (0, 0.004)], "dark", (x, y, z), seg=24)


def knob(parent, name, r, h, loc, angle=0.6, body="gunmetal"):
    """Turned knob: knurled grip between two polished chamfers, dished cap, inlaid index."""
    g = group(name, parent, loc, (0, 0, angle))
    n = max(56, int(r * 72)) if not EXPORT else max(48, int(r * 40))
    gear = [((r if i % 4 in (1, 2) else r * 0.972) * math.cos(pi * i / n / 2), (r if i % 4 in (1, 2) else r * 0.972) * math.sin(pi * i / n / 2)) for i in range(4 * n)]
    lathe(g, "Shadow gap", [(r * 0.96, 0), (r * 0.96, h * 0.07), (0, h * 0.07)], "dark")
    lathe(g, "Skirt", [(0, h * 0.05), (r * 1.07, h * 0.05), (r * 1.09, h * 0.075), (r * 1.09, h * 0.13), (r * 1.03, h * 0.18), (0, h * 0.18)], "spun", seg=128)
    plate(g, "Grip", [gear], h * 0.18, h * 0.84, body, 0.02)
    lathe(g, "Chamfer", [(r * 0.985, h * 0.83), (r * 0.985, h * 0.87), (r * 0.91, h * 0.965), (r * 0.885, h * 0.975)], "steel", seg=128)
    lathe(g, "Cap", [(r * 0.89, h * 0.93), (r * 0.885, h * 0.975), (r * 0.84, h * 0.955), (r * 0.45, h * 0.925), (0, h * 0.915)], "spun", seg=128)
    rbox(g, "Index", (r * 0.045 + 0.025, r * 0.34, 0.05), (0, r * 0.64, h * 0.955), "champagne", 0.012)
    return g


SYM = {
    "play": [[(-.32, -.42), (.46, 0), (-.32, .42)]],
    "stop": [[(-.34, -.34), (.34, -.34), (.34, .34), (-.34, .34)]],
    "pause": [[(-.34, -.38), (-.1, -.38), (-.1, .38), (-.34, .38)], [(.1, -.38), (.34, -.38), (.34, .38), (.1, .38)]],
    "ff": [[(-.55, -.36), (.02, 0), (-.55, .36)], [(.02, -.36), (.6, 0), (.02, .36)]],
    "rew": [[(.55, -.36), (.55, .36), (-.02, 0)], [(-.02, -.36), (-.02, .36), (-.6, 0)]],
    "rec": [circle(0, 0, .34, 32)],
}


def key(parent, name, w, h, d, loc, sym, mat="satin"):
    g = group(name, parent, loc)
    rbox(g, "Key", (w, h, d), (0, 0, d / 2), mat, min(0.11, h * 0.08), seg=5)
    plate(parent, "Key well", [rrect(w + 0.14, h + 0.14, 0.14), rrect(w + 0.03, h + 0.03, 0.10)], loc[2] + 0.04, loc[2] + 0.075, "gunmetal", 0.012, loc[:2])
    for lp in SYM[sym]:
        s = min(w, h) * 0.52
        plate(g, "Symbol", [[(x * s, y * s) for x, y in lp]], d - 0.005, d + 0.012, "champagne" if sym == "rec" else "ink", 0.001)
    return g


def meter(parent, name, w, h, loc, tag="L"):
    """A lamp-lit VU meter; the needle is its own part, resting at +48 degrees (left)."""
    g = group(name, parent, loc, part=False)
    plate(g, "Bezel", [rrect(w + 0.5, h + 0.5, 0.35), rrect(w, h, 0.18)], -0.05, 0.28, "gunmetal", 0.09)
    plate(g, "Bezel line", [rrect(w + 0.06, h + 0.06, 0.2), rrect(w - 0.02, h - 0.02, 0.17)], 0.02, 0.22, "champagne", 0.015)
    plate(g, "Mask", [rrect(w + 0.1, h + 0.1, 0.2), rrect(w - 0.26, h - 0.26, 0.14)], -0.46, -0.34, "satin", 0.02)
    plate(g, "Face", [rrect(w, h, 0.18)], -0.6, -0.5, "face", 0.01)
    py, R = -h * 0.60, h * 0.93
    P = lambda a, q: (q * math.cos(rad(a)), py + q * math.sin(rad(a)))
    plate(g, "Arc", [sector(R, R + h * 0.012, 68, 132, 0, py)], -0.5, -0.494, "dark", 0.001)
    plate(g, "Red zone", [sector(R, R + h * 0.034, 48, 68, 0, py)], -0.5, -0.492, "red", 0.001)
    for a, lbl in ((132, "20"), (119, "10"), (109, "7"), (100, "5"), (89, "3"), (79, "1"), (68, "0"), (58, "2"), (48, "3")):
        ink = "red" if a < 68 else "dark"
        rbox(g, "Tick", (h * 0.07, h * 0.012, 0.006), (*P(a, R + h * 0.036), -0.492), ink, 0, (0, 0, rad(a)))
        text(g, lbl, (*P(a, R + h * 0.115), -0.492), h * 0.062, ink, rot=rad(a - 90))
    for a in (126, 114, 104.5, 94.5, 84, 73.5, 63, 53):
        rbox(g, "Tick", (h * 0.04, h * 0.008, 0.006), (*P(a, R + h * 0.022), -0.492), "red" if a < 68 else "dark", 0, (0, 0, rad(a)))
    text(g, "VU", (0, -h * 0.13, -0.492), h * 0.13, "dark")
    text(g, tag, (-w * 0.40, -h * 0.30, -0.492), h * 0.075, "dark")
    n = group("Needle_" + name, g, (0, py, -0.36), (0, 0, rad(46)))
    mesh(n, "Needle", [(-0.022, R * 0.30, 0), (0.022, R * 0.30, 0), (0.008, R * 1.05, 0), (-0.008, R * 1.05, 0),
                       (-0.022, R * 0.30, 0.02), (0.022, R * 0.30, 0.02), (0.008, R * 1.05, 0.02), (-0.008, R * 1.05, 0.02)],
         [(3, 2, 1, 0), (4, 5, 6, 7), (0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7)], "dark", sharp=0)
    plate(g, "Hood", [rrect(w, h * 0.13, 0.03, 0, -h * 0.435)], -0.42, -0.22, "satin", 0.03)
    plate(g, "Meter glass", [rrect(w - 0.02, h - 0.02, 0.17)], 0.05, 0.10, "clear", 0.02)
    return n


def foot(parent, x, y, r=1.8, h=1.2, z=0):
    lathe(parent, "Foot", [(0, z), (r, z), (r, z - h * 0.6), (r * 0.94, z - h * 0.66), (0, z - h * 0.66)], "spun", (x, y, 0), seg=64)
    lathe(parent, "Pad", [(r * 0.86, z - h * 0.6), (r * 0.86, z - h), (0, z - h)], "rubber", (x, y, 0), seg=48)


def belt(circles):
    """Points of a tape running round (x, y, r) guides, kept on its outside, anticlockwise."""
    ns = []
    for (x1, y1, r1), (x2, y2, r2) in zip(circles, circles[1:]):
        d = Vector((x2 - x1, y2 - y1)); L = d.length; d /= L
        s = (r1 - r2) / L
        ns.append(Vector((d.y, -d.x)) * math.sqrt(1 - s * s) + d * s)
    pts = [Vector(circles[0][:2]) + ns[0] * circles[0][2]]
    for i, (x, y, r) in enumerate(circles[1:-1]):
        a, b = (math.atan2(n.y, n.x) for n in (ns[i], ns[i + 1]))
        b = a + (b - a + pi) % (2 * pi) - pi
        pts += [Vector((x + r * math.cos(a + (b - a) * k / 12), y + r * math.sin(a + (b - a) * k / 12))) for k in range(13)]
    return pts + [Vector(circles[-1][:2]) + ns[-1] * circles[-1][2]]


def ribbon(parent, name, pts, z0, z1, t=0.014):
    o = mesh(parent, name, [(p.x, p.y, z) for p in pts for z in (z0, z1)],
             [(2 * i, 2 * i + 1, 2 * i + 3, 2 * i + 2) for i in range(len(pts) - 1)], "tape", sharp=0)
    o.modifiers.new("Thickness", "SOLIDIFY").thickness = t
    return o


def cassette(parent, tag="", loc=(0, 0, 0), full=True):
    """The Brio cassette, 10 x 6.4 x 1.2 cm. full=False leaves out what a deck window hides."""
    c = group("Cassette" + tag, parent, loc)
    HX, HY = 2.125, 0.35
    hubs = [circle(s * HX, HY, 0.56, 64) for s in (-1, 1)]
    caps = [circle(s * 1.25, -2.42, 0.17, 32) for s in (-1, 1)] + [circle(s * 2.45, -2.35, 0.12, 32) for s in (-1, 1)]
    outer = rrect(10, 6.4, 0.38)

    def wall(w, h, r, gap):
        p = rrect(w, h, r); k = len(p) // 4
        return [(gap, -h / 2)] + p[3 * k:] + p[:3 * k] + [(-gap, -h / 2)]
    C = wall(10, 6.4, 0.38, 2.6) + wall(9.68, 6.08, 0.25, 2.6)[::-1]
    bosses = [(-4.5, 2.72), (4.5, 2.72), (-4.5, -2.72), (4.5, -2.72), (0, -1.45)]
    for side, s in (("Front", 1), ("Back", -1)):
        g = group(f"Shell{side}{tag}", c)
        z = lambda a, b: (a, b) if s > 0 else (-b, -a)
        plate(g, "Panel", [outer] + hubs + caps, *z(0.505, 0.6), "clear", 0.035)
        plate(g, "Wall", [C], *z(0.004, 0.50), "clear", 0.02)
        plate(g, "Head block", [[(-3.35, -3.12), (3.35, -3.12), (3.02, -1.86), (-3.02, -1.86)]] + caps, *z(0.604, 0.77), "clear", 0.04)
        plate(g, "Grip ledge", [rrect(8.2, 0.08, 0.035, 0, 2.05)], *z(0.603, 0.635), "clear", 0.012)
        for x, y in bosses:
            plate(g, "Boss", [circle(x, y, 0.24, 40), circle(x, y, 0.09, 24)], *z(0.01, 0.5), "clear", 0.015)
            if s > 0:
                screw(g, x, y, 0.603, 0.16, x + y)
                disc(g, "Shaft", 0.075, 0.95, "steel", (x, y, -0.36), 0.02, 24)
        if s < 0:  # smoked slip sheet: gives the clear shell something dark to sit against
            plate(g, "Slip sheet", [rrect(9.5, 5.9, 0.2)] + hubs + [circle(x, y, 0.27, 32) for x, y in bosses], -0.485, -0.465, "smoked", 0.004)
    f = bpy.data.objects[f"ShellFront{tag}"]
    lb = group("Label" + tag, f, (0, 2.66, 0.603))
    plate(lb, "Label plate", [rrect(7.3, 0.66, 0.1)], 0, 0.03, "graphite", 0.01)
    plate(lb, "Label trim", [rrect(7.3, 0.66, 0.1), rrect(7.22, 0.58, 0.07)], 0.028, 0.045, "champagne", 0.005)
    wordmark(lb, 1.12, (-2.85, 0, 0.034))
    text(lb, "A", (3.3, 0, 0.034), 0.34)
    text(lb, "60 min", (2.55, 0, 0.034), 0.2)
    for i in range(11):
        rbox(f, "Scale", (0.018, 0.2 if i % 5 == 0 else 0.11, 0.006), (-1.0 + 0.2 * i, -0.72, 0.604), "ink", 0)

    PACK = {-1: 1.94, 1: 1.36}
    for s, side in ((-1, "L"), (1, "R")):
        r = group(f"Reel_{side}{tag}", c, (s * HX, HY, 0), (0, 0, rad(12 if s < 0 else -25)))
        lathe(r, "Hub", [(0.52, -0.42), (1.02, -0.42), (1.06, -0.36), (1.06, 0.36), (1.02, 0.42), (0.80, 0.42), (0.76, 0.46), (0.56, 0.46), (0.52, 0.42), (0.52, -0.42)], "champagne", seg=96)
        for i in range(6):
            a = rad(60 * i)
            rbox(r, "Tooth", (0.24, 0.10, 0.70), (0.42 * math.cos(a), 0.42 * math.sin(a), 0), "champagne", 0.02, (0, 0, a), 2)
        prof = [(1.06, -0.31)] + [(PACK[s], -0.31), (PACK[s], 0.31)]
        k = 22  # winding ridges
        for i in range(k):
            q = PACK[s] - (PACK[s] - 1.08) * (i + 0.5) / k
            prof.append((q, 0.31 - (0.006 if i % 2 else 0)))
        lathe(r, "Tape pack", prof + [(1.06, 0.31)], "tape", seg=128)
        cut = [sector(1.24, 1.86, a, a + 88) for a in (16, 136, 256)]
        for z0 in ((0.33, -0.365) if full else (0.33,)):
            plate(r, "Flange", [circle(0, 0, 2.06, 128), circle(0, 0, 1.075)] + cut, z0, z0 + 0.035, "spun", 0.01)
    if full:
        m = group("Mechanism" + tag, c)
        RX, RY, RR = 3.95, -2.42, 0.25
        pts = belt([(-HX, HY, PACK[-1]), (-RX, RY, RR), (RX, RY, RR), (HX, HY, PACK[1])])
        ribbon(m, "Tape run", pts, -0.3, 0.3)
        for s in (-1, 1):
            lathe(m, "Roller", [(0.08, -0.42), (0.29, -0.42), (0.29, -0.35), (0.235, -0.33), (0.235, 0.33), (0.29, 0.35), (0.29, 0.42), (0.08, 0.42)], "steel", (s * RX, RY, 0), seg=48)
            disc(m, "Pin", 0.075, 0.94, "champagne", (s * RX, RY, -0.47), 0.02, 24)
        rbox(m, "Shield", (1.5, 0.05, 0.66), (0, -2.02, 0), "platinum", 0.015)
        pipe_pts = [(-0.95 + 1.9 * i / 16, -2.30 - 0.16 * math.sin(pi * i / 16), 0) for i in range(17)]
        sp = mesh(m, "Pressure spring", [(x, y, z) for x, y, _ in pipe_pts for z in (-0.22, 0.22)], [(2 * i, 2 * i + 1, 2 * i + 3, 2 * i + 2) for i in range(16)], "champagne", sharp=60)
        sp.modifiers.new("Thickness", "SOLIDIFY").thickness = 0.03
        rbox(m, "Pressure pad", (0.46, 0.15, 0.36), (0, -2.55, 0), "felt", 0.03)
    return c


# ---------------------------------------------------------------- studio, output
def new_scene(name):
    global sc
    for o in list(bpy.data.objects):
        bpy.data.objects.remove(o)
    sc = bpy.context.scene
    sc.name = name
    w = bpy.data.worlds.new("Studio")
    if w.node_tree is None:
        w.use_nodes = True
    bg = next(n for n in w.node_tree.nodes if n.type == "BACKGROUND")
    bg.inputs[0].default_value, bg.inputs[1].default_value = (0.62, 0.66, 0.74, 1), 0.07
    sc.world = w
    return sc


def aim(o, t):
    o.rotation_euler = (Vector(t) - o.location).to_track_quat("-Z", "Y").to_euler()


def area(name, loc, target, w, h, power, color=(1, 1, 1), soft=True):
    """A softbox: brightest in the middle and falling away to its edges, so metal shows a gradient, not a white slab."""
    l = bpy.data.lights.new(name, "AREA")
    l.shape, l.size, l.size_y, l.energy, l.color = "RECTANGLE", w, h, power, color
    if soft:
        if l.node_tree is None:
            l.use_nodes = True
        nt = l.node_tree; add, link = _nodes(nt)
        e = next(n for n in nt.nodes if n.type == "EMISSION")
        x = add("SeparateXYZ"); link(add("NewGeometry").outputs["Parametric"], x.inputs[0])
        def bell(sock):  # 4u(1-u): 0 at the edges, 1 in the middle
            i, a, b = add("Math", operation="SUBTRACT", _0=1.0), add("Math", operation="MULTIPLY"), add("Math", operation="MULTIPLY", _1=4.0)
            link(sock, i.inputs[1]); link(sock, a.inputs[0]); link(i.outputs[0], a.inputs[1]); link(a.outputs[0], b.inputs[0])
            return b.outputs[0]
        m = add("Math", operation="MULTIPLY"); link(bell(x.outputs[0]), m.inputs[0]); link(bell(x.outputs[1]), m.inputs[1])
        g = add("Math", operation="MULTIPLY_ADD", _1=2.0, _2=0.08); link(m.outputs[0], g.inputs[0]); link(g.outputs[0], e.inputs["Strength"])
    o = _add(bpy.data.objects.new(name, l), None, loc)
    o.visible_transmission = False  # reflected in glass, never seen through it
    aim(o, target)
    return o


def lamp(parent, loc, rot, w, h, power, color=(1, 0.70, 0.42)):
    """A small working light built into a machine."""
    if EXPORT:
        return
    l = bpy.data.lights.new("Lamp", "AREA")
    l.shape, l.size, l.size_y, l.energy, l.color = "RECTANGLE", w, h, power, color
    o = _add(bpy.data.objects.new("Lamp", l), parent, loc, rot)
    o.visible_camera = o.visible_transmission = o.visible_glossy = False


def lights(k=1.0, rims=None):
    """Studio level for this moment of a sequence: k for the softboxes, rims for the two edge lights."""
    for o in sc.objects:
        if o.name.startswith("Softbox"):
            base = o.data.get("base") or o.data.energy
            o.data["base"] = base
            o.data.energy = base * (rims if rims is not None and o.name[-1] in "34" else k)


# Softboxes per machine: position and size in subject widths, power, colour. First is the key, then fills and rims.
WARM, SOFT, COOL = (1, 0.80, 0.58), (1, 0.975, 0.945), (0.80, 0.89, 1)
RIG = {
    "front": [((0.1, 0.25, 1.35), 1.9, 0.7, 26, SOFT), ((-1.25, -1.5, 0.95), 0.45, 1.9, 30, SOFT),
              ((-1.45, 0.75, 0.35), 0.18, 1.5, 24, WARM), ((1.5, 0.45, 0.6), 0.22, 1.6, 26, COOL),
              ((0.75, -2.2, 0.45), 0.35, 1.1, 17, SOFT)],
    "clear": [((0, 0.9, 1.1), 2.2, 0.8, 24, SOFT), ((-1.3, -1.2, 0.9), 0.5, 1.8, 20, SOFT),
              ((-1.35, 0.9, 0.0), 0.22, 1.7, 30, WARM), ((1.4, 0.7, 0.4), 0.22, 1.8, 30, COOL),
              ((0, 1.5, -0.7), 1.6, 0.5, 12, SOFT), ((0.7, -1.9, 0.5), 0.8, 0.5, 7, SOFT)],
    "top": [((-0.2, 0.95, 1.25), 1.8, 0.6, 34, SOFT), ((-1.4, -0.3, 0.8), 0.35, 1.7, 22, SOFT),
            ((-1.3, 1.0, 0.3), 0.18, 1.4, 20, WARM), ((1.5, 0.3, 0.55), 0.22, 1.6, 24, COOL),
            ((0.4, -1.9, 0.6), 1.2, 0.4, 13, SOFT)],
}


def studio(S, target, floor=None, k=1.0, rig="front"):
    """Dark hi-fi studio scaled to a subject S cm wide."""
    for i, (v, w, h, power, color) in enumerate(RIG[rig]):
        loc = tuple(target[j] + v[j] * S for j in range(3))
        area(f"Softbox {i + 1}", loc, target, w * S, h * S, power * S * S * k, color)
    if floor is not None:
        fl = mesh(None, "Shadow catcher", [(-6 * S, -6 * S, floor), (6 * S, -6 * S, floor), (6 * S, 6 * S, floor), (-6 * S, 6 * S, floor)], [(0, 1, 2, 3)], "satin", sharp=0)
        fl.is_shadow_catcher = True


def camera(target, az, el, dist, lens=80, cam=None):
    """az 0 looks at the front; positive walks to the right."""
    if cam is None:
        cam = _add(bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera")), None)
        sc.camera = cam
    cam.data.lens, cam.data.clip_end = lens, 5000
    a, e = rad(az), rad(el)
    cam.location = Vector(target) + dist * Vector((math.sin(a) * math.cos(e), -math.cos(a) * math.cos(e), math.sin(e)))
    aim(cam, target)
    return cam


def gpu(samples, w, h, transparent=True):
    p = bpy.context.preferences.addons["cycles"].preferences
    p.compute_device_type = "OPTIX"
    devs = p.get_devices_for_type("OPTIX")
    for d in devs:
        d.use = d.type == "OPTIX"
    assert any(d.use for d in devs), "OptiX device missing"
    sc.render.engine = "CYCLES"
    c, r = sc.cycles, sc.render
    c.device, c.samples, c.use_denoising, c.denoiser = "GPU", samples, True, "OPTIX"
    c.max_bounces = c.transmission_bounces = 20
    c.glossy_bounces, c.transparent_max_bounces = 8, 24
    c.denoising_input_passes, c.denoising_prefilter = "RGB_ALBEDO_NORMAL", "ACCURATE"
    c.sample_clamp_indirect, c.blur_glossy = 8, 0.3
    c.caustics_reflective = c.caustics_refractive = False
    r.film_transparent, c.film_transparent_glass = transparent, transparent
    r.use_persistent_data = True
    c.use_adaptive_sampling, c.adaptive_threshold = True, 0.02
    r.resolution_x, r.resolution_y, r.resolution_percentage = w, h, 100
    r.image_settings.file_format, r.image_settings.color_mode = "PNG", "RGBA" if transparent else "RGB"
    try:
        sc.view_settings.look = "AgX - Medium High Contrast"
    except TypeError:
        pass


def still(path, samples=128, w=1600, h=1000, transparent=True):
    gpu(samples, w, h, transparent)
    sc.render.filepath = path
    bpy.ops.render.render(write_still=True)


def bake(pose, n):
    """Keys every moving object for pose(t), t 0..1, so the .blend holds the real animation."""
    sc.frame_start, sc.frame_end = 1, n
    movers = [o for o in sc.objects if o.get("part") or o.type == "CAMERA"]
    for i in range(n):
        pose(i / (n - 1))
        for o in movers:
            o.keyframe_insert("location", frame=i + 1)
            o.keyframe_insert("rotation_euler", frame=i + 1)
        for o in sc.objects:
            if o.name.startswith("Softbox"):
                o.data.keyframe_insert("energy", frame=i + 1)


def export_glb(root, path):
    """One mesh per movable part, each keeping its materials, so parts stay separate on the web."""
    bpy.context.view_layer.update()
    dg = bpy.context.evaluated_depsgraph_get()
    buckets = {}
    for o in list(sc.objects):
        if o.type not in {"MESH", "CURVE", "FONT"} or o.name.startswith("Shadow catcher"):
            continue
        p = o.parent
        while p and not p.get("part"):
            p = p.parent
        if p:
            buckets.setdefault(p, []).append(o)
    made, col = [], bpy.data.collections.new("Export")
    sc.collection.children.link(col)
    twins = {}
    parts = [o for o in sc.objects if o.get("part")]
    for p in parts:
        t = bpy.data.objects.new(p.name + "#", None)
        col.objects.link(t); twins[p] = t
    for p in parts:
        q = p.parent
        while q and not q.get("part"):
            q = q.parent
        t = twins[p]
        if q:
            t.parent, t.matrix_local = twins[q], q.matrix_world.inverted() @ p.matrix_world
        else:
            t.matrix_world = p.matrix_world
        made.append(t)
    tris = 0
    for p, objs in buckets.items():
        verts, faces, mats, idx, uvs = [], [], [], [], []
        for o in objs:
            me = bpy.data.meshes.new_from_object(o.evaluated_get(dg), depsgraph=dg)
            mx, base = p.matrix_world.inverted() @ o.matrix_world, len(verts)
            verts += [tuple(mx @ v.co) for v in me.vertices]
            lay = me.uv_layers.active
            keep = me.materials and me.materials[0] and me.materials[0].name == "Brio wordmark"
            for f in me.polygons:
                faces.append([base + i for i in f.vertices])
                m = me.materials[f.material_index]
                if m not in mats:
                    mats.append(m)
                idx.append(mats.index(m))
                uvs += [tuple(lay.data[l].uv) if keep and lay else (0, 0) for l in f.loop_indices]
            bpy.data.meshes.remove(me)
        me = bpy.data.meshes.new(p.name + "_mesh")
        me.from_pydata(verts, [], faces)
        for m in mats:
            me.materials.append(m)
        me.polygons.foreach_set("material_index", idx)
        if any(m.name == "Brio wordmark" for m in mats):
            u = me.uv_layers.new(name="UVMap")
            u.data.foreach_set("uv", [c for uv in uvs for c in uv])
        import bmesh
        bm = bmesh.new(); bm.from_mesh(me)
        bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=0.0008)
        bm.to_mesh(me); bm.free()
        me.shade_smooth(); me.set_sharp_from_angle(angle=rad(32))
        me.calc_loop_triangles(); tris += len(me.loop_triangles)
        o = bpy.data.objects.new(p.name + "_mesh", me)
        col.objects.link(o); o.parent = twins[p]
        made.append(o)
    for o in sc.objects:
        o.select_set(False)
    for o in made:
        o.name = o.name.replace("#", "_")
        o.select_set(True)
    bpy.ops.export_scene.gltf(filepath=path, export_format="GLB", use_selection=True, export_apply=False,
                              export_animations=False, export_yup=True, export_tangents=False)
    print("GLB", os.path.basename(path), "triangles", tris, "bytes", os.path.getsize(path))


def run(name, build, pose, S, target, floor, n, closeups=(), light=1.0, w=2560, h=1600, rig="front", spin=None):
    """CLI: blender -b --factory-startup --python <model>.py -- draft|final|export [t ...]"""
    args = sys.argv[sys.argv.index("--") + 1:]
    new_scene(name)
    root = build()
    out = os.path.join(ROOT, "blender", "renders", name)
    os.makedirs(out, exist_ok=True)
    if args[0] == "export":
        pose(None)
        export_glb(root, os.path.join(out, name + ".glb"))
        return
    studio(S, target, floor, light, rig)
    camera(target, 0, 10, S * 3)
    if args[0] == "draft":
        for t in (args[1:] or ["0", "0.5", "1"]):
            pose(float(t))
            still(os.path.join(out, f"draft_{t}.png"), 64, 1600, 1000)
        return
    if args[0] == "spin":  # the loop shown while the song plays
        spin(out)
        return
    if args[0] == "frame":  # one frame at final quality
        pose(float(args[1]))
        still(os.path.join(out, f"frame_{args[1]}.png"), 128, w, h)
        return
    if args[0] == "closeups" or args[0] == "final":
        for cname, t, az, el, dist, tgt, lens in closeups:
            pose(t); camera(tgt, az, el, dist, lens, sc.camera)
            sc.camera.data.dof.use_dof = True
            sc.camera.data.dof.focus_distance, sc.camera.data.dof.aperture_fstop = dist, 0.9
            still(os.path.join(out, cname + ".png"), *((64, 1600, 1000) if args[-1] == "quick" else (512, 3840, 2400)))
        sc.camera.data.dof.use_dof = False
    if args[0] == "final":
        bake(pose, n)
        gpu(128, w, h)
        sc.render.filepath = os.path.join(out, "f_")
        os.makedirs(os.path.join(ROOT, "blender", "source"), exist_ok=True)
        sc.frame_set(1)
        bpy.ops.wm.save_as_mainfile(filepath=os.path.join(ROOT, "blender", "source", name + ".blend"))
        bpy.ops.render.render(animation=True)


def ease(t, a=0.0, b=1.0):
    t = max(0.0, min(1.0, (t - a) / (b - a)))
    return t * t * (3 - 2 * t)


def eye(target, az, el, dist):
    """The camera's world matrix for a look()."""
    a, e = rad(az), rad(el)
    d = Vector((math.sin(a) * math.cos(e), -math.cos(a) * math.cos(e), math.sin(e)))
    return Matrix.LocRotScale(Vector(target) + dist * d, (-d).to_track_quat("-Z", "Y"), None)


# Where the cassette's own sequence ends, seen from the camera; the deck's sequence starts from the same picture.
HANDOVER = eye((0, 0, 0), -16, 7, 40).inverted() @ Matrix.Rotation(rad(90), 4, "X")
REELS = (rad(12 + 300), rad(-25 + 380))


def part(name):
    return bpy.data.objects[name]


def look(target, az, el, dist, lens=80):
    """Moves the scene camera, if there is one (an export has none)."""
    if bpy.context.scene.camera:
        camera(target, az, el, dist, lens, bpy.context.scene.camera)
