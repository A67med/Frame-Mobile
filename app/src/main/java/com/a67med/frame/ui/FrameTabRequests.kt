/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import app.gyrolet.mpvrx.presentation.Screen
import com.a67med.frame.core.FramePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How a screen on top of the tabs opens one of them, for example Insights showing a genre in the
 * Library. The tabs answer as soon as they are on screen again, so the caller only has to close itself.
 */
class FrameTabRequests(
  private val preferences: FramePreferences,
) {
  internal class Request(
    val destination: FrameDestination,
    val librarySection: Int? = null,
  )

  private val _request = MutableStateFlow<Request?>(null)
  internal val request: StateFlow<Request?> = _request.asStateFlow()

  /** Shows exactly [filters]: a leftover quick filter would hide titles the user was promised. */
  internal fun openLibrary(
    section: Int,
    filters: LibraryFilters? = null,
    quickFilter: LibraryQuickFilter = LibraryQuickFilter.ALL,
  ) {
    if (filters != null) {
      preferences.libraryFilters.set(filters.encode())
      preferences.libraryQuickFilter.set(quickFilter.name)
      preferences.libraryUnmatchedOnly.set(false)
    }
    _request.value = Request(FrameDestination.LIBRARY, section)
  }

  internal fun open(destination: FrameDestination) {
    _request.value = Request(destination)
  }

  internal fun done(request: Request) {
    _request.compareAndSet(request, null)
  }

  private val _page = MutableStateFlow<Screen?>(null)

  /** A page for something that has no way there itself, such as the music player. */
  internal val page: StateFlow<Screen?> = _page.asStateFlow()

  internal fun openPage(screen: Screen) {
    _page.value = screen
  }

  internal fun opened(screen: Screen) {
    _page.compareAndSet(screen, null)
  }
}
