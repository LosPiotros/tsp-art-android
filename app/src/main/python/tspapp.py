"""The app's one door into the engine (see notes/boundary-2026-12-08.md).

JSON and file paths in, JSON out. No drawing rules here: everything is the engine's.
Large data (picture, mask, last line) stays in this module between calls.
progress: object with onProgress(float, str) or None. cancel: object with is_set() or None.
Every call returns a JSON string {"status": "ok"|"cancelled"|"error", ...}."""
import json
import os
import time
import traceback

import borders
import core_defaults
import core_export
import core_image
import core_layers
import core_paper
import core_route
import numpy as np
import machine
import project_file

_S = {'path': None, 'photo': None, 'prep': {}, 'mask': None, 'comp': None, 'settings': {}}


def _reply(fn):
    def w(*a, **k):
        try:
            return json.dumps({'status': 'ok', **(fn(*a, **k) or {})})
        except core_defaults.Cancelled:
            return json.dumps({'status': 'cancelled'})
        except ValueError as e:          # engine's plain-language errors
            return json.dumps({'status': 'error', 'message': str(e)})
        except Exception as e:           # unexpected: keep the traceback for logcat
            traceback.print_exc()
            return json.dumps({'status': 'error', 'message': f'{type(e).__name__}: {e}'})
    w.__name__ = fn.__name__
    return w


def _throttled(progress, every=0.1):
    if progress is None:
        return core_defaults._noop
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
    s = {**core_defaults.DEFAULTS, **json.loads(settings_json or '{}')}
    problems = core_export.check_settings(s) if validate else []
    if problems:
        raise ValueError(' '.join(problems))
    return s


def _gray():
    if _S['photo'] is None:
        raise ValueError('Open a picture first.')
    p = {**core_defaults.PREP_DEFAULTS, **_S['prep']}
    im = core_image.orient(_S['photo'], p['rotate'], p['flip'])
    return core_image.prepare(im, p, _S['mask'])


def _f(key, label, group, kind, lo=None, hi=None, step=None, unit='', help='', choices=None, advanced=False):
    return {'key': key, 'label': label, 'group': group, 'kind': kind, 'min': lo, 'max': hi, 'step': step,
            'unit': unit, 'help': help, 'choices': choices, 'advanced': advanced}


