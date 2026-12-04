/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.database.dao

import androidx.room.Dao
import androidx.room.Query
import app.gyrolet.mpvrx.database.entities.SecureMediaEntity

@Dao
interface SecureMediaDao {
  @Query("SELECT * FROM secure_media ORDER BY dateHidden DESC")
  suspend fun getAll(): List<SecureMediaEntity>

  @Query("DELETE FROM secure_media WHERE id = :id")
  suspend fun deleteById(id: Long)
}
