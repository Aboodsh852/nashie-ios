"""What every picture shares: one camera, one sun, one sky, and small tools that turn numbers into meshes."""
import math, os
import bpy
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
TEX = os.environ.get('TEX', os.path.join(HERE, '..', 'tex'))

# The one view: sixty metres away, ten degrees above the foot of whatever stands there.
DIST, PITCH = 60.0, math.radians(10)
# The one sun: upper left, a little behind the camera, as wide as thin high cloud makes it.
SUN_AZ, SUN_EL, SUN_SIZE = math.radians(24), math.radians(47), math.radians(2.6)
TO_SUN = np.array([-math.cos(SUN_AZ) * math.cos(SUN_EL), -math.sin(SUN_AZ) * math.cos(SUN_EL), math.sin(SUN_EL)])


# ——— numbers ———
def unit(v, axis=-1):
    v = np.asarray(v, float)
    return v / np.maximum(np.linalg.norm(v, axis=axis, keepdims=True), 1e-9)


def _hash(ix, iy, iz, seed):
    h = (ix * 374761393 + iy * 668265263 + iz * 2147483647 % 4294967291 + seed * 1274126177) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    h = ((h ^ (h >> 16)) * 2246822519) & 0xFFFFFFFF
    return h ^ (h >> 15)


def noise(p, seed=0):
    """Gradient noise, about -1..1, for points (n, 3)."""
    p = np.asarray(p, float); i = np.floor(p).astype(np.int64); f = p - i; u = f * f * f * (f * (f * 6 - 15) + 10); out = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                h = _hash(i[:, 0] + dx, i[:, 1] + dy, i[:, 2] + dz, seed)
                a = (h & 1023) / 1023 * 2 * math.pi; z = ((h >> 10) & 1023) / 1023 * 2 - 1; r = np.sqrt(np.maximum(0, 1 - z * z))
                g = r * np.cos(a) * (f[:, 0] - dx) + r * np.sin(a) * (f[:, 1] - dy) + z * (f[:, 2] - dz)
                w = (u[:, 0] if dx else 1 - u[:, 0]) * (u[:, 1] if dy else 1 - u[:, 1]) * (u[:, 2] if dz else 1 - u[:, 2])
                out = out + g * w
    return out * 1.6


def fbm(p, octaves=4, seed=0, gain=0.5):
    p = np.asarray(p, float); a, s, t = 1.0, 0.0, 0.0
    for o in range(octaves):
        s = s + a * noise(p * 2 ** o + o * 17.3, seed + o); t += a; a *= gain
    return s / t


# ——— meshes ———
class Geo:
    """Gathers points and faces; becomes one mesh."""
    def __init__(self): self.v, self.uv, self.a, self.b, self.f, self.n = [], [], [], [], {}, 0

    def add(self, v, faces, uv=None, rnd=0.5, tip=0.0):
        v = np.asarray(v, float).reshape(-1, 3); m = len(v)
        self.v.append(v); self.uv.append(np.zeros((m, 2)) if uv is None else np.asarray(uv, float).reshape(-1, 2))
        self.a.append(np.broadcast_to(np.asarray(rnd, float), (m,))); self.b.append(np.broadcast_to(np.asarray(tip, float), (m,)))
        for f in (faces if isinstance(faces, (list, tuple)) else [faces]):
            f = np.asarray(f, np.int64)
            if len(f): self.f.setdefault(f.shape[1], []).append(f + self.n)
        self.n += m
        return self

    def points(self): return np.concatenate(self.v) if self.v else np.zeros((0, 3))

    def build(self, name, mat, smooth=True):
        if not self.n: return None
        v = self.points(); uv = np.concatenate(self.uv); me = bpy.data.meshes.new(name); me.vertices.add(len(v)); me.vertices.foreach_set('co', v.astype(np.float32).ravel())
        loops, starts, at = [], [], 0
        for k, fs in self.f.items():
            f = np.concatenate(fs); loops.append(f.ravel()); starts.append(at + np.arange(len(f)) * k); at += f.size
        loops = np.concatenate(loops).astype(np.int32); starts = np.concatenate(starts).astype(np.int32)
        me.loops.add(len(loops)); me.loops.foreach_set('vertex_index', loops); me.polygons.add(len(starts)); me.polygons.foreach_set('loop_start', starts)
        me.polygons.foreach_set('use_smooth', np.full(len(starts), smooth, bool)); me.update(calc_edges=True)
        me.uv_layers.new(name='UVMap').data.foreach_set('uv', uv[loops].astype(np.float32).ravel())
        for n, arr in (('rnd', self.a), ('tip', self.b)):
            me.attributes.new(n, 'FLOAT', 'POINT').data.foreach_set('value', np.concatenate(arr).astype(np.float32))
        me.materials.append(mat); ob = bpy.data.objects.new(name, me); bpy.context.scene.collection.objects.link(ob)
        return ob


