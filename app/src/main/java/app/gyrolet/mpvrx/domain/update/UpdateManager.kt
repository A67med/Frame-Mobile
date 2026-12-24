/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.domain.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import app.gyrolet.mpvrx.BuildConfig
import app.gyrolet.mpvrx.network.SharedHttpClient
import app.gyrolet.mpvrx.network.awaitResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Signals that the resuming attempt must be abandoned and retried without a Range header. */
private object RetryWithoutRangeSignal : IOException("Stored partial is not resumable")

/** Signals a differential patch failure that requires user-confirmed full-APK fallback. */
class SmartPatchFallbackException(
  val reason: FallbackReason,
  val patchSha256: String?,
  message: String,
  cause: Throwable? = null,
  val deterministicFailure: Boolean = true,
) : IOException(message, cause)

/** Signals insufficient local storage so workers fail fast instead of retrying with backoff. */
internal class InsufficientStorageException(message: String) : IOException(message)

/** Signals deterministic full-APK package/signature rejection so workers do not re-download 3x. */
internal class PackageVerificationException(
  message: String,
  cause: Throwable? = null,
) : IOException(message, cause)

class UpdateManager(
  private val context: Context,
  client: OkHttpClient = SharedHttpClient.base,
  private val trustConfig: UpdateTrustConfig = UpdateTrustConfig(),
  private val failedPatchStore: () -> Set<String> = { UpdateWork.failedPatchShas(context) },
  private val patchEngineAvailable: () -> Boolean = { NativePatchEngine.isAvailable() },
  private val installedApp: (() -> InstalledAppIdentity)? = null,
  private val usableSpace: (File) -> Long = { it.usableSpace },
) {
  private val client: OkHttpClient =
    if (client.followSslRedirects) {
      client.newBuilder().followSslRedirects(false).build()
    } else {
      client
    }
  private val json =
    Json {
      ignoreUnknownKeys = true
      coerceInputValues = true
    }

  suspend fun checkForUpdate(): Release? {
    val release = getLatestRelease(trustConfig.releaseApiUrl)
    if (release.draft || release.prerelease) return null
    val installedVersion = BuildConfig.VERSION_NAME.substringBefore('-')
    if (!isValidStableVersion(release.tagName) || !isValidStableVersion(installedVersion)) return null
    if (!isNewerStableVersion(release.tagName, installedVersion)) return null
    if (selectUpdateAsset(release) == null) throw NoCompatiblePackage()
    return release
  }

  /**
   * Checks GitHub for the latest eligible stable release and produces a verified [UpdateSelectionPlan]
   * (either Smart Differential Update or Full APK Update with explicit fallback reason).
   */
  suspend fun checkForUpdatePlan(forceFullApk: Boolean = false): UpdateSelectionPlan? {
    val release = checkForUpdate() ?: return null
    val plan = evaluateUpdatePlan(release, forceFullApk = forceFullApk)
    // Reject manifest-declared incompatible Android SDK levels or downgrades / same-versionCode releases.
    if (plan.fallbackReason == FallbackReason.INCOMPATIBLE_SDK) {
      return null
    }
    val installedVersionCode = installedVersionCode()
    if (plan.targetVersionCode != null && plan.targetVersionCode <= installedVersionCode) {
      return null
    }
    return plan
  }

  suspend fun evaluateUpdatePlan(
    release: Release,
    forceFullApk: Boolean = false,
  ): UpdateSelectionPlan =
    withContext(Dispatchers.IO) {
      pruneExpiredArtifacts(skipActiveReconstruct = UpdateWork.downloadMutex.isLocked)
      val installed = inspectInstalledApp()
      val fullAsset =
        selectUpdateAsset(release, preferredAbi = installed.installedAbi)
          ?: throw NoCompatiblePackage()

      val manifestResult = fetchAndVerifyManifest(release)
      val updatesDir = updatesDirectory().apply { mkdirs() }
      val usableSpace = runCatching { updatesDir.usableSpace }.getOrDefault(-1L)

      SmartUpdateSelector.selectPlan(
        release = release,
        fullAsset = fullAsset,
        manifestResult = manifestResult,
        installed = installed,
        patchEngineAvailable = patchEngineAvailable(),
        usableStorageBytes = usableSpace,
        failedPatchShas = failedPatchStore(),
        minSavingsRatio = trustConfig.minSavingsRatio,
        forceFullApk = forceFullApk,
      )
    }

  internal fun isInstalledRelease(release: Release): Boolean {
    val installedVersion = BuildConfig.VERSION_NAME.substringBefore('-')
    val releaseVersion = release.tagName.removePrefix("v")
    if (releaseVersion == installedVersion) return true
    return isValidStableVersion(release.tagName) &&
      isValidStableVersion(installedVersion) &&
      !isNewerStableVersion(release.tagName, installedVersion)
  }

  private suspend fun getLatestRelease(url: String): Release =
    withContext(Dispatchers.IO) {
      val request =
        Request
          .Builder()
          .url(url)
          .header("Cache-Control", "no-cache")
          .build()
      client.newCall(request).awaitResponse().use { response ->
        if (!response.isSuccessful) throw IOException("Unexpected code $response")
        val responseBody = response.body.string()
        json.decodeFromString<Release>(responseBody)
      }
    }

  internal suspend fun fetchAndVerifyManifest(release: Release): ManifestVerificationResult? =
    withContext(Dispatchers.IO) {
      val manifestAsset =
        release.namedAsset(UpdateTrustConfig.MANIFEST_ASSET_NAME, trustConfig.allowedDownloadUrlPrefix)
          ?: return@withContext null
      if (manifestAsset.size > UpdateTrustConfig.MAX_MANIFEST_BYTES) {
        return@withContext ManifestVerificationResult.Rejected(
          FallbackReason.MANIFEST_UNTRUSTED,
          "Manifest exceeds maximum allowed size",
        )
      }
      val sigAsset =
        release.namedAsset(UpdateTrustConfig.MANIFEST_SIG_ASSET_NAME, trustConfig.allowedDownloadUrlPrefix)
      if (trustConfig.requireManifestSignature && sigAsset == null) {
        return@withContext ManifestVerificationResult.Rejected(
          FallbackReason.MANIFEST_UNTRUSTED,
          "Missing manifest signature asset",
        )
      }
      if (sigAsset != null && sigAsset.size > UpdateTrustConfig.MAX_SIG_BYTES) {
        return@withContext ManifestVerificationResult.Rejected(
          FallbackReason.MANIFEST_UNTRUSTED,
          "Manifest signature exceeds maximum allowed size",
        )
      }

      val manifestBytes =
        runCatching {
          downloadSmallAssetBytes(manifestAsset, UpdateTrustConfig.MAX_MANIFEST_BYTES)
        }.getOrElse { error ->
          if (error is kotlinx.coroutines.CancellationException) throw error
          return@withContext ManifestVerificationResult.Rejected(
            FallbackReason.MANIFEST_UNAVAILABLE,
            "Failed to download update manifest: ${error.message}",
          )
        }

      val sigString =
        sigAsset?.let { asset ->
          runCatching {
            downloadSmallAssetBytes(asset, UpdateTrustConfig.MAX_SIG_BYTES).toString(Charsets.UTF_8)
          }.getOrElse { error ->
            if (error is kotlinx.coroutines.CancellationException) throw error
            return@withContext ManifestVerificationResult.Rejected(
              FallbackReason.MANIFEST_UNTRUSTED,
              "Failed to download manifest signature: ${error.message}",
            )
          }
        }

      UpdateManifestVerifier.verifyAndParse(
        manifestBytes = manifestBytes,
        signatureBase64 = sigString,
        releaseTag = release.tagName,
        deviceSdkInt = Build.VERSION.SDK_INT,
        trustConfig = trustConfig,
      )
    }

  private suspend fun downloadSmallAssetBytes(
    asset: Asset,
    maxBytes: Int,
  ): ByteArray =
    withContext(Dispatchers.IO) {
      val request =
        Request
          .Builder()
          .url(asset.downloadUrl)
          .header("Cache-Control", "no-cache")
          .build()
      client.newCall(request).awaitResponse().use { response ->
        if (!response.isSuccessful) throw IOException("Unexpected code ${response.code} for ${asset.name}")
        val bytes =
          response.body.byteStream().use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var total = 0
            while (true) {
              val read = input.read(buf)
              if (read == -1) break
              total += read
              if (total > maxBytes) throw IOException("${asset.name} exceeded $maxBytes bytes")
              out.write(buf, 0, read)
            }
            out.toByteArray()
          }
        asset.expectedSha256?.let { expected ->
          if (sha256OfBytes(bytes) != expected) {
            throw IOException("${asset.name} digest mismatch")
          }
        }
        bytes
      }
    }

  @Suppress("DEPRECATION")
  internal fun inspectInstalledApp(): InstalledAppIdentity {
    val pm = context.packageManager
    val flags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
      } else {
        PackageManager.GET_SIGNATURES
      }
    val packageInfo = pm.getPackageInfo(context.packageName, flags)
    val appInfo = packageInfo.applicationInfo
    val isSplit = !appInfo?.splitSourceDirs.isNullOrEmpty()
    val baseApk = appInfo?.sourceDir?.let(::File)?.takeIf { it.isFile && it.canRead() && it.length() > 0L }
    val baseSha = baseApk?.let { runCatching { sha256Of(it) }.getOrNull() }
    val installedAbi = baseApk?.let { detectPackagedApkAbi(it) }
    val signerSha = extractPrimarySignerSha256(packageInfo)
    return InstalledAppIdentity(
      packageName = context.packageName,
      versionName = packageInfo.versionName?.substringBefore('-') ?: BuildConfig.VERSION_NAME.substringBefore('-'),
      versionCode = PackageInfoCompat.getLongVersionCode(packageInfo),
      variant = BuildConfig.UPDATE_APK_VARIANT,
      installedAbi = installedAbi,
      isSplitInstall = isSplit,
      baseApkFile = baseApk,
      baseApkSize = baseApk?.length() ?: 0L,
      baseApkSha256 = baseSha,
      signerCertSha256 = signerSha,
    )
  }

  private fun installedVersionCode(): Long =
    runCatching {
      val info = context.packageManager.getPackageInfo(context.packageName, 0)
      PackageInfoCompat.getLongVersionCode(info)
    }.getOrDefault(BuildConfig.VERSION_CODE.toLong())

  /** The exact APK this install would download: same distribution, and the same ABI package when known. */
  fun selectUpdateAsset(
    release: Release,
    preferredAbi: String? = null,
  ): Asset? {
    if (!BuildConfig.ENABLE_UPDATE_FEATURE) return null
    val orderedAbis =
      buildList {
        if (!preferredAbi.isNullOrBlank()) add(preferredAbi)
        addAll(Build.SUPPORTED_ABIS.toList())
      }.distinct()
    return release.standardAsset(orderedAbis, trustConfig.allowedDownloadUrlPrefix)
  }

  /** Backward-compatible full-APK download flow returning 0..100 progress. */
  fun downloadUpdate(release: Release): Flow<Float> {
    if (!BuildConfig.ENABLE_UPDATE_FEATURE) {
      return flowOf(100f)
    }
    val asset =
      selectUpdateAsset(release)
        ?: throw Exception("No compatible APK asset found")

    return flow {
      downloadAssetWithResume(
        asset = asset,
        destination = localApkFile(asset),
        expectedSha256Override = asset.expectedSha256,
      ).collect { if (it.stage == UpdateStage.DOWNLOADING) emit(it.progressPercent.coerceAtMost(99f)) }
      // Only a verified file counts as complete.
      emit(100f)
    }
  }

  /**
   * Executes a verified [UpdateSelectionPlan]: either downloads + verifies + reconstructs a
   * Smart Differential Update, or downloads + verifies the full APK.
   */
  fun downloadAndPrepareUpdate(
    plan: UpdateSelectionPlan,
    verifyPackageSignature: Boolean = true,
    patchRetriesExhausted: Boolean = false,
  ): Flow<DownloadProgress> =
    flow {
      if (!BuildConfig.ENABLE_UPDATE_FEATURE) {
        emit(DownloadProgress(UpdateStage.READY, 0L, 0L, 100f))
        return@flow
      }

      val finalApk = localApkFile(plan.fullAsset)
      val effectiveFullSha256 = plan.targetSha256 ?: plan.fullAsset.expectedSha256
      if (finalApk.isFile) {
        val cachedValid =
          runCatching {
            verifyDownloadedFile(finalApk, plan.fullAsset, effectiveFullSha256, resumed = false)
            if (verifyPackageSignature) {
              UpdateInstaller.validatePackage(
                context = context,
                file = finalApk,
                expectedVersion = plan.release.tagName.removePrefix("v"),
                expectedVersionCode = plan.targetVersionCode,
              )
            }
          }.isSuccess
        if (cachedValid) {
          emit(DownloadProgress(UpdateStage.READY, plan.fullAsset.size, plan.fullAsset.size, 100f))
          return@flow
        }
        finalApk.delete()
      }

      if (plan.isSmartUpdate) {
        val patchAsset = requireNotNull(plan.patchAsset)
        val patchSpec = requireNotNull(plan.patchSpec)
        val installed = installedApp?.invoke() ?: inspectInstalledApp()
        val baseApk = installed.baseApkFile

        if (installed.isSplitInstall ||
          baseApk == null ||
          installed.packageName != trustConfig.expectedPackageName ||
          (trustConfig.pinnedSignerCertSha256.isNotBlank() &&
            !installed.signerCertSha256.equals(trustConfig.pinnedSignerCertSha256, ignoreCase = true)) ||
          installed.versionCode != patchSpec.sourceVersionCode ||
          baseApk.length() != patchSpec.sourceSize ||
          !patchSpec.sourceSha256.equals(installed.baseApkSha256, ignoreCase = true)
        ) {
          throw SmartPatchFallbackException(
            reason = FallbackReason.SOURCE_HASH_MISMATCH,
            patchSha256 = patchSpec.patchSha256,
            message = "Installed APK no longer matches the expected source artifact.",
            deterministicFailure = false,
          )
        }

        val patchFile = localPatchFile(patchAsset)
        try {
          emitAll(
            downloadAssetWithResume(
              asset = patchAsset,
              destination = patchFile,
              expectedSha256Override = patchSpec.patchSha256,
            ),
          )
        } catch (error: IOException) {
          // Cancelling closes the connection, which can surface as an ordinary read error.
          currentCoroutineContext().ensureActive()
          // Network drops remain retryable; corrupt/mismatched patches trigger explicit fallback.
          if (error is PatchVerificationException || patchRetriesExhausted) {
            deleteWithPartials(patchFile)
            throw SmartPatchFallbackException(
              reason = FallbackReason.PATCH_DOWNLOAD_OR_VERIFY_FAILED,
              patchSha256 = patchSpec.patchSha256,
              message = error.message ?: "Patch verification failed",
              cause = error,
              deterministicFailure = error is PatchVerificationException,
            )
          }
          throw error
        }

        val updatesDir = updatesDirectory().apply { mkdirs() }
        val usable = runCatching { usableSpace(updatesDir) }.getOrDefault(-1L)
        val requiredAfterDownload = plan.fullAsset.size + SmartUpdateSelector.TEMP_STORAGE_HEADROOM_BYTES
        if (usable < requiredAfterDownload) {
          deleteWithPartials(patchFile)
          throw SmartPatchFallbackException(
            reason = FallbackReason.INSUFFICIENT_STORAGE,
            patchSha256 = patchSpec.patchSha256,
            message = "Insufficient temporary storage to reconstruct the update APK.",
            deterministicFailure = false,
          )
        }

        val reconstructTmp = File(updatesDir, "${finalApk.name}$RECONSTRUCT_TMP_SUFFIX")
        reconstructTmp.delete()

        val targetSize = patchSpec.targetSize
        emit(DownloadProgress(UpdateStage.PREPARING, 0L, targetSize, 0f))
        try {
          currentCoroutineContext().ensureActive()
          // The patcher writes the new APK front to back, so the file's length is its real progress.
          // coroutineScope also waits for the native call after a cancellation, so the cleanup below
          // never deletes a file that is still being written.
          coroutineScope {
            val patching =
              async {
                runCatching {
                  NativePatchEngine.applyPatch(
                    sourceApkFile = baseApk,
                    patchFile = patchFile,
                    outputFile = reconstructTmp,
                    expectedOldSize = patchSpec.sourceSize,
                    expectedNewSize = targetSize,
                    maxStepMemBytes = patchSpec.maxMemoryBytes.coerceAtMost(NativePatchEngine.MAX_STEP_MEM_BYTES),
                  )
                }
              }
            while (withTimeoutOrNull(PATCH_PROGRESS_INTERVAL_MS) { patching.join() } == null) {
              val written = reconstructTmp.length().coerceAtMost(targetSize)
              emit(DownloadProgress(UpdateStage.PREPARING, written, targetSize, progressOf(written, targetSize)))
            }
            patching.await().getOrThrow()
          }

          currentCoroutineContext().ensureActive()
          emit(DownloadProgress(UpdateStage.VERIFYING, 0L, targetSize, -1f))

          if (!reconstructTmp.isFile || reconstructTmp.length() != plan.fullAsset.size) {
            throw IOException("Reconstructed APK size mismatch: ${reconstructTmp.length()} != ${plan.fullAsset.size}")
          }
          val actualTargetSha = sha256Of(reconstructTmp)
          if (!actualTargetSha.equals(patchSpec.targetSha256, ignoreCase = true)) {
            throw IOException("Reconstructed APK SHA-256 mismatch against manifest")
          }
          plan.fullAsset.expectedSha256?.let { publishedSha ->
            if (!actualTargetSha.equals(publishedSha, ignoreCase = true)) {
              throw IOException("Reconstructed APK SHA-256 mismatch against release asset digest")
            }
          }
          if (verifyPackageSignature) {
            UpdateInstaller.validatePackage(
              context = context,
              file = reconstructTmp,
              expectedVersion = plan.release.tagName.removePrefix("v"),
              expectedVersionCode = plan.targetVersionCode,
            )
          }

          if (finalApk.exists()) finalApk.delete()
          if (!reconstructTmp.renameTo(finalApk)) {
            throw IOException("Could not finalize verified reconstructed APK")
          }
          deleteWithPartials(patchFile)
          emit(DownloadProgress(UpdateStage.READY, plan.fullAsset.size, plan.fullAsset.size, 100f))
        } catch (error: Exception) {
          reconstructTmp.delete()
          deleteWithPartials(patchFile)
          if (error is kotlinx.coroutines.CancellationException) throw error
          throw SmartPatchFallbackException(
            reason = FallbackReason.RECONSTRUCTION_FAILED,
            patchSha256 = patchSpec.patchSha256,
            message = error.message ?: "Differential reconstruction verification failed",
            cause = error,
            // Running out of memory or storage says nothing about the patch itself: allow it again later.
            deterministicFailure = (error as? PatchEngineException)?.blamesPatch ?: true,
          )
        }
      } else {
        val updatesDir = updatesDirectory().apply { mkdirs() }
        val usable = runCatching { usableSpace(updatesDir) }.getOrDefault(-1L)
        val existingPartialBytes =
          File(finalApk.absolutePath + PART_SUFFIX)
            .takeIf { it.isFile && it.length() in 1L..plan.fullAsset.size }
            ?.length()
            ?: 0L
        val remainingDownloadBytes = (plan.fullAsset.size - existingPartialBytes).coerceAtLeast(0L)
        if (usable in 0 until (remainingDownloadBytes + FULL_DOWNLOAD_HEADROOM_BYTES)) {
          throw InsufficientStorageException("Insufficient storage space to download full APK")
        }
        emitAll(
          downloadAssetWithResume(
            asset = plan.fullAsset,
            destination = finalApk,
            expectedSha256Override = effectiveFullSha256,
          ),
        )
        emit(DownloadProgress(UpdateStage.VERIFYING, 0L, plan.fullAsset.size, -1f))
        if (verifyPackageSignature) {
          try {
            UpdateInstaller.validatePackage(
              context = context,
              file = finalApk,
              expectedVersion = plan.release.tagName.removePrefix("v"),
              expectedVersionCode = plan.targetVersionCode,
            )
          } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            finalApk.delete()
            throw PackageVerificationException("Downloaded APK failed package verification: ${error.message}", error)
          }
        }
        emit(DownloadProgress(UpdateStage.READY, plan.fullAsset.size, plan.fullAsset.size, 100f))
      }
    }.flowOn(Dispatchers.IO)

  private fun updatesDirectory(): File = File(context.externalCacheDir ?: context.cacheDir, "updates")

  /**
   * A re-uploaded asset can keep its name, so the published content hash keeps its downloads
   * (and resumable partials) from being mistaken for one another.
   */
  internal fun localApkFile(asset: Asset): File {
    val name =
      asset.expectedSha256?.let { sha -> "${asset.name.removeSuffix(".apk")}-${sha.take(LOCAL_HASH_LENGTH)}.apk" }
        ?: asset.name
    return File(updatesDirectory(), File(name).name)
  }

  private fun localPatchFile(asset: Asset): File {
    val base = asset.name.removeSuffix(".hdiff")
    val name =
      asset.expectedSha256?.let { sha -> "$base-${sha.take(LOCAL_HASH_LENGTH)}.hdiff" }
        ?: asset.name
    return File(updatesDirectory(), File(name).name)
  }

  private fun downloadAssetWithResume(
    asset: Asset,
    destination: File,
    expectedSha256Override: String?,
  ): Flow<DownloadProgress> =
    flow {
      val dir = destination.parentFile!!
      if (!dir.isDirectory && !dir.mkdirs()) {
        throw IOException("Could not create the update download directory")
      }
      val partial = File(destination.absolutePath + PART_SUFFIX)
      val metaFile = File(destination.absolutePath + PART_META_SUFFIX)
      pruneOtherDownloads(keep = setOf(destination.name, partial.name, metaFile.name))
      try {
        emitAll(downloadAttempt(asset, destination, partial, metaFile, expectedSha256Override, allowResume = true))
        return@flow
      } catch (_: RetryWithoutRangeSignal) {
        // Stored partial is unusable; the attempt already discarded it, so start clean.
      }
      emitAll(downloadAttempt(asset, destination, partial, metaFile, expectedSha256Override, allowResume = false))
    }.flowOn(Dispatchers.IO)

  private fun downloadAttempt(
    asset: Asset,
    destination: File,
    partial: File,
    metaFile: File,
    expectedSha256: String?,
    allowResume: Boolean,
  ): Flow<DownloadProgress> =
    flow {
      val storedMeta = if (allowResume) readResumeMeta(metaFile) else null
      val partialValidForAsset =
        allowResume &&
          partial.isFile &&
          partial.length() > 0L &&
          (
            storedMeta == null ||
              (
                storedMeta.url == asset.downloadUrl &&
                  storedMeta.expectedSize == asset.size &&
                  (
                    expectedSha256 == null ||
                      storedMeta.expectedSha256 == null ||
                      storedMeta.expectedSha256.equals(expectedSha256, ignoreCase = true)
                  )
              )
          )

      if (!partialValidForAsset && partial.exists()) {
        partial.delete()
        metaFile.delete()
      }

      val alreadyDownloaded = if (partialValidForAsset) partial.length() else 0L
      if (alreadyDownloaded > 0L && asset.size > 0L && alreadyDownloaded >= asset.size) {
        if (alreadyDownloaded == asset.size) {
          verifyDownloadedFile(partial, asset, expectedSha256, resumed = true)
          promotePartial(partial, metaFile, destination)
          emit(DownloadProgress(UpdateStage.DOWNLOADING, asset.size, asset.size, 100f))
          return@flow
        } else {
          partial.delete()
          metaFile.delete()
          throw RetryWithoutRangeSignal
        }
      }

      val requestBuilder = Request.Builder().url(asset.downloadUrl)
      if (alreadyDownloaded > 0L) {
        requestBuilder.header("Range", "bytes=$alreadyDownloaded-")
        val strongEtag = storedMeta?.etag?.takeIf { !it.startsWith("W/", ignoreCase = true) }
        val validator = strongEtag ?: storedMeta?.lastModified
        if (!validator.isNullOrBlank()) {
          requestBuilder.header("If-Range", validator)
        }
      }

      val activeCall = client.newCall(requestBuilder.build())
      coroutineScope {
      // A read blocked on a silent server does not notice cancellation: closing the call ends it at once.
      val aborter =
        launch(start = CoroutineStart.UNDISPATCHED) {
          try {
            awaitCancellation()
          } finally {
            activeCall.cancel()
          }
        }
      try {
        activeCall.awaitResponse().use { response ->
        if (response.code == HTTP_RANGE_NOT_SATISFIABLE && allowResume) {
          partial.delete()
          metaFile.delete()
          throw RetryWithoutRangeSignal
        }
        if (!response.isSuccessful) throw IOException("Unexpected code $response")

        val body = response.body
        val resuming = response.code == HTTP_PARTIAL_CONTENT
        val responseEtag = response.header("ETag")
        val responseLastMod = response.header("Last-Modified")

        if (resuming) {
          val range = CONTENT_RANGE_REGEX.matchEntire(response.header("Content-Range").orEmpty())
          val rangeStart = range?.groupValues?.get(1)?.toLongOrNull()
          val rangeTotal = range?.groupValues?.get(3)?.toLongOrNull()
          val etagMismatch =
            !storedMeta?.etag.isNullOrBlank() &&
              !responseEtag.isNullOrBlank() &&
              storedMeta?.etag != responseEtag
          val totalMismatch = rangeTotal != null && asset.size > 0L && rangeTotal != asset.size
          if (range == null || rangeStart != alreadyDownloaded || etagMismatch || totalMismatch) {
            partial.delete()
            metaFile.delete()
            if (allowResume) throw RetryWithoutRangeSignal
            throw IOException("Server returned an invalid or stale download range")
          }
        } else if (response.code != 200) {
          throw IOException("Unexpected download response: HTTP ${response.code}")
        } else if (body.contentLength() > 0L && asset.size > 0L && body.contentLength() != asset.size) {
          // Captive portals or misbehaving proxies often reply 200 OK with an HTML body; keep retryable.
          throw IOException("Unexpected response size: ${body.contentLength()} != ${asset.size}")
        }

        val appending = resuming && alreadyDownloaded > 0L
        if (!appending) {
          partial.delete()
          metaFile.delete()
        }

        writeResumeMeta(
          metaFile,
          DownloadResumeMeta(
            url = asset.downloadUrl,
            expectedSize = asset.size,
            expectedSha256 = expectedSha256,
            etag = responseEtag ?: storedMeta?.etag,
            lastModified = responseLastMod ?: storedMeta?.lastModified,
            createdAtMs = System.currentTimeMillis(),
          ),
        )

        val totalBytes =
          body.contentLength().takeIf { it > 0L }?.let { if (resuming) alreadyDownloaded + it else it }
            ?: asset.size.takeIf { it > 0L }
        val inputStream = body.byteStream()
        val outputStream = FileOutputStream(partial, appending)

        try {
          val buffer = ByteArray(16 * 1024)
          var bytesRead: Int
          var totalBytesRead: Long = if (appending) alreadyDownloaded else 0L

          if (totalBytesRead > 0L) {
            emit(DownloadProgress(UpdateStage.DOWNLOADING, totalBytesRead, totalBytes ?: -1L, progressOf(totalBytesRead, totalBytes)))
          }

          while (inputStream.read(buffer).also { bytesRead = it } != -1) {
            currentCoroutineContext().ensureActive()
            if (asset.size > 0L && totalBytesRead > asset.size - bytesRead) {
              runCatching { outputStream.close() }
              partial.delete()
              metaFile.delete()
              if (appending) throw RetryWithoutRangeSignal
              throw PatchVerificationException("Update exceeds the published asset size")
            }
            outputStream.write(buffer, 0, bytesRead)
            totalBytesRead += bytesRead
            emit(DownloadProgress(UpdateStage.DOWNLOADING, totalBytesRead, totalBytes ?: -1L, progressOf(totalBytesRead, totalBytes)))
          }
          outputStream.flush()
          outputStream.close()

          if (totalBytes != null && totalBytesRead < totalBytes) {
            throw IOException("Incomplete download: $totalBytesRead of $totalBytes bytes")
          }
          if (destination.name.endsWith(".apk")) {
            // Hashing a full APK takes a moment: say so instead of resting at 99% downloaded.
            emit(DownloadProgress(UpdateStage.VERIFYING, 0L, totalBytesRead, -1f))
          }
          verifyDownloadedFile(partial, asset, expectedSha256, resumed = appending)
          promotePartial(partial, metaFile, destination)
          if (!destination.name.endsWith(".apk")) {
            emit(DownloadProgress(UpdateStage.DOWNLOADING, totalBytesRead, totalBytes ?: totalBytesRead, 100f))
          }
        } finally {
          runCatching { inputStream.close() }
          runCatching { outputStream.close() }
        }
        }
      } finally {
        aborter.cancel()
      }
      }
    }

  private fun promotePartial(
    partial: File,
    metaFile: File,
    destination: File,
  ) {
    if (destination.exists()) destination.delete()
    if (!partial.renameTo(destination)) {
      throw IOException("Could not move the downloaded artifact into place")
    }
    metaFile.delete()
  }

  private fun readResumeMeta(metaFile: File): DownloadResumeMeta? =
    if (metaFile.isFile) {
      runCatching { json.decodeFromString<DownloadResumeMeta>(metaFile.readText()) }.getOrNull()
    } else {
      null
    }

  private fun writeResumeMeta(
    metaFile: File,
    meta: DownloadResumeMeta,
  ) {
    runCatching { metaFile.writeText(json.encodeToString(meta)) }
  }

  /** Rejects truncated, stale-CDN, or mis-resumed files before they can be used. */
  private fun verifyDownloadedFile(
    file: File,
    asset: Asset,
    expectedSha256: String?,
    resumed: Boolean,
  ) {
    val sizeMatches = asset.size <= 0L || file.length() == asset.size
    if (sizeMatches && (expectedSha256 == null || sha256Of(file).equals(expectedSha256, ignoreCase = true))) return

    file.delete()
    File(file.absolutePath.removeSuffix(PART_SUFFIX) + PART_META_SUFFIX).delete()
    if (resumed) throw RetryWithoutRangeSignal
    throw PatchVerificationException("Downloaded ${asset.name} does not match the published checksum")
  }

  private fun pruneOtherDownloads(keep: Set<String>) {
    updatesDirectory().listFiles()?.forEach { file ->
      val isUpdateDownload =
        file.name.startsWith("Frame-", ignoreCase = true) &&
          (
            file.name.endsWith(".apk") ||
              file.name.endsWith(".hdiff") ||
              file.name.endsWith(PART_SUFFIX) ||
              file.name.endsWith(PART_META_SUFFIX) ||
              file.name.endsWith(RECONSTRUCT_TMP_SUFFIX)
          )
      if (isUpdateDownload && file.name !in keep) file.delete()
    }
  }

  fun pruneExpiredArtifacts(skipActiveReconstruct: Boolean = false) {
    val cutoff = System.currentTimeMillis() - PARTIAL_EXPIRATION_MS
    updatesDirectory().listFiles()?.forEach { file ->
      if (file.name.endsWith(RECONSTRUCT_TMP_SUFFIX)) {
        if (!skipActiveReconstruct) file.delete()
      } else if (
        (
          file.name.endsWith(PART_SUFFIX) ||
            file.name.endsWith(PART_META_SUFFIX) ||
            file.name.endsWith(".hdiff") ||
            file.name.endsWith(".apk")
        ) &&
        file.lastModified() in 1 until cutoff
      ) {
        file.delete()
      }
    }
  }

  private fun deleteWithPartials(file: File) {
    file.delete()
    File(file.absolutePath + PART_SUFFIX).delete()
    File(file.absolutePath + PART_META_SUFFIX).delete()
  }

  private fun progressOf(
    downloaded: Long,
    total: Long?,
  ): Float =
    if (total != null && total > 0L) ((downloaded.toDouble() / total) * 100).toFloat().coerceIn(0f, 99f) else -1f

  suspend fun getApkFile(plan: UpdateSelectionPlan): File? =
    getApkFile(
      release = plan.release,
      preferredAsset = plan.fullAsset,
      expectedSha256Override = plan.targetSha256 ?: plan.fullAsset.expectedSha256,
    )

  suspend fun getApkFile(
    release: Release,
    preferredAsset: Asset? = null,
    expectedSha256Override: String? = null,
  ): File? =
    withContext(Dispatchers.IO) {
      if (!BuildConfig.ENABLE_UPDATE_FEATURE) {
        return@withContext null
      }

      val asset = preferredAsset ?: selectUpdateAsset(release, preferredAbi = runCatching { inspectInstalledApp().installedAbi }.getOrNull())
        ?: return@withContext null
      val file = localApkFile(asset).takeIf { it.isFile } ?: return@withContext null
      try {
        verifyDownloadedFile(file, asset, expectedSha256Override ?: asset.expectedSha256, resumed = false)
        file
      } catch (_: IOException) {
        null
      }
    }

  fun clearCache() {
    if (!BuildConfig.ENABLE_UPDATE_FEATURE) {
      return
    }
    pruneOtherDownloads(emptySet())
  }

  private class PatchVerificationException(message: String) : IOException(message)

  companion object {
    private const val PART_SUFFIX = ".part"
    private const val PART_META_SUFFIX = ".part.meta"
    private const val RECONSTRUCT_TMP_SUFFIX = ".reconstruct.tmp"
    private const val LOCAL_HASH_LENGTH = 12
    private const val PATCH_PROGRESS_INTERVAL_MS = 250L
    private const val HTTP_PARTIAL_CONTENT = 206
    private const val HTTP_RANGE_NOT_SATISFIABLE = 416
    private const val FULL_DOWNLOAD_HEADROOM_BYTES = 16L * 1024L * 1024L
    private val PARTIAL_EXPIRATION_MS = TimeUnit.DAYS.toMillis(7)
    private val CONTENT_RANGE_REGEX = Regex("bytes (\\d+)-(\\d+)/(\\d+|\\*)")
    private val HEX_DIGITS = "0123456789abcdef".toCharArray()
    private val KNOWN_ABIS = setOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

    internal fun sha256Of(file: File): String {
      val digest = MessageDigest.getInstance("SHA-256")
      file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
          val read = input.read(buffer)
          if (read == -1) break
          digest.update(buffer, 0, read)
        }
      }
      return toLowerHex(digest.digest())
    }

    internal fun sha256OfBytes(bytes: ByteArray): String =
      toLowerHex(MessageDigest.getInstance("SHA-256").digest(bytes))

    private fun toLowerHex(bytes: ByteArray): String {
      val hex = CharArray(bytes.size * 2)
      bytes.forEachIndexed { index, byte ->
        val value = byte.toInt() and 0xFF
        hex[index * 2] = HEX_DIGITS[value ushr 4]
        hex[index * 2 + 1] = HEX_DIGITS[value and 0x0F]
      }
      return String(hex)
    }

    /**
     * Inspects `lib/<abi>/` inside the installed base APK to distinguish a single-ABI
     * APK (e.g. `arm64-v8a`) from a multi-ABI `universal` APK.
     */
    internal fun detectPackagedApkAbi(apkFile: File): String? =
      runCatching {
        ZipFile(apkFile).use { zip ->
          val abis = HashSet<String>()
          val entries = zip.entries()
          while (entries.hasMoreElements()) {
            val name = entries.nextElement().name
            if (name.startsWith("lib/")) {
              val abi = name.substring(4).substringBefore('/')
              if (abi in KNOWN_ABIS) abis.add(abi)
            }
          }
          when {
            abis.size == 1 -> abis.first()
            abis.size > 1 -> "universal"
            else -> null
          }
        }
      }.getOrNull()

    @Suppress("DEPRECATION")
    internal fun extractPrimarySignerSha256(packageInfo: android.content.pm.PackageInfo): String? {
      val certBytes =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          packageInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
          packageInfo.signatures?.firstOrNull()?.toByteArray()
        }
      return certBytes?.let(::sha256OfBytes)
    }
  }
}
