"""The five trees, from the seedling to the one that bears."""
import math
import numpy as np
from common import *
from grow import *


def lobed(lobes, points=34, floor=0.30, stalk=0.32, tooth=0.0, cup=0.10, droop=0.22, back=158):
    """A leaf with fingers, one long from the end of its stalk: [lobes] are (angle, length, breadth) in degrees from the tip."""
    th = np.radians(np.linspace(-back, back, points)); r = np.full(points, floor)
    for a, l, w in lobes: r = np.maximum(r, l * np.exp(-np.abs((np.degrees(th) - a) / w) ** 1.7))
    if tooth: r = r * (1 + tooth * np.where(np.arange(points) % 2, 1, -1))
    r[0] = r[-1] = floor * 0.75; near = np.min([np.abs(np.degrees(th) - a) for a, _, _ in lobes], 0) / 30; v, uv = [(0, 0, 0)], [(0.5, 0.0)]
    for q in (0.5, 1.0):
        for i in range(points): x = r[i] * q; v.append((math.sin(th[i]) * x, math.cos(th[i]) * x, cup * x * min(1, near[i]) - droop * x * x)); uv.append((0.5 + 0.45 * min(1, near[i]) * q + (0 if near[i] > 0.12 else 0), q))
    f3 = [(0, i + 2, i + 1) for i in range(points - 1)]; f4 = [(1 + i, 2 + i, points + 2 + i, points + 1 + i) for i in range(points - 1)]; v = np.array(v); v[:, 1] += stalk; n = len(v); w = 0.012
    v = np.concatenate([v, [(-w, 0, 0.0), (w, 0, 0.0), (w, stalk, 0), (-w, stalk, 0)]]); uv += [(0.5, 0)] * 4; f4.append((n, n + 1, n + 2, n + 3)); return v, [np.array(f3)[:, ::-1], np.array(f4)[:, ::-1]], np.array(uv)


OLIVE_LEAF = blade([0.0, 0.085, 0.112, 0.082, 0.0], 0.22, 0.10)
POME_LEAF = blade([0.0, 0.10, 0.165, 0.15, 0.0], 0.30, 0.22)
FIG_LEAF = lobed([(0, 0.98, 27), (-54, 0.88, 25), (54, 0.88, 25), (-108, 0.64, 28), (108, 0.64, 28)], 41, 0.50, 0.42, cup=0.12)
VINE_LEAF = lobed([(0, 0.92, 36), (-58, 0.84, 33), (58, 0.84, 33), (-114, 0.70, 34), (114, 0.70, 34)], 45, 0.60, 0.50, tooth=0.05, cup=0.12, droop=0.28)


def grown(T, rng):
    """Stems out of the ground, limbs towards the great masses of the crown, and then twigs wherever there is light."""
    pos, par, tops, step = [], [], [], T['step']; k = T['h'] / 4.2
    for st in T['stems']:
        line = spline(st, step); first = len(pos)
        for j, x in enumerate(line): pos.append(x); par.append(-1 if j == 0 else first + j - 1)
        tops.append(len(pos) - 1)
    fixed = len(pos); big = sorted(T['blobs'], key=lambda q: -np.prod(q[1]))[:T['limbs']]
    for q, (c, _) in enumerate(big):
        c = np.array(c, float); top = min(tops, key=lambda t: np.linalg.norm((pos[t] - c)[:2]) + 0.25 * sum(1 for x in par if x == t)); top = max(0, top - q % 2); a = pos[top]; e = a + (c - a) * T.get('go', 0.72); m = (a + e) / 2 + rng.normal(size=3) * 0.11 * k + np.array([*(c - a)[:2] * 0.10, -0.03 * k]); last = top
        for x in spline([a, m, e], step)[1:]: pos.append(x + rng.normal(size=3) * 0.012 * k); par.append(last); last = len(pos) - 1
    pos, par = reach(pos, par, crown(T['blobs'], T['lit'], rng, T.get('hollow', 0.45)), rng, step, 0.8 * max(k, 0.55), T['near'], T.get('rise', 0.10), T.get('wild', 0.28)); r = girth(par, T.get('tip', 0.0021), T['base']); return soften(pos, par, fixed), par, r


def twigs(T, pos, par, r, n, rng, mid, lift=0.12, away_=0.5, thin=0.0052):
    i, P, d, away, tip = out_of(pos, par, r, thin, mid); w = np.where(tip, 2.2, 1.0); s = rng.choice(len(P), n, replace=len(P) < n, p=w / w.sum()); return P[s], d[s] * 0.75 + away[s] * away_ + rng.normal(size=(n, 3)) * 0.42 + np.array([0, 0, lift])


def outermost(P, mid, size, n, rng, front=0.10):
    """The places on the outside of the crown, those before us first."""
    return np.argsort(-(np.linalg.norm((P - mid) / np.asarray(size), axis=1) - front * (P - mid)[:, 1] + rng.normal(size=len(P)) * 0.12))[:n]


def seedling(tmpl, size, rng, W, L, high=0.40, count=8, long=(0.05, 0.13), pair=True, face=0.4):
    P = spline([(0, 0, -0.02), (0.012, 0, 0.3 * high), (-0.006, 0.008, 0.65 * high), (0.01, 0, high)], 0.03); tube(W, P, np.linspace(0.006, 0.002, len(P)), 8, 0.1); at = P[3:]; m = len(at); d = unit(np.stack([np.cos(np.arange(m) * 2.4), np.sin(np.arange(m) * 2.4), np.full(m, 0.9)], -1)); shoots(L, W, tmpl, at, d, rng, long, count, size, pair=pair, face=face, tipped=0.8); foot(0.16, rng, 0.6, (0.02, 0.055))


