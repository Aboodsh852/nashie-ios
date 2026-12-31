"""How a tree is grown: boughs that reach for the light, each as thick as what it carries, and leaves on the last twigs."""
import math
import numpy as np
from common import *


def crown(blobs, n, rng, hollow=0.45):
    """Points of light in and near the skins of a few round masses (centre, radii): this is what makes a crown of clumps and gaps."""
    vol = np.array([np.prod(r) ** (2 / 3) for _, r in blobs]); out = []
    for (c, r), m in zip(blobs, np.maximum(8, (n * vol / vol.sum())).astype(int)):
        d = unit(rng.normal(size=(m, 3))); q = hollow + (1 - hollow) * rng.random(m) ** 0.5; out.append(np.array(c) + d * q[:, None] * np.array(r))
    p = np.concatenate(out); return p[p[:, 2] > 0.15]


def reach(start, parent, light, rng, step=0.07, far=0.9, near=0.16, rise=0.12, wild=0.25, rounds=160, most=9000):
    """Space colonisation: every point of light pulls the nearest bough; a point that is reached is gone."""
    pos = [np.asarray(p, float) for p in start]; par = list(parent); L = np.asarray(light, float); own = np.zeros(len(L), int); dist = np.full(len(L), 1e9)
    def look(first):
        nonlocal own, dist
        new = np.array(pos[first:])
        for i in range(0, len(new), 64):
            d = np.linalg.norm(L[:, None] - new[None, i:i + 64], axis=2); k = d.argmin(1); m = d[np.arange(len(L)), k]; b = m < dist; own[b] = first + i + k[b]; dist[b] = m[b]
    look(0); made = {}
    for _ in range(rounds):
        live = dist > near; L, own, dist = L[live], own[live], dist[live]; pull = dist < far
        if not pull.any() or len(pos) > most: break
        P = np.array(pos); d = unit(L[pull] - P[own[pull]]); s = np.zeros((len(P), 3)); np.add.at(s, own[pull], d); who = np.unique(own[pull]); first = len(pos)
        for i in who:
            v = unit(s[i]) + np.array([0, 0, rise]) + rng.normal(size=3) * wild; q = P[i] + step * unit(v)
            if made.get(i, 0) < 3: pos.append(q); par.append(int(i)); made[i] = made.get(i, 0) + 1
        if len(pos) == first: break
        look(first)
    return np.array(pos), np.array(par)


def girth(par, tip, base, floor=None):
    """Radii by Leonardo's rule, its power chosen so that the foot is as thick as [base]."""
    n = len(par); lo, hi = 1.2, 5.0
    def run(e):
        r = np.zeros(n)
        for i in range(n - 1, -1, -1):
            r[i] = max(r[i], tip ** e) if r[i] == 0 else r[i]
            if par[i] >= 0: r[par[i]] += r[i]
        return r ** (1 / e)
    for _ in range(24):
        mid = (lo + hi) / 2; r = run(mid)
        if r[np.asarray(par) < 0].max() > base: lo = mid
        else: hi = mid
    return r


def chains(par, r):
    """Cuts the tree into unbroken boughs, each following its thickest child."""
    n = len(par); kids = [[] for _ in range(n)]
    for i in range(n):
        if par[i] >= 0: kids[par[i]].append(i)
    out, todo = [], [(i, -1) for i in range(n) if par[i] < 0]
    while todo:
        i, frm = todo.pop(); c = ([frm] if frm >= 0 else []) + [i]
        while kids[i]:
            k = sorted(kids[i], key=lambda j: -r[j]); todo += [(j, i) for j in k[1:]]; i = k[0]; c.append(i)
        out.append((c, frm >= 0))
    return out


def soften(pos, par, keep, times=3):
    n = len(par); kid = np.full(n, -1)
    for i in range(n - 1, -1, -1):
        if par[i] >= 0: kid[par[i]] = i
    m = (kid >= 0) & (par >= 0); m[:keep] = False; p = pos.copy()
    for _ in range(times): p[m] = p[m] * 0.4 + 0.3 * (p[par[m]] + p[kid[m]])
    return p


