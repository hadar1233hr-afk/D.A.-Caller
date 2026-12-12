# Trusted PR dependency-cache persistence; provider backoff — 4 December2026

Latest remote source is **4ad2d0c / CI47242521154 attempt1, FAILURE**. The API
job/step summaries returned empty steps, but the downloaded actual job log and
artifact prove execution: **177tooling and68business PASS**, existing permanent
identity preparation PASS, all four pinned public SDK cache entries verified
with **zero SDK GET attempts**. Do not classify an empty step summary as proof
that the job never ran.

Main Java compiled. `compileDebugUnitTestJavaWithJavac` then failed while resolving
the fixed junit4.13.2, Robolectric4.14.1 and Mockito5.14.2 POMs at the existing
repo.maven.apache.org Maven Central endpoint, each reporting HTTP429. Three
coordinates/URLs do not establish the number of actual requests/retries.
No host JUnit cases, verified new APK, native/model18 or upgrade were produced.
Actual checks artifact15792470221 is8616bytes/SHA256
`77947fec93bb3ae960e1601ab9f1712eae43501a4a6d905a627d40a624315406`,
three files, independently digest/path/bounds/CRC verified and retained here.
Raw failure/cache excerpts and the full SDK receipt are preserved in the audit.

The separate public Robolectric runtime cache worked on this real second run.
The remaining Gradle cache is read-only for the PR: actual setup input shows
`cache-read-only:true` and post-action says it will not save updated state.
Official
[gradle/actions documentation at the actual runtime SHA](https://github.com/gradle/actions/blob/ed408507eac070d1f99cc633dbcf757c94c7933a/docs/setup-gradle.md#which-content-is-cached)
includes `modules-2` resolution metadata and dependency files in cached content.
Losing updated metadata can force later online resolution even when artifact
files have been restored. This does not prove every missing-cache detail or
that a policy change alone resolves a provider429.

The candidate changes only the existing setup-gradle input in validate/android-ui:
default-branch runs and same-repository PRs may persist their normal Gradle cache;
fork PRs and nondefault dispatch remain read-only. PR entries stay scoped to that
PR merge ref and do not warm unrelated branches. No overlapping cache mechanism,
purge, refresh-dependencies, alternative endpoint, mirror or network retry was
added. Signing files stay outside Gradle home in private RUNNER_TEMP storage;
configuration caching/encryption keys, existing secrets and signing rules are
unchanged. No private key/password/context path is added to the cache scope.

Actual local validation parses the workflow, reviews the four context cases,
and passes the existing **177tooling contracts**. Application files, all14
helper/signing files, old pins, version, tests and native gates are unchanged
from4ad2d0c. Its actual local **546host/50classes/debug+Androidtest/lint0errors19
warnings** proof is reused for identical app inputs; it was not rerun for this
configuration-only edit. Cache persistence on CI is **NOT YET VERIFIED** and can
only help subsequent runs once resolution succeeds and the cache is saved.

No additional CI, branch advance or Maven request may occur before the selected
conservative boundary **2026-12-04T03:21:22Z**. This is our backoff policy, not an
invented provider Retry-After header; no such header was available in the log.
Save this reviewed/tested candidate as a GitHub commit/checkpoint WITHOUT moving
PR8's branch yet. After the boundary recheck current HEAD and every active/queued
run; if HEAD is still4ad2d0c and none active, fast-forward only
feature/da-intelligence-0.15 to the saved checkpoint and allow one fresh CI.
Do not dispatch twice, retry the known429 early, or skip any test gate.

The call-bar production candidate in4ad2d0c still needs actual fresh44main,
restarted-denied/restoration/nine gates/model18/upgrade and full new visual proof.
Current app tree is `c7d36f81a3d24c8211a99ab033ad48d33782c139`; prior ad2 images
cannot approve it. Real external model import/download/engine/inference,
ELCH identity/license and8GB validation remain open. Owner backup is unconfirmed;
existing secrets need no re-upload and no new key is allowed. No APK delivery,
official publication, schedule/PR7/other-product changes or0.14/future0.16 claims.
