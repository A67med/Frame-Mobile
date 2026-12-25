// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.library

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.gyrolet.mpvrx.utils.media.MediaInfoParser
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Skip markers and online subtitles look a video up by the title in the player, so it has to be readable again. */
@RunWith(AndroidJUnit4::class)
class PlayerTitleTest {
  private fun episode(
    show: String,
    season: Int,
    number: Int,
    name: String?,
  ) = LibraryMediaEntity(
    folderId = 1L,
    documentUri = "content://frame/file/1",
    fileName = "file.mkv",
    relativePath = "file.mkv",
    fileSize = 1L,
    lastModified = 1L,
    mediaKind = LocalMediaKind.EPISODE.name,
    parsedTitle = show,
    title = show,
    seasonNumber = season,
    episodeNumber = number,
    episodeTitle = name,
  )

  @Test
  fun theParserFindsShowSeasonAndEpisodeAgain() {
    for ((show, name) in listOf("Station Zero" to "Borrowed Air", "9-1-1" to "Pilot", "Show" to null, "The Office" to "Episode 5", "Col·lecció" to "Dia 2", "1899" to "The Ship")) {
      val title = episode(show, 2, 14, name).playerTitle()
      val read = MediaInfoParser.parse(title)
      assertEquals("season of $title", 2, read.season)
      assertEquals("episode of $title", 14, read.episode)
      assertEquals("type of $title", "tv", read.type)
      if (show != "9-1-1") assertEquals("show of $title", show, read.title)
    }
  }
}
