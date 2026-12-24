/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.music

import androidx.compose.runtime.Immutable
import java.text.Normalizer
import java.util.Locale

const val VARIOUS_ARTISTS = "Various artists"

/**
 * One music file. What the file does not say stays blank or 0, so that no screen has to guess
 * whether “Unknown artist” is a name.
 */
@Immutable
data class MusicSong(
  val id: Long,
  val title: String,
  /** The address of the file, which playlists and favorites use to find the song again. */
  val path: String,
  val artist: String = "",
  val album: String = "",
  val albumArtist: String = "",
  val genre: String = "",
  val track: Int = 0,
  val disc: Int = 0,
  val year: Int = 0,
  val isCompilation: Boolean = false,
  val durationMs: Long = 0L,
  val size: Long = 0L,
  val addedAt: Long = 0L,
  val modifiedAt: Long = 0L,
  val mimeType: String = "",
  val fileName: String = "",
  val folderName: String = "",
  val folderPath: String = "",
  val sourceTreeUri: String = "",
  /** Whether the file has a picture inside. */
  val hasPicture: Boolean = false,
  /** Artwork for a file without a picture: an image beside it, or one found online. */
  val artworkUri: String? = null,
) {
  val artistLabel: String get() = artist.ifBlank { "Unknown artist" }

  /** The artist whose page this song is on: guests are left out. */
  val mainArtist: String get() = mainArtistOf(artist)

  /** “MP3”, “FLAC”, … as the file name gives it. */
  val format: String get() = fileName.substringAfterLast('.', "").uppercase(Locale.ROOT)
}

@Immutable
data class MusicAlbum(
  val id: String,
  val title: String,
  val artist: String,
  /** In playing order: by disc, then by track. */
  val songs: List<MusicSong>,
) {
  val year: Int = songs.maxOf { it.year }
  val durationMs: Long = songs.sumOf { it.durationMs }
  val isCompilation: Boolean get() = artist == VARIOUS_ARTISTS
  val discCount: Int = songs.mapTo(hashSetOf()) { discOf(it) }.size
}

@Immutable
data class MusicArtist(
  val id: String,
  val name: String,
  val songs: List<MusicSong>,
  val albums: List<MusicAlbum>,
  /** Albums of others with a song of theirs, such as compilations. */
  val appearsOn: List<MusicAlbum>,
)

@Immutable
data class MusicFolder(
  val id: String,
  val name: String,
  val path: String,
  val sourceTreeUri: String,
  val songs: List<MusicSong>,
) {
  val durationMs: Long = songs.sumOf { it.durationMs }
}

/** Files that hold the same song. */
@Immutable
data class SongCopies(
  val key: String,
  val songs: List<MusicSong>,
  /** The same file twice. Otherwise the same recording in different files, which may both be wanted. */
  val isSameFile: Boolean,
) {
  /** What removing all but the largest file would free. */
  val spareBytes: Long get() = songs.sumOf { it.size } - songs.maxOf { it.size }
}

