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


# The stream: from the right, down across the middle, out at the left (Garden.kt's own line).
STREAM = {}


def bezier(p, n): t = np.linspace(0, 1, n)[:, None]; a, b, c, d = [np.array(q, float) for q in p]; return a * (1 - t) ** 3 + 3 * b * t * (1 - t) ** 2 + 3 * c * t ** 2 * (1 - t) + d * t ** 3


def open_stream():
    q = np.concatenate([bezier([(1.10, 0.600), (0.76, 0.600), (0.60, 0.665), (0.38, 0.650)], 90), bezier([(0.38, 0.650), (0.22, 0.640), (0.10, 0.700), (-0.10, 0.690)], 60)[1:]]); d = far_of(q[:, 1]); x = (q[:, 0] - 0.5) * d * SPAN / RATIO; x = x + 0.35 * noise(np.stack([x * 0.45, d * 0.45, x * 0], -1), 8); z = lie(x, d); k = np.ones(9) / 9; z = np.convolve(np.pad(z, 4, mode='edge'), k, 'valid'); STREAM.update(x=x, d=d, z=z, wide=1.75 + 0.55 * noise(np.stack([x * 0.4, x * 0 + 3, x * 0], -1), 9))


def from_stream(x, d):
    """How far a place is from the water's middle, against its half-width, and how high the water stands there."""
    X, D = np.ravel(x), np.ravel(d); out, z = np.full(len(X), 99.0), np.zeros(len(X)); near = np.where((D > STREAM['d'].min() - 6) & (D < STREAM['d'].max() + 6))[0]
    for i in range(0, len(near), 20000): j = near[i:i + 20000]; q = np.hypot(X[j, None] - STREAM['x'][None], D[j, None] - STREAM['d'][None]); k = q.argmin(1); out[j] = q[np.arange(len(j)), k] / STREAM['wide'][k]; z[j] = STREAM['z'][k]
    return out.reshape(np.shape(x)), z.reshape(np.shape(x))


def ground_at(x, d):
    z = lie(x, d)
    if not STREAM: return z
    s, w = from_stream(x, d); t = np.clip((2.0 - s) / 0.85, 0, 1); t = t * t * (3 - 2 * t); c = np.clip((1.10 - s) / 0.25, 0, 1); return z * (1 - t) + (w - 0.02) * t - 0.30 * c * c * (3 - 2 * c)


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
    soil, n = material('soil'); c = n.ramp(n.noise(0.9, 4), [(0.3, (0.030, 0.045, 0.012)), (0.7, (0.062, 0.078, 0.022))]); n.out(n('ShaderNodeBsdfPrincipled', Base_Color=c, Roughness=1.0), True); sheet('ground', 30, 240, 1100 if STREAM else 700, 420 if STREAM else 260, ground_at, soil)
    def spots(n, near, away):
        d = near * (away / near) ** rng.random(n); u = rng.uniform(-1.12, 1.12, n); x = u * d * SPAN / RATIO * 0.5; return np.stack([x, d, ground_at(x, d)], -1)
    def disc(n):
        a = rng.uniform(0, 6.283, n); q = 0.5 * np.sqrt(rng.random(n)); return np.stack([np.cos(a) * q, np.sin(a) * q, np.zeros(n)], -1)
    for k in range(7):
        tall = [(0.05, 0.15), (0.05, 0.17), (0.06, 0.21), (0.04, 0.12), (0.06, 0.19), (0.05, 0.15), (0.10, 0.34)][k]; g = grass_blades(rng, 900 if k < 6 else 260, disc, tall, (0.004, 0.008), 0.55, [0.06, 0.12, 0.10, 0.04, 0.2, 0.08, 0.5][k]); child = g.build(f'patch{k}', gm); m = int((9500 if k < 6 else 3600) * density); P = spots(m, 34, 230)
        if k == 6: P = P[noise(P * [0.12, 0.05, 0], 31) > 0.12]
        size = rng.uniform(0.75, 1.25, len(P)) * np.clip(P[:, 1] / 80, 0.8, 1.5)
        if STREAM: size = np.where(from_stream(P[:, 0], P[:, 1])[0] < 1.10 + 0.08 * noise(P * [2, 2, 0], 6), 1e-4, size); s, _ = from_stream(P[:, 0], P[:, 1]); size = np.where((s < 1.7) & (size > 1e-3), size * 0.55, size)
        strew(f'lawn{k}', P, size, child, rng)
    for k, (colour, size, tall, m, cut) in enumerate([((0.82, 0.82, 0.78), 0.016, (0.08, 0.2), 520, 0.14), ((0.80, 0.60, 0.05), 0.013, (0.07, 0.18), 700, 0.18), ((0.35, 0.22, 0.60), 0.012, (0.08, 0.2), 380, 0.2)]):
        child = daisies(rng, 26, 0.6, colour, size, tall).build(f'flower{k}', plain_mat(f'flower{k}', colour, 0.7, 0.2, haze=True)); P = spots(int(m * 2.4), 34, 150); P = P[noise(P * [0.16, 0.07, 0], 50 + k) > cut]; size = rng.uniform(0.7, 1.3, len(P)); size = np.where(from_stream(P[:, 0], P[:, 1])[0] < 1.7, 1e-4, size) if STREAM else size; strew(f'field{k}', P, size, child, rng)
    hills(rng, density)
    if STREAM: water(gm)