# ——— olive ———
def olive(state, who, rng):
    leaf_m = leaf_mat('olive-leaf', [(0.052, 0.080, 0.024), (0.080, 0.116, 0.038), (0.120, 0.160, 0.060), (0.180, 0.215, 0.100)], (0.27, 0.325, 0.20), (0.24, 0.30, 0.075), rough=0.38, gloss=0.55, share=0.2, young=(0.24, 0.29, 0.12))
    bark_m = skin_mat('olive-bark', 'bark_willow_02', tint=(0.92, 0.82, 0.70), tone=0.62, sat=0.8, bump=1.0, deep=0.05); fruit_m = plain_mat('olive-fruit', None, 0.32, 0.6, vary=[(0.010, 0.006, 0.014), (0.022, 0.010, 0.026), (0.055, 0.016, 0.040), (0.10, 0.075, 0.03)]); W, L, F = Geo(), Geo(), Geo(); b = who == 'b'
    if state == 1: seedling(OLIVE_LEAF, 0.058, rng, W, L)
    else:
        if state == 2: T = dict(h=1.7, base=0.032, stems=[[(0, 0, -0.05), (0.01, 0, 0.2), (-0.015, 0, 0.45), (0.01, 0, 0.62)]], lit=700, blobs=[((0, 0, 1.18), (0.50, 0.46, 0.50)), ((0.2, -0.1, 1.4), (0.3, 0.3, 0.28)), ((-0.24, 0.1, 1.0), (0.3, 0.3, 0.28))], limbs=3, step=0.05, near=0.10)
        elif state == 3: T = dict(h=3.0, base=0.085, stems=[[(0, 0, -0.06), (0.01, 0, 0.1), (-0.04, 0.02, 0.4), (0.05, 0, 0.68), (0.055, 0, 0.85)]], lit=1900, blobs=[((-0.45, 0.0, 1.85), (0.62, 0.62, 0.55)), ((0.48, 0.1, 1.95), (0.66, 0.62, 0.58)), ((0.05, -0.25, 2.35), (0.62, 0.6, 0.52)), ((0.0, 0.45, 2.0), (0.6, 0.5, 0.5)), ((0.0, -0.4, 1.65), (0.5, 0.4, 0.35))], limbs=3, step=0.065, near=0.13)
        elif not b: T = dict(h=4.2, base=0.235, stems=[[(0, 0, -0.06), (0.01, 0, 0.12), (-0.06, 0.03, 0.45), (0.03, -0.02, 0.78), (0.07, 0, 1.0)]], limbs=3, step=0.07, near=0.145, lit=3900, blobs=[((-1.12, 0.05, 2.25), (0.78, 0.78, 0.66)), ((-0.62, -0.35, 3.05), (0.80, 0.78, 0.62)), ((0.22, 0.25, 3.45), (0.90, 0.85, 0.62)), ((0.98, -0.12, 2.85), (0.82, 0.80, 0.70)), ((1.22, 0.3, 2.05), (0.62, 0.66, 0.50)), ((0.25, -0.72, 2.45), (0.78, 0.62, 0.62)), ((-0.35, 0.8, 2.5), (0.8, 0.6, 0.6)), ((-0.55, -0.7, 1.85), (0.5, 0.42, 0.36))])
        else: T = dict(h=4.2, base=0.155, stems=[[(-0.07, 0, -0.06), (-0.09, 0, 0.12), (-0.20, 0.03, 0.45), (-0.30, -0.02, 0.8), (-0.46, 0, 1.12)], [(0.10, 0.03, -0.06), (0.13, 0.03, 0.12), (0.20, 0.05, 0.4), (0.40, 0.02, 0.72), (0.52, 0, 0.98)]], limbs=5, step=0.07, near=0.145, lit=3900, blobs=[((-0.95, -0.2, 2.75), (0.88, 0.80, 0.72)), ((0.0, 0.2, 3.40), (0.95, 0.85, 0.66)), ((1.02, 0.0, 2.45), (0.86, 0.80, 0.66)), ((0.62, -0.5, 3.05), (0.70, 0.66, 0.55)), ((-1.32, 0.2, 1.95), (0.60, 0.62, 0.46)), ((-0.1, -0.75, 2.2), (0.74, 0.55, 0.52)), ((0.1, 0.9, 2.5), (0.9, 0.6, 0.65)), ((1.35, -0.2, 1.75), (0.48, 0.5, 0.36))])
        k = T['h'] / 4.2; mid = np.mean([c for c, _ in T['blobs']], 0); pos, par, r = grown(T, rng); wood(W, pos, par, r, gnarl(8 if b else 3, 0.17, 1.3, 0.65, 0.26, 0.22 * k) if state > 2 else gnarl(4, 0.05, 1, 0.4, 0.05, 0.05), 0.025, 0.5)
        P, way = twigs(T, pos, par, r, {2: 900, 3: 2900}.get(state, 6600), rng, mid); q, _, _ = shoots(L, W, OLIVE_LEAF, P, way, rng, (0.13, 0.30), 14, 0.066, spread=0.85, pair=True, bend=-0.35, face=0.5)
        if state == 5: pick = outermost(P, mid, (1.8, 1.5, 1.2), 760, rng); m = 3; a = np.repeat(q[pick, 5], m, 0) + rng.normal(size=(len(pick) * m, 3)) * 0.022; scatter(F, ball(8, 10, lambda t: 0.40 * math.sin(math.pi * t) ** 0.62), a, np.array([0, 0, -1.0]) + rng.normal(size=a.shape) * 0.25, rng.normal(size=a.shape), rng.uniform(0.030, 0.040, len(a)), np.repeat(rng.random(len(pick)) ** 1.3, m) * 0.8 + rng.random(len(a)) * 0.2)
        foot(0.36 + 0.42 * k, rng, 1.25)
    W.build('wood', bark_m); L.build('leaves', leaf_m); F.build('fruit', fruit_m)