/** Everything the music screens and Search show, prepared once for each change of the files. */
@Immutable
class MusicLibrary private constructor(
  /** Every file, with those that are the same as another one. */
  val files: List<MusicSong>,
  /** Every song once, by title. */
  val songs: List<MusicSong>,
  val albums: List<MusicAlbum>,
  val artists: List<MusicArtist>,
  val folders: List<MusicFolder>,
  val copies: List<SongCopies>,
) {
  private val byPath = files.associateBy { it.path }
  private val byId = files.associateBy { it.id }
  private val albumsById = albums.associateBy { it.id }
  private val artistsById = artists.associateBy { it.id }
  private val foldersById = folders.associateBy { it.id }
  private val albumOfSong: Map<Long, MusicAlbum> = buildMap { albums.forEach { album -> album.songs.forEach { put(it.id, album) } } }

  /** Genres by how many songs have them. */
  val genres: List<Pair<String, Int>> =
    songs
      .asSequence()
      .filter { it.genre.isNotBlank() }
      .groupBy { musicKey(it.genre) }
      .values
      .map { same -> commonest(same.map { it.genre }) to same.size }
      .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first.lowercase(Locale.ROOT) })

  val isEmpty: Boolean get() = songs.isEmpty()

  fun song(id: Long): MusicSong? = byId[id]

  fun songAt(path: String): MusicSong? = byPath[path]

  fun album(id: String): MusicAlbum? = albumsById[id]

  fun artist(id: String): MusicArtist? = artistsById[id]

  fun folder(id: String): MusicFolder? = foldersById[id]

  fun albumOf(song: MusicSong): MusicAlbum? = albumOfSong[song.id]

  fun artistOf(song: MusicSong): MusicArtist? = artistsById[musicKey(song.mainArtist)]

  companion object {
    val Empty = MusicLibrary(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())

    /** [minimumSeconds] hides short sounds. A file whose length is unknown is always kept. */
    fun of(
      files: List<MusicSong>,
      minimumSeconds: Int = 0,
    ): MusicLibrary {
      val minimumMs = minimumSeconds.coerceAtLeast(0) * 1000L
      val wanted = files.filter { it.durationMs <= 0L || it.durationMs >= minimumMs }
      if (wanted.isEmpty()) return Empty
      val sorted = wanted.sortedWith(compareBy({ it.title.lowercase(Locale.ROOT) }, { it.path }))
      val sameFiles = sorted.groupBy(::fileKey).values
      val songs = sameFiles.map { it.first() }.sortedBy { it.title.lowercase(Locale.ROOT) }
      val albums = albumsOf(songs)
      return MusicLibrary(
        files = sorted,
        songs = songs,
        albums = albums,
        artists = artistsOf(songs, albums),
        folders = foldersOf(songs),
        copies = copiesOf(sameFiles, songs),
      )
    }
  }
}

/** Two spellings of a name that mean the same: letter case, accents and spacing do not count. */
internal fun musicKey(text: String): String {
  val trimmed = text.trim()
  val plain =
    if (trimmed.all { it.code < 128 }) {
      trimmed
    } else {
      Normalizer.normalize(trimmed, Normalizer.Form.NFD).replace(COMBINING_MARKS, "")
    }
  return plain.lowercase(Locale.ROOT).replace(SPACES, " ")
}

private val COMBINING_MARKS = Regex("\\p{Mn}+")
private val SPACES = Regex("\\s+")
private val GUESTS = Regex("""\s*[(\[]?\s*\b(?:feat|ft|featuring)\b\.?\s.*$""", RegexOption.IGNORE_CASE)
private val DISC_IN_TITLE = Regex("""\s*[-–:,]?\s*[(\[]?\s*\b(?:cd|disc|disk)\s*#?0*(\d{1,2})\b[^)\]]*[)\]]?\s*$""", RegexOption.IGNORE_CASE)
internal val DISC_FOLDER = Regex("""^(?:cd|disc|disk)\s*[-_#]?\s*0*(\d{1,2})\b.*$""", RegexOption.IGNORE_CASE)
private val VARIOUS_KEYS = setOf("various artists", "various", "va", "v.a.", "v/a", "multiple artists", "diverse")

internal fun mainArtistOf(artist: String): String = artist.substringBefore(';').replace(GUESTS, "").trim().ifEmpty { artist.trim() }

/** A disc number from the tags, the album title or the folder, so that parts of a set stay in order. */
internal fun discOf(song: MusicSong): Int =
  song.disc.takeIf { it > 0 }
    ?: DISC_IN_TITLE.find(song.album)?.takeIf { it.range.first > 0 }?.groupValues?.get(1)?.toIntOrNull()
    ?: DISC_FOLDER.find(song.folderName.trim())?.groupValues?.get(1)?.toIntOrNull()
    ?: 1

/** “Mellon Collie (Disc 2)” and “Mellon Collie” are one album. */
internal fun albumTitleOf(song: MusicSong): String = song.album.replace(DISC_IN_TITLE, "").trim().ifEmpty { song.album.trim() }