def gnarl(seed, amount=0.2, twist=1.2, flare=0.6, flute=0.16, tall=0.22):
    """The skin of an old trunk: ribs that wind upward, swellings, and a foot that spreads."""
    def shape(V, a, R):
        z = V[..., 2]; f = V.reshape(-1, 3); rr = R[:, None] * np.ones_like(a)[None]
        ang = a[None] + z * twist; rib = 1 + flute * np.minimum(1, rr / 0.09) * noise(np.stack([np.cos(ang).ravel() * 1.9, np.sin(ang).ravel() * 1.9, (z * 0.9).ravel()], -1), seed).reshape(z.shape)
        lump = 1 + amount * np.minimum(1, rr / 0.09) * fbm(f * np.array([5.0, 5.0, 3.0]), 3, seed + 5).reshape(z.shape); foot = 1 + flare * np.exp(-np.maximum(z, 0) / tall) * (0.75 + 0.6 * noise(np.stack([np.cos(a)[None].repeat(len(V), 0).ravel() * 1.5, np.sin(a)[None].repeat(len(V), 0).ravel() * 1.5, np.zeros(z.size)], -1), seed + 9).reshape(z.shape))
        return rr * rib * lump * foot
    return shape


def wood(geo, pos, par, r, shape=None, thick=0.03, tile=0.45, least=0.0):
    for c, joined in chains(par, r):
        P, R = pos[c], r[c].copy()
        if R.max() > 0.05 and len(R) > 9: R = np.maximum(np.convolve(np.pad(R, 5, mode='edge'), np.hanning(13)[1:-1] / np.hanning(13)[1:-1].sum(), 'valid'), 0.8 * R)
        if joined: R[0] = min(R[0] * 0.8, R[1] * 1.6); q = np.arange(len(R)); R = np.minimum(R * (1 + 0.55 * np.exp(-q / 2.2)), max(R[0], R[1] * 1.6))
        if R.max() < least: continue
        if R.max() > thick and len(c) > 2:
            keep = R > thick * 0.6; k = max(3, int(keep.sum())); fat = spline(P[:k], 0.035); t = np.linspace(0, k - 1, len(fat)); tube(geo, fat, np.interp(t, np.arange(k), R[:k]), 30 if R.max() > 0.08 else 16, tile, shape=shape)
            if k < len(c): tube(geo, P[k - 1:], R[k - 1:], 6, tile)
        else: tube(geo, P, R, 6 if R.max() > 0.012 else 4, tile)


def out_of(pos, par, r, thin, mid):
    """The twigs that bear leaves: where, which way, and how far out they are."""
    n = len(par); kids = np.zeros(n, int); np.add.at(kids, par[par >= 0], 1); i = np.where((r < thin) & (par >= 0))[0]; d = unit(pos[i] - pos[par[i]]); away = unit(pos[i] - np.asarray(mid)); return i, pos[i], d, away, kids[i] == 0


