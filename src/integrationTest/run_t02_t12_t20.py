"""Run Tech's test classes in disposable copies of a checksummed Auram replay."""

import argparse
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
from xml.etree import ElementTree
from zipfile import ZipFile


GROUP = ('electrician', 'equivalence', 'psionic', 'quantum', 'storagous', 'optimization',
         'thermodynamics', 'forging', 'accounting')


def digest(file):
    with file.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def freeze(snapshot, fixture, root):
    frozen = root / 'frozen'
    frozen.mkdir()
    manifest = Path(shutil.copy2(snapshot / 'checksums.txt', frozen))
    for line in manifest.read_text().splitlines():
        expected, source = line.split(maxsplit=1)
        jar = Path(shutil.copy2(snapshot / 'mods' / Path(source).name, frozen))
        if digest(jar) != expected:
            raise ValueError(f'Checksum mismatch for {jar}')
    return frozen, Path(shutil.copy2(fixture, root / 'tech-gameplay-classes.jar'))


def stage(args, root, frozen, fixture):
    chronos, = (args.pack / 'minecraft/mods').glob('AuramChronos-*.jar')
    command = [sys.executable, args.pack / 'scripts/chronos.py', chronos, '--parent', root,
               '--java', args.java, '--jvm=-XX:ActiveProcessorCount=4']
    if args.narrator:
        command.extend(['--narrator', args.narrator])
    server = Path(subprocess.check_output(command, text=True).strip())
    mods = server / 'mods'
    for jar in frozen.glob('*.jar'):
        for old in mods.glob(jar.name.split('-')[0] + '-*.jar'):
            old.unlink()
        shutil.copy2(jar, mods)
    production, = frozen.glob('AuramTechProgression-*.jar')
    runtime = mods / production.name
    with ZipFile(runtime, 'a') as target, ZipFile(fixture) as tests:
        for entry in tests.infolist():
            if not entry.filename.endswith('.class'):
                continue
            if entry.filename in target.namelist():
                raise ValueError(f'Fixture would replace {entry.filename}')
            target.writestr(entry, tests.read(entry))
    with ZipFile(production) as original, ZipFile(runtime) as actual:
        for name in original.namelist():
            if actual.read(name) != original.read(name):
                raise ValueError(f'Changed production entry: {name}')
    metadata = json.loads((server / 'lab.json').read_text())
    metadata.update(production=digest(production), fixture=digest(fixture),
                    jars={jar.name: digest(jar) for jar in sorted(mods.glob('*.jar'))})
    (server / 'lab.json').write_text(json.dumps(metadata, indent=2) + '\n')
    return server, production


def run(server, selection, reports):
    manifest = server / 'lab.json'
    data = json.loads(manifest.read_text())
    command = data['command']
    command[1:1] = ['-Dauram.disposable=true', f'-Dauram.playtest={selection}']
    manifest.write_text(json.dumps(data, indent=2) + '\n')
    print(f'{selection}: {server}', flush=True)
    log = server / 'console.log'
    with log.open('w') as stream:
        subprocess.run(command, cwd=server, stdout=stream, stderr=subprocess.STDOUT,
                       stdin=subprocess.DEVNULL, check=True, timeout=1800)
    text = log.read_text()
    if 'All dimensions are saved' not in text:
        raise RuntimeError(f'Incomplete server shutdown: {log}')
    for case in GROUP if selection == 'tech' else (selection,):
        suite = f'art.arcane.auram.playtest.{case.capitalize()}Integration'
        report = server / f'TEST-{suite}.xml'
        result = ElementTree.parse(report).getroot()
        test, = result.iter('testcase')
        if (test.get('classname') != suite or test.get('name') != 'gameplay' or
                result.get('failures') != '0' or result.get('errors', '0') != '0' or
                any(test.find(tag) is not None for tag in ('failure', 'error', 'skipped')) or
                f']: {case.upper()} PASS\n' not in text):
            raise RuntimeError(f'Failed {suite}#gameplay: {log}')
        shutil.copy2(report, reports)
        shutil.copy2(log, reports / f'{case}.log')
        shutil.copy2(manifest, reports / f'{case}.json')
        print(f'{suite}#gameplay passed', flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('pack', type=Path, help='Auram worktree with server libraries')
    parser.add_argument('snapshot', type=Path, help='Directory containing mods/ and checksums.txt')
    parser.add_argument('fixture', type=Path, help='Reobfuscated tech-gameplay-classes.jar')
    parser.add_argument('--java', default='java')
    parser.add_argument('--narrator', type=Path)
    parser.add_argument('--parent', type=Path)
    parser.add_argument('--case', choices=('all', 'railhead', 'tech', *GROUP), default='all')
    args = parser.parse_args()
    root = Path(tempfile.mkdtemp(prefix='tech-replay-', dir=args.parent)).resolve()
    reports = root / 'reports'
    reports.mkdir()
    print(f'Reports: {reports}', flush=True)
    frozen, fixture = freeze(args.snapshot, args.fixture, root)
    server, production = stage(args, root, frozen, fixture)
    if args.case != 'all':
        run(server, args.case, reports)
        return
    railhead = shutil.copytree(server, root / 'railhead', symlinks=True)
    run(server, 'tech', reports)
    run(railhead, 'railhead', reports)
    audit = Path(__file__).with_name('audit_t02_t12_t20.py')
    subprocess.run([sys.executable, audit, args.pack, reports, production,
                    '--tsv', reports / 'slots.tsv', '--checks', reports / 'checks.json'], check=True)


if __name__ == '__main__':
    main()