def _fields():
    """How the screen shows each setting (labels, ranges, choices). Values and defaults are
    the engine's; this is presentation only. Moves into the engine when E2 is approved."""
    pick = lambda d: [[v, k] for k, v in d.items()]          # engine maps label -> key
    styles = [[st.key, st.label] for st in core_defaults.style_registry.all_styles()]
    papers = [[p, p] for p in core_defaults.PAPERS] + [['Custom', 'Custom']]
    return [
        # drawing
        _f('stipples', 'Dots', 'drawing', 'int', 1000, 150000, 1000, help='More dots: finer drawing, longer plot.'),
        _f('gamma', 'Contrast', 'drawing', 'float', 0.5, 5, 0.1, help='Higher keeps light areas lighter.'),
        _f('line_style', 'Line style', 'drawing', 'choice', choices=styles),
        _f('tone_model', 'Tone curve', 'drawing', 'choice', choices=pick(core_defaults.TONE_LABELS), advanced=True),
        _f('white_cutoff', 'White cutoff', 'drawing', 'float', 0, 0.5, 0.01,
           help='Areas lighter than this get no dots.', advanced=True),
        _f('max_dark', 'Darkness limit', 'drawing', 'float', 0.2, 1, 0.05,
           help='Lower keeps texture in black areas.', advanced=True),
        _f('detail', 'Detail boost', 'drawing', 'bool', help='Brings out local detail (CLAHE).', advanced=True),
        _f('pen_mm', 'Pen width', 'drawing', 'float', 0.05, 2, 0.05, 'mm', advanced=True),
        _f('smooth', 'Round the corners', 'drawing', 'choice', choices=pick(core_defaults.SMOOTH_LABELS), advanced=True),
        _f('start_at', 'Start the line', 'drawing', 'choice', choices=pick(core_defaults.ENDPOINTS), advanced=True),
        _f('end_at', 'End the line', 'drawing', 'choice', choices=pick(core_defaults.ENDPOINTS), advanced=True),
        _f('generations', 'Dot placement rounds', 'drawing', 'int', 5, 200, 5,
           help='More rounds: evener dots, slower.', advanced=True),
        # paper
        _f('paper', 'Paper', 'paper', 'choice', choices=papers),
        _f('orientation', 'Orientation', 'paper', 'choice', choices=[['portrait', 'Portrait'], ['landscape', 'Landscape']]),
        _f('custom_w', 'Custom width', 'paper', 'number', 20, 2000, unit='mm', advanced=True),
        _f('custom_h', 'Custom height', 'paper', 'number', 20, 2000, unit='mm', advanced=True),
        _f('margin', 'Margin', 'paper', 'float', 0, 50, 1, 'mm', advanced=True),
        _f('border', 'Frame', 'paper', 'choice', choices=[[k, k.capitalize()] for k in borders.DEPTH],
           advanced=True),
        _f('border_gap', 'Frame gap', 'paper', 'float', 0, 50, 1, 'mm', advanced=True),
        # my plotter (G-code: X = 0 midway between the motors, Y = 0 at home, Y grows downwards)
        _f('m28', 'Motor spacing ($28)', 'plotter', 'number', 100, 5000, unit='mm',
           help='Distance between the two motor pulleys.'),
        _f('m29', 'Home below the motors ($29)', 'plotter', 'number', 10, 3000, unit='mm',
           help='From the pulley line down to the pen at home.'),
        _f('area_x_margin', 'Keep away from each side', 'plotter', 'number', 0, 1000, unit='mm',
           help='Machine X allowed from this to motor spacing minus this.'),
        _f('area_y_min', 'Highest point (machine Y)', 'plotter', 'number', 0, 3000, unit='mm'),
        _f('area_y_max', 'Lowest point (machine Y)', 'plotter', 'number', 10, 5000, unit='mm'),
        _f('tension_y', 'Steep belts above (machine Y)', 'plotter', 'number', 0, 3000, unit='mm',
           help='Warns when the drawing goes above this.'),
        _f('paper_center_x', 'Paper centre X', 'plotter', 'number', -3000, 3000, unit='mm',
           help='G-code X of the paper centre (0 = midway between the motors).'),
        _f('paper_top_y', 'Paper top edge Y', 'plotter', 'number', -3000, 3000, unit='mm',
           help='G-code Y of the top edge (0 = home, negative is above home).'),
        _f('feed', 'Drawing speed', 'plotter', 'number', 50, 20000, unit='mm/min'),
        _f('feed_dark', 'Speed in dark areas', 'plotter', 'number', 50, 20000, unit='mm/min',
           help='Same as the drawing speed = one speed everywhere.'),
        _f('accel', 'Acceleration', 'plotter', 'number', 1, 5000, unit='mm/s²', help='For the plot time estimate.'),
        _f('jdev', 'Junction deviation', 'plotter', 'number', 0.001, 1, unit='mm', help='For the plot time estimate.'),
        _f('pause_before', 'Pause before drawing (M0)', 'plotter', 'bool',
           help='Moves to the start, then waits so you can lower the pen.'),
        _f('home_at_end', 'Go home at the end', 'plotter', 'bool'),
    ]


@_reply
def translations(lang='pl'):
    """The PC tool's interface texts in another language ({English: translated}). i18n.py
    imports tkinter, which Android has not; it only uses it inside functions, so a stand-in
    module is enough for the import and is removed again straight after."""
    import sys
    import types
    if lang != 'pl':
        return {'texts': {}}
    stub = False
    try:
        import tkinter  # noqa: F401
    except ImportError:
        sys.modules['tkinter'] = types.ModuleType('tkinter')
        stub = True
    try:
        import i18n
        return {'texts': dict(i18n.PL)}
    finally:
        if stub:
            sys.modules.pop('tkinter', None)


@_reply
def fields():
    return {'fields': _fields(), 'defaults': core_defaults.DEFAULTS}


@_reply
def board(settings_json):
    """Machine-coordinate sketch data (mm, 0,0 = left motor, Y down): motors, safe area, home,
    paper rectangle. For the My plotter screen."""
    s = _settings(settings_json, validate=False)
    m = machine.MachineConfig.from_settings(s)
    pw, ph = core_paper.paper_size(s)
    x0, y0 = m.work_to_machine([[s['paper_center_x'] - pw / 2, s['paper_top_y']]])[0]
    lo, hi = m.x_range
    return {'m28': m.m28, 'home': list(m.home), 'area': [lo, m.area_y_min, hi, m.area_y_max],
            'tension_y': m.tension_y, 'paper': [float(x0), float(y0), float(x0 + pw), float(y0 + ph)]}