def shoots(leaves, stems, tmpl, P, D, rng, long, count, size, spread=0.9, pair=False, bend=-0.12, face=0.55, stem=0.0016, wide=1.0, tipped=0.25, curl=(0.4, 1.6), first=0.12, hang=0.0):
    """Leafy shoots from P along D. Each leaf turns its face to the sky as well as its stalk lets it."""
    m = len(P); D = unit(D); L = rng.uniform(*long, m); a = unit(np.cross(D, rng.normal(size=(m, 3)))); b = np.cross(D, a); grav = np.array([0, 0, bend]); j = np.arange(count); t = first + (1 - first) * (j // 2 * 2 if pair else j) / max(1, count - 1)
    turn = (j * math.pi + (j // 2) * math.pi / 2) if pair else j * 2.39996; ph = rng.uniform(0, 6.28, m)[:, None] + turn[None] + rng.normal(size=(m, count)) * 0.25
    q = P[:, None] + D[:, None] * (t[None] * L[:, None])[..., None] + grav * (t[None] ** 2 * L[:, None])[..., None]; rad = np.cos(ph)[..., None] * a[:, None] + np.sin(ph)[..., None] * b[:, None]
    s = np.minimum(1.4, spread * (1 - 0.55 * t[None] ** 2) + rng.normal(size=(m, count)) * 0.12)[..., None]; way = unit(D[:, None] * np.cos(s) + rad * np.sin(s) + np.array([0, 0, -hang]) + rng.normal(size=(m, count, 3)) * 0.1)
    up = unit(np.array([0, 0, 1.0]) * face + rng.normal(size=(m, count, 3)) * 0.38 + D[:, None] * 0.25 - rad * 0.12)
    big = size * rng.uniform(0.72, 1.18, (m, count)) * (1 - 0.35 * t[None] ** 4); keep = rng.random((m, count)) > 0.06; k = keep.ravel(); own = np.repeat(rng.random(m)[:, None], count, 1) * 0.45 + rng.random((m, count)) * 0.55
    young = np.clip((t[None] - 0.72) / 0.28, 0, 1) * (rng.random(m)[:, None] < tipped) * rng.uniform(0.4, 1, (m, 1)) * np.ones((m, count))
    scatter(leaves, tmpl, q.reshape(-1, 3)[k], way.reshape(-1, 3)[k], up.reshape(-1, 3)[k], big.ravel()[k], own.ravel()[k], young.ravel()[k], rng.uniform(*curl, k.sum()), wide)
    if stem:
        tt = np.linspace(0, 1, 5); line = P[:, None] + D[:, None] * (tt[None] * L[:, None])[..., None] + grav * (tt[None] ** 2 * L[:, None])[..., None]; ang = np.arange(4) * 2 * math.pi / 3; w = stem * (1.4 - 0.9 * tt)
        V = line[:, :, None] + w[None, :, None, None] * (np.cos(ang)[None, None, :, None] * a[:, None, None] + np.sin(ang)[None, None, :, None] * b[:, None, None]); i = np.arange(4)[:, None] * 4 + np.arange(3)[None]; f = np.stack([i, i + 1, i + 5, i + 4], -1).reshape(-1, 4); stems.add(V.reshape(-1, 3), (f[None] + (np.arange(m) * 20)[:, None, None]).reshape(-1, 4), rnd=0.5)
    return q, way, keep


# ——— the foot ———
def grass_blades(rng, n, place, tall=(0.06, 0.2), width=(0.0035, 0.006), lean=0.5, dry=0.1):
    """Real blades, four joints each, on the points that [place](n) gives."""
    g = Geo(); P = place(n); n = len(P); h = np.clip(rng.lognormal(math.log((tall[0] + tall[1]) / 2.4), 0.38, n), tall[0], tall[1] * 1.5); w = rng.uniform(*width, n); az = rng.uniform(0, 6.283, n); d = np.stack([np.cos(az), np.sin(az), np.zeros(n)], -1); side = np.stack([-np.sin(az), np.cos(az), np.zeros(n)], -1); b = np.abs(rng.normal(0, lean, n)) + 0.08
    t = np.linspace(0, 1, 5); V = []
    for x in t:
        c = P + np.array([0, 0, 1.0]) * (h * (x - 0.32 * b * x ** 2))[:, None] + d * (h * b * x ** 2)[:, None]; e = side * (w * (1 - x ** 2.2) * 0.5 + 0.0002)[:, None]; V += [c - e, c + e]
    V = np.stack(V, 1); i = np.arange(4)[:, None] * 2 + np.array([[0, 1, 3, 2]]); uv = np.stack([np.tile([0, 1], 5), np.repeat(t, 2)], -1); old = (rng.random(n) < dry) * rng.uniform(0.5, 1, n)
    g.add(V.reshape(-1, 3), (i[None] + (np.arange(n) * 10)[:, None, None]).reshape(-1, 4), np.broadcast_to(uv, (n, 10, 2)).reshape(-1, 2), np.repeat(rng.random(n), 10), np.repeat(old, 10)); return g


def grass_mat(name='grass', haze=True, dim=1.0):
    m, n = material(name); v = n('ShaderNodeSeparateXYZ'); n.set(v, 'Vector', n('ShaderNodeUVMap', {'uv_map': 'UVMap'}).outputs[0]); up = v.outputs[1]
    c = n.ramp(n.attr('rnd'), [(0, (0.075, 0.118, 0.018)), (0.45, (0.118, 0.178, 0.026)), (0.8, (0.170, 0.225, 0.038)), (1, (0.235, 0.265, 0.066))]); c = n.mix(n.attr('tip'), c, (0.36, 0.30, 0.145))
    wide = n.ramp(n.noise(0.16, 3), [(0.34, (0.72, 0.86, 0.62)), (0.52, (1, 1, 1)), (0.70, (1.42, 1.24, 1.12))]); c = n.mix(1.0, c, wide, 'MULTIPLY'); small = n.ramp(n.noise(1.1, 3), [(0.3, (0.78, 0.8, 0.8)), (0.7, (1.2, 1.18, 1.1))]); c = n.mix(1.0, c, small, 'MULTIPLY')
    c = n.mix(1.0, c, n.ramp(up, [(0, (0.42, 0.42, 0.36)), (0.6, (1, 1, 1)), (1, (1.16, 1.12, 0.98))]), 'MULTIPLY'); c = n.mix(1.0, c, (dim, dim, dim), 'MULTIPLY')
    p = n('ShaderNodeBsdfPrincipled', Base_Color=c, Roughness=0.48); p.inputs['Specular IOR Level'].default_value = 0.4; x = n('ShaderNodeMixShader'); n.set(x, 'i0', 0.36); n.set(x, 'i1', p); n.set(x, 'i2', n('ShaderNodeBsdfTranslucent', Color=n.mix(1.0, c, (1.5, 1.7, 0.7), 'MULTIPLY'))); n.out(x, haze); return m


def foot(r, rng, grass=1.0, tall=(0.04, 0.15), squash=1.0, bare=1.0):
    """A little turned earth, its edge uneven and grass coming in over it, so that what stands here belongs to the meadow."""
    seed = int(rng.integers(1 << 20)); nr, na = 30, 90; edge = lambda a: 1 + 0.42 * fbm(np.stack([np.cos(a) * 1.3, np.sin(a) * 1.3, np.full(len(a), 0.37)], -1), 3, seed); r = r * 0.86; inner = r * bare
    q = np.linspace(0, 1, nr) ** 0.8; a = np.linspace(0, 2 * math.pi, na + 1); a[-1] = 0; w = edge(a) * inner * 1.15; x = np.outer(q, np.cos(a) * w); y = np.outer(q, np.sin(a) * w) * squash; p = np.stack([x.ravel(), y.ravel(), np.zeros(x.size)], -1); e = np.outer(q, np.ones(na + 1)).ravel()
    p[:, 2] = 0.040 * (1 - e ** 2) - 0.030 * e ** 5 + 0.020 * fbm(p * 7, 4, seed) + 0.012 * fbm(p * 26, 3, seed + 4) - 0.004; i = np.arange(nr - 1)[:, None] * (na + 1) + np.arange(na)[None]; g = Geo(); g.add(p, np.stack([i, i + na + 1, i + na + 2, i + 1], -1).reshape(-1, 4), p[:, :2] / 1.1)
    g.build('earth', skin_mat('earth', 'brown_mud_dry', tint=(0.80, 0.52, 0.32), tone=0.40, sat=1.0, bump=1.0, deep=0.03, size='1k', rough=1.0, gloss=0.0))
    clod = ball(5, 7); m = int(260 * inner); b = rng.uniform(0, 6.283, m); s = inner * np.sqrt(rng.random(m)) * edge(b); c = np.stack([np.cos(b) * s, np.sin(b) * s * squash, np.full(m, 0.016)], -1); k = Geo(); scatter(k, clod, c, rng.normal(size=(m, 3)) + [0, 0, 0.3], rng.normal(size=(m, 3)), rng.uniform(0.006, 0.024, m), rng.random(m)); k.build('clods', bpy.data.materials['earth'])
    def ring(n):
        b = rng.uniform(0, 6.283, n); s = r * edge(b) * (0.93 + rng.normal(0, 0.07, n)) + np.minimum(rng.exponential(0.05 + 0.20 * r, n), 0.8 * r); s = np.where(rng.random(n) < 0.16, r * np.sqrt(rng.random(n)), s); p = np.stack([np.cos(b) * s, np.sin(b) * s * squash, np.zeros(n)], -1); t = fbm(p * 7, 3, seed + 2); return p[t > -0.22 + 0.55 * rng.random(n) * np.clip((s - r) / 0.4, 0.15, 1)]
    grass_blades(rng, int((2600 + 6400 * r) * grass), ring, tall, dry=0.10).build('grass', bpy.data.materials.get('grass') or grass_mat(dim=0.74))
