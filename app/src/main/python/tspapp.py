"""The app's one door into the engine.

JSON and file paths in, JSON out. No drawing rules here: everything is the engine's.
Large data (picture, mask, last line) stays in this module between calls.
progress: object with onProgress(float, str) or None. cancel: object with is_set() or None.
Every call returns a JSON string {"status": "ok"|"cancelled"|"error", ...}."""
import json
import os
import time
import traceback

import numpy as np

import engine.colour
import engine.defaults
import engine.export
import engine.fields
import engine.image
import engine.layers
import engine.machine
import engine.paper
import engine.project_file
import engine.route

_S = {'path': None, 'photo': None, 'prep': {}, 'mask': None, 'comp': None, 'layers': None, 'settings': {}}


def _reply(fn):
    def w(*a, **k):
        try:
            return json.dumps({'status': 'ok', **(fn(*a, **k) or {})})
        except engine.defaults.Cancelled:
            return json.dumps({'status': 'cancelled'})
        except ValueError as e:          # engine's plain-language errors
            return json.dumps({'status': 'error', 'message': str(e)})
        except Exception as e:           # unexpected: the traceback goes to logcat and to the
            traceback.print_exc()        # app, which keeps the last one for an error report
            return json.dumps({'status': 'error', 'message': f'{type(e).__name__}: {e}',
                               'trace': traceback.format_exc()[-8000:]})
    w.__name__ = fn.__name__
    return w


def _throttled(progress, every=0.1):
    if progress is None:
        return engine.defaults._noop
    last = [0.0]

    def f(frac, text):
        now = time.monotonic()
        if now - last[0] >= every or frac >= 1:
            last[0] = now
            progress.onProgress(float(frac), str(text))
    return f


def _settings(settings_json, validate=True):
    """The engine defaults with the app's settings on top. With validate, settings the engine
    rejects raise its own plain-language message."""
    s = {**engine.defaults.DEFAULTS, **json.loads(settings_json or '{}')}
    problems = engine.export.check_settings(s) if validate else []
    if problems:
        raise ValueError(' '.join(problems))
    return s


def _gray():
    if _S['photo'] is None:
        raise ValueError('Open a picture first.')
    p = {**engine.defaults.PREP_DEFAULTS, **_S['prep']}
    im = engine.image.orient(_S['photo'], p['rotate'], p['flip'])
    return engine.image.prepare(im, p, _S['mask'])


def _rgb():
    """The prepared photo in colour, for colour layers (same edits as _gray)."""
    p = {**engine.defaults.PREP_DEFAULTS, **_S['prep']}
    return engine.image.prepare_rgb(engine.image.orient(_S['photo'], p['rotate'], p['flip']), p, _S['mask'])


def _layers(s):
    """The colour layers generated for these pens, or None (one pen, or not generated)."""
    L = _S.get('layers')
    if not L or engine.colour.parse_pens(s['pens']) != engine.colour.parse_pens(_S['settings'].get('pens', '')):
        return None
    return L


def _place_layers(layers, s):
    """Every layer placed, and one info for them all (line and time added up)."""
    placed = [engine.export.place(c, s) for c in layers]
    info = dict(placed[0]['info'])
    info.update(
        stipples=sum(c['stipples'] for c in layers),
        line_length_m=round(sum(p['info']['line_length_m'] for p in placed), 1),
        estimated_plot_min=sum(p['info']['estimated_plot_min'] for p in placed),
        long_jumps=sum(p['info']['long_jumps'] for p in placed),
        area_errors=[e for p in placed for e in p['info']['area_errors']],
        area_warnings=[w for p in placed for w in p['info']['area_warnings']],
        pens=', '.join(c['pen'][0] for c in layers))
    return placed, info


@_reply
def styles():
    """Every line style, grouped, with a short name and a description (engine.fields.styles)."""
    return {'styles': engine.fields.styles()}


