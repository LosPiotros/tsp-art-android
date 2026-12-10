r"""PC test of the app facade on Python 3.10 (run: .venv310\Scripts\python -m pytest dev/tests).
Engine path: env TSP_ENGINE or ../polargraph/TSP art tool."""
import json, os, sys
import numpy as np
from PIL import Image
HERE = os.path.dirname(__file__)
sys.path[:0] = [os.environ.get('TSP_ENGINE', os.path.join(HERE, '..', '..', '..', 'polargraph', 'TSP art tool')),
                os.path.join(HERE, '..', '..', 'app', 'src', 'main', 'python')]
import tspapp  # noqa: E402

# gui/i18n.py (the PC tool's Polish texts) is kept out of the engine's git, so a fresh checkout
# (CI) has none: the app then uses its own assets/i18n tables alone.
try:
    from gui.i18n import PL as _ENGINE_PL  # noqa: E402,F401
    HAS_ENGINE_PL = True
except ImportError:
    HAS_ENGINE_PL = False


def ok(r):
    d = json.loads(r)
    assert d['status'] == 'ok', d
    return d


def test_open_preview_generate_export(tmp_path):
    yy, xx = np.mgrid[0:400, 0:300]
    pic = (255 - 200 * np.exp(-((xx - 150) ** 2 + (yy - 200) ** 2) / 8000)).astype(np.uint8)
    p = tmp_path / 'p.png'; Image.fromarray(pic).save(p)
    d = ok(tspapp.open_picture(str(p), str(tmp_path)))
    assert (d['w'], d['h']) == (300, 400) and os.path.isfile(d['display_png'])
    ok(tspapp.set_edits(json.dumps({'crop': [0.1, 0.1, 0.9, 0.9]})))
    assert os.path.isfile(ok(tspapp.preview('{"stipples": 2000}', str(tmp_path)))['png'])
    seen = []
    class P:
        def onProgress(self, f, t): seen.append(f)
    ok(tspapp.generate('{"stipples": 2000, "generations": 5}', P()))
    assert seen
    d = ok(tspapp.export(str(tmp_path), 'test'))
    assert list(d['files']) == ['gcode'] and os.path.isfile(d['files']['gcode'])
    assert os.path.basename(d['files']['gcode']) == 'test_tsp2k_A4.gcode'
    g = open(d['files']['gcode']).read().splitlines()
    assert g[0] == 'G21' and g[-1] == 'M2'
    assert not any(l.startswith(('G2 ', 'G3 ', 'M3', 'M5', 'Z')) for l in g)
    svg = ok(tspapp.export_svg(str(tmp_path), 'test'))['files']['svg']
    assert os.path.basename(svg) == 'test_tsp2k_A4.svg'
    text = open(svg).read()
    assert 'width="210.000mm"' in text and text.count('<polyline') == 1   # one line, on A4


def test_errors_and_cancel(tmp_path):
    assert json.loads(tspapp.generate('{"stipples": 5}'))['status'] == 'error'
    class C:
        def is_set(self): return True
    tspapp.open_picture(str(tmp_path / 'missing.png'), str(tmp_path))   # error, not a crash
    yy = np.full((200, 200), 100, np.uint8); Image.fromarray(yy).save(tmp_path / 'g.png')
    ok(tspapp.open_picture(str(tmp_path / 'g.png'), str(tmp_path)))
    assert json.loads(tspapp.generate('{"stipples": 2000}', None, C()))['status'] == 'cancelled'


def test_suggest(tmp_path):
    Image.fromarray(np.full((400, 300), 120, np.uint8)).save(tmp_path / 's.png')
    ok(tspapp.open_picture(str(tmp_path / 's.png'), str(tmp_path)))
    a4 = ok(tspapp.suggest('{"paper": "A4"}'))['stipples']
    a3 = ok(tspapp.suggest('{"paper": "A3"}'))['stipples']
    assert a3 > a4 > 0