# ——— fig ———
def fig(state, who, rng):
    leaf_m = leaf_mat('fig-leaf', [(0.032, 0.070, 0.014), (0.050, 0.100, 0.018), (0.076, 0.136, 0.024), (0.115, 0.178, 0.036)], (0.085, 0.135, 0.042), (0.26, 0.42, 0.03), rough=0.66, gloss=0.12, share=0.33, young=(0.16, 0.25, 0.06), rib=0.4)
    bark_m = skin_mat('fig-bark', 'japanese_hackberry_bark', tint=(1.0, 0.95, 0.86), tone=0.92, sat=0.45, bump=0.45, deep=0.015); fruit_m = plain_mat('fig-fruit', None, 0.42, 0.45, vary=[(0.030, 0.008, 0.040), (0.060, 0.012, 0.065), (0.115, 0.020, 0.085), (0.16, 0.045, 0.075)], coat=0.1, bumpy=0.15); W, L, F = Geo(), Geo(), Geo(); b = who == 'b'
    if state == 1: seedling(FIG_LEAF, 0.105, rng, W, L, 0.34, 2, (0.03, 0.06), False, 0.8)
    else:
        if state == 2: T = dict(h=1.7, base=0.034, stems=[[(0, 0, -0.05), (0.02, 0, 0.25), (-0.02, 0, 0.5)]], lit=260, blobs=[((0.05, 0, 1.05), (0.50, 0.46, 0.42)), ((-0.25, -0.1, 0.85), (0.32, 0.3, 0.26)), ((0.2, 0.1, 1.35), (0.3, 0.3, 0.24))], limbs=3, step=0.06, near=0.15)
        elif state == 3: T = dict(h=2.8, base=0.06, stems=[[(-0.03, 0, -0.05), (-0.09, 0, 0.3), (-0.26, 0.02, 0.75)], [(0.05, 0.02, -0.05), (0.10, 0, 0.35), (0.24, -0.04, 0.8)]], lit=640, blobs=[((-0.6, 0, 1.5), (0.62, 0.6, 0.5)), ((0.62, 0.05, 1.55), (0.64, 0.6, 0.52)), ((0, -0.1, 2.05), (0.72, 0.66, 0.5)), ((0, -0.5, 1.3), (0.55, 0.4, 0.38)), ((0, 0.5, 1.6), (0.7, 0.45, 0.5))], limbs=4, step=0.075, near=0.17)
        elif not b: T = dict(h=3.8, base=0.095, stems=[[(-0.05, 0, -0.05), (-0.12, 0, 0.3), (-0.42, 0.05, 0.85)], [(0.06, 0.03, -0.05), (0.10, 0.02, 0.4), (0.22, 0.05, 1.0)], [(0.02, -0.08, -0.05), (0.14, -0.16, 0.3), (0.46, -0.25, 0.72)]], lit=1250, blobs=[((-1.25, 0, 1.75), (0.78, 0.76, 0.62)), ((-0.62, -0.2, 2.6), (0.82, 0.78, 0.62)), ((0.35, 0.1, 2.95), (0.86, 0.80, 0.62)), ((1.15, 0, 2.15), (0.84, 0.78, 0.66)), ((0.2, -0.75, 1.75), (0.85, 0.55, 0.55)), ((0, 0.8, 2.1), (1.0, 0.55, 0.65)), ((1.45, -0.2, 1.45), (0.5, 0.5, 0.36))], limbs=6, step=0.085, near=0.19, rise=0.14)
        else: T = dict(h=3.8, base=0.10, stems=[[(-0.02, 0, -0.05), (-0.03, 0, 0.35), (-0.16, 0.05, 0.9)], [(0.08, 0.0, -0.05), (0.24, 0.02, 0.32), (0.58, 0.05, 0.75)]], lit=1250, blobs=[((-1.05, -0.1, 2.2), (0.86, 0.78, 0.68)), ((-0.15, 0.1, 3.0), (0.86, 0.80, 0.60)), ((0.85, -0.05, 2.6), (0.80, 0.76, 0.62)), ((1.35, 0, 1.75), (0.70, 0.70, 0.55)), ((-0.35, -0.75, 1.7), (0.85, 0.52, 0.5)), ((0.1, 0.8, 2.1), (1.0, 0.55, 0.65)), ((-1.5, 0.1, 1.45), (0.46, 0.5, 0.36))], limbs=5, step=0.085, near=0.19, rise=0.14)
        k = T['h'] / 3.8; T['tip'] = 0.0042; mid = np.mean([c for c, _ in T['blobs']], 0); pos, par, r = grown(T, rng); wood(W, pos, par, r, gnarl(6, 0.10, 0.4, 0.45, 0.06, 0.16 * k), 0.022, 0.6)
        P, way = twigs(T, pos, par, r, {2: 85, 3: 330}.get(state, 720), rng, mid, 0.25, 0.6, 0.012); q, _, _ = shoots(L, W, FIG_LEAF, P, way, rng, (0.10, 0.26), 6, 0.158, spread=1.25, bend=-0.2, face=1.15, stem=0.0042, tipped=0.5, curl=(0.5, 1.7), first=0.2)
        if state == 5: pick = outermost(P, mid, (2.0, 1.4, 1.2), 210, rng, 0.75); m = 2; a = np.repeat(q[pick, 1], m, 0) + rng.normal(size=(len(pick) * m, 3)) * [0.045, 0.045, 0.02]; a[:, 1] -= 0.08; scatter(F, ball(12, 14, lambda t: 0.10 * math.sin(math.pi * min(1, t * 1.5)) * (t < 0.3) + (0.415 * math.sin(math.pi * np.clip((t - 0.10) / 0.90, 0, 1) ** 1.75) ** 0.72 if t > 0.1 else 0.0) * min(1, 0.35 + t * 1.2)), a, np.array([0, -0.25, -0.9]) + rng.normal(size=a.shape) * 0.30, rng.normal(size=a.shape), rng.uniform(0.080, 0.105, len(a)), rng.random(len(a)))
        foot(0.34 + 0.40 * k, rng, 1.25)
    W.build('wood', bark_m); L.build('leaves', leaf_m); F.build('fruit', fruit_m)


# ——— pomegranate ———
def pome_fruit():
    """Round, a little flat, and at its end the small crown with its teeth."""
    v, f, uv = ball(12, 18, lambda t: 0.50 * math.sin(math.pi * min(1, t / 0.88)) ** 0.60 if t < 0.84 else 0.12 + 0.03 * (t - 0.84) / 0.16); lon = 19; tip = np.arange(len(v)) >= 12 * lon; v[tip, 1] += np.where(np.arange(lon) % 3 == 0, 0.05, -0.02); v[:, 1] *= 0.98; uv[:, 1] = np.where(v[:, 1] > 0.85, 1.0, uv[:, 1] * 0.8); return v, f, uv


