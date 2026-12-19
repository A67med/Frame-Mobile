// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.domain.update

import android.content.ContextWrapper
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import androidx.test.platform.app.InstrumentationRegistry
import app.gyrolet.mpvrx.BuildConfig
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

class SmartUpdateInstrumentationTest {
  private val app = InstrumentationRegistry.getInstrumentation().targetContext
  private val temp = File(app.cacheDir, "smart-update-test-" + System.nanoTime()).apply { mkdirs() }
  private val context =
    object : ContextWrapper(app) {
      override fun getExternalCacheDir(): File = temp
    }

  @After
  fun tearDown() {
    temp.deleteRecursively()
  }

  @Test
  fun nativePatchEngineLoadsAndRejectsCorruptOrMismatchedPatches() {
    assertTrue("libframepatch.so must load on device ABI ${Build.SUPPORTED_ABIS.first()}", NativePatchEngine.isAvailable())

    val oldFile = File(temp, "old.bin").apply { writeBytes(ByteArray(4096) { (it % 251).toByte() }) }
    val corruptPatch = File(temp, "corrupt.hdiff").apply { writeBytes("NOT_A_VALID_HDIFF_STREAM".toByteArray()) }
    val outFile = File(temp, "out.bin")

    // Corrupted header must fail cleanly and leave no partial output artifact behind.
    assertTrue(
      runCatching {
        NativePatchEngine.applyPatch(
          sourceApkFile = oldFile,
          patchFile = corruptPatch,
          outputFile = outFile,
          expectedOldSize = oldFile.length(),
          expectedNewSize = 4096L,
        )
      }.isFailure,
    )
    assertFalse("Failed native patch must not leave output file behind", outFile.exists())

    // Source size mismatch must fail before reading/writing.
    assertTrue(
      runCatching {
        NativePatchEngine.applyPatch(
          sourceApkFile = oldFile,
          patchFile = corruptPatch,
          outputFile = outFile,
          expectedOldSize = oldFile.length() + 10L,
          expectedNewSize = 4096L,
        )
      }.isFailure,
    )
    assertFalse(outFile.exists())
  }

  @Test
  fun verifiesSignedManifestResumesWithEtagValidatorAndRejectsTamperedManifest() = runBlocking {
    val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    val pubKeyB64 = Base64.getEncoder().encodeToString(keyPair.public.encoded)
    val installed = UpdateManager(context).inspectInstalledApp()
    val installedCode = PackageInfoCompat.getLongVersionCode(app.packageManager.getPackageInfo(app.packageName, 0))
    val abi = installed.installedAbi ?: Build.SUPPORTED_ABIS.first()
    val tag = "v99.1.0"
    val prefix = "https://github.com/A67med/Frame-Mobile/releases/download/"

    val payload = ByteArray(24_000) { ((it * 31) % 256).toByte() }
    val payloadSha = UpdateManager.sha256OfBytes(payload)
    val fullName = "Frame-v99.1.0-$abi.apk"
    val fullAsset =
      Asset(
        downloadUrl = "$prefix$tag/$fullName",
        name = fullName,
        size = payload.size.toLong(),
        contentType = "application/vnd.android.package-archive",
        digest = "sha256:$payloadSha",
      )

    val manifest =
      UpdateManifest(
        schemaVersion = 1,
        generatedAt = "2026-12-07T06:00:00Z",
        packageId = app.packageName,
        targetVersionName = "99.1.0",
        targetVersionCode = installedCode + 2L,
        minSdk = 26,
        minimumSavingsPercent = 30,
        signerCertSha256 = installed.signerCertSha256 ?: "0".repeat(64),
        artifacts =
          listOf(
            UpdateArtifactSpec(
              variant = installed.variant,
              abi = abi,
              apkName = fullName,
              downloadUrl = fullAsset.downloadUrl,
              size = fullAsset.size,
              sha256 = payloadSha,
              patches = emptyList(),
            ),
          ),
      )
    val manifestBytes = Json.encodeToString(manifest).toByteArray(Charsets.UTF_8)
    val sig =
      Signature.getInstance("SHA256withRSA").apply {
        initSign(keyPair.private)
        update("Frame-Update-Manifest-v1\u0000".toByteArray(Charsets.UTF_8))
        update(manifestBytes)
      }.sign()
    var sigText = Base64.getEncoder().encodeToString(sig)

    val manifestAsset =
      Asset(
        downloadUrl = "$prefix$tag/${UpdateTrustConfig.MANIFEST_ASSET_NAME}",
        name = UpdateTrustConfig.MANIFEST_ASSET_NAME,
        size = manifestBytes.size.toLong(),
        contentType = "application/json",
        digest = "sha256:${UpdateManager.sha256OfBytes(manifestBytes)}",
      )
    val sigAsset =
      Asset(
        downloadUrl = "$prefix$tag/${UpdateTrustConfig.MANIFEST_SIG_ASSET_NAME}",
        name = UpdateTrustConfig.MANIFEST_SIG_ASSET_NAME,
        size = sigText.toByteArray().size.toLong(),
        contentType = "text/plain",
      )
    val release = Release(tag, "Frame $tag", "Notes", "2026-12-07T06:00:00Z", listOf(fullAsset, manifestAsset, sigAsset))

    var activeEtag = "\"etag-v1\""
    var seenIfRange: String? = null
    var fullRestarts = 0

    val http =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          val req = chain.request()
          val url = req.url.toString()
          val resp = Response.Builder().request(req).protocol(Protocol.HTTP_1_1).message("OK")
          when (url) {
            UpdateTrustConfig.DEFAULT_STABLE_RELEASE_URL ->
              resp.code(200).body(Json.encodeToString(release).toResponseBody())
            manifestAsset.downloadUrl ->
              resp.code(200).body(manifestBytes.toResponseBody())
            sigAsset.downloadUrl ->
              resp.code(200).body(sigText.toResponseBody())
            fullAsset.downloadUrl -> {
              val range = req.header("Range")
              seenIfRange = req.header("If-Range")
              if (range != null && seenIfRange == activeEtag) {
                val start = range.removePrefix("bytes=").removeSuffix("-").toInt()
                resp
                  .code(206)
                  .header("ETag", activeEtag)
                  .header("Content-Range", "bytes $start-${payload.lastIndex}/${payload.size}")
                  .body(payload.copyOfRange(start, payload.size).toResponseBody())
              } else {
                fullRestarts++
                resp.code(200).header("ETag", activeEtag).body(payload.toResponseBody())
              }
            }
            else -> resp.code(404).body(ByteArray(0).toResponseBody())
          }.build()
        }.build()

