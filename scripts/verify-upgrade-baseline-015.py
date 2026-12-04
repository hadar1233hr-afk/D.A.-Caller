#!/usr/bin/env python3
"""Real permanent-key 0.15 -> higher-code TEST candidate on a pinned emulator.

No key generation, uninstall, downgrade or publication. Original APK bytes stay
untouched; the version-only candidate builds in a disposable Git worktree.
"""
import argparse
from contextlib import contextmanager
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import re
import signal
import shutil
import subprocess
import sys
import tempfile
import uuid

import da_caller_baseline_signing as signing
from da_caller_signing import SigningError, STORE_NAME, identity, private_path

PACKAGE = 'com.dacaller.app'
RUNNER = PACKAGE+'.test/com.dacaller.app.UpgradeFixtureInstrumentation'
CANDIDATE_NAME = '0.15.0-upgrade.test.1'
CANDIDATE_CODE = 25
NUMBER = '0500099977'
PREFERENCES = dict(language='he', dark=True, amoled=True, call_theme='ivory', archive_extra='off', island_background_opacity=37)


def require(value, message):
    if not value:
        raise SigningError(message)


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def run(args, *, cwd=None, timeout=30):
    value = subprocess.run([str(x) for x in args], cwd=cwd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=timeout, check=False)
    require(value.returncode == 0, 'Upgrade tool command failed; captured diagnostic withheld.')
    return value.stdout


@contextmanager
def working_directory(path):
    previous = Path.cwd()
    try:
        os.chdir(path)
        yield
    finally:
        os.chdir(previous)


def version_only_candidate(source):
    code = r'(?m)^([ \t]*)versionCode 24[ \t]*$'
    name = r"(?m)^([ \t]*)versionName '0\.15\.0'[ \t]*$"
    require(len(re.findall(code, source)) == len(re.findall(name, source)) == 1, 'Candidate requires the exact source 0.15.0/code24 baseline.')
    result = re.sub(code, lambda m: m.group(1)+'versionCode 25', source)
    return re.sub(name, lambda m: m.group(1)+"versionName '"+CANDIDATE_NAME+"'", result)


def installed_identity(proof, phase, nonce):
    require(type(proof) is dict and proof.get('phase') == phase and proof.get('nonce') == nonce
            and proof.get('passed') is True and proof.get('emulator_only') is True
            and proof.get('fixture_scope') == 'Owned disposable-emulator test data only; no owner data', 'Actual upgrade fixture phase identity differs.')
    value = proof.get('installed', {})
    require(type(value) is dict and value.get('package') == PACKAGE and value.get('certificate_sha256') == signing.CERTIFICATE
            and type(value.get('uid')) is int and 10000 <= value['uid'] < 100000, 'Installed package/signer/User0 UID proof differs.')
    allowed = [(24, '0.15.0')] if phase == 'seed' else [(25, CANDIDATE_NAME)] if phase == 'verify' else [(24,'0.15.0'),(25,CANDIDATE_NAME)]
    require(type(value.get('version_code')) is int and (value['version_code'], value.get('version_name')) in allowed, 'Installed upgrade version/code differs.')
    return value


def fixture_state(value, nonce):
    expected = {'raw_contact_id','contact_data','preferences','archive','other_archive_sha256','private_data_sha256','ownership_journal_sha256','nonce'}
    require(type(value) is dict and set(value) == expected and value.get('nonce') == nonce, 'Missing/extra actual fixture state.')
    require(type(value['raw_contact_id']) is int and value['raw_contact_id'] > 0, 'Exact raw contact ID required.')
    prefs = value['preferences']
    require(type(prefs) is dict and set(prefs) == set(PREFERENCES)
            and all(type(prefs[k]) is type(v) and prefs[k] == v for k,v in PREFERENCES.items()), 'Actual typed production preferences differ.')
    rows = value['contact_data']
    require(type(rows) is list and len(rows) >= 2, 'Actual contact Data identities required.')
    ids = set()
    for row in rows:
        require(type(row) is list and len(row) == 3 and type(row[0]) is int and row[0] > 0 and row[0] not in ids
                and type(row[1]) is str and (row[2] is None or type(row[2]) is str), 'Invalid/duplicate actual contact Data row.')
        ids.add(row[0])
    require(any(r[1:] == ['vnd.android.cursor.item/name','DA Caller Upgrade Fixture '+nonce] for r in rows)
            and any(r[1:] == ['vnd.android.cursor.item/phone_v2',NUMBER] for r in rows), 'Owned contact name/number are missing.')
    row = value['archive']
    require(type(row) is dict and set(row) == {'key','call_id','number','at_ms','seconds','kind','last_seen_ms','missing_since_ms','seen_generation'}, 'Actual archive fields differ.')
    require(all(type(row[k]) is int and row[k] >= 0 for k in row if k not in ('key','number'))
            and row['call_id'] > 0 and row['at_ms'] > 0 and row['number'] == NUMBER and row['seconds'] == 31 and row['kind'] == 1
            and row['seen_generation'] == 7 and row['last_seen_ms'] == row['missing_since_ms'] == row['at_ms']
            and row['key'] == f"{row['call_id']}|{row['at_ms']}|1|{NUMBER}", 'Owned archive identity/metadata differ.')
    require(type(value['other_archive_sha256']) is str and re.fullmatch('[a-f0-9]{64}', value['other_archive_sha256']), 'Unrelated archive hash required.')
    require(type(value['ownership_journal_sha256']) is str and re.fullmatch('[a-f0-9]{64}', value['ownership_journal_sha256']), 'Exact private ownership journal hash required.')
    require(value['private_data_sha256'] == hashlib.sha256(('DA_CALLER_UPGRADE_FIXTURE:'+nonce+'\n').encode()).hexdigest(), 'Actual private fixture bytes differ.')


