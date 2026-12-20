/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.player

import android.content.Context
import androidx.annotation.StringRes
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.preferences.MpvConfigOverridePolicy
import app.gyrolet.mpvrx.ui.components.AppToast
import app.gyrolet.mpvrx.ui.components.AppToastType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * HW+ (direct MediaCodec) hands frames to the renderer as GPU images, so mpv skips CPU video
 * filters (`vf`) and shader passes hooked on the LUMA/CHROMA planes for them.
 */
internal object HwPlusGuard {
  private const val SWITCH_TIMEOUT_MS = 3_000L
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var switchJob: Job? = null

  private fun inUse(): Boolean =
    (PlaybackSession.propString.cachedValue("hwdec-current") ?: PlaybackSession.getPropertyString("hwdec-current")) ==
      Decoder.HWPlus.value

  /**
   * Returns true, and says why in a toast, when HW+ would silently ignore [feature].
   * The toast can switch to HW decoding and then run [retry].
   */
  fun blocks(
    context: Context,
    @StringRes feature: Int,
    retry: () -> Unit,
  ): Boolean {
    // Switching to HW decoding cannot help there; its copied frames could not be shown at all.
    if (MediaCodecEmbed.blocks(context, feature)) return true
    if (!inUse()) return false
    val expectedGeneration = PlaybackSession.state.value.generation
    val toast =
      AppToast
        .makeText(
          context,
          context.getString(R.string.player_hwplus_unsupported, context.getString(feature)),
          AppToast.LENGTH_LONG,
        ).withType(AppToastType.Warning)
    if (!MpvConfigOverridePolicy.isOwnedByMpvConf("hwdec")) {
      toast.withAction(context.getString(R.string.player_hwplus_use_hw)) {
        if (!PlaybackSession.isCurrentGeneration(expectedGeneration)) return@withAction
        val hwdecFlow = PlaybackSession.propString["hwdec-current"]
        PlaybackSession.setPropertyString("hwdec", Decoder.HW.value)
        switchJob?.cancel()
        switchJob =
          scope.launch {
            // A filter added before the swap would get a HW+ frame and stay disabled.
            val switched =
              withTimeoutOrNull(SWITCH_TIMEOUT_MS) {
                hwdecFlow.first { it != Decoder.HWPlus.value }
              } != null
            if (switched && PlaybackSession.isCurrentGeneration(expectedGeneration)) retry()
          }
      }
    }
    toast.show()
    return true
  }
}
