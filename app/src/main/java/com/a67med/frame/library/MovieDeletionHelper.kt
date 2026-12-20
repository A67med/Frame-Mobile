/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Frame for Android — Safe single-file movie deletion across SAF, MediaStore, and local files.
 */

package com.a67med.frame.library

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.MediaStore
import androidx.core.net.toUri
import com.a67med.frame.data.LibraryFolderEntity
import com.a67med.frame.data.LibraryMediaEntity
import com.a67med.frame.data.LocalMediaKind
import java.io.File
import java.io.FileNotFoundException

sealed interface DeleteMovieResult {
  data object Deleted : DeleteMovieResult

  /** Additional user authorization is needed before the file can be removed. */
  data class NeedsAuthorization(
    val mediaId: Long,
    val title: String,
    val mediaStoreIntentSender: IntentSender? = null,
    val folderTreeUri: Uri? = null,
    val folderDisplayName: String? = null,
  ) : DeleteMovieResult

  data class Failed(val message: String) : DeleteMovieResult
}

internal enum class DeletionTargetSafety {
  ALLOWED_MOVIE_FILE,
  REJECTED_NOT_MOVIE,
  REJECTED_DIRECTORY,
  REJECTED_UNSUPPORTED_SCHEME,
}

internal object MovieDeletionPolicy {
  fun validateTarget(
    mediaKind: String,
    uriScheme: String?,
    mimeType: String?,
    isDirectory: Boolean,
  ): DeletionTargetSafety {
    if (mediaKind == LocalMediaKind.EPISODE.name) return DeletionTargetSafety.REJECTED_NOT_MOVIE
    if (isDirectory || mimeType == Document.MIME_TYPE_DIR) return DeletionTargetSafety.REJECTED_DIRECTORY
    if (uriScheme !in setOf("content", "file")) return DeletionTargetSafety.REJECTED_UNSUPPORTED_SCHEME
    return DeletionTargetSafety.ALLOWED_MOVIE_FILE
  }

  /**
   * Parses an ExternalStorage SAF document ID (e.g. `primary:Movies/SciFi/Dune.mkv`) into
   * MediaStore's `RELATIVE_PATH` (`Movies/SciFi/`) and `DISPLAY_NAME` (`Dune.mkv`).
   * Returns null for non-primary volumes or malformed IDs so unrelated files are never matched.
   */
  fun parsePrimaryExternalStorageDocId(documentId: String): Pair<String, String>? {
    if (!documentId.startsWith("primary:")) return null
    val path = documentId.removePrefix("primary:").trimStart('/')
    if (path.isBlank() || path.endsWith('/')) return null
    val slash = path.lastIndexOf('/')
    return if (slash < 0) {
      "" to path
    } else {
      val dir = path.substring(0, slash + 1)
      val name = path.substring(slash + 1)
      if (name.isBlank()) null else dir to name
    }
  }
}

