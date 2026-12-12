"""Synthetic protocol/control-flow contracts only; no APK/key/device is created."""
import copy
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import signal
import subprocess
import sys
import tempfile
import unittest
from unittest import mock

ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT/'scripts'))
spec=importlib.util.spec_from_file_location('upgrade_fixture_gate',ROOT/'scripts/verify-upgrade-baseline-015.py')
gate=importlib.util.module_from_spec(spec);spec.loader.exec_module(gate)
NONCE='0123456789abcdef0123456789abcdef'


def proof(phase):
    value=dict(phase=phase,nonce=NONCE,passed=True,emulator_only=True,fixture_scope='Owned disposable-emulator test data only; no owner data',
        installed=dict(package=gate.PACKAGE,version_code=25 if phase=='verify' else 24,version_name=gate.CANDIDATE_NAME if phase=='verify' else '0.15.0',certificate_sha256=gate.signing.CERTIFICATE,uid=10042))
    if phase=='cleanup':value.update(fixture_removed=True,original_preferences_restored=True,unrelated_archive_preserved=True)
    else:value['state']=dict(nonce=NONCE,raw_contact_id=7,contact_data=[[8,'vnd.android.cursor.item/name','DA Caller Upgrade Fixture '+NONCE],[9,'vnd.android.cursor.item/phone_v2',gate.NUMBER]],
        preferences=copy.deepcopy(gate.PREFERENCES),archive=dict(key='17|1800000000000|1|'+gate.NUMBER,call_id=17,number=gate.NUMBER,at_ms=1800000000000,seconds=31,kind=1,last_seen_ms=1800000000000,missing_since_ms=1800000000000,seen_generation=7),
        private_data_sha256=hashlib.sha256(('DA_CALLER_UPGRADE_FIXTURE:'+NONCE+'\n').encode()).hexdigest(),other_archive_sha256='a1'*32,ownership_journal_sha256='b2'*32)
    return value


def raw_result(value):
    return ('INSTRUMENTATION_RESULT: da_upgrade_json='+json.dumps(value,ensure_ascii=False)+'\nINSTRUMENTATION_CODE: -1\n').encode()


