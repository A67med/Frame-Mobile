/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.di

import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.FrameDatabase
import com.a67med.frame.data.ProfileEntity
import com.a67med.frame.discovery.RadarRepository
import com.a67med.frame.library.FramePlaybackSync
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.subtitles.OpenSubtitlesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val FrameModule =
  module {
    single { FramePreferences(get()) }
    single {
      val db = FrameDatabase.create(androidContext())
      val prefs = get<FramePreferences>()
      CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        val existing = db.profileDao().getAll()
        if (existing.isEmpty()) {
          val defaultId =
            db.profileDao().insert(
              ProfileEntity(
                name = "Main Profile",
                avatarColorHex = "#F3AE69",
                avatarInitial = "F",
                preferredSubtitleLang = "ar,en",
                isDefault = true,
              ),
            )
          prefs.activeProfileId.set(defaultId)
        } else if (existing.none { it.id == prefs.activeProfileId.get() }) {
          prefs.activeProfileId.set(existing.first().id)
        }
      }
      db
    }
    single { get<FrameDatabase>().profileDao() }
    single { get<FrameDatabase>().libraryDao() }
    single { get<FrameDatabase>().watchHistoryDao() }
    single { get<FrameDatabase>().watchlistDao() }
    single { get<FrameDatabase>().collectionDao() }
    single { get<FrameDatabase>().followingDao() }
    single { get<FrameDatabase>().radarCacheDao() }
    single { get<FrameDatabase>().customThemeDao() }

    single { FrameTmdbClient(get(), get()) }
    single { SmartLibraryManager(androidContext(), get(), get(), get(), get()) }
    single { FramePlaybackSync(get(), get(), get(), get()) }
    single { RadarRepository(get(), get()) }
    single { OpenSubtitlesRepository(get(), get(), get(), get()) }
  }
