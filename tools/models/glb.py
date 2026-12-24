"""Minimal procedural mesh toolkit with a GLB writer. Colors live in vertices, so models need no textures."""

import json
import struct

import numpy as np

rng = np.random.default_rng(7)
MATERIALS = {"matte": 0.9, "satin": 0.5, "gloss": 0.18}


def rgb(hex_color, jitter=0.0):
    c = np.array([int(hex_color[i : i + 2], 16) for i in (1, 3, 5)]) / 255
    c = np.clip(c + rng.uniform(-jitter, jitter), 0, 1)
    return np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)  # sRGB to linear


class Mesh:
    def __init__(self, v, f, color="#ffffff", mat="satin", jitter=0.0):
        self.v, self.f, self.mat = np.asarray(v, float), np.asarray(f, int), mat
        self.c = np.tile(rgb(color, jitter), (len(self.v), 1))

    def move(self, x=0, y=0, z=0):
        self.v = self.v + [x, y, z]
        return self

    def scale(self, x, y=None, z=None):
        self.v = self.v * [x, x if y is None else y, x if z is None else z]
        return self

    def rot(self, x=0, y=0, z=0):
        for axis, a in enumerate(np.radians([x, y, z])):
            i, j = [(1, 2), (2, 0), (0, 1)][axis]
            v = self.v.copy()
            v[:, i] = self.v[:, i] * np.cos(a) - self.v[:, j] * np.sin(a)
            v[:, j] = self.v[:, i] * np.sin(a) + self.v[:, j] * np.cos(a)
            self.v = v
        return self

    def noise(self, amount, freq=3.0):
        """Smooth displacement that makes primitives look organic."""
        p = rng.uniform(0, 6.28, (3, 3))
        d = sum(np.sin(self.v @ (rng.normal(size=(3, 3)) * freq * (k + 1)) + p[k]) / (k + 1) for k in range(3))
        self.v = self.v + amount * d
        return self

    def tint(self, hex_color, weight):
        """Blend to another color; weight is a function of the vertices returning 0..1."""
        w = np.clip(weight(self.v), 0, 1)[:, None]
        self.c = self.c * (1 - w) + rgb(hex_color) * w
        return self


def lathe(profile, seg=48, closed=False, **kw):
    """Revolve (radius, height) points around the Y axis."""
    p = np.asarray(profile, float)
    a = np.linspace(0, 2 * np.pi, seg, endpoint=False)
    v = np.stack([np.outer(p[:, 0], np.cos(a)), np.repeat(p[:, 1:2], seg, 1), np.outer(p[:, 0], np.sin(a))], -1)
    return Mesh(v.reshape(-1, 3), grid(len(p), seg, closed, True), **kw)


def grid(rows, cols, wrap_rows, wrap_cols):
    f = []
    for i in range(rows if wrap_rows else rows - 1):
        for j in range(cols if wrap_cols else cols - 1):
            a, b = i * cols + j, i * cols + (j + 1) % cols
            c, d = ((i + 1) % rows) * cols + j, ((i + 1) % rows) * cols + (j + 1) % cols
            f += [[a, c, b], [b, c, d]]
    return f


def sphere(r=1.0, seg=20, rings=12, **kw):
    t = np.linspace(-np.pi / 2, np.pi / 2, rings)
    return lathe(np.stack([np.maximum(np.cos(t), 1e-4), np.sin(t)], 1) * r, seg, **kw)


def disc(r, h, bevel=0.03, seg=32, **kw):
    """Cylinder with a rounded edge, centered on the origin."""
    b = min(bevel, h / 2, r / 2)
    t = np.linspace(-np.pi / 2, 0, 4)
    low = np.stack([r - b + b * np.cos(t), -h / 2 + b + b * np.sin(t)], 1)
    top = np.stack([low[::-1, 0], -low[::-1, 1]], 1)
    return lathe(np.vstack([[1e-4, -h / 2], low, top, [1e-4, h / 2]]), seg, **kw)


def torus(r, t, seg=28, sides=10, **kw):
    a = np.linspace(0, 2 * np.pi, sides, endpoint=False)
    return lathe(np.stack([r + t * np.cos(a), t * np.sin(a)], 1), seg, closed=True, **kw)