class UpgradeBaselineContracts(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory(prefix='da-upgrade-contract-');self.addCleanup(self.temp.cleanup);self.root=Path(self.temp.name)

    def test_version_only_candidate_keeps_every_other_source_byte_and_requires_exact_baseline(self):
        original=(ROOT/'app/build.gradle').read_text();changed=gate.version_only_candidate(original)
        self.assertEqual(original.replace('versionCode 24','versionCode 25').replace("versionName '0.15.0'","versionName '0.15.0-upgrade.test.1'"),changed)
        for invalid in (original.replace('versionCode 24','versionCode 23'),original.replace("versionName '0.15.0'","versionName '0.14.0'"),original+'\nversionCode 24\n',original+'\nversionName \'0.15.0\'\n'):
            with self.assertRaises(gate.SigningError):gate.version_only_candidate(invalid)

    def test_real_signing_source_context_accepts_version_only_candidate_without_mocked_parser(self):
        # A temporary public-source Git fixture, no key, APK or network.
        checkout=self.root/'source-context';checkout.mkdir()
        for name in ['app/build.gradle','docs/DA_CALLER_SIGNING_BASELINE_015.json','scripts/da_caller_baseline_signing.py','scripts/da_caller_signing.py','scripts/da_caller_ci_signing.py']:
            path=checkout/name;path.parent.mkdir(parents=True,exist_ok=True);path.write_bytes((ROOT/name).read_bytes())
        for args in (['git','init','-q'],['git','add','.'],['git','-c','user.name=Fixture','-c','user.email=fixture@example.invalid','commit','-qm','public baseline fixture']):
            subprocess.run(args,cwd=checkout,check=True,stdout=subprocess.PIPE,stderr=subprocess.PIPE)
        gradle=checkout/'app/build.gradle';baseline=gradle.read_text();gradle.write_text(gate.version_only_candidate(baseline))
        with gate.working_directory(checkout):
            actual=gate.signing.context()
            self.assertEqual(25,actual['version_code']);self.assertEqual(gate.CANDIDATE_NAME,actual['version_name']);self.assertFalse(actual['publication_allowed'])
            gradle.write_text(gradle.read_text().replace(gate.CANDIDATE_NAME,'0.15.0-upgrade-test.1'))
            with self.assertRaises(gate.SigningError):gate.signing.context()

    def test_custom_runner_accepts_only_actual_single_complete_correct_phase_result(self):
        for phase in ('seed','verify','cleanup'):self.assertEqual(proof(phase),gate.native_result(raw_result(proof(phase)),phase,NONCE))
        valid=raw_result(proof('seed'))
        corrupt=[b'',valid.replace(b'INSTRUMENTATION_CODE: -1',b'INSTRUMENTATION_CODE: 0'),valid+b'INSTRUMENTATION_CODE: -1\n',
                 valid+b'trailing status\n',b'INSTRUMENTATION_FAILED: crash\n'+valid,b'INSTRUMENTATION_STATUS_CODE: -2\n'+valid,
                 b'INSTRUMENTATION_STATUS_CODE: 0\n'+valid,b'INSTRUMENTATION_RESULT: da_upgrade_error=AssertionError\n'+valid,
                 valid.replace(b'"passed": true',b'"passed": true, "passed": false'),valid.replace(b'"nonce": "'+NONCE.encode(),b'"nonce": "changed'),
                 valid.replace(b'"uid": 10042',b'"uid": true')]
        for raw in corrupt:
            with self.subTest(raw=raw[:60]),self.assertRaises((gate.SigningError,ValueError)):gate.native_result(raw,'seed',NONCE)
        for field,bad in [('phase','verify'),('passed',False),('emulator_only',False),('fixture_scope','owner data')]:
            value=proof('seed');value[field]=bad
            with self.assertRaises(gate.SigningError):gate.native_result(raw_result(value),'seed',NONCE)
        for field,bad in [('package','wrong'),('version_code',25),('version_name','0.16.0'),('certificate_sha256','ff'*32),('uid',0),('uid',100042)]:
            value=proof('seed');value['installed'][field]=bad
            with self.assertRaises(gate.SigningError):gate.native_result(raw_result(value),'seed',NONCE)

    def test_fixture_schema_rejects_lost_ids_values_types_archive_and_private_journal(self):
        original=proof('seed')['state']
        for field,bad in [('raw_contact_id',True),('raw_contact_id',0),('contact_data',[]),('preferences',{}),('archive',{}),
                          ('private_data_sha256','00'*32),('ownership_journal_sha256',''),('other_archive_sha256',None),('nonce','wrong')]:
            value=copy.deepcopy(original);value[field]=bad
            with self.subTest(field=field),self.assertRaises(gate.SigningError):gate.fixture_state(value,NONCE)
        for field in original:
            value=copy.deepcopy(original);del value[field]
            with self.subTest(missing=field),self.assertRaises(gate.SigningError):gate.fixture_state(value,NONCE)
        for key in gate.PREFERENCES:
            value=copy.deepcopy(original);value['preferences'][key]=1 if type(gate.PREFERENCES[key]) is bool else 'changed'
            with self.subTest(preference=key),self.assertRaises(gate.SigningError):gate.fixture_state(value,NONCE)
        for key in ('call_id','number','at_ms','seconds','kind','last_seen_ms','missing_since_ms','seen_generation','key'):
            value=copy.deepcopy(original);value['archive'][key]='changed'
            with self.subTest(archive=key),self.assertRaises(gate.SigningError):gate.fixture_state(value,NONCE)
        for bad in ([[8,'vnd.android.cursor.item/name','Other'],[9,'vnd.android.cursor.item/phone_v2',gate.NUMBER]],
                    [[8,'vnd.android.cursor.item/name','DA Caller Upgrade Fixture '+NONCE],[8,'vnd.android.cursor.item/phone_v2',gate.NUMBER]]):
            value=copy.deepcopy(original);value['contact_data']=bad
            with self.assertRaises(gate.SigningError):gate.fixture_state(value,NONCE)

    def test_preservation_requires_exact_data_and_same_android_uid(self):
        before=proof('seed');after=proof('verify');gate.preservation(before,after)
        for key in before['state']:
            altered=copy.deepcopy(after);altered['state'][key]='changed'
            with self.subTest(field=key),self.assertRaises(gate.SigningError):gate.preservation(before,altered)
        after['installed']['uid']=10043
        with self.assertRaises(gate.SigningError):gate.preservation(before,after)

    def test_emulator_guard_pins_serial_and_rejects_a_real_device_before_mutation(self):
        with mock.patch.object(gate,'run',return_value=b'physical-phone\n') as command,self.assertRaises(gate.SigningError):gate.Emulator()
        self.assertEqual(1,command.call_count)
        for replies in ([b'emulator-5554\n',b'0\n',b'33\n'],[b'emulator-5554\n',b'1\n',b'34\n']):
            with mock.patch.object(gate,'run',side_effect=replies),self.assertRaises(gate.SigningError):gate.Emulator()
        with mock.patch.object(gate,'run',side_effect=[b'emulator-5554\n',b'1\n',b'33\n']) as command:device=gate.Emulator()
        self.assertEqual('emulator-5554',device.serial)
        for call in command.call_args_list[1:]:self.assertEqual(['adb','-s','emulator-5554'],call.args[0][:3])

    def test_install_retains_real_failure_and_timeout_bytes_and_never_uninstalls(self):
        device=gate.Emulator.__new__(gate.Emulator);device.serial='emulator-5554';apk=self.root/'candidate.apk'
        for label,code,raw in [('pass',0,b'Performing Streamed Install\nSuccess\n'),('failure',1,b'Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE]\n'),('contradictory',0,b'Success\nFailure\n'),('duplicate',0,b'Success\nSuccess\n')]:
            out=self.root/label;out.mkdir();result=subprocess.CompletedProcess([],code,raw,b'')
            with mock.patch.object(gate.subprocess,'run',return_value=result) as command:
                if label=='pass':device.install_candidate(apk,out)
                else:
                    with self.assertRaises(gate.SigningError):device.install_candidate(apk,out)
            self.assertEqual(raw,(out/'adb-install-r.txt').read_bytes())
            self.assertEqual(['adb','-s','emulator-5554','install','-r',str(apk)],command.call_args.args[0])
        out=self.root/'timeout';out.mkdir()
        with mock.patch.object(gate.subprocess,'run',side_effect=subprocess.TimeoutExpired('adb',120,output=b'partial',stderr=b'timeout')),self.assertRaises(subprocess.TimeoutExpired):device.install_candidate(apk,out)
        self.assertEqual(b'partial',(out/'adb-install-r.txt').read_bytes())

    def test_native_phase_keeps_raw_failure_and_binds_expected_cleanup_journal(self):
        device=gate.Emulator.__new__(gate.Emulator);device.serial='emulator-5554'
        raw=b'INSTRUMENTATION_RESULT: da_upgrade_error=AssertionError\nINSTRUMENTATION_CODE: 0\n'
        with mock.patch.object(gate.subprocess,'run',return_value=subprocess.CompletedProcess([],0,raw,b'')),self.assertRaises(gate.SigningError):device.phase('verify',NONCE,self.root)
        self.assertEqual(raw,(self.root/'verify.txt').read_bytes())
        with mock.patch.object(gate.subprocess,'run',return_value=subprocess.CompletedProcess([],0,raw_result(proof('cleanup')),b'')) as command:
            device.phase('cleanup',NONCE,self.root,'b2'*32)
        self.assertIn('fixture_journal_sha256',command.call_args.args[0]);self.assertIn('b2'*32,command.call_args.args[0])

    def test_timed_out_gradle_stops_only_its_own_group_and_redacts_partial_log(self):
        process=mock.Mock(pid=123456,returncode=-15)
        process.communicate.side_effect=[subprocess.TimeoutExpired('gradle',240), (b'partial synthetic-password output',None)]
        with (mock.patch.object(gate.subprocess,'Popen',return_value=process) as start,mock.patch.object(gate.os,'killpg') as kill,
              mock.patch.dict(os.environ,{'DA_CALLER_KEYSTORE_PASSWORD':'synthetic-password'}),self.assertRaises(gate.SigningError)):
            gate.gradle_candidate(self.root,self.root)
        self.assertTrue(start.call_args.kwargs['start_new_session']);kill.assert_called_once_with(123456,signal.SIGTERM)
        log=(self.root/'candidate-build-redacted.log').read_text();self.assertIn('partial',log);self.assertNotIn('synthetic-password',log)

    def test_candidate_worktree_is_version_only_and_original_apk_key_source_stay_untouched(self):
        for outcome in ('pass','build-failure','extra-source-change'):
            folder=self.root/outcome;folder.mkdir();checkout=folder/'baseline-source';(checkout/'app').mkdir(parents=True)
            original=(ROOT/'app/build.gradle').read_text();(checkout/'app/build.gradle').write_text(original)
            baseline=checkout/'app/baseline.apk';baseline.write_bytes(b'SYNTHETIC BASELINE')
            private=folder/'private';private.mkdir();store=private/gate.STORE_NAME;store.write_bytes(b'SYNTHETIC NOT A KEY')
            scratch=folder/'scratch';scratch.mkdir();output=folder/'output';output.mkdir();calls=[];created=[]
            def command(args,**kwargs):
                calls.append(args)
                if args[:3]==['git','worktree','add']:
                    candidate=Path(args[4]);created.append(candidate);(candidate/'app').mkdir(parents=True);(candidate/'app/build.gradle').write_text(original);return b''
                if args[:3]==['git','diff','--name-only']:return b'app/build.gradle\nother-tracked-file\n' if outcome=='extra-source-change' else b'app/build.gradle\n'
                if args[:3]==['git','worktree','remove']:
                    import shutil
                    shutil.rmtree(Path(args[-1]));return b''
                self.fail('Unexpected worktree tool: '+repr(args))
            def build(candidate,destination):
                if outcome=='build-failure':raise gate.SigningError('Synthetic Gradle failure')
                p=candidate/'app/build/outputs/apk/debug/app-debug.apk';p.parent.mkdir(parents=True);p.write_bytes(b'SYNTHETIC CANDIDATE')
            report=dict(version_code=25,version_name=gate.CANDIDATE_NAME,apk_sha256=hashlib.sha256(b'SYNTHETIC CANDIDATE').hexdigest())
            with (mock.patch.dict(os.environ,{'DA_CALLER_KEYSTORE_PATH':str(store),'RUNNER_TEMP':str(scratch)}),
                  mock.patch.object(gate,'identity',return_value={'certificate_sha256':gate.signing.CERTIFICATE}) as identity,
                  mock.patch.object(gate,'run',side_effect=command),mock.patch.object(gate,'gradle_candidate',side_effect=build),
                  mock.patch.object(gate.signing,'context',return_value={}),mock.patch.object(gate.signing,'verify_apk',return_value=report)):
                if outcome=='pass':self.assertEqual(report,gate.build_candidate(checkout,output,{'source_sha':'1'*40},'apksigner','aapt'))
                else:
                    with self.assertRaises(gate.SigningError):gate.build_candidate(checkout,output,{'source_sha':'1'*40},'apksigner','aapt')
            identity.assert_called_once_with(private,gate.signing.CERTIFICATE)
            self.assertEqual(original,(checkout/'app/build.gradle').read_text());self.assertEqual(b'SYNTHETIC BASELINE',baseline.read_bytes())
            self.assertEqual(b'SYNTHETIC NOT A KEY',store.read_bytes());self.assertFalse(created[0].exists());self.assertTrue(any(c[:3]==['git','worktree','remove'] for c in calls))

    def test_interrupted_candidate_stops_owned_gradle_before_worktree_cleanup(self):
        process=mock.Mock(pid=123457,returncode=-15);process.communicate.side_effect=[KeyboardInterrupt(),(b'cancelled build',None)]
        with mock.patch.object(gate.subprocess,'Popen',return_value=process),mock.patch.object(gate.os,'killpg') as kill,self.assertRaises(KeyboardInterrupt):
            gate.gradle_candidate(self.root,self.root)
        kill.assert_called_once_with(123457,signal.SIGTERM)
        self.assertIn('cancelled build',(self.root/'candidate-build-redacted.log').read_text())

    def test_missing_existing_key_stops_before_a_worktree_or_candidate_build(self):
        with mock.patch.dict(os.environ,{'DA_CALLER_KEYSTORE_PATH':''}),mock.patch.object(gate,'run') as command,self.assertRaises(gate.SigningError):
            gate.build_candidate(ROOT,self.root,{'source_sha':'1'*40},'unused','unused')
        command.assert_not_called()

    def test_real_upgrade_orchestration_cleans_fixture_after_install_and_verify_failures(self):
        # Mocked control flow only: these bytes are deliberately NOT Android APKs.
        for outcome in ('pass','seed-failure','install-failure','changed-state','cleanup-failure','missing-journal'):
            folder=self.root/outcome;folder.mkdir();apk=folder/'baseline.apk';apk.write_bytes(b'SYNTHETIC BASELINE')
            digest=gate.digest(apk);baseline=dict(source_sha='1'*40,app_tree='2'*40,apk_sha256=digest,version_name='0.15.0',version_code=24)
            out=folder/'evidence';calls=[]
            class Device:
                serial='emulator-5554'
                def installed_bytes(self,path):path.write_bytes(b'SYNTHETIC BASELINE' if path.name=='installed-baseline.apk' else b'SYNTHETIC CANDIDATE')
                def adb(self,*args,**kwargs):calls.append(args);return b''
                def install_candidate(self,path,output):
                    calls.append(('install','-r'))
                    if outcome=='install-failure':raise gate.SigningError('Synthetic install failure')
                def phase(self,phase,nonce,output,journal_sha=None):
                    calls.append((phase,journal_sha))
                    if outcome=='seed-failure' and phase=='seed':raise gate.SigningError('Synthetic seed failure')
                    if outcome=='cleanup-failure' and phase=='cleanup':raise gate.SigningError('Synthetic cleanup failure')
                    value=proof(phase)
                    if outcome=='changed-state' and phase=='verify':value['state']['raw_contact_id']=99
                    if outcome=='missing-journal' and phase=='cleanup':value={'fixture_absent':True}
                    return value
            def candidate(root,output,*args):
                path=output/'upgrade-test-only.apk';path.write_bytes(b'SYNTHETIC CANDIDATE');return dict(apk_sha256=gate.digest(path))
            with mock.patch.object(gate.signing,'context',return_value=baseline),mock.patch.object(gate.signing,'read_json',return_value={}),mock.patch.object(gate.signing,'verify_apk',return_value=baseline),mock.patch.object(gate,'run',return_value=b''),mock.patch.object(gate,'native_preflight'),mock.patch.object(gate,'Emulator',Device),mock.patch.object(gate,'build_candidate',side_effect=candidate),mock.patch.object(gate.uuid,'uuid4',return_value=mock.Mock(hex=NONCE)):
                if outcome=='pass':gate.execute(apk,folder/'unused.json',out,'unused','unused')
                else:
                    with self.assertRaises(gate.SigningError):gate.execute(apk,folder/'unused.json',out,'unused','unused')
            result=json.loads((out/'upgrade-verification.json').read_text())
            self.assertEqual(outcome=='pass',result['passed']);self.assertFalse(result['publication_allowed']);self.assertTrue(result['baseline_bytes_unchanged'])
            self.assertTrue(any(c[0]=='cleanup' for c in calls));self.assertEqual(b'SYNTHETIC BASELINE',apk.read_bytes())
            if outcome!='seed-failure':self.assertIn(('cleanup','b2'*32),calls)


if __name__=='__main__':unittest.main()
