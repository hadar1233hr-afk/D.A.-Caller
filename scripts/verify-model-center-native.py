#!/usr/bin/env python3
"""Additive model-center proof; replay all nine existing gates unchanged first.

Native picker intent is intercepted to select an actual local fixture provider.
This proves no real model import, manual DocumentsUI flow or inference.
"""
import argparse
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import time
import uuid

ROOT=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'scripts'))
import da_caller_baseline_signing as signing

PACKAGE='com.dacaller.app'
RUNNER='com.dacaller.app.test/com.dacaller.app.UpgradeFixtureInstrumentation'
PALETTES={f'{palette}-{language}' for palette in ('light','dark','amoled') for language in ('en','he')}
FRAMES={f'models-empty-{palette}-{part}.png' for palette in PALETTES for part in ('top','bottom')}|{
    'models-inspected-bytes.png','models-prefix-only.png','models-empty-file.png',
    'models-delete-confirmation.png','models-delete-stale.png','models-delete-finished.png'}
CHECKS={f'palette_{palette}' for palette in PALETTES}|{
    'actual_descriptor_bytes_metadata_ignored','prefix_is_not_model_validation','empty_file_no_partial_hash',
    'non_content_rejected_no_models_stored','delete_cancel_preserves_selection','stale_confirmation_rejected',
    'scoped_delete_other_slot_and_private_sentinel_preserved'}
STATE={'airplane_mode_on':('global','[01]'),'wifi_on':('global','[01]'),'font_scale':('system',r'(?:null|[0-9]+(?:\.[0-9]+)?)')}
AIRPLANE=('shell','cmd','connectivity','airplane-mode')


def controls(before):
    return {'set-airplane':(*AIRPLANE,'enable'),'set-wifi':('shell','svc','wifi','disable'),
            'set-font':('shell','settings','put','system','font_scale','1.3'),'set-force-stop':('shell','am','force-stop',PACKAGE),
            'restore-force-stop':('shell','am','force-stop',PACKAGE),
            'restore-airplane':(*AIRPLANE,'enable' if before['airplane_mode_on']=='1' else 'disable'),
            'restore-wifi':('shell','svc','wifi','enable' if before['wifi_on']=='1' else 'disable'),
            'restore-font':('shell','settings','delete','system','font_scale') if before['font_scale']=='null' else ('shell','settings','put','system','font_scale',before['font_scale'])}


def require(value,message):
    if not value:raise ValueError(message)


def digest(path):return hashlib.sha256(path.read_bytes()).hexdigest()