def frames(P):
    """Tangents and two sides along a line, turned as little as may be."""
    P = np.asarray(P, float); T = unit(np.gradient(P, axis=0)) if len(P) > 1 else np.array([[0, 0, 1.0]])
    u = np.cross(T[0], [0.31, 0.95, 0.05]); u = unit(u if np.linalg.norm(u) > 1e-3 else np.cross(T[0], [1, 0, 0])); U = [u]
    for t in T[1:]: u = unit(u - t * np.dot(u, t)); U.append(u)
    U = np.array(U); return T, U, np.cross(T, U)


def tube(geo, P, R, sides=8, tile=0.5, rnd=0.5, tip=0.0, shape=None, cap=False):
    """A pipe along P with radii R; [shape](points, angles) may push its skin about."""
    P = np.asarray(P, float); R = np.broadcast_to(np.asarray(R, float), (len(P),)).copy(); n = len(P); T, U, W = frames(P)
    a = np.linspace(0, 2 * math.pi, sides + 1); c, s = np.cos(a), np.sin(a)
    N = c[None, :, None] * U[:, None] + s[None, :, None] * W[:, None]; V = P[:, None] + R[:, None, None] * N
    if shape is not None: V = P[:, None] + N * shape(V, a, R)[..., None]
    k = max(1, round(2 * math.pi * R.max() / tile)); seg = np.linalg.norm(np.diff(P, axis=0), axis=1); vv = np.concatenate([[0], np.cumsum(seg / np.maximum((R[1:] + R[:-1]) / 2 * 2 * math.pi / k, tile * 0.12))])
    uv = np.stack([np.broadcast_to(a / (2 * math.pi) * k, (n, sides + 1)), np.broadcast_to(vv[:, None], (n, sides + 1))], -1)
    i = np.arange(n - 1)[:, None] * (sides + 1) + np.arange(sides)[None]; q = np.stack([i, i + 1, i + sides + 2, i + sides + 1], -1).reshape(-1, 4)
    geo.add(V.reshape(-1, 3), q, uv.reshape(-1, 2), rnd, tip)
    if cap:
        for e, rev in ((0, True), (n - 1, False)):
            ring = np.arange(sides); f = np.stack([np.full(sides, sides), ring, (ring + 1) % sides], -1)
            geo.add(np.concatenate([V[e, :sides], P[e:e + 1]]), f[:, ::-1] if rev else f, np.concatenate([np.stack([c[:sides], s[:sides]], -1) * 0.1, [[0, 0]]]), rnd, tip)


def spline(P, step):
    """The same line, smooth, with a point every [step]."""
    P = np.asarray(P, float)
    if len(P) < 3: m = max(2, int(np.linalg.norm(P[-1] - P[0]) / step) + 1); t = np.linspace(0, 1, m)[:, None]; return P[0] * (1 - t) + P[-1] * t
    Q = np.concatenate([[2 * P[0] - P[1]], P, [2 * P[-1] - P[-2]]]); out = []
    for i in range(1, len(Q) - 2):
        m = max(1, int(np.ceil(np.linalg.norm(Q[i + 1] - Q[i]) / step))); t = (np.arange(m) / m)[:, None]; a, b, c, d = Q[i - 1:i + 3]
        out.append(0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t ** 2 + (3 * b - a - 3 * c + d) * t ** 3))
    return np.concatenate(out + [P[-1:]])


