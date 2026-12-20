// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.domain.update

import org.junit.Assert.*
import org.junit.Test

class ReleaseTest {
  private fun asset(abi: String): Asset {
    val name = "Frame-v0.3.0-$abi.apk"
    return Asset("https://github.com/A67med/Frame-Mobile/releases/download/v0.3.0/$name", name, 1024, "application/vnd.android.package-archive")
  }

  @Test fun acceptsStableVersionsAndComparesNumerically() {
    assertTrue(isValidStableVersion("v0.9.1"))
    assertTrue(isValidStableVersion("0.8.5"))
    assertFalse(isValidStableVersion("v0.9.1-rc1"))
    assertFalse(isValidStableVersion("nightly"))
    assertTrue(isNewerStableVersion("v0.10.0", "0.3.0"))
    assertFalse(isNewerStableVersion("v0.3.0", "0.3.0"))
    assertFalse(isNewerStableVersion("v0.2.1", "0.3.0"))
    assertTrue(runCatching { isNewerStableVersion("v0.4.beta", "0.3.0") }.isFailure)
  }

  @Test fun selectsInDeviceOrderAndRequiresPublishedIdentity() {
    val arm = asset("arm64-v8a")
    val x86 = asset("x86_64")
    val release = Release("v0.3.0", "Frame", "", "", listOf(x86, arm))
    assertEquals(arm, release.standardAsset(listOf("arm64-v8a", "x86_64")))
    assertEquals(x86, release.standardAsset(listOf("x86_64", "x86")))
    assertNull(release.standardAsset(listOf("armeabi-v7a")))
    assertEquals(asset("universal"), release.copy(assets = listOf(asset("universal"))).standardAsset(listOf("x86")))
    for (invalid in listOf(arm.copy(downloadUrl = "https://example.org/app.apk"), arm.copy(size = 0), arm.copy(digest = "invalid"))) {
      assertNull(release.copy(assets = listOf(invalid)).standardAsset(listOf("arm64-v8a")))
    }
  }
}