def native_result(raw,nonce):
    text=raw.decode('utf-8')
    require(not re.search(r'INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|Process crashed|shortMsg=|da_model_center_error=',text),'Actual model-center instrumentation failed')
    require(not re.search(r'(?m)^INSTRUMENTATION_STATUS(?:_CODE)?:',text),'No synthesized/contradictory test-case statuses allowed')
    lines=[line.strip() for line in text.splitlines() if line.strip()]
    require(lines and lines[-1]=='INSTRUMENTATION_CODE: -1' and sum(l.startswith('INSTRUMENTATION_CODE:') for l in lines)==1,'Exactly one actual successful native completion required')
    values=[line.split('=',1)[1] for line in lines if line.startswith('INSTRUMENTATION_RESULT: da_model_center_json=')]
    require(len(values)==1,'Exactly one actual model-center record required')
    value=json.loads(values[0],object_pairs_hook=signing.strict_pairs)
    require(value.get('phase')=='inspect' and value.get('nonce')==nonce and re.fullmatch('[a-f0-9]{32}',nonce),'Native phase/nonce differs')
    for flag in ('passed','emulator_only','fixture_cleanup_verified','original_preferences_restored','owned_fixture_generations_removed'):require(value.get(flag) is True,'Actual native invariant missing: '+flag)
    require(type(value.get('owned_fixture_generation_count')) is int and value['owned_fixture_generation_count']==3,'All three actual fixture generations must be removed, including the replaced one')
    for flag in ('model_import_verified','inference_verified','manual_documents_ui_verified'):require(value.get(flag) is False,'Do not inflate native file inspection into '+flag)
    require(type(value.get('airplane_mode_on')) is int and value['airplane_mode_on']==1 and type(value.get('wifi_on')) is int and value['wifi_on']==0,'Native airplane/Wi-Fi observations differ')
    require(value.get('picker_method')=='Actual ACTION_OPEN_DOCUMENT launch intercepted to return a test-only provider URI; no manual DocumentsUI or real model import claim','Picker evidence scope must be explicit')
    require(type(value.get('api')) is int and value['api']==33 and value.get('hardware') in ('ranchu','goldfish'),'Native API33 emulator identity required')
    palettes=value.get('palettes',{});require(type(palettes) is dict and set(palettes)==PALETTES,'Actual six-palette observations required')
    for key,row in palettes.items():
        color='fff6f0e8' if key.startswith('light-') else 'ff241a17' if key.startswith('dark-') else 'ff000000'
        require(type(row) is dict and type(row.get('font_scale')) in (int,float) and abs(row['font_scale']-1.3)<.01,'Actual native large font observation required')
        require(type(row.get('layout_direction')) is int and row['layout_direction']==(0 if key.endswith('-en') else 1) and row.get('navigation_color')==color,'Actual native RTL/palette observations differ')
    installed=value.get('installed',{})
    require(installed.get('package')==PACKAGE and installed.get('certificate_sha256')==signing.CERTIFICATE and type(installed.get('version_code')) is int and installed['version_code']==24 and installed.get('version_name')=='0.15.0','Actual native package/baseline/permanent signer differs')
    require(type(installed.get('uid')) is int and 10000<=installed['uid']<100000,'Actual User0 application UID required')
    checks=value.get('checks',{});require(type(checks) is dict and set(checks)==CHECKS and all(v is True for v in checks.values()),'All separate native inspection/UI/storage checks must pass')
    frames=value.get('frames',{});require(type(frames) is dict and set(frames)==FRAMES,'Exactly18 actual model-center captures required')
    for name,row in frames.items():
        require(type(row) is dict and set(row)=={'sha256','capture','width','height'} and re.fullmatch('[a-f0-9]{64}',row.get('sha256','')),'Invalid native PNG identity')
        require(row['capture']=='UiAutomation.takeScreenshot' and type(row['width']) is int and type(row['height']) is int and (row['width'],row['height'])==(480,854),'Actual compositor capture/geometry required')
    require(len({row['sha256'] for row in frames.values()})==18,'Distinct native palette/state captures must not reuse one frame')
    return value


def legacy(root):
    spec=importlib.util.spec_from_file_location('model_center_legacy',ROOT/'scripts/verify-local-assistant-native.py')
    gate=importlib.util.module_from_spec(spec);spec.loader.exec_module(gate)
    original=gate.load(gate.one(root/'ui-assistant-snapshots','assistant-verification.json'))
    require(gate.verify(root/'ui-snapshots',root/'ui-modern-snapshots',root/'ui-assistant-snapshots',root/'outputs/androidTest-results')==original,'All original44/denied/restoration/nine gates must remain exact')
    return gate,original


