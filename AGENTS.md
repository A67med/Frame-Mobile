# Frame Mobile — Agent Instructions

These instructions apply to all coding agents working in `A67med/Frame-Mobile`. Preserve Frame's identity (`applicationId = com.a67med.frame`), release signing identity, user data, themes, and Smart Updates infrastructure across all changes and releases.

---

## 1. Build & Toolchain Baseline

- **Build flavor:** `standard` (`app/build.gradle.kts`, `BUILD_CONFIG` `UPDATE_APK_VARIANT = "standard"`, `ENABLE_UPDATE_FEATURE = true`).
- **Pinned toolchain:** `compileSdk = 37.2`, `targetSdk = 36`, `minSdk = 26`, `ndkVersion = "27.3.13750724"`, CMake `3.22.1`, Android Build-Tools `36.0.0`, JDK 21.
- **Versioning:** `stableVersionCode` (strictly increasing integer) and `stableVersionName` (`X.Y.Z`) live in `app/build.gradle.kts`. Optional `-PversionCodeOverride` / `-PversionNameOverride` exist for E2E testing only — never publish a release built with overrides.
- **R8 / ProGuard (`app/proguard-rules.pro`):** Keep `app.gyrolet.mpvrx.domain.update.NativePatchEngine` (JNI entry point) and `@kotlinx.serialization.Serializable` classes/serializers under `app.gyrolet.mpvrx.domain.update.**` intact.
- **Git hygiene:** Never commit `keystore.properties`, `.local-keys/`, signing secrets, temporary APKs, or personal AI configs/artifacts. Preserve unrelated untracked user files.

---

## 2. Smart Updates (Differential APK Updates) Architecture

Smart Updates extend — and must **never** weaken or replace — the full-APK GitHub updater.

### Key Components
- **Native patch engine:** Vendored minimal MIT `HDiffPatch v5.1.3` (`app/src/main/cpp/hdiffpatch/`), hardened JNI wrapper `app/src/main/cpp/frame_hpatch_jni.c`, and `app/src/main/cpp/CMakeLists.txt` compiling `libframepatch.so` linked against system `-lz` with 16 KB ELF alignment (`-Wl,-z,max-page-size=16384`).
- **Kotlin bridge:** `app/src/main/java/app/gyrolet/mpvrx/domain/update/NativePatchEngine.kt` (`FORMAT_NAME = "hdiffpatch-zlib"`, `FORMAT_VERSION = 1`, `DEFAULT_CACHE_BYTES = 2 MiB`, `MAX_STEP_MEM_BYTES = 16 MiB`).
- **Models & trust config:** `app/src/main/java/app/gyrolet/mpvrx/domain/update/SmartUpdateModels.kt` (`UpdateManifest`, `UpdateArtifactSpec`, `UpdatePatchSpec`, `UpdateSelectionPlan`, `FallbackReason`, `UpdateTrustConfig`).
- **Manifest verification:** `app/src/main/java/app/gyrolet/mpvrx/domain/update/UpdateManifestVerifier.kt` (`SUPPORTED_SCHEMA_VERSION = 1`).
- **Selection engine:** `app/src/main/java/app/gyrolet/mpvrx/domain/update/SmartUpdateSelector.kt`.
- **Download, reconstruction & install:** `UpdateManager.kt`, `UpdateWork.kt`, `UpdateInstaller.kt`, `UpdateNotifications.kt`, `UpdateViewModel.kt`, `UpdateSheet.kt`.
- **Release tooling:** `scripts/smart_update_release.py`, `scripts/ManifestSigner.java`, `.github/workflows/release.yml`.