    val trust =
      UpdateTrustConfig(
        pinnedPublicKeyBase64 = pubKeyB64,
        pinnedKeyAlgorithm = "RSA",
        pinnedSignerCertSha256 = installed.signerCertSha256 ?: "0".repeat(64),
        expectedPackageName = app.packageName,
        requireManifestSignature = true,
      )

    val manager = UpdateManager(context, http, trustConfig = trust)
    val plan = requireNotNull(manager.checkForUpdatePlan())
    assertEquals(UpdateDownloadMode.FULL_APK, plan.mode)
    assertEquals(installedCode + 2L, plan.targetVersionCode)
    assertEquals(FallbackReason.NO_COMPATIBLE_PATCH, plan.fallbackReason)

    // The mock server returns 404 for this patch. Retry first, then ask before downloading the APK.
    val missing = Asset("$prefix$tag/missing.hdiff", "missing.hdiff", 64L, "application/octet-stream")
    val patch = UpdatePatchSpec(
      sourceVersionName = installed.versionName,
      sourceVersionCode = installedCode,
      sourceSha256 = requireNotNull(installed.baseApkSha256),
      sourceSize = installed.baseApkSize,
      patchFormat = NativePatchEngine.FORMAT_NAME,
      patchName = missing.name,
      downloadUrl = missing.downloadUrl,
      patchSize = missing.size,
      patchSha256 = "a".repeat(64),
      targetSize = fullAsset.size,
      targetSha256 = payloadSha,
    )
    val delta = plan.copy(mode = UpdateDownloadMode.SMART_DELTA, patchAsset = missing, patchSpec = patch)
    val retry = runCatching { manager.downloadAndPrepareUpdate(delta).toList() }.exceptionOrNull()
    assertTrue(retry is IOException && retry !is SmartPatchFallbackException)
    val exhausted = runCatching {
      manager.downloadAndPrepareUpdate(delta, patchRetriesExhausted = true).toList()
    }.exceptionOrNull() as SmartPatchFallbackException
    assertEquals(FallbackReason.PATCH_DOWNLOAD_OR_VERIFY_FAILED, exhausted.reason)
    assertEquals(patch.patchSha256, exhausted.patchSha256)
    assertFalse("Transient network exhaustion should not permanently blacklist a patch hash", exhausted.deterministicFailure)
    assertEquals(0, fullRestarts)

