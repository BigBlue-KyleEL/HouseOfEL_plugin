"""Plays an effect frame by frame, so formulas that remember things (v.n, v.pt) are tested as the game runs them."""
import view as V


def play(pk, name, variant, until, fps=20, start=0., env=None):
    """variant(t in ticks) -> number. @return the faces shown at `until` (ticks after it appeared)."""
    d = pk.ent['hel_weapons:' + name]
    v, out, i, n = {}, None, 0, max(1, int(round(until * fps / 20)))
    while i <= n:
        t = until * i / n
        e = {'v': v, 'q': {'variant': float(variant(t)), 'delta_time': 1 / fps, **(env or {})}}
        if i:
            e['ready'] = 1
        out = V.draw_list(pk, d, e, t / 20 + 1e-4)
        i += 1
    return out
