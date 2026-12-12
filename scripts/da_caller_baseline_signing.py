#!/usr/bin/env python3
"""Verify the owner-approved permanent identity for the separate 0.15 baseline.

Never generates a key or authorizes publication. Historical signing policies and
their exact release exceptions retain their own, unchanged verification paths.
"""
import argparse
import base64
import binascii
import hashlib
import json
import os
from pathlib import Path
import re
import sys

from da_caller_signing import (SigningError, SECRET_NAMES, STORE_NAME, PASSWORD_NAME,
                               fingerprint, identity, private_path, public_command,
                               write_exclusive)
from da_caller_ci_signing import write_github_environment

POLICY = Path('docs/DA_CALLER_SIGNING_BASELINE_015.json')
HELPER = Path('scripts/da_caller_baseline_signing.py')
CERTIFICATE = 'c48c08f768c34eb9f6a07934d9cdab2a973b1c44a829497e5169f5dd87efd4fe'
BASELINE = {
    'format': 'DA_CALLER_PERMANENT_SIGNING_BASELINE', 'schema_version': 1,
    'application_id': 'com.dacaller.app', 'baseline_version_name': '0.15.0',
    'baseline_version_code': 24, 'key_alias': 'da-caller',
    'certificate_sha256': CERTIFICATE, 'owner_authorization_date': '2026-12-01',
    'owner_independent_backup_confirmed': False, 'previous_release_upgrade_required': False,
    'higher_code_same_key_upgrade_verified': False, 'publication_allowed': False,
}


def strict_pairs(pairs):
    value = {}
    for key, item in pairs:
        if key in value:
            raise SigningError('Duplicate signing report/policy key.')
        value[key] = item
    return value


def read_json(path):
    return json.loads(path.read_text(), object_pairs_hook=strict_pairs)


def read_policy():
    value = read_json(POLICY)
    if (type(value) is not dict or set(value) != set(BASELINE)
            or any(type(value[k]) is not type(v) or value[k] != v for k, v in BASELINE.items())):
        raise SigningError('0.15 baseline differs from the owner-approved public signing contract.')
    return value


def source_context():
    gradle = Path('app/build.gradle').read_text()
    fields = {}
    for key, pattern in {
        'application_id': r"(?m)^\s*applicationId '([^']+)'\s*$",
        'version_name': r"(?m)^\s*versionName '([^']+)'\s*$",
        'version_code': r'(?m)^\s*versionCode ([0-9]+)\s*$',
    }.items():
        found = re.findall(pattern, gradle)
        if len(found) != 1:
            raise SigningError('Missing or ambiguous source application/version identity.')
        fields[key] = int(found[0]) if key == 'version_code' else found[0]
    version = re.fullmatch(r'(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(?:-[A-Za-z0-9.]+)?', fields['version_name'])
    if (fields['application_id'] != BASELINE['application_id'] or not version
            or tuple(map(int, version.groups())) < (0, 15, 0) or fields['version_code'] < 24
            or (fields['version_name'] != '0.15.0' and fields['version_code'] <= 24)):
        raise SigningError('Source must retain the permanent 0.15 baseline identity and increasing versionCode.')
    for name, revision in (('source_sha', 'HEAD'), ('app_tree', 'HEAD:app')):
        fields[name] = public_command(['git', 'rev-parse', revision], 'Source identity').decode().strip()
        if not re.fullmatch(r'[a-f0-9]{40}', fields[name]):
            raise SigningError('Invalid source identity.')
    fields['input_sha256'] = {str(p): hashlib.sha256(p.read_bytes()).hexdigest() for p in
                             (POLICY, HELPER, Path('app/build.gradle'), Path('scripts/da_caller_signing.py'), Path('scripts/da_caller_ci_signing.py'))}
    return fields


def context():
    read_policy()
    return dict(schema_version=1, signing_baseline='0.15', mode='permanent',
                certificate_sha256=CERTIFICATE, publication_allowed=False,
                owner_independent_backup_confirmed=False,
                higher_code_same_key_upgrade_verified=False, **source_context())


