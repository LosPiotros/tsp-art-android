"""Speed and quality of dot placement schedules (PC benchmark, engine untouched).

Quality numbers (lower is better for both):
  fidelity  how far the dot count per 40x40 block is from what the picture asks for (L1, %)
  evenness  spread of nearest-neighbour distances, after scaling by the local density
            (coefficient of variation; even "blue noise" dots score low)
Run: .venv310/Scripts/python dev/bench/lloyd_quality.py PICTURE [DOTS] (engine: env TSP_ENGINE
or ../polargraph/TSP art tool next to this repo)"""
import sys, time, tempfile
import numpy as np
import os
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [os.environ.get('TSP_ENGINE', os.path.join(HERE, '..', '..', '..', 'polargraph', 'TSP art tool')),
                os.path.join(HERE, '..', '..', 'app', 'src', 'main', 'python')]
import tspapp, engine.export, engine.defaults, engine.stipple
from PIL import Image
from scipy.spatial import cKDTree
from scipy.ndimage import gaussian_filter
import cv2

PIC = sys.argv[1]  # path to a test picture
DOTS = int(sys.argv[2]) if len(sys.argv) > 2 else 30000
WORKERS = 4                    # like a phone


def get_density():
    d = tempfile.mkdtemp()
    tspapp.open_picture(PIC, d)
    cap = {}
    def grab(dens, n, iters, *a, **k):
        cap.update(dens=dens, n=n, iters=iters)
        raise StopIteration
    engine.export.stipple = grab
    try:
        engine.export.compute(tspapp._gray(), {**engine.defaults.DEFAULTS, 'stipples': DOTS})
    except StopIteration:
        pass
    engine.export.stipple = engine.stipple.stipple
    return cap['dens'], cap['n'], cap['iters']


def lookup_kd(pts, pix, H, W, ys, xs):
    return cKDTree(pts).query(pix, workers=WORKERS)[1]


def lookup_cv(pts, pix, H, W, ys, xs):
    n = len(pts)
    pi = np.clip(np.floor(pts).astype(np.int64), 0, [W - 1, H - 1])
    seeds = np.ones((H, W), np.uint8)
    seeds[pi[:, 1], pi[:, 0]] = 0
    _, lab = cv2.distanceTransformWithLabels(seeds, cv2.DIST_L2, 5, labelType=cv2.DIST_LABEL_PIXEL)
    owner = np.full((H, W), -1, np.int64)
    owner[pi[:, 1], pi[:, 0]] = np.arange(n)
    zy, zx = np.nonzero(seeds == 0)
    m = np.r_[-1, owner[zy, zx]]
    return m[lab[ys, xs]]


class Lazy:
    """Exact nearest-dot labels that only re-query pixels whose owner might have changed.
    A pixel keeps its owner while  dist(pixel, owner now) <= d2_ref - drift,  where d2_ref is
    the distance to its second-nearest dot when last queried and drift is how far any dot can
    have moved since then (sum of the largest move per round)."""
    def __init__(self):
        self.lab = None

    def __call__(self, pts, pix, H, W, ys, xs):
        if self.lab is None or len(self.lab) != len(pix):
            d, i = cKDTree(pts).query(pix, k=2, workers=WORKERS)
            self.lab, self.d2 = i[:, 0].copy(), d[:, 1].copy()
            self.ref = np.zeros(len(pix))          # drift total when each pixel was queried
            self.drift, self.prev = 0.0, pts.copy()
            self.requeried = []
            return self.lab
        self.drift += float(np.sqrt(((pts - self.prev) ** 2).sum(1)).max())
        self.prev = pts.copy()
        own = pts[self.lab]
        down = np.sqrt(((pix - own) ** 2).sum(1))
        bad = down > self.d2 - (self.drift - self.ref)
        if bad.any():
            d, i = cKDTree(pts).query(pix[bad], k=2, workers=WORKERS)
            self.lab[bad], self.d2[bad], self.ref[bad] = i[:, 0], d[:, 1], self.drift
        self.requeried.append(bad.mean())
        return self.lab


