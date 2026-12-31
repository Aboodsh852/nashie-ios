"""The five trees, from the seedling to the one that bears."""
import math
import numpy as np
from common import *
from grow import *

EVERY = []


def keep(ob):
    if ob is not None: EVERY.append(ob)
    return ob


OLIVE_LEAF = blade([0.0, 0.085, 0.112, 0.082, 0.0], 0.22, 0.10)


def olive_mats():
    leaf = leaf_mat('olive-leaf', [(0.052, 0.072, 0.028), (0.082, 0.108, 0.042), (0.125, 0.150, 0.066), (0.19, 0.21, 0.105)], (0.30, 0.335, 0.225), (0.24, 0.30, 0.075), rough=0.38, gloss=0.55, share=0.2, young=(0.24, 0.29, 0.12))
    return leaf, skin_mat('olive-bark', 'bark_willow_02', tint=(0.92, 0.86, 0.78), tone=0.78, sat=0.62, bump=1.0, deep=0.05), plain_mat('olive-fruit', None, 0.32, 0.6, vary=[(0.010, 0.006, 0.014), (0.022, 0.010, 0.026), (0.055, 0.016, 0.040), (0.10, 0.075, 0.03)])


def olive(state, who, rng):
    leaf_m, bark_m, fruit_m = olive_mats(); W, L, F = Geo(), Geo(), Geo()
    if state == 1:
        P = spline([(0, 0, -0.02), (0.012, 0, 0.12), (-0.006, 0.008, 0.26), (0.01, 0, 0.40)], 0.03); tube(W, P, np.linspace(0.006, 0.002, len(P)), 8, 0.1); at = P[3:]; d = unit(np.stack([np.cos(np.arange(len(at)) * 2.4), np.sin(np.arange(len(at)) * 2.4), np.full(len(at), 0.9)], -1)); shoots(L, W, OLIVE_LEAF, at, d, rng, (0.05, 0.13), 8, 0.058, pair=True, face=0.4, tipped=0.8); foot(0.24, rng, 1.6, (0.04, 0.11))
    else:
        T = {2: dict(h=1.7, base=0.032, fork=0.62, lit=700, blobs=[((0, 0, 1.18), (0.50, 0.46, 0.50)), ((0.2, -0.1, 1.4), (0.3, 0.3, 0.28)), ((-0.24, 0.1, 1.0), (0.3, 0.3, 0.28))], limbs=3, lean=0.03, step=0.05, near=0.10),
             3: dict(h=3.0, base=0.085, fork=0.85, lit=1900, blobs=[((-0.45, 0.0, 1.85), (0.62, 0.62, 0.55)), ((0.48, 0.1, 1.95), (0.66, 0.62, 0.58)), ((0.05, -0.25, 2.35), (0.62, 0.6, 0.52)), ((0.0, 0.45, 2.0), (0.6, 0.5, 0.5)), ((0.0, -0.4, 1.65), (0.5, 0.4, 0.35))], limbs=3, lean=0.07, step=0.065, near=0.13)}.get(state)
        if T is None:
            b = who == 'b'; T = dict(h=4.2, base=0.235 if not b else 0.20, fork=0.95 if not b else 0.75, limbs=3 if not b else 4, lean=0.16 if not b else -0.12, step=0.07, near=0.145, lit=3900,
                blobs=[((-1.12, 0.05, 2.25), (0.78, 0.78, 0.66)), ((-0.62, -0.35, 3.05), (0.80, 0.78, 0.62)), ((0.22, 0.25, 3.45), (0.90, 0.85, 0.62)), ((0.98, -0.12, 2.85), (0.82, 0.80, 0.70)), ((1.22, 0.3, 2.05), (0.62, 0.66, 0.50)), ((0.25, -0.72, 2.45), (0.78, 0.62, 0.62)), ((-0.35, 0.8, 2.5), (0.8, 0.6, 0.6)), ((-0.55, -0.7, 1.85), (0.5, 0.42, 0.36))] if not b else
                      [((-0.95, -0.2, 2.75), (0.88, 0.80, 0.72)), ((0.0, 0.2, 3.40), (0.95, 0.85, 0.66)), ((1.02, 0.0, 2.45), (0.86, 0.80, 0.66)), ((0.62, -0.5, 3.05), (0.70, 0.66, 0.55)), ((-1.32, 0.2, 1.95), (0.60, 0.62, 0.46)), ((-0.1, -0.75, 2.2), (0.74, 0.55, 0.52)), ((0.1, 0.9, 2.5), (0.9, 0.6, 0.65)), ((1.35, -0.2, 1.75), (0.48, 0.5, 0.36))])
        h, base = T['h'], T['base']; k = h / 4.2; f = T['fork']; ln = T['lean']; mid = np.mean([c for c, _ in T['blobs']], 0)
        trunk = spline([(0, 0, -0.06), (0.02 * k, 0, 0.12 * k), (-ln * 0.5, 0.03 * k, f * 0.45), (ln * 0.6, -0.02 * k, f * 0.8), (ln * 0.75, 0, f)], T['step']); pos = [p for p in trunk]; par = [-1] + list(range(len(trunk) - 1)); top = len(pos) - 1
        big = sorted(T['blobs'], key=lambda q: -np.prod(q[1]))[:T['limbs']]
        for q, (c, _) in enumerate(big):
            c = np.array(c); a = pos[top - q % 2]; e = a + (c - a) * 0.72; m = (a + e) / 2 + rng.normal(size=3) * 0.12 * k + np.array([(c - a)[0] * 0.10, (c - a)[1] * 0.1, -0.03 * k]); line = spline([a, m, e], T['step'])[1:]; last = top - q % 2
            for x in line: pos.append(x + rng.normal(size=3) * 0.012 * k); par.append(last); last = len(pos) - 1
        fixed = len(pos); light = crown(T['blobs'], T['lit'], rng); pos, par = reach(pos, par, light, rng, T['step'], 0.8 * max(k, 0.55), T['near'], 0.10, 0.28); r = girth(par, 0.0021, base); pos = soften(pos, par, top)
        wood(W, pos, par, r, gnarl(3 if who != 'b' else 8, 0.30, 1.6, 0.75, 0.30, 0.24 * k) if state > 2 else gnarl(4, 0.05, 1, 0.4, 0.05, 0.05), 0.025, 0.5)
        i, P, d, away, tip = out_of(pos, par, r, 0.0052, mid); n = {2: 900, 3: 2900}.get(state, 6600); s = rng.choice(len(P), n, replace=len(P) < n, p=np.where(tip, 2.2, 1.0) / np.where(tip, 2.2, 1.0).sum()); way = d[s] * 0.75 + away[s] * 0.5 + rng.normal(size=(n, 3)) * 0.42 + np.array([0, 0, 0.12])
        q, w, _ = shoots(L, W, OLIVE_LEAF, P[s], way, rng, (0.13, 0.30), 14, 0.066, spread=0.85, pair=True, bend=-0.35, face=0.5)
        if state == 5:
            outer = np.linalg.norm((P[s] - mid) / np.array([1.8, 1.5, 1.2]), axis=1) + 0.10 * (-(P[s] - mid)[:, 1]) + rng.normal(size=n) * 0.12; pick = np.argsort(-outer)[:760]; m = 3; a = np.repeat(q[pick, 5], m, 0) + rng.normal(size=(len(pick) * m, 3)) * 0.022; scatter(F, ball(8, 10, lambda t: 0.40 * math.sin(math.pi * t) ** 0.62), a, np.array([0, 0, -1.0]) + rng.normal(size=a.shape) * 0.25, rng.normal(size=a.shape), rng.uniform(0.030, 0.040, len(a)), np.repeat(rng.random(len(pick)) ** 1.3, m) * 0.8 + rng.random(len(a)) * 0.2)
        foot(0.36 + 0.42 * k, rng, 1.25)
    keep(W.build('wood', bark_m)); keep(L.build('leaves', leaf_m)); keep(F.build('fruit', fruit_m)); print('leaves', L.n // len(OLIVE_LEAF[0]))


KINDS = dict(olive=olive)