@_reply
def advise():
    """Three line styles that suit the open picture, best first, with reasons (engine.advice)."""
    from engine import advice
    p = {**engine.defaults.PREP_DEFAULTS, **_S['prep']}
    if _S.get('faces') is None:
        _S['faces'] = engine.image.find_faces(engine.image.orient(_gray_photo(), p['rotate'], p['flip']))
    faces = _faces_in_crop(_S['faces'], p['crop'])
    gray = _gray()
    return {'styles': advice.recommend(gray, faces), 'kind': advice.kind(gray, faces)}


def _faces_in_crop(faces, crop):
    """The faces whose centre the crop keeps. Faces and crop are both fractions of the turned,
    uncropped photo, so a face cropped away no longer makes the advice a portrait."""
    if not crop:
        return faces
    x0, y0, x1, y1 = crop
    return [f for f in faces if x0 <= (f[0] + f[2]) / 2 <= x1 and y0 <= (f[1] + f[3]) / 2 <= y1]


def _gray_photo():
    if _S['photo'] is None:
        raise ValueError('Open a picture first.')
    return _S['photo']


@_reply
def style_preview(key, settings_json, cache_dir, cancel=None):
    """A small, rough drawing of the open picture in one line style, for the style picker."""
    s = _settings(settings_json)
    s['line_style'] = key
    img, _ = engine.export.quick_image(_gray(), s, cancel=cancel, level='draft', px_per_mm=1.2)
    out = os.path.join(cache_dir, 'styles', key + '.png')
    os.makedirs(os.path.dirname(out), exist_ok=True)
    img.save(out)
    return {'png': out}


@_reply
def translations(lang='pl'):
    """The PC tool's interface texts in another language ({English: translated}). Polish comes
    from the engine's gui/i18n.py, which is kept out of git: without it there is no table and
    the app's own assets/i18n texts are used alone."""
    if lang != 'pl':
        return {'texts': {}}
    try:
        from gui.i18n import PL
    except ImportError:
        return {'texts': {}}
    return {'texts': dict(PL)}


@_reply
def fields():
    return {'fields': engine.fields.fields(), 'defaults': engine.defaults.DEFAULTS}


@_reply
def board(settings_json):
    """Machine-coordinate sketch data (mm, 0,0 = left motor, Y down): motors, safe area, home,
    paper rectangle. For the My plotter screen."""
    s = _settings(settings_json, validate=False)
    m = engine.machine.MachineConfig.from_settings(s)
    pw, ph = engine.paper.paper_size(s)
    x0, y0 = m.work_to_machine([[s['paper_center_x'] - pw / 2, s['paper_top_y']]])[0]
    lo, hi = m.x_range
    top, bottom = m.y_range
    return {'machine': m.machine, 'm28': m.m28, 'home': list(m.home), 'area': [lo, top, hi, bottom],
            'tension_y': m.tension_y, 'bed': [m.bed_w, m.bed_h],
            'paper': [float(x0), float(y0), float(x0 + pw), float(y0 + ph)]}


@_reply
def machine_profiles():
    """The starting points for My plotter: [{key, name, description}]."""
    return {'profiles': [{'key': k, 'name': n, 'description': d} for k, (n, d, _) in engine.machine.PROFILES.items()]}


@_reply
def apply_profile(key, settings_json):
    """The settings that change when the owner picks a machine profile (machine values, and
    where the paper goes so it fits that machine's safe area)."""
    return {'values': engine.paper.apply_profile(key, _settings(settings_json, validate=False))}


@_reply
def check(settings_json):
    """The engine's own problems with these settings ([] = fine)."""
    return {'problems': engine.export.check_settings(_settings(settings_json, validate=False))}


@_reply
def suggest(settings_json):
    """The engine's dot count for this paper, pen and picture shape."""
    s = _settings(settings_json, validate=False)
    g = _gray()
    return {'stipples': engine.paper.suggest_stipples(s, g.width / g.height)}


@_reply
def open_picture(path, cache_dir, display_side=1600):
    """Open once (EXIF turn here only). Writes a display PNG Kotlin shows."""
    im = engine.image.load_photo(path)
    _S.update(path=path, photo=im, prep={}, mask=None, comp=None, layers=None, faces=None, drawing_dots=[])
    out = os.path.join(cache_dir, 'display.png')
    engine.image.shrink(im, display_side).save(out)
    return {'w': im.width, 'h': im.height, 'display_png': out}


