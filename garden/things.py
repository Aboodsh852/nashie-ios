"""What may stand among the trees."""
import math
import numpy as np
import bpy
from common import *
from grow import *
from trees import frond, beam, turned, VINE_LEAF, blade

ROSE_LEAF = blade([0.0, 0.26, 0.34, 0.24, 0.0], 0.22, 0.25)


def timber(tone=1.0, tint=(1.0, 0.80, 0.58)): return skin_mat('timber', 'wood_planks_grey', tint=tint, tone=tone * 2.2, sat=0.8, bump=0.7, deep=0.005, stain=0.25, size='1k')


def earth(): return bpy.data.materials.get('earth') or skin_mat('earth', 'brown_mud_dry', tint=(0.80, 0.52, 0.32), tone=0.46, sat=1.0, bump=1.0, deep=0.03, size='1k', rough=1.0, gloss=0.0)


def weeds(rng, n, place, tall=(0.04, 0.15)): return grass_blades(rng, n, place, tall, dry=0.10).build('weeds', bpy.data.materials.get('grass') or grass_mat(dim=0.74))


def around(rng, r, wide=0.16, squash=1.0):
    def f(n): a = rng.uniform(0, 6.283, n); s = r + rng.exponential(wide, n) - 0.03; p = np.stack([np.cos(a) * s, np.sin(a) * s * squash, np.zeros(n)], -1); return p[fbm(p * 6, 3, 77) > -0.2 + 0.5 * rng.random(len(p)) * np.clip((s - r) / 0.4, 0.1, 1)]
    return f


# ——— roses ———
def petal():
    u = np.linspace(-1, 1, 5); t = np.linspace(0, 1, 5); v, uv = [], []
    for y in t:
        w = 0.14 + 0.44 * math.sin(min(1, y * 1.12) * math.pi * 0.62) ** 0.8 * (1 - 0.32 * max(0, y - 0.8) / 0.2)
        for x in u: v.append((x * w, y - 0.10 * x * x * y, 0.26 * (x * w) ** 2 / 0.3 + 0.20 * y ** 2 - 0.42 * max(0, y - 0.62) ** 1.4 * 1.3)); uv.append(((x + 1) / 2, y))
    f = [(i * 5 + j, i * 5 + j + 1, i * 5 + j + 6, i * 5 + j + 5) for i in range(4) for j in range(4)]; return np.array(v), [np.array(f)], np.array(uv)


PETAL = petal()


def roses(g, at, face, size, rng, tone):
    """Open roses at [at], each looking towards [face]: many petals, the inner ones still shut."""
    n = 26; q = np.arange(n) / n; m = len(at); face = unit(face); a = unit(np.cross(face, rng.normal(size=(m, 3)))); b = np.cross(face, a)
    for i in range(n):
        ph = i * 2.39996 + rng.uniform(0, 6.28, m) * 0.12; rad = np.cos(ph)[:, None] * a + np.sin(ph)[:, None] * b; tilt = np.radians(4 + 78 * q[i] ** 1.15) + rng.normal(0, 0.07, m); D = face * np.cos(tilt)[:, None] + rad * np.sin(tilt)[:, None]; N = rad * -np.cos(tilt)[:, None] + face * np.sin(tilt)[:, None]
        scatter(g, PETAL, at + rad * (0.03 * size * q[i])[:, None] if np.ndim(size) else at, D, N, size * (0.30 + 0.32 * q[i]), np.clip(tone + rng.normal(0, 0.04, m), 0, 1), q[i], 1.0)


def rose_mats():
    m, n = material('rose'); c = n.ramp(n.attr('rnd'), [(0.0, (0.42, 0.012, 0.022)), (0.30, (0.55, 0.030, 0.060)), (0.36, (0.72, 0.20, 0.27)), (0.62, (0.82, 0.38, 0.42)), (0.68, (0.86, 0.60, 0.42)), (0.80, (0.88, 0.72, 0.56)), (0.86, (0.86, 0.84, 0.76)), (1.0, (0.88, 0.87, 0.82))]); c = n.mix(1.0, c, n.ramp(n.attr('tip'), [(0, (0.72, 0.66, 0.62)), (0.5, (1, 1, 1))]), 'MULTIPLY')
    p = n('ShaderNodeBsdfPrincipled', Base_Color=c, Roughness=0.55); p.inputs['Specular IOR Level'].default_value = 0.25; x = n('ShaderNodeMixShader'); n.set(x, 'i0', 0.30); n.set(x, 'i1', p); n.set(x, 'i2', n('ShaderNodeBsdfTranslucent', Color=c)); n.out(x)
    return m, leaf_mat('rose-leaf', [(0.030, 0.068, 0.018), (0.050, 0.100, 0.026), (0.080, 0.140, 0.036), (0.12, 0.18, 0.05)], (0.12, 0.17, 0.09), (0.22, 0.38, 0.05), rough=0.35, gloss=0.55, share=0.25, young=(0.20, 0.13, 0.06)), plain_mat('cane', (0.10, 0.13, 0.045), 0.6)


