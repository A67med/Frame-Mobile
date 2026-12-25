/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.di

import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameStorage
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.data.FrameDatabase
import com.a67med.frame.discovery.RadarRepository
import com.a67med.frame.library.CinemaCollectionRepository
import com.a67med.frame.library.FrameLibraryHealth
import com.a67med.frame.library.FrameLibraryStore
import com.a67med.frame.library.FramePlaybackSync
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.ui.FrameHomeFeed
import com.a67med.frame.ui.FrameLibraryFeed
import com.a67med.frame.ui.FrameMusicFeed
import com.a67med.frame.ui.FrameRadarFeed
import com.a67med.frame.ui.FrameSearchFeed
import com.a67med.frame.ui.FrameTabRequests
import com.a67med.frame.music.CoverArtArchiveRepository
import com.a67med.frame.music.MusicBrainzClient
import com.a67med.frame.music.MusicCovers
import com.a67med.frame.music.MusicCrossfadeController
import com.a67med.frame.music.MusicLibraryStore
import com.a67med.frame.music.MusicPlayback
import com.a67med.frame.subtitles.OpenSubtitlesRepository
import com.a67med.frame.widget.FrameWidgetSync
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val FrameModule =
  module {
    single { FramePreferences(get()) }
    single { FrameDatabase.create(androidContext()) }
    single { get<FrameDatabase>().libraryDao() }
    single { get<FrameDatabase>().watchHistoryDao() }
    single { get<FrameDatabase>().radarCacheDao() }
    single { get<FrameDatabase>().cinemaCollectionDao() }

    single { FrameTmdbClient(get(), get(), get()) }
    single { FrameLibraryStore(get(), get()) }
    single { CinemaCollectionRepository(get(), get(), get(), get(), get()) }
    single { SmartLibraryManager(androidContext(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    single { FrameLibraryHealth(get(), get()) }
    single { FrameHomeFeed(get(), get(), get(), get()) }
    single { FrameLibraryFeed(get(), get()) }
    single { FrameRadarFeed(get(), get()) }
    single { FrameTabRequests(get()) }
    single { FramePlaybackSync(androidContext(), get(), get(), get(), get()) }
    single { RadarRepository(get(), get()) }
    single { OpenSubtitlesRepository(get(), get(), get(), get()) }
    single { MusicBrainzClient(androidContext(), get(), get(), get()) }
    single { CoverArtArchiveRepository(androidContext(), get(), get(), get(), get()) }
    single { MusicCrossfadeController(get()) }
    single { MusicLibraryStore(androidContext(), get(), get(), get(), get(), get(), get(), get()) }
    single { MusicPlayback(androidContext(), get(), get()) }
    single { FrameStorage(androidContext(), get(), get(), get(), get(), get()) }
    single { MusicCovers(androidContext(), get(), get()) }
    single { FrameWidgetSync(androidContext(), get(), get(), get(), get(), get(), get(), get()) }
    single { FrameMusicFeed(get(), get(), get(), get(), get()) }
    single { FrameSearchFeed(get(), get(), get(), get(), get(), get()) }
  }
