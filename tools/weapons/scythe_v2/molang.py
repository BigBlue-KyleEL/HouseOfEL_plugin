"""A small Molang reader: enough to run every formula in our pack, so a typing mistake fails the build instead of failing
silently on her tablet."""
import math
import re

TOK = re.compile(r"\s*(?:(\d+\.?\d*|\.\d+)f?|([A-Za-z_][A-Za-z_0-9]*(?:\.[A-Za-z_0-9]+)*)|('[^']*')|(->|\?\?|&&|\|\||==|!=|<=|>=|[-+*/()?:,;{}<>=!\[\]]))")
D = math.pi / 180
MATH = {'sin': lambda a: math.sin(a * D), 'cos': lambda a: math.cos(a * D), 'floor': math.floor, 'ceil': math.ceil, 'abs': abs,
        'min': min, 'max': max, 'clamp': lambda x, a, b: max(a, min(b, x)), 'mod': math.fmod, 'pow': lambda a, b: a ** b,
        'sqrt': lambda a: math.sqrt(max(a, 0)), 'exp': math.exp, 'lerp': lambda a, b, t: a + (b - a) * t, 'round': round, 'trunc': int,
        'atan2': lambda a, b: math.atan2(a, b) / D, 'acos': lambda a: math.acos(a) / D, 'asin': lambda a: math.asin(a) / D, 'pi': math.pi}
FULL = {'query': 'q', 'variable': 'v', 'context': 'c', 'temp': 't'}


class Bad(Exception):
    pass


def tokens(s):
    i, out = 0, []
    s = s.rstrip()
    while i < len(s):
        m = TOK.match(s, i)
        if not m or m.end() == i:
            raise Bad(f'cannot read "{s[i:i + 20]}" in: {s[:120]}')
        n, w, q, o = m.groups()
        out.append(('n', float(n)) if n else ('w', w) if w else ('s', q[1:-1]) if q else ('o', o))
        i = m.end()
    return out + [('e', None)]


class Parser:
    LEVELS = [('??',), ('||',), ('&&',), ('==', '!='), ('<', '>', '<=', '>='), ('+', '-'), ('*', '/')]

    def __init__(self, s):
        self.t, self.i, self.src = tokens(s), 0, s

    def peek(self, *o):
        return self.t[self.i][0] == 'o' and self.t[self.i][1] in o

    def take(self, *o):
        if not self.peek(*o):
            raise Bad(f'expected {o} at {self.t[self.i]} in: {self.src[:160]}')
        self.i += 1
        return self.t[self.i - 1][1]

    def program(self, stop=None):
        body, many = [], False
        while self.t[self.i][0] != 'e' and not (stop and self.peek(stop)):
            if self.peek(';'):
                self.i += 1
                many = True
                continue
            body.append(self.statement())
        def run(env):
            r = 0.
            for b in body:
                r = b(env)
            return 0. if many and stop is None and len(body) > 1 else r
        return run

    def statement(self):
        k, w = self.t[self.i]
        if k == 'w' and self.t[self.i + 1] == ('o', '='):
            self.i += 2
            e, (a, n) = self.ternary(), self.name(w)
            if a not in ('v', 't'):
                raise Bad(f'cannot set {w}')
            def put(env):
                env[a][n] = e(env)
                return 0.
            return put
        return self.ternary()

    def block(self):
        if self.peek('{'):
            self.i += 1
            b = self.program('}')
            self.take('}')
            return b
        return self.ternary()

    def ternary(self):
        c = self.binary(0)
        if self.peek('?'):
            self.i += 1
            a = self.block()
            b = None
            if self.peek(':'):
                self.i += 1
                b = self.block()
            return lambda env: a(env) if c(env) else b(env) if b else 0.
        return c

    def binary(self, l):
        if l == len(self.LEVELS):
            return self.unary()
        a = self.binary(l + 1)
        while self.peek(*self.LEVELS[l]):
            o, b = self.take(*self.LEVELS[l]), self.binary(l + 1)
            a = self.op(o, a, b)
        return a

    @staticmethod
    def op(o, a, b):
        if o == '??':
            def f(env):
                try:
                    return a(env)
                except KeyError:
                    return b(env)
            return f
        return {'||': lambda e: 1. if a(e) or b(e) else 0., '&&': lambda e: 1. if a(e) and b(e) else 0., '==': lambda e: float(a(e) == b(e)),
                '!=': lambda e: float(a(e) != b(e)), '<': lambda e: float(a(e) < b(e)), '>': lambda e: float(a(e) > b(e)),
                '<=': lambda e: float(a(e) <= b(e)), '>=': lambda e: float(a(e) >= b(e)), '+': lambda e: a(e) + b(e), '-': lambda e: a(e) - b(e),
                '*': lambda e: a(e) * b(e), '/': lambda e: (lambda d: a(e) / d if d else 0.)(b(e))}[o]

    def unary(self):
        if self.peek('-'):
            self.i += 1
            a = self.unary()
            return lambda env: -a(env)
        if self.peek('!'):
            self.i += 1
            a = self.unary()
            return lambda env: float(not a(env))
        return self.atom()

    def name(self, w):
        a, _, n = w.partition('.')
        return FULL.get(a.lower(), a.lower() if a.lower() in 'qvct' or a.lower() == 'math' else a), n

    def atom(self):
        k, w = self.t[self.i]
        self.i += 1
        if k in 'ns':
            return lambda env: w
        if k == 'o' and w == '(':
            e = self.ternary()
            self.take(')')
            return e
        if k != 'w':
            raise Bad(f'unexpected {w} in: {self.src[:160]}')
        a, n = self.name(w)
        if a == 'this':
            return lambda env: env['this']
        args = None
        if self.peek('('):
            self.i += 1
            args = []
            while not self.peek(')'):
                args.append(self.ternary())
                if self.peek(','):
                    self.i += 1
            self.take(')')
        if self.peek('['):
            self.i += 1
            ix = self.ternary()
            self.take(']')
            def arr(env):
                x = env['arrays'][w]
                return x[max(0, int(ix(env))) % len(x)]
            return arr
        if self.peek('->'):
            self.i += 1
            inner = self.atom()
            return lambda env: inner(env[a][n])
        if a == 'math':
            if n not in MATH:
                raise Bad(f'no math.{n}')
            f = MATH[n]
            return (lambda env: float(f(*[x(env) for x in args]))) if args is not None else (lambda env: f)
        if a in ('q', 'v', 'c', 't'):
            if a in 'vt':
                return lambda env: env[a][n]
            def get(env):
                x = env[a].get(n)
                if x is None:
                    raise Bad(f'{w} has no value in this test')
                return x(*[y(env) for y in args]) if callable(x) else x
            return get
        if a in ('Texture', 'Geometry', 'Material'):
            return lambda env: w
        raise Bad(f'unknown word {w} in: {self.src[:160]}')


_cache = {}


def run(expr, env):
    if isinstance(expr, bool):
        return float(expr)
    if isinstance(expr, (int, float)):
        return float(expr)
    f = _cache.get(expr)
    if f is None:
        p = Parser(expr)
        f = _cache[expr] = p.program()
    return f(env)
