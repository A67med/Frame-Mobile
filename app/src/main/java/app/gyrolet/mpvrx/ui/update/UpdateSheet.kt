/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame Mobile Update Dialog — matches Frame's visual identity (Frame, Frame Black, Material You)
 * and surfaces Smart Differential Update savings, download progress, and safe Full-APK fallback.
 */

package app.gyrolet.mpvrx.ui.update

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.domain.update.Asset
import app.gyrolet.mpvrx.domain.update.Release
import app.gyrolet.mpvrx.domain.update.UpdateSelectionPlan
import app.gyrolet.mpvrx.presentation.components.ResponsiveBottomSheet
import app.gyrolet.mpvrx.ui.icons.Icons
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameGhostButton
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameTheme
import com.mikepenz.markdown.m3.Markdown
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * One sheet owns the complete update flow, including checking, Smart Update selection,
 * progress, reconstruction, verification, explicit fallback confirmation, and installation.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UpdateSheet(
  state: UpdateUiState,
  currentVersion: String,
  onDismiss: () -> Unit,
  onDownload: () -> Unit,
  onDownloadFullInstead: () -> Unit,
  onConfirmFallback: () -> Unit,
  onCancelDownload: () -> Unit,
  onInstall: () -> Unit,
  onRetryCheck: () -> Unit,
) {
  val frameColors = FrameTheme.colors
  val release = state.release
  val asset = state.asset
  val plan = state.plan
  val busy = state.busy
  val latestVersion = release?.let { releaseVersion(it) }
  val unknownSize = stringResource(R.string.update_unknown_size)

  ResponsiveBottomSheet(
    onDismissRequest = onDismiss,
    dismissEnabled = state.canHide,
    title =
      stringResource(
        when {
          state.readyToInstall -> R.string.update_ready_to_install
          latestVersion.isNullOrBlank() -> R.string.pref_section_updates
          else -> R.string.update_available
        },
      ),
    subtitle =
      latestVersion?.takeIf { it.isNotBlank() }?.let {
        "Frame v$currentVersion \u2192 v$it"
      },
    leadingIcon = if (state.readyToInstall) Icons.RoundedFilled.SystemUpdate else Icons.RoundedFilled.NewReleases,
  ) {
    val notesScroll = rememberScrollState()
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp),
    ) {
      Column(
        modifier = Modifier.weight(1f, fill = false).verticalScroll(notesScroll),
      ) {
        Spacer(Modifier.height(10.dp))

        if (state.checking) {
          Row(
            modifier = Modifier.padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = frameColors.accent,
            )
            Text(
              text = stringResource(R.string.update_checking_updates),
              style = MaterialTheme.typography.bodyMedium,
              color = frameColors.textSecondary,
            )
          }
        }

        state.checkError?.let { error ->
          Surface(
            shape = FrameRadius.CardShape,
            color = frameColors.errorContainer,
            border = BorderStroke(1.dp, frameColors.error.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(error, color = frameColors.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
              FrameGhostButton(
                onClick = onRetryCheck,
                enabled = !busy,
                contentColor = frameColors.onErrorContainer,
              ) {
                Text(stringResource(R.string.ui_retry), fontWeight = FontWeight.SemiBold)
              }
            }
          }
        }

        if (state.noUpdate) {
          Surface(
            shape = FrameRadius.CardShape,
            color = frameColors.surfacePanel,
            border = BorderStroke(1.dp, frameColors.borderSubtle),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = stringResource(R.string.ui_already_using_latest_version),
              style = MaterialTheme.typography.bodyMedium,
              color = frameColors.textPrimary,
              modifier = Modifier.padding(14.dp),
            )
          }
        }

        if (release != null && asset != null) {
          UpdateSummaryCard(
            plan = plan,
            fullAsset = asset,
            publishedAt = release.publishedAt,
            unknownSize = unknownSize,
          )

          Spacer(Modifier.height(14.dp))
          HorizontalDivider(color = frameColors.divider)
          Spacer(Modifier.height(14.dp))

          Text(
            text = stringResource(R.string.update_whats_new),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = frameColors.textPrimary,
          )
          Spacer(Modifier.height(8.dp))
          Markdown(
            content = release.body.ifBlank { stringResource(R.string.update_no_release_notes) },
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(14.dp))
        }
      }

      // Status & progress feedback area
      if (state.fallbackRequired && asset != null) {
        val fullSizeText = formatFileSize(asset.size, unknownSize)
        Surface(
          shape = FrameRadius.CardShape,
          color = frameColors.surfacePanel,
          border = BorderStroke(1.dp, frameColors.warning.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = stringResource(R.string.update_fallback_title),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color = frameColors.textPrimary,
            )
            Text(
              text = state.fallbackMessage ?: stringResource(R.string.update_fallback_default_reason),
              style = MaterialTheme.typography.bodySmall,
              color = frameColors.textSecondary,
            )
            Text(
              text = stringResource(R.string.update_fallback_confirm_prompt, fullSizeText),
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.Medium,
              color = frameColors.textPrimary,
            )
          }
        }
      }

      if (state.downloadError) {
        Text(
          text = state.fallbackMessage ?: stringResource(R.string.update_download_failed),
          color = frameColors.error,
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier.padding(bottom = 8.dp),
        )
      }
      if (state.cancelled) {
        Text(
          text = stringResource(R.string.update_download_cancelled),
          color = frameColors.textSecondary,
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier.padding(bottom = 8.dp),
        )
      }
      if (state.installError) {
        Text(
          text = stringResource(R.string.update_install_failed),
          color = frameColors.error,
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier.padding(bottom = 8.dp),
        )
      }
      if (state.installPermissionRequired) {
        Text(
          text = stringResource(R.string.update_install_permission),
          style = MaterialTheme.typography.bodySmall,
          color = frameColors.textSecondary,
          modifier = Modifier.padding(bottom = 8.dp),
        )
      }
      if (state.awaitingApproval) {
        Text(
          text = stringResource(R.string.update_approval_required),
          style = MaterialTheme.typography.bodySmall,
          color = frameColors.textSecondary,
          modifier = Modifier.padding(bottom = 8.dp),
        )
      }
      state.currentStep()?.let { current -> UpdateStepRow(steps = state.steps(), current = current) }
      if (state.queued) {
        Text(
          text = stringResource(R.string.update_download_waiting),
          style = MaterialTheme.typography.bodySmall,
          color = frameColors.textSecondary,
          modifier = Modifier.padding(bottom = 6.dp),
        )
      }
      if (state.isDownloading) {
        StageProgress(
          label = stringResource(R.string.ui_downloading),
          progress = if (state.queued) -1f else state.progress,
          doneBytes = state.downloadedBytes,
          totalBytes = state.totalBytes,
          unknownSize = unknownSize,
        )
      }
      if (state.isPreparing) {
        StageProgress(
          label = stringResource(R.string.update_preparing),
          progress = state.progress,
          doneBytes = state.downloadedBytes,
          totalBytes = state.totalBytes,
          unknownSize = unknownSize,
        )
      }
      if (state.isVerifying) {
        StageProgress(label = stringResource(R.string.update_verifying))
      }
      if (state.isInstalling) {
        StageProgress(label = stringResource(R.string.update_installing))
      }
      if (state.selecting) {
        Text(
          text = stringResource(R.string.update_checking_download),
          style = MaterialTheme.typography.bodySmall,
          color = frameColors.textSecondary,
          modifier = Modifier.padding(bottom = 6.dp),
        )
      }

      // Accessible secondary path to download the full APK when Smart Update is selected
      if (!busy &&
        !state.readyToInstall &&
        !state.fallbackRequired &&
        plan != null &&
        plan.isSmartUpdate &&
        asset != null
      ) {
        val fullSizeText = formatFileSize(asset.size, unknownSize)
        FrameGhostButton(
          onClick = onDownloadFullInstead,
          enabled = !state.selecting && !state.checking,
          contentColor = frameColors.textSecondary,
          modifier = Modifier.align(Alignment.End),
        ) {
          Text(
            text = stringResource(R.string.update_download_full_instead, fullSizeText),
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (state.isDownloading || state.isPreparing || state.isVerifying) {
          FrameGhostButton(onClick = onDismiss, contentColor = frameColors.textSecondary) {
            Text(stringResource(R.string.update_hide), fontWeight = FontWeight.Medium)
          }
          FrameSecondaryButton(onClick = onCancelDownload) {
            Text(stringResource(R.string.generic_cancel), fontWeight = FontWeight.Medium)
          }
        }
        if (!busy) {
          FrameGhostButton(
            onClick = onDismiss,
            contentColor = frameColors.textSecondary,
          ) {
            Text(
              text = if (release != null) stringResource(R.string.update_later) else stringResource(R.string.ui_close),
              fontWeight = FontWeight.Medium,
            )
          }
          if (release != null && asset != null) {
            if (state.fallbackRequired) {
              val fullSizeText = formatFileSize(asset.size, unknownSize)
              FrameButton(
                onClick = onConfirmFallback,
                enabled = !state.selecting && !state.checking,
              ) {
                Text(
                  text = stringResource(R.string.update_download_full_action, fullSizeText),
                  fontWeight = FontWeight.SemiBold,
                )
              }
            } else {
              FrameButton(
                onClick = if (state.readyToInstall) onInstall else onDownload,
                enabled = !state.selecting && !state.checking,
              ) {
                Text(
                  text =
                    stringResource(
                      when {
                        state.awaitingApproval -> R.string.update_confirm_install
                        state.readyToInstall -> R.string.ui_install
                        state.downloadError -> R.string.ui_retry
                        else -> R.string.update_download_and_install
                      },
                    ),
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun UpdateSummaryCard(
  plan: UpdateSelectionPlan?,
  fullAsset: Asset,
  publishedAt: String,
  unknownSize: String,
) {
  val frameColors = FrameTheme.colors
  val isSmart = plan?.isSmartUpdate == true
  val fullSizeText = formatFileSize(fullAsset.size, unknownSize)
  val downloadSizeText = formatFileSize(plan?.activeDownloadSize ?: fullAsset.size, unknownSize)

  Surface(
    shape = FrameRadius.CardShape,
    color = frameColors.surfacePanel,
    border = BorderStroke(1.dp, frameColors.borderSubtle),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = CircleShape,
            color = if (isSmart) frameColors.accentContainer else frameColors.selectedCapsule,
          ) {
            Text(
              text =
                if (isSmart) {
                  stringResource(R.string.update_smart_update_badge)
                } else {
                  stringResource(R.string.update_full_apk_badge)
                },
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = if (isSmart) frameColors.onAccentContainer else frameColors.textPrimary,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
          if (isSmart && plan != null && plan.savingsPercent > 0) {
            Surface(
              shape = CircleShape,
              color = frameColors.success.copy(alpha = 0.16f),
            ) {
              Text(
                text = stringResource(R.string.update_savings_percent, plan.savingsPercent),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = frameColors.success,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
              )
            }
          }
        }
        Text(
          text = formatDate(publishedAt),
          style = MaterialTheme.typography.labelMedium,
          color = frameColors.textSecondary,
        )
      }

      Text(
        text =
          if (isSmart) {
            stringResource(R.string.update_size_instead_of, downloadSizeText, fullSizeText)
          } else {
            downloadSizeText
          },
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = frameColors.textPrimary,
      )

      Text(
        text = fullAsset.variantLabel,
        style = MaterialTheme.typography.labelMedium,
        color = frameColors.textSecondary,
      )
    }
  }
}

/** Where the update stands: finished stages, the one under way, and what is left. */
@Composable
private fun UpdateStepRow(
  steps: List<UpdateStep>,
  current: UpdateStep,
) {
  val frameColors = FrameTheme.colors
  Row(
    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    steps.forEach { step ->
      val reached = step <= current
      Column(
        modifier = Modifier.weight(1f).semantics { selected = step == current },
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Box(
          Modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(CircleShape)
            .background(if (reached) frameColors.progressActive else frameColors.progressTrack),
        )
        Text(
          text =
            stringResource(
              when (step) {
                UpdateStep.DOWNLOAD -> R.string.update_step_download
                UpdateStep.PATCH -> R.string.update_step_patch
                UpdateStep.VERIFY -> R.string.update_step_verify
                UpdateStep.INSTALL -> R.string.ui_install
              },
            ),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = if (step == current) FontWeight.SemiBold else FontWeight.Normal,
          color = if (step == current) frameColors.textPrimary else frameColors.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

/** One stage's own progress, or a moving bar while its length is unknown ([progress] below zero). */
@Composable
private fun StageProgress(
  label: String,
  progress: Float = -1f,
  doneBytes: Long = 0L,
  totalBytes: Long = -1L,
  unknownSize: String = "",
) {
  val frameColors = FrameTheme.colors
  val barModifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
  Column(
    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(
        text =
          if (progress >= 0f && totalBytes > 0L) {
            "$label ${formatFileSize(doneBytes.coerceAtLeast(0L), "0 B")} / ${formatFileSize(totalBytes, unknownSize)}"
          } else {
            label
          },
        style = MaterialTheme.typography.bodySmall,
        color = frameColors.textSecondary,
      )
      if (progress >= 0f) {
        Text(
          text = stringResource(R.string.update_progress_percent, progress.toInt().coerceIn(0, 100)),
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.SemiBold,
          color = frameColors.accent,
        )
      }
    }
    if (progress < 0f) {
      LinearProgressIndicator(
        modifier = barModifier,
        color = frameColors.progressActive,
        trackColor = frameColors.progressTrack,
      )
    } else {
      LinearProgressIndicator(
        progress = { (progress / 100f).coerceIn(0f, 1f) },
        modifier = barModifier,
        color = frameColors.progressActive,
        trackColor = frameColors.progressTrack,
      )
    }
  }
}

private fun releaseVersion(release: Release): String = release.tagName.removePrefix("v")

private fun formatFileSize(
  size: Long,
  unknownLabel: String,
): String =
  if (size < 0L) {
    unknownLabel
  } else if (size == 0L) {
    "0 B"
  } else {
    app.gyrolet.mpvrx.utils.storage.VideoScanUtils
      .formatFileSize(size)
  }

private fun formatDate(dateString: String): String {
  return try {
    val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
    inputFormat.timeZone = TimeZone.getTimeZone("UTC")
    val date = inputFormat.parse(dateString) ?: return dateString
    val outputFormat = SimpleDateFormat("MMM dd, yyyy", Locale.US)
    outputFormat.format(date)
  } catch (_: Exception) {
    dateString
  }
}
