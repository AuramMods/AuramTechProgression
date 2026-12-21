import argparse
import shutil
import subprocess
import sys
from pathlib import Path
from tempfile import TemporaryDirectory

from fixtures import generate
from overlays import candidates, sha

LAB = Path(__file__).resolve().parent
TECH = LAB.parents[1]


def snapshot(destination, source, names):
    for name in names:
        entry = source / name
        if entry.is_dir():
            shutil.copytree(entry, destination / name)
        else:
            shutil.copy2(entry, destination / name)


def bundle(kit, manifest):
    from chronos import mod_ids

    (kit / 'candidates').mkdir()
    lines = []
    adapt = None
    for name, (jar, digest) in candidates(manifest).items():
        target = kit / 'candidates' / name
        shutil.copy2(jar, target)
        if sha(target) != digest:
            raise ValueError(f'Candidate changed while copying: {jar}')
        lines.append(f'{digest}  {target.relative_to(kit).as_posix()}\n')
        if 'adapt' in mod_ids(target):
            adapt = target
    (kit / 'candidates.sha256').write_text(''.join(lines))
    return adapt


def main():
    parser = argparse.ArgumentParser(description='Build a portable full-pack Tech gameplay kit')
    parser.add_argument('output', type=Path)
    parser.add_argument('--pack', type=Path, required=True)
    parser.add_argument('--manifest', type=Path, required=True)
    parser.add_argument('--progression-classes', type=Path)
    parser.add_argument('--atmos-classes', type=Path)
    parser.add_argument('--offline', action='store_true')
    args = parser.parse_args()
    pack = args.pack.resolve()
    sys.path.insert(0, str(pack / 'scripts'))
    kit = args.output.resolve()
    kit.mkdir()
    snapshot(kit, LAB, ['java', 'junit', 'effects.tsv', 'run.py', 'verify.py', 'overlays.py', 'README.md'])
    snapshot(kit, TECH, ['gradle', 'gradlew', 'gradlew.bat'])
    generate(TECH, kit / 'java')
    adapt = bundle(kit, args.manifest.resolve())
    with TemporaryDirectory(dir=kit.parent, prefix='tech-build-') as work:
        project = Path(work)
        snapshot(project, TECH, ['settings.gradle', 'gradle.properties', 'build.gradle', 'src/main'])
        command = [
            kit / 'gradlew',
            '--max-workers=2',
            '--project-cache-dir',
            project / 'cache',
            '-I',
            pack / 'tests/adapt/gameplay.gradle',
            f'-PauramGameplaySources={kit / "java"}',
        ]
        if args.offline:
            command.append('--offline')
        for prop, value in [
            ('auramAdaptJar', adapt),
            ('auramProgressionClasses', args.progression_classes),
            ('auramAtmosClasses', args.atmos_classes),
        ]:
            if value:
                command.append(f'-P{prop}={value.resolve()}')
        subprocess.run([*command, 'reobfAdaptGameplayJar'], cwd=project, check=True)
        fixture = kit / 'fixture.jar'
        shutil.copy2(project / 'build/playtest/adapt-gameplay-lab.jar', fixture)
        print(sha(fixture), fixture)


if __name__ == '__main__':
    main()