def prepare(directory, environ, keytool='keytool'):
    result = context()
    values = [environ.get(name, '') for name in SECRET_NAMES]
    if not all(values):
        raise SigningError('Permanent 0.15 identity requires all three repository Actions secrets; no temporary-key fallback.')
    encoded, password, supplied = values
    if fingerprint(supplied) != CERTIFICATE:
        raise SigningError('Configured public certificate differs from the approved 0.15 baseline.')
    if not 6 <= len(password) <= 4096 or any(c in password for c in '\r\n\0'):
        raise SigningError('Signing password must be a bounded single-line secret.')
    if len(encoded) > 2_000_000:
        raise SigningError('Signing identity exceeds the supported size.')
    try:
        key_bytes = base64.b64decode(encoded, validate=True)
    except (ValueError, binascii.Error):
        raise SigningError('Signing identity is not valid base64.') from None
    if not key_bytes:
        raise SigningError('Signing identity is empty.')
    directory = private_path(directory)
    if directory.exists():
        raise SigningError('Refusing to overwrite private signing storage.')
    directory.mkdir(mode=0o700, parents=True)
    write_exclusive(directory / STORE_NAME, key_bytes)
    write_exclusive(directory / PASSWORD_NAME, (password+'\n').encode())
    checked = identity(directory, CERTIFICATE, keytool=keytool)
    if checked['certificate_sha256'] != CERTIFICATE:
        raise SigningError('Private signing identity differs from approved 0.15 baseline.')
    result['private_entry_certificate_verified'] = True
    return result


def verify_apk(apk, previous, apksigner, aapt, publication=False):
    if publication:
        raise SigningError('0.15 publication blocked: owner backup confirmation, actual same-key upgrade/data preservation, full native/visual evidence and final approval are still required.')
    expected = context()
    if type(previous) is not dict or any(type(previous.get(k)) is not type(v) or previous[k] != v for k, v in expected.items()):
        raise SigningError('APK signing context differs from current permanent baseline/source.')
    if previous.get('private_entry_certificate_verified') is not True:
        raise SigningError('Missing verified permanent private-key entry context.')
    output = public_command([apksigner, 'verify', '--verbose', '--print-certs', str(apk)], 'APK cryptographic signature verification').decode(errors='replace')
    signers = re.findall(r'Signer #([0-9]+) certificate SHA-256 digest:\s*([a-fA-F0-9:]+)', output)
    if len(signers) != 1 or signers[0][0] != '1' or fingerprint(signers[0][1]) != CERTIFICATE:
        raise SigningError('APK must have exactly one verified signer equal to the approved permanent certificate.')
    metadata = public_command([aapt, 'dump', 'badging', str(apk)], 'APK application/version verification').decode(errors='replace')
    packages = re.findall(r"(?m)^package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'(?: .*)?$", metadata)
    if packages != [(expected['application_id'], str(expected['version_code']), expected['version_name'])] or 'android.permission.INTERNET' in metadata:
        raise SigningError('APK package/version/offline identity differs from the baseline source.')
    digest = hashlib.sha256(apk.read_bytes()).hexdigest()
    if previous.get('apk_sha256') and previous['apk_sha256'] != digest:
        raise SigningError('APK bytes differ from the previously verified artifact.')
    return dict(expected, private_entry_certificate_verified=True, apk_sha256=digest,
                apk_bytes=apk.stat().st_size, apk_signature_verified=True,
                native_execution_verified=False, full_visual_review_verified=False)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest='command', required=True)
    setup = commands.add_parser('prepare')
    setup.add_argument('--directory', type=Path, required=True)
    setup.add_argument('--keytool', default='keytool')
    verify = commands.add_parser('verify-apk')
    verify.add_argument('--apk', type=Path, required=True)
    verify.add_argument('--context', type=Path, required=True)
    verify.add_argument('--apksigner', required=True)
    verify.add_argument('--aapt', required=True)
    verify.add_argument('--publication', action='store_true')
    for command in (setup, verify):
        command.add_argument('--report', type=Path, required=True)
    args = parser.parse_args()
    try:
        if args.command == 'prepare':
            result = prepare(args.directory, os.environ, args.keytool)
            write_github_environment(args.directory, os.environ, result)
        else:
            result = verify_apk(args.apk, read_json(args.context), args.apksigner, args.aapt, args.publication)
        args.report.parent.mkdir(parents=True, exist_ok=True)
        args.report.write_text(json.dumps(result, indent=2, sort_keys=True)+'\n')
    except (SigningError, OSError, ValueError) as error:
        # SigningError is intentionally sanitized by the shared signing tools;
        # raw subprocess/storage/parser diagnostics never enter build logs.
        reason = str(error) if isinstance(error, SigningError) else 'Signing storage/JSON operation failed; details withheld.'
        print('DA CALLER 0.15 signing blocked: '+reason, file=sys.stderr)
        return 1
    print(json.dumps(result, sort_keys=True))
    return 0


if __name__ == '__main__':
    sys.exit(main())
