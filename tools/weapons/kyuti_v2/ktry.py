"""Builds only the Wind Staff V2 on top of a finished pack, for a quick look: ktry.py <built.mcpack> <out folder>"""
import pickle
import sys
from pathlib import Path

import klook

if __name__ == '__main__':
    import kstaff
    files = klook.load(sys.argv[1])
    out = Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)
    kstaff.build(files, out)
    try:
        import kfx
        kfx.build(files, out)
    except ImportError:
        pass
    (out / 'try.pickle').write_bytes(pickle.dumps(files))
