"""Read-only benchmark of the TSP engine stages. Usage: python -B bench.py <tool dir> <dots>"""
import sys, time, tracemalloc
sys.path.insert(0, sys.argv[1])
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
import engine.export, engine.route, engine.stipple

n = int(sys.argv[2])
# synthetic 'portrait': dark blob, gradient background, some texture (deterministic)
W, H = 2400, 3200
rng = np.random.default_rng(3)
base = np.tile(np.linspace(235, 120, W, dtype=np.float32), (H, 1))
im = Image.fromarray(base.astype(np.uint8), 'L')
d = ImageDraw.Draw(im)
d.ellipse((600, 500, 1800, 2000), fill=70)
d.ellipse((850, 900, 1050, 1050), fill=20)
d.ellipse((1350, 900, 1550, 1050), fill=20)
d.rectangle((300, 2200, 2100, 3200), fill=50)
noise = Image.fromarray((rng.random((H, W)) * 40).astype(np.uint8), 'L')
im = Image.blend(im, noise, 0.15).filter(ImageFilter.GaussianBlur(3))

times = {}
def wrap(mod, name, key):
    f = getattr(mod, name)
    def w(*a, **k):
        t = time.perf_counter(); r = f(*a, **k); times[key] = times.get(key, 0) + time.perf_counter() - t; return r
    setattr(mod, name, w)
wrap(engine.export, 'stipple', 'stipple')
wrap(engine.export, 'tsp_path', 'route (greedy+2opt+oropt)')
wrap(engine.route, 'greedy_order', '  of which greedy start')
if len(sys.argv) > 3: tracemalloc.start()
t0 = time.perf_counter()
r = engine.export.compute(im, {'stipples': n})
total = time.perf_counter() - t0
peak = tracemalloc.get_traced_memory()[1] / 2**20
print(f'dots={n} working={r["W"]}x{r["H"]} points={len(r["path_px"])} total={total:.1f}s peak_traced={peak:.0f}MB')
for k, v in times.items():
    print(f'  {k}: {v:.1f}s')
