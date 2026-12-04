// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupDetectionTest {
  @Test fun aNewAndroidUserCanSetUpAPreviouslyInstalledPackage() {
    assertFalse(hasPreviousFrameInstallation(100, 100, false, false))
    assertFalse(hasPreviousFrameInstallation(200, 100, false, false))
  }

  @Test fun upgradesAndExistingLibrariesSkipSetup() {
    assertTrue(hasPreviousFrameInstallation(100, 200, false, false))
    assertTrue(hasPreviousFrameInstallation(100, 100, true, false))
    assertTrue(hasPreviousFrameInstallation(100, 100, false, true))
  }
}