def flowers(rng):
    """A low bed of roses, four metres and a half long."""
    R, L, W = Geo(), Geo(), Geo(); span = 2.2; g = Geo(); nx, ny = 160, 34; x = np.linspace(-span - 0.15, span + 0.15, nx); y = np.linspace(-1, 1, ny); X, Y = np.meshgrid(x, y, indexing='ij'); half = 0.42 + 0.07 * noise(np.stack([x * 1.3, x * 0, x * 0], -1), 5); end = np.clip(1 - (np.abs(x) / (span + 0.15)) ** 8, 0, 1) ** 0.5; Y = Y * (half * end)[:, None]; e = np.abs(np.linspace(-1, 1, ny))[None]
    p = np.stack([X.ravel(), Y.ravel(), np.zeros(X.size)], -1); p[:, 2] = (0.075 * (1 - e ** 2.4) * end[:, None] - 0.02).ravel() + 0.022 * fbm(p * 8, 4, 3); i = np.arange(nx - 1)[:, None] * ny + np.arange(ny - 1)[None]; g.add(p, np.stack([i, i + ny, i + ny + 1, i + 1], -1).reshape(-1, 4), p[:, :2] / 1.1); g.build('bed', earth())
    kinds = [0.14, 0.52, 0.93, 0.22, 0.74, 0.90, 0.48, 0.10, 0.56, 0.95]; at = np.linspace(-span + 0.18, span - 0.18, 10)
    for x0, tone in zip(at, kinds):
        c = np.array([x0 + rng.normal(0, 0.05), rng.normal(0, 0.10), 0.04]); h = rng.uniform(0.42, 0.62); lit = crown([((c[0], c[1], h * 0.66), (0.29, 0.29, h * 0.42)), ((c[0] + rng.normal(0, 0.1), c[1] - 0.08, h * 0.85), (0.2, 0.2, h * 0.25))], 260, rng, 0.35); start = [c + [math.cos(a) * 0.03, math.sin(a) * 0.03, 0] for a in range(4)]; pos, par = reach(start, [-1] * 4, lit, rng, 0.035, 0.5, 0.07, 0.25, 0.2); r = girth(par, 0.0022, 0.009); wood(W, pos, par, r, None, 0.05, 0.1)
        i, P, d, away, tip = out_of(pos, par, r, 0.006, c + [0, 0, h * 0.4]); s = rng.choice(len(P), 230); shoots(L, W, ROSE_LEAF, P[s], d[s] * 0.5 + away[s] * 0.7 + rng.normal(size=(230, 3)) * 0.4, rng, (0.05, 0.13), 6, 0.048, spread=1.0, bend=-0.15, face=0.8, stem=0.001, tipped=0.25)
        o = np.argsort(-(P[:, 2] - 0.6 * (P[:, 1] - c[1]) + rng.normal(0, 0.05, len(P)))); pick = []
        for j in o:
            if len(pick) < 17 and all(np.linalg.norm(P[j] - P[k]) > 0.085 for k in pick): pick.append(j)
        f = away[pick] * 0.6 + np.array([-0.15, -0.55, 0.75]) + rng.normal(size=(len(pick), 3)) * 0.28; roses(R, P[pick] + unit(f) * 0.035, f, rng.uniform(0.085, 0.125, len(pick)), rng, tone)
    m, l, w = rose_mats(); R.build('roses', m); L.build('leaves', l); W.build('canes', w)
    def rim(n): x = rng.uniform(-span - 0.3, span + 0.3, n); s = rng.choice([-1, 1], n); return np.stack([x, s * (0.40 + rng.exponential(0.09, n)), np.zeros(n)], -1)
    weeds(rng, 6500, rim, (0.04, 0.13))


def arch(rng):
    """A garden arch of bent wood, with roses that have climbed it."""
    B, R, L, W = Geo(), Geo(), Geo(), Geo(); w, d, h, top = 0.72, 0.30, 1.55, 0.72; a = np.linspace(0, math.pi, 13); bow = np.stack([-np.cos(a) * w, np.zeros(13), h + np.sin(a) * top], -1)
    for y in (-d, d):
        for s in (-w, w): beam(B, (s, y, -0.05), (s, y, h), 0.07, 0.07, (0, 1, 0), rng)
        for p, q in zip(bow[:-1], bow[1:]): beam(B, p + [0, y, 0], q + [0, y, 0], 0.045, 0.085, (0, 1, 0), rng, over=0.012)
    for z in np.arange(0.28, h, 0.26):
        for s in (-w, w): beam(B, (s, -d, z), (s, d, z), 0.03, 0.045, rng=rng, over=0.05)
    for p in bow[1:-1]: beam(B, p + [0, -d, 0.035], p + [0, d, 0.035], 0.045, 0.03, rng=rng, over=0.09)
    lit, blobs = [], []
    for s in (-1, 1): blobs += [((s * w, 0, z), (0.15, 0.36, 0.18)) for z in (0.55, 0.85, 1.15, 1.45)]
    blobs += [((p[0], 0, p[2] + 0.06), (0.17, 0.38, 0.13)) for p in bow[1:-1]]; lit = crown(blobs, 1500, rng, 0.5); start, par = [], []
    for s in (-w, w):
        for y in (-0.2, 0.18): line = spline([(s * 1.12, y, 0), (s * 1.06, y * 0.6, 0.3), (s, y * 1.2, 0.6)], 0.06); k = len(start); start += list(line); par += [-1] + list(range(k, k + len(line) - 1))
    pos, par = reach(start, par, lit, rng, 0.055, 0.7, 0.11, 0.1, 0.25); r = girth(par, 0.0024, 0.016); wood(W, pos, par, r, None, 0.05, 0.1); mid = np.array([0, 0.3, 1.2]); i, P, dr, _, _ = out_of(pos, par, r, 0.007, mid); axis = np.where(P[:, 2:3] < h, np.stack([np.sign(P[:, 0]) * w, P[:, 1] * 0, P[:, 2]], -1), np.array([[0, 0, h]])); away = unit(P - axis * [1, 1, 1]); s = rng.choice(len(P), 1500, replace=True)
    shoots(L, W, ROSE_LEAF, P[s], dr[s] * 0.5 + away[s] * 0.6 + rng.normal(size=(1500, 3)) * 0.45, rng, (0.05, 0.16), 7, 0.050, spread=1.0, bend=-0.3, face=0.6, stem=0.001, tipped=0.25); o = np.argsort(-(-0.9 * P[:, 1] + 0.10 * P[:, 2] + 0.25 * np.linalg.norm(P - axis, axis=1) + rng.normal(0, 0.16, len(P)))); pick = []
    for j in o:
        if len(pick) < 150 and all(np.linalg.norm(P[j] - P[k]) > 0.095 for k in pick): pick.append(j)
    f = away[pick] * 0.7 + np.array([-0.1, -0.7, 0.45]) + rng.normal(size=(len(pick), 3)) * 0.3; roses(R, P[pick] + unit(f) * 0.05, f, rng.uniform(0.085, 0.12, len(pick)), rng, 0.50); m, l, c = rose_mats()
    for g in (B, R, L, W): turned(g, -14)
    B.build('timber', timber(1.0)); R.build('roses', m); L.build('leaves', l); W.build('canes', c)
    def feet(n): s = rng.choice([-1, 1], n); a = rng.uniform(0, 6.283, n); q = rng.exponential(0.13, n); return np.stack([s * w * 0.97 + np.cos(a) * q, s * -w * 0.24 + np.sin(a) * q * 1.6, np.zeros(n)], -1)
    weeds(rng, 3600, feet)


