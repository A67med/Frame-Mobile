/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.ui.player

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import app.gyrolet.mpvrx.utils.media.isPathBasedDocumentAuthority
import app.gyrolet.mpvrx.utils.storage.StorageVolumeUtils
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File

/** Parents are actual navigable locations. Never construct parent URIs by trimming opaque IDs. */
internal data class SubtitleFolder(
  val uri: Uri,
  val name: String,
  val parent: SubtitleFolder? = null,
) {
  val breadcrumb: String
    get() = generateSequence(this) { it.parent }.map { it.name }.toList().asReversed().joinToString(" / ")
}

internal data class SubtitleEntry(val uri: Uri, val name: String, val directory: Boolean)

internal class SubtitleFileBrowser(
  private val context: Context,
  private val supports: (String) -> Boolean,
) {
  private val resolver = context.contentResolver
  private val volumes =
    StorageVolumeUtils.getAllStorageVolumes(context).mapNotNull { volume ->
      StorageVolumeUtils.getVolumePath(volume)?.let { path ->
        (if (volume.isPrimary) "primary" else volume.uuid ?: File(path).name) to
          SubtitleFolder(Uri.fromFile(File(path)), volume.getDescription(context))
      }
    }.toMap().ifEmpty {
      mapOf("primary" to SubtitleFolder(Uri.fromFile(Environment.getExternalStorageDirectory()), "Internal storage"))
    }

  private val grantedDirectories = mutableMapOf<String, Uri>()

  private fun documentName(uri: Uri): String? =
    runCatching {
      resolver.query(uri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
      }
    }.getOrNull()

  private fun treeRoots(movie: Uri): List<SubtitleFolder> {
    val grants = resolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri }.toMutableList()
    if (DocumentsContract.isTreeUri(movie)) {
      grants += DocumentsContract.buildTreeDocumentUri(requireNotNull(movie.authority), DocumentsContract.getTreeDocumentId(movie))
    }
    return grants.distinct().filter { DocumentsContract.isTreeUri(it) }.mapNotNull { tree ->
      runCatching {
        val id = DocumentsContract.getTreeDocumentId(tree)
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, id)
        val name = documentName(root) ?: return@mapNotNull null
        SubtitleFolder(root, name)
      }.getOrNull()
    }
  }

  private fun filePath(item: PlaybackItem, movie: Uri): File? {
    for (value in listOf(item.originalUri, item.playableUri)) {
      val path = if (value.startsWith('/')) value else Uri.parse(value).resolveLocalPath(context)
      if (path != null && File(path).isAbsolute) return File(path).canonicalFile
    }
    if (isPathBasedDocumentAuthority(movie.authority) && DocumentsContract.isDocumentUri(context, movie)) {
      val id = DocumentsContract.getDocumentId(movie)
      val root = volumes[id.substringBefore(':')]?.uri?.path ?: return null
      return File(root, id.substringAfter(':', "")).canonicalFile
    }
    return null
  }

  /** Prefer the broadest applicable tree so a nested movie grant never hides a readable parent. */
  fun locations(item: PlaybackItem): Pair<List<SubtitleFolder>, SubtitleFolder?> {
    val movie = Uri.parse(item.originalUri)
    val trees = treeRoots(movie)
    // Moving up from a grant and back down must re-enter SAF, even when Android lets
    // File.listFiles() see the directory but filters out its subtitle files.
    for (root in trees) {
      if (root.uri.authority != "com.android.externalstorage.documents") continue
      val id = DocumentsContract.getTreeDocumentId(root.uri)
      val base = volumes[id.substringBefore(':')]?.uri?.path ?: continue
      grantedDirectories[File(base, id.substringAfter(':', "")).path] = root.uri
    }
    val roots = trees + volumes.values.filter {
      val path = requireNotNull(it.uri.path)
      File(path).canRead() && path !in grantedDirectories
    }
    val local = runCatching { filePath(item, movie) }.getOrNull()
    val volume = volumes.entries.firstOrNull { (_, folder) ->
      local != null && local.path.startsWith(folder.uri.path + "/")
    }
    val paths = trees.mapNotNull { root ->
      runCatching {
        val tree = root.uri
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val id =
          when {
            tree.authority == movie.authority && DocumentsContract.isDocumentUri(context, movie) ->
              DocumentsContract.getDocumentId(movie)
            tree.authority == "com.android.externalstorage.documents" && local != null && volume != null ->
              volume.key + ":" + local.path.removePrefix(volume.value.uri.path + "/")
            else -> return@mapNotNull null
          }
        val document = DocumentsContract.buildDocumentUriUsingTree(tree, id)
        val ids = runCatching { DocumentsContract.findDocumentPath(resolver, document)?.path }.getOrNull()
        val parents =
          if (ids != null && ids.firstOrNull() == rootId && ids.lastOrNull() == id) {
            ids.drop(1).dropLast(1)
          } else {
            if (!isPathBasedDocumentAuthority(tree.authority)) return@mapNotNull null
            val prefix = if (rootId.endsWith(':')) rootId else "$rootId/"
            if (!id.startsWith(prefix)) return@mapNotNull null
            val parts = id.removePrefix(prefix).split('/').dropLast(1)
            if (parts.any { it.isBlank() || it == "." || it == ".." }) return@mapNotNull null
            parts.indices.map { prefix + parts.take(it + 1).joinToString("/") }
          }
        parents.fold(root) { parent, child ->
          val uri = DocumentsContract.buildDocumentUriUsingTree(tree, child)
          val name = if (isPathBasedDocumentAuthority(tree.authority)) child.substringAfterLast('/').substringAfter(':')
          else documentName(uri) ?: return@mapNotNull null
          SubtitleFolder(uri, name, parent)
        }
      }.getOrNull()
    }
    val granted = paths.maxByOrNull { folder -> generateSequence(folder) { it.parent }.count() }
    if (local == null || volume == null) return roots to granted
    val base = File(requireNotNull(volume.value.uri.path))
    val directory = local.parentFile ?: return roots to granted
    var localFolder: SubtitleFolder? = if (base.canRead()) volume.value else null
    val ancestors = generateSequence(directory) { it.parentFile }.takeWhile { it != base }.toList()
    for (current in ancestors.asReversed()) {
      if (current.canRead()) localFolder = SubtitleFolder(Uri.fromFile(current), current.name, localFolder)
    }
    // Scoped storage can list a directory while hiding its non-media files. Keep SAF for
    // the granted subtree and continue up through readable storage beyond that grant.
    if (granted != null) {
      val chain = generateSequence(granted) { it.parent }.toList().asReversed()
      val grantPath = grantedDirectories.entries.firstOrNull { it.value == chain.first().uri }?.key
      val outside = generateSequence(localFolder) { it.parent }.firstOrNull { it.uri.path == grantPath }?.parent
      return roots to chain.fold(outside) { parent: SubtitleFolder?, child -> child.copy(parent = parent) }
    }
    return roots to localFolder?.takeIf { it.uri.path == directory.path }
  }

  suspend fun children(folder: SubtitleFolder): List<SubtitleEntry> {
    val entries = mutableListOf<SubtitleEntry>()
    val uri = folder.uri
    val job = currentCoroutineContext()
    if (uri.scheme == "file") {
      val directory = File(requireNotNull(uri.path))
      for (child in checkNotNull(directory.listFiles())) {
        job.ensureActive()
        val isDirectory = child.isDirectory
        if (!isDirectory && !supports(child.name)) continue
        // Do not follow links out of shared storage or expose private app paths.
        if (child.canonicalFile.parentFile != directory) continue
        if (isDirectory || child.isFile) {
          entries += SubtitleEntry(grantedDirectories[child.path] ?: Uri.fromFile(child), child.name, isDirectory)
        }
      }
    } else {
      val query = DocumentsContract.buildChildDocumentsUriUsingTree(uri, DocumentsContract.getDocumentId(uri))
      val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
      checkNotNull(resolver.query(query, columns, null, null, null)).use { cursor ->
        check(!cursor.extras.getBoolean(DocumentsContract.EXTRA_LOADING))
        while (cursor.moveToNext()) {
          job.ensureActive()
          val name = cursor.getString(1) ?: continue
          val isDirectory = cursor.getString(2) == Document.MIME_TYPE_DIR
          if (!isDirectory && !supports(name)) continue
          val child = DocumentsContract.buildDocumentUriUsingTree(uri, cursor.getString(0))
          if (child != uri) entries += SubtitleEntry(child, name, isDirectory)
        }
      }
    }
    return entries.distinctBy { it.uri }.sortedWith(compareBy<SubtitleEntry> { !it.directory }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
  }
}