def lloyd(dens, pts, iters, lookup):
    n = len(pts)
    H, W = dens.shape
    ys, xs = np.nonzero(dens > 0)
    w = dens[ys, xs].astype(np.float64)
    pix = np.c_[xs + 0.5, ys + 0.5]
    wx, wy = w * pix[:, 0], w * pix[:, 1]
    for _ in range(iters):
        lab = lookup(pts, pix, H, W, ys, xs)
        if isinstance(lookup, Lazy) and lookup.requeried:
            pass
        ok_px = lab >= 0
        sw = np.bincount(lab[ok_px], w[ok_px], n)
        ok = sw > 0
        new = pts.copy()
        new[ok, 0] = np.bincount(lab[ok_px], wx[ok_px], n)[ok] / sw[ok]
        new[ok, 1] = np.bincount(lab[ok_px], wy[ok_px], n)[ok] / sw[ok]
        pts = new
    return pts


def shrink(dens, f):
    H, W = dens.shape
    return np.asarray(Image.fromarray(dens.astype(np.float32)).resize(
        (int(round(W / f)), int(round(H / f))), Image.Resampling.BOX), np.float64)


def run(dens, n, schedule, lookup, seed=1):
    """schedule: [(factor, iterations), ...] coarse to fine."""
    H, W = dens.shape
    rng = np.random.default_rng(seed)
    p = dens.ravel() / dens.sum()
    idx = rng.choice(dens.size, n, replace=False, p=p)
    pts = np.c_[idx % W, idx // W].astype(np.float64) + rng.random((n, 2))
    for f, it in schedule:
        if it == 0:
            continue
        d = dens if f == 1 else shrink(dens, f)
        sc = np.array([d.shape[1] / W, d.shape[0] / H])
        pts = lloyd(d, pts * sc, it, lookup) / sc
    return pts


def quality(dens, pts):
    H, W = dens.shape
    B = 40
    cnt, _, _ = np.histogram2d(pts[:, 1], pts[:, 0], bins=[np.linspace(0, H, B + 1), np.linspace(0, W, B + 1)])
    want = np.add.reduceat(np.add.reduceat(dens, np.linspace(0, H, B + 1).astype(int)[:-1], 0),
                           np.linspace(0, W, B + 1).astype(int)[:-1], 1)
    fid = np.abs(cnt / cnt.sum() - want / want.sum()).sum() * 50
    sm = gaussian_filter(dens, 8)
    loc = sm[np.clip(pts[:, 1].astype(int), 0, H - 1), np.clip(pts[:, 0].astype(int), 0, W - 1)]
    nn = cKDTree(pts).query(pts, k=2)[0][:, 1]
    keep = loc > 0.05 * sm.max()
    z = nn[keep] * np.sqrt(loc[keep])
    return fid, z.std() / z.mean()


if __name__ == '__main__':
    dens, n, iters = get_density()
    print(f'grid {dens.shape[1]}x{dens.shape[0]}, {n} dots, {iters} rounds, {WORKERS} threads')
    today = engine.stipple._stages(dens.shape[0], dens.shape[1], iters, None)   # the engine's own plan
    variants = {
        'today (kd, engine stages)': (today, lookup_kd),
        'kd 1/4 1/2 2/3 full 25/12/8/5': ([(4, 25), (2, 12), (1.5, 8), (1, 5)], lookup_kd),
    }
    for name, (sch, lk) in variants.items():
        t = time.perf_counter()
        pts = run(dens, n, sch, lk)
        dt = time.perf_counter() - t
        fid, even = quality(dens, pts)
        extra = ''
        if isinstance(lk, Lazy):
            extra = '  re-queried per round: ' + ' '.join(f'{x*100:.0f}' for x in lk.requeried[::5]) + ' %'
        print(f'{name:30s} {dt:6.1f} s   fidelity {fid:5.2f} %   evenness {even:.3f}{extra}')
