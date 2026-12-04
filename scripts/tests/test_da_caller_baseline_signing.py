"""Synthetic signing-control contracts; no real key/APK or upgrade is created."""
import base64
import copy
import hashlib
import io
import json
from pathlib import Path
import stat
import sys
import tempfile
import unittest
from unittest import mock

sys.path.insert(0, str(Path(__file__).parents[1]))
import da_caller_baseline_signing as gate


class PermanentBaselineContracts(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix='da-caller-baseline-test-')
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.directory = self.root/'private'
        self.apk = self.root/'synthetic.apk'
        self.apk.write_bytes(b'SYNTHETIC CONTRACT ONLY: not an APK')
        self.context = dict(gate.context(), private_entry_certificate_verified=True)
        self.secrets = dict(zip(gate.SECRET_NAMES, (base64.b64encode(b'SYNTHETIC NOT A PRIVATE KEY').decode(), 'synthetic-password', gate.CERTIFICATE)))

    def test_public_baseline_is_exact_and_legacy_contracts_are_unchanged(self):
        self.assertEqual(gate.BASELINE, gate.read_policy())
        pins = {
            'docs/DA_CALLER_SIGNING_POLICY.json':'4e18e09fcc41697590508e42e337f50bb3246c3928aaca190a6cf54204ee7b47',
            'scripts/da_caller_ci_signing.py':'d2a65df0f430c7e042d418635d2ac9a974e30956a0a214da2ca7e7346f3b74fa',
            'scripts/prepare-approved-012-release.py':'f922cf4bf6c3b303ed378e22bfda2d2ffd917c8de36eaca97130282a1c6d9abe',
            'scripts/prepare-approved-013-release.py':'a3fa92ca1cd767647012defdaaa901f66e6133a5495608ade06458fc56a56d15',
        }
        for path, digest in pins.items():
            self.assertEqual(digest, hashlib.sha256(Path(path).read_bytes()).hexdigest(), path)
        for key, value in gate.BASELINE.items():
            altered = copy.deepcopy(gate.BASELINE)
            altered[key] = 'changed' if type(value) is not bool else not value
            with self.subTest(key=key), mock.patch.object(gate, 'read_json', return_value=altered), self.assertRaises(gate.SigningError):
                gate.read_policy()
        with mock.patch.object(gate, 'read_json', return_value={**gate.BASELINE,'extra':True}), self.assertRaises(gate.SigningError):
            gate.read_policy()
        p = self.root/'duplicate.json'; p.write_text('{"mode":"permanent","mode":"temporary"}')
        with self.assertRaises(gate.SigningError): gate.read_json(p)

    def test_absent_partial_wrong_or_malformed_secrets_never_create_a_key(self):
        cases = [{}, *({k:v for k,v in self.secrets.items() if k != missing} for missing in gate.SECRET_NAMES)]
        for key, value in [('DA_CALLER_CERT_SHA256','aa'*32), ('DA_CALLER_KEYSTORE_BASE64','!bad!'),
                           ('DA_CALLER_KEYSTORE_BASE64','A'*2_000_001), ('DA_CALLER_KEYSTORE_BASE64',self.secrets['DA_CALLER_KEYSTORE_BASE64']+'\n'),
                           ('DA_CALLER_KEYSTORE_PASSWORD','secret\nINJECTION=1'), ('DA_CALLER_KEYSTORE_PASSWORD','secret\0'),
                           ('DA_CALLER_KEYSTORE_PASSWORD','short')]:
            cases.append({**self.secrets,key:value})
        with mock.patch.object(gate, 'identity') as identity:
            for values in cases:
                with self.subTest(keys=sorted(values)), self.assertRaises(gate.SigningError):
                    gate.prepare(self.directory, values)
                self.assertFalse(self.directory.exists())
        identity.assert_not_called()

    def test_existing_private_entry_is_verified_without_generation_or_secret_report(self):
        with mock.patch.object(gate, 'identity', return_value={'certificate_sha256':gate.CERTIFICATE}) as identity:
            report = gate.prepare(self.directory, self.secrets)
        identity.assert_called_once_with(self.directory, gate.CERTIFICATE, keytool='keytool')
        for name in (gate.STORE_NAME,gate.PASSWORD_NAME):
            self.assertEqual(0o600, stat.S_IMODE((self.directory/name).stat().st_mode))
        self.assertTrue(report['private_entry_certificate_verified'])
        self.assertFalse(report['publication_allowed'])
        for value in self.secrets.values():
            if value != gate.CERTIFICATE:self.assertNotIn(value, json.dumps(report))
        with self.assertRaises(gate.SigningError):gate.prepare(self.directory,self.secrets)

    def test_wrong_actual_private_certificate_is_rejected(self):
        with mock.patch.object(gate,'identity',return_value={'certificate_sha256':'aa'*32}),self.assertRaises(gate.SigningError):
            gate.prepare(self.directory,self.secrets)

    def verify(self, context=None, signer=None, metadata=None):
        signature = signer if signer is not None else 'Signer #1 certificate SHA-256 digest: '+gate.CERTIFICATE
        badging = metadata if metadata is not None else "package: name='com.dacaller.app' versionCode='24' versionName='0.15.0' platformBuildVersionName='15'\n"
        with mock.patch.object(gate,'public_command',side_effect=[signature.encode(),badging.encode()]) as tool, mock.patch.object(gate,'context',return_value={k:v for k,v in self.context.items() if k!='private_entry_certificate_verified'}):
            result=gate.verify_apk(self.apk,context if context is not None else self.context,'apksigner','aapt')
        self.assertEqual(['apksigner','verify','--verbose','--print-certs',str(self.apk)],tool.call_args_list[0].args[0])
        return result

    def test_actual_signature_and_package_tools_are_required_and_bytes_are_bound(self):
        report=self.verify()
        self.assertEqual(hashlib.sha256(self.apk.read_bytes()).hexdigest(),report['apk_sha256'])
        self.assertTrue(report['apk_signature_verified'])
        self.assertFalse(report['native_execution_verified'])
        self.assertFalse(report['publication_allowed'])
        self.apk.write_bytes(b'changed bytes')
        with self.assertRaises(gate.SigningError):self.verify(context=report)
        for signer in ('','Signer #1 certificate SHA-256 digest: '+'aa'*32,
                       'Signer #2 certificate SHA-256 digest: '+gate.CERTIFICATE,
                       'Signer #1 certificate SHA-256 digest: '+gate.CERTIFICATE+'\nSigner #2 certificate SHA-256 digest: '+gate.CERTIFICATE):
            with self.subTest(signer=signer),self.assertRaises(gate.SigningError):self.verify(signer=signer)
        for metadata in ("package: name='wrong' versionCode='24' versionName='0.15.0'",
                         "package: name='com.dacaller.app' versionCode='23' versionName='0.15.0'",
                         "package: name='com.dacaller.app' versionCode='24' versionName='0.16.0'",
                         "package: name='com.dacaller.app' versionCode='24' versionName='0.15.0'\nuses-permission: name='android.permission.INTERNET'"):
            with self.subTest(metadata=metadata),self.assertRaises(gate.SigningError):self.verify(metadata=metadata)

    def test_stale_source_forged_context_and_publication_claims_refuse(self):
        for key,value in [('source_sha','0'*40),('app_tree','0'*40),('input_sha256',{}),('certificate_sha256','aa'*32),
                          ('mode','ephemeral-test-only'),('publication_allowed',True),('private_entry_certificate_verified',False),('version_code',True)]:
            with self.subTest(key=key),self.assertRaises(gate.SigningError):self.verify(context={**self.context,key:value})
        with mock.patch.object(gate,'public_command') as tools,self.assertRaises(gate.SigningError):
            gate.verify_apk(self.apk,self.context,'apksigner','aapt',publication=True)
        tools.assert_not_called()

    def test_source_selector_rejects_wrong_product_old_or_non_increasing_version(self):
        actual=Path('app/build.gradle').read_text()
        for old,new in [("applicationId 'com.dacaller.app'","applicationId 'com.other.app'"),
                        ("versionName '0.15.0'","versionName '0.14.0'"),('versionCode 24','versionCode 23'),
                        ("versionName '0.15.0'","versionName '0.16.0'"),('versionCode 24','versionCode 24\n  versionCode 25')]:
            with mock.patch.object(Path,'read_text',return_value=actual.replace(old,new)),self.assertRaises(gate.SigningError):gate.source_context()

    def test_cli_missing_identity_and_malformed_context_fail_without_secret_diagnostics(self):
        report=self.root/'report.json'
        error=io.StringIO()
        args=['baseline','prepare','--directory',str(self.directory),'--report',str(report)]
        with mock.patch.object(sys,'argv',args),mock.patch.dict(gate.os.environ,{},clear=True),mock.patch.object(sys,'stderr',error):
            self.assertEqual(1,gate.main())
        self.assertIn('all three repository Actions secrets',error.getvalue())
        self.assertFalse(self.directory.exists());self.assertFalse(report.exists())
        malformed=self.root/'context.json';malformed.write_text('{ SENSITIVE_SYNTHETIC_VALUE')
        args=['baseline','verify-apk','--apk',str(self.apk),'--context',str(malformed),'--apksigner','unused','--aapt','unused','--report',str(report)]
        error=io.StringIO()
        with mock.patch.object(sys,'argv',args),mock.patch.object(sys,'stderr',error):self.assertEqual(1,gate.main())
        self.assertNotIn('SENSITIVE_SYNTHETIC_VALUE',error.getvalue())
        self.assertIn('details withheld',error.getvalue())
        self.assertFalse(report.exists())


if __name__=='__main__':unittest.main()