@_reply
def set_edits(edits_json):
    """Crop, box, strokes, tone, rotate, flip, cutout... as fractions (PREP_DEFAULTS keys).
    Turning or mirroring clears crop, box, strokes and mask, as on the PC."""
    new = json.loads(edits_json or '{}')
    old = _S['prep']
    if (new.get('rotate', old.get('rotate', 0)) != old.get('rotate', 0)
            or new.get('flip', old.get('flip', False)) != old.get('flip', False)):
        new = {**new, 'crop': None, 'box': None, 'strokes': []}
        _S['mask'] = None
        _S['faces'] = None
    _S['prep'] = {**old, **new}
    _S['comp'] = _S['layers'] = None
    return {'prep': _S['prep']}


@_reply
def photo_on_paper(settings_json, cache_dir, px_per_mm=4):
    """The prepared photo (crop, tone, cut-out) on its paper, exactly where the drawing goes,
    at the preview's scale: for the before/after slider."""
    from PIL import Image
    s = _settings(settings_json, validate=False)
    g = _gray()
    pw, ph = engine.paper.paper_size(s)
    sc, ox, oy = engine.paper.fit_params(g.width, g.height, s)
    page = Image.new('L', (max(1, round(pw * px_per_mm)), max(1, round(ph * px_per_mm))), 255)
    w, h = max(1, round(g.width * sc * px_per_mm)), max(1, round(g.height * sc * px_per_mm))
    page.paste(g.resize((w, h), Image.Resampling.LANCZOS), (round(ox * px_per_mm), round(oy * px_per_mm)))
    out = os.path.join(cache_dir, 'photo_on_paper.png')
    page.save(out)
    return {'png': out}


@_reply
def edit_view(cache_dir, side=1200):
    """The turned photo with tone and cut-out applied, NOT cropped (the editor draws the crop
    frame on it). Fractions in edits refer to this picture."""
    if _S['photo'] is None:
        raise ValueError('Open a picture first.')
    p = {**engine.defaults.PREP_DEFAULTS, **_S['prep']}
    im = engine.image.orient(_S['photo'], p['rotate'], p['flip'])
    g = engine.image.prepare(engine.image.shrink(im, side), {**p, 'crop': None}, _S['mask'])
    out = os.path.join(cache_dir, 'edit_view.png')
    g.save(out)
    return {'png': out, 'w': g.width, 'h': g.height, 'prep': p, 'has_mask': _S['mask'] is not None}


@_reply
def cut_out():
    """Background removal from the subject box and strokes (OpenCV GrabCut)."""
    p = {**engine.defaults.PREP_DEFAULTS, **_S['prep']}
    if not p['box']:
        raise ValueError('Draw a box round the subject first.')
    im = engine.image.orient(_S['photo'], p['rotate'], p['flip'])
    _S['mask'] = engine.image.compute_mask(im, p['box'], p['strokes'])
    return {}


@_reply
def preview(settings_json, cache_dir, level='draft', cancel=None):
    """Rough drawing on its paper as a PNG. level 'draft' (slider moving) or 'quick'."""
    s = _settings(settings_json)
    img, dots = engine.export.quick_image(_gray(), s, cancel=cancel,
                                        level=True if level == 'quick' else 'draft')
    out = os.path.join(cache_dir, f'preview_{level}.png')
    img.save(out)
    return {'png': out, 'dots': int(dots)}


