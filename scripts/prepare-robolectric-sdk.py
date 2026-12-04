#!/usr/bin/env python3
"""Verify public test SDKs; optional single-attempt downloads, never a mirror/retry.

The lock pins existing legitimately cached bytes and matching SHA512 sidecars.
It is an integrity lock, not an independent publisher-signature authentication.
No SDK jar enters the repository, application, signing cache or evidence archive.
"""
import argparse
from contextlib import contextmanager
import hashlib
import json
import os
from pathlib import Path
import re
import signal
import tempfile
import threading
import urllib.error
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parents[1]
LOCK = ROOT / 'scripts/robolectric-sdk-lock.json'
REPOSITORY = 'https://repo1.maven.org/maven2/org/robolectric/android-all-instrumented/'
CHUNK = 1024 * 1024


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


@contextmanager
def transfer_deadline(seconds=180):
    # CI is Linux. A socket inactivity timeout alone cannot bound a peer that
    # slowly streams bytes forever inside one read(). Never replace a live timer.
    if (not hasattr(signal, 'setitimer') or threading.current_thread() is not threading.main_thread()
            or signal.getitimer(signal.ITIMER_REAL) != (0.0, 0.0)):
        raise ValueError('Bounded SDK download requires an unused POSIX main-thread timer')
    previous = signal.getsignal(signal.SIGALRM)

    def expired(signum, frame):
        raise TimeoutError('SDK transfer exceeded its wall-clock deadline')

    signal.signal(signal.SIGALRM, expired)
    try:
        signal.setitimer(signal.ITIMER_REAL, seconds)
        yield
    finally:
        signal.setitimer(signal.ITIMER_REAL, 0)
        signal.signal(signal.SIGALRM, previous)


def read_lock(path=LOCK):
    value = json.loads(Path(path).read_text())
    if value['robolectric_version'] != '4.14.1' or value['repository'] != REPOSITORY:
        raise ValueError('Unexpected test SDK source/version')
    rows = value['artifacts']
    if len(rows) != 4 or {row['api'] for row in rows} != {26, 28, 33, 35}:
        raise ValueError('Incomplete runtime/compile SDK closure')
    for row in rows:
        if not re.fullmatch(r'[A-Za-z0-9_.-]+', row['version']):
            raise ValueError('Unsafe SDK version')
        if row['file'] != f"android-all-instrumented-{row['version']}.jar":
            raise ValueError('Unexpected SDK filename')
        if type(row['bytes']) is not int or not 0 < row['bytes'] <= 250_000_000:
            raise ValueError('Invalid SDK byte bound')
        for kind, size in [('sha256', 64), ('sha512', 128)]:
            if not re.fullmatch('[0-9a-f]{' + str(size) + '}', row[kind]):
                raise ValueError('Invalid SDK digest')
    if len({row['file'] for row in rows}) != 4:
        raise ValueError('Duplicate SDK')
    return value


def verify_file(path, row):
    if path.is_symlink() or not path.is_file() or path.stat().st_size != row['bytes']:
        raise ValueError('SDK must be a regular file of the pinned size: ' + row['file'])
    sha256, sha512 = hashlib.sha256(), hashlib.sha512()
    with path.open('rb') as stream:
        for block in iter(lambda: stream.read(CHUNK), b''):
            sha256.update(block)
            sha512.update(block)
    if sha256.hexdigest() != row['sha256'] or sha512.hexdigest() != row['sha512']:
        raise ValueError('SDK integrity mismatch: ' + row['file'])
    with zipfile.ZipFile(path) as jar:
        if jar.testzip() is not None or 'android/app/Activity.class' not in jar.namelist():
            raise ValueError('Invalid Android SDK archive: ' + row['file'])


def download(directory, row, event, opener=None):
    url = REPOSITORY + row['version'] + '/' + row['file']
    event.update(url=url, request_attempts=0)
    opener = opener or urllib.request.build_opener(NoRedirect())
    temporary = None
    try:
        request = urllib.request.Request(url, headers={'User-Agent': 'DA-Caller-test-sdk-preflight/1'})

        def open_once():
            event['request_attempts'] = 1
            return opener.open(request, timeout=60)

        with transfer_deadline(), open_once() as response:
            event['http_status'] = response.status
            if response.status != 200 or response.geturl() != url:
                raise ValueError('Only the pinned source with HTTP200 is accepted')
            length = response.headers.get('Content-Length')
            if length is not None and length != str(row['bytes']):
                raise ValueError('Unexpected SDK Content-Length')
            with tempfile.NamedTemporaryFile(prefix='.sdk-', suffix='.partial', dir=directory, delete=False) as out:
                temporary = Path(out.name)
                count = 0
                while True:
                    block = response.read(min(CHUNK, row['bytes'] + 1 - count))
                    if not block:
                        break
                    count += len(block)
                    event['received_bytes'] = count
                    if count > row['bytes']:
                        raise ValueError('SDK exceeds pinned byte bound')
                    out.write(block)
                out.flush()
                os.fsync(out.fileno())
        verify_file(temporary, row)
        temporary.replace(directory / row['file'])
        event['verified'] = True
    except urllib.error.HTTPError as error:
        event.update(http_status=error.code,
                     retry_after=error.headers.get('Retry-After'),
                     response_date=error.headers.get('Date'))
        error.close()
        raise
    finally:
        if temporary is not None:
            temporary.unlink(missing_ok=True)


def prepare(directory, lock, allow_download=False, opener=None):
    directory = Path(directory)
    report = dict(passed=False, downloads_explicitly_allowed=allow_download,
                  lock_sha256=hashlib.sha256(LOCK.read_bytes()).hexdigest(),
                  request_policy='one GET per missing artifact; no redirects, retries or alternate endpoints',
                  artifacts=[])
    try:
        if not directory.is_absolute() or directory.is_symlink():
            raise ValueError('Dedicated absolute regular cache directory required')
        directory.mkdir(parents=True, exist_ok=True)
        allowed = {row['file'] for row in lock['artifacts']}
        if any(p.name not in allowed for p in directory.iterdir()):
            raise ValueError('Unexpected file in public SDK-only cache')
        # Check every restored entry before making ANY network request.
        for row in lock['artifacts']:
            path = directory / row['file']
            event = dict(file=row['file'], request_attempts=0, verified=False, source='missing')
            report['artifacts'].append(event)
            if path.exists() or path.is_symlink():
                verify_file(path, row)
                event.update(source='verified_cache', verified=True)
        for row, event in zip(lock['artifacts'], report['artifacts']):
            if not event['verified']:
                if not allow_download:
                    raise ValueError('SDK absent; offline preflight made no request: ' + row['file'])
                event['source'] = 'single_download'
                download(directory, row, event, opener)
        report['passed'] = True
    except Exception as error:
        # Do not dump response bodies, environment, headers or signing contexts.
        report.update(error_type=type(error).__name__, error=str(error)[:500])
    return report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--cache-dir', required=True, type=Path)
    parser.add_argument('--report', required=True, type=Path)
    parser.add_argument('--allow-download', action='store_true')
    args = parser.parse_args()
    report = prepare(args.cache_dir, read_lock(), args.allow_download)
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text(json.dumps(report, indent=2) + '\n')
    print('Robolectric SDK preflight: ' + ('PASS' if report['passed'] else 'BLOCKED; see report'))
    return 0 if report['passed'] else 1


if __name__ == '__main__':
    raise SystemExit(main())
