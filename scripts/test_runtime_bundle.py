#!/usr/bin/env python3
import re
import sys
import zipfile
from pathlib import Path

bundle_zip = Path(sys.argv[1])
source_dir = Path(sys.argv[2]) if len(sys.argv) <= 3 else Path(sys.argv[3])

PROMPT_REL = 'node_modules/@earendil-works/pi-coding-agent/dist/core/system-prompt.js'


def is_excluded(name: str) -> bool:
    if name == 'test' or name.startswith('test/'):
        return True
    if name.startswith('node_modules/@earendil-works/pi-tui/native/'):
        return True
    if name.startswith('node_modules/@earendil-works/pi-coding-agent/examples/'):
        return True
    if name.endswith('.node'):
        return True
    base = Path(name).name
    if base.startswith('.tmp.') or base == '.DS_Store':
        return True
    return False


with zipfile.ZipFile(bundle_zip) as rebuilt:
    rebuilt_files = {name for name in rebuilt.namelist() if not name.endswith('/')}
    native_binaries = [name for name in rebuilt_files if name.endswith('.node')]
    if native_binaries:
        raise SystemExit('Desktop native .node binaries must not be packaged: ' + ', '.join(native_binaries))

    if 'aircode-mcp-extension.mjs' in rebuilt_files:
        raise SystemExit('Legacy aircode-mcp-extension.mjs must not be present in runtime bundle')

    for required in (
        'aircode-host.mjs',
        'aircode-approval-extension.mjs',
        'aircode-mcp-bridge.mjs',
        'oauth-provider-registry.mjs',
        'official-mcp-providers.json',
        'pi-internal-adapter.mjs',
        'package.json',
        'LICENSE.pi-mono.txt',
        PROMPT_REL,
    ):
        if required not in rebuilt_files:
            raise SystemExit('Missing required runtime bundle entry: ' + required)

    for source_file in source_dir.rglob('*'):
        if not source_file.is_file():
            continue
        name = source_file.relative_to(source_dir).as_posix()
        if is_excluded(name):
            continue
        if name not in rebuilt_files:
            raise SystemExit('Edited runtime source was not packed: ' + name)
        if name != PROMPT_REL and rebuilt.read(name) != source_file.read_bytes():
            raise SystemExit('Runtime bundle content mismatch: ' + name)

    prompt = rebuilt.read(PROMPT_REL).decode('utf-8')
    if 'You are Air Code' not in prompt:
        raise SystemExit('Packaged runtime system prompt does not identify Air Code')
    if 'running inside pi' in prompt or 'operating inside pi' in prompt or 'Pi documentation' in prompt:
        raise SystemExit('Packaged runtime system prompt still exposes upstream Pi identity/docs')

    license_file = source_dir / 'LICENSE.pi-mono.txt'
    if not license_file.is_file() or rebuilt.read('LICENSE.pi-mono.txt') != license_file.read_bytes():
        raise SystemExit('Runtime bundle changed or lost upstream licence text')

version = Path('app/src/main/assets/aircode-runtime.version').read_text().strip()
match = re.fullmatch(r'1\.12\.0-(\d+)', version)
if not match or int(match.group(1)) < 1:
    raise SystemExit('Unexpected runtime version marker: ' + version)

print(f'Runtime bundle verified: {len(rebuilt_files)} files packed, zero desktop .node binaries, version={version}')
