/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.appPressFeedback
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import com.a67med.frame.core.FrameAsyncImage
import com.a67med.frame.core.FrameTmdbClient
import com.a67med.frame.core.TmdbMediaSummary
import com.a67med.frame.data.WatchProgressEntity
import com.a67med.frame.library.CinemaCollection
import com.a67med.frame.library.ContinueWatchingEligibility
import com.a67med.frame.library.EpisodeHit
import com.a67med.frame.library.LibrarySnapshot
import com.a67med.frame.library.PersonHit
import com.a67med.frame.library.SmartLibraryManager
import com.a67med.frame.library.episodeCode
import com.a67med.frame.library.formatRating
import com.a67med.frame.library.formatRuntime
import com.a67med.frame.library.formatTimeLeft
import com.a67med.frame.library.countOf
import com.a67med.frame.library.posterProgress
import com.a67med.frame.music.CoverSize
import com.a67med.frame.music.MusicPlayback
import com.a67med.frame.music.NowPlaying
import com.a67med.frame.music.facts
import com.a67med.frame.theme.FrameActionRow
import com.a67med.frame.theme.FrameButton
import com.a67med.frame.theme.FrameChip
import com.a67med.frame.theme.FrameIconButton
import com.a67med.frame.theme.FrameRadius
import com.a67med.frame.theme.FrameSecondaryButton
import com.a67med.frame.theme.FrameTheme
import com.a67med.frame.theme.FrameTone
import app.gyrolet.mpvrx.ui.theme.fontFamilyForText
import com.a67med.frame.library.movieFacts
import com.a67med.frame.theme.frameItemMotion
import com.a67med.frame.theme.frameListPadding
import com.a67med.frame.theme.frameMotion
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

/** How many results of a kind stand in the list of everything. */
private const val FIRST_HITS = 4
private const val FIRST_SETTINGS = 3
private const val FIRST_ONLINE = 6

private enum class SearchPhase { START, WAITING, RESULTS, NOTHING }

/**
 * One search for all of Frame: movies, shows, episodes, collections, people, music and settings on
 * this device, then what TMDB knows about titles that are not here. Results of TMDB stand apart and
 * have no play button, because there is nothing to play.
 */
