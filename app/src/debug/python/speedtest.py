"""Speed test of the TSP engine on the device. Same synthetic picture as dev/bench/bench.py,
so phone, emulator and PC numbers can be compared. Read-only: writes no files."""
import hashlib
import json
import os
import platform
import sys
import time

import numpy as np
from PIL import Image, ImageDraw, ImageFilter


def synthetic_picture():
    """Deterministic 'portrait': dark blob, gradient background, some texture (as bench.py)."""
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
    return Image.blend(im, noise, 0.15).filter(ImageFilter.GaussianBlur(3))


def peak_rss_mb():
    """Highest resident memory of the whole app process so far (Linux VmHWM), in MB."""
    try:
        with open('/proc/self/status') as f:
            for line in f:
                if line.startswith('VmHWM:'):
                    return int(line.split()[1]) / 1024
    except OSError:
        pass
    return -1.0


def face_check():
    import cv2
    from engine import image
    folder = getattr(getattr(cv2, 'data', None), 'haarcascades', '')
    xml = os.path.join(folder, 'haarcascade_frontalface_default.xml') if folder else ''
    status = image.face_detector_status() or 'ok'
    loaded = False
    if xml and os.path.isfile(xml):
        loaded = not cv2.CascadeClassifier(xml).empty()
    return {'cv2_data_folder': bool(folder), 'cascade_file': bool(xml) and os.path.isfile(xml),
            'cascade_loads': loaded, 'detector_status': status}


def run(dots, progress=None):
    """Run density + stipple + route for `dots` dots. `progress` is a Java/Kotlin object with
    onProgress(double, String), or None. Returns a JSON string."""
    import cv2
    import scipy
    from engine import export, route

    times = {}

    def wrap(mod, name, key):
        f = getattr(mod, name)

        def w(*a, **k):
            t = time.perf_counter()
            r = f(*a, **k)
            times[key] = times.get(key, 0.0) + time.perf_counter() - t
            return r
        setattr(mod, name, w)
        return f

    originals = [(export, 'stipple', wrap(export, 'stipple', 'stipple_s')),
                 (export, 'tsp_path', wrap(export, 'tsp_path', 'route_s')),
                 (route, 'greedy_order', wrap(route, 'greedy_order', 'greedy_start_s'))]

    def report(f, text):
        if progress is not None:
            progress.onProgress(float(f), str(text))

    try:
        rss_before = peak_rss_mb()
        t = time.perf_counter()
        im = synthetic_picture()
        times['picture_s'] = time.perf_counter() - t
        export.clear_dots_cache()      # compute() reuses placed dots: time a real placement
        t0 = time.perf_counter()
        r = export.compute(im, {'stipples': int(dots)}, progress=report)
        total = time.perf_counter() - t0
    finally:
        for mod, name, f in originals:
            setattr(mod, name, f)

    path = np.asarray(r['path_px'])
    fingerprint = hashlib.sha1(np.round(path, 3).astype(np.float64).tobytes()).hexdigest()[:12]
    return json.dumps({
        'dots': int(dots),
        'points': int(len(path)),
        'working_px': f'{r["W"]}x{r["H"]}',
        'total_s': round(total, 1),
        **{k: round(v, 1) for k, v in times.items()},
        'peak_rss_before_mb': round(rss_before),
        'peak_rss_mb': round(peak_rss_mb()),
        'path_fingerprint': fingerprint,
        'python': platform.python_version(),
        'machine': platform.machine(),
        'cpus': os.cpu_count(),
        'numpy': np.__version__, 'scipy': scipy.__version__, 'opencv': cv2.__version__,
        'pillow': __import__('PIL').__version__,
        'faces': face_check(),
    })


def dump(dots, out_path):
    """Same run as run(), but saves the three stages to an .npz for a PC <-> device comparison:
    dens (tone map), pts (dots before routing), path (final line). Returns out_path."""
    from engine import export
    keep = {}
    originals = {}
    for name in ('density', 'stipple'):
        f = getattr(export, name)
        originals[name] = f

        def w(*a, _f=f, _n=name, **k):
            r = _f(*a, **k)
            keep.setdefault(_n, r)   # first call only
            return r
        setattr(export, name, w)
    export.clear_dots_cache()          # a cached dot set would skip stipple()
    try:
        r = export.compute(synthetic_picture(), {'stipples': int(dots)})
    finally:
        for name, f in originals.items():
            setattr(export, name, f)
    np.savez_compressed(out_path, dens=np.asarray(keep['density'], np.float64),
                        pts=np.asarray(keep['stipple'], np.float64),
                        path=np.asarray(r['path_px'], np.float64))
    return out_path


if __name__ == '__main__' and len(sys.argv) > 3:
    # PC: python -B speedtest.py <engine dir> <dots> <out.npz>
    sys.path.insert(0, sys.argv[1])
    print(dump(int(sys.argv[2]), sys.argv[3]))
elif __name__ == '__main__':
    # PC: python -B speedtest.py <engine dir> <dots>   (prints the same JSON for comparison)
    sys.path.insert(0, sys.argv[1])
    print(run(int(sys.argv[2])))
