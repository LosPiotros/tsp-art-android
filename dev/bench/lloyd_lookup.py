"""Per-round cost of the nearest-dot lookup in Lloyd stippling, three ways (PC benchmark)."""
import os, sys, time, tempfile
import numpy as np
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [os.environ.get('TSP_ENGINE', os.path.join(HERE, '..', '..', '..', 'polargraph', 'TSP art tool')),
                os.path.join(HERE, '..', '..', 'app', 'src', 'main', 'python')]
import tspapp, engine.export, engine.defaults, engine.stipple
from scipy.spatial import cKDTree
from scipy import ndimage
import cv2

d = tempfile.mkdtemp()
tspapp.open_picture(sys.argv[1], d)
captured = {}
orig = engine.stipple.stipple
def grab(dens, n, iters, *a, **k):
    captured.update(dens=dens, n=n, iters=iters); return orig(dens, n, 2, *a, **k)
engine.export.stipple = grab
engine.export.compute(tspapp._gray(), {**engine.defaults.DEFAULTS, 'stipples': 30000})
engine.export.stipple = orig
dens, n = captured['dens'], captured['n']
H, W = dens.shape
print('grid', W, 'x', H, 'pixels with ink', int((dens > 0).sum()), 'dots', n, 'iters', captured['iters'])
pts = orig(dens, n, 6)
ys, xs = np.nonzero(dens > 0); pix = np.c_[xs + 0.5, ys + 0.5]

def t(f, reps=3):
    f(); s = time.perf_counter()
    for _ in range(reps): r = f()
    return (time.perf_counter() - s) / reps * 1000, r
ms, lab_kd = t(lambda: cKDTree(pts).query(pix, workers=-1)[1]); print(f'kd all cores {ms:.0f} ms')
ms, _ = t(lambda: cKDTree(pts).query(pix, workers=4)[1]); print(f'kd 4 threads {ms:.0f} ms')
ms, _ = t(lambda: cKDTree(pts).query(pix, workers=1)[1]); print(f'kd 1 thread  {ms:.0f} ms')
pi = np.clip(np.floor(pts).astype(int), 0, [W - 1, H - 1])
def edt():
    seeds = np.ones((H, W), bool); seeds[pi[:, 1], pi[:, 0]] = False
    owner = np.full((H, W), -1, np.int64); owner[pi[:, 1], pi[:, 0]] = np.arange(n)
    iy, ix = ndimage.distance_transform_edt(seeds, return_distances=False, return_indices=True)
    return owner[iy[ys, xs], ix[ys, xs]]
ms, lab_edt = t(edt); print(f'edt exact (snapped) {ms:.0f} ms, same owner {np.mean(lab_edt == lab_kd)*100:.2f} %')
def cvl():
    seeds = np.ones((H, W), np.uint8); seeds[pi[:, 1], pi[:, 0]] = 0
    _, lab = cv2.distanceTransformWithLabels(seeds, cv2.DIST_L2, 5, labelType=cv2.DIST_LABEL_PIXEL)
    zy, zx = np.nonzero(seeds == 0)           # label k = k-th zero pixel in raster order
    owner = np.full((H, W), -1, np.int64); owner[pi[:, 1], pi[:, 0]] = np.arange(n)
    m = np.r_[-1, owner[zy, zx]]
    return m[lab[ys, xs]]
ms, lab_cv = t(cvl); print(f'cv2 labels (approx) {ms:.0f} ms, same owner {np.mean(lab_cv == lab_kd)*100:.2f} %')
