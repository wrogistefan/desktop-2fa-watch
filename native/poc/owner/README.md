# Synthetic Watch-owner JNI host check

Developer-only composition test, never an app feature. This project compiles the
actual Watch worker, startup codec, conditional JNI port and production binding
into an isolated host JAR. No Android UI, vault, account or user data is
opened. The helper creates both native roles, exchanges public markers, reconnects
with fresh full TLS and requires fatal rejection of a modified encrypted record.
It runs 100 pairs with fresh synthetic IDs and known public test codes.
It also exercises fragmented 35 KiB frames through the actual pump and one
loopback SocketChannel/reactor round trip. The loopback peer uses the production
JNI binding directly; it is not Desktop application code or a LAN acceptance test.

Use the repository Wrapper and a trusted pinned native JNI library built with
`D2FA_TEST_API=OFF`, plus host JDK 17:

```sh
./gradlew -p native/poc/owner jar --stacktrace
python native/poc/verify_exports.py /absolute/path/libd2fa_transfer.so
java '-Djava.library.path=/absolute/path' -jar native/poc/owner/build/libs/d2fa-watch-native-owner-poc.jar
```

Select the actual library directory/suffix on Windows or macOS; quote the entire
`-Djava.library.path=...` argument in PowerShell. No production key/test-key API
is used. The native workflow runs this after its non-test export guard on each
host. Native/Core/JDK/source provenance and executed platform limits belong in
the [worker report](../../../docs/testing/transfer-native-channel-2026-11-30.md).
An in-process host test is not paired Desktop UI, network or Wear OS acceptance.
