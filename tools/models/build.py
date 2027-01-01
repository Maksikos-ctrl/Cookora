"""Builds the dish models and the animated mascot. Usage: python build.py OUTPUT_DIR [NAME...] (needs numpy)."""

import sys
from pathlib import Path

import numpy as np

from glb import Mesh, Node, box, disc, lathe, rng, sphere, torus, tube, wedge, write

u = rng.uniform


def spot(radius, i=None, n=None):
    """Random point in a disc, or an even sunflower layout."""
    if i is None:
        r, a = radius * np.sqrt(u()), u(0, 2 * np.pi)
    else:
        r, a = radius * np.sqrt((i + 0.5) / n), i * 2.39996
    return r * np.cos(a), r * np.sin(a)


# ---- tableware -----------------------------------------------------------------------------------------------------

def bowl(color="#2b2f2d", rim="#4a514d", r=1.25, h=0.62):
    t = np.linspace(0, 1, 12)
    outer = np.stack([0.5 * r + 0.5 * r * np.sin(t * np.pi / 2), h * (1 - np.cos(t * np.pi / 2))], 1)
    inner = np.stack([outer[::-1, 0] - 0.07, outer[::-1, 1] + 0.05], 1)
    lip = [[r - 0.01, h + 0.045], [r - 0.045, h + 0.06]]
    body = lathe(np.vstack([[[1e-4, 0]], outer, lip, inner, [[1e-4, 0.05]]]), 64, color=color, mat="satin")
    return [body.tint(rim, lambda v: (v[:, 1] - h + 0.02) * 30), disc(0.52 * r, 0.1, color=color).move(y=0.0)]


def plate(color="#f3efe4", rim="#dcd6c4", r=1.4):
    p = [[1e-4, 0], [0.8 * r, 0], [r, 0.16], [r + 0.01, 0.19], [r - 0.03, 0.2], [0.78 * r, 0.06], [1e-4, 0.05]]
    return [lathe(p, 64, color=color, mat="gloss").tint(rim, lambda v: (np.hypot(v[:, 0], v[:, 2]) - r + 0.05) * 25)]


# ---- ingredients ---------------------------------------------------------------------------------------------------

def strands(n, y, spread, height, radius, color, mat="satin", flat=1.0):
    parts = []
    for k in range(n):
        c, a0 = np.array(spot(spread * 0.45)), u(0, 6.28)
        r, turns = u(0.35, 0.8) * spread, u(0.6, 1.3)
        s = np.linspace(0, 1, 26)
        a = a0 + s * turns * 2 * np.pi
        rr = r * (1 + 0.25 * np.sin(s * u(4, 9) + u(0, 6)))
        x, z = c[0] + rr * np.cos(a), c[1] + rr * np.sin(a)
        d = np.hypot(x, z)
        over = np.maximum(d / spread, 1)
        x, z = x / over, z / over
        dome = height * np.sqrt(np.maximum(1 - (np.hypot(x, z) / spread) ** 2, 0))
        yy = y + dome * u(0.45, 1.0) + 0.05 * np.sin(s * u(8, 16) + u(0, 6))
        parts.append(tube(np.stack([x, yy, z], 1), radius, 7, color=color, mat=mat, jitter=0.03))
    return parts


def leaf(size=0.2, color="#3f8f4f"):
    s, t = np.meshgrid(np.linspace(0, 1, 8), np.linspace(-1, 1, 5), indexing="ij")
    w = np.sin(np.pi * s ** 0.8) * 0.36
    v = np.stack([s - 0.5, 0.12 * np.sin(np.pi * s) - 0.35 * (t * w) ** 2 + 0.05 * np.abs(t), t * w], -1).reshape(-1, 3)
    top = [[a, b, c] for i in range(7) for j in range(4) for a, b, c in
           [[i * 5 + j, i * 5 + j + 1, i * 5 + j + 5], [i * 5 + j + 1, i * 5 + j + 6, i * 5 + j + 5]]]
    n = len(v)
    under = [[a + n, c + n, b + n] for a, b, c in top]
    m = Mesh(np.vstack([v, v - [0, 0.02, 0]]), top + under, color=color, mat="satin", jitter=0.04)
    return m.scale(size).rot(u(-25, 25), u(0, 360), u(-25, 25))


def scatter(make, n, radius, height, top, even=False):
    out = []
    for i in range(n):
        x, z = spot(radius, i, n) if even else spot(radius)
        out.append(make().move(x, top + height * np.sqrt(max(1 - (np.hypot(x, z) / (radius * 1.25)) ** 2, 0)), z))
    return out


