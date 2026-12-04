/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.utils.device

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.ui.components.AppToast

internal inline fun Activity.startForResultOrToast(
  intent: Intent,
  requestCode: Int,
  start: (Intent) -> Unit,
) {
  try {
    start(intent)
  } catch (error: ActivityNotFoundException) {
    if (requestCode < 0) throw error
    AppToast.warning(this, getString(R.string.no_app_for_action))
  }
}
