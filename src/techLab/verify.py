import argparse
import csv
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parent
GROUPS = 'T08,T01,T03,T04,T05,T06,T07,T09'
CASES = ('unlock', 'purchase', 'I', 'II', 'III', 'off')
parser = argparse.ArgumentParser(description='Run Forge once per suite and verify gameplay from JUnit 4')
parser.add_argument('results', type=Path)
parser.add_argument('--pack', type=Path, required=True)
parser.add_argument('--manifest', type=Path, default=ROOT / 'candidates.sha256')
parser.add_argument('--groups', default=GROUPS)
parser.add_argument(
    '--java',
    type=Path,
    default=Path(os.environ['JAVA_HOME']) / 'bin/java' if 'JAVA_HOME' in os.environ else shutil.which('java'),
)
parser.add_argument('--gradle', type=Path, default=ROOT / 'gradlew')
parser.add_argument(
    '--receipts',
    type=Path,
    help='Read an already completed run.py directory instead of starting another server',
)
opts = parser.parse_args()
selected = opts.groups.split(',')
if len(set(selected)) != len(selected) or set(selected) - set(GROUPS.split(',')):
    parser.error('Choose distinct groups from ' + GROUPS)
output = opts.results.resolve()
output.mkdir()
pack = opts.pack.resolve()
sys.dont_write_bytecode = True
sys.path.insert(0, str(pack / 'scripts'))
from adapt_coverage import approved, passed_tests
from overlays import overlays, sha

env = dict(
    os.environ,
    LAB_RESULTS=str(output),
    LAB_MANIFEST=str(opts.manifest.resolve()),
    LAB_GROUPS=opts.groups,
    LAB_PACK=str(pack),
    LAB_PYTHON=sys.executable,
    LAB_JAVA=str(opts.java.resolve()),
    JAVA_HOME=str(opts.java.resolve().parents[1]),
)
env.pop('LAB_RECEIPTS', None)
server = output / 'server'
if opts.receipts:
    server = opts.receipts.resolve()
    env['LAB_RECEIPTS'] = str(server)
with (output / 'junit.log').open('w') as log:
    result = subprocess.run(
        [
            opts.gradle.resolve(),
            '-p',
            ROOT / 'junit',
            '--project-cache-dir',
            output / 'project-cache',
            '--offline',
            '--no-daemon',
            '--max-workers=2',
            'test',
        ],
        cwd=ROOT,
        env=env,
        stdout=log,
        stderr=subprocess.STDOUT,
    )
if not (server / 'verified.json').is_file():
    raise RuntimeError(f'No server verification. Inspect {output}/junit.log and launch.log.')
(lab,) = server.glob('chronos-*')
manifest = json.loads((lab / 'lab.json').read_text())
expected = {name: digest for name, (jar, digest) in overlays(opts.manifest).items()}
receipts = [
    lab / 'lab.json',
    lab / 'console.log',
    lab / 'adapt-loaded.tsv',
    *lab.glob('*.trace'),
    *lab.glob('*.failure'),
]
if {path.name: sha(path) for path in receipts} != json.loads((server / 'receipts.json').read_text()):
    raise ValueError('Server evidence changed since shutdown')
loaded = {
    name: digest
    for mod, name, digest in csv.reader((lab / 'adapt-loaded.tsv').read_text().splitlines(), delimiter='\t')
}
if (
    expected != json.loads((server / 'verified.json').read_text())
    or not expected.items() <= loaded.items()
    or not loaded.items() <= manifest['jars'].items()
    or manifest['minimal']
    or '-Dauram.techLab=' + opts.groups not in manifest['command']
):
    raise ValueError('Receipts differ from candidates, fixture, full pack or groups')
proof = output / 'proof'
proof.mkdir()
for path in [server / 'verified.json', server / 'receipts.json', *receipts]:
    shutil.copy2(path, proof / path.name)
groups = set(opts.groups.split(','))
spec = approved()
targets = {key: row['line'] for key, row in spec.items() if row['line'] in groups}
targets.update(
    {
        key: group
        for key, group in {
            'pair:850': 'T05',
            'pair:851': 'T01',
            'pair:852': 'T04',
            'scene:880': 'T08',
        }.items()
        if group in groups and key in spec
    }
)
rules = [
    line.split('\t')
    for line in (ROOT / 'effects.tsv').read_text().splitlines()
    if line.split('\t')[0] in groups
]
if {row[1]: row[0] for row in rules} != targets or len(rules) != len(targets):
    raise ValueError('Not the approved set')
passed = passed_tests([output / 'xml'])
actual = [case for path in (output / 'xml').glob('TEST-*.xml') for case in ET.parse(path).iter('testcase')]
mapping = {}
missing = []
for identity, group in sorted(targets.items()):
    checks = {}
    for name in CASES if identity.startswith('auram:') else ('scenario',):
        key = 'art.arcane.auram.playtest.TechGameplayTest#gameplay[' + identity + '__' + name + ']'
        if key not in passed:
            missing.append(key)
        else:
            checks[name] = key
    if checks:
        mapping[identity] = checks
json_file = output / ('partial.json' if missing or result.returncode else 'coverage.json')
json_file.write_text(json.dumps(mapping, indent=2) + '\n')
print('Forge:', lab, 'JUnit:', len(passed), 'of', len(actual), 'Mapping:', json_file, flush=True)
if (
    missing
    or result.returncode
    or len(passed) != len(actual)
    or len(passed) != sum(map(len, mapping.values()))
):
    raise RuntimeError(f'{len(missing)} unverified; {missing[:5]}. Inspect {output}/junit.log')
with (output / 'checks.tsv').open('w') as report:
    writer = csv.writer(report, delimiter='\t', quoting=csv.QUOTE_MINIMAL)
    writer.writerow(('id', 'line', 'spec', 'power', 'checks'))
    for identity, checks in mapping.items():
        writer.writerow(
            (identity, targets[identity], spec[identity]['spec'], spec[identity]['power'], json.dumps(checks))
        )