def pomegranate(state, who, rng):
    leaf_m = leaf_mat('pome-leaf', [(0.034, 0.075, 0.014), (0.056, 0.112, 0.018), (0.085, 0.150, 0.026), (0.13, 0.20, 0.036)], (0.10, 0.16, 0.05), (0.30, 0.46, 0.04), rough=0.26, gloss=0.65, share=0.28, young=(0.24, 0.20, 0.055))
    bark_m = skin_mat('pome-bark', 'bark_brown_02', tint=(0.95, 0.90, 0.82), tone=0.95, sat=0.6, bump=0.8, deep=0.02)
    fruit_m, n = material('pome-fruit'); c = n.ramp(n.attr('rnd'), [(0, (0.25, 0.006, 0.010)), (0.5, (0.38, 0.012, 0.012)), (0.85, (0.46, 0.035, 0.016)), (1, (0.50, 0.095, 0.025))]); c = n.mix(n.ramp(n.noise(26, 4), [(0.46, (0, 0, 0)), (0.75, (0.55, 0.55, 0.55))]), c, (0.50, 0.13, 0.035)); p = n('ShaderNodeBsdfPrincipled', Base_Color=c, Roughness=0.30); p.inputs['Specular IOR Level'].default_value = 0.55; p.inputs['Coat Weight'].default_value = 0.15; n.out(p); W, L, F = Geo(), Geo(), Geo(); b = who == 'b'
    if state == 1: seedling(POME_LEAF, 0.052, rng, W, L)
    else:
        if state == 2: T = dict(h=1.6, base=0.022, stems=[[(-0.01, 0, -0.05), (-0.03, 0, 0.25), (-0.08, 0, 0.45)], [(0.02, 0, -0.05), (0.05, 0, 0.25), (0.10, 0, 0.5)]], lit=620, blobs=[((0, 0, 0.98), (0.42, 0.40, 0.46)), ((0.16, -0.05, 1.28), (0.26, 0.26, 0.28)), ((-0.18, 0.05, 1.12), (0.26, 0.26, 0.30))], limbs=3, step=0.05, near=0.10, rise=0.25)
        elif state == 3: T = dict(h=2.6, base=0.045, stems=[[(-0.02, 0, -0.05), (-0.06, 0, 0.3), (-0.2, 0, 0.7)], [(0.03, 0.02, -0.05), (0.06, 0, 0.35), (0.05, 0.03, 0.8)], [(0.05, -0.02, -0.05), (0.14, -0.02, 0.3), (0.3, 0, 0.62)]], lit=1700, blobs=[((-0.42, 0, 1.45), (0.50, 0.50, 0.52)), ((0.42, 0.05, 1.5), (0.52, 0.5, 0.54)), ((0.02, -0.1, 1.95), (0.55, 0.52, 0.50)), ((0, -0.38, 1.2), (0.5, 0.36, 0.4)), ((0, 0.4, 1.5), (0.55, 0.4, 0.5))], limbs=4, step=0.06, near=0.12, rise=0.22)
        elif not b: T = dict(h=3.6, base=0.072, stems=[[(-0.04, 0, -0.05), (-0.09, 0, 0.35), (-0.30, 0.03, 0.9)], [(0.03, 0.03, -0.05), (0.03, 0.04, 0.4), (0.05, 0.06, 1.05)], [(0.08, -0.03, -0.05), (0.20, -0.05, 0.35), (0.44, -0.05, 0.85)]], lit=3700, blobs=[((-0.80, 0, 1.85), (0.66, 0.68, 0.70)), ((-0.36, -0.2, 2.65), (0.64, 0.64, 0.62)), ((0.36, 0.1, 2.95), (0.62, 0.62, 0.60)), ((0.82, 0, 2.15), (0.68, 0.66, 0.70)), ((0.0, -0.55, 1.7), (0.72, 0.48, 0.62)), ((0, 0.6, 2.1), (0.8, 0.5, 0.7)), ((1.05, -0.1, 1.4), (0.42, 0.45, 0.40))], limbs=6, step=0.065, near=0.135, rise=0.2)
        else: T = dict(h=3.6, base=0.078, stems=[[(-0.05, 0, -0.05), (-0.16, 0, 0.35), (-0.42, 0.03, 0.8)], [(0.04, 0.03, -0.05), (0.10, 0.04, 0.4), (0.18, 0.06, 1.0)]], lit=3700, blobs=[((-0.92, -0.05, 2.0), (0.70, 0.66, 0.72)), ((-0.25, 0.1, 2.9), (0.70, 0.66, 0.62)), ((0.55, -0.1, 2.55), (0.70, 0.66, 0.66)), ((0.95, 0, 1.75), (0.58, 0.60, 0.58)), ((-0.15, -0.6, 1.75), (0.70, 0.46, 0.60)), ((0, 0.6, 2.1), (0.8, 0.5, 0.7)), ((-1.15, 0, 1.3), (0.40, 0.45, 0.36))], limbs=5, step=0.065, near=0.135, rise=0.2)
        k = T['h'] / 3.6; mid = np.mean([c for c, _ in T['blobs']], 0); pos, par, r = grown(T, rng); wood(W, pos, par, r, gnarl(12, 0.16, 1.4, 0.4, 0.16, 0.14 * k), 0.02, 0.4)
        P, way = twigs(T, pos, par, r, {2: 850, 3: 2700}.get(state, 6200), rng, mid, 0.18, 0.55); q, _, _ = shoots(L, W, POME_LEAF, P, way, rng, (0.12, 0.30), 14, 0.060, spread=0.9, pair=True, bend=-0.25, face=0.45, tipped=0.3)
        if state == 5: pick = rng.permutation(outermost(P, mid, (1.4, 1.1, 1.25), 1300, rng, 0.75)); far = [];
        if state == 5:
            for i in pick:
                if len(far) < 46 and all(np.linalg.norm(q[i, 9] - x) > 0.24 for x in far): far.append(q[i, 9])
            a = np.array(far) + [0, -0.09, -0.02]; scatter(F, pome_fruit(), a, np.array([0, -0.12, -1.0]) + rng.normal(size=a.shape) * 0.22, rng.normal(size=a.shape), rng.uniform(0.105, 0.135, len(a)), rng.random(len(a)))
        foot(0.32 + 0.40 * k, rng, 1.25)
    W.build('wood', bark_m); L.build('leaves', leaf_m); F.build('fruit', fruit_m)


