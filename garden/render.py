"""blender -b -P garden/render.py -- NAME [--spp 64] [--scale 0.5] [--seed 1] [--out out]"""
import json, os, sys, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import argparse
import numpy as np
import bpy
import common, trees, meadow

a = argparse.ArgumentParser(); a.add_argument('name'); a.add_argument('--spp', type=int, default=64); a.add_argument('--scale', type=float, default=0.5); a.add_argument('--seed', type=int, default=1); a.add_argument('--out', default='out'); a.add_argument('--tall', type=int, default=720); a.add_argument('--dense', type=float, default=1.0)
o = a.parse_args(sys.argv[sys.argv.index('--') + 1:]); os.makedirs(o.out, exist_ok=True); t0 = time.time(); rng = np.random.default_rng(o.seed); s = common.studio(o.spp); kind, _, rest = o.name.partition('-')
if kind == 'meadow':
    W = int(1290 * o.scale); meadow.meadow(rng, W, int(round(W * meadow.RATIO)), o.dense); info = dict(size=[s.render.resolution_x, s.render.resolution_y])
else:
    trees.KINDS[kind](int(rest[0]), rest[1:], rng); common.ground(); bpy.context.view_layer.update(); pts = []
    for ob in bpy.data.objects:
        if ob.type == 'MESH' and ob.name != 'ground': v = np.zeros(len(ob.data.vertices) * 3, np.float32); ob.data.vertices.foreach_get('co', v); pts.append(v.reshape(-1, 3))
    info = common.frame(np.concatenate(pts), tall=o.tall, scale=o.scale)
print('built', round(time.time() - t0), 's'); s.render.filepath = os.path.join(os.path.abspath(o.out), o.name + '.png'); bpy.ops.render.render(write_still=True); info['name'] = o.name; info['seconds'] = round(time.time() - t0); json.dump(info, open(os.path.join(o.out, o.name + '.json'), 'w')); print(info)