def _dots_reporter(progress, s, cache_dir, every=0.4):
    """While dots are placed, write them (float32 x, y as fractions of the paper) to
    cache_dir/dots.bin at most every `every` seconds and call progress.onDots(path, count)."""
    if progress is None or cache_dir is None or not hasattr(progress, 'onDots'):
        return None
    pw, ph = engine.paper.paper_size(s)
    path = os.path.join(cache_dir, 'dots.bin')
    last = [0.0]

    def f(pts, W, H):
        now = time.monotonic()
        if now - last[0] < every:
            return
        last[0] = now
        sc, ox, oy = engine.paper.fit_params(W, H, s)
        xy = np.c_[(ox + pts[:, 0] * sc) / pw, (oy + pts[:, 1] * sc) / ph].astype('<f4')
        tmp = path + '.tmp'
        xy.tofile(tmp)
        os.replace(tmp, path)
        progress.onDots(path, int(len(xy)))
    return f


@_reply
def generate(settings_json, progress=None, cancel=None, cache_dir=None):
    """The full line. Kept here; export() writes it without recomputing. With cache_dir, also
    a picture of the finished drawing at its real pen width (4 px per mm), and the dots while
    they are placed (see _dots_reporter)."""
    s = _settings(settings_json)
    _S['dots_keys'], _S['drawing_dots'] = [], []     # the dot sets this drawing uses (save_dots)
    if engine.colour.parse_pens(s['pens']):         # colour layers: one line per pen
        layers = engine.layers.compute_layers(_rgb(), s, progress=_throttled(progress), cancel=cancel)
        _S.update(comp=None, layers=layers, settings=s, comp_prep=dict(_S['prep']),
                  drawing_dots=list(_S['dots_keys']))
        placed, info = _place_layers(layers, s)
        out = {'info': info}
        if cache_dir:
            pw, ph = placed[0]['paper']
            png = os.path.join(cache_dir, 'drawing.png')
            engine.layers.mix_render([p['P_paper'] for p in placed], [c['pen'] for c in layers], pw, ph,
                                   float(s['pen_mm']), px_per_mm=4).save(png)
            out['png'] = png
        return out
    comp = engine.export.compute(_gray(), s, progress=_throttled(progress), cancel=cancel,
                               on_dots=_dots_reporter(progress, s, cache_dir))
    _S.update(comp=comp, layers=None, settings=s, comp_prep=dict(_S['prep']),
              drawing_dots=list(_S['dots_keys']))
    pl = engine.export.place(comp, s)
    out = {'info': pl['info']}
    if cache_dir:
        pw, ph = pl['paper']
        png = os.path.join(cache_dir, 'drawing.png')
        engine.export.render_true(pl['P_paper'], pw, ph, float(s['pen_mm']), px_per_mm=4).save(png)
        out['png'] = png
    return out


@_reply
def prep_state():
    """Cheap: is there a background cut-out, and is it in use (for the style advice)."""
    return {'has_mask': _S['mask'] is not None, 'cutout': bool(_S['prep'].get('cutout'))}


@_reply
def long_jumps(max_lines=400):
    """The long straight moves of the last drawing (the engine's own jump rule), as
    [x0, y0, x1, y1] fractions of the paper, longest first, for a red mark in the preview.
    Read only: the line and its G-code stay as they are. Colour layers: none (empty list)."""
    if _S['comp'] is None:
        return {'lines': []}
    pl = engine.export.place(_S['comp'], _S['settings'])
    P = np.asarray(pl['P_paper'], float)
    pw, ph = pl['paper']
    if len(P) < 3:
        return {'lines': []}
    m = np.asarray(engine.route.jump_mask(P), bool)
    idx = np.flatnonzero(m)
    seg = np.linalg.norm(P[idx + 1] - P[idx], axis=1)
    idx = idx[np.argsort(-seg)][:max_lines]
    return {'lines': [[P[i, 0] / pw, P[i, 1] / ph, P[i + 1, 0] / pw, P[i + 1, 1] / ph] for i in idx]}


