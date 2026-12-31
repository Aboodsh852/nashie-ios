"""The ground they all stand on: a meadow that rises softly in four, the hills behind it, and the air between."""
import math
import numpy as np
import bpy
from common import *
from grow import *
import common

# The picture is 390 by 548 of the apps' own points. The eye is level; the line of its height lies at LEVEL, and SPAN is the height of the whole picture at one metre.
LEVEL, SPAN, RATIO = 0.335, 0.425, 548 / 390
# Where a foot at this height of the picture stands: its distance (the farther a row, the smaller its trees).
SHORE = [(1.14, 34.0), (1.0, 40.0), (0.88, 46.0), (0.79, 50.5), (0.70, 55.0), (0.63, 61.0), (0.57, 69.0), (0.52, 79.0), (0.47, 92.0), (0.42, 112.0), (0.385, 135.0), (0.362, 165.0), (0.35, 200.0)]


def far_of(y): a = np.array(SHORE)[::-1]; return np.interp(y, a[:, 0], a[:, 1])


def lie(x, d):
    """The height of the ground, seen from the eye."""
    a = np.array(SHORE); y = np.interp(d, a[:, 1], a[:, 0]); z = -(y - LEVEL) * SPAN * d; u = x / (d * SPAN / RATIO)
    warp = d * (1 + 0.10 * np.sin(u * 3.1 + 0.6) + 0.05 * np.sin(u * 6.3 + 2)); wave = np.sin(np.log(np.maximum(warp, 1) / 34.0) * 2 * math.pi / 0.40 + 0.9)
    swell = 0.0078 * d * wave * np.clip((d - 38) / 14, 0.25, 1) * np.clip((230 - d) / 80, 0, 1); p = np.stack([np.ravel(x) * 0.055, np.ravel(d) * 0.055, np.zeros(np.size(x))], -1)
    ridge = d * SPAN * (0.013 * np.sin(u * 2.3 + 0.9) + 0.007 * np.sin(u * 5.3 + 2.2)) * np.clip((d - 85) / 90, 0, 1) ** 1.5
    return z + swell + ridge + 0.35 * fbm(p, 2, 21).reshape(np.shape(x)) * np.clip(d / 90, 0.4, 1.2) + 0.03 * fbm(p * 14, 2, 5).reshape(np.shape(x))


def sheet(name, d0, d1, nd, nx, height, mat, wide=0.62):
    d = d0 * (d1 / d0) ** np.linspace(0, 1, nd); u = np.linspace(-1, 1, nx); D = np.repeat(d[:, None], nx, 1); X = D * SPAN / RATIO * wide * u[None]; Z = height(X, D); p = np.stack([X.ravel(), D.ravel(), Z.ravel()], -1); i = np.arange(nd - 1)[:, None] * nx + np.arange(nx - 1)[None]
    g = Geo(); g.add(p, np.stack([i, i + 1, i + nx + 1, i + nx], -1).reshape(-1, 4), p[:, :2]); return g.build(name, mat)


def strew(name, P, size, child, rng, tilt=0.12):
    """The same thing on many places: one small square for each, which Blender dresses with the child."""
    n = len(P); a = rng.uniform(0, 6.283, n); up = unit(np.array([0, 0, 1.0]) + rng.normal(size=(n, 3)) * tilt); e = unit(np.cross(up, np.stack([np.cos(a), np.sin(a), np.zeros(n)], -1))); f = np.cross(up, e); s = (size / 2)[:, None]
    V = np.stack([P - e * s - f * s, P + e * s - f * s, P + e * s + f * s, P - e * s + f * s], 1); g = Geo(); g.add(V.reshape(-1, 3), np.arange(n * 4).reshape(-1, 4)); ob = g.build(name, bpy.data.materials.get('grass')); ob.instance_type = 'FACES'; ob.use_instance_faces_scale = True; ob.instance_faces_scale = 1.0; ob.show_instancer_for_render = False; child.parent = ob; return ob