# ——— date palm ———
def frond(L, S, base, az, el, long, rng, pairs=62, leaf=0.40, sag=0.9):
    """One frond: a rib that bends under its own weight, and two rows of blades that stand up from it in a V."""
    t = np.linspace(0, 1, 22); out = np.array([math.cos(az), math.sin(az), 0]); ang = el - sag * t ** 1.6 * (0.55 + 0.45 * math.cos(el)); d = np.cos(ang)[:, None] * out + np.sin(ang)[:, None] * np.array([0, 0, 1.0]); P = np.asarray(base) + np.concatenate([[[0, 0, 0]], np.cumsum(d[:-1] * long / 21, 0)]); side = np.array([-math.sin(az), math.cos(az), 0]); side = unit(side + np.array([0, 0, 1]) * rng.normal(0, 0.16)); P = P + side * (rng.normal(0, 0.06) * long * t ** 2)[:, None]
    tube(S, P, 0.024 * (long / 2.5) * (1 - 0.86 * t) + 0.002, 7, 0.1, rnd=rng.random()); s = 0.16 + 0.84 * (np.arange(pairs) + 0.5) / pairs; Q = np.stack([np.interp(s, t, P[:, i]) for i in range(3)], -1); D = unit(np.stack([np.interp(s, t, d[:, i]) for i in range(3)], -1)); up = unit(np.cross(D, np.cross(np.array([0, 0, 1.0]) + out * 0.02, D)) + 1e-6)
    size = leaf * np.clip(np.minimum((s - 0.10) / 0.22, 1) ** 0.6 * (1 - 0.62 * np.clip((s - 0.55) / 0.45, 0, 1) ** 1.5), 0.2, 1)
    for sgn in (-1, 1):
        lat = unit(np.cross(D, up)) * sgn; go = 0.62 + 0.55 * s; w = D * np.sin(go)[:, None] + lat * np.cos(go)[:, None] + up * (0.42 - 0.2 * s)[:, None] + rng.normal(size=Q.shape) * 0.085; scatter(L, PALM_BLADE, Q, w, up + lat * -0.55 + rng.normal(size=Q.shape) * 0.18, size * rng.uniform(0.86, 1.1, pairs), rng.random() * 0.5 + rng.random(pairs) * 0.5, float(rng.random() < 0.12) * 0.5, rng.uniform(0.4, 1.8, pairs))


PALM_BLADE = blade([0.012, 0.030, 0.034, 0.026, 0.0], 0.55, 0.16)


