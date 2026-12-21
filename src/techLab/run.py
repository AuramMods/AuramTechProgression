import sys, subprocess, json, shutil, argparse
from pathlib import Path

root = Path(__file__).resolve().parent
parser = argparse.ArgumentParser()
parser.add_argument('run')
parser.add_argument('groups', nargs='?', default='T08,T01,T03,T04,T05,T06,T07,T09')
parser.add_argument('--pack', type=Path, required=True)
parser.add_argument('--manifest', type=Path, default=root / 'candidates.sha256')
parser.add_argument('--java', required=True)
opts = parser.parse_args()

sys.dont_write_bytecode = True
sys.path.insert(0, str(opts.pack.resolve() / 'scripts'))
from chronos import mod_ids
from overlays import overlays, sha

dest = root / opts.run
dest.mkdir()
(chronos,) = (opts.pack / 'minecraft/mods').glob('AuramChronos-*.jar')
lab = Path(
    subprocess.check_output(
        [sys.executable, opts.pack / 'scripts/chronos.py', chronos, '--java', opts.java, '--parent', dest],
        text=True,
    ).strip()
)
print(lab, flush=True)
mods = lab / 'mods'
inputs = overlays(opts.manifest)
expected = {name: digest for name, (jar, digest) in inputs.items()}
replace = set().union(*(mod_ids(jar) for jar, digest in inputs.values()))
for old in mods.glob('*.jar'):
    if replace.intersection(mod_ids(old)):
        old.unlink()
for name, (jar, digest) in inputs.items():
    shutil.copy2(jar, mods / name)
manifest = json.loads((lab / 'lab.json').read_text())
manifest['jars'] = {jar.name: sha(jar) for jar in sorted(mods.glob('*.jar'))}
if not expected.items() <= manifest['jars'].items():
    raise ValueError('Overlay changed during staging')
manifest['inputs'] = {
    path.relative_to(lab).as_posix(): sha(path)
    for folder in ('config', 'defaultconfigs', 'kubejs')
    for path in sorted((lab / folder).rglob('*'))
    if path.is_file()
}
manifest['command'][1:1] = [
    '-Dauram.disposable=true',
    '-Dauram.techLab=' + opts.groups,
    '-XX:ActiveProcessorCount=5',
]
(lab / 'lab.json').write_text(json.dumps(manifest, indent=2))
with (lab / 'console.log').open('w') as log:
    result = subprocess.run(
        manifest['command'],
        cwd=lab,
        stdin=subprocess.DEVNULL,
        stdout=log,
        stderr=subprocess.STDOUT,
        timeout=1800,
    )
loaded = {
    name: digest
    for mod, name, digest in (
        line.split('\t') for line in (lab / 'adapt-loaded.tsv').read_text().splitlines()
    )
}
if not expected.items() <= loaded.items():
    raise ValueError(expected.items() - loaded.items())
if not loaded.items() <= manifest['jars'].items():
    raise ValueError(loaded.items() - manifest['jars'].items())
print('verified loaded', len(expected), 'overlays;', len(manifest['jars']), 'jars')
result.check_returncode()
receipts = [
    lab / 'lab.json',
    lab / 'console.log',
    lab / 'adapt-loaded.tsv',
    *lab.glob('*.trace'),
    *lab.glob('*.failure'),
]
(dest / 'receipts.json').write_text(json.dumps({path.name: sha(path) for path in receipts}, indent=2))
(dest / 'verified.json').write_text(json.dumps(expected, indent=2))
for group in opts.groups.split(','):
    if not (lab / (group + '.trace')).exists():
        raise ValueError('Missing pass trace: ' + group)
