#!/usr/bin/env python3
import re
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
match = re.fullmatch(r'0\.73\.1-(\d+)', version)
if not match or int(match.group(1)) < 3:
    raise SystemExit('Unexpected runtime version marker: ' + version)
print(f'Runtime bundle verified: {len(original_files)} original files retained; source overlay matches; version={version}')

prompt_path = 'node_modules/@mariozechner/pi-coding-agent/dist/core/system-prompt.js'
with zipfile.ZipFile(rebuilt_zip) as rebuilt:
    prompt = rebuilt.read(prompt_path).decode('utf-8')
    if 'You are Air Code' not in prompt:
        raise SystemExit('Packaged runtime system prompt does not identify Air Code')
    if 'operating inside pi' in prompt or 'Pi documentation' in prompt:
        raise SystemExit('Packaged runtime system prompt still exposes upstream identity')
    license_name = 'LICENSE.pi-mono.txt'
    if license_name not in rebuilt.namelist():
        raise SystemExit('Runtime bundle lost its upstream licence text')
    license_file = source_dir / license_name
    if not license_file.is_file() or rebuilt.read(license_name) != license_file.read_bytes():
        raise SystemExit('Runtime bundle changed or lost upstream licence text')