# ——— stone ———
def block(g, c, e1, e2, e3, size, rng, soft=0.32, rough=0.05):
    """A hewn stone: a box with worn edges."""
    nt, np_ = 14, 24; t = np.linspace(-math.pi / 2, math.pi / 2, nt); p = np.linspace(0, 2 * math.pi, np_ + 1); f = lambda v: np.sign(v) * np.abs(v) ** soft; T, Q = np.meshgrid(t, p, indexing='ij'); u = np.stack([f(np.cos(T)) * f(np.cos(Q)), f(np.cos(T)) * f(np.sin(Q)), f(np.sin(T))], -1).reshape(-1, 3); s = np.asarray(size, float) / 2; k = rng.integers(1 << 16); u = u * (1 + rough * fbm(u * 1.6 + k % 97, 3, int(k))[:, None])
    V = np.asarray(c) + u[:, :1] * s[0] * e1 + u[:, 1:2] * s[1] * e2 + u[:, 2:] * s[2] * e3; i = np.arange(nt - 1)[:, None] * (np_ + 1) + np.arange(np_)[None]; g.add(V, np.stack([i, i + 1, i + np_ + 2, i + np_ + 1], -1).reshape(-1, 4), V[:, :2], rng.random())


def ring_of(g, r, z, h, deep, n, rng, turn=0.0, uneven=0.18, gap=0.012):
    cut = np.cumsum(rng.uniform(1 - uneven, 1 + uneven, n)); cut = np.concatenate([[0], cut]) / cut[-1] * 2 * math.pi + turn
    for a, b in zip(cut[:-1], cut[1:]):
        m = (a + b) / 2; o = np.array([math.cos(m), math.sin(m), 0]); s = np.array([-math.sin(m), math.cos(m), 0]); block(g, o * (r + rng.normal(0, 0.006)) + np.array([0, 0, z + rng.normal(0, 0.003)]), s, o, np.array([0, 0, 1.0]), ((b - a) * r - gap, deep, h - gap * 0.8), rng)


def lathe(g, prof, sides=72, rnd=0.5):
    p = np.asarray(prof, float); a = np.linspace(0, 2 * math.pi, sides + 1); V = np.stack([p[:, :1] * np.cos(a), p[:, :1] * np.sin(a), np.repeat(p[:, 1:], sides + 1, 1)], -1); n = len(p); i = np.arange(n - 1)[:, None] * (sides + 1) + np.arange(sides)[None]; g.add(V.reshape(-1, 3), np.stack([i, i + 1, i + sides + 2, i + sides + 1], -1).reshape(-1, 4), np.stack([np.broadcast_to(a / 6.283 * 4, (n, sides + 1)), np.broadcast_to(np.arange(n)[:, None] * 0.1, (n, sides + 1))], -1).reshape(-1, 2), rnd)


def water_mat(name='water', deep=(0.015, 0.045, 0.045), ripple=0.25, scale=9.0):
    m, n = material(name); p = n('ShaderNodeBsdfPrincipled', Base_Color=deep, Roughness=0.03, Normal=n('ShaderNodeBump', Strength=ripple, Distance=0.02, Height=n.noise(scale, 3))); p.inputs['Specular IOR Level'].default_value = 0.6; n.out(p, True); return m


