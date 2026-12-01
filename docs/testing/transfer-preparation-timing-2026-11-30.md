# Physical foreground OFFER preparation sample

SM-L705F, API 36, 32-bit ARM; production session/storage source at `3d14996`,
plus the new opt-in instrumented test. No production storage/KDF/protocol change.
The test creates an empty synthetic v2 vault, manually unlocks it through the
existing Activity userAction guard, and prepares a one-account synthetic OFFER.
It never approves or saves the offered account, and never opens a user vault.

The first attempt used a fixture basename rejected by the existing debug-host
directory validator. The validator was not weakened. Only that attempt's exact
identified fixture file and empty directory were removed. The next attempt
ended with no active session after the manual-unlock stage and produced no
preparation timing. The final harness wakes the screen after expensive fixture
creation, checks device authentication remains unlocked, and asserts the normal
userAction actually admitted the synthetic unlock. It never dismisses device
authentication. Failed attempts remain local raw evidence, not passing samples.

The final explicit `-e d2faTransferTiming synthetic` invocation passed 1/1 in
67.567 s. The host was focused, the device interactive/unlocked, and preparation
acceptance to settled candidate took **11676 ms** against the existing **15000 ms**
frame budget. No candidate was saved; cleanupDeferred was false. This is one
foreground sample with a small empty vault and one incoming account, not p95,
worst-case assurance, isolated Argon2 latency, a full transfer or permission/LAN
acceptance. Parsing/network/native handshake time is not included in this metric.
The observed margin is 3324 ms; no KDF, read validation or timeout was weakened.

The synthetic host keeps its screen on; a bounded 180-second test-only partial
wake lock also covers fixture creation and is released in finally. This does
not assess natural ambient/screen-off behavior or add production wake locks.
Own app/test processes were force-stopped after completion. Screen timeout
remained 30000 ms; final battery 72%, temperature 32.8 C. Three owned device
reports were removed after their local copies were retained under ignored
`build/validation/transfer-preparation-*.txt`. Earlier interrupted fixtures were
not broadly deleted. The ordinary offline app remains installed.

Executed build: `.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
--max-workers=2 --stacktrace`, followed by test-only rebuilds after fixture/wake
corrections. All final builds passed. The ordinary offline/no-native APK guard
passed before installation. The new test is opt-in; no passing full lifecycle or
network receiver result is inferred.

## PR #88 review follow-up

Fixture setup now reports fixed non-secret failures, handles a missing shell
command descriptor explicitly and formats its nonce as unsigned decimal to keep
the strict synthetic-directory allowlist. Polling is 100 ms and the 15-second
comparison budget is named; the historical sample above used the earlier 25 ms
polling and is not relabelled as a new measurement. Unknown asynchronous I/O
state intentionally preserves the fixture. The public minimum-size AA parser
marker remains synthetic and is not a measurement of secret entropy.
