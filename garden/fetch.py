"""Brings the CC0 pictures the scripts name (see LICENSES.md) from Poly Haven into $TEX."""
import os, sys, urllib.request
WANT = {'2k': ['bark_willow_02'], '1k': ['brown_mud_dry']}
to = sys.argv[1]; os.makedirs(to, exist_ok=True)
for size, names in WANT.items():
    for n in names:
        for k in ('diff', 'rough', 'disp'):
            f = f'{n}_{k}_{size}.jpg'; p = os.path.join(to, f)
            if not os.path.exists(p):
                r = urllib.request.Request(f'https://dl.polyhaven.org/file/ph-assets/Textures/jpg/{size}/{n}/{f}', headers={'User-Agent': 'blender-scripts'}); open(p, 'wb').write(urllib.request.urlopen(r, timeout=120).read()); print(f)
