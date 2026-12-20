package com.a67med.frame.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import app.gyrolet.mpvrx.database.repository.SecureFolderRepository
import app.gyrolet.mpvrx.preferences.SecureFolderPreferences
import app.gyrolet.mpvrx.ui.securefolder.rememberDeviceCredentialPrompt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
internal fun LegacyRecoveryDialog(repository: SecureFolderRepository, initialCount: Int, onClose: () -> Unit) {
  val context = LocalContext.current
  val credentials = koinInject<SecureFolderPreferences>()
  val scope = rememberCoroutineScope()
  var unlocked by rememberSaveable { mutableStateOf(!credentials.isPinSet()) }
  var answer by rememberSaveable { mutableStateOf(false) }
  var input by remember { mutableStateOf("") }
  var message by rememberSaveable { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  var remaining by rememberSaveable { mutableIntStateOf(initialCount) }
  val chooseFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { destination ->
    if (destination != null && unlocked) {
      busy = true
      scope.launch {
        try {
          val copied = repository.recover(context, destination)
          remaining = repository.pending(context)
          if (remaining == 0) credentials.clearAfterRecovery()
          message = "Recovered $copied. $remaining remaining."
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (_: Exception) {
          message = "Recovery was interrupted. Choose a writable folder to continue."
        } finally { busy = false }
      }
    }
  }
  val deviceUnlock = rememberDeviceCredentialPrompt("Recover private media", "Confirm your screen lock",
    onUnavailable = { message = "Screen lock unavailable. Enter your existing PIN." },
    onSuccess = { unlocked = true; input = ""; message = "" })
  AlertDialog(onDismissRequest = { if (!busy) onClose() }, title = { Text("Recover private media") },
    text = {
      Column {
        Text(if (unlocked) "Choose a folder for your private media. Frame reads back each copy before removing the original."
          else "Unlock with the credentials you set in the previous version.")
        if (!unlocked) {
          OutlinedTextField(input, { input = it }, singleLine = true, label = {
            Text(if (answer) credentials.securityQuestion.get() else "Existing PIN")
          }, visualTransformation = PasswordVisualTransformation())
          if (credentials.securityQuestion.get().isNotBlank()) TextButton(onClick = { answer = !answer; input = "" }) {
            Text(if (answer) "Use PIN" else "Use recovery question")
          }
          if (credentials.biometricEnabled.get()) TextButton(onClick = deviceUnlock) { Text("Use screen lock") }
        }
        if (busy) Text("Copying and verifying files…")
        if (message.isNotBlank()) Text(message)
      }
    },
    confirmButton = { TextButton(enabled = !busy, onClick = {
      when {
        remaining == 0 -> onClose()
        unlocked -> chooseFolder.launch(null)
        (if (answer) credentials.verifyAnswer(input) else credentials.verifyPin(input)) -> {
          unlocked = true; input = ""; message = ""
        }
        else -> { input = ""; message = "Could not verify the credential." }
      }
    }) { Text(if (remaining == 0) "Done" else if (unlocked) "Choose folder" else "Unlock") } },
    dismissButton = { if (!busy && remaining > 0) TextButton(onClick = onClose) { Text("Later") } },
  )
}