def native_result(raw, phase, nonce):
    text = raw.decode('utf-8')
    require(not re.search(r'INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|Process crashed|shortMsg=|da_upgrade_error=', text), 'Real upgrade instrumentation failed.')
    require(not re.search(r'(?m)^INSTRUMENTATION_STATUS(?:_CODE)?:', text), 'Unexpected or contradictory custom-runner status records.')
    lines = [line.strip() for line in text.splitlines() if line.strip()]
    require(lines and lines[-1] == 'INSTRUMENTATION_CODE: -1'
            and len([l for l in lines if l.startswith('INSTRUMENTATION_CODE:')]) == 1, 'Actual upgrade runner must finish successfully once.')
    records = [line.removeprefix('INSTRUMENTATION_RESULT: da_upgrade_json=') for line in lines if line.startswith('INSTRUMENTATION_RESULT: da_upgrade_json=')]
    require(len(records) == 1, 'Exactly one raw native fixture result required.')
    proof = json.loads(records[0], object_pairs_hook=signing.strict_pairs)
    installed_identity(proof, phase, nonce)
    if phase in ('seed','verify'):
        fixture_state(proof.get('state'), nonce)
    return proof


def preservation(before, after):
    require(before['installed']['uid'] == after['installed']['uid'], 'Android UID changed during replacement install.')
    require(before['state'] == after['state'], 'Contact IDs/data, preferences, archive or private data changed during replacement install.')


class Emulator:
    def __init__(self):
        self.serial = run(['adb','get-serialno']).decode().strip()
        require(re.fullmatch(r'emulator-[0-9]+', self.serial), 'Refuse upgrade operations on a non-emulator serial.')
        require(self.adb('shell','getprop','ro.kernel.qemu').strip() == b'1'
                and self.adb('shell','getprop','ro.build.version.sdk').strip() == b'33', 'Only the disposable API33 emulator is allowed.')

    def adb(self, *args, timeout=30):
        return run(['adb','-s',self.serial,*args], timeout=timeout)

    def installed_bytes(self, destination):
        paths = self.adb('shell','pm','path','--user','0',PACKAGE).decode().splitlines()
        require(len(paths) == 1 and re.fullmatch(r'package:/data/app/[^\r\n]+/base\.apk', paths[0]), 'Exactly one installed base APK required.')
        self.adb('pull',paths[0][8:],str(destination))

    def phase(self, phase, nonce, output, journal_sha=None):
        # Save runner bytes verbatim, including a failure; never synthesize JUnit.
        command = ['adb','-s',self.serial,'shell','am','instrument','--user','0','-w','-r','-e','fixture_phase',phase,'-e','fixture_nonce',nonce]
        if journal_sha is not None:command += ['-e','fixture_journal_sha256',journal_sha]
        command.append(RUNNER)
        try:
            value = subprocess.run(command, stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=60, check=False)
            raw = value.stdout
            (output/(phase+'.txt')).write_bytes(raw)
            (output/(phase+'.stderr.txt')).write_bytes(value.stderr)
            require(value.returncode == 0, 'Actual upgrade instrumentation command failed.')
        except subprocess.TimeoutExpired as error:
            (output/(phase+'.txt')).write_bytes(error.output or b'')
            (output/(phase+'.stderr.txt')).write_bytes(error.stderr or b'')
            raise
        return native_result(raw,phase,nonce)

    def install_candidate(self, apk, output):
        command=['adb','-s',self.serial,'install','-r',str(apk)]
        try:
            value=subprocess.run(command,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=120,check=False)
            (output/'adb-install-r.txt').write_bytes(value.stdout)
            (output/'adb-install-r.stderr.txt').write_bytes(value.stderr)
        except subprocess.TimeoutExpired as error:
            (output/'adb-install-r.txt').write_bytes(error.output or b'')
            (output/'adb-install-r.stderr.txt').write_bytes(error.stderr or b'')
            raise
        require(value.returncode==0 and value.stdout.decode().splitlines().count('Success')==1
                and not re.search(rb'Failure|INSTALL_FAILED',value.stdout+value.stderr), 'Actual adb install-r must succeed without uninstall/downgrade.')


