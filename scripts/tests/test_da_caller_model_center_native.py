"""Synthetic protocol/PNG fixtures only; never native execution or model inference."""
import copy
import hashlib
import importlib.util
import json
from pathlib import Path
import struct
import subprocess
import tempfile
import unittest
from unittest import mock
import zlib

ROOT=Path(__file__).resolve().parents[2]
spec=importlib.util.spec_from_file_location('model_center_gate',ROOT/'scripts/verify-model-center-native.py')
gate=importlib.util.module_from_spec(spec);spec.loader.exec_module(gate)
NONCE='0123456789abcdef0123456789abcdef'


def record():
    return dict(phase='inspect',nonce=NONCE,emulator_only=True,api=33,hardware='ranchu',airplane_mode_on=1,wifi_on=0,
                passed=True,fixture_cleanup_verified=True,original_preferences_restored=True,owned_fixture_generations_removed=True,owned_fixture_generation_count=3,model_import_verified=False,inference_verified=False,manual_documents_ui_verified=False,
                picker_method='Actual ACTION_OPEN_DOCUMENT launch intercepted to return a test-only provider URI; no manual DocumentsUI or real model import claim',
                installed=dict(package=gate.PACKAGE,certificate_sha256=gate.signing.CERTIFICATE,version_code=24,version_name='0.15.0',uid=10042),
                checks=dict.fromkeys(gate.CHECKS,True),palettes={key:dict(font_scale=1.3,layout_direction=0 if key.endswith('-en') else 1,
                    navigation_color='fff6f0e8' if key.startswith('light-') else 'ff241a17' if key.startswith('dark-') else 'ff000000') for key in gate.PALETTES},
                frames={name:dict(sha256=f'{index:064x}',capture='UiAutomation.takeScreenshot',width=480,height=854) for index,name in enumerate(sorted(gate.FRAMES))})


def raw(value):return ('INSTRUMENTATION_RESULT: da_model_center_json='+json.dumps(value)+'\nINSTRUMENTATION_CODE: -1\n').encode()


def png(salt):
    def chunk(kind,data):return struct.pack('>I',len(data))+kind+data+struct.pack('>I',zlib.crc32(kind+data)&0xffffffff)
    pattern=bytes(range(256))*7
    rows=b''.join(b'\0'+bytes([salt])+pattern[y%256:y%256+1439] for y in range(854))
    image=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',480,854,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(rows))+chunk(b'IEND',b'')
    assert len(image)>1000;return image