def daisies(rng, n, r, colour, size, tall):
    """Small flowers of the field, each on its stalk."""
    g = Geo(); a = rng.uniform(0, 6.283, n); s = r * np.sqrt(rng.random(n)); h = rng.uniform(*tall, n); P = np.stack([np.cos(a) * s, np.sin(a) * s, h], -1); m = 8; b = np.arange(m) * 2 * math.pi / m
    ring = np.stack([np.cos(b), np.sin(b), np.full(m, 0.12)], -1); t = np.concatenate([ring, [[0, 0, 0]]]); f = np.stack([np.full(m, m), np.arange(m), (np.arange(m) + 1) % m], -1); z = unit(np.array([-0.25, -0.35, 1.0]) + rng.normal(size=(n, 3)) * 0.3)
    scatter(g, (t[:, [0, 1, 2]], [f], np.zeros((m + 1, 2))), P, np.cross(z, rng.normal(size=(n, 3))), z, rng.uniform(0.7, 1.2, n) * size, rng.random(n)); return g


def eye_level(W, H):
    s = bpy.context.scene; s.render.resolution_x, s.render.resolution_y = W, H; cam = bpy.data.cameras.new('eye'); cam.sensor_fit = 'HORIZONTAL'; cam.sensor_width = 36; cam.lens = 36 * RATIO / SPAN; cam.shift_y = -(0.5 - LEVEL) * RATIO; cam.clip_end = 20000; cam.clip_start = 1
    ob = bpy.data.objects.new('eye', cam); s.collection.objects.link(ob); s.camera = ob; ob.rotation_euler = (math.pi / 2, 0, 0)


def hill(top, seed, d0, amp):
    """A far hill whose crest stands at [top] of the picture."""
    def f(x, d):
        u = x / (d * SPAN / RATIO); crest = (LEVEL - top) * SPAN * d0; p = np.stack([np.ravel(x) / d0 * 9, np.ravel(d) / d0 * 5, np.zeros(np.size(x))], -1); n = fbm(p, 5, seed).reshape(np.shape(x)); q = np.clip((d - d0 * 0.55) / (d0 * 0.45), 0, 1); return -0.03 * d0 + (crest + 0.03 * d0 + amp * d0 * n) * np.sin(q * math.pi / 2) - np.clip(d - d0, 0, None) * 0.15
    return f


def meadow(rng, W, H, density=1.0):
    common.HAZE.update({'from': 60.0, 'depth': 5200.0, 'color': (0.24, 0.42, 0.74)}); eye_level(W, H); gm = grass_mat()
    soil, n = material('soil'); c = n.ramp(n.noise(0.9, 4), [(0.3, (0.030, 0.045, 0.012)), (0.7, (0.062, 0.078, 0.022))]); n.out(n('ShaderNodeBsdfPrincipled', Base_Color=c, Roughness=1.0), True); sheet('ground', 30, 240, 700, 260, lie, soil)
    def spots(n, near, away):
        d = near * (away / near) ** rng.random(n); u = rng.uniform(-1.12, 1.12, n); x = u * d * SPAN / RATIO * 0.5; return np.stack([x, d, lie(x, d)], -1)
    def disc(n):
        a = rng.uniform(0, 6.283, n); q = 0.5 * np.sqrt(rng.random(n)); return np.stack([np.cos(a) * q, np.sin(a) * q, np.zeros(n)], -1)
    for k in range(7):
        tall = [(0.05, 0.15), (0.05, 0.17), (0.06, 0.21), (0.04, 0.12), (0.06, 0.19), (0.05, 0.15), (0.10, 0.34)][k]; g = grass_blades(rng, 900 if k < 6 else 260, disc, tall, (0.004, 0.008), 0.55, [0.06, 0.12, 0.10, 0.04, 0.2, 0.08, 0.5][k]); child = g.build(f'patch{k}', gm); m = int((9500 if k < 6 else 3600) * density); P = spots(m, 34, 230)
        if k == 6: P = P[noise(P * [0.12, 0.05, 0], 31) > 0.12]
        strew(f'lawn{k}', P, rng.uniform(0.75, 1.25, len(P)) * np.clip(P[:, 1] / 80, 0.8, 1.5), child, rng)
    for k, (colour, size, tall, m, cut) in enumerate([((0.82, 0.82, 0.78), 0.016, (0.08, 0.2), 520, 0.14), ((0.80, 0.60, 0.05), 0.013, (0.07, 0.18), 700, 0.18), ((0.35, 0.22, 0.60), 0.012, (0.08, 0.2), 380, 0.2)]):
        child = daisies(rng, 26, 0.6, colour, size, tall).build(f'flower{k}', plain_mat(f'flower{k}', colour, 0.7, 0.2, haze=True)); P = spots(int(m * 2.4), 34, 150); P = P[noise(P * [0.16, 0.07, 0], 50 + k) > cut]; strew(f'field{k}', P, rng.uniform(0.7, 1.3, len(P)), child, rng)
    hills(rng, density)