def well(rng):
    """A stone well with its windlass, its rope and its bucket."""
    S, B, K, M = Geo(), Geo(), Geo(), Geo(); r = 0.62
    for j, h in enumerate((0.20, 0.17, 0.18, 0.15)): ring_of(S, r, 0.02 + sum((0.20, 0.17, 0.18, 0.15)[:j]) + h / 2, h, 0.22, 13 + j % 2, rng, j * 0.27)
    ring_of(S, r + 0.02, 0.76, 0.10, 0.32, 10, rng, 0.2, 0.08); lathe(S, [(r - 0.02, 0.0), (r - 0.02, 0.72)]); S.build('stones', skin_mat('stone', 'rock_boulder_dry', tint=(1.0, 0.95, 0.86), tone=1.0, sat=0.9, bump=0.9, deep=0.02, size='1k', coords='Object', scale=1.1, vary=0.28)); w = Geo(); lathe(w, [(r, 0.22), (0.001, 0.22)]); w.build('water', water_mat())
    for s in (-1, 1): beam(B, (s * (r + 0.02), 0, 0.1), (s * (r + 0.02), 0, 1.86), 0.095, 0.095, (0, 1, 0), rng); beam(B, (s * (r - 0.02), 0, 1.45), (s * (r - 0.32), 0, 1.80), 0.05, 0.05, (0, 1, 0), rng)
    beam(B, (-r - 0.26, 0, 1.90), (r + 0.26, 0, 1.90), 0.10, 0.11, rng=rng); tube(B, [(-r - 0.16, 0, 1.36), (0, 0, 1.36), (r + 0.18, 0, 1.36)], 0.062, 16, 0.2, cap=True); tube(M, spline([(r + 0.16, 0, 1.36), (r + 0.25, 0, 1.36), (r + 0.27, -0.02, 1.33), (r + 0.27, -0.16, 1.18), (r + 0.30, -0.17, 1.17), (r + 0.42, -0.17, 1.17)], 0.03), 0.013, 8, 0.1, cap=True)
    for j in range(9): x = -0.10 + j * 0.026; a = np.linspace(0, 6.283, 17); tube(K, np.stack([np.full(17, x) + a / 6.283 * 0.026, np.cos(a) * 0.074, 1.36 + np.sin(a) * 0.074], -1), 0.012, 6, 0.05)
    tube(K, spline([(0.02, -0.074, 1.36), (0.02, -0.076, 1.15), (0.02, -0.07, 1.02)], 0.04), 0.012, 6, 0.05); b = 0.70; q = 18
    for j in range(q): a = j / q * 6.283; o = np.array([math.cos(a), math.sin(a), 0]); c = np.array([0.02, -0.07, 0]); beam(B, c + o * 0.108 + [0, 0, b - 0.02], c + o * 0.136 + [0, 0, b + 0.235], 0.045, 0.014, tuple(o), rng)
    for z, rr in ((b + 0.03, 0.122), (b + 0.18, 0.140)): a = np.linspace(0, 6.283, 33); tube(M, np.stack([0.02 + np.cos(a) * rr, -0.07 + np.sin(a) * rr, np.full(33, z)], -1), 0.008, 6, 0.05)
    a = np.linspace(0, math.pi, 15); tube(M, np.stack([0.02 + np.cos(a) * 0.138, np.full(15, -0.07), b + 0.22 + np.sin(a) * 0.12], -1), 0.0065, 6, 0.05); B.build('timber', timber(0.8)); K.build('rope', plain_mat('rope', (0.42, 0.32, 0.18), 0.9, 0.1, bumpy=0.4)); M.build('iron', plain_mat('iron', (0.055, 0.052, 0.050), 0.45, 0.5, metal=0.7)); weeds(rng, 5200, around(rng, r + 0.13))


def fountain(rng):
    """A round basin of pale stone, a bowl above it, and the water that falls between."""
    S, W, J = Geo(), Geo(), Geo(); lathe(S, [(1.02, -0.05), (1.02, 0.06), (0.98, 0.08), (0.95, 0.11), (0.94, 0.30), (0.96, 0.33), (1.03, 0.36), (1.05, 0.40), (1.04, 0.44), (0.99, 0.455), (0.88, 0.45), (0.86, 0.43), (0.85, 0.20), (0.001, 0.18)]); lathe(S, [(0.24, 0.15), (0.24, 0.42), (0.20, 0.46), (0.13, 0.52), (0.10, 0.62), (0.115, 0.74), (0.15, 0.80), (0.12, 0.84), (0.18, 0.90), (0.34, 0.96), (0.46, 1.03), (0.50, 1.09), (0.50, 1.115), (0.475, 1.12), (0.45, 1.08), (0.001, 1.02)]); lathe(S, [(0.07, 1.0), (0.055, 1.14), (0.075, 1.20), (0.05, 1.26), (0.035, 1.28), (0.001, 1.285)])
    S.build('stones', skin_mat('stone', 'rock_boulder_dry', tint=(1.0, 0.94, 0.84), tone=0.82, sat=0.8, bump=0.3, deep=0.006, size='1k', coords='Object', scale=0.5, stain=0.18)); lathe(W, [(0.855, 0.385), (0.001, 0.385)], 96); lathe(W, [(0.478, 1.108), (0.001, 1.108)], 72); W.build('water', water_mat('water', (0.03, 0.10, 0.12), 0.5, 11.0)); d = ball(5, 7)
    # Thin unbroken threads that fall from the bowl's lip, and rise and fall in its middle; only their ends break into drops.
    def drops(t, a, path, size, spread): P = path(t, a) + rng.normal(size=(len(t), 3)) * spread * t[:, None]; D = path(t + 0.02, a) - path(t, a); scatter(J, d, P, D, rng.normal(size=P.shape), size, rng.random(len(t)), wide=0.5)
    fall = lambda t, a, v=0.19: np.stack([np.cos(a) * (0.492 + v * t), np.sin(a) * (0.492 + v * t), 1.118 - 0.73 * t ** 2], -1); u = np.linspace(0, 1, 26)
    for a in np.arange(26) / 26 * 6.283: a = a + rng.normal(0, 0.03); wob = noise(np.stack([u * 5, np.full(26, a * 9), u * 0], -1), 4); tube(J, fall(u, a + 0.012 * wob * u), 0.0085 * (1 - 0.45 * u) * (1 + 0.35 * wob), 7, 0.1)
    n = 1500; drops(0.35 + 0.65 * rng.random(n) ** 0.6, np.round(rng.uniform(0, 26, n)) / 26 * 6.283 + rng.normal(0, 0.012, n), fall, rng.uniform(0.006, 0.018, n), 0.012)
    for a in np.arange(14) / 14 * 6.283: v = 0.24 + rng.normal(0, 0.03); top = 1.62 + rng.normal(0, 0.03); jet = lambda t, a: np.stack([np.cos(a) * v * t, np.sin(a) * v * t, 1.28 + 4 * (top - 1.28) * 0.72 * t - (4 * (top - 1.28) * 0.72 + 0.17) * t ** 2], -1); tube(J, jet(u, a + rng.normal(0, 0.05)), 0.0060 * (1 - 0.4 * u), 6, 0.1); q = 90; drops(0.45 + 0.55 * rng.random(q), np.full(q, a), jet, rng.uniform(0.005, 0.015, q), 0.016)
    n = 1300; a = rng.uniform(0, 6.283, n); r = 0.685 + rng.normal(0, 0.035, n); scatter(J, d, np.stack([np.cos(a) * r, np.sin(a) * r, 0.385 + np.abs(rng.normal(0, 0.022, n))], -1), rng.normal(size=(n, 3)), rng.normal(size=(n, 3)), rng.uniform(0.004, 0.014, n), 0.5)
    m, n = material('drops'); p = n('ShaderNodeBsdfPrincipled', Base_Color=(0.86, 0.92, 0.96), Roughness=0.10); p.inputs['Transmission Weight'].default_value = 0.55; p.inputs['IOR'].default_value = 1.33; x = n('ShaderNodeMixShader'); n.set(x, 'i0', 0.42); n.set(x, 'i1', p); n.set(x, 'i2', n('ShaderNodeBsdfTransparent')); n.out(x); J.build('drops', m); weeds(rng, 5200, around(rng, 1.03))