@_reply
def check(settings_json):
    """The engine's own problems with these settings ([] = fine)."""
    return {'problems': core_export.check_settings(_settings(settings_json, validate=False))}


@_reply
def suggest(settings_json):
    """The engine's dot count for this paper, pen and picture shape."""
    s = _settings(settings_json, validate=False)
    g = _gray()
    return {'stipples': core_paper.suggest_stipples(s, g.width / g.height)}


@_reply
def open_picture(path, cache_dir, display_side=1600):
    """Open once (EXIF turn here only). Writes a display PNG Kotlin shows."""
    im = core_image.load_photo(path)
    _S.update(path=path, photo=im, prep={}, mask=None, comp=None)
    out = os.path.join(cache_dir, 'display.png')
    core_image.shrink(im, display_side).save(out)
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
    _S['prep'] = {**old, **new}
    _S['comp'] = None
    return {'prep': _S['prep']}


@_reply
def edit_view(cache_dir, side=1200):
    """The turned photo with tone and cut-out applied, NOT cropped (the editor draws the crop
    frame on it). Fractions in edits refer to this picture."""
    if _S['photo'] is None:
        raise ValueError('Open a picture first.')
    p = {**core_defaults.PREP_DEFAULTS, **_S['prep']}
    im = core_image.orient(_S['photo'], p['rotate'], p['flip'])
    g = core_image.prepare(core_image.shrink(im, side), {**p, 'crop': None}, _S['mask'])
    out = os.path.join(cache_dir, 'edit_view.png')
    g.save(out)
    return {'png': out, 'w': g.width, 'h': g.height, 'prep': p, 'has_mask': _S['mask'] is not None}


@_reply
def cut_out():
    """Background removal from the subject box and strokes (OpenCV GrabCut)."""
    p = {**core_defaults.PREP_DEFAULTS, **_S['prep']}
    if not p['box']:
        raise ValueError('Draw a box round the subject first.')
    im = core_image.orient(_S['photo'], p['rotate'], p['flip'])
    _S['mask'] = core_image.compute_mask(im, p['box'], p['strokes'])
    return {}


@_reply
def preview(settings_json, cache_dir, level='draft', cancel=None):
    """Rough drawing on its paper as a PNG. level 'draft' (slider moving) or 'quick'."""
    s = _settings(settings_json)
    img, dots = core_export.quick_image(_gray(), s, cancel=cancel,
                                        level=True if level == 'quick' else 'draft')
    out = os.path.join(cache_dir, f'preview_{level}.png')
    img.save(out)
    return {'png': out, 'dots': int(dots)}


@_reply
def generate(settings_json, progress=None, cancel=None, cache_dir=None):
    """The full line. Kept here; export() writes it without recomputing. With cache_dir, also
    a picture of the finished drawing at its real pen width (4 px per mm)."""
    s = _settings(settings_json)
    comp = core_export.compute(_gray(), s, progress=_throttled(progress), cancel=cancel)
    _S.update(comp=comp, settings=s, comp_prep=dict(_S['prep']))
    pl = core_export.place(comp, s)
    out = {'info': pl['info']}
    if cache_dir:
        pw, ph = pl['paper']
        png = os.path.join(cache_dir, 'drawing.png')
        core_export.render_true(pl['P_paper'], pw, ph, float(s['pen_mm']), px_per_mm=4).save(png)
        out['png'] = png
    return out


@_reply
def simulate(cache_dir, max_points=120000):
    """The line exactly as it will be exported, for the plot simulator: a float32 file of
    (x mm, y mm, seconds) per point, paper millimetres, time as the plotter's planner would take."""
    if _S['comp'] is None:
        raise ValueError('Generate the drawing first.')
    s = _S['settings']
    pl = core_export.place(_S['comp'], s)
    P = np.asarray(pl['P_paper'], np.float64)
    feed = float(s['feed']) if pl.get('feeds') is None else pl['feeds']
    t = core_route.plot_times(P, feed, float(s['accel']), float(s['jdev']))
    if len(P) > max_points:            # only thins what is drawn on screen; times stay exact
        keep = np.unique(np.r_[np.linspace(0, len(P) - 1, max_points).astype(int), len(P) - 1])
        P, t = P[keep], t[keep]
    out = os.path.join(cache_dir, 'sim.bin')
    np.c_[P, t].astype('<f4').tofile(out)
    pw, ph = pl['paper']
    return {'bin': out, 'n': int(len(P)), 'paper': [pw, ph], 'seconds': float(t[-1]) if len(t) else 0.0,
            'pen_mm': float(s['pen_mm'])}


