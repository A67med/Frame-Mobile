// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.update

import app.gyrolet.mpvrx.domain.update.Asset
import app.gyrolet.mpvrx.domain.update.Release
import app.gyrolet.mpvrx.domain.update.UpdateDownloadMode
import app.gyrolet.mpvrx.domain.update.UpdatePatchSpec
import app.gyrolet.mpvrx.domain.update.UpdateSelectionPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateStepsTest {
  private val apk = Asset("https://example.test/a.apk", "a.apk", 100L, "")
  private val full = UpdateSelectionPlan(Release("v2.0.0", "", "", "", listOf(apk)), UpdateDownloadMode.FULL_APK, apk)
  private val smart =
    full.copy(
      mode = UpdateDownloadMode.SMART_DELTA,
      patchAsset = apk,
      patchSpec = UpdatePatchSpec("1.0.0", 1, "", 1, "", 1, "", "", 1, "", 1, ""),
    )

  @Test
  fun aFullDownloadShowsNoPatchStage() {
    assertEquals(UpdateStep.entries.toList(), UpdateUiState(plan = smart).steps())
    assertEquals(listOf(UpdateStep.DOWNLOAD, UpdateStep.VERIFY, UpdateStep.INSTALL), UpdateUiState(plan = full).steps())
  }

  @Test
  fun eachStageIsShownAsItself() {
    assertNull(UpdateUiState(plan = smart).currentStep())
    assertEquals(UpdateStep.DOWNLOAD, UpdateUiState(isDownloading = true).currentStep())
    assertEquals(UpdateStep.PATCH, UpdateUiState(isPreparing = true).currentStep())
    assertEquals(UpdateStep.VERIFY, UpdateUiState(isVerifying = true).currentStep())
    assertEquals(UpdateStep.INSTALL, UpdateUiState(readyToInstall = true).currentStep())
    assertEquals(UpdateStep.INSTALL, UpdateUiState(isInstalling = true).currentStep())
    assertNull("a failure is not progress", UpdateUiState(downloadError = true).currentStep())
  }

  @Test
  fun theSheetCanBePutAwayExceptWhileInstalling() {
    assertTrue(UpdateUiState(isPreparing = true).canHide)
    assertFalse(UpdateUiState(isInstalling = true).canHide)
  }
}