def lantern(rng, lit=False):
    """An iron lantern on its post; [lit] for the night."""
    M, G, B = Geo(), Geo(), Geo(); lathe(M, [(0.13, -0.03), (0.13, 0.05), (0.09, 0.08), (0.075, 0.20), (0.05, 0.24), (0.042, 0.30), (0.036, 1.80), (0.055, 1.83), (0.036, 1.86), (0.030, 1.95), (0.07, 1.99), (0.12, 2.01), (0.125, 2.03), (0.001, 2.035)], 28); z0, z1, r0, r1 = 2.03, 2.38, 0.105, 0.165; a = np.arange(6) / 6 * 6.283 + 0.35
    for i in range(6):
        p, q = a[i], a[(i + 1) % 6]; o, s = np.array([math.cos(p), math.sin(p), 0]), np.array([math.cos(q), math.sin(q), 0]); beam(M, o * r0 + [0, 0, z0], o * r1 + [0, 0, z1], 0.014, 0.014, tuple(o), rng); beam(M, o * r1 + [0, 0, z1], s * r1 + [0, 0, z1], 0.018, 0.018, rng=rng, over=0.05); G.add([o * r0 * 0.97 + [0, 0, z0], s * r0 * 0.97 + [0, 0, z0], s * r1 * 0.97 + [0, 0, z1], o * r1 * 0.97 + [0, 0, z1]], np.array([[0, 1, 2, 3]]))
    lathe(M, [(0.20, 2.375), (0.20, 2.39), (0.13, 2.45), (0.085, 2.50), (0.07, 2.52), (0.07, 2.545), (0.03, 2.58), (0.022, 2.62), (0.034, 2.645), (0.02, 2.67), (0.001, 2.68)], 6 * 5); lathe(B, [(0.001, 2.08), (0.034, 2.10), (0.046, 2.17), (0.036, 2.24), (0.001, 2.27)], 16)
    M.build('iron', plain_mat('iron', (0.030, 0.034, 0.038), 0.42, 0.5, metal=0.35, bumpy=0.1)); m, n = material('glass'); g = n('ShaderNodeBsdfGlossy', Color=(0.9, 0.95, 1), Roughness=0.05); x = n('ShaderNodeMixShader'); n.set(x, 'i0', 0.16 if not lit else 0.06); n.set(x, 'i1', n('ShaderNodeBsdfTransparent')); n.set(x, 'i2', g); n.out(x); G.build('glass', m)
    m, n = material('bulb'); n.out(n('ShaderNodeEmission', Color=(1.0, 0.62, 0.26), Strength=70.0) if lit else n('ShaderNodeBsdfPrincipled', Base_Color=(0.85, 0.83, 0.76), Roughness=0.4)); B.build('bulb', m); weeds(rng, 1500, around(rng, 0.13, 0.11))


