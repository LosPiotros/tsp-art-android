"""The app's one door into the engine (see docs/boundary-2026-12-08.md).

JSON and file paths in, JSON out. No drawing rules here: everything is the engine's.
Large data (picture, mask, last line) stays in this module between calls.
progress: object with onProgress(float, str) or None. cancel: object with is_set() or None.
Every call returns a JSON string {"status": "ok"|"cancelled"|"error", ...}."""
import json
import os
import time
import traceback

import core_defaults
import core_export
import core_image
import core_layers
import core_paper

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


def _settings(settings_json):
    s = {**core_defaults.DEFAULTS, **json.loads(settings_json or '{}')}
    problems = core_export.check_settings(s)
    if problems:
        raise ValueError(' '.join(problems))
    return s


def _gray():
    if _S['photo'] is None:
        raise ValueError('Open a picture first.')
    p = {**core_defaults.PREP_DEFAULTS, **_S['prep']}
    im = core_image.orient(_S['photo'], p['rotate'], p['flip'])
    return core_image.prepare(im, p, _S['mask'])


@_reply
def defaults():
    """Engine defaults plus the choices the screen offers (until the engine has E2 fields)."""
    styles = core_defaults.style_registry.all_styles()
    return {'settings': core_defaults.DEFAULTS, 'prep': core_defaults.PREP_DEFAULTS,
            'choices': {'paper': list(core_defaults.PAPERS),
                        'orientation': ['portrait', 'landscape'],
                        'line_style': [[st.key, st.label] for st in styles]}}


@_reply
def suggest(settings_json):
    """The engine's dot count for this paper, pen and picture shape."""
    s = {**core_defaults.DEFAULTS, **json.loads(settings_json or '{}')}
    g = _gray()
    return {'stipples': core_paper.suggest_stipples(s, g.width / g.height)}


@_reply
def open_picture(path, cache_dir, display_side=1600):
    """Open once (EXIF turn here only). Writes a display PNG Kotlin shows."""
    im = core_image.load_photo(path)
    _S.update(path=path, photo=im, prep={}, mask=None, comp=None)
    out = os.path.join(cache_dir, 'display.png')
    core_image.shrink(im, display_side).save(out)
    faces = core_image.find_faces(im) if not core_image.face_detector_status() else []
    return {'w': im.width, 'h': im.height, 'display_png': out, 'faces': faces}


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
    _S.update(comp=comp, settings=s)
    pl = core_export.place(comp, s)
    out = {'info': pl['info']}
    if cache_dir:
        pw, ph = pl['paper']
        png = os.path.join(cache_dir, 'drawing.png')
        core_export.render_true(pl['P_paper'], pw, ph, float(s['pen_mm']), px_per_mm=4).save(png)
        out['png'] = png
    return out


@_reply
def export(out_dir, name='', settings_json=None):
    """One file: the G-code, written by the engine's own writer. Refused (error, nothing
    written) when the line leaves the machine's safe area, as on the PC. `name` is the
    picture's name without extension; the engine adds dots and paper."""
    if _S['comp'] is None:
        raise ValueError('Generate the drawing first.')
    s = _settings(settings_json) if settings_json else dict(_S['settings'])
    pl = core_export.place(_S['comp'], s)
    if pl['info']['area_errors']:
        raise ValueError('No G-code written: ' + ' '.join(pl['info']['area_errors']))
    base = core_layers.default_name({**s, 'image': (name or 'drawing') + '.png'}, _S['comp']['stipples'])
    path = os.path.join(out_dir, base + '.gcode')
    core_export.write_text_atomic(path, '\n'.join(core_export.gcode_lines(pl['P_work'], s, pl['feeds'])) + '\n')
    return {'files': {'gcode': path}, 'gcode_refused': False, 'info': pl['info']}