def mushroom():
    t = np.linspace(0, np.pi / 2, 7)
    cap = np.stack([0.17 * np.cos(t), 0.11 * np.sin(t)], 1)
    m = lathe(np.vstack([[[1e-4, 0]], [[0.05, 0]], [[0.15, -0.02]], cap]), 18, color="#c08a55", jitter=0.05)
    stem = lathe([[1e-4, -0.12], [0.05, -0.12], [0.045, 0.02]], 10, color="#e9d3b0")
    m.v, m.f = np.vstack([m.v, stem.v]), np.vstack([m.f, stem.f + len(m.v)])
    m.c = np.vstack([m.c, stem.c])
    return m.scale(u(0.9, 1.25)).rot(u(-60, 60), u(0, 360), u(-60, 60))


def tomato_half(r=0.17):
    m = sphere(r, 20, 12, color="#d8352a", mat="gloss", jitter=0.03)
    m.v[:, 1] = np.minimum(m.v[:, 1], 0.03)
    return m.tint("#f07a52", lambda v: (v[:, 1] > 0.028) * 0.75).tint("#f8d08a", lambda v: (v[:, 1] > 0.028) * (np.hypot(v[:, 0], v[:, 2]) < 0.09) * 0.8).rot(u(-35, 35), u(0, 360), u(-35, 35))


def berry(kind=None):
    color = kind or rng.choice(["#2f3f86", "#b3182f", "#c92c45", "#3b2f73"])
    return sphere(u(0.085, 0.12), 14, 10, color=color, mat="satin", jitter=0.03).noise(0.004, 20)


def broccoli():
    parts = [sphere(u(0.08, 0.11), 14, 10, color="#357a35", mat="matte", jitter=0.05).noise(0.009, 16)
             .move(*(np.array([np.cos(a), 0.55 + 0.35 * u(), np.sin(a)]) * 0.13)) for a in np.linspace(0, 6.28, 7)]
    parts.append(sphere(0.12, 14, 10, color="#3f8a3e", mat="matte").noise(0.009, 16).move(y=0.17))
    parts.append(lathe([[1e-4, -0.12], [0.05, -0.12], [0.07, 0.1]], 10, color="#a8cf78", mat="matte"))
    return join(parts)


def join(parts):
    off = np.cumsum([0] + [len(p.v) for p in parts])
    m = Mesh(np.vstack([p.v for p in parts]), np.vstack([p.f + o for p, o in zip(parts, off)]), mat=parts[0].mat)
    m.c = np.vstack([p.c for p in parts])
    return m


def rice_mound(r=0.62, h=0.42, y=0.1, n=260):
    base = lathe(np.stack([r * np.cos(np.linspace(0, 1.57, 10)) + 1e-4, h * np.sin(np.linspace(0, 1.57, 10))], 1), 32, color="#efe9da", mat="matte").move(y=y)
    grains = []
    for i in range(n):
        x, z = spot(r, i, n)
        yy = y + h * np.sqrt(max(1 - (np.hypot(x, z) / r) ** 2, 0))
        grains.append(sphere(1, 6, 5, color="#fffaf0", mat="satin", jitter=0.02).scale(0.055, 0.02, 0.02).rot(u(-30, 30), u(0, 360), u(-30, 30)).move(x, yy, z))
    return [base, *grains]


def cube(size, color, jitter=0.05, mat="satin", brown=None):
    m = box(size * u(0.8, 1.2), size * u(0.7, 1), size * u(0.8, 1.2), 0.25, 4, color=color, mat=mat, jitter=jitter).noise(size * 0.03, 12)
    if brown:
        m.tint(brown, lambda v: v[:, 1] / size + 0.35 + 0.4 * np.sin(v[:, 0] * 40))
    return m.rot(u(-20, 20), u(0, 360), u(-20, 20))


def ring(color, r=0.06, t=0.018):
    return torus(r, t, 14, 6, color=color, jitter=0.04).rot(u(-50, 50), u(0, 360), u(-50, 50))


def fleck(color, size=0.03):
    return box(size * 1.6, size * 0.35, size, 0.2, 2, color=color, mat="matte", jitter=0.05).rot(u(-40, 40), u(0, 360), u(-40, 40))


def liquid(color, r, y, ripple="#ffffff", amount=0.0):
    p = np.linspace(1e-4, r, 26)
    m = lathe(np.stack([p[::-1], np.full(26, y) + 0.01 * np.cos(p[::-1] * 9)], 1), 72, color=color, mat="gloss")
    if amount:
        def swirl(v):
            d, a = np.hypot(v[:, 0], v[:, 2]), np.arctan2(v[:, 2], v[:, 0])
            return amount * np.exp(-((d - 0.32 - 0.07 * a) ** 2) / 0.006) * (d < 0.85)
        m.tint(ripple, swirl)
    return m


# ---- dishes --------------------------------------------------------------------------------------------------------

def pasta():
    return [*bowl(), *strands(46, 0.34, 0.98, 0.42, 0.042, "#ecc87c"),
            *scatter(mushroom, 13, 0.72, 0.43, 0.42, True), *scatter(lambda: fleck("#3f8f4f", 0.045), 60, 0.85, 0.42, 0.44),
            *scatter(lambda: fleck("#fff6da", 0.05), 45, 0.75, 0.44, 0.45)]


