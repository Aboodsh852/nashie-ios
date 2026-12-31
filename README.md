# The garden

Pictures of an orchard for a children's app: a meadow, five kinds of tree at five ages, and what stands among them. Everything is grown by the scripts in `garden/`, path-traced once with Blender on GitHub Actions, and shown in the app as still pictures.

- `garden/jobs.json` names what to draw; a push to `garden` draws it and sends the pictures to the branch `results-garden`.
- One camera (60 m away, 10° up, long lens) and one sun (upper left) for everything: `garden/common.py`.
- `LICENSES.md` lists the CC0 pictures used for bark, earth, wood and stone.