def palm(state, who, rng):
    leaf_m = leaf_mat('palm-leaf', [(0.050, 0.082, 0.030), (0.075, 0.115, 0.042), (0.105, 0.150, 0.060), (0.155, 0.195, 0.085)], (0.12, 0.155, 0.08), (0.25, 0.36, 0.07), rough=0.36, gloss=0.55, share=0.24, young=(0.24, 0.21, 0.09)); rib_m = plain_mat('palm-rib', None, 0.45, 0.4, vary=[(0.13, 0.15, 0.05), (0.22, 0.22, 0.08), (0.30, 0.25, 0.10)])
    boot_m = skin_mat('palm-boot', 'palm_tree_bark', tint=(0.92, 0.80, 0.66), tone=0.9, sat=0.75, bump=0.9, deep=0.02, size='1k'); W, L, S, F, K = Geo(), Geo(), Geo(), Geo(), Geo(); b = who == 'b'
    if state == 1:
        for j in range(7): a = j * 2.4; e = 1.35 - 0.10 * j; s = 0.40 - 0.02 * j; scatter(L, blade([0.02, 0.045, 0.055, 0.04, 0.0], 0.5, 0.45), np.zeros((1, 3)), np.array([[math.cos(a) * math.cos(e), math.sin(a) * math.cos(e), math.sin(e)]]), np.array([[math.cos(a) * -1, math.sin(a) * -1, 0.5]]) * -1, s, 0.4 + 0.08 * j, 0.0, 1.0)
        foot(0.16, rng, 0.6, (0.02, 0.055))
    else:
        H, n, long, leaf, pairs = {2: (0.14, 24, 1.30, 0.30, 44), 3: (1.05, 40, 1.95, 0.36, 54)}.get(state, (3.05 if not b else 2.75, 62, 2.50, 0.42, 64)); R = {2: 0.10, 3: 0.19}.get(state, 0.205); lean = {2: 0.0, 3: 0.03}.get(state, 0.10 if not b else -0.16)
        core = spline([(0, 0, -0.05), (lean * 0.35, 0, H * 0.4), (lean, 0, H * 0.8), (lean * 1.05, 0, H + 0.12)], 0.05); tube(W, core, R * (0.86 + 0.28 * np.exp(-core[:, 2] / 0.22)) * np.clip((H + 0.22 - core[:, 2]) / 0.2, 0.3, 1), 24, 0.6); top = core[-1]
        m = int(H / 0.0118) if state > 2 else 16; boot = np.array([(-0.5, 0, 0.0), (0.5, 0, 0.0), (0.40, 0.55, 0.26), (-0.40, 0.55, 0.26), (-0.30, 1.0, 0.52), (0.30, 1.0, 0.52), (-0.36, 0.0, -0.22), (0.36, 0.0, -0.22), (0.26, 0.98, 0.30), (-0.26, 0.98, 0.30)]); bf = [np.array([(0, 1, 2, 3), (3, 2, 5, 4), (4, 5, 8, 9), (7, 6, 9, 8), (1, 7, 8, 5), (6, 0, 4, 9)])]; z = np.linspace(0.02, H + 0.06, m); a = np.arange(m) * 2.39996; o = np.stack([np.cos(a), np.sin(a), np.zeros(m)], -1); c = np.stack([np.interp(z, core[:, 2], core[:, i]) for i in range(3)], -1); up = np.clip((z - H + 0.7) / 0.7, 0, 1); rr = R * (0.86 + 0.22 * np.exp(-z / 0.22)); s = (0.15 + 0.10 * up) * (R / 0.205) ** 0.5
        scatter(W, (boot, bf, boot[:, :2] * 0.9), c + o * (rr * 0.90)[:, None], np.array([0, 0, 1.0]) + o * (0.10 + 0.30 * up)[:, None] + rng.normal(size=(m, 3)) * 0.07, o, s * rng.uniform(0.8, 1.15, m), rng.random(m), 0, 1.0, wide=0.95)
        for j in range(n): q = (j + 0.5) / n; el = math.radians(87 - (118 if state < 4 else 92) * q ** 1.05 + rng.normal(0, 4)); frond(L, S, top + np.array([0, 0, -0.10 - 0.26 * q * min(1, H)]) + 0.07 * np.array([math.cos(j * 2.39996), math.sin(j * 2.39996), 0]), j * 2.39996 + rng.normal(0, 0.12), max(el, math.radians(-30 if state > 3 else -8)), long * rng.uniform(0.88, 1.06) * (0.72 + 0.28 * min(1, q * 4)), rng, pairs, leaf, (0.95 if state == 3 else 0.86) if state > 2 else 0.75)
        if state == 5:
            g = [-1.95, -1.25, -0.55, -2.6, 0.25, 2.9, 1.0, 2.0, -1.6, -0.9]
            for j, a in enumerate(g):
                a += rng.normal(0, 0.12); o = np.array([math.cos(a), math.sin(a), 0]); out = rng.uniform(0.46, 0.62); drop = rng.uniform(0.62, 0.88) + 0.14 * (j > 7); st = top + np.array([0, 0, -0.12]); e = st + o * out + np.array([0, 0, -drop]); arm = spline([st, st + o * out * 0.55 + np.array([0, 0, 0.13]), st + o * out * 0.92 + np.array([0, 0, -drop * 0.35]), e], 0.04); tube(K, arm, np.linspace(0.024, 0.014, len(arm)), 8, 0.1, rnd=0.8); ripe = rng.uniform(0.05, 0.95)
                for y in range(54):
                    f = arm[-1] + np.array([0, 0, rng.uniform(0, 0.20)]); w = unit(rng.normal(size=3) * [1, 1, 0.2] + o * 0.25); l = rng.uniform(0.30, 0.50); r0 = rng.uniform(0.04, 0.17); u = np.linspace(0, 1, 9)[:, None]; line = f + w * r0 * np.sin(u * 1.6) + np.array([0, 0, -1.0]) * l * u ** 1.25; tube(K, line, 0.0035, 4, 0.05, rnd=0.9); v = np.linspace(0.16, 1, 13); at = np.stack([np.interp(v, u[:, 0], line[:, i]) for i in range(3)], -1); turn = v * 40 + rng.uniform(0, 6); off = np.stack([np.cos(turn), np.sin(turn), np.zeros(13)], -1)
                    scatter(F, ball(7, 9, lambda t: 0.33 * math.sin(math.pi * t) ** 0.55), at + off * 0.004, off * 0.8 + np.array([0, 0, -0.8]) + rng.normal(size=(13, 3)) * 0.25, rng.normal(size=(13, 3)), rng.uniform(0.042, 0.052, 13), np.clip(ripe + rng.normal(0, 0.16, 13) + 0.12 * (v - 0.5), 0, 1))
        foot({2: 0.44, 3: 0.52}.get(state, 0.62), rng, 1.25)
    W.build('trunk', boot_m); L.build('leaves', leaf_m); S.build('ribs', rib_m); K.build('stalks', plain_mat('stalk', None, 0.5, 0.4, vary=[(0.3, 0.2, 0.05), (0.52, 0.27, 0.045)])); F.build('fruit', plain_mat('date', None, 0.30, 0.55, vary=[(0.62, 0.33, 0.045), (0.55, 0.22, 0.030), (0.30, 0.085, 0.020), (0.115, 0.034, 0.014)], coat=0.2))


# ——— grapevine ———
def beam(g, a, b, w, h, up=(0, 0, 1), rng=None, over=0.0, soft=0.12):
    """A squared timber, its edges worn."""
    a, b = np.asarray(a, float), np.asarray(b, float); d = unit(b - a); a, b = a - d * over, b + d * over; s = np.cross(d, up); s = unit(s if np.linalg.norm(s) > 1e-3 else np.cross(d, [1, 0, 0])); u = np.cross(s, d); c = soft * min(w, h); n = max(3, int(np.linalg.norm(b - a) / 0.12)); t = np.linspace(0, 1, n); X = np.array([-w / 2, -w / 2 + c, w / 2 - c, w / 2, w / 2, w / 2 - c, -w / 2 + c, -w / 2]); Y = np.array([-h / 2 + c, -h / 2, -h / 2, -h / 2 + c, h / 2 - c, h / 2, h / 2, h / 2 - c]); ph = rng.uniform(0, 99) if rng is not None else 0
    P = a + (b - a) * t[:, None]; wob = 0.05 * min(w, h) * np.stack([noise(np.stack([t * n * 0.35 + ph, np.full(n, k * 7.7), np.zeros(n)], -1), 3) for k in range(8)], -1); V = P[:, None] + (X + wob)[..., None] * s + (Y + wob)[..., None] * u; V = np.concatenate([V, V[:, :1]], 1); per = np.concatenate([[0], np.cumsum(np.hypot(np.diff(np.r_[X, X[0]]), np.diff(np.r_[Y, Y[0]])))]); L = np.linalg.norm(b - a)
    uv = np.stack([np.broadcast_to(per[None] / per[-1] * min(0.18, per[-1] / 2.0), (n, 9)) + 0.01 + 0.2 * (int(ph * 7) % 5), np.broadcast_to((t * L)[:, None], (n, 9)) / 2.0 + ph * 0.37], -1); i = np.arange(n - 1)[:, None] * 9 + np.arange(8)[None]; g.add(V.reshape(-1, 3), np.stack([i, i + 1, i + 10, i + 9], -1).reshape(-1, 4), uv.reshape(-1, 2), 0.5)
    for e, flip in ((0, 1), (n - 1, -1)): g.add(V[e, :8], np.arange(8)[None][:, ::flip * -1] if flip == 1 else np.arange(8)[None], np.stack([X, Y], -1) * 0.3 + 0.1, 0.5)


