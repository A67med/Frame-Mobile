/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Hardened JNI wrapper around HDiffPatch (MIT) single-compressed stream patching.
 * Uses Android's system libz (-lz) with strictly bounded memory and pre-patch header validation.
 */

#define _FILE_OFFSET_BITS 64
#define _CompressPlugin_zlib 1
#define _IS_USED_MULTITHREAD 0

#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

#include "hdiffpatch/libHDiffPatch/HPatch/patch.h"
#include "hdiffpatch/decompress_plugin_demo.h"

enum {
  FRAME_PATCH_OK = 0,
  FRAME_PATCH_ERR_ARGS = -1,
  FRAME_PATCH_ERR_OPEN_OLD = -2,
  FRAME_PATCH_ERR_OPEN_DIFF = -3,
  FRAME_PATCH_ERR_OPEN_OUT = -4,
  FRAME_PATCH_ERR_DIFF_HEADER = -5,
  FRAME_PATCH_ERR_OLD_SIZE_MISMATCH = -6,
  FRAME_PATCH_ERR_NEW_SIZE_MISMATCH = -7,
  FRAME_PATCH_ERR_UNSUPPORTED_COMPRESS = -8,
  FRAME_PATCH_ERR_MEM_LIMIT = -9,
  FRAME_PATCH_ERR_OOM = -10,
  FRAME_PATCH_ERR_APPLY_FAILED = -11,
  FRAME_PATCH_ERR_OUTPUT_SIZE = -12,
  FRAME_PATCH_ERR_IO_CLOSE = -13,
};

typedef struct {
  int fd;
  uint64_t size;
} PosixReadStreamCtx;

typedef struct {
  int fd;
  uint64_t maxSize;
  uint64_t writtenPos;
} PosixWriteStreamCtx;

static hpatch_BOOL posix_stream_read(
    const struct hpatch_TStreamInput* stream,
    hpatch_StreamPos_t readFromPos,
    unsigned char* out_data,
    unsigned char* out_data_end) {
  PosixReadStreamCtx* ctx = (PosixReadStreamCtx*)stream->streamImport;
  if (!ctx || ctx->fd < 0 || out_data > out_data_end) return hpatch_FALSE;
  size_t remaining = (size_t)(out_data_end - out_data);
  if (readFromPos > ctx->size || (uint64_t)remaining > ctx->size - readFromPos) {
    return hpatch_FALSE;
  }
  uint64_t offset = readFromPos;
  unsigned char* cursor = out_data;
  while (remaining > 0) {
    ssize_t n = pread(ctx->fd, cursor, remaining, (off_t)offset);
    if (n < 0) {
      if (errno == EINTR) continue;
      return hpatch_FALSE;
    }
    if (n == 0) return hpatch_FALSE;
    cursor += (size_t)n;
    offset += (uint64_t)n;
    remaining -= (size_t)n;
  }
  return hpatch_TRUE;
}

static hpatch_BOOL posix_stream_write(
    const struct hpatch_TStreamOutput* stream,
    hpatch_StreamPos_t writeToPos,
    const unsigned char* data,
    const unsigned char* data_end) {
  PosixWriteStreamCtx* ctx = (PosixWriteStreamCtx*)stream->streamImport;
  if (!ctx || ctx->fd < 0 || data > data_end) return hpatch_FALSE;
  size_t remaining = (size_t)(data_end - data);
  // Enforce strict sequential write within expected target APK size.
  if (writeToPos != ctx->writtenPos) return hpatch_FALSE;
  if (writeToPos > ctx->maxSize || (uint64_t)remaining > ctx->maxSize - writeToPos) {
    return hpatch_FALSE;
  }
  const unsigned char* cursor = data;
  while (remaining > 0) {
    ssize_t n = write(ctx->fd, cursor, remaining);
    if (n < 0) {
      if (errno == EINTR) continue;
      return hpatch_FALSE;
    }
    if (n == 0) return hpatch_FALSE;
    cursor += (size_t)n;
    ctx->writtenPos += (uint64_t)n;
    remaining -= (size_t)n;
  }
  return hpatch_TRUE;
}

