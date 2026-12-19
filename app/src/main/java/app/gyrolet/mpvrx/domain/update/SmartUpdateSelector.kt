/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Pure Smart Update eligibility & smallest-safe-artifact selection engine.
 */

package app.gyrolet.mpvrx.domain.update

import kotlin.math.roundToInt

object SmartUpdateSelector {
  const val TEMP_STORAGE_HEADROOM_BYTES: Long = 32L * 1024L * 1024L

  fun selectPlan(
    release: Release,
    fullAsset: Asset,
    manifestResult: ManifestVerificationResult?,
    installed: InstalledAppIdentity,
    patchEngineAvailable: Boolean,
    usableStorageBytes: Long,
    failedPatchShas: Set<String>,
    minSavingsRatio: Double = UpdateTrustConfig.DEFAULT_MIN_SAVINGS_RATIO,
    forceFullApk: Boolean = false,
  ): UpdateSelectionPlan {
    fun fullFallback(
      reason: FallbackReason,
      targetVersionCode: Long? = null,
      targetSha256: String? = fullAsset.expectedSha256,
    ): UpdateSelectionPlan =
      UpdateSelectionPlan(
        release = release,
        mode = UpdateDownloadMode.FULL_APK,
        fullAsset = fullAsset,
        targetVersionCode = targetVersionCode,
        targetSha256 = targetSha256,
        installedSha256 = installed.baseApkSha256,
        fallbackReason = reason,
      )

    val verifiedManifest = (manifestResult as? ManifestVerificationResult.Verified)?.manifest
    val verifiedArtifactSha256 =
      verifiedManifest?.artifacts?.firstOrNull { candidate ->
        candidate.variant.equals(installed.variant, ignoreCase = true) &&
          candidate.apkName == fullAsset.name &&
          candidate.downloadUrl == fullAsset.downloadUrl &&
          candidate.size == fullAsset.size &&
          (fullAsset.expectedSha256 == null || candidate.sha256.equals(fullAsset.expectedSha256, ignoreCase = true)) &&
          (installed.installedAbi == null || candidate.abi == installed.installedAbi)
      }?.sha256?.lowercase() ?: fullAsset.expectedSha256

    if (forceFullApk) {
      return fullFallback(
        reason = FallbackReason.USER_REQUESTED_FULL,
        targetVersionCode = verifiedManifest?.targetVersionCode,
        targetSha256 = verifiedArtifactSha256,
      )
    }

    if (manifestResult == null) {
      return fullFallback(FallbackReason.MANIFEST_UNAVAILABLE)
    }

    if (manifestResult is ManifestVerificationResult.Rejected) {
      return fullFallback(manifestResult.reason)
    }

    val manifest = (manifestResult as ManifestVerificationResult.Verified).manifest

    // Guard against downgrade or same-versionCode updates.
    if (manifest.targetVersionCode <= installed.versionCode) {
      return fullFallback(FallbackReason.MANIFEST_UNTRUSTED, manifest.targetVersionCode, verifiedArtifactSha256)
    }

    if (installed.packageName != manifest.packageId ||
      !installed.signerCertSha256.equals(manifest.signerCertSha256, ignoreCase = true)
    ) {
      return fullFallback(FallbackReason.MANIFEST_UNTRUSTED, manifest.targetVersionCode, verifiedArtifactSha256)
    }

    if (installed.isSplitInstall || installed.baseApkFile == null || installed.baseApkSha256 == null) {
      return fullFallback(FallbackReason.SPLIT_APK_INSTALL, manifest.targetVersionCode, verifiedArtifactSha256)
    }

    if (!patchEngineAvailable) {
      return fullFallback(FallbackReason.PATCH_ENGINE_UNAVAILABLE, manifest.targetVersionCode, verifiedArtifactSha256)
    }

    // Match the exact target artifact corresponding to the selected full APK.
    val artifact =
      manifest.artifacts.firstOrNull { candidate ->
        candidate.variant.equals(installed.variant, ignoreCase = true) &&
          candidate.apkName == fullAsset.name &&
          candidate.downloadUrl == fullAsset.downloadUrl &&
          candidate.size == fullAsset.size &&
          (fullAsset.expectedSha256 == null || candidate.sha256.equals(fullAsset.expectedSha256, ignoreCase = true)) &&
          candidate.abi == installed.installedAbi
      } ?: return fullFallback(FallbackReason.NO_COMPATIBLE_PATCH, manifest.targetVersionCode, verifiedArtifactSha256)

    val artifactSha256 = artifact.sha256.lowercase()
    if (artifact.patches.isEmpty()) {
      return fullFallback(FallbackReason.NO_COMPATIBLE_PATCH, manifest.targetVersionCode, artifactSha256)
    }

    // Locate patches matching the exact installed APK SHA-256 & byte size (never by versionName alone).
    val exactSourceMatches =
      artifact.patches.filter { patch ->
        patch.sourceSha256.equals(installed.baseApkSha256, ignoreCase = true) &&
          patch.sourceSize == installed.baseApkSize &&
          patch.sourceVersionCode == installed.versionCode
      }

    if (exactSourceMatches.isEmpty()) {
      val versionMatchesOnly = artifact.patches.any { it.sourceVersionCode == installed.versionCode }
      val reason = if (versionMatchesOnly) FallbackReason.SOURCE_HASH_MISMATCH else FallbackReason.NO_COMPATIBLE_PATCH
      return fullFallback(reason, manifest.targetVersionCode, artifactSha256)
    }

    val supportedFormatMatches =
      exactSourceMatches.filter { patch ->
        patch.patchFormat == NativePatchEngine.FORMAT_NAME &&
          patch.patchFormatVersion == NativePatchEngine.FORMAT_VERSION
      }
    if (supportedFormatMatches.isEmpty()) {
      return fullFallback(FallbackReason.UNSUPPORTED_PATCH_FORMAT, manifest.targetVersionCode, artifactSha256)
    }

    val normalizedFailedShas = failedPatchShas.mapTo(HashSet(failedPatchShas.size)) { it.trim().lowercase() }
    val nonFailedMatches =
      supportedFormatMatches.filterNot { patch ->
        patch.patchSha256.lowercase() in normalizedFailedShas
      }
    if (nonFailedMatches.isEmpty()) {
      return fullFallback(FallbackReason.PREVIOUS_PATCH_FAILED, manifest.targetVersionCode, artifactSha256)
    }

    // Pair each eligible patch with its actual published GitHub Release asset and pick the smallest safe option.
    val effectiveMinRatio = maxOf(UpdateTrustConfig.DEFAULT_MIN_SAVINGS_RATIO, minSavingsRatio, manifest.minimumSavingsPercent / 100.0)
    var sawBelowThreshold = false
    var sawInsufficientStorage = false

    val candidates =
      nonFailedMatches
        .mapNotNull { patch ->
          val releaseAsset =
            release.assets.firstOrNull { asset ->
              asset.name == patch.patchName &&
                asset.downloadUrl == patch.downloadUrl &&
                asset.size == patch.patchSize &&
                (asset.digest == null || asset.expectedSha256 != null) &&
                (asset.expectedSha256 == null || asset.expectedSha256.equals(patch.patchSha256, ignoreCase = true))
            } ?: return@mapNotNull null

          val savingsBytes = fullAsset.size - patch.patchSize
          val savingsRatio = savingsBytes.toDouble() / fullAsset.size.toDouble()
          if (savingsRatio < effectiveMinRatio) {
            sawBelowThreshold = true
            return@mapNotNull null
          }

          val requiredSpace =
            maxOf(
              patch.requiredTempBytes,
              fullAsset.size + patch.patchSize + TEMP_STORAGE_HEADROOM_BYTES,
            )
          if (usableStorageBytes < requiredSpace) {
            sawInsufficientStorage = true
            return@mapNotNull null
          }

          Triple(patch, releaseAsset, savingsBytes)
        }.sortedBy { it.first.patchSize }

    val best = candidates.firstOrNull()
    if (best == null) {
      val reason =
        when {
          sawInsufficientStorage -> FallbackReason.INSUFFICIENT_STORAGE
          sawBelowThreshold -> FallbackReason.SAVINGS_BELOW_THRESHOLD
          else -> FallbackReason.NO_COMPATIBLE_PATCH
        }
      return fullFallback(reason, manifest.targetVersionCode, artifactSha256)
    }

    val (bestPatch, bestAsset, savingsBytes) = best
    val savingsPercent = ((savingsBytes.toDouble() / fullAsset.size.toDouble()) * 100.0).roundToInt().coerceIn(1, 99)

    return UpdateSelectionPlan(
      release = release,
      mode = UpdateDownloadMode.SMART_DELTA,
      fullAsset = fullAsset,
      patchAsset = bestAsset,
      patchSpec = bestPatch,
      targetVersionCode = manifest.targetVersionCode,
      targetSha256 = artifactSha256,
      installedSha256 = installed.baseApkSha256,
      savingsBytes = savingsBytes,
      savingsPercent = savingsPercent,
      fallbackReason = null,
    )
  }
}
