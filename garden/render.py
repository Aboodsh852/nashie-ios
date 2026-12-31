"""blender -b -P garden/render.py -- NAME [--spp 64] [--scale 0.5] [--seed 1] [--out out]"""
import json, os, sys, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import argparse
import numpy as np
import bpy
import common, trees, things, meadow

a = argparse.ArgumentParser(); a.add_argument('name'); a.add_argument('--spp', type=int, default=64); a.add_argument('--scale', type=float, default=0.5); a.add_argument('--seed', type=int, default=1); a.add_argument('--out', default='out'); a.add_argument('--tall', type=int, default=720); a.add_argument('--dense', type=float, default=1.0)
o = a.parse_args(sys.argv[sys.argv.index('--') + 1:]); os.makedirs(o.out, exist_ok=True); t0 = time.time(); rng = np.random.default_rng(o.seed); s = common.studio(o.spp); kind, _, rest = o.name.partition('-')
if kind == 'sky':
    # Only a photographed sky, looked at above the horizon: sky-NAME-turn-of-the-compass
    file, turn = rest.rsplit('-', 1); s.render.film_transparent = False; s.view_settings.view_transform = 'Standard'; s.view_settings.look = 'None'; s.view_settings.exposure = 0; n = common.Nodes(s.world); m = n('ShaderNodeMapping'); m.inputs['Rotation'].default_value[2] = np.radians(float(turn)); n.set(m, 'Vector', n('ShaderNodeTexCoord').outputs['Generated']); e = n('ShaderNodeTexEnvironment'); e.image = bpy.data.images.load(os.path.join(common.TEX, file + '.hdr')); n.set(e, 'Vector', m); w = n('ShaderNodeBackground', Color=e, Strength=float(os.environ.get('SKY', 1))); q = n('ShaderNodeOutputWorld'); n.set(q, 'Surface', w); bpy.data.objects['sun'].hide_render = True
    W = int(1290 * o.scale); s.render.resolution_x, s.render.resolution_y = W, int(W * 0.46); c = bpy.data.cameras.new('eye'); c.sensor_width = 36; c.lens = 18 / np.tan(np.radians(21)); c.shift_y = 0.225; ob = bpy.data.objects.new('eye', c); s.collection.objects.link(ob); s.camera = ob; ob.rotation_euler = (np.pi / 2, 0, 0); info = {}
elif kind == 'meadow':
    W = int(1290 * o.scale)
    if rest == 'stream': meadow.open_stream()
    meadow.meadow(rng, W, int(round(W * meadow.RATIO)), o.dense); info = dict(size=[s.render.resolution_x, s.render.resolution_y])
    if rest == 'stream': info['strip'] = meadow.shore_line(*info['size'])
else:
    trees.KINDS[kind](int(rest[0]), rest[1:], rng) if kind in trees.KINDS else things.KINDS[kind](rng)
    pts = []
    if kind != 'kite': common.ground()
    bpy.context.view_layer.update()
    for ob in bpy.data.objects:
        if ob.type == 'MESH' and ob.name != 'ground': v = np.zeros(len(ob.data.vertices) * 3, np.float32); ob.data.vertices.foreach_get('co', v); pts.append(v.reshape(-1, 3))
    info = common.frame(np.concatenate(pts), shadow=kind != 'kite', tall=o.tall, scale=o.scale)
print('built', round(time.time() - t0), 's'); o.name = 'sky' if kind == 'sky' else o.name; s.render.filepath = os.path.join(os.path.abspath(o.out), o.name + '.png'); bpy.ops.render.render(write_still=True); info['name'] = o.name; info['seconds'] = round(time.time() - t0); json.dump(info, open(os.path.join(o.out, o.name + '.json'), 'w')); print(info)