### Mandatory Runtime Invariants (Do Not Break)
1. **Exact artifact identity:** Delta eligibility must match the installed base APK by **SHA-256 digest, byte size, `versionCode`, ABI, and variant** — never by `versionName` alone.
2. **Downgrade & cert guard:** Reject manifests where `targetVersionCode <= installed.versionCode` or `signerCertSha256` does not match the pinned official signer.
3. **Bounded native safety:** Keep pre-patch header validation (`oldDataSize`, `newDataSize`, `stepMemSize <= 16 MiB`, `compressType ∈ {"", "zlib"}`), strict sequential output write cap, and automatic output deletion on error in `frame_hpatch_jni.c`.
4. **Savings & storage gates:** Require at least `max(30%, manifest.minimumSavingsPercent)` download savings and usable temp storage `>= max(patch.requiredTempBytes, fullSize + patchSize + 32 MiB)`.
5. **Resilient downloads & post-reconstruction verification:** Preserve `ETag`/`If-Range` download resumption, failed-patch SHA-256 tracking, full reconstructed APK SHA-256 verification, and `PackageManager` validation (`packageName`, `versionCode`, signing certificate) prior to installation.
6. **Full-APK fallback:** Automatically select the full APK for missing/untrusted manifests, split-APK installs, unavailable `libframepatch.so`, modified/mismatched installed APKs, missing/unsupported patches, insufficient savings/storage, or previously failed patch hashes. When a Smart Update download or reconstruction fails mid-flight, surface explicit user confirmation (`FALLBACK_REQUIRED`) before switching to the full APK, and always keep the user-selectable full-APK option available.

---

## 3. Signing Requirements & Cryptographic Trust

- **Official release signing identity:** `CN=Frame, O=A67med, C=EG` (RSA-4096).
  - Pinned SPKI public key: `UpdateManifestVerifier.OFFICIAL_PUBLIC_KEY_SPKI_B64` (SPKI SHA-256 `283a8a510b7d796055e0bdf5d45491ddc549fd9fb8f9464867518e239da8bdcd`).
  - Pinned certificate digest: `UpdateManifestVerifier.OFFICIAL_CERT_SHA256` (`35501291961d2000a3b38c8186afd7b760563ae076ded46041b58dff6a09c021`).