internal val albumOrder: Comparator<MusicSong> =
  compareBy<MusicSong> { discOf(it) }
    .thenBy { if (it.track > 0) it.track else Int.MAX_VALUE }
    .thenBy { it.title.lowercase(Locale.ROOT) }
    .thenBy { it.id }

private fun commonest(names: List<String>): String = names.groupingBy { it }.eachCount().maxBy { it.value }.key

private fun albumsOf(songs: List<MusicSong>): List<MusicAlbum> {
  val owners = HashMap<Long, String>()
  val unowned = ArrayList<MusicSong>()
  for (song in songs) {
    if (song.album.isBlank()) continue
    when {
      musicKey(song.albumArtist) in VARIOUS_KEYS -> owners[song.id] = VARIOUS_ARTISTS
      song.albumArtist.isNotBlank() -> owners[song.id] = mainArtistOf(song.albumArtist)
      song.isCompilation -> owners[song.id] = VARIOUS_ARTISTS
      else -> unowned += song
    }
  }
  // Without an album artist, the artists of the songs next to each other tell whose album it is.
  unowned.groupBy { listOf(musicKey(albumTitleOf(it)), it.sourceTreeUri, albumFolder(it)) }.values.forEach { together ->
    val owner = ownerOf(together)
    together.forEach { owners[it.id] = owner ?: it.mainArtist }
  }
  return songs
    .filter { it.id in owners }
    .groupBy { "${musicKey(albumTitleOf(it))}|${musicKey(owners.getValue(it.id))}" }
    .map { (id, tracks) ->
      MusicAlbum(
        id = id,
        title = commonest(tracks.map(::albumTitleOf)),
        artist = commonest(tracks.map { owners.getValue(it.id) }).ifBlank { "Unknown artist" },
        songs = tracks.sortedWith(albumOrder),
      )
    }.sortedBy { it.title.lowercase(Locale.ROOT) }
}

/** Discs of one set lie in folders beside each other. */
private fun albumFolder(song: MusicSong): String =
  if (DISC_FOLDER.matches(song.folderName.trim())) song.folderPath.substringBeforeLast('/', "") else song.folderPath

/** Who an album without an album artist belongs to. Null when these are different albums with the same title. */
private fun ownerOf(songs: List<MusicSong>): String? {
  val byArtist = songs.groupBy { musicKey(it.mainArtist) }
  if (byArtist.size == 1) return songs.first().mainArtist
  // “Santana”, “Santana & Rob Thomas”: the one that all others name is the owner.
  val shortest = byArtist.keys.filter { it.isNotEmpty() }.minByOrNull { it.length }
  if (shortest != null && byArtist.keys.all { it.isEmpty() || Regex("\\b${Regex.escape(shortest)}\\b").containsMatchIn(it) }) {
    return byArtist.getValue(shortest).first().mainArtist
  }
  // Two “Greatest Hits” in one folder both have a first track; a compilation has only one.
  val numbered = songs.filter { it.track > 0 }
  val sharesNumbers =
    numbered.groupBy { discOf(it) to it.track }.values.any { same -> same.mapTo(hashSetOf()) { musicKey(it.mainArtist) }.size > 1 }
  val looksLikeSeveral = sharesNumbers || (numbered.isEmpty() && byArtist.values.all { it.size > 2 })
  return if (looksLikeSeveral) null else VARIOUS_ARTISTS
}