def verify(root,output):
    gate,prior=legacy(root);host=json.loads((output/'host-phase.json').read_text(),object_pairs_hook=signing.strict_pairs)
    require(host.get('state_restored') is True and type(host.get('nonce')) is str and host.get('emulator_only') is True and re.fullmatch('emulator-[0-9]+',host.get('serial','')),'Actual host restoration/emulator identity required')
    require(host.get('restore_command_errors')==[] and 'restore_failure' not in host and 'pull_failure' not in host,'Host cleanup or actual capture pull failed')
    nonce=host['nonce'];value=native_result((output/'instrumentation.txt').read_bytes(),nonce)
    before=host.get('before');require(type(before) is dict and set(before)==set(STATE),'Actual host initial state missing')
    require(host.get('airplane_control_method')=='cmd connectivity airplane-mode','Supported system-service airplane control required')
    commands={}
    for label,expected in [('before',before),('during',dict(airplane_mode_on='1',wifi_on='0',font_scale='1.3')),('restored',before)]:
        actual={}
        for key,(_,pattern) in STATE.items():
            raw=(output/f'state-{label}-{key}.txt').read_text().strip();require(re.fullmatch(pattern,raw),'Raw state must be singular/valid');actual[key]=raw
        require(actual==expected,'Raw host airplane/Wi-Fi/font observations do not prove exact '+label)
        mode=(output/f'state-{label}-connectivity.stdout.txt').read_text().strip()
        require(mode==('enabled' if actual['airplane_mode_on']=='1' else 'disabled'),'Actual connectivity-service airplane observation differs')
        commands['state-'+label+'-connectivity']=AIRPLANE
    commands.update(controls(before));command_hashes={}
    for label,args in commands.items():
        path=output/(label+'.command.json');command_record=json.loads(path.read_text(),object_pairs_hook=signing.strict_pairs)
        require(command_record.get('args')==list(args) and type(command_record.get('returncode')) is int and command_record['returncode']==0 and command_record.get('timeout') is False,'Actual device command failed, timed out or differs: '+label)
        for suffix in ('.command.json','.stdout.txt','.stderr.txt'):
            path=output/(label+suffix);command_hashes[path.name]=digest(path)
    images=list((output/'png').rglob('*.png'));require(len(images)==len(FRAMES) and {p.name for p in images}==FRAMES,'Exactly18 pulled native PNGs required')
    spec=importlib.util.spec_from_file_location('model_center_png',ROOT/'scripts/verify-modern-features-native.py');modern=importlib.util.module_from_spec(spec);spec.loader.exec_module(modern)
    for path in images:
        require(digest(path)==value['frames'][path.name]['sha256'],'Pulled actual PNG differs from native record')
        modern.png(path.read_bytes(),path.name)  # Original strict480x854 PNG/CRC/stream verifier.
    return dict(source_sha=prior['source_sha'],app_tree=prior['app_tree'],workflow_run_id=os.environ.get('GITHUB_RUN_ID'),
                native_main_cases=44,original_nine_gates_preserved=True,actual_model_center_checks=len(CHECKS),actual_model_center_pngs=18,
                total_automatic_pngs=300,actual_restarted_model_center_phase=True,airplane_and_wifi_restored=True,
                native_raw_sha256=digest(output/'instrumentation.txt'),host_phase_sha256=digest(output/'host-phase.json'),
                control_command_sha256=command_hashes,airplane_control_method='cmd connectivity airplane-mode',
                frames_sha256={p.name:digest(p) for p in sorted(images)},manual_documents_ui_verified=False,model_import_verified=False,
                inference_verified=False,full_visual_review=False,publication_allowed=False)


