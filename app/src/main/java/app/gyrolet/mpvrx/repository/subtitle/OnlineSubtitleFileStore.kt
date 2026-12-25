/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.repository.subtitle

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import app.gyrolet.mpvrx.preferences.SubtitlesPreferences
import app.gyrolet.mpvrx.utils.media.ChecksumUtils
import app.gyrolet.mpvrx.utils.media.MediaInfoParser
import app.gyrolet.mpvrx.utils.media.resolveSubtitleLookupDirectories
import app.gyrolet.mpvrx.utils.media.resolveSubtitleStorageDirectory
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.ResponseBody
import okio.Buffer
import java.io.IOException
import java.io.File
import java.util.Locale

/** Read decoded bytes, including chunked and transparently decompressed HTTP bodies. */
internal suspend fun ResponseBody.readSubtitleBytes(limit: Long = 32L * 1024 * 1024): ByteArray {
  if (contentLength() > limit) throw IOException("Subtitle download exceeds the size limit")
  val buffer = Buffer()
  val input = source()
  while (buffer.size <= limit) {
    currentCoroutineContext().ensureActive()
    val count = input.read(buffer, minOf(8192L, limit + 1 - buffer.size))
    if (count == -1L) return buffer.readByteArray()
  }
  throw IOException("Subtitle download exceeds the size limit")
}

