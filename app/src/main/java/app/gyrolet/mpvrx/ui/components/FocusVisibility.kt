// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties

internal fun Modifier.focusableWhen(visible: Boolean): Modifier = focusProperties { if (!visible) canFocus = false }
