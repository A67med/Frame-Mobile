/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.preferences

import app.gyrolet.mpvrx.preferences.preference.PreferenceStore
import app.gyrolet.mpvrx.utils.security.PinHasher

/** Verifies the credentials created by earlier releases during private media recovery. */
class SecureFolderPreferences(preferenceStore: PreferenceStore) {
  private val pinHash = preferenceStore.getString("secure_folder_pin_hash", "")
  private val pinSalt = preferenceStore.getString("secure_folder_pin_salt", "")
  val securityQuestion = preferenceStore.getString("secure_folder_security_question", "")
  private val answerHash = preferenceStore.getString("secure_folder_security_answer_hash", "")
  private val answerSalt = preferenceStore.getString("secure_folder_security_answer_salt", "")
  val biometricEnabled = preferenceStore.getBoolean("secure_folder_biometric_enabled", false)
  fun isPinSet() = pinHash.get().isNotBlank()
  fun verifyPin(value: String) = isPinSet() && PinHasher.verify(value, pinSalt.get(), pinHash.get())
  fun verifyAnswer(value: String) = answerHash.get().isNotBlank() &&
    PinHasher.verify(value.trim().lowercase(), answerSalt.get(), answerHash.get())

  fun clearAfterRecovery() {
    listOf(pinHash, pinSalt, securityQuestion, answerHash, answerSalt, biometricEnabled).forEach { it.delete() }
  }
}