- **Do not rotate or replace signing keys** or alter the pinned constants without an explicit key-rotation migration plan.
- **Manifest signature format:** `scripts/ManifestSigner.java` signs and verifies `update-manifest.json` using `SHA256withRSA` over `"Frame-Update-Manifest-v1\0" + manifestBytes`, writing Base64 to `update-manifest.json.sig`.
- **Credential sources:**
  - **Local builds & signing:** gitignored `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) or env vars `FRAME_KEYSTORE_PATH`, `FRAME_KEYSTORE_PASSWORD`, `FRAME_KEY_ALIAS`, `FRAME_KEY_PASSWORD`.
  - **GitHub Actions (`.github/workflows/release.yml`):** repository secrets `FRAME_KEYSTORE_BASE64`, `FRAME_KEYSTORE_PASSWORD`, `FRAME_KEY_ALIAS`, `FRAME_KEY_PASSWORD`. The workflow intentionally fails closed if any secret is unset and scrubs the temporary keystore in `if: always()`.

---

## 4. Backward Compatibility Rules

- **Always ship the full signed APK:** Every stable release must include `Frame-v<X.Y.Z>-<abi>.apk` (currently `arm64-v8a`), `update-manifest.json`, and `update-manifest.json.sig`.
- **Legacy clients (`< v0.7.5`):** Pre-`0.7.5` installs lack `libframepatch.so` and upgrade via the full APK. Keep `--min-source-version 0.7.5` in release generation so patches are only generated for Smart-Update-capable versions.
- **Direct patches only:** Generate direct source-to-target `.hdiff` patches from up to `--max-history 5` (configurable) recent eligible stable releases (`>= 0.7.5`). Never require chained multi-hop patching.
- **Schema & format stability:** Preserve `schemaVersion = 1` and `patchFormat = "hdiffpatch-zlib"` (`patchFormatVersion = 1`). Any future breaking format/schema change must remain backward-compatible with older clients via safe full-APK fallback.

---

## 5. Patch Generation & Release Workflow

### Automated Workflow (`.github/workflows/release.yml`)
- Triggered by pushing a stable semver tag (`v*.*.*`) or manually via `workflow_dispatch` (`tag`, `publish`, `max_history=5`, `min_savings=0.30`).
- Runs unit tests, release lint, signed `arm64-v8a` release build, `zipalign -c -P 16 4`, `apksigner verify`, `scripts/smart_update_release.py`, and stages a **draft** GitHub release (promotes to latest only if `publish=true`).
- Note: Requires `FRAME_KEYSTORE_*` repository secrets in GitHub Actions settings.

### Release Generator (`scripts/smart_update_release.py`)
- Inspects target signed APK(s) with `aapt2` and `apksigner`, verifying `versionName` matches `--tag` and signer consistency.
- Downloads up to `--max-history` (default `5`) eligible historical stable APKs (`>= --min-source-version`, default `0.7.5`), verifying SHA-256 digest, package ID, ABI, `versionCode`, and matching `signerCertSha256`.
- Uses pinned `HDiffPatch v5.1.3` binaries (verified by hardcoded archive SHA-256) to create `Frame-v<src>-to-v<dst>-standard-<abi>.hdiff` via `hdiffz -f -SD -c-zlib`.
- Reconstructs each target APK with `hpatchz -f -s-2m`, verifies byte-for-byte SHA-256 equality + `apksigner verify`, and drops any patch failing verification or saving `< --min-savings` (default `0.30`).
- Writes `update-manifest.json` and signs/verifies `update-manifest.json.sig` via `scripts/ManifestSigner.java`.

### Local Release Fallback (When CI Signing Secrets Are Unset)
1. Bump `stableVersionCode` and `stableVersionName` in `app/build.gradle.kts`, update `CHANGELOG.md`, commit, and push to `main`.
2. Wait for `Frame Android CI` (`.github/workflows/build.yml`) to pass completely on that exact `HEAD` commit.
3. Build the final exact-commit signed APK:
   ```bash
   ./gradlew :app:assembleStandardRelease -PtargetAbi=arm64-v8a
   ```
4. Verify alignment and signing (`zipalign -c -P 16 4` and `apksigner verify --verbose --print-certs`).
5. Generate and sign the release bundle into a temporary directory outside the repo:
   ```bash
   python3 scripts/smart_update_release.py \
     --tag vX.Y.Z \
     --apk app/build/outputs/apk/standard/release/app-standard-arm64-v8a-release.apk \
     --output-dir <staging-dir>
   ```
6. Independently verify `update-manifest.json.sig` against `UpdateManifestVerifier.OFFICIAL_PUBLIC_KEY_SPKI_B64` using `java scripts/ManifestSigner.java verify`.
7. Stage a draft GitHub release (`gh release create vX.Y.Z --draft --target main ...`), verify all uploaded asset sizes and SHA-256 digests, then promote with `gh release edit vX.Y.Z --draft=false --latest` and verify `/releases/latest`.

---

## 6. Mandatory Verification Checklists

### Before Committing Changes Affecting Updates, Native Code, or Release Tooling
- Unit tests & release lint:
  ```bash
  ./gradlew :app:testStandardDebugUnitTest :app:lintStandardRelease -PtargetAbi=arm64-v8a
  ```
  (Includes `UpdateManifestVerifierTest` and `SmartUpdateSelectorTest`.)
- Minified release build (validates CMake/NDK native build + R8 keep rules):
  ```bash
  ./gradlew :app:assembleStandardRelease -PtargetAbi=arm64-v8a
  ```
- Instrumentation tests on Android emulator (`x86_64`) when touching updater, native patcher, persistence, or UI motion:
  ```bash
  ./gradlew :app:connectedStandardDebugAndroidTest -PtargetAbi=x86_64
  ```
  (Includes `SmartUpdateInstrumentationTest`, `SmartUpdateReconstructionTest`, `FrameV075UiMotionTest`, and Room persistence/upgrade tests.)
- Release tooling tests when touching `scripts/` (signs with a throwaway key; downloads the pinned HDiffPatch once, or set `FRAME_HDIFFPATCH_DIR`):
  ```bash
  python3 -m unittest discover -s scripts/tests
  ```
- New Room schema versions: add the migration to `FrameDatabase.MIGRATIONS` or `MPVRX_MIGRATIONS` (the app and the tests both use these lists) and commit the exported schema.

### Before Publishing Any Release
- `Frame Android CI` (`verify` plus both `persistence` jobs: "Android persistence tests" and "Android interface, player and updater tests") is green on the exact release commit.
- Final APK passes `aapt2 dump badging` (`com.a67med.frame`, matching `versionCode`/`versionName`, `arm64-v8a`), `zipalign -c -P 16 4`, and `apksigner verify` with the official certificate (`35501291961d2000a3b38c8186afd7b760563ae076ded46041b58dff6a09c021`).
- Every published `.hdiff` patch was reconstructed and SHA-256/`apksigner`-verified by `smart_update_release.py`.
- `update-manifest.json.sig` passes verification against `UpdateManifestVerifier.OFFICIAL_PUBLIC_KEY_SPKI_B64`.
- All uploaded GitHub Release assets match staged file sizes and SHA-256 digests before promoting from draft to latest.
