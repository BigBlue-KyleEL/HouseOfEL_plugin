"""DEV ONLY: builds HEL-TestPlayers.jar against the dev server's own files. Usage: build.py <server folder> <out.jar>"""
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

server, out = Path(sys.argv[1]), Path(sys.argv[2])
src = Path(__file__).resolve().parent / 'src'
jars = [*server.glob('versions/*/paper-*.jar'), *server.glob('libraries/**/*.jar')]
with tempfile.TemporaryDirectory() as t:
    args = Path(t) / 'args'
    args.write_text('-cp "' + ';'.join(str(j).replace('\\', '/') for j in jars) + '"\n', encoding='utf-8')
    subprocess.run([r'C:\Program Files\Eclipse Adoptium\jdk-25.0.4.7-hotspot\bin\javac.exe', '-nowarn', '-proc:none', '-d', t + '/c', '@' + str(args),
                    *map(str, src.rglob('*.java'))], check=True)
    with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as z:
        z.write(src / 'plugin.yml', 'plugin.yml')
        for c in Path(t, 'c').rglob('*.class'):
            z.write(c, c.relative_to(Path(t, 'c')).as_posix())
print('built', out)
