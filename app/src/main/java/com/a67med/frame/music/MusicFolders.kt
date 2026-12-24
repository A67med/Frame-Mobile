/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import java.net.URLDecoder

/** What the address of a folder says about it, without asking the system. */
object MusicFolders {
  fun clean(folders: Set<String>): Set<String> = folders.mapNotNullTo(linkedSetOf()) { folder -> folder.trim().ifEmpty { null } }

  /** “Lo-Fi” for “primary:Music/Lo-Fi”, and the name of the storage for a whole one. */
  fun name(treeUri: String): String {
    val (volume, path) = placeOf(treeUri)
    return path.substringAfterLast('/').ifEmpty { volumeName(volume) }.ifEmpty { treeUri }
  }

  /** “Internal storage / Music/Lo-Fi” */
  fun location(treeUri: String): String {
    val (volume, path) = placeOf(treeUri)
    return listOf(volumeName(volume), path).filter { it.isNotEmpty() }.joinToString(" / ").ifEmpty { treeUri }
  }

  private fun placeOf(treeUri: String): Pair<String, String> {
    val id = treeUri.substringAfter("/tree/", "").substringBefore("/document/")
    val decoded = runCatching { URLDecoder.decode(id.replace("+", "%2B"), "UTF-8") }.getOrDefault(id)
    return decoded.substringBefore(':', "") to decoded.substringAfter(':').trim('/')
  }

  private fun volumeName(volume: String): String = if (volume.equals("primary", ignoreCase = true)) "Internal storage" else volume
}
