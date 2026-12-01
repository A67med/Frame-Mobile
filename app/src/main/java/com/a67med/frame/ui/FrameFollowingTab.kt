/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import app.gyrolet.mpvrx.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FramePreferences
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.data.FollowedPersonEntity
import com.a67med.frame.data.FollowingDao
import com.a67med.frame.discovery.FollowingFeedResult
import com.a67med.frame.discovery.RadarRepository
import com.a67med.frame.discovery.RadarTitleItem
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun FrameFollowingTab(
  onOpenMetadataSettings: () -> Unit,
  bottomContentPadding: Dp,
) {
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val followingDao = koinInject<FollowingDao>()
  val radarRepo = koinInject<RadarRepository>()
  val tmdbClient = koinInject<FrameTmdbClient>()
  val framePrefs = koinInject<FramePreferences>()

  val activeProfileId by framePrefs.activeProfileId.collectAsState()
  val tmdbKey by framePrefs.tmdbApiKey.collectAsState()
  val followedPeople by followingDao.observeFollowed(activeProfileId).collectAsState(initial = emptyList())

  var searchQuery by rememberSaveable { mutableStateOf("") }
  var personSearchResults by remember { mutableStateOf<List<TmdbMediaSummary>>(emptyList()) }
  var isSearchingPeople by remember { mutableStateOf(false) }

  var selectedFeedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Upcoming, 1 = Recent
  var feed by remember { mutableStateOf(FollowingFeedResult(emptyList(), emptyList())) }
  var isLoadingFeed by remember { mutableStateOf(false) }
  var feedError by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(searchQuery, tmdbKey) {
    val trimmed = searchQuery.trim()
    if (trimmed.length < 2 || !tmdbClient.hasApiKey()) {
      personSearchResults = emptyList()
      return@LaunchedEffect
    }
    isSearchingPeople = true
    tmdbClient
      .searchPeople(trimmed)
      .onSuccess { personSearchResults = it.results.take(12) }
      .onFailure { personSearchResults = emptyList() }
    isSearchingPeople = false
  }

  suspend fun refreshFeed() {
    if (followedPeople.isEmpty()) {
      feed = FollowingFeedResult(emptyList(), emptyList())
      return
    }
    isLoadingFeed = true
    feedError = null
    radarRepo
      .fetchFollowingFeed(activeProfileId, followedPeople)
      .onSuccess { feed = it }
      .onFailure { feedError = it.message }
    isLoadingFeed = false
  }

  LaunchedEffect(activeProfileId, followedPeople, tmdbKey) {
    refreshFeed()
  }

  val followedIds = remember(followedPeople) { followedPeople.map { it.personId }.toSet() }

  Scaffold(
    containerColor = Color.Transparent,
    topBar = {
      FrameBrandTopBar(
        title = "Following",
        onSearchClick = { backStack.navigateTo(FrameSearchScreen) },
        actions = {
          IconButton(onClick = { scope.launch { refreshFeed() } }) {
            Icon(Icons.RoundedFilled.Refresh, contentDescription = "Refresh Following")
          }
        },
      )
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentPadding = PaddingValues(bottom = bottomContentPadding + 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Search & Follow bar
      item {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Follow actors, directors, writers…") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
      }

      if (isSearchingPeople) {
        item {
          Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp))
          }
        }
      }

      if (personSearchResults.isNotEmpty()) {
        items(personSearchResults, key = { "search_person_${it.id}" }) { person ->
          val isAlreadyFollowed = person.id in followedIds
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { backStack.navigateTo(FramePersonDetailScreen(person.id)) },
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              FrameAsyncImage(
                url = FrameTmdbClient.profileUrl(person.profilePath, "w185"),
                contentDescription = person.displayTitle,
                modifier = Modifier.size(46.dp).clip(CircleShape),
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(person.displayTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!person.knownForDepartment.isNullOrBlank()) {
                  Text(person.knownForDepartment, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
              }
              Button(
                onClick = {
                  scope.launch {
                    if (isAlreadyFollowed) {
                      followingDao.unfollow(activeProfileId, person.id)
                    } else {
                      followingDao.follow(
                        FollowedPersonEntity(
                          profileId = activeProfileId,
                          personId = person.id,
                          name = person.displayTitle,
                          profilePath = person.profilePath,
                          knownForDepartment = person.knownForDepartment.orEmpty(),
                        ),
                      )
                    }
                  }
                },
              ) {
                Text(if (isAlreadyFollowed) "Following" else "Follow")
              }
            }
          }
        }
      }

      // Unlimited Followed People strip
      if (followedPeople.isNotEmpty()) {
        item {
          FrameSectionHeader(title = "Followed People (${followedPeople.size})", eyebrow = "Your Roster")
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(followedPeople, key = { it.personId }) { person ->
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier =
                  Modifier
                    .width(82.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { backStack.navigateTo(FramePersonDetailScreen(person.personId)) }
                    .padding(4.dp),
              ) {
                FrameAsyncImage(
                  url = FrameTmdbClient.profileUrl(person.profilePath, "w185"),
                  contentDescription = person.name,
                  modifier = Modifier.size(62.dp).clip(CircleShape),
                )
                Spacer(Modifier.height(6.dp))
                Text(person.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          }
        }

        // Feed tabs: Upcoming & Recent
        item {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = selectedFeedTab == 0,
              onClick = { selectedFeedTab = 0 },
              label = { Text("Upcoming (${feed.upcoming.size})") },
            )
            FilterChip(
              selected = selectedFeedTab == 1,
              onClick = { selectedFeedTab = 1 },
              label = { Text("Recent (${feed.recent.size})") },
            )
          }
        }

        if (feed.fromCache) {
          item {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.secondaryContainer,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            ) {
              Text(
                "Showing offline cached releases for followed people",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              )
            }
          }
        }

        if (isLoadingFeed && feed.upcoming.isEmpty() && feed.recent.isEmpty()) {
          item {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
              CircularProgressIndicator()
            }
          }
        } else if (feedError != null && feed.upcoming.isEmpty() && feed.recent.isEmpty()) {
          item {
            FrameEmptyState(
              title = "Couldn't refresh followed works",
              message = feedError ?: "Network error",
              primaryActionLabel = "Retry",
              onPrimaryAction = { scope.launch { refreshFeed() } },
            )
          }
        } else {
          val list = if (selectedFeedTab == 0) feed.upcoming else feed.recent
          if (list.isEmpty()) {
            item {
              FrameEmptyState(
                title = if (selectedFeedTab == 0) "No upcoming dated projects" else "No releases in the past year",
                message = "Tap any followed person above to view their full filmography.",
              )
            }
          } else {
            items(list, key = { it.uniqueKey }) { item ->
              FollowingWorkCard(
                item = item,
                onClick = {
                  if (item.mediaType == "tv") {
                    backStack.navigateTo(FrameSeriesDetailScreen(seriesTmdbId = item.tmdbId))
                  } else {
                    backStack.navigateTo(FrameMovieDetailScreen(tmdbId = item.tmdbId))
                  }
                },
              )
            }
          }
        }
      } else if (!tmdbClient.hasApiKey()) {
        item {
          FrameEmptyState(
            title = "Connect TMDB to follow filmmakers",
            message = "Add your free TMDB key in You > Metadata Services to follow actors, directors, writers, and track all their upcoming and recent projects.",
            primaryActionLabel = "Open Metadata Settings",
            onPrimaryAction = onOpenMetadataSettings,
          )
        }
      } else {
        item {
          FrameEmptyState(
            title = "Follow your favorite filmmakers",
            message = "Search for any actor, director, cinematographer, or writer above. Frame aggregates every recent and upcoming work across everyone you follow without duplicates.",
          )
        }
      }
    }
  }
}

@Composable
private fun FollowingWorkCard(
  item: RadarTitleItem,
  onClick: () -> Unit,
) {
  val radius = rememberFrameCornerRadius()
  Surface(
    shape = RoundedCornerShape(radius),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .clip(RoundedCornerShape(radius))
        .clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FrameAsyncImage(
        url = FrameTmdbClient.posterUrl(item.posterPath, "w185"),
        contentDescription = item.title,
        modifier = Modifier.width(56.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
          "${item.displayDate} · ${item.relativeDate}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (item.followedPeople.isNotEmpty()) {
          Text(
            item.followedPeople.joinToString(" · ") { "${it.name} (${it.roleLabel})" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

