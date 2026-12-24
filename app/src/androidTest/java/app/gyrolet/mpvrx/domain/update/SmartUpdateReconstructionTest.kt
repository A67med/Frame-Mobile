// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.domain.update

import android.content.ContextWrapper
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

/**
 * The whole Smart Update path on the device, with a small real patch made by the release tooling's
 * `hdiffz -SD -c-zlib` from the two byte streams rebuilt below.
 */
class SmartUpdateReconstructionTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val app = instrumentation.targetContext
  private val temp = File(app.cacheDir, "smart-update-e2e-" + System.nanoTime()).apply { mkdirs() }
  private val context =
    object : ContextWrapper(app) {
      override fun getExternalCacheDir(): File = temp
    }

  private val old = stream(7, 200_000)
  private val new = changed { (it.toInt() and 3).toByte() }
  private val patch = asset("compressed.hdiff")
  private val source = File(temp, "installed.apk").apply { writeBytes(old) }
  private var space = Long.MAX_VALUE

  @After fun tearDown() {
    temp.deleteRecursively()
  }

  @Test fun rebuildsTheTargetByteForByteAndReportsEachStageInOrder() = runBlocking {
    val events = manager(patch).downloadAndPrepareUpdate(plan(), verifyPackageSignature = false).toList()
    assertArrayEquals(new, finalApk().readBytes())
    assertEquals(
      listOf(UpdateStage.DOWNLOADING, UpdateStage.PREPARING, UpdateStage.VERIFYING, UpdateStage.READY),
      events.map { it.stage }.distinct(),
    )
    // Ready means finished: nothing is reported after it, and only the APK is left behind.
    assertEquals(1, events.count { it.stage == UpdateStage.READY })
    assertEquals(UpdateStage.READY, events.last().stage)
    assertEquals(listOf(finalApk().name), leftovers())
    assertEquals(finalApk(), manager(patch).getApkFile(plan()))
  }

  @Test fun aPatchStoredWithoutCompressionAlsoWorks() {
    val stored = File(temp, "stored.hdiff").apply { writeBytes(asset("stored.hdiff")) }
    val output = File(temp, "stored.out")
    val target = changed { it }
    NativePatchEngine.applyPatch(source, stored, output, old.size.toLong(), target.size.toLong())
    assertArrayEquals(target, output.readBytes())
  }

  @Test fun aDamagedPatchIsRejectedBeforeItIsUsed() = runBlocking {
    val damaged = patch.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }
    val failure = failure(manager(damaged), plan())
    assertEquals(FallbackReason.PATCH_DOWNLOAD_OR_VERIFY_FAILED, failure.reason)
    assertTrue(failure.deterministicFailure)
    assertEquals(emptyList<String>(), leftovers())
  }

  @Test fun aPatchThatCannotRebuildTheTargetNeverProducesAnApk() = runBlocking {
    // These carry a matching checksum, as if they had been published broken.
    val damaged = patch.copyOf().also { for (i in patch.size / 2 until patch.size / 2 + 40) it[i] = 0x5A }
    for (broken in listOf(damaged, patch.copyOf(patch.size / 2), "not a patch".toByteArray())) {
      val failure = failure(manager(broken), plan(patchBytes = broken))
      assertEquals(FallbackReason.RECONSTRUCTION_FAILED, failure.reason)
      assertTrue(failure.deterministicFailure)
      assertEquals(emptyList<String>(), leftovers())
    }
  }

  @Test fun aRebuiltFileWithTheWrongChecksumIsDeleted() = runBlocking {
    val failure = failure(manager(patch), plan(targetSha = "a".repeat(64)))
    assertEquals(FallbackReason.RECONSTRUCTION_FAILED, failure.reason)
    assertEquals(emptyList<String>(), leftovers())
  }

  @Test fun aRebuiltFileThatIsNotTheSignedAppIsDeleted() = runBlocking {
    val failure =
      runCatching { manager(patch).downloadAndPrepareUpdate(plan()).toList() }
        .exceptionOrNull() as SmartPatchFallbackException
    assertEquals(FallbackReason.RECONSTRUCTION_FAILED, failure.reason)
    assertEquals(emptyList<String>(), leftovers())
  }

  @Test fun aFullDownloadThatIsNotTheSignedAppIsDeleted() = runBlocking {
    val full = plan().copy(mode = UpdateDownloadMode.FULL_APK, patchAsset = null, patchSpec = null)
    val failure = runCatching { manager(new).downloadAndPrepareUpdate(full).toList() }.exceptionOrNull()
    assertTrue("$failure", failure is PackageVerificationException)
    assertEquals(emptyList<String>(), leftovers())
  }

  @Test fun aDifferentOrMissingInstalledApkFallsBackWithoutDownloading() = runBlocking {
    source.appendBytes(byteArrayOf(1))
    assertEquals(FallbackReason.SOURCE_HASH_MISMATCH, failure(manager(patch), plan()).reason)
    source.writeBytes(old.copyOf().also { it[0] = (it[0] + 1).toByte() })
    assertEquals(FallbackReason.SOURCE_HASH_MISMATCH, failure(manager(patch), plan()).reason)
    source.delete()
    assertEquals(FallbackReason.SOURCE_HASH_MISMATCH, failure(manager(patch), plan()).reason)
    assertEquals(0, requests)
  }

  @Test fun tooLittleStorageFallsBackAndDoesNotBlameThePatch() = runBlocking {
    space = 1_000_000L
    val failure = failure(manager(patch), plan())
    assertEquals(FallbackReason.INSUFFICIENT_STORAGE, failure.reason)
    assertFalse(failure.deterministicFailure)
    val full = plan().copy(mode = UpdateDownloadMode.FULL_APK, patchAsset = null, patchSpec = null)
    val fullFailure = runCatching { manager(new).downloadAndPrepareUpdate(full, false).toList() }.exceptionOrNull()
    assertTrue("$fullFailure", fullFailure is InsufficientStorageException)
  }

  @Test fun anInterruptedPatchDownloadResumesAndStillVerifies() = runBlocking {
    val manager = manager(patch, dropFirstAfter = 1_000)
    val first = runCatching { manager.downloadAndPrepareUpdate(plan(), false).toList() }.exceptionOrNull()
    assertTrue("$first", first is IOException && first !is SmartPatchFallbackException)
    manager.downloadAndPrepareUpdate(plan(), false).toList()
    assertEquals("bytes=1000-", lastRange)
    assertArrayEquals(new, finalApk().readBytes())
  }

  @Test fun cancellingADownloadIsNotReportedAsABrokenPatch() = runBlocking {
    val started = CompletableDeferred<Unit>()
    var failure: Throwable? = null
    val job =
      launch(Dispatchers.IO) {
        try {
          manager(patch, stallAfter = 1_000)
            .downloadAndPrepareUpdate(plan(), false, patchRetriesExhausted = true)
            .collect { if (it.downloadedBytes > 0) started.complete(Unit) }
        } catch (error: Throwable) {
          failure = error
          throw error
        }
      }
    started.await()
    // The server has gone silent, so only aborting the connection ends this before the network timeout.
    withTimeout(5_000) { job.cancelAndJoin() }
    assertTrue("$failure", failure is kotlinx.coroutines.CancellationException)
    assertFalse(finalApk().exists())
  }

  @Test fun onlyFailuresOfThePatchItselfAreRemembered() {
    for (code in listOf(-5, -6, -7, -8, -9, -11, -12)) assertTrue("$code", PatchEngineException(code, "").blamesPatch)
    for (code in listOf(-2, -3, -4, -10, -13)) assertFalse("$code", PatchEngineException(code, "").blamesPatch)
  }

  private var requests = 0
  private var lastRange: String? = null

  private suspend fun failure(
    manager: UpdateManager,
    plan: UpdateSelectionPlan,
  ) = runCatching { manager.downloadAndPrepareUpdate(plan, verifyPackageSignature = false).toList() }
    .exceptionOrNull() as SmartPatchFallbackException

  private fun finalApk() = UpdateManager(context).localApkFile(plan().fullAsset)

  private fun leftovers() = File(temp, "updates").list().orEmpty().toList()

  private fun manager(
    served: ByteArray,
    dropFirstAfter: Int? = null,
    stallAfter: Int? = null,
  ): UpdateManager {
    val http =
      OkHttpClient
        .Builder()
        .addInterceptor { chain ->
          val request = chain.request()
          val first = requests++ == 0
          lastRange = request.header("Range")
          val start = lastRange?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
          val body = served.copyOfRange(start, served.size)
          val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("OK").header("ETag", "\"1\"")
          if (start > 0) {
            response.code(206).header("Content-Range", "bytes $start-${served.lastIndex}/${served.size}")
          } else {
            response.code(200)
          }
          response
            .body(
              when {
                first && dropFirstAfter != null -> cutBody(body, dropFirstAfter) { throw IOException("connection lost") }
                stallAfter != null ->
                  cutBody(body, stallAfter) {
                    val giveUp = System.nanoTime() + 20_000_000_000L
                    while (!chain.call().isCanceled() && System.nanoTime() < giveUp) Thread.sleep(10)
                    throw IOException("Canceled")
                  }
                else -> body.toResponseBody()
              },
            ).build()
        }.build()
    return UpdateManager(
      context = context,
      client = http,
      trustConfig = UpdateTrustConfig(pinnedSignerCertSha256 = "", expectedPackageName = app.packageName),
      failedPatchStore = { emptySet() },
      installedApp = {
        InstalledAppIdentity(
          packageName = app.packageName,
          versionName = "1.0.0",
          versionCode = 1L,
          variant = "standard",
          installedAbi = Build.SUPPORTED_ABIS.first(),
          isSplitInstall = false,
          baseApkFile = source.takeIf { it.isFile },
          baseApkSize = source.length(),
          baseApkSha256 = source.takeIf { it.isFile }?.let(UpdateManager::sha256Of),
          signerCertSha256 = "",
        )
      },
      usableSpace = { space },
    )
  }

  /** Delivers [count] bytes, then does whatever [then] says instead of ending normally. */
  private fun cutBody(
    bytes: ByteArray,
    count: Int,
    then: () -> Nothing,
  ) = object : ResponseBody() {
    private val stream =
      object : Source {
        private var sent = false

        override fun read(
          sink: Buffer,
          byteCount: Long,
        ): Long {
          if (sent) then()
          sent = true
          sink.write(bytes, 0, count)
          return count.toLong()
        }

        override fun timeout() = Timeout.NONE

        override fun close() = Unit
      }.buffer()

    override fun contentLength() = bytes.size.toLong()

    override fun contentType(): MediaType? = null

    override fun source(): BufferedSource = stream
  }

  private fun plan(
    patchBytes: ByteArray = patch,
    targetSha: String = UpdateManager.sha256OfBytes(new),
  ): UpdateSelectionPlan {
    val base = "https://github.com/A67med/Frame-Mobile/releases/download/v9.0.0/"
    val name = "Frame-v9.0.0-test.apk"
    val patchName = "Frame-v1.0.0-to-v9.0.0-standard-test.hdiff"
    val patchSha = UpdateManager.sha256OfBytes(patchBytes)
    val full = Asset(base + name, name, new.size.toLong(), "application/octet-stream")
    return UpdateSelectionPlan(
      release = Release("v9.0.0", "Frame 9", "", "2026-12-24T00:00:00Z", listOf(full)),
      mode = UpdateDownloadMode.SMART_DELTA,
      fullAsset = full,
      patchAsset = Asset(base + patchName, patchName, patchBytes.size.toLong(), "application/octet-stream", "sha256:$patchSha"),
      patchSpec =
        UpdatePatchSpec(
          sourceVersionName = "1.0.0",
          sourceVersionCode = 1L,
          sourceSha256 = UpdateManager.sha256OfBytes(old),
          sourceSize = old.size.toLong(),
          patchFormat = NativePatchEngine.FORMAT_NAME,
          patchName = patchName,
          downloadUrl = base + patchName,
          patchSize = patchBytes.size.toLong(),
          patchSha256 = patchSha,
          targetSize = new.size.toLong(),
          targetSha256 = targetSha,
        ),
      targetVersionCode = 9L,
      targetSha256 = targetSha,
    )
  }

  private fun asset(name: String) = instrumentation.context.assets.open("smart-update/$name").use { it.readBytes() }

  /** [old] with 400 bytes replaced and 3,000 inserted. */
  private fun changed(inserted: (Byte) -> Byte): ByteArray {
    val replaced = old.copyOf().also { stream(11, 400).copyInto(it, 5_000) }
    return replaced.copyOfRange(0, 120_000) + stream(13, 3_000).map(inserted) + replaced.copyOfRange(120_000, replaced.size)
  }

  /** The generator the fixture patches were made with. */
  private fun stream(
    seed: Long,
    size: Int,
  ): ByteArray {
    var x = seed
    return ByteArray(size) {
      x = (x * 1103515245L + 12345L) and 0x7fffffffL
      ((x shr 16) and 255L).toByte()
    }
  }
}