internal class MovieDeletionExecutor(
  private val context: Context,
) {
  private val resolver get() = context.contentResolver

  fun deleteSingleMovie(
    media: LibraryMediaEntity,
    folder: LibraryFolderEntity?,
  ): DeleteMovieResult {
    val uri = media.documentUri.toUri()
    val schemeSafety = MovieDeletionPolicy.validateTarget(media.mediaKind, uri.scheme, null, false)
    if (schemeSafety != DeletionTargetSafety.ALLOWED_MOVIE_FILE) {
      return DeleteMovieResult.Failed("Only local movie files can be deleted from device")
    }

    return when (uri.scheme) {
      "file" -> deleteLocalFile(media, uri)
      "content" -> deleteContentUri(media, uri, folder)
      else -> DeleteMovieResult.Failed("Unsupported file location")
    }
  }

  /** Verifies that the target file no longer exists on storage (e.g. after MediaStore delete dialog). */
  fun isFileGone(documentUri: String): Boolean {
    val uri = documentUri.toUri()
    return when (uri.scheme) {
      "file" -> uri.path?.let { !File(it).exists() } ?: false
      "content" -> {
        val openable =
          runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
          }.getOrDefault(false)
        if (openable) return false
        val listed =
          runCatching {
            resolver.query(uri, arrayOf(Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { it.moveToFirst() }
              ?: false
          }.getOrDefault(false)
        !listed
      }
      else -> false
    }
  }

  private fun deleteLocalFile(
    media: LibraryMediaEntity,
    uri: Uri,
  ): DeleteMovieResult {
    val path = uri.path ?: return DeleteMovieResult.Failed("Invalid file path")
    val file = File(path)
    if (!file.exists()) {
      return DeleteMovieResult.Failed("Movie file was not found on storage")
    }
    if (MovieDeletionPolicy.validateTarget(media.mediaKind, uri.scheme, null, file.isDirectory) !=
      DeletionTargetSafety.ALLOWED_MOVIE_FILE
    ) {
      return DeleteMovieResult.Failed("Refused to delete a folder")
    }
    val deleted = runCatching { file.delete() }.getOrDefault(false) && !file.exists()
    return if (deleted) {
      DeleteMovieResult.Deleted
    } else {
      DeleteMovieResult.Failed("Storage denied deleting \"${media.title}\"")
    }
  }

  private fun deleteContentUri(
    media: LibraryMediaEntity,
    uri: Uri,
    folder: LibraryFolderEntity?,
  ): DeleteMovieResult {
    if (uri.authority == MediaStore.AUTHORITY) {
      return deleteMediaStoreUri(media, uri)
    }

    if (DocumentsContract.isDocumentUri(context, uri)) {
      return deleteSafDocument(media, uri, folder)
    }

    return DeleteMovieResult.Failed("This storage provider does not support deleting files")
  }

  private fun deleteSafDocument(
    media: LibraryMediaEntity,
    uri: Uri,
    folder: LibraryFolderEntity?,
  ): DeleteMovieResult {
    var mimeType: String? = null
    var flags = 0
    val exists =
      try {
        resolver.query(
          uri,
          arrayOf(Document.COLUMN_MIME_TYPE, Document.COLUMN_FLAGS),
          null,
          null,
          null,
        )?.use { cursor ->
          if (!cursor.moveToFirst()) return@use false
          mimeType = cursor.getString(0)
          flags = cursor.getInt(1)
          true
        } ?: false
      } catch (_: FileNotFoundException) {
        false
      } catch (_: SecurityException) {
        return requestSafOrMediaStoreAuth(media, uri, folder)
      } catch (_: Exception) {
        false
      }

    if (!exists) {
      return DeleteMovieResult.Failed("Movie file is no longer accessible on storage")
    }

    if (MovieDeletionPolicy.validateTarget(media.mediaKind, uri.scheme, mimeType, false) !=
      DeletionTargetSafety.ALLOWED_MOVIE_FILE
    ) {
      return DeleteMovieResult.Failed("Refused to delete a directory")
    }

    val folderTreeUri = folder?.treeUri?.toUri()
    val persistedWrites = resolver.persistedUriPermissions.filter { it.isWritePermission }.map { it.uri }
    val hasExactWriteGrant = folderTreeUri != null && folderTreeUri in persistedWrites
    val docKey = DocumentKey.from(uri)
    val ancestorWriteTree =
      if (!hasExactWriteGrant && docKey != null) {
        persistedWrites.firstOrNull { grantUri ->
          val grantKey = DocumentKey.from(grantUri) ?: return@firstOrNull false
          docKey == grantKey || docKey.isIn(grantKey)
        }
      } else {
        null
      }
    val hasWriteGrant = hasExactWriteGrant || ancestorWriteTree != null
    val deleteUri =
      if (!hasExactWriteGrant && ancestorWriteTree != null && docKey != null) {
        DocumentsContract.buildDocumentUriUsingTree(ancestorWriteTree, docKey.id)
      } else {
        uri
      }
    val supportsDelete = (flags and Document.FLAG_SUPPORTS_DELETE) != 0

    if (hasWriteGrant && supportsDelete) {
      return try {
        val deleted = DocumentsContract.deleteDocument(resolver, deleteUri)
        if (deleted && isFileGone(media.documentUri)) {
          DeleteMovieResult.Deleted
        } else {
          DeleteMovieResult.Failed("Couldn't delete \"${media.title}\" from device")
        }
      } catch (_: SecurityException) {
        requestSafOrMediaStoreAuth(media, uri, folder)
      } catch (_: Exception) {
        DeleteMovieResult.Failed("Couldn't delete \"${media.title}\" from device")
      }
    }

    // Legacy read-only folder permission or provider requiring explicit user deletion consent.
    return requestSafOrMediaStoreAuth(media, uri, folder)
  }

  private fun requestSafOrMediaStoreAuth(
    media: LibraryMediaEntity,
    safUri: Uri,
    folder: LibraryFolderEntity?,
  ): DeleteMovieResult {
    // On Android 11+, prefer a single-file MediaStore delete confirmation when the exact video
    // file can be unambiguously resolved, avoiding an extra folder picker round-trip.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val mediaStoreUri = resolveExactMediaStoreVideoUri(safUri, media)
      if (mediaStoreUri != null) {
        val sender =
          runCatching {
            MediaStore.createDeleteRequest(resolver, listOf(mediaStoreUri)).intentSender
          }.getOrNull()
        if (sender != null) {
          return DeleteMovieResult.NeedsAuthorization(
            mediaId = media.id,
            title = media.title,
            mediaStoreIntentSender = sender,
          )
        }
      }
    }

    val treeUri = folder?.treeUri?.toUri()
    return if (treeUri != null) {
      DeleteMovieResult.NeedsAuthorization(
        mediaId = media.id,
        title = media.title,
        folderTreeUri = treeUri,
        folderDisplayName = folder.displayName,
      )
    } else {
      DeleteMovieResult.Failed("Write permission is required to delete \"${media.title}\"")
    }
  }

  private fun deleteMediaStoreUri(
    media: LibraryMediaEntity,
    uri: Uri,
  ): DeleteMovieResult {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val sender =
        runCatching {
          MediaStore.createDeleteRequest(resolver, listOf(uri)).intentSender
        }.getOrNull()
      return if (sender != null) {
        DeleteMovieResult.NeedsAuthorization(
          mediaId = media.id,
          title = media.title,
          mediaStoreIntentSender = sender,
        )
      } else {
        DeleteMovieResult.Failed("Couldn't request deletion for \"${media.title}\"")
      }
    }

    return try {
      val deleted = resolver.delete(uri, null, null) > 0
      if (deleted && isFileGone(media.documentUri)) {
        DeleteMovieResult.Deleted
      } else {
        DeleteMovieResult.Failed("Couldn't delete \"${media.title}\" from device")
      }
    } catch (security: SecurityException) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && security is RecoverableSecurityException) {
        DeleteMovieResult.NeedsAuthorization(
          mediaId = media.id,
          title = media.title,
          mediaStoreIntentSender = security.userAction.actionIntent.intentSender,
        )
      } else {
        DeleteMovieResult.Failed("Storage permission denied deleting \"${media.title}\"")
      }
    } catch (_: Exception) {
      DeleteMovieResult.Failed("Couldn't delete \"${media.title}\" from device")
    }
  }

  private fun resolveExactMediaStoreVideoUri(
    safUri: Uri,
    media: LibraryMediaEntity,
  ): Uri? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    val key = DocumentKey.from(safUri) ?: return null
    if (key.authority != "com.android.externalstorage.documents") return null
    val (relativePath, displayName) = MovieDeletionPolicy.parsePrimaryExternalStorageDocId(key.id) ?: return null

    val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val projection =
      arrayOf(
        MediaStore.Video.Media._ID,
        MediaStore.Video.Media.SIZE,
      )
    val selection = "${MediaStore.Video.Media.RELATIVE_PATH} = ? AND ${MediaStore.Video.Media.DISPLAY_NAME} = ?"
    val args = arrayOf(relativePath, displayName)

    return runCatching {
      resolver.query(collection, projection, selection, args, null)?.use { cursor ->
        val matches = mutableListOf<Pair<Long, Long>>()
        while (cursor.moveToNext()) {
          matches += cursor.getLong(0) to cursor.getLong(1)
        }
        // Only match when unambiguous; if multiple rows match, require exact fileSize match.
        val targetId =
          when {
            matches.size == 1 -> {
              val (id, size) = matches.single()
              if (media.fileSize <= 0L || size <= 0L || size == media.fileSize) id else null
            }
            matches.size > 1 && media.fileSize > 0L -> {
              matches.filter { it.second == media.fileSize }.singleOrNull()?.first
            }
            else -> null
          }
        targetId?.let { ContentUris.withAppendedId(collection, it) }
      }
    }.getOrNull()
  }
}