def turned(g, deg):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg)); m = np.array([[c, s, 0], [-s, c, 0], [0, 0, 1]]); g.v = [v @ m for v in g.v]


def bunch(F, K, at, rng, long=0.27, wide=0.085):
    n = 125; t = rng.random(n) ** 0.72; a = rng.uniform(0, 6.283, n); r = wide * (1 - 0.72 * t ** 1.3) * rng.uniform(0.62, 1.0, n) * np.where(t < 0.12, 0.75, 1); P = at + np.stack([np.cos(a) * r, np.sin(a) * r, -0.05 - t * long], -1); shade = rng.random()
    for _ in range(12):
        d = P[:, None] - P[None]; q = np.linalg.norm(d, axis=2) + np.eye(n); P = P + ((d / q[..., None]) * np.clip(0.0225 - q, 0, None)[..., None]).sum(1) * 0.35
    scatter(F, ball(8, 10, lambda t: 0.48 * math.sin(math.pi * t) ** 0.55), P, rng.normal(size=(n, 3)), rng.normal(size=(n, 3)), rng.uniform(0.022, 0.027, n), np.clip(shade * 0.6 + rng.random(n) * 0.4, 0, 1)); tube(K, spline([at + np.array([0, 0, 0.10]), at + np.array([0.01, 0, 0.0]), at + np.array([0, 0, -long * 0.8])], 0.03), 0.004, 5, 0.05, rnd=0.6)


def vine(state, who, rng):
    leaf_m = leaf_mat('vine-leaf', [(0.030, 0.066, 0.010), (0.050, 0.098, 0.014), (0.080, 0.140, 0.020), (0.125, 0.190, 0.030)], (0.080, 0.128, 0.036), (0.30, 0.46, 0.025), rough=0.64, gloss=0.14, share=0.36, young=(0.22, 0.29, 0.07), rib=0.35)
    bark_m = skin_mat('vine-bark', 'japanese_cedar_bark', tint=(1.0, 0.93, 0.84), tone=2.1, sat=0.55, bump=1.0, deep=0.03, size='1k'); post_m = skin_mat('timber', 'wood_planks_grey', tint=(1.0, 0.86, 0.68), tone=2.1, sat=0.8, bump=0.8, deep=0.006, stain=0.25, size='1k')
    fruit_m, n = material('grape'); c = n.ramp(n.attr('rnd'), [(0, (0.022, 0.008, 0.045)), (0.5, (0.045, 0.012, 0.070)), (0.85, (0.085, 0.018, 0.085)), (1, (0.15, 0.03, 0.08))]); c = n.mix(n.ramp(n.noise(42, 3), [(0.42, (0.04, 0.04, 0.04)), (0.72, (0.20, 0.20, 0.20))]), c, (0.17, 0.15, 0.30)); p = n('ShaderNodeBsdfPrincipled', Base_Color=c, Roughness=0.36); p.inputs['Specular IOR Level'].default_value = 0.5; p.inputs['Subsurface Weight'].default_value = 0.15; p.inputs['Subsurface Scale'].default_value = 0.01; p.inputs['Subsurface Radius'].default_value = (0.6, 0.1, 0.5); n.out(p)
    W, L, F, K, B = Geo(), Geo(), Geo(), Geo(), Geo(); b = who == 'b'; spin = -17 if not b else 14
    if state == 1:
        beam(B, (0.03, 0.02, -0.03), (0.02, 0.03, 0.52), 0.022, 0.022, (0, 1, 0), rng); seedling(VINE_LEAF, 0.082, rng, W, L, 0.36, 2, (0.03, 0.06), False, 0.8)
    elif state == 2:
        for x in (-0.62, 0.62): beam(B, (x, 0, -0.05), (x, 0, 1.36), 0.07, 0.07, (0, 1, 0), rng)
        for z in (0.78, 1.30): beam(B, (-0.62, -0.04, z), (0.62, -0.04, z), 0.045, 0.03, rng=rng, over=0.12)
        T = dict(h=1.6, base=0.024, stems=[[(-0.08, -0.03, -0.05), (-0.03, -0.05, 0.3), (-0.09, -0.06, 0.62), (-0.02, -0.06, 0.95)]], lit=230, blobs=[((-0.30, -0.05, 1.22), (0.42, 0.18, 0.20)), ((0.30, -0.05, 1.26), (0.42, 0.18, 0.20)), ((0, -0.05, 0.92), (0.42, 0.16, 0.16))], limbs=3, step=0.05, near=0.12, tip=0.0028); pos, par, r = grown(T, rng); wood(W, pos, par, r, gnarl(9, 0.12, 5, 0.4, 0.14, 0.1), 0.015, 0.25); mid = np.array([0, 0.2, 1.0]); P, way = twigs(T, pos, par, r, 62, rng, mid, 0.1, 0.4, 0.012); shoots(L, W, VINE_LEAF, P, way, rng, (0.15, 0.40), 7, 0.092, spread=1.2, bend=-0.6, face=0.75, stem=0.0026, tipped=0.6, first=0.15); foot(0.42, rng, 1.3); turned(W, spin); turned(L, spin); turned(B, spin)
    else:
        X, Y, Z = 1.18, 0.80, 2.22
        for x in (-X, X):
            for y in (-Y, Y): beam(B, (x, y, -0.05), (x, y, Z), 0.115, 0.115, (0, 1, 0), rng)
        for y in (-Y, Y): beam(B, (-X, y, Z + 0.065), (X, y, Z + 0.065), 0.075, 0.13, rng=rng, over=0.36)
        for x in np.linspace(-X - 0.16, X + 0.16, 8): beam(B, (x, -Y, Z + 0.165), (x, Y, Z + 0.165), 0.05, 0.075, rng=rng, over=0.34)
        for x in (-X, X):
            for y in (-Y, Y): s = -np.sign(x); beam(B, (x + s * 0.03, y, Z - 0.42), (x + s * 0.40, y, Z + 0.02), 0.055, 0.06, (0, 1, 0), rng)
        w = 1 if not b else -1; stem = lambda x0, y0, s: [(x0 + s * 0.24, y0 - 0.10, -0.06), (x0 + s * 0.20, y0 - 0.13, 0.3), (x0 + s * 0.02, y0 - 0.14, 0.8), (x0 - s * 0.12, y0 - 0.02, 1.25), (x0 + s * 0.0, y0 + 0.11, 1.65), (x0 + s * 0.12, y0 - 0.02, 2.05), (x0 + s * 0.24, y0 - 0.02, 2.36)]; stems = [stem(-X * w, -Y, w)] + ([stem(X * w, Y, -w)] if state > 3 else [])
        roof = [((x, y, Z + 0.32), (0.46, 0.44, 0.13)) for x in (-1.2, -0.6, 0, 0.6, 1.2) for y in (-0.72, 0, 0.72)] + [((x, -1.12, Z + 0.10), (0.36, 0.14, 0.24)) for x in (-1.35, 1.35)] + [((-1.52, y, Z + 0.05), (0.14, 0.34, 0.26)) for y in (-0.7, 0.3)] + [((1.52, y, Z + 0.10), (0.14, 0.34, 0.20)) for y in (-0.5, 0.5)]
        if state == 3: roof = [q for q in roof if q[0][0] * w < 0.35]
        T = dict(h=2.7, base=0.052 if state > 3 else 0.036, stems=stems, lit=1500 if state > 3 else 700, blobs=roof, limbs=8 if state > 3 else 5, step=0.075, near=0.17, tip=0.0030, rise=-0.02, go=0.9, hollow=0.1); pos, par, r = grown(T, rng); wood(W, pos, par, r, gnarl(9 if not b else 15, 0.20, 5, 0.5, 0.24, 0.12), 0.016, 0.3); mid = np.array([0, 0.3, 1.9]); P, way = twigs(T, pos, par, r, 640 if state > 3 else 300, rng, mid, 0.22, 0.45, 0.013)
        shoots(L, W, VINE_LEAF, P, way, rng, (0.18, 0.52), 8, 0.098, spread=1.25, bend=-0.75, face=0.95, stem=0.0028, tipped=0.45, first=0.12); hang = 13 if state > 3 else 6; a = np.stack([rng.uniform(-1.5, 1.5 if state > 3 else 0.2, hang) * 1.0, rng.choice([-1.10, -1.14, -1.06, 1.1], hang), rng.uniform(Z + 0.02, Z + 0.2, hang)], -1); a[:, 0] *= 1 if state > 3 else w; shoots(L, W, VINE_LEAF, a, np.stack([rng.normal(0, 0.3, hang), np.sign(a[:, 1]) * 0.35, np.full(hang, -0.7)], -1), rng, (0.35, 0.75), 11, 0.090, spread=1.1, bend=-0.5, face=0.25, stem=0.0026, tipped=0.9, first=0.05)
        if state == 5:
            spots = [(x + rng.normal(0, 0.05), y, Z - 0.02 - rng.uniform(0, 0.14)) for y in (-0.93, -0.52, 0.05, 0.55) for x in np.linspace(-1.25, 1.25, 11)]; rng.shuffle(spots); spots = [q for q in spots if q[1] < -0.8] + [q for q in spots if q[1] >= -0.8][:20]
            for q in spots: bunch(F, K, np.array(q) + [0, rng.normal(0, 0.04), 0], rng, rng.uniform(0.28, 0.38), rng.uniform(0.080, 0.10))
        for g in (W, L, F, K, B): turned(g, spin)
        foot(0.30, rng, 1.3); base = np.array([stems[0][0][0], stems[0][0][1], 0]); c, s = math.cos(math.radians(spin)), math.sin(math.radians(spin)); base = base @ np.array([[c, s, 0], [-s, c, 0], [0, 0, 1]])
        for o in ('earth', 'clods', 'grass'): bpy.data.objects[o].location = base
        corners = np.array([(x, y, 0) for x in (-X, X) for y in (-Y, Y)]) @ np.array([[c, s, 0], [-s, c, 0], [0, 0, 1]])
        def at_posts(n): q = corners[rng.integers(0, 4, n)]; a = rng.uniform(0, 6.283, n); d = 0.05 + np.abs(rng.normal(0, 0.10, n)); return q + np.stack([np.cos(a) * d, np.sin(a) * d, np.zeros(n)], -1)
        grass_blades(rng, 3600, at_posts, (0.05, 0.20)).build('tufts', bpy.data.materials['grass'])
    B.build('timber', post_m); W.build('wood', bark_m); L.build('leaves', leaf_m); K.build('stalks', plain_mat('stalk', None, 0.5, 0.4, vary=[(0.12, 0.13, 0.03), (0.2, 0.17, 0.06)])); F.build('fruit', fruit_m)


