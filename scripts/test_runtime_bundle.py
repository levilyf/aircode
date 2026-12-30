#!/usr/bin/env python3
import sys
import zipfile
from pathlib import Path

original_zip = Path(sys.argv[1])
rebuilt_zip = Path(sys.argv[2])
source_dir = Path(sys.argv[3])

with zipfile.ZipFile(original_zip) as original, zipfile.ZipFile(rebuilt_zip) as rebuilt:
    original_files = {name for name in original.namelist() if not name.endswith('/')}
    rebuilt_files = {name for name in rebuilt.namelist() if not name.endswith('/')}
    missing = sorted(original_files - rebuilt_files)
    if missing:
        raise SystemExit('Runtime bundle lost original entries: ' + ', '.join(missing[:20]))
    for name in sorted(original_files):
        source_file = source_dir / name
        expected = source_file.read_bytes() if source_file.is_file() else original.read(name)
        actual = rebuilt.read(name)
        if actual != expected:
            raise SystemExit('Runtime bundle content mismatch: ' + name)
    for source_file in source_dir.rglob('*'):
        if source_file.is_file():
            name = source_file.relative_to(source_dir).as_posix()
            if name not in rebuilt_files or rebuilt.read(name) != source_file.read_bytes():
                raise SystemExit('Edited runtime source was not packed: ' + name)

version = Path('app/src/main/assets/aircode-runtime.version').read_text().strip()
if version != '0.73.1-2':
    raise SystemExit('Unexpected runtime version marker: ' + version)
print(f'Runtime bundle verified: {len(original_files)} original files retained; source overlay matches; version={version}')
