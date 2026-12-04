/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.utils.device

import android.content.Context
import android.content.pm.PackageManager

object DeviceFormFactor {

  @Volatile private var cachedPictureInPictureFeature: Boolean? = null

  fun supportsPlaybackPictureInPicture(context: Context): Boolean {
    return cachedPictureInPictureFeature ?: synchronized(this) {
      cachedPictureInPictureFeature ?: context.packageManager
        .hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        .also { cachedPictureInPictureFeature = it }
    }
  }

}