class OnlineSubtitleFileStore(
  private val context: Context,
  private val preferences: SubtitlesPreferences,
) {
  fun save(
    bytes: ByteArray,
    subtitle: OnlineSubtitle,
    mediaTitle: String,
  ): Uri {
    if (SubtitleArchiveExtractor.looksLikeHtml(bytes)) {
      throw IllegalStateException("Downloaded file is HTML, not a subtitle")
    }

    val selectedEpisode = subtitle.selectedSubdlGroupEpisode()
    val extracted =
      SubtitleArchiveExtractor.extractBest(
        bytes = bytes,
        preferredName = subtitle.fileName ?: subtitle.displayName,
        preferredEpisode = selectedEpisode,
      )
    if (extracted == null && SubtitleArchiveExtractor.isSupportedArchive(bytes)) {
      val selectedEpisodeMessage = selectedEpisode?.let { " for episode $it" }.orEmpty()
      throw IllegalStateException(
        "Downloaded subtitle archive did not contain a supported subtitle file$selectedEpisodeMessage",
      )
    }
    val extension =
      extracted?.extension
        ?: subtitle.format?.lowercase(Locale.ROOT)?.takeIf { it in STANDARD_SUBTITLE_EXTENSIONS }
        ?: SubtitleArchiveExtractor.extensionFromName(subtitle.fileName)?.takeIf { it in STANDARD_SUBTITLE_EXTENSIONS }
        ?: SubtitleArchiveExtractor.extensionFromName(subtitle.url)?.takeIf { it in STANDARD_SUBTITLE_EXTENSIONS }
        ?: "srt"

    val payload = extracted?.bytes ?: bytes
    check(payload.isNotEmpty()) { "Downloaded subtitle is empty" }
    if (SubtitleArchiveExtractor.looksLikeHtml(payload)) {
      throw IllegalStateException("Downloaded file is HTML, not a subtitle")
    }

    val subFileName =
      buildSubtitleFileName(
        mediaTitle = mediaTitle,
        subtitle = subtitle,
        extractedFileName = extracted?.fileName,
        extension = extension,
      )
    return write(mediaTitle, subFileName, payload)
  }

  /** Everything that is downloaded or made for a video goes into one folder, in the place chosen in Settings. */
  fun write(
    mediaTitle: String,
    fileName: String,
    bytes: ByteArray,
  ): Uri {
    val chosen = preferences.subtitleSaveFolder.get()
    if (chosen.isNotBlank()) {
      val folderName = folderNameOf(mediaTitle)
      val parent = resolveSubtitleStorageDirectory(context, chosen, createIfMissing = true)?.takeIf { it.exists() }
      val folder = parent?.let { it.findFile(folderName) ?: it.createDirectory(folderName) }
      val file = folder?.let { it.findFile(fileName) ?: it.createFile(mimeForSubtitle(fileName.substringAfterLast('.')), fileName) }
      if (file != null) {
        checkNotNull(context.contentResolver.openOutputStream(file.uri, "wt")) {
          "Could not open the subtitle file for writing"
        }.use { it.write(bytes) }
        return file.uri
      }
    }
    val file = File(ownFolder(mediaTitle), fileName)
    file.parentFile?.mkdirs()
    file.writeBytes(bytes)
    return Uri.fromFile(file)
  }

  /** What was downloaded or made for a video before, and what someone put into a folder with its name. */
  fun filesFor(mediaTitle: String): List<DocumentFile> {
    val video = MediaInfoParser.parse(mediaTitle)
    val places = resolveSubtitleLookupDirectories(context, preferences.subtitleSaveFolder.get())
    val downloaded = places.mapNotNull { it.findFile(folderNameOf(mediaTitle)) }.flatMap { it.files() }
    // The folder of a show may hold the subtitles of all its episodes.
    val named =
      setOf(mediaTitle.substringBeforeLast('.'), video.title)
        .flatMap { name -> places.mapNotNull { it.findFile(name) } }
        .flatMap { it.files() }
        .filterNot { file ->
          val info = MediaInfoParser.parse(file.name.orEmpty())
          video.episode != null && info.episode != null && (info.episode != video.episode || (info.season ?: video.season) != video.season)
        }
    val own = ownFolder(mediaTitle).listFiles().orEmpty().filter(File::isFile).map(DocumentFile::fromFile)
    return (downloaded + named + own).distinctBy { it.uri.toString() }
  }

  private fun DocumentFile.files(): List<DocumentFile> = if (isDirectory) listFiles().filter { it.isFile } else emptyList()

  fun find(
    mediaTitle: String,
    fileName: String,
  ): Uri? = filesFor(mediaTitle).firstOrNull { it.name == fileName && it.length() > 0 }?.uri

  /** Whether Frame wrote this file, so that it may delete it again. Files that someone picked are not Frame's to delete. */
  fun owns(
    uri: Uri,
    mediaTitle: String,
  ): Boolean =
    when (uri.scheme) {
      "file" -> uri.path?.let { path -> listOfNotNull(context.getExternalFilesDir(null), context.filesDir).any { File(path).startsWith(it) } } == true
      "content" -> {
        val chosen = preferences.subtitleSaveFolder.get().ifBlank { null }?.let(Uri::parse)
        chosen?.authority == uri.authority &&
          runCatching {
            DocumentsContract.getTreeDocumentId(uri) == DocumentsContract.getTreeDocumentId(chosen) &&
              DocumentsContract.getDocumentId(uri).split('/').let { path -> path.getOrNull(path.size - 2) == folderNameOf(mediaTitle) }
          }.getOrDefault(false)
      }
      else -> false
    }

  fun delete(uri: Uri): Boolean {
    val file = if (uri.scheme == "content") DocumentFile.fromSingleUri(context, uri) else uri.path?.let { DocumentFile.fromFile(File(it)) }
    return file?.takeIf { it.exists() }?.delete() == true
  }

  /** Everything in Frame's own folder. What was saved into a folder chosen in Settings belongs to its owner. */
  fun ownFiles(): List<File> = ownFolders().flatMap { it.walkTopDown() }.filter(File::isFile)

  fun deleteOwnFiles() = ownFolders().forEach(File::deleteRecursively)

  private fun folderNameOf(mediaTitle: String): String = ChecksumUtils.getCRC32(mediaTitle)

  private fun ownFolders(): List<File> = ownPlace().listFiles()?.filter(File::isDirectory).orEmpty()

  private fun ownFolder(mediaTitle: String): File = File(ownPlace(), folderNameOf(mediaTitle))

  private fun ownPlace(): File = File(context.getExternalFilesDir(null) ?: context.filesDir, "Movies")

  private fun String.sanitizeFilePart(): String =
    replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_")
      .replace(Regex("""\s+"""), " ")
      .trim(' ', '.')
      .ifBlank { "subtitle" }

  private fun buildSubtitleFileName(
    mediaTitle: String,
    subtitle: OnlineSubtitle,
    extractedFileName: String?,
    extension: String,
  ): String {
    val mediaBase =
      cleanFileStem(mediaTitle)
        ?.takeUnless(::isGenericSubtitleName)
        ?: cleanFileStem(subtitle.media)
        ?: "subtitle"
    val sourcePart = cleanSourceName(subtitle.source)
    val releasePart =
      listOf(
        extractedFileName,
        subtitle.fileName,
        subtitle.release,
        subtitle.displayName,
      ).firstNotNullOfOrNull { raw ->
        cleanFileStem(raw)
          ?.takeIf { isUsefulDescriptor(it, mediaBase, sourcePart) }
      }
    val languagePart =
      (subtitle.language?.takeIf { it.isNotBlank() } ?: subtitle.displayLanguage)
        .sanitizeFilePart()
        .takeUnless { it.equals("unknown", ignoreCase = true) || it.equals("subtitle", ignoreCase = true) }
        ?: "und"

    val parts =
      listOf(mediaBase, releasePart, sourcePart)
        .mapNotNull { it?.sanitizeFilePart()?.takeIf(String::isNotBlank) }
        .distinctBy { it.normalizedFilePart() }
        .map { it.take(MAX_FILE_PART_LENGTH).trim(' ', '.') }

    val suffix = ".${languagePart.take(MAX_FILE_PART_LENGTH).trim(' ', '.')}.$extension"
    val stem = parts.joinToString(".").take(MAX_FILE_STEM_LENGTH - suffix.length).trim(' ', '.')
    return "$stem$suffix"
  }

  private fun cleanSourceName(value: String?): String? =
    cleanFileStem(value)
      ?.replace(Regex("""\s+(com|org|net)$""", RegexOption.IGNORE_CASE), "")
      ?.trim()
      ?.takeUnless(::isGenericSubtitleName)

  private fun cleanFileStem(value: String?): String? {
    if (value.isNullOrBlank()) return null
    var stem =
      value
        .substringBefore('?')
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .trim()
    while (true) {
      val extension = stem.substringAfterLast('.', "").lowercase(Locale.ROOT)
      if (extension !in STRIPPED_FILE_EXTENSIONS || !stem.contains('.')) break
      stem = stem.substringBeforeLast('.').trim()
    }
    return stem
      .replace(Regex("""[._]+"""), " ")
      .sanitizeFilePart()
      .takeIf { it.isNotBlank() }
  }

  private fun isUsefulDescriptor(
    value: String,
    mediaBase: String,
    sourcePart: String?,
  ): Boolean {
    if (isGenericSubtitleName(value)) return false
    val normalized = value.normalizedFilePart()
    if (normalized.none { it.isLetter() }) return false
    if (normalized == mediaBase.normalizedFilePart()) return false
    if (sourcePart != null && normalized == sourcePart.normalizedFilePart()) return false
    if (normalized.length <= 3 && mediaBase.normalizedFilePart().contains(normalized)) return false
    return true
  }

  private fun isGenericSubtitleName(value: String): Boolean = value.normalizedFilePart() in GENERIC_SUBTITLE_NAMES

  private fun String.normalizedFilePart(): String = lowercase(Locale.ROOT).replace(Regex("""[^\p{L}\p{N}]+"""), "")

  private fun mimeForSubtitle(extension: String): String =
    android.webkit.MimeTypeMap
      .getSingleton()
      .getMimeTypeFromExtension(extension)
      ?: "application/octet-stream"

  private companion object {
    val STANDARD_SUBTITLE_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt", "sub")
    val STRIPPED_FILE_EXTENSIONS =
      STANDARD_SUBTITLE_EXTENSIONS +
        setOf("zip", "rar", "7z", "txt", "mkv", "mp4", "avi", "mov", "wmv", "flv", "webm", "m4v", "ts")
    val GENERIC_SUBTITLE_NAMES =
      setOf(
        "sub",
        "subs",
        "subtitle",
        "subtitles",
        "download",
        "file",
        "unknown",
        "und",
        "en",
        "eng",
        "english",
        "es",
        "spa",
        "spanish",
        "fr",
        "fre",
        "french",
        "de",
        "ger",
        "german",
        "it",
        "ita",
        "italian",
        "pt",
        "por",
        "portuguese",
      )
    const val MAX_FILE_PART_LENGTH = 80
    const val MAX_FILE_STEM_LENGTH = 180
  }
}
