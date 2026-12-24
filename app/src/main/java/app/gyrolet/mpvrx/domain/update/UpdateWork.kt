// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.domain.update

import android.content.Context
import android.os.SystemClock
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.gyrolet.mpvrx.BuildConfig
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.utils.logging.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

@Serializable
enum class UpdateStage {
  IDLE,
  QUEUED,
  DOWNLOADING,
  PREPARING,
  VERIFYING,
  FALLBACK_REQUIRED,
  READY,
  INSTALLING,
  APPROVAL,
  PERMISSION,
  FAILED,
  CANCELLED,
  COMPLETE,
}

@Serializable
data class UpdateTaskState(
  val release: Release? = null,
  val plan: UpdateSelectionPlan? = null,
  val requestId: String = "",
  val stage: UpdateStage = UpdateStage.IDLE,
  val automatic: Boolean = false,
  val progress: Float = 0f,
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = -1L,
  val downloadError: Boolean = false,
  val fallbackReason: FallbackReason? = null,
  val fallbackMessage: String? = null,
  val sessionId: Int = -1,
  val sessionToken: String = "",
  val sessionStartedAt: Long = 0L,
  val useSystemInstaller: Boolean = false,
) {
  val busy: Boolean
    get() =
      stage in
        setOf(
          UpdateStage.QUEUED,
          UpdateStage.DOWNLOADING,
          UpdateStage.PREPARING,
          UpdateStage.VERIFYING,
          UpdateStage.INSTALLING,
        )
}

/** WorkManager owns the download & reconstruction; persisted state survives process death and installer handoff. */
object UpdateWork {
  const val DOWNLOAD_WORK = "app-update-download"
  private const val CHECK_WORK = "app-update-check"
  private const val KEY_FAILED_PATCHES = "failed_patch_shas"
  private const val KEY_LAST_AUTO_CHECK_AT = "last_auto_check_at_ms"
  private const val KEY_DISMISSED_TAG = "dismissed_update_tag"
  private const val KEY_DISMISSED_AT = "dismissed_update_at_ms"
  private val json = Json { ignoreUnknownKeys = true }
  private val enqueueMutex = Mutex()
  internal val downloadMutex = Mutex()
  private val mutableState = MutableStateFlow(UpdateTaskState())
  private var initialized = false

  @Synchronized
  fun state(context: Context): StateFlow<UpdateTaskState> {
    if (!initialized) {
      val saved = storage(context).getString("state", null)
      mutableState.value = saved?.let { runCatching { json.decodeFromString<UpdateTaskState>(it) }.getOrNull() }
        ?: UpdateTaskState()
      val restoredRelease = mutableState.value.release
      val fromRetiredChannel =
        listOfNotNull(restoredRelease?.channel, restoredRelease?.tagName).any { value ->
          value.startsWith("experimental", ignoreCase = true) || value.startsWith("preview", ignoreCase = true)
        }
      if (fromRetiredChannel || mutableState.value.automatic) {
        Log.i("UpdateWork", "Discarding a pending update from a retired update channel")
        mutableState.value = UpdateTaskState()
        persistStateBestEffort(context, mutableState.value)
        WorkManager.getInstance(context).cancelUniqueWork(DOWNLOAD_WORK)
      }
      initialized = true
    }
    return mutableState.asStateFlow()
  }

