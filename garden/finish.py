"""After Blender: small previews beside the full pictures. python garden/finish.py OUT"""
import glob, os, sys
from PIL import Image
for f in glob.glob(os.path.join(sys.argv[1], '*.png')):
    im = Image.open(f); im = im if im.mode == 'RGBA' else im.convert('RGBA'); im.save(f)
