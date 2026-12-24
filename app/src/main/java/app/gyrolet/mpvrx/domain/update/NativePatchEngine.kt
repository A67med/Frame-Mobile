/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Native HDiffPatch (SHDiff + zlib) streaming APK patcher bridge.
 */

package app.gyrolet.mpvrx.domain.update

import java.io.File
import java.io.IOException

/**
 * Kotlin bridge for `libframepatch.so` — bounded-memory streaming reconstruction
 * of single-compressed HDiffPatch (`hdiffpatch-zlib`) deltas.
 */
object NativePatchEngine {
  const val FORMAT_NAME = "hdiffpatch-zlib"
  const val FORMAT_VERSION = 1
  const val DEFAULT_CACHE_BYTES: Long = 2L * 1024L * 1024L
  const val MAX_STEP_MEM_BYTES: Long = 16L * 1024L * 1024L

  private val loadResult: Result<Unit> by lazy {
    runCatching { System.loadLibrary("framepatch") }
  }

  fun isAvailable(): Boolean = loadResult.isSuccess

  /**
   * Reconstructs [outputFile] from [sourceApkFile] and [patchFile] with strict
   * pre-patch size & memory-cap enforcement inside native code.
   */
  @Throws(IOException::class)
  fun applyPatch(
    sourceApkFile: File,
    patchFile: File,
    outputFile: File,
    expectedOldSize: Long,
    expectedNewSize: Long,
    maxStepMemBytes: Long = MAX_STEP_MEM_BYTES,
    cacheBytes: Long = DEFAULT_CACHE_BYTES,
  ) {
    if (!isAvailable()) {
      throw IOException("Native patch engine unavailable", loadResult.exceptionOrNull())
    }
    val code =
      nativeApplyPatch(
        oldPath = sourceApkFile.absolutePath,
        patchPath = patchFile.absolutePath,
        outPath = outputFile.absolutePath,
        expectedOldSize = expectedOldSize,
        expectedNewSize = expectedNewSize,
        maxStepMemBytes = maxStepMemBytes,
        cacheBytes = cacheBytes,
      )
    if (code != 0) {
      outputFile.delete()
      throw PatchEngineException(code, "Differential patch reconstruction failed (${describeError(code)}, code=$code)")
    }
  }

  private fun describeError(code: Int): String =
    when (code) {
      -1 -> "invalid arguments"
      -2 -> "cannot open installed base APK"
      -3 -> "cannot open downloaded patch"
      -4 -> "cannot open temporary output file"
      -5 -> "invalid or corrupted patch header"
      -6 -> "installed APK size mismatch"
      -7 -> "target APK size mismatch"
      -8 -> "unsupported patch compression format"
      -9 -> "patch memory requirement exceeds safety cap"
      -10 -> "out of memory during reconstruction"
      -11 -> "patch stream apply failure"
      -12 -> "reconstructed output size mismatch"
      -13 -> "filesystem flush/close error"
      else -> "unknown native error"
    }

  @JvmStatic
  private external fun nativeApplyPatch(
    oldPath: String,
    patchPath: String,
    outPath: String,
    expectedOldSize: Long,
    expectedNewSize: Long,
    maxStepMemBytes: Long,
    cacheBytes: Long,
  ): Int
}

/** [blamesPatch] is false when the device, not the patch, was the problem (file access, memory, storage). */
internal class PatchEngineException(
  val code: Int,
  message: String,
) : IOException(message) {
  val blamesPatch: Boolean get() = code !in setOf(-2, -3, -4, -10, -13)
}
