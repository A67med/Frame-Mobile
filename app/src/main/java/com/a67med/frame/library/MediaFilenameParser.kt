/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.library

import com.a67med.frame.data.LocalMediaKind

/**
 * Structured result from parsing a local video filename and its parent folder path.
 */
data class ParsedMediaFilename(
  val mediaKind: LocalMediaKind,
  val title: String,
  val year: Int? = null,
  val season: Int? = null,
  val episode: Int? = null,
)

/**
 * Pure Kotlin parser for movie and television video filenames.
 *
 * Handles standard release conventions:
 * - Movies: `Dune.Part.Two.2024.2160p.WEB-DL.DDP5.1.Atmos.H.265.mkv`, `Inception (2010) [1080p].mp4`
 * - TV episodes: `Severance.S02E04.1080p.WEB-DL.mkv`, `Breaking Bad - 3x07 - One Minute.mkv`,
 *   `The Bear/Season 2/Episode 06 - Fishes.mkv`, `Dark.S01E01E02.720p.mkv`
 */
object MediaFilenameParser {
  val SUPPORTED_VIDEO_EXTENSIONS =
    setOf(
      "mkv", "mp4", "m4v", "webm", "avi", "mov", "ts", "m2ts", "mts",
      "wmv", "flv", "mpg", "mpeg", "3gp", "ogv", "vob", "divx",
    )

  private val TV_SXXEXX = Regex("""(?i)\bS(\d{1,2})\s*[._ -]?\s*E(\d{1,3})(?:\s*[-–]?E\d{1,3})?\b""")
  private val TV_NXNN = Regex("""(?i)\b(\d{1,2})x(\d{1,3})\b""")
  private val TV_SEASON_EPISODE_WORDS = Regex("""(?i)\bSeason\s*(\d{1,2})\b.*?\b(?:Episode|Ep\.?)\s*(\d{1,3})\b""")
  private val TV_EPISODE_ONLY = Regex("""(?i)\b(?:Episode|Ep\.?|E)\s*(\d{1,3})\b""")
  private val LEADING_EPISODE_NUMBER = Regex("""^\s*(\d{1,3})(?=\s*[-._ ])""")
  private val FOLDER_SEASON = Regex("""(?i)^(?:Season|Series|S)\s*0?(\d{1,2})$""")
  private val YEAR_IN_PARENS = Regex("""[\(\[](\d{4})[\)\]]""")
  private val YEAR_TOKEN = Regex("""(?<!\d)(19\d{2}|20\d{2})(?!\d)""")
  private val NOISE_BOUNDARY =
    Regex(
      """(?i)\b(2160p|1080p|720p|480p|4k|uhd|hdr10\+?|hdr|dv|dolby\.?vision|web-?dl|webrip|bluray|blu-?ray|bdrip|brrip|remux|dvdrip|hdtv|x264|x265|h\.?264|h\.?265|hevc|av1|xvid|aac|ac3|eac3|ddp?\d\.?\d?|dts(?:-hd)?|truehd|atmos|flac|10bit|8bit|proper|repack|extended|directors?\.?cut|unrated|imax|multi|dual\.?audio|nf|amzn|dsnp|atvp|hmax)\b""",
    )
  private val BRACKET_NOISE = Regex("""\[[^\]]*\]""")

  fun isSupportedVideoFile(fileName: String): Boolean {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return ext in SUPPORTED_VIDEO_EXTENSIONS
  }