def test_fields_match_engine_defaults():
    d = ok(tspapp.fields())
    keys = [f['key'] for f in d['fields']]
    assert len(keys) == len(set(keys))
    for f in d['fields']:
        assert f['key'] in d['defaults'], f['key']          # every control edits a real engine setting
        v = d['defaults'][f['key']]
        if f['kind'] == 'choice':
            assert v in [c[0] for c in f['choices']], (f['key'], v)
        if f['min'] is not None and f['kind'] != 'bool':
            assert f['min'] <= v <= f['max'], (f['key'], v)
    assert ok(tspapp.check('{}'))['problems'] == []
    assert ok(tspapp.check('{"m28": 50}'))['problems']


def test_board_sketch():
    b = ok(tspapp.board('{}'))
    x0, y0, x1, y1 = b['paper']
    assert b['area'][0] < b['area'][2] and x1 - x0 == 210 and y1 - y0 == 297
    assert abs((x0 + x1) / 2 - b['m28'] / 2) < 1e-6      # paper centred between the motors by default


def test_flatbed_profile():
    keys = [p['key'] for p in ok(tspapp.machine_profiles())['profiles']]
    assert keys[0] == 'polargraph' and 'xy_a4' in keys
    s = ok(tspapp.apply_profile('xy_a4', '{}'))['values']
    assert s['machine'] == 'xy' and s['orientation'] == 'landscape'
    assert ok(tspapp.check(json.dumps(s)))['problems'] == []
    b = ok(tspapp.board(json.dumps(s)))
    x0, y0, x1, y1 = b['paper']
    assert b['machine'] == 'xy' and b['area'] == [0, 0, 300, 220]
    assert 0 <= x0 and x1 <= 300 and 0 <= y0 and y1 <= 220 and x1 - x0 == 297


def test_edit_view_and_cut_out(tmp_path):
    pic = np.full((200, 160, 3), 240, np.uint8); pic[60:140, 50:110] = (40, 60, 160)
    p = tmp_path / 'c.png'; Image.fromarray(pic).save(p)
    ok(tspapp.open_picture(str(p), str(tmp_path)))
    d = ok(tspapp.edit_view(str(tmp_path)))
    assert (d['w'], d['h']) == (160, 200) and not d['has_mask']
    ok(tspapp.set_edits(json.dumps({'rotate': 90, 'brightness': 20})))
    d = ok(tspapp.set_edits(json.dumps({'crop': [0.1, 0.1, 0.9, 0.9], 'box': [0.2, 0.2, 0.8, 0.8],
                                        'strokes': [['keep', 0.02, [[0.5, 0.5], [0.55, 0.5]]]]})))
    assert d['prep']['rotate'] == 90 and d['prep']['crop'] == [0.1, 0.1, 0.9, 0.9]
    ok(tspapp.cut_out())
    ok(tspapp.set_edits(json.dumps({'cutout': True, 'soft': 30})))
    d = ok(tspapp.edit_view(str(tmp_path)))
    assert d['has_mask'] and d['prep']['cutout'] and (d['w'], d['h']) == (200, 160)


def test_colour_layers(tmp_path):
    pic = np.full((200, 150, 3), 250, np.uint8)
    pic[20:100, 20:130] = (200, 30, 40)            # red top
    pic[110:190, 20:130] = (30, 30, 35)            # black bottom
    p = tmp_path / 'flag.png'; Image.fromarray(pic).save(p)
    ok(tspapp.open_picture(str(p), str(tmp_path)))
    s = json.dumps({'stipples': 3000, 'generations': 3, 'pens': 'black, red'})
    d = ok(tspapp.generate(s, None, None, str(tmp_path)))
    assert d['info']['pens'] == 'black, red' and os.path.isfile(d['png'])
    out = tmp_path / 'out'; out.mkdir()
    files = ok(tspapp.export(str(out), 'flag', s))['files']
    assert sorted(files) == ['gcode', 'gcode_2'] and len(list(out.iterdir())) == 2
    assert '1-black' in files['gcode'] and '2-red' in files['gcode_2']
    for f in files.values():                       # each file is one single line
        lines = open(f).read().split()
        assert lines[-1] == 'M2' and not any(w in lines for w in ('M3', 'M5', 'G2', 'G3'))
    svgs = ok(tspapp.export_svg(str(out), 'flag', s))['files']
    assert len(svgs) == 2
    assert 'colour layers' in tspapp.simulate(str(tmp_path))
    one = json.dumps({'stipples': 3000, 'generations': 3})       # pens cleared: generate again first
    assert json.loads(tspapp.export(str(out), 'flag', one))['status'] == 'error'