@Serializable
object FrameSearchScreen : Screen {
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val resources = LocalResources.current
    val backStack = LocalBackStack.current
    val keyboard = LocalSoftwareKeyboardController.current
    val feed = koinInject<FrameSearchFeed>()
    val tabs = koinInject<FrameTabRequests>()
    val manager = koinInject<SmartLibraryManager>()
    val motion = frameMotion()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val startState = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf<SearchKind?>(null) }

    // A search counts as one the user may want again once it led somewhere.
    val keep = {
      keyboard?.hide()
      feed.remember(query)
    }
    val media = rememberFrameMediaActions(snackbar, onOpened = keep)
    val music = rememberFrameMusicActions(snackbar, onOpened = keep)
    val settings = rememberFrameSettingsController()

    val model by feed.model.collectAsState()
    val online by feed.online.collectAsState()
    val genres by feed.genres.collectAsState()
    val history by feed.history.collectAsState(initial = emptyList())
    val now by koinInject<MusicPlayback>().nowPlaying.collectAsState()

    val searched = model?.query.orEmpty()
    val settingHits =
      remember(searched, resources) {
        if (searched.trim().length < 3) emptyList() else findSettings(searched, resources::getString).filter { it.isNamed(searched) }.map { SearchHit.Setting(it) }
      }
    val groups = remember(model, settingHits) { model?.groups.orEmpty() + listOfNotNull(settingHits.takeIf { it.isNotEmpty() }?.let { SearchGroup(SearchKind.SETTINGS, it) }) }
    val elsewhere =
      remember(online, groups) {
        val people = groups.firstOrNull { it.kind == SearchKind.PEOPLE }?.hits.orEmpty().mapTo(hashSetOf()) { it.key }
        online.titles.filter { it.mediaType != "person" || "person:${it.id}" !in people }
      }
    val kind = chosen?.takeIf { kind -> groups.any { it.kind == kind } }
    val isLink = isStreamLink(query)
    val phase =
      when {
        query.isBlank() -> SearchPhase.START
        model == null -> SearchPhase.WAITING
        isLink -> SearchPhase.RESULTS
        // The first letter was typed and nothing has been looked up yet.
        searched.isBlank() -> SearchPhase.START
        groups.isEmpty() && elsewhere.isEmpty() && online.state != OnlineSearch.State.SEARCHING -> SearchPhase.NOTHING
        else -> SearchPhase.RESULTS
      }

    fun search(text: String) {
      query = text
      feed.search(text)
      scope.launch { listState.scrollToItem(0) }
    }

    fun choose(next: SearchKind?) {
      chosen = next
      scope.launch { listState.scrollToItem(0) }
    }
    LaunchedEffect(Unit) { feed.search(query) }
    ShowSettingsStatus(settings, snackbar)
    LaunchedEffect(listState.isScrollInProgress, startState.isScrollInProgress) {
      if (listState.isScrollInProgress || startState.isScrollInProgress) keyboard?.hide()
    }

    FrameSearchPage(
      query = query,
      onQueryChange = ::search,
      placeholder = "Movies, shows, music, settings",
      onBack = { backStack.popSafely() },
      fieldModifier = Modifier.searchSurfaceTransition(),
      isScrolled = rememberIsScrolled(if (phase == SearchPhase.START) startState else listState),
      onSearch = { feed.remember(query) },
      snackbar = snackbar,
      filters = {
        AnimatedVisibility(phase == SearchPhase.RESULTS && !isLink && groups.size > 1, enter = motion.expand(), exit = motion.collapse()) {
          SearchKinds(groups, kind, ::choose)
        }
      },
    ) { bars ->
      AnimatedContent(phase, transitionSpec = { motion.swap() }, modifier = Modifier.fillMaxSize().imePadding(), label = "search") { shown ->
        when (shown) {
          SearchPhase.WAITING -> Spacer(Modifier.fillMaxSize())
          SearchPhase.START ->
            SearchStart(
              history = history,
              genres = genres,
              state = startState,
              padding = frameListPadding(bars, horizontal = 0.dp),
              onSearch = ::search,
              onForget = feed::forget,
              onForgetAll = feed::forgetAll,
              onGenre = { genre ->
                keyboard?.hide()
                tabs.openLibrary(LIBRARY_MOVIES, LibraryFilters(genres = setOf(genre)))
                backStack.popSafely()
              },
            )
          SearchPhase.NOTHING -> {
            val failed = online.state == OnlineSearch.State.FAILED
            FrameEmptyState(
              title = "Nothing found",
              message =
                when (online.state) {
                  OnlineSearch.State.FAILED -> "Nothing on this device matches “${searched.trim()}”, and TMDB couldn’t be reached."
                  OnlineSearch.State.OFF -> "Nothing on this device matches “${searched.trim()}”."
                  else -> "Nothing on this device or on TMDB matches “${searched.trim()}”."
                },
              primaryActionLabel = if (failed) "Try again" else "Clear search",
              onPrimaryAction = { if (failed) feed.retry() else search("") },
              secondaryActionLabel = if (failed) "Clear search" else null,
              onSecondaryAction = { search("") },
              icon = Icons.RoundedFilled.SearchOff,
              modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bars),
            )
          }
          SearchPhase.RESULTS ->
            LazyColumn(state = listState, contentPadding = frameListPadding(bars, horizontal = 0.dp), modifier = Modifier.fillMaxSize()) {
              if (isLink) {
                item(key = "link") {
                  FrameActionRow(
                    "Play this link",
                    {
                      keyboard?.hide()
                      manager.launchDirectUri(context, query.trim().toUri())
                    },
                    subtitle = query.trim(),
                    icon = Icons.RoundedFilled.PlayCircle,
                  )
                }
                return@LazyColumn
              }
              val found = model ?: return@LazyColumn
              localResults(found, groups, kind, now, media, music, settings, onOpen = keep, onChoose = ::choose) { backStack.navigateTo(it) }
              onlineResults(online.state, elsewhere, kind, onRetry = feed::retry) { screen ->
                keep()
                backStack.navigateTo(screen)
              }
            }
        }
      }
    }
    FrameSettingsDialogs(settings)
  }
}

