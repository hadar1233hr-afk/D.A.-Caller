"""Host control-flow contracts only; synthetic bytes never establish native PASS."""
import importlib.util
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest import mock

ROOT = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location('retained_install',ROOT/'scripts/verify-native-retained-install.py')
gate = importlib.util.module_from_spec(spec);spec.loader.exec_module(gate)


class RetainedInstallContracts(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory();self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name);self.output = self.root/'evidence'
        self.apks = {p:self.root/(p+'.apk') for p in gate.APKS}
        for package,path in self.apks.items():path.write_bytes(('SYNTHETIC NOT APK '+package).encode())
        self.calls = []
        self.failure = None

    def command(self,args,**kwargs):
        self.calls.append(args)
        raw = b''
        if args == ['adb','get-serialno']:
            raw = b'physical-device\n' if self.failure == 'physical' else b'emulator-5554\n'
        else:
            self.assertEqual(['adb','-s','emulator-5554'],args[:3])
            action = args[3:]
            if action == ['shell','getprop','ro.kernel.qemu']:raw = b'1\n'
            elif action == ['shell','getprop','ro.build.version.sdk']:raw = b'33\n'
            elif action[:3] == ['shell','pm','path']:
                package = action[-1]
                self.assertEqual(['--user','0'],action[3:5])
                raw = ('package:/data/app/test/'+package+'/base.apk\n').encode()
                if self.failure == 'missing':raw = b''
                if self.failure == 'split':raw += b'package:/data/app/test/split.apk\n'
                if self.failure == 'unsafe':raw = b'package:/data/app/bad;command/base.apk\n'
            elif action[0] == 'pull':
                package = action[1].split('/')[-2]
                data = self.apks[package].read_bytes()
                if self.failure == 'different' and package.endswith('.test'):data += b'wrong'
                if self.failure == 'timeout':raise subprocess.TimeoutExpired(args,30,output=b'partial actual command output',stderr=b'timeout diagnostic')
                if self.failure == 'failed':return subprocess.CompletedProcess(args,1,b'failure output',b'pull diagnostic')
                Path(action[2]).write_bytes(data)
                raw = b'1 file pulled\n'
            elif action == ['shell','pm','list','instrumentation',gate.PACKAGE]:
                raw = ('instrumentation:'+gate.RUNNER+' (target='+gate.PACKAGE+')\n').encode()
                if self.failure == 'runner':raw = raw.replace(b'UpgradeFixtureInstrumentation',b'InstrumentationTestRunner')
                if self.failure == 'duplicate':raw += raw
            else:self.fail('Unexpected command: '+repr(args))
        return subprocess.CompletedProcess(args,0,raw,b'')

    def execute(self):
        with mock.patch.object(gate,'APKS',self.apks),mock.patch.object(gate.subprocess,'run',side_effect=self.command):
            return gate.verify(self.output)

    def test_observes_both_exact_apks_and_runner_without_any_mutation(self):
        result = self.execute()
        self.assertTrue(result['passed']);self.assertFalse(result['upgrade_verified'])
        self.assertFalse(result['installation_or_data_mutation']);self.assertFalse(result['publication_allowed'])
        for package,path in self.apks.items():
            self.assertEqual(gate.digest(path),result['unchanged_installed_apks'][package]['sha256'])
        self.assertFalse(any(word in c for c in self.calls for word in ['install','uninstall','clear','grant','revoke']))

    def test_missing_ambiguous_or_unsafe_paths_never_trigger_pull_or_reinstall(self):
        for failure in ['missing','split','unsafe']:
            self.failure = failure;self.output = self.root/failure;self.calls = []
            with self.subTest(failure=failure),self.assertRaises(AssertionError):self.execute()
            self.assertTrue((self.output/(gate.PACKAGE+'-path.txt')).is_file())
            self.assertFalse(any('pull' in c for c in self.calls))
            self.assertFalse((self.output/'retained-install-verification.json').exists())

    def test_mismatched_test_apk_stops_before_runner_or_permission_changes(self):
        self.failure = 'different'
        with self.assertRaisesRegex(AssertionError,'differs'):self.execute()
        self.assertFalse(any('instrumentation' in c for c in self.calls))
        self.assertFalse((self.output/'retained-install-verification.json').exists())

    def test_wrong_or_duplicate_instrumentation_cannot_pass(self):
        for failure in ['runner','duplicate']:
            self.failure = failure;self.output = self.root/failure
            with self.subTest(failure=failure),self.assertRaisesRegex(AssertionError,'runner/target'):self.execute()
            self.assertTrue((self.output/'instrumentation.txt').is_file())
            self.assertFalse((self.output/'retained-install-verification.json').exists())

    def test_refuses_physical_device_before_package_access(self):
        self.failure = 'physical'
        with self.assertRaisesRegex(AssertionError,'emulator serial'):self.execute()
        self.assertEqual([['adb','get-serialno']],self.calls)

    def test_failure_and_timeout_preserve_real_command_output_without_pass(self):
        for failure,exception in [('failed',AssertionError),('timeout',subprocess.TimeoutExpired)]:
            self.failure = failure;self.output = self.root/failure
            with self.subTest(failure=failure),self.assertRaises(exception):self.execute()
            prefix = self.output/(gate.PACKAGE+'-pull')
            self.assertTrue(Path(str(prefix)+'.txt').is_file())
            self.assertTrue(Path(str(prefix)+'.stderr.txt').is_file())
            self.assertFalse((self.output/'retained-install-verification.json').exists())

    def test_missing_build_or_stale_evidence_cannot_be_silently_recreated(self):
        self.apks[gate.PACKAGE].unlink()
        with self.assertRaisesRegex(AssertionError,'Built APK is missing'):self.execute()
        self.assertFalse(any('pull' in c for c in self.calls))
        with self.assertRaises(FileExistsError):self.execute()


if __name__ == '__main__':unittest.main()
