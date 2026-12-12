# Actual runtime SDK failure and offline test cache — 3 December 2026

The latest actual CI is **47137866298 attempt2 / c7390da**, FAILURE. Its50
JUnit classes report543 cases:85pass,458fail,0skipped. Every failure is a
Robolectric runtime-SDK bootstrap HTTP429, before the affected application test
assertions execute:457for Android13 and1for Android9. Repeated URLs in stack
traces are not counts of network requests. Native/model/upgrade jobs did not run.
The failed archive15773517697 is660603bytes/SHA256
`77770652a5c2f70afad3cef0304dc9bf7511e14303f9bad63575cb8bf496f5eb`.
Authentic458stacks are retained in the attached evidence ZIP.

The Gradle cache did not supply Robolectric's separate runtime SDK cache.
Robolectric4.14.1 resolver/runner bytecode also confirms that the current source
needs API26,28,33 plus API35 for compile/resources. All four existing authorized
local jars were actually checked for size, SHA256, matching SHA512 sidecars,
ZIP CRC and Android Activity class entry. These are integrity pins from existing
cache bytes, not independent publisher-signature authentication.

`scripts/prepare-robolectric-sdk.py` checks every restored jar before any request.
A complete cache uses no network. Missing files require explicit
`--allow-download`: one GET each to the SAME existing repo1.maven.org source,
with no redirect, alternate endpoint, mirror or retry. HTTP429 saves status and
Retry-After/Date if supplied, stops before the next artifact and leaves no partial
file. Both an inactivity timeout and an actual POSIX wall-clock deadline bound
open/read; a synthetic blocked-read test exercises interruption and cleanup.
Corrupt caches, extra files, symlinks, wrong size/hash/CRC and unsupported deadline
handling fail closed. CI restores/saves only the dedicated four-public-jar
directory, using the exact lock hash and a trusted-repository save guard.

The CI-only Gradle init script sets the actual Test task's offline resolver,
absolute flat dependency directory and preinstrumented mode. It rejects the
higher-priority `robolectric-deps.properties` system property, conflicting JVM
environment/arguments and competing classpath resource. The saved worker JSON
records **task configuration**, not an observation inside the JVM. No test
filters, exclusions or ignored failures were added. `app/`, all original nine
helpers, signing policies/helpers, old pins and upgrade fixture remain unchanged.

Actual fresh local execution used `--offline --no-daemon --rerun-tasks -I
scripts/robolectric-offline.init.gradle` with all four already cached jars.
All76 Gradle tasks executed: **543unique host cases/50classes,0failures/errors/
skips; debug APK and Android-test APK builds; lint0errors/19warnings**. The50
raw host XML files and their hash audit are retained. A separate deliberate
conflicting-properties invocation actually failed before tests, as required.
**177 selected tooling tests**, including13new cache contracts, passed; all68
business tests passed using the existing pinned business venv. The first general
Python business invocation lacked osmium and is not represented as a pass.
No registry requests were made. Local debug signing is not permanent-key proof.
Build-log Java proxy/CA option lines are explicitly omitted; raw logs remain
in the private workspace. No keys, passwords, SDK jars, models or APKs are saved
in this evidence directory.

The independent actual visual review of **ad2c03f / CI47131214716** is now complete
and retained here:282original frames viewed,274PASS and8app-content passes with
explicit pale Android notification-shade navigation-contrast caveats. The ledger
hash is `0b350c37a5fc3e5f222f59c0ae59c40e8e05abd4412462d30cd9d32ddeac34f6`.
This corrects the earlier incomplete-review checkpoint; it does not grant a
blanket visual GO, prove the prior connecting-frame layout fixed, or cover the
18new model frames that have never executed. Same app tree:
`6375f7e4a7f0f514b75dd66b60dcc3d589c925b0`; reviewed permanent-signed APK SHA256
`5a3c08e753ff052391f9d1cce431c4264ae7bdcdf9369a01fc3adc48da8022a6`.

No new CI or Maven request may be triggered before the selected conservative
backoff boundary **2026-12-03T23:06:57Z**. This boundary is our policy, not an
invented provider header. Save this tested source as a GitHub commit/checkpoint
without advancing PR8 until the boundary and a fresh no-active-CI/HEAD check.
Then fast-forward only feature/da-intelligence-0.15 and allow one fresh CI.
This is not a skipped/disabled CI gate or release approval.

Fresh CI543/main44/restarted-denied/restoration/model18/upgrade/visual are still
required. Actual optional-model import/download/format/engine/inference,
ELCH identity/license and8GB measurements remain open. Existing owner secrets
remain accepted; independent owner backup is unconfirmed. No new key, APK
delivery, official publication,0.14/future0.16 upgrade claim, schedule/PR7 or
other-product change.