@_reply
def simulate(cache_dir, max_points=120000):
    """The line exactly as it will be exported, for the plot simulator: a float32 file of
    (x mm, y mm, seconds) per point, paper millimetres, time as the plotter's planner would take."""
    if _S['comp'] is None and _S.get('layers'):
        raise ValueError('The plot simulator shows one pen. It is not available for colour layers.')
    if _S['comp'] is None:
        raise ValueError('Generate the drawing first.')
    s = _S['settings']
    pl = engine.export.place(_S['comp'], s)
    P = np.asarray(pl['P_paper'], np.float64)
    feed = float(s['feed']) if pl.get('feeds') is None else pl['feeds']
    t = engine.route.plot_times(P, feed, float(s['accel']), float(s['jdev']))
    # for following the plotter: the G-code line of every point, and its time
    _S['sim_lines'] = (_S['comp'], engine.export.gcode_line_numbers(pl['P_work'], s), t)
    if len(P) > max_points:            # only thins what is drawn on screen; times stay exact
        keep = np.unique(np.r_[np.linspace(0, len(P) - 1, max_points).astype(int), len(P) - 1])
        P, t = P[keep], t[keep]
    out = os.path.join(cache_dir, 'sim.bin')
    np.c_[P, t].astype('<f4').tofile(out)
    pw, ph = pl['paper']
    return {'bin': out, 'n': int(len(P)), 'paper': [pw, ph], 'seconds': float(t[-1]) if len(t) else 0.0,
            'pen_mm': float(s['pen_mm'])}


@_reply
def sim_time(received, loaded_name, name=''):
    """Following the plotter: when the file CNCjs has loaded (loaded_name) is this drawing's
    G-code, the simulator time (s) at line `received` (what CNCjs has sent so far). Fast; needs
    simulate() first. {'match': False} for any other file."""
    cache = _S.get('sim_lines')
    if _S['comp'] is None or cache is None or cache[0] is not _S['comp']:
        return {'match': False}
    s = _S['settings']
    expected = engine.layers.default_name({**s, 'image': (name or 'drawing') + '.png'}, _S['comp']['stipples'])
    if os.path.basename(str(loaded_name)) != expected + '.gcode':
        return {'match': False}
    _, lines, t = cache
    i = int(np.clip(np.searchsorted(lines, int(received), 'right') - 1, 0, len(t) - 1))
    return {'match': True, 'seconds': float(t[i])}


@_reply
def save_project(path, settings_json):
    """The whole drawing as one .tspart file (same format as the PC tool): settings, photo edits,
    the original picture, the cut-out and, once generated, the line."""
    if not _S.get('path'):
        raise ValueError('Open a picture first.')
    s = _settings(settings_json, validate=False)
    engine.project_file.save_project(path, s, {**engine.defaults.PREP_DEFAULTS, **_S['prep']}, _S['path'],
                              mask=_S['mask'], comp=_S['comp'], comp_prep=_S.get('comp_prep'))
    return {'path': path}


def _same_prep(a, b):
    def norm(p):
        return json.loads(json.dumps(engine.project_file._jsonable({**engine.defaults.PREP_DEFAULTS, **p})))
    return norm(a) == norm(b)


@_reply
def open_project(path, cache_dir, display_side=1600):
    """Open a .tspart file. Returns its settings and, when it holds a line, the drawing info."""
    d = engine.project_file.load_project(path)
    # keep the picture's own name, so later saves and G-code names still carry it
    folder = os.path.join(cache_dir, 'project')
    os.makedirs(folder, exist_ok=True)
    for old in os.listdir(folder):
        os.remove(os.path.join(folder, old))
    pic = os.path.join(folder, os.path.basename(d['picture_name']) or 'picture.png')
    with open(pic, 'wb') as f:
        f.write(d['picture'])
    im = engine.image.load_photo(pic)
    prep = {k: v for k, v in d['prep'].items() if k in engine.defaults.PREP_DEFAULTS}
    _S.update(path=pic, photo=im, prep=prep, mask=d['mask'], comp=None, layers=None, comp_prep=None, faces=None,
              drawing_dots=[])
    out = os.path.join(cache_dir, 'display.png')
    engine.image.shrink(im, display_side).save(out)
    known = {k: v for k, v in d['fields'].items() if k in engine.defaults.DEFAULTS}
    res = {'settings': known, 'display_png': out, 'w': im.width, 'h': im.height,
           'name': os.path.splitext(d['picture_name'])[0]}
    if d['comp'] is not None and d['comp_prep'] is not None and _same_prep(d['comp_prep'], prep):
        s = {**engine.defaults.DEFAULTS, **known}
        _S.update(comp=d['comp'], comp_prep=prep, settings=s)
        pl = engine.export.place(d['comp'], s)
        pw, ph = pl['paper']
        png = os.path.join(cache_dir, 'drawing.png')
        engine.export.render_true(pl['P_paper'], pw, ph, float(s['pen_mm']), px_per_mm=4).save(png)
        res.update(info=pl['info'], png=png)
    return res


