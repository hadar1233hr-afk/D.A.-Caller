#!/usr/bin/env python3
"""Observe the unchanged disposable-emulator install after AGP's main suite.

No install, uninstall, permission mutation or data clearing is permitted here.
Actual pulled main/test APK bytes and the installed runner must match the build.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess
import tempfile

PACKAGE = 'com.dacaller.app'
RUNNER = PACKAGE+'.test/com.dacaller.app.UpgradeFixtureInstrumentation'
APKS = {PACKAGE: Path('app/build/outputs/apk/debug/app-debug.apk'),
        PACKAGE+'.test': Path('app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk')}


def require(value, message):
    if not value:
        raise AssertionError(message)


def digest(path):
    value = hashlib.sha256()
    with path.open('rb') as stream:
        for chunk in iter(lambda: stream.read(1024*1024), b''):
            value.update(chunk)
    return value.hexdigest()


def observe(command, output, name):
    try:
        result = subprocess.run(command, stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=30, check=False)
        raw, error = result.stdout, result.stderr
    except subprocess.TimeoutExpired as failure:
        (output/(name+'.txt')).write_bytes(failure.output or b'')
        (output/(name+'.stderr.txt')).write_bytes(failure.stderr or b'')
        raise
    (output/(name+'.txt')).write_bytes(raw)
    (output/(name+'.stderr.txt')).write_bytes(error)
    require(result.returncode == 0, 'Retained-install observation failed: '+name)
    return raw.decode('utf-8').strip()


def verify(output):
    output.mkdir(parents=True, exist_ok=False)
    serial = observe(['adb','get-serialno'], output, 'serial')
    require(re.fullmatch(r'emulator-[0-9]+', serial), 'Retained-install check requires an emulator serial.')

    def adb(name, *args):
        return observe(['adb','-s',serial,*args], output, name)

    require(adb('qemu','shell','getprop','ro.kernel.qemu') == '1'
            and adb('api','shell','getprop','ro.build.version.sdk') == '33', 'Only the disposable API33 emulator is allowed.')
    rows = {}
    with tempfile.TemporaryDirectory(prefix='pulled-',dir=output) as temporary:
        for package, expected in APKS.items():
            require(expected.is_file(), 'Built APK is missing; never rebuild/reinstall to conceal cleanup.')
            raw = adb(package+'-path','shell','pm','path','--user','0',package)
            require(re.fullmatch(r'package:/data/app/[A-Za-z0-9_/=+~.\-]+/base\.apk',raw),
                    'Exactly one retained base APK is required for '+package)
            pulled = Path(temporary)/(package+'.apk')
            adb(package+'-pull','pull',raw.removeprefix('package:'),str(pulled))
            expected_hash, actual_hash = digest(expected), digest(pulled)
            observation = dict(sha256=actual_hash, bytes=pulled.stat().st_size, built_sha256=expected_hash)
            (output/(package+'-bytes.json')).write_text(json.dumps(observation,indent=2)+'\n')
            require(actual_hash == expected_hash, 'Installed APK differs from the exact main-suite build: '+package)
            rows[package] = observation
    runner = adb('instrumentation','shell','pm','list','instrumentation',PACKAGE)
    require(runner == 'instrumentation:'+RUNNER+' (target='+PACKAGE+')', 'Installed test runner/target differs or is ambiguous.')
    report = dict(schema_version=1,serial=serial,api=33,package=PACKAGE,runner=RUNNER,
                  unchanged_installed_apks=rows,passed=True,installation_or_data_mutation=False,
                  upgrade_verified=False,publication_allowed=False)
    (output/'retained-install-verification.json').write_text(json.dumps(report,indent=2)+'\n')
    return report


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output',type=Path,required=True)
    args = parser.parse_args()
    verify(args.output)
    print('Exact main-suite APKs and packaged runner remain installed; no reinstall or data mutation.')