/** Narrows the results to one kind. */
@Composable
private fun SearchKinds(
  groups: List<SearchGroup>,
  kind: SearchKind?,
  onChoose: (SearchKind?) -> Unit,
) {
  val total = groups.sumOf { it.hits.size }
  LazyRow(
    contentPadding = PaddingValues(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier =
      Modifier.fillMaxWidth().padding(bottom = 4.dp).semantics {
        liveRegion = LiveRegionMode.Polite
        contentDescription = countOf(total, "result")
      },
  ) {
    item(key = "all") { FrameChip("All", kind == null, { onChoose(null) }) }
    items(groups, key = { it.kind }) { group ->
      FrameChip(group.kind.label, kind == group.kind, { onChoose(if (kind == group.kind) null else group.kind) }, count = group.hits.size, modifier = frameItemMotion())
    }
  }
}

private fun LazyListScope.localResults(
  model: SearchModel,
  groups: List<SearchGroup>,
  kind: SearchKind?,
  now: NowPlaying?,
  media: FrameMediaActions,
  music: FrameMusicActions,
  settings: FrameSettingsController,
  onOpen: () -> Unit,
  onChoose: (SearchKind) -> Unit,
  navigate: (Screen) -> Unit,
) {
  val top = model.top.takeIf { kind == null }
  if (top != null) item(key = "top", contentType = "top") { TopResult(top, model, media, music, frameItemMotion()) { onOpen(); navigate(it) } }
  for (group in groups) {
    if (kind != null && kind != group.kind) continue
    // The top result is not listed twice.
    val hits = if (top == null) group.hits else group.hits.filter { it !== top }
    if (hits.isEmpty()) continue
    val limit = if (kind != null) hits.size else if (group.kind == SearchKind.SETTINGS) FIRST_SETTINGS else FIRST_HITS
    if (kind == null) {
      item(key = "title:${group.kind}", contentType = "title") {
        FrameSectionHeader(
          group.kind.label,
          actionLabel = if (hits.size > limit) "All ${group.hits.size}" else null,
          onActionClick = { onChoose(group.kind) },
          horizontalPadding = 16.dp,
          leadsAway = false,
          modifier = frameItemMotion(),
        )
      }
    }
    items(if (hits.size > limit) hits.subList(0, limit) else hits, key = { it.key }, contentType = { group.kind }) { hit ->
      SearchRow(hit, model, now, media, music, settings, onOpen, frameItemMotion()) { onOpen(); navigate(it) }
    }
  }
}

@Composable
private fun SearchRow(
  hit: SearchHit,
  model: SearchModel,
  now: NowPlaying?,
  media: FrameMediaActions,
  music: FrameMusicActions,
  settings: FrameSettingsController,
  onOpen: () -> Unit,
  modifier: Modifier,
  open: (Screen) -> Unit,
) {
  val row = modifier.padding(horizontal = 10.dp)
  val songRow = modifier.padding(horizontal = 8.dp)
  when (hit) {
    is SearchHit.Movie -> MovieRow(hit.media, model.library, media, row, plain = true)
    is SearchHit.Show -> ShowRow(hit.show.key, hit.show.head, hit.show.episodes, model.library, media, row, plain = true)
    is SearchHit.Episode -> EpisodeHitRow(hit.hit, model.library, media, row)
    is SearchHit.Collection -> CollectionHitRow(hit.collection, row) { open(FrameCollectionScreen(hit.collection.id)) }
    is SearchHit.Person -> PersonHitRow(hit.person, row) { open(FramePersonDetailScreen(hit.person.id)) }
    is SearchHit.Setting -> SettingHitRow(hit.setting, settings, row, onOpen)
    is SearchHit.Music -> MusicGroupRow(hit.group, remember { MusicSelection() }, music, songRow)
    is SearchHit.Song -> {
      val song = hit.song
      val isPlaying = now.stateOf(song.path)
      FrameSongRow(
        title = song.title,
        subtitle = song.facts,
        isPlaying = isPlaying,
        onClick = { music.play(model.songs, model.songs.indexOf(song).coerceAtLeast(0)) },
        onLongClick = { music.show(song) },
        trailing = { SongMenuButton(song.title) { music.show(song) } },
        modifier = songRow,
      ) { SongRowCover(song, isPlaying) }
    }
  }
}

@Composable
private fun EpisodeHitRow(
  hit: EpisodeHit,
  library: LibrarySnapshot,
  actions: FrameMediaActions,
  modifier: Modifier,
) {
  val episode = hit.episode
  val progress = library.progressOf(episode)
  val name = episode.nameWithCode()
  FrameMediaRow(
    title = episode.episodeTitle?.ifBlank { null } ?: episode.episodeCode() ?: episode.fileName,
    subtitle = listOfNotNull(hit.show.title, episode.episodeCode()).joinToString(" · "),
    imageUrl = FrameTmdbClient.stillUrl(episode.stillPath),
    localUri = episode.documentUri,
    artwork = RowArtwork.STILL,
    watched = progress?.watched == true,
    progress = progress?.posterProgress(),
    status = progress.timeLeft()?.let { it to FrameTone.ACCENT },
    plain = true,
    onClick = { actions.open(episode) },
    onLongClick = { actions.show(episode) },
    trailing = { FramePlayDot({ actions.play(episode) }, "Play $name") },
    modifier = modifier,
  )
}

private fun com.a67med.frame.data.LibraryMediaEntity.nameWithCode() = listOfNotNull(title, episodeCode()).joinToString(" ")

/** What is left of something that was started. */
private fun WatchProgressEntity?.timeLeft(): String? =
  this?.takeIf { ContinueWatchingEligibility.isUnfinished(it) && it.durationMs > 0 }?.let { formatTimeLeft(it.durationMs - it.positionMs) }

@Composable
private fun CollectionHitRow(
  collection: CinemaCollection,
  modifier: Modifier,
  onOpen: () -> Unit,
) {
  FrameMediaRow(
    title = collection.name,
    subtitle = collectionFacts(collection),
    imageUrl = FrameTmdbClient.posterUrl(collection.coverPath, "w185"),
    placeholder = Icons.RoundedFilled.Collections,
    plain = true,
    onClick = onOpen,
    modifier = modifier,
  )
}

private val CinemaCollection.coverPath: String? get() = posterPath ?: local.firstNotNullOfOrNull { it.media?.posterPath }

@Composable
private fun PersonHitRow(
  person: PersonHit,
  modifier: Modifier,
  onOpen: () -> Unit,
) {
  FrameMediaRow(
    title = person.name,
    subtitle = person.facts,
    imageUrl = FrameTmdbClient.profileUrl(person.profilePath, "w185"),
    artwork = RowArtwork.ROUND,
    placeholder = Icons.RoundedFilled.Person,
    plain = true,
    onClick = onOpen,
    modifier = modifier,
  )
}

/** “In Dune” or “In Dune and 3 more” */
private val PersonHit.facts: String get() = "In ${titles.first()}" + if (titles.size > 1) " and ${titles.size - 1} more" else ""

/** The result that is most likely meant, with what one would do with it. */
@Composable
private fun TopResult(
  hit: SearchHit,
  model: SearchModel,
  media: FrameMediaActions,
  music: FrameMusicActions,
  modifier: Modifier,
  open: (Screen) -> Unit,
) {
  val library = model.library
  when (hit) {
    is SearchHit.Movie -> {
      val movie = hit.media
      val left = library.progressOf(movie).timeLeft()
      val flight = rememberPictureFlight(movie.posterKey)
      TopCard(
        kind = "Movie",
        title = movie.title,
        facts = listOfNotNull(movie.movieFacts(withGenre = true).ifBlank { movie.fileName }, left).joinToString("\n"),
        play = if (left != null) "Resume" else "Play",
        onPlay = { media.play(movie) },
        onOpen = { media.open(movie) },
        onMore = { media.show(movie) },
        modifier = modifier.then(flight.card),
      ) { TopArtwork(FrameTmdbClient.posterUrl(movie.posterPath), movie.documentUri, flight.picture) }
    }
    is SearchHit.Show -> {
      val show = hit.show
      val next = remember(library, show) { media.nextEpisode(library, show.key) }
      val left = next?.let(library::progressOf).timeLeft()
      TopCard(
        kind = "Show",
        title = show.title,
        facts = listOfNotNull(countOf(show.episodes.size, "episode"), show.series?.firstAirDate?.take(4)?.ifBlank { null }, show.series?.voteAverage?.let(::formatRating)?.let { "★ $it" }).joinToString(" · "),
        play = next?.let { listOfNotNull(if (left != null) "Resume" else "Play", it.episodeCode()).joinToString(" ") },
        onPlay = { media.playShow(library, show.key) },
        onOpen = { media.openSeries(show.key, show.head) },
        onMore = { media.showSeries(show.key) },
        modifier = modifier,
      ) { TopArtwork(FrameTmdbClient.posterUrl(show.series?.posterPath ?: show.head.posterPath), show.head.documentUri) }
    }
    is SearchHit.Episode -> {
      val episode = hit.hit.episode
      val left = library.progressOf(episode).timeLeft()
      TopCard(
        kind = "Episode",
        title = episode.episodeTitle?.ifBlank { null } ?: episode.episodeCode().orEmpty(),
        facts = listOfNotNull(listOfNotNull(hit.hit.show.title, episode.episodeCode()).joinToString(" · "), left ?: episode.runtimeMinutes?.takeIf { it > 0 }?.let(::formatRuntime)).joinToString("\n"),
        play = if (left != null) "Resume" else "Play",
        onPlay = { media.play(episode) },
        onOpen = { media.open(episode) },
        onMore = { media.show(episode) },
        modifier = modifier,
      ) { TopArtwork(FrameTmdbClient.posterUrl(hit.hit.show.series?.posterPath ?: episode.posterPath), episode.documentUri) }
    }
    is SearchHit.Collection -> {
      val next = hit.collection.next?.media
      TopCard(
        kind = "Collection",
        title = hit.collection.name,
        facts = collectionFacts(hit.collection),
        play = if (next != null) "Play next" else null,
        onPlay = { next?.let(media::play) },
        onOpen = { open(FrameCollectionScreen(hit.collection.id)) },
        modifier = modifier,
      ) { TopArtwork(FrameTmdbClient.posterUrl(hit.collection.coverPath), null) }
    }
    is SearchHit.Person ->
      TopCard(
        kind = "Person",
        title = hit.person.name,
        facts = hit.person.facts,
        onOpen = { open(FramePersonDetailScreen(hit.person.id)) },
        modifier = modifier,
      ) {
        FrameAsyncImage(
          FrameTmdbClient.profileUrl(hit.person.profilePath, "w185"),
          null,
          Modifier.size(84.dp).clip(CircleShape),
          placeholderColor = FrameTheme.colors.surfaceElevated,
        )
      }
    is SearchHit.Song ->
      TopCard(
        kind = "Song",
        title = hit.song.title,
        facts = hit.song.facts,
        play = "Play",
        onPlay = { music.play(model.songs, model.songs.indexOf(hit.song).coerceAtLeast(0)) },
        onOpen = { music.show(hit.song) },
        onMore = { music.show(hit.song) },
        modifier = modifier,
      ) { MusicCover(hit.song, CoverSize.CARD, Modifier.size(84.dp)) }
    is SearchHit.Music -> {
      val flight = rememberPictureFlight(hit.group.key)
      TopCard(
        kind =
          when (hit.group) {
            is MusicGroup.Album -> "Album"
            is MusicGroup.Artist -> "Artist"
            is MusicGroup.Folder -> "Folder"
            is MusicGroup.Playlist, is MusicGroup.Smart -> "Playlist"
          },
        title = hit.group.title,
        facts = hit.group.facts,
        play = if (hit.group.songs.isNotEmpty()) "Play" else null,
        onPlay = { music.playItems(hit.group.items) },
        onOpen = { music.open(hit.group) },
        onMore = { music.show(hit.group) },
        modifier = modifier.then(flight.card),
      ) { GroupCover(hit.group, CoverSize.CARD, Modifier.size(84.dp).then(flight.picture)) }
    }
    is SearchHit.Setting -> {}
  }
}

@Composable
private fun TopArtwork(
  url: String?,
  localUri: String?,
  modifier: Modifier = Modifier,
) {
  FrameAsyncImage(
    url = url,
    localUri = localUri,
    contentDescription = null,
    maxDimensionPx = 480,
    modifier = Modifier.width(84.dp).aspectRatio(2f / 3f).then(modifier).clip(FrameRadius.PosterShape),
    placeholderColor = FrameTheme.colors.surfaceElevated,
  )
}

@Composable
private fun TopCard(
  kind: String,
  title: String,
  facts: String,
  modifier: Modifier,
  onOpen: () -> Unit,
  play: String? = null,
  onPlay: () -> Unit = {},
  onMore: (() -> Unit)? = null,
  artwork: @Composable () -> Unit,
) {
  val colors = FrameTheme.colors
  val interaction = remember { MutableInteractionSource() }
  Row(
    modifier
      .fillMaxWidth()
      .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 8.dp)
      .appPressFeedback(interaction, pressedScale = 0.985f, reduceMotion = frameMotion().reduced)
      .clip(FrameRadius.CardShape)
      .background(colors.surfacePanel)
      .border(1.dp, colors.borderSubtle, FrameRadius.CardShape)
      .combinedClickable(interaction, indication = null, onClick = onOpen, onLongClick = onMore, onLongClickLabel = if (onMore != null) "Actions" else null)
      .padding(14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    artwork()
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(kind, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
      Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        fontFamily = fontFamilyForText(title),
        fontWeight = FontWeight.SemiBold,
        color = colors.textPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (facts.isNotBlank()) Text(facts, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
      if (play != null) {
        FrameButton(onPlay, Modifier.padding(top = 7.dp), contentPadding = PaddingValues(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)) {
          Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
          Text(play, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }
}

private val TmdbMediaSummary.kind: SearchKind
  get() =
    when (mediaType) {
      "tv" -> SearchKind.SHOWS
      "person" -> SearchKind.PEOPLE
      else -> SearchKind.MOVIES
    }

/** What TMDB knows and this device does not have. */
private fun LazyListScope.onlineResults(
  state: OnlineSearch.State,
  titles: List<TmdbMediaSummary>,
  kind: SearchKind?,
  onRetry: () -> Unit,
  open: (Screen) -> Unit,
) {
  if (state == OnlineSearch.State.OFF) return
  val shown = if (kind == null) titles.take(FIRST_ONLINE) else titles.filter { it.kind == kind }
  if (kind != null && shown.isEmpty()) return
  item(key = "online", contentType = "title") {
    FrameSectionHeader("On TMDB", subtitle = "Not on this device", horizontalPadding = 16.dp, modifier = frameItemMotion().padding(top = 8.dp))
  }
  if (shown.isEmpty()) {
    item(key = "onlineState", contentType = "state") {
      when (state) {
        OnlineSearch.State.SEARCHING -> OnlineNote("Searching…", isBusy = true, modifier = frameItemMotion())
        OnlineSearch.State.FAILED -> OnlineNote("TMDB couldn’t be reached.", modifier = frameItemMotion(), onRetry = onRetry)
        else -> OnlineNote("Nothing else found.", modifier = frameItemMotion())
      }
    }
  }
  items(shown, key = { "tmdb:${it.mediaType}:${it.id}" }, contentType = { "online" }) { title ->
    val isPerson = title.kind == SearchKind.PEOPLE
    FrameMediaRow(
      title = title.displayTitle,
      subtitle =
        when (title.kind) {
          SearchKind.PEOPLE -> title.knownForDepartment ?: "Person"
          SearchKind.SHOWS -> listOfNotNull("Show", title.displayDate?.take(4), formatRating(title.voteAverage)?.let { "★ $it" }).joinToString(" · ")
          else -> listOfNotNull("Movie", title.displayDate?.take(4), formatRating(title.voteAverage)?.let { "★ $it" }).joinToString(" · ")
        },
      imageUrl = if (isPerson) FrameTmdbClient.profileUrl(title.profilePath, "w185") else FrameTmdbClient.posterUrl(title.posterPath, "w185"),
      artwork = if (isPerson) RowArtwork.ROUND else RowArtwork.POSTER,
      placeholder = if (isPerson) Icons.RoundedFilled.Person else null,
      plain = true,
      onClick = {
        open(
          when (title.kind) {
            SearchKind.PEOPLE -> FramePersonDetailScreen(title.id)
            SearchKind.SHOWS -> FrameSeriesDetailScreen(seriesTmdbId = title.id)
            else -> FrameMovieDetailScreen(tmdbId = title.id)
          },
        )
      },
      modifier = frameItemMotion().padding(horizontal = 10.dp),
    )
  }
}

@Composable
private fun OnlineNote(
  text: String,
  modifier: Modifier,
  isBusy: Boolean = false,
  onRetry: (() -> Unit)? = null,
) {
  val colors = FrameTheme.colors
  Row(
    modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), color = colors.accent, trackColor = colors.selectedCapsule, strokeWidth = 2.dp)
    Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, modifier = Modifier.weight(1f))
    if (onRetry != null) {
      FrameSecondaryButton(onRetry, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) { Text("Try again", style = MaterialTheme.typography.labelLarge) }
    }
  }
}

/** Before anything is typed: what was searched before, and the genres of the library. */
@Composable
private fun SearchStart(
  /** Null while searches are not kept. */
  history: List<String>?,
  genres: List<HomeGenre>,
  state: LazyListState,
  padding: PaddingValues,
  onSearch: (String) -> Unit,
  onForget: (String) -> Unit,
  onForgetAll: () -> Unit,
  onGenre: (String) -> Unit,
) {
  val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
  val columns = (width / 180.dp).toInt().coerceIn(2, 5)
  LazyColumn(state = state, contentPadding = padding, modifier = Modifier.fillMaxSize()) {
    if (!history.isNullOrEmpty()) {
      item(key = "recent", contentType = "title") {
        FrameSectionHeader("Recent", actionLabel = "Clear", onActionClick = onForgetAll, horizontalPadding = 16.dp, leadsAway = false)
      }
      items(history, key = { "recent:$it" }, contentType = { "recent" }) { search ->
        RecentSearch(search, onSearch, onForget, frameItemMotion())
      }
    }
    if (genres.isNotEmpty()) {
      item(key = "genres", contentType = "title") { FrameSectionHeader("Genres", horizontalPadding = 16.dp, modifier = frameItemMotion().padding(top = if (history.isNullOrEmpty()) 0.dp else 10.dp)) }
      items(genres.chunked(columns), key = { "genres:${it.first().name}" }, contentType = { "genres" }) { row ->
        Row(frameItemMotion().padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          row.forEach { genre -> GenreTile(genre, Modifier.weight(1f)) { onGenre(genre.name) } }
          repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
      }
    }
    if (history.isNullOrEmpty() && genres.isEmpty()) {
      item(key = "intro") {
        FrameEmptyState(
          title = "Search all of Frame",
          message = "Movies, shows, episodes, people, music and settings, all in one place.",
          icon = Icons.RoundedFilled.Search,
        )
      }
    }
  }
}

@Composable
private fun RecentSearch(
  search: String,
  onSearch: (String) -> Unit,
  onForget: (String) -> Unit,
  modifier: Modifier,
) {
  val colors = FrameTheme.colors
  Row(
    modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Search again") { onSearch(search) }.heightIn(min = 48.dp).padding(start = 16.dp, end = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Icon(Icons.RoundedFilled.History, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(20.dp))
    Text(search, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    Box { FrameIconButton({ onForget(search) }, Icons.RoundedFilled.Close, "Remove “$search”", size = 40.dp, iconSize = 16.dp, containerColor = Color.Transparent, tint = colors.textTertiary) }
  }
}
