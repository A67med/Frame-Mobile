// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.domain.update

import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class UpdateVerificationTest {
  private val app = InstrumentationRegistry.getInstrumentation().targetContext
  private val temp = File(app.cacheDir, "update-test-" + System.nanoTime()).apply { mkdir() }
  private val context = object : ContextWrapper(app) {
    override fun getExternalCacheDir(): File = temp
  }
  private val payload = ByteArray(19000) { it.toByte() }
  private val digest = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }
  private val tag = "v99.0.0"
  private val name = "Frame-$tag-${Build.SUPPORTED_ABIS.first()}.apk"
  private val asset = Asset("https://github.com/A67med/Frame-Mobile/releases/download/$tag/$name", name,
    payload.size.toLong(), "application/vnd.android.package-archive", "sha256:$digest")
  private val latest = Release(tag, "Frame", "Release notes", "2026-01-01", listOf(asset))

  @After fun cleanUp() { temp.deleteRecursively() }

  @Test fun checksStableFeedAndRejectsOfflineMalformedOrIncompatibleResponses() = runBlocking {
    var body = Json.encodeToString(latest)
    var offline = false
    val http = OkHttpClient.Builder().addInterceptor { chain ->
      assertEquals("https://api.github.com/repos/A67med/Frame-Mobile/releases/latest", chain.request().url.toString())
      if (offline) throw IOException("Offline fixture")
      Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
        .code(200).message("Fixture").body(body.toResponseBody()).build()
    }.build()
    val manager = UpdateManager(context, http)
    assertEquals(latest, manager.checkForUpdate())
    for (unavailable in listOf(latest.copy(draft = true), latest.copy(prerelease = true), latest.copy(tagName = "v0.0.1"))) {
      body = Json.encodeToString(unavailable)
      assertNull(manager.checkForUpdate())
    }
    body = Json.encodeToString(latest.copy(assets = emptyList()))
    assertTrue(runCatching { manager.checkForUpdate() }.exceptionOrNull() is NoCompatiblePackage)
    body = "{}"
    assertTrue(runCatching { manager.checkForUpdate() }.isFailure)
    offline = true
    assertTrue(runCatching { manager.checkForUpdate() }.exceptionOrNull() is IOException)
  }

  @Test fun resumesPartialDownloadAndRejectsCorruptAndShortContent() = runBlocking {
    val cut = 4000
    var bytes = payload
    var ranges = 0
    val http = OkHttpClient.Builder().addInterceptor { chain ->
      val request = chain.request()
      assertEquals(asset.downloadUrl, request.url.toString())
      val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("Fixture")
      if (request.header("Range") != null) {
        assertEquals("bytes=$cut-", request.header("Range"))
        ranges++
        response.code(206).header("Content-Range", "bytes $cut-${bytes.lastIndex}/${bytes.size}")
          .body(bytes.copyOfRange(cut, bytes.size).toResponseBody())
      } else {
        response.code(200).body(bytes.toResponseBody())
      }
      response.build()
    }.build()
    val manager = UpdateManager(context, http)
    val progress = manager.downloadUpdate(latest).toList()
    assertEquals(100f, progress.last())
    assertTrue(progress.dropLast(1).all { it in 0f..99f })
    val saved = requireNotNull(manager.getApkFile(latest))
    assertArrayEquals(payload, saved.readBytes())
    val partial = File(saved.absolutePath + ".part")
    assertTrue(saved.delete())
    partial.writeBytes(payload.copyOf(cut))
    manager.downloadUpdate(latest).toList()
    assertEquals(1, ranges)
    assertArrayEquals(payload, requireNotNull(manager.getApkFile(latest)).readBytes())
    saved.writeBytes(ByteArray(payload.size))
    assertNull(manager.getApkFile(latest))
    for (invalid in listOf(ByteArray(payload.size), payload.copyOf(cut), payload.copyOf(payload.size + 1))) {
      bytes = invalid
      assertTrue(runCatching { manager.downloadUpdate(latest).toList() }.isFailure)
      assertNull(manager.getApkFile(latest))
    }
  }

  @Suppress("DEPRECATION")
  @Test fun installChecksPackageVersionCodeReleaseNameAndSigners() {
    val pm = app.packageManager
    val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    val installed = pm.getPackageInfo(app.packageName, flags)
    val candidate = requireNotNull(pm.getPackageArchiveInfo(app.applicationInfo.sourceDir, flags))
    val expected = "99.0.0"
    candidate.versionName = expected
    fun validate() = UpdateInstaller.validatePackageMetadata(candidate, installed, expected)
    assertTrue(runCatching { validate() }.isFailure)
    val next = PackageInfoCompat.getLongVersionCode(installed) + 1
    if (Build.VERSION.SDK_INT >= 28) candidate.setLongVersionCode(next) else candidate.versionCode = next.toInt()
    validate()
    candidate.packageName += ".different"
    assertTrue(runCatching { validate() }.isFailure)
    candidate.packageName = installed.packageName
    candidate.versionName = "0.0.1"
    assertTrue(runCatching { validate() }.isFailure)
    candidate.versionName = expected
    val other = pm.getPackageInfo("android", flags)
    if (Build.VERSION.SDK_INT >= 28) candidate.signingInfo = other.signingInfo else candidate.signatures = other.signatures
    assertTrue(runCatching { validate() }.isFailure)
  }
}