def _gcode(name, settings_json):
    """(file name, G-code text, info) of the generated line. Refused when the line leaves the
    machine's safe area, as on the PC."""
    if _S['comp'] is None:
        raise ValueError('Generate the drawing first.')
    s = _settings(settings_json) if settings_json else dict(_S['settings'])
    pl = engine.export.place(_S['comp'], s)
    if pl['info']['area_errors']:
        raise ValueError('No G-code written: ' + ' '.join(pl['info']['area_errors']))
    base = engine.layers.default_name({**s, 'image': (name or 'drawing') + '.png'}, _S['comp']['stipples'])
    text = '\n'.join(engine.export.gcode_lines(pl['P_work'], s, pl['feeds'])) + '\n'
    return base + '.gcode', text, pl['info']


@_reply
def export(out_dir, name='', settings_json=None):
    """One file: the G-code, written by the engine's own writer. Refused (error, nothing
    written) when the line leaves the machine's safe area, as on the PC. `name` is the
    picture's name without extension; the engine adds dots and paper."""
    s = _settings(settings_json) if settings_json else dict(_S['settings'])
    layers = _layers(s) if _S['comp'] is None else None
    if layers:          # colour layers: one G-code file per pen, each its own single line
        placed, info = _place_layers(layers, s)
        if info['area_errors']:
            raise ValueError('No G-code written: ' + ' '.join(info['area_errors']))
        base = engine.layers.default_name({**s, 'image': (name or 'drawing') + '.png'}, info['stipples'])
        files = {}
        for i, (c, pl) in enumerate(zip(layers, placed)):
            path = os.path.join(out_dir, engine.layers.layer_name(base, i, c['pen'][0]) + '.gcode')
            engine.export.write_text_atomic(path, '\n'.join(engine.export.gcode_lines(pl['P_work'], s, pl['feeds'])) + '\n')
            files['gcode' if i == 0 else f'gcode_{i + 1}'] = path
        return {'files': files, 'info': info}
    fname, text, info = _gcode(name, settings_json)
    path = os.path.join(out_dir, fname)
    engine.export.write_text_atomic(path, text)
    return {'files': {'gcode': path}, 'info': info}


@_reply
def export_svg(out_dir, name='', settings_json=None):
    """The drawing on its paper as an SVG in mm, for other plotter software (Inkscape, vpype,
    AxiDraw). It is not machine G-code, so the plotter's safe area does not apply."""
    s = _settings(settings_json) if settings_json else dict(_S['settings'])
    layers = _layers(s) if _S['comp'] is None else None
    if layers:          # one SVG per pen, like the G-code
        placed, info = _place_layers(layers, s)
        base = engine.layers.default_name({**s, 'image': (name or 'drawing') + '.png'}, info['stipples'])
        files = {}
        for i, (c, pl) in enumerate(zip(layers, placed)):
            pw, ph = pl['paper']
            path = os.path.join(out_dir, engine.layers.layer_name(base, i, c['pen'][0]) + '.svg')
            engine.export.write_svg(path, pl['P_paper'], pw, ph, float(s['pen_mm']))
            files['svg' if i == 0 else f'svg_{i + 1}'] = path
        return {'files': files}
    if _S['comp'] is None:
        raise ValueError('Generate the drawing first.')
    pl = engine.export.place(_S['comp'], s)
    base = engine.layers.default_name({**s, 'image': (name or 'drawing') + '.png'}, _S['comp']['stipples'])
    pw, ph = pl['paper']
    path = os.path.join(out_dir, base + '.svg')
    engine.export.write_svg(path, pl['P_paper'], pw, ph, float(s['pen_mm']))
    return {'files': {'svg': path}}


