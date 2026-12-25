/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package app.gyrolet.mpvrx.ui.player.controls.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.PlayerViewModel
import app.gyrolet.mpvrx.ui.theme.AppMotion
import com.a67med.frame.theme.FrameMotion

/** Says that subtitles are being made while the video goes on, and leads to the panel where that can be stopped. */
@Composable
internal fun SubtitleStatusCapsule(
  viewModel: PlayerViewModel,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val translation by viewModel.subtitleTranslation.collectAsState()
  val isListening by viewModel.isRealtimeSubsActive.collectAsState()
  val captions = stringResource(R.string.realtime_subtitles_label)
  val now =
    translation?.takeIf { it.isRunning }?.let { if (it.progress.total > 0) "${it.headline} · ${it.percent}" else it.headline }
      ?: captions.takeIf { isListening }
  // The words stay until it is gone.
  var last by remember { mutableStateOf("") }
  if (now != null && now != last) SideEffect { last = now }
  val motion = FrameMotion.of(AppMotion.playerReducedMotion())

  AnimatedVisibility(visible = now != null, modifier = modifier, enter = motion.join(), exit = motion.leave()) {
    Surface(
      shape = CircleShape,
      color = Color.Black.copy(alpha = 0.65f),
      contentColor = Color.White,
      modifier = Modifier.minimumInteractiveComponentSize().clip(CircleShape).clickable(role = Role.Button, onClickLabel = stringResource(R.string.btn_label_subtitles), onClick = onClick),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      ) {
        Icon(Icons.RoundedFilled.Translate, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
        Text(now ?: last, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
  }
}
