"""Everything of ducky's leek V2 for the packs. Run by port_spike_packs.py as its own process (its helper modules have the same names
as the scythe's): leek_build.py <out.pickle>  ->  {'bedrock': files, 'full': the effects as rich as in the film (Java is baked from
those), 'life': {effect: ticks}, 'faces': {effect: most faces at once}, 'clips': [(number, name, ticks, loop, up)],
'path': the giant leek's way as text}
An effect whose sources have not changed since the last <out.pickle> is taken from there ('kept')."""
import hashlib
import importlib
import pickle
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

HERE = Path(__file__).resolve().parent
MODULES = [m for m in ('fx_switch', 'fx_note', 'fx_sonic', 'fx_chop', 'fx_return', 'fx_encore', 'fx_guard') if (HERE / f'{m}.py').exists()]


def first():
    """Our own modules before the scythe's of the same name."""
    h = str(HERE)
    sys.path[:] = [h] + [p for p in sys.path if p != h]


def takes(module):
    first()
    return importlib.import_module(module).TAKES


def one(job):
    module, name, light, _ = job
    e = takes(module)[name](light).entity()
    out = {}
    e.write(out)
    return out, e.t1 - e.t0, max(e.drawn(t) for t in e.ts)


def the_held(_):
    first()
    import fx_aura
    import held
    out = {}
    held.build(out)
    b, faces = fx_aura.bedrock()
    return {**out, **b}, fx_aura.full(), faces, [(held.IDS[n], n, c.n, 'loop' if c.loop else 'once', 'up' if n in held.UP else '-') for n, c in held.OUT.items()]


def the_path(_):
    """The giant leek's way through his hands, for the plugin (engine/ChopPath)."""
    first()
    import fx_chop
    fx_chop.check()
    return fx_chop.table()


def sources(module):
    files = [HERE / 'record.py', HERE / 'clips.py', HERE / 'stance.py', HERE / f'{module}.py', *sorted(p for d in ('film', 'source') for p in (HERE / d).rglob('*') if p.is_file() and '__pycache__' not in p.parts)]
    return hashlib.sha1(b''.join(p.read_bytes() for p in files)).hexdigest()


if __name__ == '__main__':
    try:
        old = pickle.load(open(sys.argv[1], 'rb')).get('kept', {})
    except (OSError, EOFError, pickle.UnpicklingError):
        old = {}
    r, jobs = {'bedrock': {}, 'full': {}, 'life': {}, 'faces': {}, 'kept': {}}, []
    for m in MODULES:
        key = sources(m)
        jobs += [(m, n, light, key) for n in takes(m) for light in (True, False)]
    with ProcessPoolExecutor(5) as pool:
        h, way = pool.submit(the_held, 0), pool.submit(the_path, 0)
        todo = {j: old[j] if j in old else pool.submit(one, j) for j in jobs}
        for j, v in todo.items():
            out, life, faces = r['kept'][j] = v if isinstance(v, tuple) else v.result()
            r['bedrock' if j[2] else 'full'].update(out)
            if j[2]:
                r['life'][j[1]], r['faces'][j[1]] = life, faces
        b, f, faces, r['clips'] = h.result()
        r['path'] = way.result()
        r['bedrock'].update(b)
        r['full'].update(f)
        r['life'].update(leek_aura=None)
        r['faces'].update(leek_aura=faces)
    pickle.dump(r, open(sys.argv[1], 'wb'))
    print(r['life'], r['faces'], sum(map(len, r['bedrock'].values())) // 1000, 'KB')