def gradle_candidate(candidate, destination):
    process=subprocess.Popen([str(candidate/'gradlew'),'--no-daemon',':app:assembleDebug'],cwd=candidate,
                             stdout=subprocess.PIPE,stderr=subprocess.STDOUT,start_new_session=True)
    interrupted=None
    try:
        raw,_=process.communicate(timeout=240)
    except BaseException as error:
        interrupted=error
        try:os.killpg(process.pid,signal.SIGTERM)
        except ProcessLookupError:pass
        try:raw,_=process.communicate(timeout=10)
        except subprocess.TimeoutExpired:
            try:os.killpg(process.pid,signal.SIGKILL)
            except ProcessLookupError:pass
            raw,_=process.communicate(timeout=10)
    log=raw.decode(errors='replace')
    for name in ('DA_CALLER_KEYSTORE_PASSWORD','DA_CALLER_KEYSTORE_BASE64','DA_CALLER_KEYSTORE_PATH'):
        if os.environ.get(name):log=log.replace(os.environ[name],'[private signing value withheld]')
    (destination/'candidate-build-redacted.log').write_text(log)
    if interrupted is not None and not isinstance(interrupted,subprocess.TimeoutExpired):raise interrupted
    require(interrupted is None and process.returncode==0,'Isolated candidate build failed/timed out; owned process group stopped and redacted diagnostic retained.')


def build_candidate(root, destination, baseline, apksigner, aapt):
    store = private_path(Path(os.environ.get('DA_CALLER_KEYSTORE_PATH','')))
    require(store.name == STORE_NAME and store.is_file(), 'Existing verified permanent signing path required; never generate a key.')
    require(identity(store.parent, signing.CERTIFICATE)['certificate_sha256'] == signing.CERTIFICATE, 'Existing candidate private-entry certificate differs.')
    parent = Path(tempfile.mkdtemp(prefix='da-caller-upgrade-worktree-', dir=os.environ.get('RUNNER_TEMP')))
    candidate = parent/'source'
    added = False
    try:
        run(['git','worktree','add','--detach',candidate,baseline['source_sha']],cwd=root)
        added = True
        gradle = candidate/'app/build.gradle'
        gradle.write_text(version_only_candidate(gradle.read_text()))
        require(run(['git','diff','--name-only','HEAD'],cwd=candidate).decode().splitlines() == ['app/build.gradle'], 'Candidate must change only version metadata.')
        gradle_candidate(candidate,destination)
        require(run(['git','diff','--name-only','HEAD'],cwd=candidate).decode().splitlines() == ['app/build.gradle'], 'Candidate build modified additional tracked source.')
        require(gradle.read_text() == version_only_candidate((root/'app/build.gradle').read_text()), 'Candidate source differs from exact version-only transformation.')
        with working_directory(candidate):
            context = dict(signing.context(),private_entry_certificate_verified=True)
            verified = signing.verify_apk(Path('app/build/outputs/apk/debug/app-debug.apk'),context,apksigner,aapt)
        require(verified['version_code'] == CANDIDATE_CODE and verified['version_name'] == CANDIDATE_NAME, 'Test candidate version differs.')
        shutil.copyfile(candidate/'app/build/outputs/apk/debug/app-debug.apk',destination/'upgrade-test-only.apk')
        require(digest(destination/'upgrade-test-only.apk') == verified['apk_sha256'], 'Candidate copy bytes differ.')
        (destination/'candidate-signing.json').write_text(json.dumps(verified,indent=2)+'\n')
        return verified
    finally:
        # Only this newly-created disposable tree is removed; the source tree
        # and the independently stored existing signing identity are untouched.
        if added: run(['git','worktree','remove','--force',candidate],cwd=root)
        shutil.rmtree(parent)


def native_preflight(root):
    # Replay the real original nine gates before touching fixture data.
    spec = importlib.util.spec_from_file_location('upgrade_native_gate', root/'scripts/verify-local-assistant-native.py')
    gate = importlib.util.module_from_spec(spec); spec.loader.exec_module(gate)
    base = root/'app/build'
    original = gate.load(gate.one(base/'ui-assistant-snapshots','assistant-verification.json'))
    require(gate.verify(base/'ui-snapshots',base/'ui-modern-snapshots',base/'ui-assistant-snapshots',base/'outputs/androidTest-results') == original, 'All original native/denied/restoration gates must actually pass first.')
    return original


