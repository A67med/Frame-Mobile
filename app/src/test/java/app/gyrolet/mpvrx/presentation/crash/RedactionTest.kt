// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.presentation.crash

import org.junit.Assert.assertEquals
import org.junit.Test

class RedactionTest {
  @Test fun diagnosticsRedactNetworkAndLocalLocations() {
    for (location in listOf("https://example.invalid/private/video?token=synthetic",
      "content://media/private/video", "sftp://user:synthetic@example.invalid/file",
      "file:///sdcard/private.mp4", "/storage/emulated/0/Private Movie.mp4")) {
      assertEquals("error [private location]", redactLocations("error $location"))
    }
  }
}