def noodles():
    return [*bowl("#8c2f22", "#c65a3c"), *strands(60, 0.34, 0.98, 0.36, 0.03, "#c98a3c", "gloss"),
            *scatter(lambda: ring("#c9202a", 0.06, 0.02), 14, 0.75, 0.37, 0.43, True),
            *scatter(lambda: ring("#6fae4a"), 34, 0.8, 0.36, 0.43), *scatter(lambda: fleck("#fff0cf", 0.03), 70, 0.85, 0.36, 0.42)]


def cheesecake():
    def layer(r, h, y, color, mat="satin"):
        return wedge(r, h, 48, color=color, mat=mat).move(-0.95, y, 0)
    top = [berry().move(-0.45 + 0.95 * s + u(-0.05, 0.05), 0.98, (0.05 + 0.3 * s) * k + u(-0.03, 0.03))
           for s in np.linspace(0, 1, 6) for k in (-1, 0, 1)]
    sauce = [tube([[0.55, 0.9, z], [0.9, 0.87, z * 1.1], [0.97, 0.7, z * 1.15], [0.99, 0.7 - d, z * 1.15]], [0.05, 0.06, 0.05, 0.055], 8, color="#a3162f", mat="gloss")
             for z, d in [(-0.42, 0.25), (-0.15, 0.12), (0.14, 0.33), (0.4, 0.18)]]
    return [*plate(), layer(1.95, 0.16, 0.08, "#b87a3d", "matte").noise(0.006, 25), layer(1.93, 0.56, 0.24, "#fbeecb"),
            layer(1.9, 0.08, 0.8, "#a3162f", "gloss"), *top, *sauce, leaf(0.34, "#4da05a").move(-0.3, 1.02, 0.05)]


