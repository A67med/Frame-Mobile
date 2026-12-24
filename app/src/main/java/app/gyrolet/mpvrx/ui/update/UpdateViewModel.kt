/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.update

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.gyrolet.mpvrx.BuildConfig
import app.gyrolet.mpvrx.domain.update.Asset
import app.gyrolet.mpvrx.domain.update.FallbackReason
import app.gyrolet.mpvrx.domain.update.Release
import app.gyrolet.mpvrx.domain.update.StartupUpdateCheckPolicy
import app.gyrolet.mpvrx.domain.update.UpdateDownloadMode
import app.gyrolet.mpvrx.domain.update.UpdateInstaller
import app.gyrolet.mpvrx.domain.update.UpdateManager
import app.gyrolet.mpvrx.domain.update.UpdateNotifications
import app.gyrolet.mpvrx.domain.update.UpdateSelectionPlan
import app.gyrolet.mpvrx.domain.update.UpdateStage
import app.gyrolet.mpvrx.domain.update.UpdateTaskState
import app.gyrolet.mpvrx.domain.update.UpdateWork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One state keeps the update sheet mounted while checking, downloading, reconstructing, verifying, and installing. */
data class UpdateUiState(
  val visible: Boolean = false,
  val release: Release? = null,
  val asset: Asset? = null,
  val plan: UpdateSelectionPlan? = null,
  val checking: Boolean = false,
  val checkError: String? = null,
  val noUpdate: Boolean = false,
  val selecting: Boolean = false,
  val isDownloading: Boolean = false,
  val isPreparing: Boolean = false,
  val isVerifying: Boolean = false,
  val progress: Float = 0f,
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = -1L,
  val readyToInstall: Boolean = false,
  val downloadError: Boolean = false,
  val installError: Boolean = false,
  val installPermissionRequired: Boolean = false,
  val isInstalling: Boolean = false,
  val awaitingApproval: Boolean = false,
  val queued: Boolean = false,
  val cancelled: Boolean = false,
  val fallbackRequired: Boolean = false,
  val fallbackReason: FallbackReason? = null,
  val fallbackMessage: String? = null,
) {
  val busy: Boolean get() = isDownloading || isPreparing || isVerifying || isInstalling

  /** Downloading, patching and verifying carry on in the background, so the sheet may be put away. */
  val canHide: Boolean get() = !isInstalling
}

/** The stages an update goes through, in order. A full download has nothing to patch. */
internal enum class UpdateStep { DOWNLOAD, PATCH, VERIFY, INSTALL }

internal fun UpdateUiState.steps(): List<UpdateStep> =
  UpdateStep.entries.filter { it != UpdateStep.PATCH || plan?.isSmartUpdate == true || isPreparing }

/** The stage in progress (or next, once ready to install); null while nothing is under way. */
internal fun UpdateUiState.currentStep(): UpdateStep? =
  when {
    isInstalling || readyToInstall || awaitingApproval -> UpdateStep.INSTALL
    isVerifying -> UpdateStep.VERIFY
    isPreparing -> UpdateStep.PATCH
    isDownloading -> UpdateStep.DOWNLOAD
    else -> null
  }