def tube(path, radius, sides=8, **kw):
    """Sweep a circle along a path; radius may vary along it."""
    p = np.asarray(path, float)
    r = np.broadcast_to(radius, len(p))
    t = np.gradient(p, axis=0)
    t /= np.linalg.norm(t, axis=1, keepdims=True) + 1e-9
    up = np.tile([0.13, 0.98, 0.11], (len(p), 1))
    n = np.cross(t, up)
    n /= np.linalg.norm(n, axis=1, keepdims=True) + 1e-9
    b = np.cross(t, n)
    a = np.linspace(0, 2 * np.pi, sides, endpoint=False)
    v = p[:, None] + r[:, None, None] * (n[:, None] * np.cos(a)[:, None] + b[:, None] * np.sin(a)[:, None])
    caps = [p[:1], p[-1:]]
    f = grid(len(p), sides, False, True)
    k = len(p) * sides
    f = [[x, z, y] for x, y, z in f]
    f += [[k, (j + 1) % sides, j] for j in range(sides)]
    f += [[k + 1, k - sides + j, k - sides + (j + 1) % sides] for j in range(sides)]
    f = [[x, z, y] for x, y, z in f]
    return Mesh(np.vstack([v.reshape(-1, 3), *caps]), f, **kw)


def box(x, y, z, bevel=0.15, n=6, **kw):
    """Rounded box, built by pushing a dense cube towards a superellipsoid."""
    u = np.linspace(-1, 1, n)
    verts, faces = [], []
    for axis in range(3):
        for sign in (-1, 1):
            a, b = np.meshgrid(u, u, indexing="ij")
            p = np.zeros((n * n, 3))
            p[:, axis], p[:, (axis + 1) % 3], p[:, (axis + 2) % 3] = sign, a.ravel(), b.ravel()
            g = np.array(grid(n, n, False, False)) + len(verts) * n * n
            faces.append(g[:, ::-1] if sign > 0 else g)
            verts.append(p)
    v = np.vstack(verts)
    inner = np.clip(v, -1 + bevel, 1 - bevel)
    d = v - inner
    v = inner + d / np.maximum(np.linalg.norm(d, axis=1, keepdims=True), 1e-9) * bevel
    return Mesh(v * np.array([x, y, z]) / 2, np.vstack(faces), **kw)


def wedge(r, h, angle, seg=14, **kw):
    a = np.radians(np.linspace(-angle / 2, angle / 2, seg))
    rim = np.stack([r * np.cos(a), np.zeros(seg), r * np.sin(a)], 1)
    ring = np.vstack([[0, 0, 0], rim])
    n = len(ring)
    f = [[0, i, i + 1] for i in range(1, n - 1)] + [[n, n + i + 1, n + i] for i in range(1, n - 1)]
    for i in range(n):
        j = (i + 1) % n
        f += [[i, n + j, j], [i, n + i, n + j]]
    return Mesh(np.vstack([ring, ring + [0, h, 0]]), f, **kw)


def normals(v, f, crease=0.55):
    """Smooth normals that keep hard edges: faces only share a corner when they point the same way."""
    tri = v[f]
    fn = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    unit = fn / (np.linalg.norm(fn, axis=1, keepdims=True) + 1e-12)
    _, weld = np.unique(np.round(v, 5), axis=0, return_inverse=True)
    corner = weld.reshape(-1)[f].ravel()
    face = np.repeat(np.arange(len(f)), 3)
    order = np.argsort(corner, kind="stable")
    out = np.zeros((len(corner), 3))
    starts = np.flatnonzero(np.r_[True, np.diff(corner[order]) > 0, True])
    for a, b in zip(starts[:-1], starts[1:]):
        idx = order[a:b]
        fs = face[idx]
        mask = (unit[fs] @ unit[fs].T) > crease
        out[idx] = mask @ fn[fs]
    return out / (np.linalg.norm(out, axis=1, keepdims=True) + 1e-12)


class Node:
    def __init__(self, name, parts=(), at=(0, 0, 0), children=()):
        self.name, self.parts, self.at, self.children = name, list(parts), at, list(children)