class ModelCenterContracts(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory(prefix='model-center-contract-');self.addCleanup(self.temp.cleanup);self.root=Path(self.temp.name)

    def test_actual_single_record_and_emulator_baseline_identity_are_required(self):
        value=record();self.assertEqual(value,gate.native_result(raw(value),NONCE))
        corrupt=[b'',raw(value)+b'trailing status\n',raw(value)+b'INSTRUMENTATION_CODE: -1\n',raw(value).replace(b'CODE: -1',b'CODE: 0'),
                 b'INSTRUMENTATION_FAILED: synthetic failure\n'+raw(value),b'INSTRUMENTATION_STATUS_CODE: 0\n'+raw(value),
                 b'INSTRUMENTATION_RESULT: da_model_center_error=AssertionError\n'+raw(value),raw(value).replace(b'"passed": true',b'"passed": true,"passed":false')]
        for data in corrupt:
            with self.subTest(raw=data[:60]),self.assertRaises((ValueError,gate.signing.SigningError)):gate.native_result(data,NONCE)
        for field,bad in [('phase','other'),('nonce','a'*32),('api',True),('hardware','real phone'),('airplane_mode_on',True),('wifi_on',1),('passed',False),('fixture_cleanup_verified',False)]:
            changed=copy.deepcopy(value);changed[field]=bad
            with self.subTest(field=field),self.assertRaises(ValueError):gate.native_result(raw(changed),NONCE)
        for field,bad in [('package','wrong'),('certificate_sha256','ff'*32),('uid',True),('uid',100042),('version_code',25),('version_name','0.16.0')]:
            changed=copy.deepcopy(value);changed['installed'][field]=bad
            with self.subTest(installed=field),self.assertRaises(ValueError):gate.native_result(raw(changed),NONCE)

    def test_partial_checks_fake_readiness_reused_frames_and_wrong_native_palette_are_rejected(self):
        for field in ('model_import_verified','inference_verified','manual_documents_ui_verified'):
            for bad in (True,None,0):
                value=record();value[field]=bad
                with self.subTest(field=field,bad=bad),self.assertRaises(ValueError):gate.native_result(raw(value),NONCE)
        for key in gate.CHECKS:
            value=record();value['checks'][key]=1
            with self.subTest(check=key),self.assertRaises(ValueError):gate.native_result(raw(value),NONCE)
        value=record();value['frames'].pop(next(iter(value['frames'])))
        with self.assertRaises(ValueError):gate.native_result(raw(value),NONCE)
        value=record()
        for row in value['frames'].values():row['sha256']='ab'*32
        with self.assertRaises(ValueError):gate.native_result(raw(value),NONCE)
        for key in gate.PALETTES:
            for field,bad in [('font_scale',1.0),('font_scale',True),('layout_direction',True),('navigation_color','ffffffff')]:
                value=record();value['palettes'][key][field]=bad
                with self.subTest(palette=key,field=field),self.assertRaises(ValueError):gate.native_result(raw(value),NONCE)

    def test_selection_cleanup_alone_cannot_prove_replaced_generation_removal(self):
        for field,bad in [('owned_fixture_generations_removed',False),('owned_fixture_generations_removed',1),
                          ('owned_fixture_generation_count',2),('owned_fixture_generation_count',True),('owned_fixture_generation_count',4)]:
            value=record();value[field]=bad
            with self.subTest(field=field,bad=bad),self.assertRaises(ValueError):gate.native_result(raw(value),NONCE)
        for field in ('owned_fixture_generations_removed','owned_fixture_generation_count'):
            value=record();del value[field]
            with self.subTest(missing=field),self.assertRaises(ValueError):gate.native_result(raw(value),NONCE)

    def fixture(self):
        out=self.root/'proof';out.mkdir();(out/'png').mkdir();value=record()
        for index,name in enumerate(sorted(gate.FRAMES)):
            data=png(index);(out/'png'/name).write_bytes(data);value['frames'][name]['sha256']=hashlib.sha256(data).hexdigest()
        (out/'instrumentation.txt').write_bytes(raw(value))
        before=dict(airplane_mode_on='0',wifi_on='1',font_scale='1.0')
        (out/'host-phase.json').write_text(json.dumps(dict(emulator_only=True,serial='emulator-5554',nonce=NONCE,before=before,state_restored=True,restore_command_errors=[],airplane_control_method='cmd connectivity airplane-mode')))
        for label,values in [('before',before),('during',dict(airplane_mode_on='1',wifi_on='0',font_scale='1.3')),('restored',before)]:
            for key,text in values.items():(out/f'state-{label}-{key}.txt').write_text(text+'\n')
            name='state-'+label+'-connectivity'
            (out/(name+'.command.json')).write_text(json.dumps(dict(args=list(gate.AIRPLANE),returncode=0,timeout=False)))
            (out/(name+'.stdout.txt')).write_text(('enabled' if values['airplane_mode_on']=='1' else 'disabled')+'\n');(out/(name+'.stderr.txt')).write_bytes(b'')
        for name,args in gate.controls(before).items():
            (out/(name+'.command.json')).write_text(json.dumps(dict(args=list(args),returncode=0,timeout=False)))
            (out/(name+'.stdout.txt')).write_bytes(b'');(out/(name+'.stderr.txt')).write_bytes(b'')
        return out,value

    def test_success_flags_cannot_replace_actual_control_status_outputs_or_service_mode(self):
        out,_=self.fixture();prior=dict(source_sha='source-fixture',app_tree='app-fixture');p=out/'set-airplane.command.json';original=p.read_bytes();base=json.loads(original)
        with mock.patch.object(gate,'legacy',return_value=(None,prior)):
            for field,bad in [('args',['shell','am','broadcast']),('returncode',255),('returncode',False),('timeout',True),('timeout',0)]:
                value=copy.deepcopy(base);value[field]=bad;p.write_text(json.dumps(value))
                with self.subTest(field=field,bad=bad),self.assertRaises(ValueError):gate.verify(self.root,out)
            p.write_bytes(original);p=out/'restore-airplane.stderr.txt';p.unlink()
            with self.assertRaises(FileNotFoundError):gate.verify(self.root,out)
            p.write_bytes(b'');(out/'state-during-connectivity.stdout.txt').write_text('disabled\n')
            with self.assertRaises(ValueError):gate.verify(self.root,out)

    def test_complete_png_bytes_and_raw_state_are_rechecked_not_only_boolean_report(self):
        out,value=self.fixture();prior=dict(source_sha='source-fixture',app_tree='app-fixture')
        with mock.patch.object(gate,'legacy',return_value=(None,prior)):
            result=gate.verify(self.root,out);self.assertEqual(18,result['actual_model_center_pngs']);self.assertFalse(result['inference_verified']);self.assertTrue(result['original_nine_gates_preserved'])
            (out/'state-restored-airplane_mode_on.txt').write_text('1\n')
            with self.assertRaises(ValueError):gate.verify(self.root,out)
            (out/'state-restored-airplane_mode_on.txt').write_text('0\n');name=next(iter(gate.FRAMES));p=out/'png'/name;data=p.read_bytes();p.write_bytes(data[:-2]+b'xx')
            value['frames'][name]['sha256']=hashlib.sha256(p.read_bytes()).hexdigest();(out/'instrumentation.txt').write_bytes(raw(value))
            with self.assertRaises((ValueError,RuntimeError,AssertionError)):gate.verify(self.root,out)

    def test_unmodified_nine_gate_failure_stops_before_any_device_access(self):
        with mock.patch.object(gate,'legacy',side_effect=ValueError('Original gate failed')),mock.patch.object(gate.subprocess,'run') as command:
            with self.assertRaises(ValueError):gate.run_phase(self.root,self.root/'phase')
            command.assert_not_called()

    def test_instrumentation_failure_plus_pull_timeout_still_restores_all_states_and_raw_bytes(self):
        state=dict(airplane_mode_on='0',wifi_on='1',font_scale='1.0');initial=state.copy();calls=[];transient_wifi=[False]
        failure=b'INSTRUMENTATION_RESULT: da_model_center_error=AssertionError\nINSTRUMENTATION_CODE: 0\n'
        def command(args,**kwargs):
            calls.append(args)
            if args==['adb','get-serialno']:return subprocess.CompletedProcess(args,0,b'emulator-5554\n',b'')
            tail=args[3:];data=b''
            if tail[:2]==['shell','getprop']:data=b'1\n' if tail[-1]=='ro.kernel.qemu' else b'33\n'
            elif tail[:3]==['shell','settings','get']:
                if tail[-1]=='wifi_on' and transient_wifi[0]:data=b'3\n';transient_wifi[0]=False
                else:data=(state[tail[-1]]+'\n').encode()
            elif tail[:3]==['shell','settings','put']:state[tail[-2]]=tail[-1]
            elif tuple(tail[:4])==gate.AIRPLANE:
                if len(tail)==4:data=('enabled\n' if state['airplane_mode_on']=='1' else 'disabled\n').encode()
                else:state['airplane_mode_on']='1' if tail[-1]=='enable' else '0'
            elif tail[:3]==['shell','svc','wifi']:state['wifi_on']='1' if tail[-1]=='enable' else '0';transient_wifi[0]=tail[-1]=='disable'
            elif tail[:3]==['shell','am','instrument']:data=failure
            elif tail[0]=='pull':raise subprocess.TimeoutExpired(args,30,output=b'partial native pull',stderr=b'partial error')
            return subprocess.CompletedProcess(args,0,data,b'')
        out=self.root/'phase'
        with mock.patch.object(gate,'legacy'),mock.patch.object(gate.subprocess,'run',side_effect=command):
            with self.assertRaises(ValueError):gate.run_phase(self.root,out)
        self.assertEqual(initial,state);self.assertEqual(failure,(out/'instrumentation.txt').read_bytes());self.assertEqual(b'partial native pull',(out/'pull.stdout.txt').read_bytes());self.assertEqual(b'partial error',(out/'pull.stderr.txt').read_bytes())
        report=json.loads((out/'host-phase.json').read_text());self.assertTrue(report['state_restored']);self.assertEqual([],report['restore_command_errors']);self.assertEqual('TimeoutExpired',report['pull_failure'])
        self.assertEqual('0\n',(out/'state-during-wifi_on.txt').read_text())

    def test_failed_airplane_setup_retains_partial_output_and_attempts_every_restore_without_fallback(self):
        for timeout in (False,True):
            state=dict(airplane_mode_on='0',wifi_on='1',font_scale='1.0');calls=[];out=self.root/('timeout' if timeout else 'nonzero')
            def command(args,**kwargs):
                calls.append(args);data=b''
                if args==['adb','get-serialno']:data=b'emulator-5554\n'
                else:
                    tail=args[3:]
                    if tail[:2]==['shell','getprop']:data=b'1\n' if tail[-1]=='ro.kernel.qemu' else b'33\n'
                    elif tail[:3]==['shell','settings','get']:data=(state[tail[-1]]+'\n').encode()
                    elif tuple(tail[:4])==gate.AIRPLANE:
                        if len(tail)==4:data=b'disabled\n'
                        elif tail[-1]=='enable':
                            if timeout:raise subprocess.TimeoutExpired(args,30,output=b'partial setup',stderr=b'setup timeout')
                            return subprocess.CompletedProcess(args,255,b'partial setup',b'setup denied')
                    elif tail[0]=='pull':return subprocess.CompletedProcess(args,1,b'',b'no native phase')
                return subprocess.CompletedProcess(args,0,data,b'')
            with mock.patch.object(gate,'legacy'),mock.patch.object(gate.subprocess,'run',side_effect=command):
                with self.assertRaises(subprocess.TimeoutExpired if timeout else subprocess.CalledProcessError):gate.run_phase(self.root,out)
            self.assertEqual(b'partial setup',(out/'set-airplane.stdout.txt').read_bytes())
            self.assertEqual(b'setup timeout' if timeout else b'setup denied',(out/'set-airplane.stderr.txt').read_bytes())
            self.assertEqual(timeout,json.loads((out/'set-airplane.command.json').read_text())['timeout'])
            self.assertTrue(json.loads((out/'host-phase.json').read_text())['state_restored'])
            for label in ('restore-force-stop','restore-airplane','restore-wifi','restore-font'):self.assertTrue((out/(label+'.command.json')).is_file())
            self.assertFalse(any('broadcast'in args or ('put'in args and 'airplane_mode_on'in args) or 'instrument'in args for args in calls))

    def test_restore_command_error_fails_even_when_final_raw_state_matches_and_other_restores_run(self):
        state=dict(airplane_mode_on='0',wifi_on='1',font_scale='1.0');initial=state.copy();out=self.root/'restore-error'
        def command(args,**kwargs):
            data=b''
            if args==['adb','get-serialno']:data=b'emulator-5554\n'
            else:
                tail=args[3:]
                if tail[:2]==['shell','getprop']:data=b'1\n' if tail[-1]=='ro.kernel.qemu' else b'33\n'
                elif tail[:3]==['shell','settings','get']:data=(state[tail[-1]]+'\n').encode()
                elif tail[:3]==['shell','settings','put']:state[tail[-2]]=tail[-1]
                elif tuple(tail[:4])==gate.AIRPLANE:
                    if len(tail)==4:data=('enabled\n' if state['airplane_mode_on']=='1' else 'disabled\n').encode()
                    else:
                        state['airplane_mode_on']='1' if tail[-1]=='enable' else '0'
                        if tail[-1]=='disable':return subprocess.CompletedProcess(args,255,b'restored setting',b'restore command failed')
                elif tail[:3]==['shell','svc','wifi']:state['wifi_on']='1' if tail[-1]=='enable' else '0'
                elif tail[:3]==['shell','am','instrument']:data=b'INSTRUMENTATION_FAILED: explicit fixture failure\n'
                elif tail[0]=='pull':return subprocess.CompletedProcess(args,1,b'',b'no captures')
            return subprocess.CompletedProcess(args,0,data,b'')
        with mock.patch.object(gate,'legacy'),mock.patch.object(gate.subprocess,'run',side_effect=command):
            with self.assertRaises(ValueError):gate.run_phase(self.root,out)
        self.assertEqual(initial,state);report=json.loads((out/'host-phase.json').read_text());self.assertFalse(report['state_restored']);self.assertEqual(['CalledProcessError'],report['restore_command_errors'])
        self.assertEqual(b'restore command failed',(out/'restore-airplane.stderr.txt').read_bytes());self.assertTrue((out/'restore-font.command.json').is_file())

    def test_original_airplane_enabled_wifi_disabled_and_unset_font_are_restored_exactly(self):
        state=dict(airplane_mode_on='1',wifi_on='0',font_scale='null');initial=state.copy();out=self.root/'already-airplane'
        def command(args,**kwargs):
            data=b''
            if args==['adb','get-serialno']:data=b'emulator-5554\n'
            else:
                tail=args[3:]
                if tail[:2]==['shell','getprop']:data=b'1\n' if tail[-1]=='ro.kernel.qemu' else b'33\n'
                elif tail[:3]==['shell','settings','get']:data=(state[tail[-1]]+'\n').encode()
                elif tail[:3]==['shell','settings','put']:state[tail[-2]]=tail[-1]
                elif tail[:3]==['shell','settings','delete']:state[tail[-1]]='null'
                elif tuple(tail[:4])==gate.AIRPLANE:
                    if len(tail)==4:data=b'enabled\n'
                    else:state['airplane_mode_on']='1' if tail[-1]=='enable' else '0'
                elif tail[:3]==['shell','svc','wifi']:state['wifi_on']='1' if tail[-1]=='enable' else '0'
                elif tail[:3]==['shell','am','instrument']:data=b'INSTRUMENTATION_FAILED: explicit fixture failure\n'
                elif tail[0]=='pull':return subprocess.CompletedProcess(args,1,b'',b'no captures')
            return subprocess.CompletedProcess(args,0,data,b'')
        with mock.patch.object(gate,'legacy'),mock.patch.object(gate.subprocess,'run',side_effect=command):
            with self.assertRaises(ValueError):gate.run_phase(self.root,out)
        self.assertEqual(initial,state);self.assertTrue(json.loads((out/'host-phase.json').read_text())['state_restored'])
        self.assertEqual(['shell','settings','delete','system','font_scale'],json.loads((out/'restore-font.command.json').read_text())['args'])

    def test_invalid_raw_state_is_saved_before_parsing_and_never_mutated(self):
        def command(args,**kwargs):
            if args==['adb','get-serialno']:data=b'emulator-5554\n'
            elif args[-1]=='ro.kernel.qemu':data=b'1\n'
            elif args[-1]=='ro.build.version.sdk':data=b'33\n'
            else:data=b'0\n1\n'
            return subprocess.CompletedProcess(args,0,data,b'')
        out=self.root/'phase'
        with mock.patch.object(gate,'legacy'),mock.patch.object(gate.subprocess,'run',side_effect=command) as run:
            with self.assertRaises(ValueError):gate.run_phase(self.root,out)
        self.assertEqual(b'0\n1\n',(out/'state-before-airplane_mode_on.txt').read_bytes());self.assertFalse(any('put' in c.args[0] for c in run.call_args_list))


if __name__=='__main__':unittest.main()