class UpdateViewModel(
  application: Application,
) : AndroidViewModel(application) {
  private val updateManager = UpdateManager(application)
  private val _uiState = MutableStateFlow(UpdateUiState())
  val uiState = _uiState.asStateFlow()
  private var checkJob: Job? = null
  private var selectionJob: Job? = null
  private var hiddenRequestId: String? = null

  init {
    if (BuildConfig.ENABLE_UPDATE_FEATURE) {
      viewModelScope.launch {
        UpdateWork.state(application).collect { task -> applyTask(task) }
      }
    }
    if (BuildConfig.ENABLE_UPDATE_FEATURE && launchCheck.compareAndSet(false, true)) {
      viewModelScope.launch {
        delay(UPDATE_CHECK_STARTUP_DELAY_MS)
        checkForUpdate()
      }
    }
  }

  fun retryCheck() = checkForUpdate(manual = true)

  fun showPendingUpdate() {
    hiddenRequestId = null
    applyTask(UpdateWork.state(getApplication()).value)
    if (_uiState.value.release != null) {
      _uiState.update { it.copy(visible = true) }
    } else {
      checkForUpdate(manual = true)
    }
  }

  fun checkForUpdate(manual: Boolean = false) {
    if (!BuildConfig.ENABLE_UPDATE_FEATURE) return
    if (busy() || _uiState.value.awaitingApproval || _uiState.value.selecting) {
      if (manual) {
        hiddenRequestId = null
        _uiState.update { it.copy(visible = true) }
      }
      return
    }
    if (!manual && _uiState.value.visible) return
    val app = getApplication<Application>()
    if (!manual) {
      val nowMs = System.currentTimeMillis()
      if (!StartupUpdateCheckPolicy.shouldRunAutoCheck(UpdateWork.lastAutoCheckAtMs(app), nowMs)) {
        return
      }
    }
    checkJob?.cancel()
    if (manual) _uiState.value = UpdateUiState(visible = true, checking = true)
    checkJob =
      viewModelScope.launch {
        try {
          val plan = updateManager.checkForUpdatePlan()
          ensureActive()
          val nowMs = System.currentTimeMillis()
          UpdateWork.recordAutoCheckSuccess(app, nowMs)
          if (busy()) return@launch
          if (plan != null) {
            val persisted = UpdateWork.state(app).value
            if (!persisted.busy && persisted.release != null && persisted.release.tagName != plan.release.tagName) {
              UpdateWork.update(app) { UpdateTaskState() }
            }
            val file = updateManager.getApkFile(plan)
            ensureActive()
            val ready = file != null
            if (!manual) {
              val (dismissedTag, dismissedAtMs) = UpdateWork.dismissedUpdate(app)
              if (!StartupUpdateCheckPolicy.shouldAutoPrompt(
                  tagName = plan.release.tagName,
                  dismissedTag = dismissedTag,
                  dismissedAtMs = dismissedAtMs,
                  readyToInstall = ready,
                  nowMs = nowMs,
                )
              ) {
                return@launch
              }
            } else {
              UpdateWork.clearDismissedUpdate(app)
            }
            _uiState.value =
              UpdateUiState(
                visible = true,
                release = plan.release,
                asset = plan.fullAsset,
                plan = plan,
                totalBytes = plan.activeDownloadSize,
                readyToInstall = ready,
                selecting = false,
              )
          } else if (manual) {
            _uiState.update { it.copy(checking = false, noUpdate = true) }
          }
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (failure: Exception) {
          if (manual) {
            val network = getApplication<Application>().getSystemService(android.net.ConnectivityManager::class.java)
            val message =
              when {
                failure is app.gyrolet.mpvrx.domain.update.NoCompatiblePackage ->
                  "No compatible Standard APK is available for this device."
                network?.activeNetwork == null -> "No network connection."
                else -> "Could not read the latest release from GitHub."
              }
            _uiState.value = UpdateUiState(visible = true, checkError = message)
          } else {
            _uiState.update { it.copy(selecting = false) }
          }
        }
      }
  }

  fun downloadUpdate() = startDownload(forceFullApk = false)

  fun downloadFullApkInstead() = startDownload(forceFullApk = true)

  fun confirmFallbackToFullApk() = startDownload(forceFullApk = true)

  private fun startDownload(forceFullApk: Boolean) {
    val state = _uiState.value
    if (!BuildConfig.ENABLE_UPDATE_FEATURE || busy() || state.selecting || state.checking) return
    val release = state.release ?: return
    val fullAsset = state.asset ?: return
    checkJob?.cancel()
    UpdateWork.clearDismissedUpdate(getApplication())

    val basePlan =
      state.plan?.let { existing ->
        if (forceFullApk) {
          existing.copy(
            mode = UpdateDownloadMode.FULL_APK,
            patchAsset = null,
            patchSpec = null,
            savingsBytes = 0L,
            savingsPercent = 0,
            fallbackReason = existing.fallbackReason ?: FallbackReason.USER_REQUESTED_FULL,
          )
        } else {
          existing
        }
      } ?: UpdateSelectionPlan(
        release = release,
        mode = UpdateDownloadMode.FULL_APK,
        fullAsset = fullAsset,
        fallbackReason = if (forceFullApk) FallbackReason.USER_REQUESTED_FULL else null,
      )

    // Guard synchronously before launching so repeated taps cannot start parallel downloads.
    _uiState.update {
      it.copy(
        plan = basePlan,
        isDownloading = true,
        isPreparing = false,
        isVerifying = false,
        checking = false,
        cancelled = false,
        fallbackRequired = false,
        fallbackMessage = null,
        progress = 0f,
        downloadedBytes = 0L,
        totalBytes = basePlan.activeDownloadSize,
        downloadError = false,
      )
    }
    viewModelScope.launch {
      try {
        if (!UpdateWork.enqueue(getApplication(), basePlan)) {
          applyTask(UpdateWork.state(getApplication()).value)
        }
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        _uiState.update { it.copy(isDownloading = false, readyToInstall = false, downloadError = true) }
      }
    }
  }

  fun cancelDownload() {
    if (!(_uiState.value.isDownloading || _uiState.value.isPreparing || _uiState.value.isVerifying)) return
    viewModelScope.launch { UpdateWork.cancelDownload(getApplication()) }
  }

  fun installUpdate() {
    val state = _uiState.value
    if (!BuildConfig.ENABLE_UPDATE_FEATURE || busy() || state.selecting || !state.readyToInstall) return
    val release = state.release ?: return
    _uiState.update { it.copy(selecting = true, installError = false, installPermissionRequired = false) }
    selectionJob =
      viewModelScope.launch {
        try {
          val file =
            state.plan?.let { updateManager.getApkFile(it) }
              ?: updateManager.getApkFile(release)
          ensureActive()
          if (file == null) {
            _uiState.update { it.copy(readyToInstall = false, downloadError = true) }
            return@launch
          }
          withContext(Dispatchers.IO) {
            if (UpdateWork.state(getApplication()).value.release?.tagName != release.tagName) {
              UpdateWork.update(getApplication()) {
                UpdateTaskState(release = release, plan = state.plan, stage = UpdateStage.READY)
              }
            }
            UpdateInstaller.requestUserInstall(getApplication(), release)
          }
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (_: Exception) {
          _uiState.update { it.copy(installError = true) }
        } finally {
          _uiState.update { it.copy(selecting = false) }
        }
      }
  }

  fun dismiss() {
    if (busy()) {
      if (_uiState.value.canHide) {
        hiddenRequestId = UpdateWork.state(getApplication()).value.requestId
        _uiState.update { it.copy(visible = false) }
      }
      return
    }
    val current = _uiState.value
    val app = getApplication<Application>()
    if (current.release != null && !current.readyToInstall && !current.awaitingApproval) {
      UpdateWork.recordDismissedUpdate(app, current.release.tagName)
    }
    val persistedStage = UpdateWork.state(app).value.stage
    val clearTerminalState =
      persistedStage in setOf(UpdateStage.CANCELLED, UpdateStage.FAILED, UpdateStage.FALLBACK_REQUIRED)
    if (clearTerminalState) {
      UpdateWork.update(app) { UpdateTaskState() }
      UpdateNotifications.cancelStatus(app)
    }
    stopChecking()
    if (clearTerminalState) {
      _uiState.value = UpdateUiState()
    } else {
      _uiState.update { it.copy(visible = false, checking = false, selecting = false) }
    }
  }

  private fun stopChecking() {
    checkJob?.cancel()
    selectionJob?.cancel()
  }

  private fun busy() = _uiState.value.busy

  private fun applyTask(task: UpdateTaskState) {
    if (task.stage == UpdateStage.COMPLETE) {
      _uiState.value = UpdateUiState()
      return
    }
    val release = task.release ?: return
    val resolvedAsset = task.plan?.fullAsset ?: updateManager.selectUpdateAsset(release)
    val working =
      task.stage in setOf(UpdateStage.QUEUED, UpdateStage.DOWNLOADING, UpdateStage.PREPARING, UpdateStage.VERIFYING)
    // Put away while it works, the sheet comes back only once it needs an answer or is done.
    val shouldAutoShow =
      !task.automatic &&
        !(working && task.requestId == hiddenRequestId) &&
        task.stage in
        setOf(
          UpdateStage.QUEUED,
          UpdateStage.DOWNLOADING,
          UpdateStage.PREPARING,
          UpdateStage.VERIFYING,
          UpdateStage.INSTALLING,
          UpdateStage.APPROVAL,
          UpdateStage.READY,
          UpdateStage.PERMISSION,
          UpdateStage.FALLBACK_REQUIRED,
        ) ||
        (task.stage == UpdateStage.FAILED && task.requestId.isNotEmpty() && task.requestId == hiddenRequestId)
    _uiState.update { current ->
      current.copy(
        visible = current.visible || shouldAutoShow,
        release = release,
        asset = resolvedAsset,
        plan = task.plan ?: current.plan,
        checking = false,
        checkError = null,
        noUpdate = false,
        isDownloading = task.stage == UpdateStage.DOWNLOADING || task.stage == UpdateStage.QUEUED,
        isPreparing = task.stage == UpdateStage.PREPARING,
        isVerifying = task.stage == UpdateStage.VERIFYING,
        isInstalling = task.stage == UpdateStage.INSTALLING,
        awaitingApproval = task.stage == UpdateStage.APPROVAL,
        queued = task.stage == UpdateStage.QUEUED,
        cancelled = task.stage == UpdateStage.CANCELLED,
        fallbackRequired = task.stage == UpdateStage.FALLBACK_REQUIRED,
        fallbackReason = task.fallbackReason,
        fallbackMessage = task.fallbackMessage,
        progress = task.progress,
        downloadedBytes = task.downloadedBytes,
        totalBytes = if (task.totalBytes > 0L) task.totalBytes else current.totalBytes,
        readyToInstall =
          task.stage in setOf(UpdateStage.READY, UpdateStage.APPROVAL, UpdateStage.PERMISSION) ||
            (task.stage == UpdateStage.FAILED && !task.downloadError),
        downloadError = task.stage == UpdateStage.FAILED && task.downloadError,
        installError = task.stage == UpdateStage.FAILED && !task.downloadError,
        installPermissionRequired = task.stage == UpdateStage.PERMISSION,
      )
    }
  }

  private companion object {
    val launchCheck = java.util.concurrent.atomic.AtomicBoolean(false)
    const val UPDATE_CHECK_STARTUP_DELAY_MS = 1500L
  }
}