    // Tampered signature must be rejected cleanly with MANIFEST_UNTRUSTED.
    sigText = Base64.getEncoder().encodeToString(ByteArray(256) { 0x55 })
    val untrustedPlan = manager.evaluateUpdatePlan(release)
    assertEquals(FallbackReason.MANIFEST_UNTRUSTED, untrustedPlan.fallbackReason)

    // Verify ETag / If-Range resumption restarts safely if ETag changes on server.
    val dest = manager.localApkFile(fullAsset)
    dest.parentFile?.mkdirs()
    val partial = File(dest.absolutePath + ".part")
    val meta = File(dest.absolutePath + ".part.meta")
    partial.writeBytes(payload.copyOf(6000))
    meta.writeText(
      Json.encodeToString(
        DownloadResumeMeta(
          url = fullAsset.downloadUrl,
          expectedSize = fullAsset.size,
          expectedSha256 = payloadSha,
          etag = "\"etag-v1\"",
          createdAtMs = System.currentTimeMillis(),
        ),
      ),
    )

    // Matching ETag resumes from byte 6000 without full restart.
    fullRestarts = 0
    val progressEvents = manager.downloadAndPrepareUpdate(plan, verifyPackageSignature = false).toList()
    assertEquals(UpdateStage.READY, progressEvents.last().stage)
    assertEquals("\"etag-v1\"", seenIfRange)
    assertEquals(0, fullRestarts)
    assertArrayEquals(payload, dest.readBytes())

