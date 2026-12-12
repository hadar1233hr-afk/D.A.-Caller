"""Synthetic tiny jars/HTTP responses; these tests never access a repository."""
import copy
import hashlib
import importlib.util
import io
import json
from pathlib import Path
import signal
import tempfile
import time
import unittest
from unittest import mock
import urllib.error
import zipfile

ROOT = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location('sdk_cache', ROOT / 'scripts/prepare-robolectric-sdk.py')
sdk = importlib.util.module_from_spec(spec)
spec.loader.exec_module(sdk)


def fixture_jar(content=b'synthetic, not Android bytecode'):
    out = io.BytesIO()
    with zipfile.ZipFile(out, 'w') as jar:
        jar.writestr('android/app/Activity.class', content)
    return out.getvalue()


class Response(io.BytesIO):
    status = 200

    def __init__(self, data, url, length=None):
        super().__init__(data)
        self.url = url
        self.headers = {} if length is None else {'Content-Length': str(length)}

    def geturl(self):
        return self.url


class RobolectricCacheContracts(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix='sdk-cache-contract-')
        self.addCleanup(self.temp.cleanup)
        self.directory = Path(self.temp.name) / 'cache'
        self.directory.mkdir()
        self.data = fixture_jar()
        self.row = dict(version='synthetic', file='android-all-instrumented-synthetic.jar',
                        bytes=len(self.data), sha256=hashlib.sha256(self.data).hexdigest(),
                        sha512=hashlib.sha512(self.data).hexdigest())
        self.lock = dict(artifacts=[self.row])
        self.path = self.directory / self.row['file']
        self.opener = mock.Mock()
        self.opener.open.side_effect = lambda req, **kwargs: Response(self.data, req.full_url)

    def prepare(self, allow=False):
        return sdk.prepare(self.directory, self.lock, allow, self.opener)

    def test_complete_verified_cache_never_makes_a_request_even_with_download_opt_in(self):
        self.path.write_bytes(self.data)
        result = self.prepare(True)
        self.assertTrue(result['passed'])
        self.assertEqual('verified_cache', result['artifacts'][0]['source'])
        self.opener.open.assert_not_called()

    def test_missing_sdk_blocks_offline_without_creating_or_requesting_an_artifact(self):
        self.assertFalse(self.prepare()['passed'])
        self.opener.open.assert_not_called()
        self.assertEqual([], list(self.directory.iterdir()))

    def test_single_download_verifies_and_atomically_publishes_then_becomes_cache_hit(self):
        self.assertTrue(self.prepare(True)['passed'])
        self.assertEqual(self.data, self.path.read_bytes())
        self.opener.open.assert_called_once()
        self.assertTrue(self.prepare()['passed'])
        self.opener.open.assert_called_once()
        self.assertEqual([self.path], list(self.directory.iterdir()))

    def test_corrupt_restored_cache_stops_before_any_missing_artifact_request(self):
        self.lock['artifacts'].insert(0, dict(self.row, file='missing.jar'))
        self.path.write_bytes(b'bad')
        self.assertFalse(self.prepare(True)['passed'])
        self.opener.open.assert_not_called()

    def test_unexpected_file_symlink_and_relative_cache_are_rejected_without_network(self):
        (self.directory / 'unrelated-private-file').write_bytes(b'never cache this')
        self.assertFalse(self.prepare(True)['passed'])
        (self.directory / 'unrelated-private-file').unlink()
        outside = Path(self.temp.name) / 'outside.jar'
        outside.write_bytes(self.data)
        self.path.symlink_to(outside)
        self.assertFalse(self.prepare(True)['passed'])
        self.assertFalse(sdk.prepare(Path('relative-cache'), self.lock, True, self.opener)['passed'])
        self.opener.open.assert_not_called()
        self.assertEqual(self.data, outside.read_bytes())

    def test_http429_records_retry_after_and_stops_without_retry_or_next_sdk(self):
        error = urllib.error.HTTPError('https://repo1.maven.org/example', 429, 'rate limited',
                                       {'Retry-After': '7200', 'Date': 'synthetic-date'}, io.BytesIO(b'not logged'))
        self.opener.open.side_effect = error
        self.lock['artifacts'].append(dict(self.row, file='second.jar'))
        result = self.prepare(True)
        self.assertFalse(result['passed'])
        self.assertEqual(429, result['artifacts'][0]['http_status'])
        self.assertEqual('7200', result['artifacts'][0]['retry_after'])
        self.assertEqual(0, result['artifacts'][1]['request_attempts'])
        self.opener.open.assert_called_once()
        self.assertEqual([], list(self.directory.iterdir()))

    def test_short_oversized_bad_hash_and_wrong_content_length_never_publish(self):
        for data, length in [(self.data[:-1], None), (self.data+b'x', None),
                             (b'x'*len(self.data), None), (self.data, 1)]:
            with self.subTest(length=length, size=len(data)):
                self.opener.open.side_effect = lambda req, **kwargs: Response(data, req.full_url, length)
                self.assertFalse(self.prepare(True)['passed'])
                self.assertEqual([], list(self.directory.iterdir()))

    def test_read_timeout_and_total_deadline_remove_partial_files_without_retry(self):
        class Broken(Response):
            def read(self, count=-1):
                raise TimeoutError('synthetic read timeout')
        self.opener.open.side_effect = lambda req, **kwargs: Broken(self.data, req.full_url)
        self.assertFalse(self.prepare(True)['passed'])
        self.opener.open.assert_called_once()
        self.assertEqual([], list(self.directory.iterdir()))
        class Slow(Response):
            def read(self, count=-1):
                time.sleep(2)  # A synthetic blocked read, interrupted by real SIGALRM.
                return super().read(count)
        self.opener.open.side_effect = lambda req, **kwargs: Slow(self.data, req.full_url)
        real_deadline = sdk.transfer_deadline
        previous = signal.getsignal(signal.SIGALRM)
        with mock.patch.object(sdk, 'transfer_deadline', side_effect=lambda: real_deadline(0.02)):
            self.assertFalse(self.prepare(True)['passed'])
        self.assertEqual(previous, signal.getsignal(signal.SIGALRM))
        self.assertEqual((0.0, 0.0), signal.getitimer(signal.ITIMER_REAL))
        self.assertEqual([], list(self.directory.iterdir()))

    def test_redirect_or_non200_response_is_rejected_without_alternate_request(self):
        self.assertIsNone(sdk.NoRedirect().redirect_request(None, None, 302, '', {}, 'https://mirror.invalid/'))
        for status, url in [(302, sdk.REPOSITORY+'synthetic/'+self.row['file']),
                            (200, 'https://mirror.invalid/changed.jar')]:
            self.opener.reset_mock()
            value = Response(self.data, url)
            value.status = status
            self.opener.open.side_effect = None
            self.opener.open.return_value = value
            self.assertFalse(self.prepare(True)['passed'])
            self.opener.open.assert_called_once()
            self.assertEqual([], list(self.directory.iterdir()))

    def test_existing_deadline_is_not_replaced_and_no_request_is_attempted(self):
        with mock.patch.object(sdk.signal, 'getitimer', return_value=(1.0, 0.0)), \
                mock.patch.object(sdk.signal, 'setitimer') as timer:
            result = self.prepare(True)
        self.assertFalse(result['passed'])
        self.assertEqual(0, result['artifacts'][0]['request_attempts'])
        self.opener.open.assert_not_called()
        timer.assert_not_called()

    def test_even_matching_digests_cannot_accept_non_android_or_broken_archive(self):
        for data in [b'not a jar', fixture_jar()[:-10]]:
            row = dict(self.row, bytes=len(data), sha256=hashlib.sha256(data).hexdigest(),
                       sha512=hashlib.sha512(data).hexdigest())
            self.path.write_bytes(data)
            with self.assertRaises((ValueError, zipfile.BadZipFile)):
                sdk.verify_file(self.path, row)
        out = io.BytesIO()
        with zipfile.ZipFile(out, 'w') as jar:
            jar.writestr('unrelated.txt', b'synthetic')
        data = out.getvalue()
        self.path.write_bytes(data)
        row = dict(self.row, bytes=len(data), sha256=hashlib.sha256(data).hexdigest(),
                   sha512=hashlib.sha512(data).hexdigest())
        with self.assertRaises(ValueError):
            sdk.verify_file(self.path, row)

    def test_lock_requires_all_runtime_and_compile_sdks_safe_names_and_both_hashes(self):
        lock = sdk.read_lock()
        self.assertEqual({26, 28, 33, 35}, {row['api'] for row in lock['artifacts']})
        invalid = [dict(lock, repository='https://mirror.invalid/'),
                   dict(lock, artifacts=lock['artifacts'][:-1])]
        for field, value in [('version', '../unsafe'), ('file', 'other.jar'),
                             ('sha256', 'x'*64), ('sha512', ''), ('bytes', True)]:
            changed = copy.deepcopy(lock)
            changed['artifacts'][0][field] = value
            invalid.append(changed)
        path = Path(self.temp.name) / 'lock.json'
        for value in invalid:
            path.write_text(json.dumps(value))
            with self.assertRaises(ValueError):
                sdk.read_lock(path)

    def test_ci_uses_exact_public_cache_and_actual_offline_workers_without_app_edits(self):
        workflow = (ROOT / '.github/workflows/android.yml').read_text()
        for path in ['scripts/prepare-robolectric-sdk.py', 'scripts/robolectric-sdk-lock.json',
                     'scripts/robolectric-offline.init.gradle']:
            self.assertEqual(2, workflow.count("- '"+path+"'"))
        self.assertIn('actions/cache/restore@v4', workflow)
        self.assertIn('actions/cache/save@v4', workflow)
        self.assertNotIn('restore-keys:', workflow)
        self.assertIn('-I scripts/robolectric-offline.init.gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug', workflow)
        init = (ROOT / 'scripts/robolectric-offline.init.gradle').read_text()
        for value in ["systemProperty 'robolectric.offline', 'true'", "systemProperty 'robolectric.dependency.dir', directory",
                      "systemProperty 'robolectric.usePreinstrumentedJars', 'true'", 'robolectric-deps.properties']:
            self.assertIn(value, init)
        for forbidden in ['ignoreFailures', 'exclude ', 'enabledSdks', 'onlyIf', 'enabled = false']:
            self.assertNotIn(forbidden, init)


if __name__ == '__main__':
    unittest.main()
