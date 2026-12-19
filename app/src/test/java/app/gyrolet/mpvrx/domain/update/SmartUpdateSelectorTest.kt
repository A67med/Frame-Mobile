// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.domain.update

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SmartUpdateSelectorTest {
  private val tag = "v0.7.8"
  private val prefix = "https://github.com/A67med/Frame-Mobile/releases/download/"
  private val certSha = "1".repeat(64)
  private val fullSha = "2".repeat(64)
  private val srcShaV075 = "3".repeat(64)
  private val patchShaV075 = "4".repeat(64)
  private val fullSize = 64_000_000L
  private val patchSize = 5_000_000L

  private val fullAsset =
    Asset(
      downloadUrl = "$prefix$tag/Frame-v0.7.8-arm64-v8a.apk",
      name = "Frame-v0.7.8-arm64-v8a.apk",
      size = fullSize,
      contentType = "application/vnd.android.package-archive",
      digest = "sha256:$fullSha",
    )

  private val patchAsset =
    Asset(
      downloadUrl = "$prefix$tag/Frame-v0.7.5-to-v0.7.8-standard-arm64-v8a.hdiff",
      name = "Frame-v0.7.5-to-v0.7.8-standard-arm64-v8a.hdiff",
      size = patchSize,
      contentType = "application/octet-stream",
      digest = "sha256:$patchShaV075",
    )

  private val release =
    Release(
      tagName = tag,
      name = "Frame Mobile $tag",
      body = "Notes",
      publishedAt = "2026-12-08T00:00:00Z",
      assets = listOf(fullAsset, patchAsset),
    )

  private fun installed(
    versionCode: Long = 9L,
    sha: String = srcShaV075,
    size: Long = 63_400_000L,
    isSplit: Boolean = false,
    abi: String? = "arm64-v8a",
    signer: String? = certSha,
  ) = InstalledAppIdentity(
    packageName = "com.a67med.frame",
    versionName = "0.7.5",
    versionCode = versionCode,
    variant = "standard",
    installedAbi = abi,
    isSplitInstall = isSplit,
    baseApkFile = File("base.apk"),
    baseApkSize = size,
    baseApkSha256 = sha,
    signerCertSha256 = signer,
  )

  private fun manifest(
    targetVersionCode: Long = 12L,
    patchFormat: String = NativePatchEngine.FORMAT_NAME,
    patchFormatVersion: Int = NativePatchEngine.FORMAT_VERSION,
    patchBytes: Long = patchSize,
    minimumSavings: Int = 30,
  ) = ManifestVerificationResult.Verified(
    UpdateManifest(
      schemaVersion = 1,
      minimumSavingsPercent = minimumSavings,
      packageId = "com.a67med.frame",
      targetVersionName = "0.7.8",
      targetVersionCode = targetVersionCode,
      signerCertSha256 = certSha,
      artifacts =
        listOf(
          UpdateArtifactSpec(
            variant = "standard",
            abi = "arm64-v8a",
            apkName = fullAsset.name,
            downloadUrl = fullAsset.downloadUrl,
            size = fullSize,
            sha256 = fullSha,
            patches =
              listOf(
                UpdatePatchSpec(
                  sourceVersionName = "0.7.5",
                  sourceVersionCode = 9L,
                  sourceSha256 = srcShaV075,
                  sourceSize = 63_400_000L,
                  patchFormat = patchFormat,
                  patchFormatVersion = patchFormatVersion,
                  patchName = patchAsset.name,
                  downloadUrl = patchAsset.downloadUrl,
                  patchSize = patchBytes,
                  patchSha256 = patchShaV075,
                  targetSize = fullSize,
                  targetSha256 = fullSha,
                ),
              ),
          ),
        ),
    ),
  )

  @Test
  fun selectsDirectNonConsecutiveSmartUpdateWithRealSavings() {
    val plan =
      SmartUpdateSelector.selectPlan(
        release = release,
        fullAsset = fullAsset,
        manifestResult = manifest(),
        installed = installed(),
        patchEngineAvailable = true,
        usableStorageBytes = 500_000_000L,
        failedPatchShas = emptySet(),
      )
    assertEquals(UpdateDownloadMode.SMART_DELTA, plan.mode)
    assertTrue(plan.isSmartUpdate)
    assertEquals(patchAsset, plan.patchAsset)
    assertEquals(fullSize - patchSize, plan.savingsBytes)
    assertEquals(92, plan.savingsPercent)
    assertNull(plan.fallbackReason)
  }

  @Test
  fun fallsBackCleanlyForEveryIneligibleCondition() {
    // 1. Source hash mismatch despite matching versionCode
    val hashMismatch =
      SmartUpdateSelector.selectPlan(
        release, fullAsset, manifest(), installed(sha = "f".repeat(64)), true, 500_000_000L, emptySet(),
      )
    assertEquals(UpdateDownloadMode.FULL_APK, hashMismatch.mode)
    assertEquals(FallbackReason.SOURCE_HASH_MISMATCH, hashMismatch.fallbackReason)

    // 2. Split APK installation
    val split =
      SmartUpdateSelector.selectPlan(
        release, fullAsset, manifest(), installed(isSplit = true), true, 500_000_000L, emptySet(),
      )
    assertEquals(FallbackReason.SPLIT_APK_INSTALL, split.fallbackReason)

    // 3. Patch engine unavailable
    val noEngine =
      SmartUpdateSelector.selectPlan(
        release, fullAsset, manifest(), installed(), false, 500_000_000L, emptySet(),
      )
    assertEquals(FallbackReason.PATCH_ENGINE_UNAVAILABLE, noEngine.fallbackReason)

    // 4. Unsupported patch format
    val badFmt =
      SmartUpdateSelector.selectPlan(
        release, fullAsset, manifest(patchFormat = "unknown-v2"), installed(), true, 500_000_000L, emptySet(),
      )
    assertEquals(FallbackReason.UNSUPPORTED_PATCH_FORMAT, badFmt.fallbackReason)

    // 5. Previously failed patch is never retried
    val prevFailed =
      SmartUpdateSelector.selectPlan(
        release, fullAsset, manifest(), installed(), true, 500_000_000L, setOf(patchShaV075),
      )
    assertEquals(FallbackReason.PREVIOUS_PATCH_FAILED, prevFailed.fallbackReason)

    // 6. Savings below 30% threshold (48 MB patch vs 64 MB full = 25% savings)
    val bigPatchSize = 48_000_000L
    val bigPatchAsset = patchAsset.copy(size = bigPatchSize)
    val belowThreshold =
      SmartUpdateSelector.selectPlan(
        release.copy(assets = listOf(fullAsset, bigPatchAsset)),
        fullAsset,
        manifest(patchBytes = bigPatchSize),
        installed(),
        true,
        500_000_000L,
        emptySet(),
      )
    assertEquals(FallbackReason.SAVINGS_BELOW_THRESHOLD, belowThreshold.fallbackReason)

    // 7. Insufficient temporary storage
    val lowStorage =
      SmartUpdateSelector.selectPlan(
        release, fullAsset, manifest(), installed(), true, 20_000_000L, emptySet(),
      )
    assertEquals(FallbackReason.INSUFFICIENT_STORAGE, lowStorage.fallbackReason)

    // 8. Missing or untrusted manifest
    val noManifest =
      SmartUpdateSelector.selectPlan(
        release, fullAsset, null, installed(), true, 500_000_000L, emptySet(),
      )
    assertEquals(FallbackReason.MANIFEST_UNAVAILABLE, noManifest.fallbackReason)

    // 9. User explicitly requested Full APK
    val userFull =
      SmartUpdateSelector.selectPlan(
        release, fullAsset, manifest(), installed(), true, 500_000_000L, emptySet(), forceFullApk = true,
      )
    assertEquals(FallbackReason.USER_REQUESTED_FULL, userFull.fallbackReason)

    // 10. Wrong ABI / variant
    val wrongAbi =
      SmartUpdateSelector.selectPlan(
        release, fullAsset, manifest(), installed(abi = "universal"), true, 500_000_000L, emptySet(),
      )
    assertEquals(FallbackReason.NO_COMPATIBLE_PATCH, wrongAbi.fallbackReason)

    // 11. Downgrade attempt
    val downgrade =
      SmartUpdateSelector.selectPlan(
        release, fullAsset, manifest(targetVersionCode = 9L), installed(versionCode = 9L), true, 500_000_000L, emptySet(),
      )
    assertEquals(FallbackReason.MANIFEST_UNTRUSTED, downgrade.fallbackReason)
  }

  @Test
  fun requiresKnownIdentityStorageAndPublishedPatch() {
    fun select(
      identity: InstalledAppIdentity = installed(),
      space: Long = 500_000_000L,
      assets: List<Asset> = release.assets,
    ) = SmartUpdateSelector.selectPlan(
      release.copy(assets = assets), fullAsset, manifest(), identity, true, space, emptySet(),
    )

    assertFalse(select(installed(abi = null)).isSmartUpdate)
    assertFalse(select(installed(signer = null)).isSmartUpdate)
    assertFalse(select(installed().copy(packageName = "other.app")).isSmartUpdate)
    assertFalse(select(installed().copy(variant = "other")).isSmartUpdate)
    assertFalse(select(assets = listOf(fullAsset)).isSmartUpdate)
    assertFalse(select(space = -1).isSmartUpdate)
    val minimum = fullSize + patchSize + SmartUpdateSelector.TEMP_STORAGE_HEADROOM_BYTES
    assertFalse(select(space = minimum - 1).isSmartUpdate)
    assertTrue(select(space = minimum).isSmartUpdate)
  }

  @Test
  fun customThresholdCannotLowerSavingsFloor() {
    val large = patchAsset.copy(size = 45_000_000L)
    val plan = SmartUpdateSelector.selectPlan(
      release.copy(assets = listOf(fullAsset, large)), fullAsset, manifest(patchBytes = large.size, minimumSavings = 0),
      installed(), true, 500_000_000L, emptySet(), minSavingsRatio = 0.0,
    )
    assertEquals(FallbackReason.SAVINGS_BELOW_THRESHOLD, plan.fallbackReason)
  }

  @Test
  fun preservesAuthenticatedTargetSha256OnFullFallbackAndSmartDelta() {
    val fullWithoutGithubDigest = fullAsset.copy(digest = null)
    val deltaPlan =
      SmartUpdateSelector.selectPlan(
        release = release.copy(assets = listOf(fullWithoutGithubDigest, patchAsset)),
        fullAsset = fullWithoutGithubDigest,
        manifestResult = manifest(),
        installed = installed(),
        patchEngineAvailable = true,
        usableStorageBytes = 500_000_000L,
        failedPatchShas = emptySet(),
      )
    assertEquals(UpdateDownloadMode.SMART_DELTA, deltaPlan.mode)
    assertEquals(fullSha, deltaPlan.targetSha256)

    val fullFallbackPlan =
      SmartUpdateSelector.selectPlan(
        release = release.copy(assets = listOf(fullWithoutGithubDigest, patchAsset)),
        fullAsset = fullWithoutGithubDigest,
        manifestResult = manifest(),
        installed = installed(),
        patchEngineAvailable = false,
        usableStorageBytes = 500_000_000L,
        failedPatchShas = emptySet(),
      )
    assertEquals(UpdateDownloadMode.FULL_APK, fullFallbackPlan.mode)
    assertEquals(fullSha, fullFallbackPlan.targetSha256)
  }

  @Test
  fun normalizesFailedPatchHashesCaseInsensitivelyAndRejectsMalformedPatchDigest() {
    val upperFailed =
      SmartUpdateSelector.selectPlan(
        release = release,
        fullAsset = fullAsset,
        manifestResult = manifest(),
        installed = installed(),
        patchEngineAvailable = true,
        usableStorageBytes = 500_000_000L,
        failedPatchShas = setOf(patchShaV075.uppercase()),
      )
    assertEquals(FallbackReason.PREVIOUS_PATCH_FAILED, upperFailed.fallbackReason)

    val malformedPatchAsset = patchAsset.copy(digest = "md5:not-a-sha256")
    val rejectedMalformed =
      SmartUpdateSelector.selectPlan(
        release = release.copy(assets = listOf(fullAsset, malformedPatchAsset)),
        fullAsset = fullAsset,
        manifestResult = manifest(),
        installed = installed(),
        patchEngineAvailable = true,
        usableStorageBytes = 500_000_000L,
        failedPatchShas = emptySet(),
      )
    assertEquals(UpdateDownloadMode.FULL_APK, rejectedMalformed.mode)
    assertEquals(FallbackReason.NO_COMPATIBLE_PATCH, rejectedMalformed.fallbackReason)
  }
}