# ------------------------------------------------------------------ placed dots, kept with a drawing
# The engine keeps the last few placed dot sets in memory (engine.export), so a new Generate
# that only changes the style, start/end or smoothing skips placing. The app also writes the
# dots of a finished drawing next to its saved project, so this works after reopening it from
# History or after a restart. This uses the cache's internals: when the engine no longer has
# them, saving and loading simply do nothing.

def _track_dots():
    """Note which dot sets each Generate used (the cache does not reorder on a hit)."""
    orig = getattr(engine.export, 'cached_stipple', None)
    key_of = getattr(engine.export, '_dots_key', None)
    if orig is None or key_of is None or getattr(orig, '_tspapp', False):
        return

    def tracked(dens, dots, gens, *a, **k):
        pts = orig(dens, dots, gens, *a, **k)
        _S.setdefault('dots_keys', []).append(key_of(dens, dots, gens))
        return pts
    setattr(tracked, '_tspapp', True)
    engine.export.cached_stipple = tracked


_track_dots()


def _dots_cache():
    cache = getattr(engine.export, '_dots_cache', None)
    lock = getattr(engine.export, '_dots_lock', None)
    return (cache, lock) if isinstance(cache, dict) and lock is not None else (None, None)


@_reply
def clear_caches():
    """Free the memory the engine keeps for speed (placed dot sets): Android is short of memory."""
    engine.export.clear_dots_cache()
    return {}


@_reply
def save_dots(path):
    """Write the dot sets of the last finished drawing to `path` (.npz). {'saved': False} when
    there are none (or the engine has no dot cache)."""
    cache, lock = _dots_cache()
    keys = _S.get('drawing_dots') or []
    if cache is None or lock is None or not keys:
        return {'saved': False}
    with lock:
        sets = [(k, cache[k]) for k in keys if k in cache]
    if not sets:
        return {'saved': False}
    arrays = {f'pts{i}': p for i, (_, p) in enumerate(sets)}
    meta = json.dumps([[k[0], list(k[1]), k[2], int(k[3]), int(k[4])] for k, _ in sets])
    tmp = path + '.tmp'
    with open(tmp, 'wb') as f:
        np.savez(f, meta=np.array(meta), **arrays)
    os.replace(tmp, path)
    return {'saved': True, 'sets': len(sets)}


@_reply
def load_dots(path):
    """Put dot sets written by save_dots back into the engine's cache. A set whose picture,
    tone or dot count has changed since is simply never used."""
    cache, lock = _dots_cache()
    if cache is None or lock is None or not os.path.isfile(path):
        return {'loaded': 0}
    with np.load(path, allow_pickle=False) as z:
        meta = json.loads(str(z['meta']))
        sets = [((m[0], tuple(m[1]), m[2], int(m[3]), int(m[4])), z[f'pts{i}']) for i, m in enumerate(meta)]
    size = int(getattr(engine.export, 'DOTS_CACHE_SIZE', 4))
    with lock:
        for k, p in sets:
            cache.pop(k, None)
            cache[k] = p
        while len(cache) > size:
            cache.pop(next(iter(cache)))
    _S['drawing_dots'] = [k for k, _ in sets]       # so the next autosave keeps them too
    return {'loaded': len(sets)}


# ------------------------------------------------------------------ the plotter (CNCjs)
# These functions never touch the open picture or drawing (_S), so the app runs them off the
# engine thread: a slow network does not hold up previews. The address and secret come from
# the user each call; nothing here stores them.
BUSY_STATES = ('running', 'paused')


def _url(url):
    """The CNCjs address as typed, made into http(s)://host[:port]. Other schemes are refused."""
    u = (url or '').strip().rstrip('/')
    if not u:
        raise ValueError('Type the CNCjs address first (for example http://polargraph:8000).')
    if '://' not in u:
        u = 'http://' + u
    if not u.lower().startswith(('http://', 'https://')):
        raise ValueError('The CNCjs address must start with http:// or https://.')
    if u.lower().startswith('http://') and _public_host(u):
        raise ValueError('http:// is not encrypted, so it is only used on your own network. '
                         'Use an https:// address for a plotter on the internet.')
    return u