def potpalm(rng):
    """A tall palm in a blue glazed pot."""
    P, S, L, R = Geo(), Geo(), Geo(), Geo(); lathe(P, [(0.22, 0.0), (0.24, 0.02), (0.29, 0.20), (0.325, 0.40), (0.33, 0.52), (0.315, 0.58), (0.335, 0.605), (0.36, 0.625), (0.362, 0.665), (0.345, 0.675), (0.315, 0.665), (0.305, 0.60), (0.001, 0.60)], 64); m, n = material('glaze'); c = n.mix(n.ramp(n.noise(5, 4), [(0.35, (0, 0, 0)), (0.7, (1, 1, 1))]), (0.004, 0.045, 0.24), (0.006, 0.085, 0.40)); p = n('ShaderNodeBsdfPrincipled', Base_Color=c, Roughness=0.16); p.inputs['Coat Weight'].default_value = 0.6; p.inputs['Coat Roughness'].default_value = 0.06; n.out(p); P.build('pot', m)
    e = Geo(); lathe(e, [(0.31, 0.61), (0.15, 0.625), (0.001, 0.63)]); e.build('soil', earth()); stem = []
    for j in range(5): a = j * 2.4; o = np.array([math.cos(a), math.sin(a), 0]); h = 0.98 + 0.28 * (j % 3) + (0.35 if j == 0 else 0); line = spline([o * 0.07 * (j > 0) + [0, 0, 0.58], o * 0.11 * (j > 0) + [0, 0, 0.58 + h * 0.5], o * 0.20 * (j > 0) + [0, 0, 0.58 + h]], 0.05); tube(S, line, np.linspace(0.030, 0.020, len(line)), 10, 0.2, rnd=0.3); stem.append((line[-1], o))
    j = 0
    for k, (t, o) in enumerate(stem):
        for q in range(7 if k else 9): a = j * 2.39996; frond(L, R, t, a, math.radians(84 - 62 * (q / 8) ** 0.9 + rng.normal(0, 4)), rng.uniform(0.95, 1.25), rng, 34, 0.30, 1.05); j += 1
    S.build('stem', plain_mat('stem', None, 0.5, 0.4, vary=[(0.17, 0.19, 0.06), (0.30, 0.27, 0.10)], bumpy=0.2)); R.build('ribs', plain_mat('palm-rib', None, 0.45, 0.4, vary=[(0.16, 0.20, 0.05), (0.26, 0.28, 0.08)])); L.build('leaves', leaf_mat('areca', [(0.045, 0.100, 0.020), (0.075, 0.145, 0.028), (0.115, 0.195, 0.042), (0.17, 0.25, 0.06)], (0.12, 0.19, 0.06), (0.32, 0.50, 0.05), rough=0.34, gloss=0.55, share=0.30, young=(0.25, 0.27, 0.07))); weeds(rng, 2600, around(rng, 0.24, 0.13))


def bench(rng):
    """A wooden bench, turned a little."""
    B = Geo(); w = 0.80
    for x in (-w + 0.08, w - 0.08):
        beam(B, (x, -0.24, -0.02), (x, -0.24, 0.62), 0.07, 0.07, (0, 1, 0), rng); beam(B, (x, 0.24, -0.02), (x, 0.24, 0.44), 0.07, 0.07, (0, 1, 0), rng); beam(B, (x, 0.24, 0.42), (x, 0.36, 0.92), 0.07, 0.055, (0, 1, 0), rng); beam(B, (x, -0.25, 0.385), (x, 0.25, 0.385), 0.05, 0.07, rng=rng); beam(B, (x, -0.29, 0.635), (x, 0.29, 0.645), 0.08, 0.035, rng=rng); beam(B, (x, -0.22, 0.16), (x, 0.22, 0.16), 0.04, 0.05, rng=rng)
    for y in np.linspace(-0.24, 0.20, 5): beam(B, (-w, y, 0.435), (w, y, 0.435), 0.092, 0.028, rng=rng)
    for q in (0.22, 0.47, 0.72, 0.95): beam(B, (-w, 0.235 + 0.12 * q, 0.42 + 0.50 * q), (w, 0.235 + 0.12 * q, 0.42 + 0.50 * q), 0.024, 0.092, rng=rng)
    beam(B, (-w + 0.08, 0, 0.17), (w - 0.08, 0, 0.17), 0.05, 0.05, rng=rng); turned(B, 13); B.build('timber', timber(1.05, (1.0, 0.76, 0.52)))
    def feet(n): c = np.array([(-w + 0.08, -0.24), (w - 0.08, -0.24), (-w + 0.08, 0.24), (w - 0.08, 0.24)])[rng.integers(0, 4, n)]; t = math.radians(13); c = c @ np.array([[math.cos(t), math.sin(t)], [-math.sin(t), math.cos(t)]]); return np.concatenate([c + rng.normal(size=(n, 2)) * 0.09, np.zeros((n, 1))], 1)
    weeds(rng, 1500, feet, (0.03, 0.11))


