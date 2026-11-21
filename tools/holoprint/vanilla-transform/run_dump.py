# Compiles and runs DumpStateTransforms.java and DumpBlockClasses.java against the vanilla 26.3 server, writing
# transforms-26.3.json.gz (the ground truth test_state_transform.py checks state_transform.py against) and
# block-classes-26.3.json (vanilla class chain per block, for make_shape_props.py) next to this file.
#   python -E -P tools/holoprint/vanilla-transform/run_dump.py [<gen dir with versions/ + libraries/>]
import glob, os, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
GEN = sys.argv[1] if len(sys.argv) > 1 else r'D:\Projects\House of EL\tools\holoprint-headless\gen26.3'
JDK = r'C:\Program Files\Eclipse Adoptium\jdk-25.0.4.7-hotspot\bin'

jars = glob.glob(os.path.join(GEN, 'versions', '*', 'server-*.jar')) + glob.glob(os.path.join(GEN, 'libraries', '**', '*.jar'), recursive=True)
if not jars:
    sys.exit('no server jar / libraries under ' + GEN)
cp = os.pathsep.join(jars)
out = os.path.join(HERE, 'transforms-26.3.json.gz')
with tempfile.TemporaryDirectory() as tmp:
    subprocess.run([os.path.join(JDK, 'javac'), '-cp', cp, '-d', tmp, os.path.join(HERE, 'DumpStateTransforms.java'),
                    os.path.join(HERE, 'DumpBlockClasses.java')], check=True)
    # Run from a scratch folder: bootstrapping may write logs next to the working directory.
    subprocess.run([os.path.join(JDK, 'java'), '-cp', tmp + os.pathsep + cp, 'DumpStateTransforms', out], check=True, cwd=tmp)
    subprocess.run([os.path.join(JDK, 'java'), '-cp', tmp + os.pathsep + cp, 'DumpBlockClasses',
                    os.path.join(HERE, 'block-classes-26.3.json')], check=True, cwd=tmp)