def execute(apk, context_path, output, apksigner, aapt):
    root = Path.cwd().resolve()
    expected = signing.context()
    require(expected['version_name'] == '0.15.0' and expected['version_code'] == 24, 'This probe tests only the separate 0.15/code24 baseline.')
    baseline = signing.verify_apk(apk, signing.read_json(context_path), apksigner, aapt)
    require(not run(['git','status','--porcelain','--untracked-files=no']).strip(), 'Upgrade build requires unchanged committed source.')
    native_preflight(root)
    device = Emulator()
    output.mkdir(parents=True,exist_ok=False)
    (output/'NOT-APPROVED.txt').write_text('TEST-ONLY higher-code candidate, never an official release or a tested future0.16. Native/visual/backup/publication approvals remain separate. Inspect all actual evidence; publication_allowed stays false.\n')
    report = dict(schema_version=1,source_sha=baseline['source_sha'],app_tree=baseline['app_tree'],baseline_apk_sha256=baseline['apk_sha256'],
                  certificate_sha256=signing.CERTIFICATE,emulator_serial=device.serial,publication_allowed=False,
                  actual_install_r_verified=False,higher_code_same_key_upgrade_verified=False,fixture_cleanup_verified=False,passed=False)
    nonce = uuid.uuid4().hex
    attempted = False
    journal_sha = None
    failure = None
    try:
        device.installed_bytes(output/'installed-baseline.apk')
        require(digest(output/'installed-baseline.apk') == baseline['apk_sha256'], 'Installed native baseline differs from the exact tested APK.')
        candidate = build_candidate(root,output,baseline,apksigner,aapt)
        require(digest(apk) == baseline['apk_sha256'], 'Original tested APK was overwritten by candidate build.')
        report['candidate_apk_sha256'] = candidate['apk_sha256']
        report['candidate_version_name'] = CANDIDATE_NAME;report['candidate_version_code'] = CANDIDATE_CODE
        device.adb('shell','am','force-stop',PACKAGE)
        attempted = True
        before = device.phase('seed',nonce,output)
        journal_sha = before['state']['ownership_journal_sha256']
        device.adb('shell','am','force-stop',PACKAGE)
        device.install_candidate(output/'upgrade-test-only.apk',output)
        device.installed_bytes(output/'installed-candidate.apk')
        require(digest(output/'installed-candidate.apk') == candidate['apk_sha256'], 'Installed higher-code APK differs from verified candidate bytes.')
        after = device.phase('verify',nonce,output)
        preservation(before,after)
        report.update(actual_install_r_verified=True,higher_code_same_key_upgrade_verified=True,
                      preserved_fixture_sha256=hashlib.sha256(json.dumps(before['state'],sort_keys=True,separators=(',',':')).encode()).hexdigest())
    except BaseException as error:
        failure = error
        report['failure_type'] = type(error).__name__
    finally:
        if attempted:
            try:
                device.adb('shell','am','force-stop',PACKAGE)
                cleanup = device.phase('cleanup',nonce,output,journal_sha)
                report['fixture_cleanup_verified'] = (cleanup.get('fixture_removed') is True
                    and cleanup.get('original_preferences_restored') is True and cleanup.get('unrelated_archive_preserved') is True)
            except BaseException as error:
                report['cleanup_failure_type'] = type(error).__name__
        report['baseline_bytes_unchanged'] = digest(apk) == baseline['apk_sha256']
        report['passed'] = report['higher_code_same_key_upgrade_verified'] and report['fixture_cleanup_verified'] and report['baseline_bytes_unchanged'] and failure is None
        (output/'upgrade-verification.json').write_text(json.dumps(report,indent=2)+'\n')
    if failure is not None:raise failure
    require(report['passed'], 'Upgrade fixture cleanup/byte preservation failed.')
    return report


def main():
    def cancelled(signum,frame):raise KeyboardInterrupt('Upgrade job cancelled')
    signal.signal(signal.SIGTERM,cancelled)
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--baseline-apk',type=Path,required=True);parser.add_argument('--baseline-context',type=Path,required=True)
    parser.add_argument('--output',type=Path,required=True);parser.add_argument('--apksigner',required=True);parser.add_argument('--aapt',required=True)
    args=parser.parse_args()
    try:
        value=execute(args.baseline_apk.resolve(),args.baseline_context.resolve(),args.output.resolve(),str(Path(args.apksigner).resolve()),str(Path(args.aapt).resolve()))
    except (SigningError,OSError,ValueError,subprocess.SubprocessError):
        print('DA CALLER upgrade probe failed; inspect saved non-secret evidence. No publication or upgrade approval.',file=sys.stderr);return 1
    print(json.dumps(value,sort_keys=True));return 0


if __name__=='__main__':sys.exit(main())
