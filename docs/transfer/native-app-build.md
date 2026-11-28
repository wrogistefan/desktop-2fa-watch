# Optional native core in the Watch app build

The ordinary app keeps its existing application ID and offline manifest. Its
native option defaults to false, needs no BoringSSL checkout/NDK, and packages
no transfer-native library or native-license assets. No receiver UI or native-loading
entry point is enabled by this build change. It does not migrate a vault.

An explicitly enabled developer build may package the exact shared native core:

```powershell
.\gradlew.bat -Pd2faTransferNative=true -Pd2faBoringSSLSource=C:/path/to/pinned-boringssl :app:assembleDebug --stacktrace
```

The supplied BoringSSL checkout must be at
`594a44291086dcc7cef06cabec4c0b47afd674c0`; CMake checks HEAD and rejects tracked,
staged and nonignored untracked changes, at configuration and before native compilation.
A trusted, unmodified
source checkout/build machine is required. There is no dependency fetch at app
runtime or fallback to a system TLS/PAKE implementation. Use SDK 37, NDK
28.2.13676358 and CMake 3.22.1. Two compile jobs per ABI bound native build concurrency.
ABIs are armeabi-v7a, arm64-v8a and x86_64, with private static BoringSSL/C++.
D2FA_TEST_API is OFF and no full-key comparison method is present in the shared
Android binding. JNI class/method names have an explicit release keep rule.

The same Kotlin `org.desktop2fa.transfer.NativeCore` binding now lives under
`native/transfer/kotlin` and is compiled into the enabled product app and isolated
PoC. The object loads the library only when accessed; merely compiling the
binding does not load JNI. Ordinary disabled builds do not compile this binding.
Future receive code must check
`BuildConfig.TRANSFER_NATIVE_ENABLED` before touching it, acquire the receive
owner/permissions, and close the native handle on every exit. No app code calls
it yet. The separate PoC remains a different UID/package with no vault access.

Enabled APKs package project and BoringSSL license notices. The packaging guard
checks exact application identity, three exact libraries, expected offline
permission state, private core exports and absence of test-key API. The existing
Compose `libandroidx.graphics.path.so` is allowed explicitly for the expected
ABIs; it is present in pre-transfer ordinary APKs too. CI builds option
off, on, and off again to catch stale native/notice artifacts. Enabled packaging
is not evidence of JNI runtime authentication or real Watch acceptance. The
native gate ledger and final physical/paired Desktop tests remain required;
this experimental path is not a release acceptance result.

The export guard requires all ten JNI methods declared in the Android binding,
in addition to the core entry point, and continues to reject public dependency
and test-key exports. The single reviewed Opengrep false positive at the
shell-free `aapt2` call has a rule-specific inline exclusion; no scanner or
repository-wide security rule is disabled.

This stage adds no INTERNET/local-network permission and no network operation,
changes no KDF/vault format and touches no Desktop application/repository.

The developer APK verifier trusts `ANDROID_HOME` and the SDK tools installed
there, just as the build trusts its toolchain. Use an SDK controlled by the
developer or CI; this script does not sandbox a malicious SDK executable.
It invokes `aapt2` and `llvm-nm` with argument lists and `shell=False`. The APK
path is made absolute to avoid interpreting a leading hyphen as a tool option;
spaces and shell metacharacters remain part of a single filename argument.