def seed(state, who, rng):
    """What waits: a small mound of turned earth and two leaves."""
    L, W = Geo(), Geo(); foot(0.17, rng, 0.5, (0.018, 0.045), squash=0.9); P = spline([(0, 0, 0.02), (0.004, 0, 0.09), (-0.002, 0, 0.155)], 0.02); tube(W, P, np.linspace(0.0065, 0.004, len(P)), 8, 0.1, rnd=0.7); t = blade([0.0, 0.16, 0.235, 0.17, 0.0], 0.28, 0.30); scatter(L, t, np.repeat(P[-1:], 2, 0), np.array([[-0.93, -0.12, 0.42], [0.95, -0.05, 0.36]]), np.array([[0.2, -0.35, 1.0], [-0.2, -0.35, 1.0]]), np.array([0.135, 0.125]), np.array([0.7, 0.9]), 0.0, 1.0); scatter(L, t, np.repeat(P[-1:], 2, 0), np.array([[-0.1, -0.5, 0.9], [0.15, 0.5, 0.9]]), np.array([[0, -1, 0.3], [0, 1, 0.3]]), np.array([0.045, 0.04]), 0.9, 1.0, 1.0)
    W.build('stem', plain_mat('sprout', (0.22, 0.30, 0.08), 0.5)); L.build('leaves', leaf_mat('sprout-leaf', [(0.07, 0.17, 0.012), (0.10, 0.23, 0.016)], (0.14, 0.26, 0.04), (0.4, 0.6, 0.05), rough=0.4, share=0.35, young=(0.22, 0.32, 0.05)))


KINDS = dict(olive=olive, fig=fig, pomegranate=pomegranate, palm=palm, vine=vine, seed=seed)
