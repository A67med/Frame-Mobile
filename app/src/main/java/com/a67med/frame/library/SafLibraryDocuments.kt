/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Modified derivative work based on mpvRx (AGPL-3.0).
 */

package com.a67med.frame.library

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class DocumentKey(
  val authority: String,
  val id: String,
) {
  fun isIn(folder: DocumentKey): Boolean {
    if (authority != folder.authority) return false
    if (id == folder.id) return true
    return authority == "com.android.externalstorage.documents" &&
      id.startsWith(if (folder.id.endsWith(':')) folder.id else folder.id.trimEnd('/') + "/")
  }

  companion object {
    fun from(uri: Uri): DocumentKey? =
      runCatching {
        val id = if (uri.pathSegments.size >= 4 || uri.pathSegments.firstOrNull() == "document") {
          DocumentsContract.getDocumentId(uri)
        } else {
          DocumentsContract.getTreeDocumentId(uri)
        }
        DocumentKey(requireNotNull(uri.authority), id.trimEnd('/'))
      }.getOrNull()
  }
}

internal data class LocalDocument(
  val uri: String,
  val name: String,
  val relativePath: String,
  val size: Long,
  val modified: Long,
  val mimeType: String = "",
)

private val readGrant = Intent.FLAG_GRANT_READ_URI_PERMISSION
private val readWriteGrant = readGrant or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

/** Keeps access to a folder after a restart, with the right to delete files in it where the system gives that. */
internal fun ContentResolver.keepFolderAccess(tree: Uri) {
  val keptBoth = runCatching { takePersistableUriPermission(tree, readWriteGrant) }.isSuccess
  if (!keptBoth) takePersistableUriPermission(tree, readGrant)
}

internal fun ContentResolver.dropFolderAccess(tree: Uri) {
  runCatching { releasePersistableUriPermission(tree, readWriteGrant) }
  runCatching { releasePersistableUriPermission(tree, readGrant) }
}

/** The folders the user has given access to that is still valid. */
internal fun ContentResolver.readableFolders(): Set<Uri> =
  persistedUriPermissions.filter { it.isReadPermission }.mapTo(hashSetOf()) { it.uri }

internal suspend fun ContentResolver.readVideos(
  tree: Uri,
  exclusions: Set<String>,
): Map<DocumentKey, LocalDocument> = readDocuments(tree, exclusions) { name, _ -> MediaFilenameParser.isSupportedVideoFile(name) }

/** Every wanted file below a folder. Fails rather than returning a part, so nothing is taken for deleted. */
internal suspend fun ContentResolver.readDocuments(
  tree: Uri,
  exclusions: Set<String>,
  isWanted: (name: String, mimeType: String) -> Boolean,
): Map<DocumentKey, LocalDocument> {
  val context = currentCoroutineContext()
  val rootKey = requireNotNull(DocumentKey.from(tree))
  val root = DocumentsContract.buildDocumentUriUsingTree(tree, rootKey.id)
  val excluded = exclusions.mapNotNull { value ->
    val uri = Uri.parse(value)
    DocumentKey.from(uri)?.let { key -> key to uri }
  }
  val exclusionKeys = excluded.map { it.first }
  val projection = arrayOf(
    Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
    Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED,
  )
  fun requireRoot() {
    query(root, arrayOf(Document.COLUMN_MIME_TYPE), null, null, null)?.use { cursor ->
      check(cursor.moveToFirst() && cursor.getString(0) == Document.MIME_TYPE_DIR) {
        "Folder is inaccessible"
      }
    } ?: error("Folder is inaccessible")
  }

  requireRoot()
  if (excluded.any { (key, uri) ->
      rootKey.isIn(key) || (Build.VERSION.SDK_INT >= 29 && rootKey.authority == key.authority &&
        runCatching {
          DocumentsContract.isChildDocument(this, DocumentsContract.buildDocumentUriUsingTree(uri, key.id), root)
        }.getOrDefault(false))
    }) return emptyMap()

  val pending = ArrayDeque<Pair<String, String>>()
  val visited = mutableSetOf<String>()
  val found = mutableMapOf<DocumentKey, LocalDocument>()
  pending.add(rootKey.id to "")
  while (pending.isNotEmpty()) {
    context.ensureActive()
    val (directory, path) = pending.removeLast()
    if (!visited.add(directory)) continue
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, directory)
    query(children, projection, null, null, null)?.use { cursor ->
      check(cursor.extras?.getBoolean(DocumentsContract.EXTRA_LOADING) != true &&
        cursor.extras?.getString(DocumentsContract.EXTRA_ERROR).isNullOrEmpty()) { "Folder listing is incomplete" }
      val idIdx = cursor.getColumnIndex(Document.COLUMN_DOCUMENT_ID)
      val nameIdx = cursor.getColumnIndex(Document.COLUMN_DISPLAY_NAME)
      val mimeIdx = cursor.getColumnIndex(Document.COLUMN_MIME_TYPE)
      val sizeIdx = cursor.getColumnIndex(Document.COLUMN_SIZE)
      val modifiedIdx = cursor.getColumnIndex(Document.COLUMN_LAST_MODIFIED)
      if (idIdx < 0 || nameIdx < 0 || mimeIdx < 0) continue
      while (cursor.moveToNext()) {
        context.ensureActive()
        val id = cursor.getString(idIdx)?.takeIf { it.isNotBlank() } ?: continue
        val name = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: continue
        val key = DocumentKey(rootKey.authority, id)
        if (name.startsWith(".") || exclusionKeys.any(key::isIn)) continue
        val mimeType = cursor.getString(mimeIdx).orEmpty()
        if (mimeType == Document.MIME_TYPE_DIR) {
          pending.add(id to if (path.isEmpty()) name else "$path/$name")
        } else if (isWanted(name, mimeType)) {
          val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
          val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
          val modified = if (modifiedIdx >= 0 && !cursor.isNull(modifiedIdx)) cursor.getLong(modifiedIdx) else 0L
          found[key] = LocalDocument(uri.toString(), name, path, size, modified, mimeType)
        }
      }
    } ?: error("Folder listing is inaccessible")
  }
  requireRoot()
  return found
}