  private fun persistStateBestEffort(
    context: Context,
    state: UpdateTaskState,
  ) {
    val encoded = json.encodeToString(state)
    val editor = storage(context).edit().putString("state", encoded)
    if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
      editor.apply()
    } else if (!editor.commit()) {
      Log.w("UpdateWork", "Could not synchronously persist update state; disk may be full")
    }
  }

  @Synchronized
  fun update(
    context: Context,
    persist: Boolean = true,
    transform: (UpdateTaskState) -> UpdateTaskState,
  ) {
    state(context)
    val next = transform(mutableState.value)
    if (persist) persistStateBestEffort(context, next)
    mutableState.value = next
  }

  @Synchronized
  fun failedPatchShas(context: Context): Set<String> =
    storage(context).getStringSet(KEY_FAILED_PATCHES, emptySet())?.toSet().orEmpty()

  @Synchronized
  fun recordFailedPatch(
    context: Context,
    patchSha256: String?,
  ) {
    val normalized = patchSha256?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return
    val updated = (failedPatchShas(context) + normalized).toList().takeLast(32).toSet()
    storage(context).edit().putStringSet(KEY_FAILED_PATCHES, updated).commit()
  }

  @Synchronized
  fun lastAutoCheckAtMs(context: Context): Long =
    storage(context).getLong(KEY_LAST_AUTO_CHECK_AT, 0L)

  @Synchronized
  fun recordAutoCheckSuccess(
    context: Context,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    storage(context).edit().putLong(KEY_LAST_AUTO_CHECK_AT, nowMs).apply()
  }

  @Synchronized
  fun dismissedUpdate(context: Context): Pair<String?, Long> {
    val prefs = storage(context)
    return prefs.getString(KEY_DISMISSED_TAG, null) to prefs.getLong(KEY_DISMISSED_AT, 0L)
  }

  @Synchronized
  fun recordDismissedUpdate(
    context: Context,
    tagName: String,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    storage(context)
      .edit()
      .putString(KEY_DISMISSED_TAG, tagName)
      .putLong(KEY_DISMISSED_AT, nowMs)
      .apply()
  }

  @Synchronized
  fun clearDismissedUpdate(context: Context) {
    storage(context)
      .edit()
      .remove(KEY_DISMISSED_TAG)
      .remove(KEY_DISMISSED_AT)
      .apply()
  }

  suspend fun cancelDownload(context: Context) =
    withContext(Dispatchers.IO) {
      WorkManager
        .getInstance(context)
        .cancelUniqueWork(DOWNLOAD_WORK)
        .result
        .get()
      update(context) { current ->
        if (current.stage in setOf(UpdateStage.QUEUED, UpdateStage.DOWNLOADING, UpdateStage.PREPARING, UpdateStage.VERIFYING)) {
          current.copy(stage = UpdateStage.CANCELLED, downloadError = false)
        } else {
          current
        }
      }
      UpdateNotifications.cancelProgress(context)
      UpdateManager(context).pruneExpiredArtifacts(skipActiveReconstruct = downloadMutex.isLocked)
    }

  suspend fun enqueue(
    context: Context,
    release: Release,
  ): Boolean {
    val plan = UpdateManager(context).evaluateUpdatePlan(release)
    return enqueue(context, plan)
  }

  suspend fun enqueue(
    context: Context,
    plan: UpdateSelectionPlan,
  ): Boolean =
    withContext(Dispatchers.IO) {
      if (!BuildConfig.ENABLE_UPDATE_FEATURE) return@withContext false
      enqueueMutex.withLock {
        val current = state(context).value
        if (current.stage == UpdateStage.INSTALLING || current.stage == UpdateStage.APPROVAL) return@withLock false
        val manager = WorkManager.getInstance(context)
        if (manager
            .getWorkInfosForUniqueWorkFlow(
              DOWNLOAD_WORK,
            ).first()
            .any { !it.state.isFinished }
        ) {
          return@withLock false
        }
        val request =
          OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
            .setConstraints(
              Constraints
                .Builder()
                // Low storage is checked before downloading and reported; as a constraint here it
                // would only leave the update waiting without saying why.
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build(),
            ).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        // Work Data is limited to 10 KB: keep release notes and manifest plan in private durable storage.
        update(context) {
          UpdateTaskState(
            release = plan.release,
            plan = plan,
            requestId = request.id.toString(),
            stage = UpdateStage.QUEUED,
            totalBytes = plan.activeDownloadSize,
          )
        }
        try {
          manager.enqueueUniqueWork(DOWNLOAD_WORK, ExistingWorkPolicy.KEEP, request).result.get()
          true
        } catch (error: Exception) {
          update(context) { it.copy(stage = UpdateStage.FAILED, downloadError = true) }
          throw error
        }
      }
    }

  /** Restores interrupted work and observes cancellation from its notification. Run once per process. */
  suspend fun monitor(context: Context) {
    if (!BuildConfig.ENABLE_UPDATE_FEATURE) return
    UpdateInstaller.reconcile(context)
    WorkManager.getInstance(context).cancelUniqueWork(CHECK_WORK)
    WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(DOWNLOAD_WORK).collect {
      enqueueMutex.withLock {
        val current = state(context).value
        if (current.stage !in setOf(UpdateStage.QUEUED, UpdateStage.DOWNLOADING, UpdateStage.PREPARING, UpdateStage.VERIFYING)) {
          return@withLock
        }
        val info =
          WorkManager
            .getInstance(context)
            .getWorkInfosForUniqueWorkFlow(DOWNLOAD_WORK)
            .first()
            .firstOrNull { it.id.toString() == current.requestId }
        if (info == null ||
          info.state == WorkInfo.State.CANCELLED ||
          info.state == WorkInfo.State.FAILED ||
          info.state == WorkInfo.State.SUCCEEDED
        ) {
          val manager = UpdateManager(context)
          val cached =
            (current.plan?.let { manager.getApkFile(it) } ?: current.release?.let { manager.getApkFile(it) }) != null
          update(context) {
            if (it.requestId == current.requestId && it.stage != UpdateStage.FALLBACK_REQUIRED) {
              it.copy(
                stage =
                  when {
                    cached -> UpdateStage.READY
                    info?.state == WorkInfo.State.CANCELLED -> UpdateStage.CANCELLED
                    else -> UpdateStage.FAILED
                  },
                downloadError = !cached && info?.state != WorkInfo.State.CANCELLED,
              )
            } else {
              it
            }
          }
        } else if (info.state == WorkInfo.State.ENQUEUED) {
          update(context, persist = false) {
            it.copy(stage = UpdateStage.QUEUED, progress = info.progress.getFloat("progress", it.progress))
          }
        }
      }
    }
  }

  private fun storage(context: Context) = context.getSharedPreferences("app_update_task", Context.MODE_PRIVATE)
}