static int open_readonly_file(const char* path, PosixReadStreamCtx* ctx) {
  int fd = open(path, O_RDONLY | O_CLOEXEC);
  if (fd < 0) return -1;
  struct stat st;
  if (fstat(fd, &st) != 0 || !S_ISREG(st.st_mode) || st.st_size < 0) {
    close(fd);
    return -1;
  }
  ctx->fd = fd;
  ctx->size = (uint64_t)st.st_size;
  return 0;
}

JNIEXPORT jint JNICALL
Java_app_gyrolet_mpvrx_domain_update_NativePatchEngine_nativeApplyPatch(
    JNIEnv* env,
    jclass clazz,
    jstring jOldPath,
    jstring jPatchPath,
    jstring jOutPath,
    jlong expectedOldSize,
    jlong expectedNewSize,
    jlong maxStepMemBytes,
    jlong cacheBytes) {
  (void)clazz;
  const uint64_t kHardMaxStepMem = 16ULL * 1024ULL * 1024ULL;
  if (!jOldPath || !jPatchPath || !jOutPath || expectedOldSize <= 0 || expectedNewSize <= 0 ||
      maxStepMemBytes <= 0 || (uint64_t)maxStepMemBytes > kHardMaxStepMem) {
    return FRAME_PATCH_ERR_ARGS;
  }

  const char* oldPath = (*env)->GetStringUTFChars(env, jOldPath, NULL);
  const char* patchPath = (*env)->GetStringUTFChars(env, jPatchPath, NULL);
  const char* outPath = (*env)->GetStringUTFChars(env, jOutPath, NULL);
  if (!oldPath || !patchPath || !outPath) {
    if (oldPath) (*env)->ReleaseStringUTFChars(env, jOldPath, oldPath);
    if (patchPath) (*env)->ReleaseStringUTFChars(env, jPatchPath, patchPath);
    if (outPath) (*env)->ReleaseStringUTFChars(env, jOutPath, outPath);
    return FRAME_PATCH_ERR_ARGS;
  }

  int result = FRAME_PATCH_OK;
  PosixReadStreamCtx oldCtx = {-1, 0};
  PosixReadStreamCtx diffCtx = {-1, 0};
  PosixWriteStreamCtx outCtx = {-1, (uint64_t)expectedNewSize, 0};
  unsigned char* tempCache = NULL;
  int outCreated = 0;

  if (open_readonly_file(oldPath, &oldCtx) != 0) {
    result = FRAME_PATCH_ERR_OPEN_OLD;
    goto cleanup;
  }
  if (oldCtx.size != (uint64_t)expectedOldSize) {
    result = FRAME_PATCH_ERR_OLD_SIZE_MISMATCH;
    goto cleanup;
  }

  if (open_readonly_file(patchPath, &diffCtx) != 0) {
    result = FRAME_PATCH_ERR_OPEN_DIFF;
    goto cleanup;
  }

  hpatch_TStreamInput oldStream;
  memset(&oldStream, 0, sizeof(oldStream));
  oldStream.streamImport = &oldCtx;
  oldStream.streamSize = oldCtx.size;
  oldStream.read = posix_stream_read;

  hpatch_TStreamInput diffStream;
  memset(&diffStream, 0, sizeof(diffStream));
  diffStream.streamImport = &diffCtx;
  diffStream.streamSize = diffCtx.size;
  diffStream.read = posix_stream_read;

  hpatch_singleCompressedDiffInfo diffInfo;
  memset(&diffInfo, 0, sizeof(diffInfo));
  if (!getSingleCompressedDiffInfo(&diffInfo, &diffStream, 0)) {
    result = FRAME_PATCH_ERR_DIFF_HEADER;
    goto cleanup;
  }

  if (diffInfo.oldDataSize != (uint64_t)expectedOldSize) {
    result = FRAME_PATCH_ERR_OLD_SIZE_MISMATCH;
    goto cleanup;
  }
  if (diffInfo.newDataSize != (uint64_t)expectedNewSize) {
    result = FRAME_PATCH_ERR_NEW_SIZE_MISMATCH;
    goto cleanup;
  }
  if (diffInfo.stepMemSize > (uint64_t)maxStepMemBytes) {
    result = FRAME_PATCH_ERR_MEM_LIMIT;
    goto cleanup;
  }
  uint64_t payloadSize = (diffInfo.compressedSize > 0) ? diffInfo.compressedSize : diffInfo.uncompressedSize;
  if (diffInfo.diffDataPos > diffCtx.size || payloadSize > (diffCtx.size - diffInfo.diffDataPos)) {
    result = FRAME_PATCH_ERR_DIFF_HEADER;
    goto cleanup;
  }

  hpatch_TDecompress* decompressPlugin = NULL;
  if (diffInfo.compressedSize > 0) {
    if (zlibDecompressPlugin.is_can_open(diffInfo.compressType)) {
      decompressPlugin = &zlibDecompressPlugin;
    } else {
      result = FRAME_PATCH_ERR_UNSUPPORTED_COMPRESS;
      goto cleanup;
    }
  } else if (diffInfo.compressType[0] != '\0' && !zlibDecompressPlugin.is_can_open(diffInfo.compressType)) {
    // hdiffz still names zlib when it stored the data as it was because compressing did not help.
    result = FRAME_PATCH_ERR_UNSUPPORTED_COMPRESS;
    goto cleanup;
  }

  uint64_t minIoCache = (uint64_t)(hpatch_kStreamCacheSize * 4);
  uint64_t boundedIoCache = (cacheBytes < (jlong)minIoCache) ? minIoCache : (uint64_t)cacheBytes;
  const uint64_t maxIoCache = 4ULL * 1024ULL * 1024ULL;
  if (boundedIoCache > maxIoCache) boundedIoCache = maxIoCache;

  uint64_t totalCacheSize = diffInfo.stepMemSize + boundedIoCache;
  if (totalCacheSize < diffInfo.stepMemSize ||
      totalCacheSize > ((uint64_t)maxStepMemBytes + maxIoCache) ||
      totalCacheSize > (uint64_t)SIZE_MAX) {
    result = FRAME_PATCH_ERR_MEM_LIMIT;
    goto cleanup;
  }

  tempCache = (unsigned char*)malloc((size_t)totalCacheSize);
  if (!tempCache) {
    result = FRAME_PATCH_ERR_OOM;
    goto cleanup;
  }

  outCtx.fd = open(outPath, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, 0600);
  if (outCtx.fd < 0) {
    result = FRAME_PATCH_ERR_OPEN_OUT;
    goto cleanup;
  }
  outCreated = 1;

  hpatch_TStreamOutput outStream;
  memset(&outStream, 0, sizeof(outStream));
  outStream.streamImport = &outCtx;
  outStream.streamSize = (uint64_t)expectedNewSize;
  outStream.read_writed = NULL;
  outStream.write = posix_stream_write;

  hpatch_BOOL ok = patch_single_compressed_diff(
      &outStream,
      &oldStream,
      &diffStream,
      diffInfo.diffDataPos,
      diffInfo.uncompressedSize,
      diffInfo.compressedSize,
      decompressPlugin,
      diffInfo.coverCount,
      (hpatch_size_t)diffInfo.stepMemSize,
      tempCache,
      tempCache + (size_t)totalCacheSize,
      NULL,
      1);

  if (!ok) {
    result = FRAME_PATCH_ERR_APPLY_FAILED;
    goto cleanup;
  }

  if (outCtx.writtenPos != (uint64_t)expectedNewSize) {
    result = FRAME_PATCH_ERR_OUTPUT_SIZE;
    goto cleanup;
  }

  if (fsync(outCtx.fd) != 0) {
    result = FRAME_PATCH_ERR_IO_CLOSE;
    goto cleanup;
  }

cleanup:
  if (tempCache) free(tempCache);
  if (oldCtx.fd >= 0) close(oldCtx.fd);
  if (diffCtx.fd >= 0) close(diffCtx.fd);
  if (outCtx.fd >= 0) {
    if (close(outCtx.fd) != 0 && result == FRAME_PATCH_OK) {
      result = FRAME_PATCH_ERR_IO_CLOSE;
    }
  }
  if (result != FRAME_PATCH_OK && outCreated) {
    unlink(outPath);
  }
  (*env)->ReleaseStringUTFChars(env, jOldPath, oldPath);
  (*env)->ReleaseStringUTFChars(env, jPatchPath, patchPath);
  (*env)->ReleaseStringUTFChars(env, jOutPath, outPath);
  return (jint)result;
}