@_reply
def save_project(path, settings_json):
    """The whole drawing as one .tspart file (same format as the PC tool): settings, photo edits,
    the original picture, the cut-out and, once generated, the line."""
    if not _S.get('path'):
        raise ValueError('Open a picture first.')
    s = _settings(settings_json, validate=False)
    project_file.save_project(path, s, {**core_defaults.PREP_DEFAULTS, **_S['prep']}, _S['path'],
                              mask=_S['mask'], comp=_S['comp'], comp_prep=_S.get('comp_prep'))
    return {'path': path}


def _same_prep(a, b):
    def norm(p):
        return json.loads(json.dumps(project_file._jsonable({**core_defaults.PREP_DEFAULTS, **p})))
    return norm(a) == norm(b)


@_reply
def open_project(path, cache_dir, display_side=1600):
    """Open a .tspart file. Returns its settings and, when it holds a line, the drawing info."""
    d = project_file.load_project(path)
    # keep the picture's own name, so later saves and G-code names still carry it
    folder = os.path.join(cache_dir, 'project')
    os.makedirs(folder, exist_ok=True)
    for old in os.listdir(folder):
        os.remove(os.path.join(folder, old))
    pic = os.path.join(folder, os.path.basename(d['picture_name']) or 'picture.png')
    with open(pic, 'wb') as f:
        f.write(d['picture'])
    im = core_image.load_photo(pic)
    prep = {k: v for k, v in d['prep'].items() if k in core_defaults.PREP_DEFAULTS}
    _S.update(path=pic, photo=im, prep=prep, mask=d['mask'], comp=None, comp_prep=None)
    out = os.path.join(cache_dir, 'display.png')
    core_image.shrink(im, display_side).save(out)
    known = {k: v for k, v in d['fields'].items() if k in core_defaults.DEFAULTS}
    res = {'settings': known, 'display_png': out, 'w': im.width, 'h': im.height,
           'name': os.path.splitext(d['picture_name'])[0]}
    if d['comp'] is not None and d['comp_prep'] is not None and _same_prep(d['comp_prep'], prep):
        s = {**core_defaults.DEFAULTS, **known}
        _S.update(comp=d['comp'], comp_prep=prep, settings=s)
        pl = core_export.place(d['comp'], s)
        pw, ph = pl['paper']
        png = os.path.join(cache_dir, 'drawing.png')
        core_export.render_true(pl['P_paper'], pw, ph, float(s['pen_mm']), px_per_mm=4).save(png)
        res.update(info=pl['info'], png=png)
    return res


def _gcode(name, settings_json):
    """(file name, G-code text, info) of the generated line. Refused when the line leaves the
    machine's safe area, as on the PC."""
    if _S['comp'] is None:
        raise ValueError('Generate the drawing first.')
    s = _settings(settings_json) if settings_json else dict(_S['settings'])
    pl = core_export.place(_S['comp'], s)
    if pl['info']['area_errors']:
        raise ValueError('No G-code written: ' + ' '.join(pl['info']['area_errors']))
    base = core_layers.default_name({**s, 'image': (name or 'drawing') + '.png'}, _S['comp']['stipples'])
    text = '\n'.join(core_export.gcode_lines(pl['P_work'], s, pl['feeds'])) + '\n'
    return base + '.gcode', text, pl['info']


@_reply
def export(out_dir, name='', settings_json=None):
    """One file: the G-code, written by the engine's own writer. Refused (error, nothing
    written) when the line leaves the machine's safe area, as on the PC. `name` is the
    picture's name without extension; the engine adds dots and paper."""
    fname, text, info = _gcode(name, settings_json)
    path = os.path.join(out_dir, fname)
    core_export.write_text_atomic(path, text)
    return {'files': {'gcode': path}, 'info': info}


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
    return u


def _plotter(url, secret, timeout=8.0):
    import cncjs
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
