"""Brings the CC0 pictures the scripts name (see LICENSES.md) from Poly Haven into $TEX."""
import os, sys, urllib.request
WANT = {'2k': ['bark_willow_02', 'japanese_hackberry_bark', 'bark_brown_02', 'weathered_brown_planks'], '1k': ['brown_mud_dry', 'palm_tree_bark', 'japanese_cedar_bark', 'rock_wall_10', 'old_sandstone_02', 'wood_planks_grey', 'fine_grained_wood', 'sandstone_cracks', 'rock_boulder_dry']}
SKIES = ['kloofendal_43d_clear_puresky', 'kloofendal_48d_partly_cloudy_puresky', 'qwantani_puresky', 'syferfontein_0d_clear_puresky', 'autumn_field_puresky', 'mud_road_puresky', 'wasteland_clouds_puresky', 'kloppenheim_06_puresky', 'sunflowers_puresky']


def get(url, p):
    if os.path.exists(p): return
    r = urllib.request.Request(url, headers={'User-Agent': 'blender-scripts'})
    try: data = urllib.request.urlopen(r, timeout=180).read()
    except Exception as e: print('NOT THERE', url, e); return
    open(p, 'wb').write(data); print(os.path.basename(p))


to = sys.argv[1]; os.makedirs(to, exist_ok=True)
for size, names in WANT.items():
    for n in names:
        for k in ('diff', 'rough', 'disp'): get(f'https://dl.polyhaven.org/file/ph-assets/Textures/jpg/{size}/{n}/{n}_{k}_{size}.jpg', os.path.join(to, f'{n}_{k}_{size}.jpg'))
for n in SKIES: get(f'https://dl.polyhaven.org/file/ph-assets/HDRIs/hdr/2k/{n}_2k.hdr', os.path.join(to, f'{n}_2k.hdr'))