private fun artistsOf(
  songs: List<MusicSong>,
  albums: List<MusicAlbum>,
): List<MusicArtist> {
  val own = albums.filterNot { it.isCompilation }.groupBy { musicKey(it.artist) }
  val albumsOfSong = buildMap { albums.forEach { album -> album.songs.forEach { put(it.id, album) } } }
  return songs
    .groupBy { musicKey(it.mainArtist) }
    .map { (id, theirs) ->
      val ownAlbums = own[id].orEmpty().sortedWith(compareByDescending<MusicAlbum> { it.year }.thenBy { it.title.lowercase(Locale.ROOT) })
      val ownIds = ownAlbums.mapTo(hashSetOf()) { it.id }
      MusicArtist(
        id = id,
        name = commonest(theirs.map { it.mainArtist }).ifBlank { "Unknown artist" },
        songs = theirs,
        albums = ownAlbums,
        appearsOn = theirs.mapNotNull { albumsOfSong[it.id] }.distinctBy { it.id }.filterNot { it.id in ownIds },
      )
    }.sortedWith(compareBy({ it.id.isEmpty() }, { it.name.lowercase(Locale.ROOT) }))
}

private fun foldersOf(songs: List<MusicSong>): List<MusicFolder> =
  songs
    .groupBy { "${it.sourceTreeUri}::${it.folderPath}" }
    .map { (id, inside) ->
      val first = inside.first()
      MusicFolder(
        id = id,
        name = first.folderName.ifBlank { first.folderPath.substringAfterLast('/').ifBlank { "Music" } },
        path = first.folderPath,
        sourceTreeUri = first.sourceTreeUri,
        songs = inside.sortedWith(compareBy({ it.fileName.lowercase(Locale.ROOT) }, { it.path })),
      )
    }.sortedWith(compareBy({ it.name.lowercase(Locale.ROOT) }, { it.path.lowercase(Locale.ROOT) }))

private fun fileKey(song: MusicSong): String =
  if (song.size > 0L && song.fileName.isNotBlank()) {
    "${song.fileName.lowercase(Locale.ROOT)}|${song.size}|${song.durationMs / 1000L}"
  } else {
    song.path
  }

private fun copiesOf(
  sameFiles: Collection<List<MusicSong>>,
  songs: List<MusicSong>,
): List<SongCopies> {
  val exact =
    sameFiles.filter { it.size > 1 }.map { files -> SongCopies("file:${files.first().id}", files.sortedBy { it.path }, isSameFile = true) }
  val recordings =
    songs
      .filter { it.artist.isNotBlank() && it.durationMs > 0L }
      .groupBy { "${musicKey(it.title)}|${musicKey(it.mainArtist)}" }
      .values
      .flatMap { sameName ->
        // A live or extended version has another length.
        val runs = ArrayList<MutableList<MusicSong>>()
        for (song in sameName.sortedBy { it.durationMs }) {
          val run = runs.lastOrNull()
          if (run != null && song.durationMs - run.last().durationMs <= SAME_RECORDING_MS) run += song else runs += mutableListOf(song)
        }
        runs.filter { it.size > 1 }
      }.map { files -> SongCopies("song:${files.first().id}", files.sortedByDescending { it.size }, isSameFile = false) }
  return exact + recordings
}

private const val SAME_RECORDING_MS = 2_000L

/** Whether a song answers a search: every word has to be in its title, artist or album. */
fun MusicSong.matches(words: List<String>): Boolean {
  if (words.isEmpty()) return true
  val text = musicKey("$title $artist $album $albumArtist")
  return words.all { it in text }
}

fun MusicAlbum.matches(words: List<String>): Boolean = musicKey("$title $artist").let { text -> words.all { it in text } }

fun MusicArtist.matches(words: List<String>): Boolean = musicKey(name).let { text -> words.all { it in text } }

fun MusicFolder.matches(words: List<String>): Boolean = musicKey("$name $path").let { text -> words.all { it in text } }

/** The words of a search as the functions above compare them. */
fun musicSearchWords(query: String): List<String> = musicKey(query).split(' ').filter { it.isNotEmpty() }

/** Deterministic, so that a song keeps its identity from one start of the app to the next. */
internal fun stableMusicId(input: String): Long {
  var hash = -3750763034362895579L
  for (char in input) {
    hash = hash xor char.code.toLong()
    hash *= 1099511628211L
  }
  return (hash and 0x3FFFFFFFFFFFFFFFL) or 0x4000000000000000L
}