def scatter(geo, tmpl, P, D, N, S, rnd, tip=0.0, curl=1.0, wide=1.0):
    """The same small thing [tmpl]=(points, faces, uv) at many places P, pointing along D, its face towards N."""
    tv, tf, tu = tmpl; m, k = len(P), len(tv); D = unit(D); side = np.cross(D, N); bad = np.linalg.norm(side, axis=1) < 1e-3; side[bad] = np.cross(D[bad], [1, 0.2, 0.1]); side = unit(side); up = np.cross(side, D)
    S = np.broadcast_to(np.asarray(S, float), (m,))[:, None, None]; curl = np.broadcast_to(np.asarray(curl, float), (m,))[:, None, None]; wide = np.broadcast_to(np.asarray(wide, float), (m,))[:, None, None]
    V = P[:, None] + S * (tv[None, :, :1] * wide * side[:, None] + tv[None, :, 1:2] * D[:, None] + tv[None, :, 2:] * curl * up[:, None]); off = (np.arange(m) * k)[:, None, None]
    faces = [(np.asarray(f)[None] + off).reshape(-1, np.asarray(f).shape[1]) for f in tf]
    geo.add(V.reshape(-1, 3), faces, np.broadcast_to(tu, (m, k, 2)).reshape(-1, 2), np.repeat(np.broadcast_to(rnd, (m,)), k), np.repeat(np.broadcast_to(tip, (m,)), k))


def blade(widths, fold=0.25, droop=0.18, wave=0.0):
    """A leaf one long, from its half-widths at even steps: three points across, folded at the rib, bent at the tip."""
    w = np.asarray(widths, float); n = len(w); t = np.linspace(0, 1, n); z = -droop * t ** 2; v, uv = [], []
    for i in range(n):
        e = w[i] * fold + wave * math.sin(i * 2.4) * w[i]
        v += [(-w[i], t[i], z[i] + e), (0, t[i], z[i]), (w[i], t[i], z[i] + e)]; uv += [(0, t[i]), (0.5, t[i]), (1, t[i])]
    f = [(3 * i + j, 3 * i + j + 1, 3 * i + j + 4, 3 * i + j + 3) for i in range(n - 1) for j in (0, 1)]
    return np.array(v), [np.array(f)], np.array(uv)


def ball(lat=8, lon=12, profile=None):
    """A round thing one across, standing on its stalk at nothing and hanging along +Y; [profile](t) is its half-width from stalk to tip."""
    t = np.linspace(0, 1, lat + 1); r = np.sqrt(np.maximum(0, t * (1 - t))) if profile is None else np.array([profile(x) for x in t]); a = np.linspace(0, 2 * math.pi, lon + 1); v, uv = [], []
    for i in range(lat + 1):
        for j in range(lon + 1): v.append((r[i] * math.cos(a[j]), t[i], r[i] * math.sin(a[j]))); uv.append((j / lon, t[i]))
    f = [(i * (lon + 1) + j, i * (lon + 1) + j + 1, (i + 1) * (lon + 1) + j + 1, (i + 1) * (lon + 1) + j) for i in range(lat) for j in range(lon)]
    return np.array(v), [np.array(f)[:, ::-1]], np.array(uv)