    // Changed server ETag forces clean restart instead of appending stale bytes.
    dest.delete()
    partial.writeBytes(payload.copyOf(6000))
    meta.writeText(
      Json.encodeToString(
        DownloadResumeMeta(
          url = fullAsset.downloadUrl,
          expectedSize = fullAsset.size,
          expectedSha256 = payloadSha,
          etag = "\"etag-v1\"",
          createdAtMs = System.currentTimeMillis(),
        ),
      ),
    )
    activeEtag = "\"etag-v2\""
    manager.downloadAndPrepareUpdate(plan, verifyPackageSignature = false).toList()
    assertEquals(1, fullRestarts)
    assertArrayEquals(payload, dest.readBytes())
  }

  @Test
  fun handlesCaptivePortal416RestartAndPreservesSiblingUserCacheFiles() = runBlocking {
    val payload = ByteArray(16_384) { ((it * 17) % 256).toByte() }
    val payloadSha = UpdateManager.sha256OfBytes(payload)
    val abi = UpdateManager(context).inspectInstalledApp().installedAbi ?: Build.SUPPORTED_ABIS.first()
    val tag = "v99.2.0"
    val prefix = "https://github.com/A67med/Frame-Mobile/releases/download/"
    val fullName = "Frame-v99.2.0-$abi.apk"
    val fullAsset =
      Asset(
        downloadUrl = "$prefix$tag/$fullName",
        name = fullName,
        size = payload.size.toLong(),
        contentType = "application/vnd.android.package-archive",
        digest = "sha256:$payloadSha",
      )
    val release = Release(tag, "Frame $tag", "Notes", "2026-12-19T00:00:00Z", listOf(fullAsset))
    val plan =
      UpdateSelectionPlan(
        release = release,
        mode = UpdateDownloadMode.FULL_APK,
        fullAsset = fullAsset,
        targetSha256 = payloadSha,
      )

    var sendCaptivePortal = true
    var rejectFirstRangeWith416 = false
    val http =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          val req = chain.request()
          val resp = Response.Builder().request(req).protocol(Protocol.HTTP_1_1).message("OK")
          when {
            sendCaptivePortal -> {
              sendCaptivePortal = false
              resp.code(200).body("<html>Captive portal login</html>".toByteArray().toResponseBody())
            }
            rejectFirstRangeWith416 && req.header("Range") != null -> {
              rejectFirstRangeWith416 = false
              resp.code(416).body(ByteArray(0).toResponseBody())
            }
            else -> resp.code(200).body(payload.toResponseBody())
          }.build()
        }.build()

    val manager = UpdateManager(context, http)

    // 1. Captive-portal 200 OK short HTML body must fail as retryable IOException (not blacklisting).
    val captiveErr = runCatching { manager.downloadAndPrepareUpdate(plan, verifyPackageSignature = false).toList() }.exceptionOrNull()
    assertTrue(captiveErr is IOException && captiveErr !is SmartPatchFallbackException)

    // 2. HTTP 416 on stale partial must restart cleanly and complete.
    val dest = manager.localApkFile(fullAsset)
    dest.parentFile?.mkdirs()
    File(dest.absolutePath + ".part").writeBytes(payload.copyOf(4096))
    rejectFirstRangeWith416 = true
    val events = manager.downloadAndPrepareUpdate(plan, verifyPackageSignature = false).toList()
    assertEquals(UpdateStage.READY, events.last().stage)
    assertArrayEquals(payload, dest.readBytes())
    assertEquals(dest, manager.getApkFile(plan))

    // 3. Clearing update cache must preserve sibling cache directories and non-update user files.
    val siblingDir = File(temp, "posters").apply { mkdirs() }
    val posterFile = File(siblingDir, "keep-me.jpg").apply { writeText("poster-bytes") }
    val nonUpdateFile = File(temp, "updates/custom-note.txt").apply { writeText("keep-me") }
    manager.clearCache()
    assertFalse("Update APK should be removed by clearCache", dest.exists())
    assertTrue("Sibling artwork cache must stay intact", posterFile.isFile)
    assertTrue("Non-Frame files must stay intact", nonUpdateFile.isFile)
  }

  /**
   * Optional real-APK end-to-end differential Smart Update test exercised when staged
   * test artifacts are pushed to app external cache (`e2e-delta/`).
   */
  @Test
  fun reconstructsRealSignedApkWhenStagedDeltaArtifactsPresent() = runBlocking {
    val requestedTag = InstrumentationRegistry.getArguments().getString("releaseTag")
    val stagedDir =
      listOfNotNull(
        File(app.cacheDir, "e2e-delta"),
        app.externalCacheDir?.let { File(it, "e2e-delta") },
      ).firstOrNull { File(it, UpdateTrustConfig.MANIFEST_ASSET_NAME).isFile }
    if (stagedDir == null) {
      check(requestedTag == null) { "No staged manifest for $requestedTag" }
      return@runBlocking
    }
    val manifestFile = File(stagedDir, UpdateTrustConfig.MANIFEST_ASSET_NAME)
    val sigFile = File(stagedDir, UpdateTrustConfig.MANIFEST_SIG_ASSET_NAME)
    assertTrue("Staged manifest needs a detached signature", sigFile.isFile)

    val manifestBytes = manifestFile.readBytes()
    val sigText = sigFile.readText()
    val manifest =
      (
        UpdateManifestVerifier.verifyAndParse(
          manifestBytes = manifestBytes,
          signatureBase64 = sigText,
          releaseTag = requestedTag ?: "v" + BuildConfig.VERSION_NAME.substringBefore('-'),
          deviceSdkInt = Build.VERSION.SDK_INT,
          trustConfig = UpdateTrustConfig(expectedPackageName = UpdateTrustConfig.OFFICIAL_PACKAGE_NAME),
        ) as ManifestVerificationResult.Verified
      ).manifest

    val artifact = manifest.artifacts.first()
    assertTrue(artifact.patches.isNotEmpty())
    for (patchSpec in artifact.patches) {
      val sourceApk = File(stagedDir, "source-v${patchSpec.sourceVersionName}.apk")
      val patchFile = File(stagedDir, patchSpec.patchName)
      val outApk = File(temp, "reconstructed.apk").apply { delete() }

      assertEquals(patchSpec.sourceSha256, UpdateManager.sha256Of(sourceApk))
      assertEquals(patchSpec.patchSha256, UpdateManager.sha256Of(patchFile))

      val startMs = System.currentTimeMillis()
      NativePatchEngine.applyPatch(
        sourceApkFile = sourceApk,
        patchFile = patchFile,
        outputFile = outApk,
        expectedOldSize = patchSpec.sourceSize,
        expectedNewSize = patchSpec.targetSize,
        maxStepMemBytes = patchSpec.maxMemoryBytes,
      )
      val elapsedMs = System.currentTimeMillis() - startMs

      assertTrue("Reconstructed APK must exist", outApk.isFile)
      assertEquals(patchSpec.targetSize, outApk.length())
      assertEquals(patchSpec.targetSha256, UpdateManager.sha256Of(outApk))

      val pm = app.packageManager
      val flags = if (Build.VERSION.SDK_INT >= 28) android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES else 0
      val archiveInfo = requireNotNull(pm.getPackageArchiveInfo(outApk.absolutePath, flags))
      assertEquals("com.a67med.frame", archiveInfo.packageName)
      assertEquals(manifest.targetVersionName, archiveInfo.versionName)
      assertEquals(manifest.targetVersionCode, PackageInfoCompat.getLongVersionCode(archiveInfo))
      android.util.Log.i("SmartUpdateE2E", "Reconstructed v${patchSpec.sourceVersionName} to v${manifest.targetVersionName} on device in ${elapsedMs}ms (${outApk.length()} bytes)")
    }
  }
}
