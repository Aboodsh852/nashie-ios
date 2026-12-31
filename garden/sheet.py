"""One small sheet of the scanned pictures, to choose by eye."""
import glob, os, sys
import bpy, numpy as np
tex, out = sys.argv[-2:]; os.makedirs(out, exist_ok=True); d = sorted(glob.glob(tex + '/*_diff_*.jpg')); print(d); n = 200; S = np.zeros((((len(d) + 6) // 7) * n, 7 * n, 4), np.float32); S[..., 3] = 1
for i, f in enumerate(d):
    im = bpy.data.images.load(f); im.scale(n, n); a = np.array(im.pixels[:]).reshape(n, n, 4); r, c = divmod(i, 7); S[S.shape[0] - (r + 1) * n:S.shape[0] - r * n, c * n:(c + 1) * n] = a
o = bpy.data.images.new('s', S.shape[1], S.shape[0]); o.pixels[:] = S.ravel(); o.filepath_raw = out + '/sheet.png'; o.file_format = 'PNG'; o.save()
h = sorted(glob.glob(tex + '/*.hdr')); print(h); w, k = 1400, 0; rows = []
for f in h:
    im = bpy.data.images.load(f); im.scale(w, w // 2); a = np.array(im.pixels[:]).reshape(w // 2, w, 4)[w // 4:w // 4 + 130]; a[..., :3] = np.clip(a[..., :3] / max(1e-6, np.percentile(a[..., :3], 97)), 0, 1); rows.append(a); rows.append(np.ones((6, w, 4)))
S = np.concatenate(rows[::-1]).astype(np.float32); o = bpy.data.images.new('h', w, S.shape[0]); o.pixels[:] = S.ravel(); o.filepath_raw = out + '/skies.png'; o.file_format = 'PNG'; o.save()