# ——— materials ———
class Nodes:
    def __init__(self, mat): self.nt = mat.node_tree; self.nt.nodes.clear()

    def __call__(self, kind, _props=None, **inputs):
        n = self.nt.nodes.new(kind)
        for k, v in (_props or {}).items(): setattr(n, k, v)
        for k, v in inputs.items(): self.set(n, k.replace('_', ' '), v)
        return n

    def set(self, n, key, v):
        s = n.inputs[int(key[1:])] if key[0] == 'i' and key[1:].isdigit() else n.inputs[key]
        if isinstance(v, bpy.types.NodeSocket): self.nt.links.new(v, s)
        elif isinstance(v, bpy.types.Node): self.nt.links.new(v.outputs[0], s)
        else: s.default_value = (*v, 1) if isinstance(v, (tuple, list)) and len(v) == 3 and s.type == 'RGBA' else v

    def ramp(self, fac, stops):
        n = self.nt.nodes.new('ShaderNodeValToRGB'); e = n.color_ramp.elements
        while len(e) < len(stops): e.new(0.5)
        for el, (p, c) in zip(e, stops): el.position = p; el.color = (*c, 1) if len(c) == 3 else c
        self.set(n, 'Fac', fac); return n.outputs[0]

    def math(self, op, a, b=0.0, c=0.0, clamp=False):
        n = self.nt.nodes.new('ShaderNodeMath'); n.operation = op; n.use_clamp = clamp
        for i, v in enumerate((a, b, c)): self.set(n, f'i{i}', v)
        return n.outputs[0]

    def mix(self, fac, a, b, blend='MIX'):
        n = self.nt.nodes.new('ShaderNodeMix'); n.data_type = 'RGBA'; n.blend_type = blend; n.clamp_result = False
        self.set(n, 'i0', fac); self.set(n, 'i6', a); self.set(n, 'i7', b); return n.outputs[2]

    def attr(self, name): n = self.nt.nodes.new('ShaderNodeAttribute'); n.attribute_name = name; return n.outputs['Fac']

    def image(self, file, vector=None, data=False):
        n = self.nt.nodes.new('ShaderNodeTexImage'); n.image = bpy.data.images.load(os.path.join(TEX, file), check_existing=True)
        if data: n.image.colorspace_settings.name = 'Non-Color'
        if vector is not None: self.set(n, 'Vector', vector)
        return n.outputs[0]

    def noise(self, scale, detail=3.0, vector=None, where='Position'):
        if vector is None: vector = self('ShaderNodeNewGeometry').outputs['Position'] if where == 'Position' else self('ShaderNodeTexCoord').outputs[where]
        n = self('ShaderNodeTexNoise', Scale=scale, Detail=detail); self.set(n, 'Vector', vector); return n.outputs[0]

    def out(self, shader, haze=False):
        if haze and HAZE:
            far = self('ShaderNodeCameraData').outputs['View Distance']; f = self.math('SUBTRACT', 1.0, self.math('EXPONENT', self.math('DIVIDE', self.math('SUBTRACT', far, HAZE['from'], clamp=False), -HAZE['depth']), 0.0), clamp=True)
            f = self.math('MULTIPLY', f, self('ShaderNodeLightPath').outputs['Is Camera Ray'])
            air = self('ShaderNodeEmission', Color=HAZE['color'], Strength=1.0); m = self('ShaderNodeMixShader'); self.set(m, 'i0', f); self.set(m, 'i1', shader); self.set(m, 'i2', air); shader = m
        o = self('ShaderNodeOutputMaterial'); self.set(o, 'Surface', shader); return o


HAZE = {}


def material(name):
    m = bpy.data.materials.new(name); m.use_nodes = True; return m, Nodes(m)


def leaf_mat(name, front, back, through, rough=0.45, gloss=0.5, share=0.32, young=None, rib=0.0, patch=0.9, haze=True, dead=None):
    """[front]: colours from the darkest leaf to the lightest; [back]: the underside; [through]: the light that comes through it."""
    m, n = material(name); r = n.attr('rnd'); c = n.ramp(r, [(i / (len(front) - 1), x) for i, x in enumerate(front)])
    if young: c = n.mix(n.attr('tip'), c, young)
    c = n.mix(n.math('MULTIPLY', n('ShaderNodeNewGeometry').outputs['Backfacing'], 1.0), c, back)
    big = n.ramp(n.noise(patch, 2), [(0.3, (0.72, 0.72, 0.72)), (0.7, (1.2, 1.2, 1.2))]); c = n.mix(1.0, c, big, 'MULTIPLY'); t = n.mix(1.0, through, big, 'MULTIPLY')
    if rib:
        u = n('ShaderNodeSeparateXYZ'); n.set(u, 'Vector', n('ShaderNodeUVMap', {'uv_map': 'UVMap'}).outputs[0]); d = n.math('ABSOLUTE', n.math('SUBTRACT', u.outputs[0], 0.5)); c = n.mix(n.math('MULTIPLY', n.math('LESS_THAN', d, 0.03), rib), c, (0.35, 0.42, 0.16))
    p = n('ShaderNodeBsdfPrincipled', Base_Color=c, Roughness=rough); p.inputs['Specular IOR Level'].default_value = gloss
    x = n('ShaderNodeMixShader'); n.set(x, 'i0', share); n.set(x, 'i1', p); n.set(x, 'i2', n('ShaderNodeBsdfTranslucent', Color=t)); n.out(x, haze); return m