def bird(rng, at, way, kind, peck=0.0):
    """A small bird: body, folded wings, tail, bill, eye and legs; [peck] bends it to the ground."""
    G, E, Q = Geo(), Geo(), Geo(); P = np.array([(-0.112, 0, 0.030), (-0.075, 0, 0.040), (-0.050, 0, 0.047), (-0.024, 0, 0.056), (0.0, 0, 0.062), (0.020, 0, 0.069), (0.034, 0, 0.079), (0.044, 0, 0.089), (0.054, 0, 0.0935), (0.063, 0, 0.092), (0.068, 0, 0.0900)]); R = np.array([0.0085, 0.010, 0.0165, 0.0265, 0.0305, 0.0295, 0.0240, 0.0190, 0.0180, 0.0135, 0.0065]); L = spline(P, 0.004); t = np.linspace(0, 1, len(L)); r = np.interp(t, np.linspace(0, 1, 11), R)
    tube(G, L, r, 20, 0.1, cap=True); V = np.array(G.v[0]); G.v[0] = V; mid = np.repeat(L, 21, 0); flat = np.repeat(np.clip((-0.045 - L[:, 0]) / 0.03, 0, 1), 21); V[:, 2] = mid[:, 2] + (V[:, 2] - mid[:, 2]) * (1 - 0.68 * flat); V[:, 1] *= 1 + 0.5 * flat; h = (V[:, 2] - mid[:, 2]) / np.maximum(np.repeat(r, 21), 1e-4); x = V[:, 0]
    tone = np.where(h > 0.15, 0.55, np.where(x > 0.015, 0.28, 0.08)); tone = np.where((x > 0.038) & (h > 0.1), 0.80, tone); tone = np.where((x > 0.040) & (h <= 0.1) & (h > -0.55), 0.10, tone); tone = np.where(x < -0.055, 0.66, tone); G.a[0] = tone + rng.normal(0, 0.02, len(tone)); G.a[1] = G.a[1] * 0 + 0.66; G.a[2] = G.a[2] * 0 + 1.0
    for s in (-1, 1):
        w = blade([0.10, 0.17, 0.165, 0.12, 0.05, 0.0], 0.0, 0.05); m = 7
        for j in range(m): q = j / (m - 1); scatter(G, w, np.array([[0.020 - 0.030 * q, s * (0.0325 - 0.004 * q), 0.079 - 0.014 * q]]), np.array([[-1, s * -0.10, -0.24 - 0.16 * q]]), np.array([[0, s * 1.0, 0.55 - 0.4 * q]]), 0.075 + 0.012 * (1 - q), 0.62 + 0.10 * (j % 2), 0.0, 1.0, wide=1.0)
        scatter(E, ball(8, 10), np.array([[0.058, s * 0.0135, 0.0965]]), np.array([[0, s, 0.0]]), np.array([[0, 0, 1.0]]), 0.0062, 0.5); tube(Q, spline([(0.002, s * 0.011, 0.040), (0.004, s * 0.012, 0.020), (0.000, s * 0.012, 0.002)], 0.01), 0.0016, 6, 0.05)
        for a in (-0.5, 0, 0.5, math.pi): tube(Q, [(0.0, s * 0.012, 0.002), (math.cos(a) * 0.014, s * 0.012 + math.sin(a) * 0.014, 0.001)], 0.0012, 5, 0.05)
    tube(Q, [(0.066, 0, 0.0905), (0.073, 0, 0.0893), (0.082, 0, 0.0875)], [0.0052, 0.0036, 0.0004], 10, 0.05); c, s = math.cos(way), math.sin(way); k = 1.12
    for g in (G, E, Q):
        out = []
        for v in g.v:
            v = np.array(v); f = np.clip((v[:, 2] - 0.012) / 0.03, 0, 1) if g is Q else 1.0; a = peck * f; z0 = 0.045; x, z = v[:, 0].copy(), v[:, 2] - z0; v[:, 0] = x * np.cos(a) + z * np.sin(a); v[:, 2] = np.where(np.asarray(f) > 0, -x * np.sin(a) + z * np.cos(a) + z0, v[:, 2]); out.append(np.stack([v[:, 0] * c - v[:, 1] * s, v[:, 0] * s + v[:, 1] * c, v[:, 2]], -1) * k + np.asarray(at))
        g.v = out
    ramp = {'sparrow': [(0.0, (0.208, 0.188, 0.152)), (0.24, (0.160, 0.132, 0.096)), (0.45, (0.080, 0.046, 0.022)), (0.60, (0.068, 0.034, 0.015)), (0.70, (0.022, 0.014, 0.009)), (0.80, (0.096, 0.046, 0.022)), (1.0, (0.012, 0.010, 0.008))], 'blue': [(0.0, (0.248, 0.232, 0.120)), (0.24, (0.264, 0.216, 0.048)), (0.45, (0.040, 0.068, 0.068)), (0.60, (0.018, 0.050, 0.120)), (0.70, (0.009, 0.022, 0.060)), (0.80, (0.014, 0.056, 0.168)), (1.0, (0.012, 0.012, 0.012))], 'robin': [(0.0, (0.220, 0.200, 0.168)), (0.24, (0.224, 0.068, 0.014)), (0.45, (0.068, 0.048, 0.026)), (0.60, (0.056, 0.042, 0.024)), (0.70, (0.024, 0.018, 0.012)), (0.80, (0.068, 0.048, 0.026)), (1.0, (0.012, 0.010, 0.008))]}[kind]
    m, n = material(kind); col = n.ramp(n.attr('rnd'), ramp); col = n.mix(1.0, col, n.ramp(n.noise(160, 3), [(0.35, (0.72, 0.72, 0.72)), (0.65, (1.2, 1.2, 1.2))]), 'MULTIPLY'); n.out(n('ShaderNodeBsdfPrincipled', Base_Color=col, Roughness=0.75)); G.build(kind, m); E.build('eye', plain_mat('eye', (0.004, 0.004, 0.004), 0.08, 0.6)); Q.build('leg', plain_mat('leg', (0.07, 0.045, 0.03), 0.5))


def birds(rng):
    bird(rng, (-0.24, 0.03, 0), math.radians(-28), 'sparrow'); bird(rng, (0.02, -0.07, 0), math.radians(204), 'blue', 0.55); bird(rng, (0.25, 0.05, 0), math.radians(222), 'robin')
    def bits(n): c = np.array([(-0.24, 0.03), (0.02, -0.07), (0.25, 0.05)])[rng.integers(0, 3, n)]; return np.concatenate([c + rng.normal(size=(n, 2)) * [0.09, 0.05], np.zeros((n, 1))], 1)
    grass_blades(rng, 420, bits, (0.012, 0.035), (0.002, 0.0035)).build('grass', grass_mat(dim=0.8))