def write(path, root, animations=None):
    """animations: {name: (times, {node: {"rotation" | "translation" | "scale": values}})}"""
    blob, views, accessors, meshes, nodes = bytearray(), [], [], [], []
    names = list(MATERIALS)

    def accessor(data, ctype, kind, target=None, bounds=False):
        while len(blob) % 4:
            blob.append(0)
        views.append({"buffer": 0, "byteOffset": len(blob), "byteLength": data.nbytes} | ({"target": target} if target else {}))
        blob.extend(data.tobytes())
        entry = {"bufferView": len(views) - 1, "componentType": ctype, "count": len(data), "type": kind}
        if bounds:
            flat = data.reshape(len(data), -1)
            entry |= {"min": flat.min(0).tolist(), "max": flat.max(0).tolist()}
        accessors.append(entry)
        return len(accessors) - 1

    def add(node):
        entry = {"name": node.name, "translation": [float(x) for x in node.at]}
        prims = []
        for mat in names:
            group = [m for m in node.parts if m.mat == mat]
            if not group:
                continue
            off = np.cumsum([0] + [len(m.v) for m in group])
            v = np.vstack([m.v for m in group])
            f = np.vstack([m.f + o for m, o in zip(group, off)])
            c = np.vstack([m.c for m in group])
            tri = v[f]
            keep = np.linalg.norm(np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0]), axis=1) > 1e-10
            f = f[keep]
            corners = np.hstack([v[f.ravel()], normals(v, f), c[f.ravel()]]).astype(np.float32)
            packed, index = np.unique(np.round(corners, 4), axis=0, return_inverse=True)
            color = np.ones((len(packed), 4), np.uint8) * 255
            color[:, :3] = np.round(np.clip(packed[:, 6:], 0, 1) * 255)
            prims.append({
                "attributes": {
                    "POSITION": accessor(packed[:, :3].copy(), 5126, "VEC3", 34962, True),
                    "NORMAL": accessor(packed[:, 3:6].copy(), 5126, "VEC3", 34962),
                    "COLOR_0": accessor(color, 5121, "VEC4", 34962),
                },
                "indices": accessor(index.reshape(-1).astype(np.uint32), 5125, "SCALAR", 34963),
                "material": names.index(mat),
            })
            accessors[prims[-1]["attributes"]["COLOR_0"]]["normalized"] = True
        if prims:
            meshes.append({"primitives": prims})
            entry["mesh"] = len(meshes) - 1
        nodes.append(entry)
        me = len(nodes) - 1
        if node.children:
            entry["children"] = [add(child) for child in node.children]
        return me

    root_index = add(root)
    clips = []
    for name, (times, tracks) in (animations or {}).items():
        t = accessor(np.asarray(times, np.float32), 5126, "SCALAR", bounds=True)
        samplers, channels = [], []
        for node, props in tracks.items():
            target = next(i for i, n in enumerate(nodes) if n["name"] == node)
            for prop, values in props.items():
                kind = "VEC4" if prop == "rotation" else "VEC3"
                samplers.append({"input": t, "output": accessor(np.asarray(values, np.float32), 5126, kind), "interpolation": "LINEAR"})
                channels.append({"sampler": len(samplers) - 1, "target": {"node": target, "path": prop}})
        clips.append({"name": name, "samplers": samplers, "channels": channels})

    doc = {
        "asset": {"version": "2.0", "generator": "Cookora tools/models"},
        "scene": 0, "scenes": [{"nodes": [root_index]}], "nodes": nodes, "meshes": meshes,
        "materials": [{"name": n, "pbrMetallicRoughness": {"metallicFactor": 0, "roughnessFactor": r}} for n, r in MATERIALS.items()],
        "accessors": accessors, "bufferViews": views, "buffers": [{"byteLength": len(blob)}],
    }
    if clips:
        doc["animations"] = clips
    text = json.dumps(doc, separators=(",", ":")).encode()
    text += b" " * (-len(text) % 4)
    blob += b"\0" * (-len(blob) % 4)
    with open(path, "wb") as out:
        out.write(struct.pack("<4sII", b"glTF", 2, 28 + len(text) + len(blob)))
        out.write(struct.pack("<I4s", len(text), b"JSON") + text)
        out.write(struct.pack("<I4s", len(blob), b"BIN\0") + blob)