  fun parse(
    fileName: String,
    relativePath: String = "",
  ): ParsedMediaFilename {
    val baseName = fileName.substringBeforeLast('.')
    val pathSegments =
      relativePath
        .split('/', '\\')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    val parentFolder = pathSegments.lastOrNull()
    val grandParentFolder = pathSegments.dropLast(1).lastOrNull()

    // 1. Check SxxExx or NxNN in filename
    val tvMatch = TV_SXXEXX.find(baseName) ?: TV_NXNN.find(baseName) ?: TV_SEASON_EPISODE_WORDS.find(baseName)
    if (tvMatch != null) {
      val season = tvMatch.groupValues[1].toIntOrNull()
      val episode = tvMatch.groupValues[2].toIntOrNull()
      val prefixBeforeToken = baseName.substring(0, tvMatch.range.first)
      val rawSeriesTitle =
        cleanTitle(prefixBeforeToken).ifBlank {
          inferSeriesTitleFromFolders(parentFolder, grandParentFolder)
        }
      val (seriesTitle, year) = extractTrailingYear(rawSeriesTitle)
      return ParsedMediaFilename(
        mediaKind = LocalMediaKind.EPISODE,
        title = seriesTitle.ifBlank { cleanTitle(baseName) },
        year = year,
        season = season,
        episode = episode,
      )
    }

    // 2. Check Season folder + Episode number in filename (e.g., "The Bear/Season 2/Episode 06.mkv")
    val folderSeason = seasonFolderNumber(parentFolder)
    val episodeOnlyMatch = TV_EPISODE_ONLY.find(baseName) ?: LEADING_EPISODE_NUMBER.find(baseName)
    if (folderSeason != null && episodeOnlyMatch != null) {
      val season = folderSeason
      val episode = episodeOnlyMatch.groupValues[1].toIntOrNull()
      val rawSeriesTitle =
        grandParentFolder?.let { cleanTitle(it) }?.takeIf { it.isNotBlank() }
          ?: cleanTitle(baseName.substring(0, episodeOnlyMatch.range.first))
      val (seriesTitle, year) = extractTrailingYear(rawSeriesTitle)
      return ParsedMediaFilename(
        mediaKind = LocalMediaKind.EPISODE,
        title = seriesTitle.ifBlank { cleanTitle(baseName) },
        year = year,
        season = season,
        episode = episode,
      )
    }

    // 3. Movie detection: cut at first technical release tag or year boundary
    val strippedBrackets = BRACKET_NOISE.replace(baseName, " ")
    val noiseMatch = NOISE_BOUNDARY.find(strippedBrackets)
    val beforeNoise =
      if (noiseMatch != null && noiseMatch.range.first > 0) {
        strippedBrackets.substring(0, noiseMatch.range.first)
      } else {
        strippedBrackets
      }

    val (movieTitle, year) = extractTrailingYear(beforeNoise)
    val cleanedMovie = cleanTitle(movieTitle)
    val finalTitle =
      if (cleanedMovie.isNotBlank()) {
        cleanedMovie
      } else {
        parentFolder?.let { cleanTitle(extractTrailingYear(it).first) }?.takeIf { it.isNotBlank() }
          ?: cleanTitle(baseName)
      }

    return ParsedMediaFilename(
      mediaKind = LocalMediaKind.MOVIE,
      title = finalTitle.ifBlank { baseName },
      year = year,
    )
  }

  private fun seasonFolderNumber(folder: String?): Int? = when {
    folder == null -> null
    folder.equals("Specials", ignoreCase = true) -> 0
    else -> FOLDER_SEASON.matchEntire(folder)?.groupValues?.get(1)?.toIntOrNull()
  }

  private fun inferSeriesTitleFromFolders(
    parentFolder: String?,
    grandParentFolder: String?,
  ): String {
    if (seasonFolderNumber(parentFolder) != null) {
      return grandParentFolder?.let(::cleanTitle).orEmpty()
    }
    return parentFolder?.let(::cleanTitle).orEmpty()
  }

  private fun extractTrailingYear(input: String): Pair<String, Int?> {
    val currentMaxYear = 2035
    // Prefer parenthesized/bracketed year first, e.g. "2001 A Space Odyssey (1968)"
    val parenMatches = YEAR_IN_PARENS.findAll(input).toList()
    val validParen =
      parenMatches.lastOrNull { m ->
        val y = m.groupValues[1].toIntOrNull() ?: 0
        y in 1900..currentMaxYear
      }
    if (validParen != null) {
      val year = validParen.groupValues[1].toInt()
      val titlePart = input.substring(0, validParen.range.first).trim()
      if (titlePart.isNotEmpty()) return titlePart to year
    }

    // Otherwise check standalone year token (not at index 0, so "1917" stays title "1917"!)
    val tokenMatches = YEAR_TOKEN.findAll(input).toList()
    val validToken =
      tokenMatches.lastOrNull { m ->
        val y = m.groupValues[1].toIntOrNull() ?: 0
        y in 1900..currentMaxYear && m.range.first > 1
      }
    if (validToken != null) {
      val year = validToken.groupValues[1].toInt()
      val titlePart = input.substring(0, validToken.range.first).trim()
      if (titlePart.isNotEmpty()) return titlePart to year
    }
    return input to null
  }

  private fun cleanTitle(raw: String): String =
    raw
      .replace('.', ' ')
      .replace('_', ' ')
      .replace(Regex("""\s*[-–—]+\s*$"""), "")
      .replace(Regex("""^\s*[-–—]+\s*"""), "")
      .replace(Regex("""\s{2,}"""), " ")
      .trim()
}