def kite(rng):
    """A cloth kite in the wind, its four parts in the garden's blue and green."""
    C, B, T, W = Geo(), Geo(), Geo(), Geo(); top, bot, side = np.array([0, 0, 0.42]), np.array([0, 0, -0.62]), 0.40; n = 14
    for k, (a, b) in enumerate([(top, (side, 0, 0)), (top, (-side, 0, 0)), (bot, (side, 0, 0)), (bot, (-side, 0, 0))]):
        a, b = np.array(a, float), np.array(b, float); v, f, ix = [], [], {}
        for i in range(n + 1):
            for j in range(n + 1 - i): u, w = i / n, j / n; p = a * u + b * w; e = min(u, w, 1 - u - w); p = p + np.array([0, 0.30 * e + 0.012 * math.sin(9 * u + 7 * w + k), 0]) + np.array([0, 0.09 * (abs(p[0]) / side) ** 2, 0]); ix[i, j] = len(v); v.append(p)
        for i in range(n):
            for j in range(n - i):
                f.append((ix[i, j], ix[i + 1, j], ix[i, j + 1]))
                if i + j < n - 1: f.append((ix[i + 1, j], ix[i + 1, j + 1], ix[i, j + 1]))
        C.add(v, np.array(f), rnd=[0.1, 0.9, 0.9, 0.1][k])
    tube(B, [top + [0, -0.012, 0.01], [0, -0.012, 0], bot + [0, -0.012, -0.01]], 0.006, 6, 0.1); tube(B, spline([(-side, 0.09, 0), (0, -0.012, 0), (side, 0.09, 0)], 0.04), 0.006, 6, 0.1); s = np.linspace(0, 1, 60); line = bot + np.stack([0.16 * np.sin(s * 8.0) * s ** 0.6 + 0.22 * s, 0.1 * s, -1.25 * s], -1); tube(T, line, 0.004, 5, 0.1); bow = blade([0.02, 0.22, 0.30, 0.24, 0.05], 0.4, 0.2)
    for j, u in enumerate(np.linspace(0.14, 1.0, 6)):
        i = int(u * 59); d = unit(line[min(i + 1, 59)] - line[i - 1]); o = unit(np.cross(d, [0, 1, 0]))
        for q in (-1, 1): scatter(C, bow, line[i:i + 1], (o * q + d * 0.2)[None], np.array([[0, -1, 0.3 * q]]), 0.115, 0.9 if j % 2 else 0.1)
    tube(W, spline([(0, -0.01, 0.10), (0.02, -0.30, -0.02), (0.05, -0.75, -0.55), (0.12, -1.3, -1.35), (0.20, -1.7, -2.1)], 0.05), 0.0022, 5, 0.1); tilt = math.radians(-24)
    for g in (C, B, T): c, z = math.cos(tilt), math.sin(tilt); m = np.array([[c, 0, -z], [0, 1, 0], [z, 0, c]]); g.v = [np.asarray(v) @ m for v in g.v]
    m, n = material('cloth'); c = n.ramp(n.attr('rnd'), [(0.0, (0.008, 0.095, 0.42)), (0.45, (0.008, 0.095, 0.42)), (0.55, (0.30, 0.56, 0.085)), (1.0, (0.30, 0.56, 0.085))]); x = n('ShaderNodeMixShader'); n.set(x, 'i0', 0.42); n.set(x, 'i1', n('ShaderNodeBsdfPrincipled', Base_Color=c, Roughness=0.65)); n.set(x, 'i2', n('ShaderNodeBsdfTranslucent', Color=c)); n.out(x); C.build('cloth', m); B.build('spars', plain_mat('spar', (0.40, 0.26, 0.13), 0.6)); T.build('cord', plain_mat('cord', (0.75, 0.72, 0.65), 0.8)); W.build('string', bpy.data.materials['cord'])


BOARD = [(-0.56, 0.72), (0.56, 0.72), (0.56, 1.22), (-0.56, 1.22)]


def sign(rng):
    """A wooden sign whose board waits for a name: it looks straight at us."""
    B, P = Geo(), Geo()
    for x in (-0.44, 0.44): beam(P, (x, 0.05, -0.05), (x, 0.05, 1.32), 0.075, 0.06, (0, 1, 0), rng)
    h = 0.50 / 3
    for j in range(3): z = 0.72 + h * (j + 0.5); beam(B, (-0.58 - 0.01 * (j % 2), 0, z), (0.58 + 0.012 * ((j + 1) % 2), 0, z), 0.030, h - 0.006, rng=rng, soft=0.10)
    P.build('timber', timber(0.85, (1.0, 0.82, 0.62))); B.build('board', skin_mat('board', 'wood_planks_grey', tint=(1.0, 0.84, 0.62), tone=4.4, sat=0.5, bump=0.4, deep=0.003, stain=0.10, size='1k', rough=0.7))
    def feet(n): return np.stack([rng.choice([-0.44, 0.44], n) + rng.normal(0, 0.09, n), 0.05 + rng.normal(0, 0.08, n), np.zeros(n)], -1)
    weeds(rng, 1400, feet, (0.04, 0.14))


KINDS = dict(flowers=flowers, arch=arch, well=well, fountain=fountain, lantern=lantern, lantern_lit=lambda rng: lantern(rng, True), potpalm=potpalm, bench=bench, birds=birds, kite=kite, sign=sign)