def _public_host(url):
    """True when the address's host is on the public internet. Plain http would send the CNCjs
    secret there unencrypted. Home-network, loopback and VPN addresses (Tailscale's 100.64/10
    too) are fine. A host that does not resolve is left to the request to report."""
    import ipaddress
    import socket
    from urllib.parse import urlsplit
    host = urlsplit(url).hostname
    if not host:
        return False
    try:
        infos = socket.getaddrinfo(host, None)
    except (OSError, UnicodeError):
        return False
    for info in infos:
        try:
            if ipaddress.ip_address(str(info[4][0]).split('%')[0]).is_global:
                return True
        except ValueError:
            continue
    return False


def _plotter(url, secret, timeout=8.0):
    from engine import cncjs
    try:
        st = cncjs.first_port(cncjs.controllers(_url(url), secret, timeout=timeout))
    except cncjs.PlotterError as e:
        raise ValueError(str(e))
    return cncjs, st


def _machine_state(st):
    return str((((st.get('controller') or {}).get('state') or {}).get('status') or {}).get('activeState', ''))


@_reply
def plotter_status(url, secret):
    """Read-only: what CNCjs says about the plotter (one GET /api/controllers)."""
    cncjs, st = _plotter(url, secret)
    if st is None:
        return {'connected': False}
    g = cncjs.grbl_values(st)
    return {'connected': True, 'port': st.get('port'),
            'state': str((st.get('workflow') or {}).get('state', '')),
            'machine': _machine_state(st), 'm28': g.get(28), 'm29': g.get(29),
            'progress': cncjs.progress(st)}


@_reply
def send_to_plotter(url, secret, gcode_path, settings_json=None, timeout=60.0):
    """Load a G-code file made by export() into CNCjs (POST /api/gcode), ready to start there.
    Refuses unless it is sure: a port is open, nothing is running or paused, GRBL reports Idle,
    and GRBL reports $28/$29 equal to the values the drawing was made for. Never starts the plot."""
    import urllib.error
    import urllib.request
    s = _settings(settings_json, validate=False)
    with open(gcode_path, encoding='utf-8') as f:
        text = f.read()
    cncjs, st = _plotter(url, secret)
    if st is None:
        raise ValueError('CNCjs has no plotter connected. Open the port in CNCjs first.')
    state = str((st.get('workflow') or {}).get('state', ''))
    if state in BUSY_STATES:
        raise ValueError(f'The plotter is busy ({state}). Nothing was sent.')
    active = _machine_state(st)
    if active != 'Idle':
        raise ValueError(f'The plotter is not idle ({active or "state unknown"}). Nothing was sent.')
    g = cncjs.grbl_values(st)
    for k in (28, 29):
        mine = float(s[f'm{k}'])
        if k not in g:
            raise ValueError(f'CNCjs does not report GRBL ${k}, so it cannot be checked against '
                             f'My plotter. Nothing was sent.')
        if abs(g[k] - mine) > 0.05:
            raise ValueError(f'GRBL ${k} is {g[k]:g} but My plotter says {mine:g}. Fix one of them; '
                             f'nothing was sent.')
    fname = os.path.basename(gcode_path)
    body = json.dumps({'port': st['port'], 'name': fname, 'gcode': text}).encode('utf-8')
    req = urllib.request.Request(_url(url) + '/api/gcode', data=body, method='POST',
                                 headers={'Content-Type': 'application/json',
                                          'Authorization': 'Bearer ' + cncjs.make_token(secret.strip())})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            r.read()
    except urllib.error.HTTPError as e:
        raise ValueError(f'CNCjs did not take the file ({e.code} {e.reason}).')
    except (urllib.error.URLError, OSError) as e:
        raise ValueError(f'Sending failed: {e}')
    return {'name': fname, 'lines': text.count('\n'), 'port': st['port']}