def test_project_round_trip(tmp_path):
    yy, xx = np.mgrid[0:200, 0:150]
    pic = (255 - 200 * np.exp(-((xx - 75) ** 2 + (yy - 100) ** 2) / 3000)).astype(np.uint8)
    p = tmp_path / 'face.png'; Image.fromarray(pic).save(p)
    ok(tspapp.open_picture(str(p), str(tmp_path)))
    ok(tspapp.set_edits(json.dumps({'brightness': 10, 'crop': [0.1, 0.1, 0.9, 0.9]})))
    s = '{"stipples": 1500, "generations": 3}'
    ok(tspapp.generate(s, None))
    proj = str(tmp_path / 'x.tspart')
    ok(tspapp.save_project(proj, s))
    tspapp.set_edits('{"brightness": -30}')
    d = ok(tspapp.open_project(proj, str(tmp_path)))
    assert d['settings']['stipples'] == 1500 and d['name'] == 'face' and 'info' in d
    assert tspapp._S['prep']['brightness'] == 10
    ok(tspapp.save_project(proj, s))                 # saved again after reopening
    assert ok(tspapp.open_project(proj, str(tmp_path)))['name'] == 'face'
    sim = ok(tspapp.simulate(str(tmp_path)))
    a = np.fromfile(sim['bin'], '<f4').reshape(-1, 3)
    assert len(a) == sim['n'] and np.all(np.diff(a[:, 2]) >= 0) and abs(a[-1, 2] - sim['seconds']) < 1e-2
    assert 0 < a[:, 0].max() <= sim['paper'][0]
    out = tmp_path / 'out'; out.mkdir()
    ok(tspapp.export(str(out), 'face', s))
    assert len(list(out.iterdir())) == 1
    # following the plotter: line counts -> simulator time, only for this drawing's file
    gname = os.path.basename(next(out.iterdir()))
    lines = open(next(out.iterdir())).read().splitlines()
    assert ok(tspapp.sim_time(0, gname, 'face'))['seconds'] == 0
    mid = ok(tspapp.sim_time(len(lines) // 2, gname, 'face'))['seconds']
    end = ok(tspapp.sim_time(len(lines), gname, 'face'))['seconds']
    assert 0 < mid < end and abs(end - sim['seconds']) < 1e-3
    assert not ok(tspapp.sim_time(10, 'other.gcode', 'face'))['match']



def test_live_dots_styles_advice_and_previews(tmp_path):
    yy, xx = np.mgrid[0:200, 0:150]
    pic = (255 - 200 * np.exp(-((xx - 75) ** 2 + (yy - 100) ** 2) / 3000)).astype(np.uint8)
    Image.fromarray(pic).save(tmp_path / 'p.png')
    ok(tspapp.open_picture(str(tmp_path / 'p.png'), str(tmp_path)))
    calls = []
    class P:
        def onProgress(self, f, t): pass
        def onDots(self, path, n): calls.append((path, n, np.fromfile(path, '<f4').reshape(-1, 2)))
    ok(tspapp.generate('{"stipples": 2000, "generations": 30}', P(), None, str(tmp_path)))
    assert calls, 'no dots reported'
    path, n, xy = calls[-1]
    assert n == len(xy) == 2000 and (0 <= xy).all() and (xy <= 1).all()
    st = ok(tspapp.styles())['styles']
    assert len(st) >= 19 and {'key', 'name', 'group', 'description'} <= set(st[0])
    adv = ok(tspapp.advise())
    assert len(adv['styles']) == 3 and adv['kind'] in ('portrait', 'graphic', 'soft', 'texture', 'general')
    assert {a['key'] for a in adv['styles']} <= {s['key'] for s in st}
    png = ok(tspapp.style_preview('circles', '{"stipples": 2000}', str(tmp_path)))['png']
    assert os.path.isfile(png) and Image.open(png).width < 400


def test_translations():
    assert ok(tspapp.translations('en'))['texts'] == {}
    d = ok(tspapp.translations('pl'))
    if not HAS_ENGINE_PL:
        assert d['texts'] == {}          # no table: no translation, no error
        return
    assert len(d['texts']) > 100 and all(isinstance(v, str) for v in d['texts'].values())


def _fake_cncjs(status, secret='s3cret'):
    """A tiny CNCjs stand-in: GET /api/controllers, POST /api/gcode (records what it got)."""
    import http.server, threading, hmac, hashlib, base64
    got = []

    class H(http.server.BaseHTTPRequestHandler):
        def log_message(self, *a): pass

        def _auth(self):
            tok = self.headers.get('Authorization', '')[7:]
            head, body, sig = tok.split('.')
            want = base64.urlsafe_b64encode(hmac.new(secret.encode(), f'{head}.{body}'.encode(),
                                                     hashlib.sha256).digest()).rstrip(b'=').decode()
            if sig != want:
                self.send_response(401); self.end_headers(); return False
            return True

        def do_GET(self):
            if not self._auth(): return
            self.send_response(200); self.end_headers()
            self.wfile.write(json.dumps([status]).encode())

        def do_POST(self):
            if not self._auth(): return
            got.append(json.loads(self.rfile.read(int(self.headers['Content-Length']))))
            self.send_response(200); self.end_headers(); self.wfile.write(b'{}')

    srv = http.server.ThreadingHTTPServer(('127.0.0.1', 0), H)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    return srv, f'http://127.0.0.1:{srv.server_address[1]}', got


def test_send_to_plotter_only_when_safe(tmp_path):
    yy, xx = np.mgrid[0:200, 0:150]
    pic = (255 - 200 * np.exp(-((xx - 75) ** 2 + (yy - 100) ** 2) / 3000)).astype(np.uint8)
    p = tmp_path / 'p.png'; Image.fromarray(pic).save(p)
    ok(tspapp.open_picture(str(p), str(tmp_path)))
    s = '{"stipples": 1500, "generations": 3}'
    ok(tspapp.generate(s, None))
    gcode = ok(tspapp.export(str(tmp_path), 'cat', s))['files']['gcode']
    d = ok(tspapp.fields())['defaults']
    m28, m29 = d['m28'], d['m29']
    grbl = {'$28': str(m28), '$29': str(m29)}
    idle = {'state': {'status': {'activeState': 'Idle'}}, 'settings': {'settings': grbl}}
    status = {'port': '/dev/ttyUSB0', 'workflow': {'state': 'idle'}, 'controller': idle, 'sender': {}}
    srv, url, got = _fake_cncjs(status)
    try:
        st = ok(tspapp.plotter_status(url, 's3cret'))
        assert st['connected'] and st['machine'] == 'Idle' and st['m28'] == m28
        ok(tspapp.plotter_status(url.replace('http://', ''), 's3cret'))      # scheme added
        d = ok(tspapp.send_to_plotter(url, 's3cret', gcode, s))
        assert len(got) == 1 and got[0]['port'] == '/dev/ttyUSB0' and got[0]['name'] == d['name'] == 'cat_tsp2k_A4.gcode'
        assert got[0]['gcode'].startswith('G21') and 'M2' in got[0]['gcode']
        def ctl(active, settings):
            return {'controller': {'state': {'status': {'activeState': active}} if active else {},
                                   'settings': {'settings': settings}}}
        for change, word in [({'workflow': {'state': 'running'}}, 'busy'),
                             (ctl('Run', grbl), 'not idle'),
                             (ctl('', grbl), 'state unknown'),
                             (ctl('Idle', {**grbl, '$28': str(m28 + 10)}), '$28'),
                             (ctl('Idle', {'$28': str(m28)}), '$29')]:
            saved = {k: status[k] for k in change}
            status.update(change)
            r = json.loads(tspapp.send_to_plotter(url, 's3cret', gcode, s))
            assert r['status'] == 'error' and word in r['message'], r
            status.update(saved)
        assert len(got) == 1                         # nothing more was sent
        r = json.loads(tspapp.plotter_status(url, 'wrong'))
        assert r['status'] == 'error' and 'secret' in r['message']
        r = json.loads(tspapp.plotter_status('file:///etc/passwd', 's3cret'))
        assert r['status'] == 'error' and 'http' in r['message']
    finally:
        srv.shutdown()


# ------------------------------------------------------------------ Polish texts
KOTLIN = os.path.join(HERE, '..', '..', 'app', 'src', 'main', 'kotlin')
_LIT = r'"((?:[^"\\]|\\.)*)"'


def _unescape(s):
    """A Kotlin string literal's text: \\n, \\", \\$ and \\\\ as the characters they stand for."""
    return s.replace('\\n', '\n').replace('\\"', '"').replace('\\$', '$').replace('\\\\', '\\')


def _shown_texts():
    """Every English text the app puts on screen: tr("..."), the labels that go through tr()
    later (Stat, Section, SectionTitle, Legend, the edit tools), and the settings' labels."""
    import re
    pats = [r'\btr\(' + _LIT, r'\b(?:Stat|Section|SectionTitle)\(' + _LIT, r'\bLegend\([^,()]+, ' + _LIT,
            r'^\s+(?:Crop|Subject|Keep|Remove)\(' + _LIT,
            # Features... switches: Name("id", "title", "help"
            r'^\s+[A-Z]\w*\("[a-z_]+", ' + _LIT, r'^\s+[A-Z]\w*\("[a-z_]+", "(?:[^"\\]|\\.)*",\s*' + _LIT,
            # help per setting ("key" to "text"), menu items Item("label", "help"
            r'^\s+"[a-z_]+" to ' + _LIT, r'\bItem\(' + _LIT, r'\bItem\("(?:[^"\\]|\\.)*", ' + _LIT,
            # pen colour chips
            r'^\s+"([a-z]+)" to 0xFF']
    found = {}
    for root, _, files in os.walk(KOTLIN):
        for f in files:
            if f.endswith('.kt') and f != 'I18n.kt':
                src = open(os.path.join(root, f), encoding='utf-8').read()
                for p in pats:
                    for m in re.finditer(p, src, re.M):
                        found.setdefault(_unescape(m.group(1)), f)
    # everyday words shown instead of a few engine terms (I18n.PLAIN)
    src = open(os.path.join(KOTLIN, 'com', 'lospiotros', 'tspart', 'I18n.kt'), encoding='utf-8').read()
    for m in re.finditer(r'^\s+"[^"]{3,}" to ' + _LIT, src, re.M):    # not the language names ("en" to ...)
        found.setdefault(_unescape(m.group(1)), 'I18n.PLAIN')
    for fl in ok(tspapp.fields())['fields']:
        for t in [fl['label'], fl['help']] + [c[1] for c in fl['choices'] or []]:
            found.setdefault(t, 'tspapp.fields')
    for st in ok(tspapp.styles())['styles']:          # the style cards
        for t in (st['name'], st['description'], st['group_title']):
            found.setdefault(t, 'tspapp.styles')
    from engine import advice                          # the reasons on the recommended card
    for rules in advice.RULES.values():
        for _, reason in rules:
            found.setdefault(reason, 'engine.advice.RULES')
    import re
    keep = lambda t: any(c.isalpha() for c in t) and not re.fullmatch(r'[A-Z]\d+', t)   # A4 stays A4
    return {t: f for t, f in found.items() if keep(t)}


I18N = os.path.join(HERE, '..', '..', 'app', 'src', 'main', 'assets', 'i18n')
LANGS = ['zh', 'hi', 'es', 'fr', 'ar', 'pt', 'pl']        # I18n.LANGUAGES without English


def _table(lang):
    return json.load(open(os.path.join(I18N, lang + '.json'), encoding='utf-8'))


def test_every_shown_text_is_translated():
    """Every text on screen has a translation in every language (Polish may also use the PC
    tool's own table). Placeholders such as %s and %,d must survive translation."""
    import re
    shown = _shown_texts()
    engine_pl = ok(tspapp.translations('pl'))['texts']
    problems = []
    for lang in LANGS:
        table = _table(lang)
        for t, f in shown.items():
            got = table.get(t) or (engine_pl.get(t) if lang == 'pl' else None)
            if not got:
                problems.append(f'{lang} {f}: {t!r}')
            elif sorted(re.findall(r'%[,.0-9]*[sdf]', t)) != sorted(re.findall(r'%[,.0-9]*[sdf]', got)):
                problems.append(f'{lang} placeholders differ: {t!r} -> {got!r}')
    assert not problems, f'{len(problems)} problems:\n' + '\n'.join(problems[:60])


def test_long_jumps_are_read_only(tmp_path):
    """Long-jump lines for the red preview mark: fractions of the paper; the G-code is unchanged."""
    pic = np.full((300, 300), 255, np.uint8)
    pic[40:110, 40:110] = 20                      # two dark blocks far apart: the line must jump
    pic[190:260, 190:260] = 20
    p = tmp_path / 'j.png'; Image.fromarray(pic).save(p)
    ok(tspapp.open_picture(str(p), str(tmp_path)))
    ok(tspapp.generate('{"stipples": 1500, "generations": 5}'))
    before = open(ok(tspapp.export(str(tmp_path), 'a'))['files']['gcode']).read()
    lines = ok(tspapp.long_jumps())['lines']
    assert all(len(l) == 4 and all(-0.01 <= v <= 1.01 for v in l) for l in lines)
    after = open(ok(tspapp.export(str(tmp_path), 'b'))['files']['gcode']).read()
    assert before == after
    st = ok(tspapp.prep_state())
    assert st['has_mask'] is False and st['cutout'] is False


def test_shipped_engine_is_phone_safe():
    """What the build copies into the app (engine/, styles/, gui/__init__.py and gui/i18n.py, see
    syncEngine in app/build.gradle.kts) imports no desktop window code: Android has no tkinter,
    and the rest of gui/ is not copied."""
    import ast
    eng = os.environ.get('TSP_ENGINE', os.path.join(HERE, '..', '..', '..', 'polargraph', 'TSP art tool'))
    files = [os.path.join(eng, 'gui', '__init__.py'), os.path.join(eng, 'gui', 'i18n.py')]
    for top in ('engine', 'styles'):
        for root, _, names in os.walk(os.path.join(eng, top)):
            files += [os.path.join(root, n) for n in names if n.endswith('.py')]
    shipped_gui = {'gui', 'gui.i18n'}
    problems = []
    for path in files:
        if not os.path.isfile(path):          # gui/i18n.py is not in the engine's git
            continue
        tree = ast.parse(open(path, encoding='utf-8').read())
        for node in ast.walk(tree):
            mods = [a.name for a in node.names] if isinstance(node, ast.Import) else \
                [node.module or ''] if isinstance(node, ast.ImportFrom) else []
            for m in mods:
                if m.split('.')[0] in ('tkinter', 'tsp_gui', 'tsp_core') or \
                        (m.split('.')[0] == 'gui' and m not in shipped_gui):
                    problems.append(f'{os.path.relpath(path, eng)}: imports {m}')
    assert not problems, '\n'.join(problems)
