"""Changes only the keys scythe V2 needs in a server's plugins/HEL-Weapons/config.yml; every other line stays. Usage: migrate_config.py <config.yml>"""
import re
import sys
from pathlib import Path


def block(lines, path):
    """(first line after the key, end, its indent) of a nested key."""
    a, b, ind = 0, len(lines), -1
    for key in path:
        for i in range(a, b):
            m = re.match(r'( *)([\w-]+):', lines[i])
            if m and m[2] == key and len(m[1]) > ind and not any(
                    re.match(r'( *)[\w-]+:', x) and ind < len(re.match(r'( *)', x)[1]) < len(m[1]) for x in lines[a:i]):
                ind, a = len(m[1]), i + 1
                b = next((j for j in range(a, b) if lines[j].strip() and not lines[j].lstrip().startswith('#')
                          and len(lines[j]) - len(lines[j].lstrip()) <= ind), b)
                break
        else:
            return None
    return a, b, ind


def put(lines, path, value):
    at = block(lines, path)
    if at is None:
        raise SystemExit('no such key: ' + '.'.join(path))
    i = at[0] - 1
    lines[i] = re.sub(r'(:\s*)[^#\s]+', lambda m: m[1] + str(value), lines[i], count=1)


def drop(lines, path):
    at = block(lines, path)
    if at:
        b = at[1]
        while b > at[0] and not lines[b - 1].strip():
            b -= 1
        while b > at[0] and lines[b - 1].lstrip().startswith('#') and len(lines[b - 1]) - len(lines[b - 1].lstrip()) <= at[2]:
            b -= 1
        del lines[at[0] - 1:b]


def main(f):
    raw = f.read_bytes().decode('utf-8')
    nl = '\r\n' if '\r\n' in raw else '\n'
    lines = raw.split(nl)
    put(lines, ('swing-length-ms', 'bedrock'), 700)
    for who in ('java-attacker', 'bedrock-attacker'):
        for k, v in (('sound-ms', 200), ('java-viewer-slash-ms', 150), ('bedrock-viewer-slash-ms', 150)):
            put(lines, ('timing', who, k), v)
    put(lines, ('eclipse-transform', 'release-ticks'), 46)
    drop(lines, ('cleaving-crescent', 'shards'))
    drop(lines, ('cleaving-crescent', 'effects'))
    if block(lines, ('cleaving-crescent', 'burst')) is None:
        i = block(lines, ('cleaving-crescent', 'void-coil'))[0] - 1
        lines[i:i] = ['  burst:                      # where it stops: clenches, then bursts flat (Kyle 2026-12-24, was 5 shards)',
                      '    radius: 3.0               # every enemy within this many blocks, once each',
                      '    damage: 3', '    clench-ticks: 3           # after the stop (Eclipse Form: after Void Coil)']
    f.write_bytes(nl.join(lines).encode('utf-8'))


if __name__ == '__main__':
    main(Path(sys.argv[1]))