def run_phase(root,output):
    legacy(root);output.mkdir(parents=True,exist_ok=False)
    def run(args,check=True,timeout=30):return subprocess.run(args,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=timeout,check=check)
    serial=run(['adb','get-serialno']).stdout.decode().strip();require(re.fullmatch('emulator-[0-9]+',serial),'Disposable emulator serial required')
    def adb(*args,**kwargs):return run(['adb','-s',serial,*args],**kwargs)
    require(adb('shell','getprop','ro.kernel.qemu').stdout.strip()==b'1' and adb('shell','getprop','ro.build.version.sdk').stdout.strip()==b'33','Refuse real/nonAPI33 device')
    def recorded(label,*args):
        # Persist verbatim output/status before checking any command result.
        # These fixed emulator-control arguments contain no user data/secrets.
        try:
            result=adb(*args,check=False)
            (output/(label+'.stdout.txt')).write_bytes(result.stdout);(output/(label+'.stderr.txt')).write_bytes(result.stderr)
            (output/(label+'.command.json')).write_text(json.dumps(dict(args=list(args),returncode=result.returncode,timeout=False))+'\n')
        except subprocess.TimeoutExpired as error:
            (output/(label+'.stdout.txt')).write_bytes(error.output or b'');(output/(label+'.stderr.txt')).write_bytes(error.stderr or b'')
            (output/(label+'.command.json')).write_text(json.dumps(dict(args=list(args),returncode=None,timeout=True))+'\n');raise
        result.check_returncode();return result
    def snapshot(label):
        result={}
        for key,(namespace,pattern) in STATE.items():
            raw=adb('shell','settings','get',namespace,key).stdout;(output/f'state-{label}-{key}.txt').write_bytes(raw)
            # Android may expose saved/override Wi-Fi states2/3 while the
            # airplane broadcast and explicit svc command settle. Never choose
            # one as the result: both during/restored still require exact targets.
            if key=='wifi_on' and label!='before':pattern='[0-3]'
            text=raw.decode().strip();require(re.fullmatch(pattern,text),'Unexpected actual '+key+'; raw retained');result[key]=text
        mode=recorded('state-'+label+'-connectivity',*AIRPLANE).stdout.decode().strip()
        require(mode==('enabled' if result['airplane_mode_on']=='1' else 'disabled'),'Connectivity-service mode differs; raw retained')
        return result
    before=snapshot('before');nonce=uuid.uuid4().hex;report=dict(emulator_only=True,serial=serial,nonce=nonce,before=before,state_restored=False,airplane_control_method='cmd connectivity airplane-mode')
    commands=controls(before)
    mutated=False;failure=None
    try:
        # ConnectivityService owns both the setting and protected broadcast.
        # Shell must use its supported command, never impersonate the sender.
        mutated=True
        for label in ('set-airplane','set-wifi','set-font'):recorded(label,*commands[label])
        for attempt in range(40):
            during=snapshot('during')
            if during==dict(airplane_mode_on='1',wifi_on='0',font_scale='1.3'):break
            time.sleep(.1)
        require(during==dict(airplane_mode_on='1',wifi_on='0',font_scale='1.3'),'Actual airplane/Wi-Fi/font state did not settle')
        recorded('set-force-stop',*commands['set-force-stop'])
        args=['shell','am','instrument','--user','0','-w','-r','-e','model_center_phase','inspect','-e','model_center_nonce',nonce,RUNNER]
        try:
            result=adb(*args,check=False,timeout=180);(output/'instrumentation.txt').write_bytes(result.stdout);(output/'instrumentation.stderr.txt').write_bytes(result.stderr)
            require(result.returncode==0,'Actual instrumentation command failed');native_result(result.stdout,nonce)
        except subprocess.TimeoutExpired as error:
            (output/'instrumentation.txt').write_bytes(error.output or b'');(output/'instrumentation.stderr.txt').write_bytes(error.stderr or b'');raise
    except BaseException as error:failure=error
    finally:
        try:
            pull=adb('pull',f'/sdcard/Download/DA-CALLER-model-center-snapshots/{nonce}',str(output/'png'),check=False)
            (output/'pull.stdout.txt').write_bytes(pull.stdout);(output/'pull.stderr.txt').write_bytes(pull.stderr)
            require(pull.returncode==0,'Actual native capture pull failed')
        except BaseException as error:
            report['pull_failure']=type(error).__name__
            if isinstance(error,subprocess.TimeoutExpired):
                (output/'pull.stdout.txt').write_bytes(error.output or b'');(output/'pull.stderr.txt').write_bytes(error.stderr or b'')
            if failure is None:failure=error
        finally:
          if mutated:
            try:
                errors=[]
                for label in ('restore-force-stop','restore-airplane','restore-wifi','restore-font'):
                    try:recorded(label,*commands[label])
                    except BaseException as error:errors.append(type(error).__name__)
                for attempt in range(40):
                    restored=snapshot('restored')
                    if restored==before:break
                    time.sleep(.1)
                report['restore_command_errors']=errors
                require(not errors and restored==before,'Exact device-state restoration failed');report['state_restored']=True
            except BaseException as error:
                report['restore_failure']=type(error).__name__
                if failure is None:failure=error
        (output/'host-phase.json').write_text(json.dumps(report,indent=2)+'\n')
    if failure is not None:raise failure
    result=verify(root,output);(output/'model-center-verification.json').write_text(json.dumps(result,indent=2)+'\n')


if __name__=='__main__':
    parser=argparse.ArgumentParser();parser.add_argument('build',type=Path);parser.add_argument('output',type=Path);parser.add_argument('--run-phase',action='store_true');args=parser.parse_args()
    if args.run_phase:run_phase(args.build,args.output)
    else:print(json.dumps(verify(args.build,args.output),indent=2))
