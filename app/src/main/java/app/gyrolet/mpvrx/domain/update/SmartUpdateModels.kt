/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Smart Updates data models, trust configuration, and fallback diagnostics.
 */

package app.gyrolet.mpvrx.domain.update

import kotlinx.serialization.Serializable
import java.io.File

@Serializable
data class UpdateManifest(
  val schemaVersion: Int,
  val generatedAt: String = "",
  val packageId: String,
  val targetVersionName: String,
  val targetVersionCode: Long,
  val minSdk: Int = 26,
  val minimumSavingsPercent: Int = 30,
  val signerCertSha256: String,
  val artifacts: List<UpdateArtifactSpec> = emptyList(),
)

@Serializable
data class UpdateArtifactSpec(
  val variant: String,
  val abi: String,
  val apkName: String,
  val downloadUrl: String,
  val size: Long,
  val sha256: String,
  val patches: List<UpdatePatchSpec> = emptyList(),
)

@Serializable
data class UpdatePatchSpec(
  val sourceVersionName: String,
  val sourceVersionCode: Long,
  val sourceSha256: String,
  val sourceSize: Long,
  val patchFormat: String,
  val patchFormatVersion: Int = 1,
  val patchName: String,
  val downloadUrl: String,
  val patchSize: Long,
  val patchSha256: String,
  val targetSize: Long,
  val targetSha256: String,
  val requiredTempBytes: Long = 0L,
  val maxMemoryBytes: Long = NativePatchEngine.MAX_STEP_MEM_BYTES,
)

@Serializable
enum class UpdateDownloadMode {
  SMART_DELTA,
  FULL_APK,
}

@Serializable
enum class FallbackReason(val userMessage: String) {
  MANIFEST_UNAVAILABLE("Smart Update metadata is unavailable for this release."),
  MANIFEST_UNTRUSTED("Smart Update metadata could not be verified."),
  SPLIT_APK_INSTALL("This installation uses split APKs and requires a full update."),
  PATCH_ENGINE_UNAVAILABLE("Differential patching is unavailable on this device."),
  SOURCE_HASH_MISMATCH("The installed app differs from the official release build."),
  NO_COMPATIBLE_PATCH("No direct Smart Update patch is available for your installed version."),
  UNSUPPORTED_PATCH_FORMAT("This update uses a newer patch format than this version supports."),
  SAVINGS_BELOW_THRESHOLD("A full APK download is already nearly the same size as a patch."),
  INSUFFICIENT_STORAGE("Not enough temporary storage is available for differential reconstruction."),
  PREVIOUS_PATCH_FAILED("The Smart Update patch previously failed verification on this device."),
  PATCH_DOWNLOAD_OR_VERIFY_FAILED("The Smart Update patch could not be downloaded or verified."),
  RECONSTRUCTION_FAILED("Could not reconstruct the update cleanly from the installed APK."),
  INCOMPATIBLE_SDK("This update requires a newer version of Android."),
  USER_REQUESTED_FULL("Full APK update selected."),
}

@Serializable
data class UpdateSelectionPlan(
  val release: Release,
  val mode: UpdateDownloadMode,
  val fullAsset: Asset,
  val patchAsset: Asset? = null,
  val patchSpec: UpdatePatchSpec? = null,
  val targetVersionCode: Long? = null,
  val targetSha256: String? = null,
  val installedSha256: String? = null,
  val savingsBytes: Long = 0L,
  val savingsPercent: Int = 0,
  val fallbackReason: FallbackReason? = null,
) {
  val activeDownloadSize: Long
    get() = if (mode == UpdateDownloadMode.SMART_DELTA && patchAsset != null) patchAsset.size else fullAsset.size

  val isSmartUpdate: Boolean
    get() = mode == UpdateDownloadMode.SMART_DELTA && patchAsset != null && patchSpec != null
}

data class DownloadProgress(
  val stage: UpdateStage,
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = -1L,
  val progressPercent: Float = -1f,
)

@Serializable
internal data class DownloadResumeMeta(
  val url: String,
  val expectedSize: Long,
  val expectedSha256: String? = null,
  val etag: String? = null,
  val lastModified: String? = null,
  val createdAtMs: Long = 0L,
)

data class InstalledAppIdentity(
  val packageName: String,
  val versionName: String,
  val versionCode: Long,
  val variant: String,
  val installedAbi: String?,
  val isSplitInstall: Boolean,
  val baseApkFile: File?,
  val baseApkSize: Long,
  val baseApkSha256: String?,
  val signerCertSha256: String?,
)

data class UpdateTrustConfig(
  val releaseApiUrl: String = DEFAULT_STABLE_RELEASE_URL,
  val allowedDownloadUrlPrefix: String = DEFAULT_DOWNLOAD_URL_PREFIX,
  val pinnedPublicKeyBase64: String = UpdateManifestVerifier.OFFICIAL_PUBLIC_KEY_SPKI_B64,
  val pinnedKeyAlgorithm: String = "RSA",
  val pinnedSignerCertSha256: String = UpdateManifestVerifier.OFFICIAL_CERT_SHA256,
  val expectedPackageName: String = OFFICIAL_PACKAGE_NAME,
  val minSavingsRatio: Double = DEFAULT_MIN_SAVINGS_RATIO,
  val requireManifestSignature: Boolean = true,
) {
  companion object {
    const val OFFICIAL_PACKAGE_NAME = "com.a67med.frame"
    const val DEFAULT_STABLE_RELEASE_URL = "https://api.github.com/repos/A67med/Frame-Mobile/releases/latest"
    const val DEFAULT_DOWNLOAD_URL_PREFIX = "https://github.com/A67med/Frame-Mobile/releases/download/"
    const val DEFAULT_MIN_SAVINGS_RATIO = 0.30
    const val MANIFEST_ASSET_NAME = "update-manifest.json"
    const val MANIFEST_SIG_ASSET_NAME = "update-manifest.json.sig"
    const val MAX_MANIFEST_BYTES = 256 * 1024
    const val MAX_SIG_BYTES = 4 * 1024
    const val MAX_APK_BYTES = 512L * 1024L * 1024L
  }
}