def water(gm):
    """The water itself, the stones it runs between, and the taller grass that drinks from it."""
    rng = np.random.default_rng(77); m, n = material('stream'); w = n.noise(3.2, 4); f = n.ramp(n.noise(1.4, 5), [(0.60, (0, 0, 0)), (0.74, (0.6, 0.6, 0.6))]); p = n('ShaderNodeBsdfPrincipled', Base_Color=n.mix(f, (0.035, 0.085, 0.095), (0.75, 0.80, 0.82)), Roughness=0.06, Normal=n('ShaderNodeBump', Strength=0.35, Distance=0.05, Height=w)); p.inputs['Specular IOR Level'].default_value = 0.9; n.out(p, True); x, d, z, h = (STREAM[k] for k in ('x', 'd', 'z', 'wide')); t = unit(np.stack([np.gradient(x), np.gradient(d)], -1)); s = np.stack([-t[:, 1], t[:, 0]], -1); u = np.linspace(-1.12, 1.12, 9); V = np.stack([x[:, None] + s[:, :1] * u * h[:, None], d[:, None] + s[:, 1:] * u * h[:, None], np.repeat(z[:, None] - 0.075, 9, 1)], -1); i = np.arange(len(x) - 1)[:, None] * 9 + np.arange(8)[None]; g = Geo(); g.add(V.reshape(-1, 3), np.stack([i, i + 1, i + 10, i + 9], -1).reshape(-1, 4)); g.build('stream', m)
    g = Geo(); q = 900; k = rng.integers(0, len(x), q); o = rng.choice([-1, 1], q) * rng.normal(1.03, 0.045, q) * h[k]; o = np.where(rng.random(q) < 0.06, rng.uniform(-0.8, 0.8, q) * h[k], o); P = np.stack([x[k] + s[k, 0] * o, d[k] + s[k, 1] * o, z[k] - 0.09 + rng.uniform(-0.03, 0.02, q)], -1); v, f, uv = ball(8, 10); v = v * (1 + 0.25 * fbm(v * 2.5, 2, 4)[:, None]); scatter(g, (v, f, uv), P, rng.normal(size=(q, 3)) * [1, 1, 0.25], rng.normal(size=(q, 3)) * 0.3 + [0, 0, 1], rng.lognormal(math.log(0.13), 0.45, q), rng.random(q), wide=1.1); g.build('pebbles', plain_mat('pebble', None, 0.75, 0.3, vary=[(0.055, 0.050, 0.042), (0.105, 0.097, 0.080), (0.19, 0.175, 0.145)], haze=True))
    def tuft(n): a = rng.uniform(0, 6.283, n); r = 0.16 * np.sqrt(rng.random(n)); return np.stack([np.cos(a) * r, np.sin(a) * r, np.zeros(n)], -1)
    child = grass_blades(rng, 120, tuft, (0.12, 0.34), (0.006, 0.012), 0.6, 0.08).build('sedge', gm); q = 520; k = rng.integers(0, len(x), q); o = rng.choice([-1, 1], q) * rng.uniform(1.10, 1.32, q) * h[k]; X, D = x[k] + s[k, 0] * o, d[k] + s[k, 1] * o; P = np.stack([X, D, ground_at(X, D)], -1); keep = noise(P * [0.5, 0.5, 0], 12) > 0.10; strew('sedges', P[keep], rng.uniform(0.6, 1.2, keep.sum()), child, rng)


def shore_line(W, H):
    """The strip of the picture that the stream changes, as a many-sided shape in pixels."""
    def at(o): d = STREAM['d'] + o; return np.stack([(STREAM['x'] / (d * SPAN / RATIO) + 0.5) * W, (LEVEL - ground_at(STREAM['x'], d) / (d * SPAN)) * H], -1)
    return np.round(np.concatenate([at(4.0), at(-3.8)[::-1]]), 1).tolist()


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
    leafy = leaf_mat('bush-leaf', [(0.055, 0.088, 0.020), (0.090, 0.132, 0.032), (0.135, 0.180, 0.050), (0.18, 0.22, 0.07)], (0.10, 0.14, 0.06), (0.16, 0.24, 0.04), share=0.25, patch=0.5); bushes = []
    for k in range(4):
        g = Geo(); b = [((0, 0, 0.34), (0.40, 0.40, 0.32))] + [((*rng.uniform(-0.34, 0.34, 2), rng.uniform(0.3, 0.62)), (0.22, 0.22, 0.20)) for _ in range(6)]; P = crown(b, 9000, rng, 0.7); o = unit(P - [0, 0, 0.3]); scatter(g, tm, P, rng.normal(size=P.shape) + o, o + rng.normal(size=P.shape) * 0.6, rng.uniform(0.035, 0.07, len(P)), rng.random(len(P))); bushes.append(g.build(f'bush{k}', leafy))
    d = rng.uniform(150, 215, int(210 * density)); u = rng.uniform(-1.1, 1.1, len(d)); x = u * d * SPAN / RATIO * 0.5; P = np.stack([x, d, lie(x, d) - 0.1], -1); P = P[noise(P * [0.10, 0.03, 0], 91) > 0.05]; who = rng.choice(4, len(P))
    for k in range(4): strew(f'hedge{k}', P[who == k], rng.uniform(0.8, 1.9, (who == k).sum()), bushes[k], rng, 0.06)
    for o in kinds: o.hide_render = True
