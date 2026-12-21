import hashlib
from pathlib import Path


def sha(path):
    with path.open('rb') as source:
        return hashlib.file_digest(source, 'sha256').hexdigest()


def candidates(manifest):
    from chronos import ARTIFACTS, mod_ids

    result = {}
    seen = set()
    for line in manifest.read_text().splitlines():
        if not line.strip():
            continue
        digest, source = line.split(maxsplit=1)
        jar = manifest.parent / source
        if jar.suffix != '.jar' or sha(jar) != digest:
            raise ValueError(f'Expected matching runtime jar: {jar}')
        identities = mod_ids(jar)
        if not any(mod == 'adapt' or mod.startswith('auram') for mod in identities):
            raise ValueError(f'Not an Auram candidate: {jar}')
        name = next((ARTIFACTS[mod] for mod in identities if mod in ARTIFACTS), jar.name)
        if name in result or seen.intersection(identities):
            raise ValueError(f'Duplicate overlay: {jar}')
        seen.update(identities)
        result[name] = (jar, digest)
    return result


def overlays(manifest):
    result = candidates(manifest)
    fixture = Path(__file__).resolve().with_name('fixture.jar')
    result['adapt-gameplay-lab.jar'] = (fixture, sha(fixture))
    return result