def skin_mat(name, tex, tint=(1, 1, 1), tone=1.0, sat=1.0, bump=0.6, deep=0.02, rough=None, haze=False, size='2k', stain=0.35, coords=None, scale=1.0, vary=0.0, gloss=0.3):
    """Bark, wood, stone or earth from a scanned picture, laid along the mesh."""
    m, n = material(name); uv = n('ShaderNodeUVMap', {'uv_map': 'UVMap'}).outputs[0] if coords is None else n('ShaderNodeTexCoord').outputs[coords]
    if scale != 1.0: uv = n('ShaderNodeMapping', Vector=uv, Scale=(scale, scale, scale)).outputs[0]
    def pic(kind, data):
        f = f'{tex}_{kind}_{size}.jpg'; out = n.image(f, uv, data)
        if coords: node = out.node; node.projection = 'BOX'; node.projection_blend = 0.3
        return out
    c = pic('diff', False); h = n('ShaderNodeHueSaturation', Saturation=sat, Value=tone, Color=c); c = n.mix(1.0, h, tint, 'MULTIPLY')
    c = n.mix(1.0, c, n.ramp(n.noise(2.3, 4), [(0.32, (1 - stain,) * 3), (0.68, (1 + stain * 0.6,) * 3)]), 'MULTIPLY')
    if vary: c = n.mix(1.0, c, n.ramp(n.attr('rnd'), [(0, (1 - vary, 1 - vary * 1.05, 1 - vary * 1.1)), (1, (1 + vary, 1 + vary * 0.96, 1 + vary * 0.9))]), 'MULTIPLY')
    b = n('ShaderNodeBump', Strength=bump, Distance=deep, Height=pic('disp', True)); p = n('ShaderNodeBsdfPrincipled', Base_Color=c, Normal=b); n.set(p, 'Roughness', pic('rough', True) if rough is None else rough); p.inputs['Specular IOR Level'].default_value = gloss
    n.out(p, haze); return m


def plain_mat(name, color, rough=0.5, gloss=0.5, vary=None, metal=0.0, sub=0.0, coat=0.0, bumpy=0.0, haze=False):
    m, n = material(name); c = n.ramp(n.attr('rnd'), [(i / (len(vary) - 1), x) for i, x in enumerate(vary)]) if vary else color
    p = n('ShaderNodeBsdfPrincipled', Base_Color=c, Roughness=rough, Metallic=metal); p.inputs['Specular IOR Level'].default_value = gloss; p.inputs['Subsurface Weight'].default_value = sub; p.inputs['Subsurface Scale'].default_value = 0.01; p.inputs['Coat Weight'].default_value = coat
    if bumpy: n.set(p, 'Normal', n('ShaderNodeBump', Strength=bumpy, Distance=0.01, Height=n.noise(60, 5)))
    n.out(p, haze); return m