private const val MAX_DOWNLOAD_RETRIES = 3

class UpdateDownloadWorker(
  context: Context,
  params: WorkerParameters,
) : CoroutineWorker(context, params) {
  /** Changes the shared state only while it still belongs to this download and nobody cancelled it. */
  private fun updateOwnState(
    persist: Boolean = true,
    transform: (UpdateTaskState) -> UpdateTaskState,
  ) = UpdateWork.update(applicationContext, persist) {
    if (it.requestId == id.toString() && it.stage != UpdateStage.CANCELLED) transform(it) else it
  }

  override suspend fun doWork(): Result =
    withContext(Dispatchers.IO) {
      UpdateWork.downloadMutex.withLock {
        val context = applicationContext
        if (!BuildConfig.ENABLE_UPDATE_FEATURE) return@withContext Result.success()
        val initial = UpdateWork.state(context).value
        val release = initial.release ?: return@withContext Result.failure()
        if (initial.requestId != id.toString()) return@withContext Result.success()
        if (initial.stage in
          setOf(
            UpdateStage.INSTALLING,
            UpdateStage.APPROVAL,
            UpdateStage.COMPLETE,
            UpdateStage.FALLBACK_REQUIRED,
            UpdateStage.CANCELLED,
          )
        ) {
          return@withContext Result.success()
        }
        if (initial.automatic) return@withContext Result.success()
        val manager = UpdateManager(context)
        val plan = initial.plan ?: runCatching { manager.evaluateUpdatePlan(release) }.getOrNull() ?: return@withContext Result.failure()
        try {
          if (manager.getApkFile(plan) == null) {
            updateOwnState {
              it.copy(
                plan = plan,
                stage = UpdateStage.DOWNLOADING,
                downloadError = false,
                fallbackReason = null,
                fallbackMessage = null,
                totalBytes = plan.activeDownloadSize,
              )
            }
            if (!initial.automatic) {
              try {
                setForeground(UpdateNotifications.foreground(context, id, 0f))
              } catch (cancelled: CancellationException) {
                throw cancelled
              } catch (_: IllegalStateException) {
              } catch (_: SecurityException) {
              }
            }
            var lastProgressTime = 0L
            manager.downloadAndPrepareUpdate(plan, patchRetriesExhausted = runAttemptCount >= MAX_DOWNLOAD_RETRIES).collect { updateProgress ->
              val stageChanged = UpdateWork.state(context).value.stage != updateProgress.stage
              updateOwnState(persist = stageChanged) {
                it.copy(
                  stage = updateProgress.stage,
                  progress = updateProgress.progressPercent,
                  downloadedBytes = updateProgress.downloadedBytes,
                  totalBytes = if (updateProgress.totalBytes > 0L) updateProgress.totalBytes else it.totalBytes,
                )
              }
              val now = SystemClock.elapsedRealtime()
              if (now - lastProgressTime >= 750 || stageChanged) {
                lastProgressTime = now
                setProgress(workDataOf("progress" to updateProgress.progressPercent))
                UpdateNotifications.progress(
                  context = context,
                  id = id,
                  progress = updateProgress.progressPercent,
                  stage = updateProgress.stage,
                )
              }
            }
          }
          currentCoroutineContext().ensureActive()
          UpdateWork.update(context) {
            if (it.requestId == id.toString() &&
              it.stage !in setOf(UpdateStage.INSTALLING, UpdateStage.APPROVAL, UpdateStage.COMPLETE)
            ) {
              it.copy(stage = UpdateStage.READY, progress = 100f)
            } else {
              it
            }
          }
          if (UpdateWork.state(context).value.stage != UpdateStage.READY) return@withContext Result.success()
          UpdateInstaller.install(context, release)
          Result.success()
        } catch (cancelled: CancellationException) {
          // Android also stops this worker when the network drops, and runs it again later. A cancellation
          // by the user is recorded by cancelDownload() or, from the notification, by monitor().
          updateOwnState { if (it.busy) it.copy(stage = UpdateStage.QUEUED, downloadError = false) else it }
          throw cancelled
        } catch (fallback: SmartPatchFallbackException) {
          currentCoroutineContext().ensureActive()
          // Never loop on a broken patch or silently download a much larger full APK without consent.
          if (fallback.deterministicFailure) {
            UpdateWork.recordFailedPatch(context, fallback.patchSha256)
          }
          val fullFallbackPlan =
            UpdateSelectionPlan(
              release = plan.release,
              mode = UpdateDownloadMode.FULL_APK,
              fullAsset = plan.fullAsset,
              targetVersionCode = plan.targetVersionCode,
              targetSha256 = plan.targetSha256,
              installedSha256 = plan.installedSha256,
              fallbackReason = fallback.reason,
            )
          updateOwnState {
            it.copy(
              plan = fullFallbackPlan,
              stage = UpdateStage.FALLBACK_REQUIRED,
              progress = 0f,
              downloadedBytes = 0L,
              totalBytes = plan.fullAsset.size,
              downloadError = false,
              fallbackReason = fallback.reason,
              fallbackMessage = fallback.reason.userMessage,
            )
          }
          UpdateNotifications.status(context, UpdateStage.FALLBACK_REQUIRED)
          Result.failure()
        } catch (verificationError: PackageVerificationException) {
          Log.w("UpdateWork", "Downloaded update failed verification", verificationError)
          updateOwnState {
            it.copy(
              stage = UpdateStage.FAILED,
              downloadError = true,
              fallbackMessage = context.getString(R.string.update_verification_failed),
            )
          }
          UpdateNotifications.status(context, UpdateStage.FAILED)
          Result.failure()
        } catch (storageError: InsufficientStorageException) {
          Log.w("UpdateWork", "Not enough storage for the update", storageError)
          updateOwnState {
            it.copy(
              stage = UpdateStage.FAILED,
              downloadError = true,
              fallbackReason = FallbackReason.INSUFFICIENT_STORAGE,
              fallbackMessage = context.getString(R.string.update_storage_full),
            )
          }
          UpdateNotifications.status(context, UpdateStage.FAILED)
          Result.failure()
        } catch (_: Exception) {
          currentCoroutineContext().ensureActive()
          if (runAttemptCount < MAX_DOWNLOAD_RETRIES) {
            updateOwnState { it.copy(stage = UpdateStage.QUEUED) }
            Result.retry()
          } else {
            updateOwnState { it.copy(stage = UpdateStage.FAILED, downloadError = true) }
            UpdateNotifications.status(context, UpdateStage.FAILED)
            Result.failure()
          }
        } finally {
          UpdateNotifications.cancelProgress(context)
        }
      }
    }
}