def salmon():
    s = np.linspace(-1, 1, 30)
    fillet = box(1.35, 0.3, 0.58, 0.45, 18, color="#f08055", mat="gloss")
    fillet.v[:, 2] *= 1 - 0.22 * (fillet.v[:, 0] / 0.68) ** 2
    fillet.tint("#ffd0b0", lambda v: 0.55 * (np.sin((v[:, 0] + 0.8 * np.abs(v[:, 2])) * 30) > 0.75))
    fillet.tint("#a8481c", lambda v: 0.65 * (v[:, 1] > 0.1) * (0.5 + 0.5 * np.sin(v[:, 0] * 7 + v[:, 2] * 9)))
    fillet.noise(0.008, 6).rot(y=18).move(0.1, 0.3, 0.42)
    glaze = [tube(np.stack([s * 0.7 + 0.1, np.full(30, 0.075), 0.86 + 0.07 * np.sin(s * 6)], 1), 0.035 + 0.02 * np.cos(s * 4), 8, color="#7a3410", mat="gloss")]
    rice = [p.move(-0.52, 0, -0.38) for p in rice_mound(0.52, 0.36, 0.06, 190)]
    greens = [broccoli().scale(1.35).rot(u(-15, 15), u(0, 360), u(-15, 15)).move(0.35 + 0.3 * (i % 3), 0.22 + 0.12 * (i > 2), -0.62 + 0.28 * (i // 3)) for i in range(5)]
    lemon = [disc(0.2, 0.05, 0.02, 24, color="#f7d64a").tint("#fff3b0", lambda v: (np.hypot(v[:, 0], v[:, 2]) < 0.165) * 0.8).rot(58, 20 * k, 0).move(-0.75 + 0.2 * k, 0.2, 0.52) for k in range(2)]
    return [*plate("#26302c", "#3f4d46"), fillet, *glaze, *rice, *greens, *lemon,
            *scatter(lambda: fleck("#fff0cf", 0.03).move(0.1, 0, 0.42), 22, 0.4, 0.02, 0.45), *scatter(lambda: ring("#6fae4a", 0.045, 0.014).move(0.1, 0, 0.42), 9, 0.4, 0.02, 0.46)]


def tomato_pasta():
    return [*bowl("#f3efe4", "#d9d2bd"), *strands(46, 0.32, 0.98, 0.38, 0.036, "#e9b25c"),
            *scatter(tomato_half, 17, 0.8, 0.4, 0.42, True), *[leaf(0.36).move(x, 0.88 - 0.2 * (x * x + z * z), z) for x, z in [(0, 0.05), (0.2, -0.12), (-0.18, -0.1), (0.5, 0.4), (-0.5, 0.35), (-0.3, -0.6)]],
            *scatter(lambda: fleck("#fff6da", 0.04), 40, 0.75, 0.4, 0.45)]


def chicken_bowl():
    chicken = [cube(0.2, "#e2a25f", brown="#9c5722").move(0.45 + x * 0.42, 0.52 + 0.1 * u(), z * 0.5 + 0.1) for x, z in (spot(1, i, 20) for i in range(20))]
    greens = [broccoli().scale(1.25).rot(u(-20, 20), u(0, 360), u(-20, 20)).move(-0.1 + 0.24 * (i % 3), 0.5, -0.75 + 0.24 * (i // 3)) for i in range(6)]
    carrots = [disc(0.12, 0.04, 0.015, 16, color="#f08a24", jitter=0.03).rot(u(20, 60), u(0, 360), 0).move(-0.3 + 0.13 * (i % 5), 0.47 + 0.02 * i / 5, 0.68 + 0.09 * (i // 5)) for i in range(10)]
    rice = [p.move(-0.42, 0, -0.05) for p in rice_mound(0.62, 0.36, 0.33, 220)]
    return [*bowl("#2d6a4f", "#52957a"), disc(1.05, 0.1, color="#efe9da", mat="matte").move(y=0.33), *rice, *chicken, *greens, *carrots,
            *scatter(lambda: fleck("#fff0cf", 0.03), 40, 0.8, 0.12, 0.62)]


def pancakes():
    stack = []
    for i in range(6):
        m = disc(0.78 + u(-0.03, 0.03), 0.16, 0.08, 44, color="#f0c67c", mat="matte")
        m.tint("#b4692a", lambda v: (np.abs(v[:, 1]) > 0.06) * 0.8 * (0.8 + 0.2 * np.sin(v[:, 0] * 9)))
        stack.append(m.noise(0.008, 4).move(u(-0.04, 0.04), 0.15 + i * 0.155, u(-0.04, 0.04)))
    top = 0.15 + 5 * 0.155 + 0.08
    honey = [disc(0.42, 0.03, 0.015, 32, color="#d98a1c", mat="gloss").noise(0.02, 3).move(y=top + 0.02)]
    for a, d in [(0.4, 0.5), (1.6, 0.3), (2.7, 0.62), (3.9, 0.4), (5.2, 0.55)]:
        c, s = np.cos(a), np.sin(a)
        honey.append(tube([[c * 0.3, top + 0.02, s * 0.3], [c * 0.7, top + 0.01, s * 0.7], [c * 0.81, top - 0.08, s * 0.81], [c * 0.82, top - d, s * 0.82]], [0.07, 0.06, 0.05, 0.06], 8, color="#d98a1c", mat="gloss"))
    fruit = [berry().move(np.cos(a) * 1.05, 0.17, np.sin(a) * 1.05) for a in u(0, 6.28, 16)] + [berry().move(x * 0.3, top + 0.1, z * 0.3) for x, z in (spot(1, i, 7) for i in range(7))]
    return [*plate(), *stack, *honey, box(0.24, 0.1, 0.24, 0.25, 6, color="#ffe89a").rot(y=30).move(0.32, top + 0.07, -0.25), *fruit, leaf(0.3, "#4da05a").move(-0.05, top + 0.2, 0.05)]


def omelette():
    t = np.linspace(0, np.pi, 26)
    fold = []
    for k, w in enumerate([1.0, 0.94]):
        s, h = np.meshgrid(t, np.linspace(0, 1, 9), indexing="ij")
        r = w * (0.55 + 0.45 * np.sin(h * np.pi / 2))
        x, z = -np.cos(s) * r * 1.02, np.sin(s) * r * 0.95 - 0.35
        y = 0.1 + 0.14 * k + 0.26 * np.sin(s) ** 0.6 * np.cos(h * np.pi / 2) ** 0.8 + 0.02 * np.sin(s * 9)
        v = np.stack([x, y, z], -1).reshape(-1, 3)
        rows, cols = s.shape
        f = [q for i in range(rows - 1) for j in range(cols - 1) for q in
             ([i * cols + j, i * cols + j + 1, (i + 1) * cols + j], [i * cols + j + 1, (i + 1) * cols + j + 1, (i + 1) * cols + j])]
        f += [[a, c, b] for a, b, c in f]
        fold.append(Mesh(v, f, color="#f7cd4e", mat="satin").tint("#c98429", lambda q: 0.5 * (np.sin(q[:, 0] * 11) * np.sin(q[:, 2] * 13) > 0.35)))
    base = disc(0.98, 0.1, 0.05, 44, color="#f5c945").scale(1, 1, 0.55).move(z=0.1, y=0.12)
    fill = [tomato_half(0.14).move(-0.75 + 0.3 * i, 0.24, -0.42 + 0.05 * (i % 2)) for i in range(6)] + [leaf(0.34, "#2f7d3f").move(-0.8 + 0.2 * i, 0.27, -0.5 + u(-0.05, 0.05)) for i in range(9)]
    feta = [cube(0.1, "#fffdf5", 0.01, "matte").move(-0.7 + 0.13 * i, 0.32 + 0.12 * u(), -0.42 + u(-0.08, 0.3)) for i in range(12)]
    return [*plate(), base, *fold, *fill, *feta, *scatter(lambda: fleck("#3f8f4f", 0.035), 26, 0.7, 0.2, 0.3)]


def halusky():
    dumpling = lambda: sphere(1, 12, 8, color="#f4e8c8", mat="satin", jitter=0.03).scale(u(0.1, 0.15), 0.075, 0.075).noise(0.012, 10).rot(u(-30, 30), u(0, 360), u(-30, 30))
    return [*bowl("#6b4a30", "#8f6a49"), disc(1.05, 0.12, color="#f0e2bd").move(y=0.32), *scatter(dumpling, 150, 0.92, 0.3, 0.38, True),
            *scatter(lambda: sphere(u(0.05, 0.1), 8, 6, color="#fffdf2", mat="matte").noise(0.02, 14), 36, 0.75, 0.33, 0.44),
            *scatter(lambda: cube(0.12, "#b5402c", brown="#7a2415"), 30, 0.62, 0.34, 0.47, True), *scatter(lambda: ring("#6fae4a", 0.045, 0.014), 32, 0.8, 0.33, 0.47)]


def soup(color, swirl, extras):
    return [*bowl("#f3efe4", "#d9d2bd"), liquid(color, 1.12, 0.47, swirl, 0.95), *extras]


def soup_red():
    bits = [cube(0.13, c, mat="gloss").move(x, 0.47, z) for c, (x, z) in zip(["#8f1230", "#e8772e", "#f0d9a0", "#7d2f1f"] * 6, (spot(0.95, i, 24) for i in range(24))) if np.hypot(x, z) > 0.45]
    cream = [sphere(0.24, 24, 12, color="#fffaf0", mat="satin").scale(1, 0.5, 1).noise(0.015, 5).move(y=0.52)]
    dill = [tube([[x, 0.6, z], [x + u(-0.1, 0.1), 0.63, z + u(-0.1, 0.1)]], 0.008, 5, color="#4da05a") for x, z in (spot(0.35) for _ in range(28))]
    return soup("#a3142f", "#d9536b", bits + cream + dill)


def soup_orange():
    oil = [disc(u(0.03, 0.08), 0.012, 0.005, 16, color="#f5b335", mat="gloss").move(x, 0.488, z) for x, z in (spot(0.9) for _ in range(22))]
    return soup("#e8832a", "#fff1d6", oil + [leaf(0.32).move(x, 0.52, z) for x, z in [(0, 0), (0.17, 0.1), (-0.14, 0.12)]]
                + scatter(lambda: fleck("#b3281e", 0.03), 40, 0.8, 0, 0.49) + [disc(0.19, 0.05, 0.02, 24, color="#f7d64a").tint("#fff3b0", lambda v: (np.hypot(v[:, 0], v[:, 2]) < 0.155) * 0.8).rot(35, 0, 20).move(0.72, 0.53, -0.45)])


def salad():
    def slice_():
        m = disc(0.19, 0.05, 0.015, 24, color="#2f7d3f").tint("#d9efb4", lambda v: (np.hypot(v[:, 0], v[:, 2]) < 0.175) * 0.95)
        return m.rot(u(-35, 35), u(0, 360), u(-35, 35))
    olive = lambda: torus(0.055, 0.045, 16, 10, color="#33233a", mat="gloss").scale(1, 1.3, 1).rot(u(-60, 60), 0, u(-60, 60))
    feta = box(0.72, 0.2, 0.5, 0.12, 12, color="#fffdf5", mat="matte").noise(0.008, 9).rot(4, 25, 3).move(y=0.86)
    return [*bowl("#2d6a4f", "#52957a"), disc(1.05, 0.14, color="#7fae5a", mat="matte").move(y=0.32), *scatter(slice_, 24, 0.9, 0.3, 0.4, True), *scatter(tomato_half, 18, 0.9, 0.3, 0.45),
            *scatter(olive, 13, 0.85, 0.32, 0.5, True), *scatter(lambda: torus(0.17, 0.018, 24, 6, color="#a4508b").rot(u(-40, 40), 0, u(-40, 40)), 9, 0.7, 0.32, 0.5),
            feta, *[fleck("#3f8f4f", 0.035).move(x * 0.3, 0.97, z * 0.2) for x, z in (spot(1) for _ in range(26))]]


def shuba():
    """Herring under a fur coat with a slice taken out, so the layers show."""
    turn = 145  # points the gap at the camera
    layers = [("#efdc9c", 0.2), ("#fffaf0", 0.03), ("#a9a6ab", 0.13), ("#fffaf0", 0.03), ("#ee8a2c", 0.17), ("#fffaf0", 0.03), ("#a01a52", 0.2)]
    cake, y = [], 0.07
    for color, h in layers:
        for a in (0, 1, 2):
            cake.append(wedge(1.02, h, 100, color=color, mat="satin", jitter=0.0).rot(y=turn + (a - 1) * 95).move(y=y))
        y += h
    shred = lambda color, n: [tube([[0, 0, 0], [0.06, 0.02, 0.01], [0.12, 0, u(-0.02, 0.02)]], 0.014, 5, color=color, mat="gloss", jitter=0.05).rot(u(-25, 25), u(0, 360), u(-20, 20)) for _ in range(n)]
    gap = lambda x, z: abs((np.degrees(np.arctan2(-z, x)) - turn + 180) % 360 - 180) > 140
    top = []
    for m, (x, z) in zip(shred("#b3205e", 420), (spot(0.97, i, 420) for i in range(420))):
        if not gap(x, z):
            top.append(m.move(x, y + 0.01, z))
    egg = [fleck(c, 0.05).move(x, y + 0.05, z) for i, (x, z) in enumerate(spot(0.42, i, 90) for i in range(90)) for c in [("#f7c93c", "#fffdf2")[i % 2]] if not gap(x, z)]
    dill = [tube([[x, y + 0.06, z], [x + u(-0.1, 0.1), y + 0.1, z + u(-0.1, 0.1)]], 0.01, 5, color="#4da05a") for x, z in (spot(0.9) for _ in range(70)) if not gap(x, z)]
    return [*plate(), *cake, *top, *egg, *dill]


def kholodets():
    def slab(w, d):
        block = box(w, 0.46, d, 0.12, 14, color="#d3a868", mat="gloss").tint("#f0d49b", lambda v: (v[:, 1] - 0.12) * 5)
        # Shreds lie flat in the two sides that face the camera.
        shred = lambda: tube([[-0.09, -0.01, 0], [0, 0.012, 0], [0.09, 0, 0]], u(0.018, 0.032), 6, color=rng.choice(["#a3633f", "#8a4a30", "#c08a62"]), jitter=0.05).scale(u(0.7, 1.2), 1, 0.7).rot(z=u(-50, 50))
        meat = [shred().move(u(-0.36, 0.36) * w, u(-0.17, 0.09), d / 2 - 0.004) for _ in range(20)] + [shred().rot(y=90).move(w / 2 - 0.004, u(-0.17, 0.09), u(-0.34, 0.34) * d) for _ in range(16)]
        carrot = [disc(0.12, 0.035, 0.012, 20, color="#f08a24", mat="gloss").move(x * w, 0.235, z * d) for x, z in [(-0.25, 0.15), (0.24, -0.2)]]
        herbs = [leaf(0.24, "#3f9a4f").move(x * w, 0.27, z * d) for x, z in [(0.02, 0.0), (0.1, 0.12), (-0.08, -0.16)]]
        return [block, *meat, *carrot, *herbs]
    parts = []
    for w, d, turn, x, z in [(0.86, 0.7, 14, -0.42, -0.4), (0.86, 0.7, -8, 0.5, -0.28), (0.9, 0.7, 6, -0.12, 0.52)]:
        parts += [p.rot(y=turn).move(x, 0.3, z) for p in slab(w, d)]
    mustard = [lathe([[1e-4, 0], [0.16, 0], [0.23, 0.12], [0.2, 0.13], [0.15, 0.05], [1e-4, 0.05]], 28, color="#2d6a4f", mat="gloss"), sphere(0.17, 20, 10, color="#e0a526", mat="gloss").scale(1, 0.4, 1).noise(0.015, 8).move(y=0.1)]
    return [*plate("#26302c", "#3f4d46"), *parts, *[p.move(0.86, 0.09, 0.56) for p in mustard]]


def vinegret():
    colors = ["#8f1240", "#a01a52", "#8f1240", "#e27f8d", "#ee8a2c", "#7f9a3a", "#d9788a"]
    bean = lambda: sphere(0.1, 14, 10, color="#e6b9a0", mat="gloss", jitter=0.05).scale(1.25, 0.75, 0.75).rot(u(-30, 30), u(0, 360), u(-30, 30))
    cabbage = lambda: tube([[-0.12, 0, 0], [-0.07, 0.025, 0.02], [0, 0.03, 0.03], [0.07, 0.02, 0.01], [0.12, 0, -0.03]], 0.014, 6, color="#ecd9b0", jitter=0.04).rot(u(-30, 30), u(0, 360), u(-30, 30))
    return [*bowl("#f3efe4", "#d9d2bd"), disc(1.05, 0.14, color="#8f1240", mat="matte").move(y=0.32), *scatter(lambda: cube(0.17, rng.choice(colors), 0.04, "gloss"), 170, 0.95, 0.4, 0.4, True),
            *scatter(bean, 20, 0.9, 0.42, 0.43), *scatter(cabbage, 26, 0.85, 0.42, 0.47), *scatter(lambda: tube([[0, 0, 0], [u(0.05, 0.12), 0.03, 0.03]], 0.01, 5, color="#4da05a").rot(y=u(0, 360)), 46, 0.75, 0.42, 0.54)]


# ---- mascot --------------------------------------------------------------------------------------------------------

def quat(x=0, y=0, z=0):
    q = np.array([0, 0, 0, 1.0])
    for axis, deg in enumerate((x, y, z)):
        h = np.radians(deg) / 2
        r = np.zeros(4)
        r[axis], r[3] = np.sin(h), np.cos(h)
        x1, y1, z1, w1 = r
        x2, y2, z2, w2 = q
        q = np.array([w1 * x2 + x1 * w2 + y1 * z2 - z1 * y2, w1 * y2 - x1 * z2 + y1 * w2 + z1 * x2,
                      w1 * z2 + x1 * y2 - y1 * x2 + z1 * w2, w1 * w2 - x1 * x2 - y1 * y2 - z1 * z2])
    return q


def mascot():
    white, green, orange, skin, dark = "#fdfaf2", "#2d6a4f", "#ff9f43", "#ffd3ae", "#2a211d"
    t = np.linspace(-np.pi / 2, np.pi / 2, 18)
    body = lathe(np.stack([np.maximum(0.56 * np.cos(t) * (1 - 0.13 * np.sin(t)), 1e-4), 0.62 * np.sin(t)], 1), 40, color=white, mat="matte")
    body.tint(green, lambda v: (v[:, 1] < -0.18) * 1.0)
    pocket = box(0.34, 0.2, 0.06, 0.4, 8, color="#40916c", mat="matte").rot(x=12).move(0, -0.28, 0.53)
    scarf = torus(0.3, 0.085, 32, 12, color=orange, mat="matte").scale(1, 0.8, 1).move(y=0.5)
    knot = [sphere(0.08, 14, 10, color=orange, mat="matte").move(0, 0.44, 0.35), *[sphere(1, 12, 8, color=orange, mat="matte").scale(0.055, 0.13, 0.035).rot(z=s * 28).move(s * 0.07, 0.32, 0.45) for s in (-1, 1)]]
    buttons = [sphere(0.035, 10, 8, color=orange).move(s * 0.13, y, 0.545 - 0.06 * abs(y - 0.02)) for s in (-1, 1) for y in (0.12, -0.05)]
    feet = [sphere(1, 18, 12, color=dark, mat="satin").scale(0.17, 0.1, 0.23).move(s * 0.22, -0.64, 0.07) for s in (-1, 1)]

    head = sphere(0.56, 40, 26, color=skin, mat="matte").scale(1, 0.9, 0.94)
    ears = [sphere(0.1, 14, 10, color="#f6c096", mat="matte").move(s * 0.555, -0.03, 0) for s in (-1, 1)]
    cheeks = [sphere(1, 16, 10, color="#ff9a86", mat="matte").scale(0.095, 0.065, 0.03).rot(y=s * 38).move(s * 0.33, -0.13, 0.405) for s in (-1, 1)]
    nose = sphere(1, 16, 12, color="#f7b48c", mat="matte").scale(0.075, 0.06, 0.07).move(0, -0.04, 0.53)
    tache = [tube([[0.0, -0.125, 0.55], [s * 0.1, -0.15, 0.55], [s * 0.2, -0.125, 0.505], [s * 0.27, -0.06, 0.465]], [0.045, 0.06, 0.04, 0.012], 10, color="#6b4226", mat="matte") for s in (-1, 1)]
    a = np.linspace(-0.9, 0.9, 10)
    smile = tube(np.stack([0.12 * np.sin(a), -0.225 - 0.045 * np.cos(a), 0.492 - 0.04 * np.abs(a)], 1), 0.017, 8, color="#9c3b32")
    brows = [tube([[s * 0.11, 0.2, 0.475], [s * 0.19, 0.235, 0.45], [s * 0.27, 0.205, 0.42]], [0.016, 0.022, 0.012], 8, color="#6b4226", mat="matte") for s in (-1, 1)]
    band = lathe([[0.43, 0], [0.45, 0.02], [0.45, 0.24], [0.42, 0.27], [1e-4, 0.27]], 40, color=white, mat="matte").tint(green, lambda v: (v[:, 1] < 0.075) * 1.0)
    puffs = [sphere(0.25, 22, 14, color=white, mat="matte").move(0.29 * np.cos(k), 0.4, 0.29 * np.sin(k)) for k in np.linspace(0, 2 * np.pi, 7)[:-1]]
    hat = Node("hat", [band, *puffs, sphere(0.36, 26, 16, color=white, mat="matte").move(y=0.52)], (0, 0.36, -0.03))

    def eye(s):
        ball = sphere(1, 18, 12, color=dark, mat="gloss").scale(0.062, 0.085, 0.035)
        return Node("eye" + "LR"[s > 0], [ball, sphere(0.02, 8, 6, color="#ffffff", mat="gloss").move(0.022, 0.035, 0.03)], (s * 0.185, 0.07, 0.482))

    def arm(s, tool=()):
        sleeve = tube([[0, 0, 0], [s * 0.1, -0.12, 0.02], [s * 0.15, -0.28, 0.06]], [0.13, 0.12, 0.105], 14, color=white, mat="matte")
        cuff = torus(0.09, 0.035, 20, 8, color=green, mat="matte").rot(z=s * 12).move(s * 0.155, -0.29, 0.06)
        return Node("arm" + "LR"[s > 0], [sleeve, cuff, sphere(0.105, 16, 12, color=skin, mat="matte").move(s * 0.17, -0.38, 0.08), *tool], (s * 0.42, 0.28, 0))

    spoon = [tube([[0.17, -0.38, -0.12], [0.17, -0.38, 0.5]], 0.028, 8, color="#c08a55", mat="matte"), sphere(1, 16, 10, color="#c08a55", mat="matte").scale(0.095, 0.035, 0.13).move(0.17, -0.38, 0.58)]
    head_node = Node("head", [head, *ears, *cheeks, nose, *tache, smile, *brows], (0, 0.95, 0), [hat, eye(-1), eye(1)])
    root = Node("mascot", [], (0, 0.74, 0), [Node("body", [body, pocket, scarf, *knot, *buttons, *feet], (0, 0, 0), [head_node, arm(-1), arm(1, spoon)])])

    n = 49
    p = np.linspace(0, 1, n)
    sin = lambda k, shift=0.0: np.sin(2 * np.pi * (k * p + shift))
    rot = lambda x=0, y=0, z=0: [quat(*q) for q in np.broadcast_arrays(np.zeros(n) + x, np.zeros(n) + y, np.zeros(n) + z) and zip(*np.broadcast_arrays(np.zeros(n) + x, np.zeros(n) + y, np.zeros(n) + z))]
    vec = lambda x=0, y=0, z=0: np.stack(np.broadcast_arrays(np.zeros(n) + x, np.zeros(n) + y, np.zeros(n) + z), 1)
    blink = 1 - 0.92 * np.exp(-((p - 0.5) ** 2) / 0.0004)
    eyes = {"eyeL": {"scale": vec(1, blink, 1)}, "eyeR": {"scale": vec(1, blink, 1)}}

    def clip(seconds, body_y=0.0, body=None, head=None, left=None, right=None, hat_z=0.0):
        return p * seconds, {"body": {"translation": vec(y=body_y), "rotation": body or rot()}, "head": {"rotation": head or rot()},
                             "armL": {"rotation": left or rot()}, "armR": {"rotation": right or rot()}, "hat": {"rotation": rot(z=hat_z)}, **eyes}

    clips = {
        "Greeting": clip(3, 0.02 * sin(2), head=rot(z=6 * sin(1)), left=rot(x=-12, z=-112 + 20 * sin(4)), right=rot(x=-12 + 4 * sin(1)), hat_z=2 * sin(2, 0.2)),
        "Thinking": clip(4, 0.01 * sin(1), head=rot(x=-7 + 2 * sin(1), y=14, z=9 + 3 * sin(1)), left=rot(x=-118 + 4 * sin(2), y=30, z=20), right=rot(x=-8), hat_z=-3 + 2 * sin(1)),
        "Cooking": clip(2, 0.015 * sin(2), body=rot(z=2 * sin(1)), head=rot(x=12, z=3 * sin(1)), left=rot(x=-35 + 5 * sin(1)), right=rot(x=-50 + 13 * sin(1), y=16 * sin(1, 0.25)), hat_z=3 * sin(1, 0.2)),
        "Explaining": clip(3, 0.015 * sin(2), body=rot(y=8 * sin(1)), head=rot(y=8 * sin(1), x=3 * sin(2)), left=rot(x=-48 + 12 * sin(2), z=-32), right=rot(x=-40 - 12 * sin(2), z=30), hat_z=2 * sin(2)),
        "Celebrating": clip(1.6, 0.26 * np.abs(sin(1)), body=rot(y=10 * sin(1)), head=rot(x=-9, z=7 * sin(1)), left=rot(x=-14, z=-118 + 14 * sin(2)), right=rot(x=-14, z=118 - 14 * sin(2)), hat_z=6 * sin(1, 0.15)),
    }
    return root, clips


DISHES = {"pasta": pasta, "noodles": noodles, "cheesecake": cheesecake, "salmon": salmon, "tomato_pasta": tomato_pasta, "bowl": chicken_bowl,
          "pancakes": pancakes, "omelette": omelette, "halusky": halusky, "soup_red": soup_red, "soup_orange": soup_orange, "salad": salad,
          "shuba": shuba, "kholodets": kholodets, "vinegret": vinegret}

if __name__ == "__main__":
    out = Path(sys.argv[1])
    out.mkdir(parents=True, exist_ok=True)
    names = sys.argv[2:] or [*DISHES, "mascot"]
    for name, make in DISHES.items():
        if name in names:
            write(out / f"{name}.glb", Node(name, make()))
    if "mascot" in names:
        write(out / "mascot.glb", *mascot())