# ——— the studio ———
def studio(spp, transparent=True):
    bpy.ops.wm.read_factory_settings(use_empty=True); s = bpy.context.scene; s.render.engine = 'CYCLES'; c = s.cycles; c.device = 'CPU'; c.samples = spp; c.use_adaptive_sampling = True; c.adaptive_threshold = 0.008; c.adaptive_min_samples = min(spp, 48)
    c.use_denoising = True; c.denoiser = 'OPENIMAGEDENOISE'; c.denoising_input_passes = 'RGB_ALBEDO_NORMAL'; c.max_bounces = 10; c.diffuse_bounces = 5; c.glossy_bounces = 4; c.transmission_bounces = 8; c.transparent_max_bounces = 16; c.filter_width = 1.25; c.sample_clamp_indirect = 6; c.seed = 7
    s.render.film_transparent = transparent; s.render.image_settings.file_format = 'PNG'; s.render.image_settings.color_mode = 'RGBA'; s.render.image_settings.color_depth = '16'; s.render.resolution_percentage = 100
    s.view_settings.view_transform = 'AgX'; s.view_settings.look = 'AgX - Base Contrast'; s.view_settings.exposure = 1.62
    w = bpy.data.worlds.new('sky'); s.world = w; w.use_nodes = True; n = Nodes(w); g = n('ShaderNodeSeparateXYZ'); n.set(g, 'Vector', n('ShaderNodeTexCoord').outputs['Generated'])
    sky = n.ramp(n.math('MULTIPLY_ADD', g.outputs[2], 0.5, 0.5), [(0.0, (0.05, 0.07, 0.02)), (0.47, (0.09, 0.12, 0.04)), (0.505, (0.62, 0.72, 0.84)), (0.62, (0.42, 0.58, 0.86)), (1.0, (0.17, 0.32, 0.68))])
    b = n('ShaderNodeBackground', Color=sky, Strength=0.80); o = n('ShaderNodeOutputWorld'); n.set(o, 'Surface', b)
    l = bpy.data.lights.new('sun', 'SUN'); l.energy = 3.7; l.angle = SUN_SIZE; l.color = (1.0, 0.93, 0.82); ob = bpy.data.objects.new('sun', l); s.collection.objects.link(ob)
    from mathutils import Vector
    ob.rotation_euler = Vector(TO_SUN).to_track_quat('Z', 'Y').to_euler(); return s


def eye():
    """The camera's place and its three ways, for a thing that stands at nothing."""
    c, s = math.cos(PITCH), math.sin(PITCH); return np.array([0, -DIST * c, DIST * s]), np.array([1.0, 0, 0]), np.array([0, s, c]), np.array([0, c, -s])


def seen(p):
    """Where points fall in the picture, in metres at the foot's own distance: right and up."""
    at, right, up, ahead = eye(); d = np.asarray(p) - at; z = d @ ahead; return np.stack([d @ right, d @ up], -1) * (DIST / z)[:, None]


def frame(points, shadow=True, margin=0.06, tall=720, ppm=None, scale=1.0, lift=0.0):
    """The camera around these points and the shadow they lay on the ground; tells the picture's size, its pixels to a metre and where the foot is."""
    p = np.asarray(points); q = [seen(p)]
    if shadow: g = p[p[:, 2] > 0.02]; q.append(seen(g - TO_SUN[None] * (g[:, 2:3] / TO_SUN[2])))
    q = np.concatenate(q); lo, hi = np.percentile(q, 0.02, axis=0) - margin, np.percentile(q, 99.98, axis=0) + margin; lo[1] -= 0.05; lo = np.minimum(lo, -0.1); w, h = hi - lo
    ppm = (ppm or tall / h) * scale; s = bpy.context.scene; W, H = int(round(w * ppm)), int(round(h * ppm)); s.render.resolution_x, s.render.resolution_y = W, H; w, h = W / ppm, H / ppm
    cam = bpy.data.cameras.new('eye'); cam.sensor_fit = 'HORIZONTAL'; cam.sensor_width = 36; cam.lens = 36 * DIST / w; cam.shift_x = (lo[0] + w / 2) / w; cam.shift_y = (lo[1] + h / 2) / w; cam.clip_end = 5000
    ob = bpy.data.objects.new('eye', cam); s.collection.objects.link(ob); s.camera = ob; at = eye()[0]; ob.location = at; ob.rotation_euler = (math.pi / 2 - PITCH, 0, 0)
    return dict(size=[W, H], ppm=ppm, foot=[-lo[0] * ppm, (lo[1] + h) * ppm], tall=float(p[:, 2].max()))


def ground():
    """What the shadow falls on: not seen itself, but it throws the meadow's green back up."""
    g = Geo(); g.add([(-40, -40, 0), (40, -40, 0), (40, 40, 0), (-40, 40, 0)], np.array([[0, 1, 2, 3]])); ob = g.build('ground', plain_mat('ground', (0.10, 0.14, 0.035), 1.0, 0.0)); ob.is_shadow_catcher = True; return ob