def hills(rng, density):
    """Behind the meadow: two wooded hills and a pale one, and the trees that make them dark."""
    dry, n = material('slope'); c = n.ramp(n.noise(0.02, 6), [(0.36, (0.085, 0.120, 0.028)), (0.5, (0.150, 0.170, 0.050)), (0.66, (0.24, 0.215, 0.090))]); n.out(n('ShaderNodeBsdfPrincipled', Base_Color=c, Roughness=1.0), True)
    leaf = leaf_mat('far-leaf', [(0.022, 0.034, 0.012), (0.04, 0.055, 0.019), (0.07, 0.085, 0.032)], (0.05, 0.06, 0.03), (0.07, 0.10, 0.02), share=0.15, patch=0.03); tm = blade([0.0, 0.4, 0.42, 0.0], 0.2, 0.2); kinds = []
    for k in range(5):
        g = Geo(); m = 2400; tall = k == 4; b = [((0, 0, 0.55), (0.42, 0.42, 0.38))] + [((*rng.uniform(-0.3, 0.3, 2), rng.uniform(0.4, 0.8)), (0.25, 0.25, 0.22)) for _ in range(5)] if not tall else [((0, 0, 0.75), (0.11, 0.11, 0.72))]; P = crown(b, m, rng, 0.75); o = unit(P - [0, 0, 0.5 if not tall else 0.75]); scatter(g, tm, P, rng.normal(size=P.shape) + o, o + rng.normal(size=P.shape) * 0.5, rng.uniform(0.07, 0.14, len(P)) * (0.8 if tall else 1), rng.random(len(P)))
        kinds.append(g.build(f'far{k}', leaf))
    for h, (top, seed, d0, amp, m, size) in enumerate([(0.308, 41, 1300, 0.014, 6500, (3.6, 7.0)), (0.284, 47, 3000, 0.020, 11000, (5.0, 10.0)), (0.264, 59, 7500, 0.022, 0, None)]):
        f = hill(top, seed, d0, amp); sheet(f'hill{h}', d0 * 0.5, d0 * 1.12, 160, 400, f, dry)
        if not m: continue
        d = rng.uniform(d0 * 0.56, d0 * 1.02, int(m * density) if density < 1 else m); u = rng.uniform(-1.1, 1.1, len(d)); x = u * d * SPAN / RATIO * 0.5; P = np.stack([x, d, f(x, d)], -1); g = fbm(P * [9 / d0, 7 / d0, 0], 3, 70 + h); P = P[g > 0.02 + rng.normal(size=len(P)) * 0.12]; who = rng.choice(5, len(P), p=[0.25, 0.25, 0.24, 0.24, 0.02])
        for k in range(5):
            child = kinds[k].copy(); bpy.context.scene.collection.objects.link(child); s = rng.uniform(*size, (who == k).sum()); strew(f'wood{h}{k}', P[who == k], s, child, rng, 0.03)
    # Low bushes where the meadow ends, so that it does not end like a table.
    d = rng.uniform(135, 205, int(260 * density)); u = rng.uniform(-1.1, 1.1, len(d)); x = u * d * SPAN / RATIO * 0.5; P = np.stack([x, d, lie(x, d) - 0.1], -1); P = P[noise(P * [0.10, 0.03, 0], 91) > 0.05]; who = rng.choice(4, len(P))
    for k in range(4): child = kinds[k].copy(); bpy.context.scene.collection.objects.link(child); strew(f'hedge{k}', P[who == k], rng.uniform(0.9, 2.2, (who == k).sum()), child, rng, 0.06)
    for o in kinds: o.hide_render = True
