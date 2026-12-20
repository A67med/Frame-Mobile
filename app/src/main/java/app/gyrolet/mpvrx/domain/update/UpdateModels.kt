/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.domain.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Release(
  @SerialName("tag_name") val tagName: String,
  @SerialName("name") val name: String,
  @SerialName("body") val body: String,
  @SerialName("published_at") val publishedAt: String,
  @SerialName("assets") val assets: List<Asset>,
  // GitHub releases have no channel; only records saved from retired feeds carry one.
  @SerialName("channel") val channel: String? = null,
  val draft: Boolean = false,
  val prerelease: Boolean = false,
)

@Serializable
data class Asset(
  @SerialName("browser_download_url") val downloadUrl: String,
  @SerialName("name") val name: String,
  @SerialName("size") val size: Long,
  @SerialName("content_type") val contentType: String,
  // GitHub release assets publish "digest" as "sha256:<hex>".
  @SerialName("digest") val digest: String? = null,
) {
  val expectedSha256: String?
    get() =
      digest
        ?.takeIf { it.startsWith(SHA256_DIGEST_PREFIX, ignoreCase = true) }
        ?.drop(SHA256_DIGEST_PREFIX.length)
        ?.trim()
        ?.lowercase()
        ?.takeIf { SHA256_HEX_REGEX.matches(it) }

  val variantLabel: String
    get() = "Standard · " + name.removeSuffix(".apk").substringAfter("-", "").substringAfter("-", "Universal")

  companion object {
    private const val SHA256_DIGEST_PREFIX = "sha256:"
    private val SHA256_HEX_REGEX = Regex("[0-9a-f]{64}")
  }
}

internal class NoCompatiblePackage : java.io.IOException("No compatible Standard APK in this release")

private val stableVersion = Regex("""v?(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)""")

internal fun isValidStableVersion(tag: String): Boolean = stableVersion.matches(tag)

internal fun isNewerStableVersion(remote: String, installed: String): Boolean {
  fun parts(tag: String) = requireNotNull(stableVersion.matchEntire(tag)) { "Invalid stable release version" }
    .groupValues.drop(1).map(String::toInt)
  val current = parts(installed)
  val latest = parts(remote)
  return latest.indices.firstOrNull { latest[it] != current[it] }?.let { latest[it] > current[it] } == true
}

internal fun Release.standardAsset(
  abis: List<String>,
  downloadUrlPrefix: String = UpdateTrustConfig.DEFAULT_DOWNLOAD_URL_PREFIX,
): Asset? {
  if (!stableVersion.matches(tagName)) return null
  val supported = setOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
  for (abi in abis.filter { it in supported } + "universal") {
    val filename = "Frame-v${tagName.removePrefix("v")}-$abi.apk"
    val url = "$downloadUrlPrefix$tagName/$filename"
    assets.firstOrNull {
      it.name == filename && it.downloadUrl == url && it.size > 0 && (it.digest == null || it.expectedSha256 != null)
    }?.let { return it }
  }
  return null
}

internal fun Release.namedAsset(
  name: String,
  downloadUrlPrefix: String = UpdateTrustConfig.DEFAULT_DOWNLOAD_URL_PREFIX,
): Asset? {
  val url = "$downloadUrlPrefix$tagName/$name"
  return assets.firstOrNull {
    it.name == name && it.downloadUrl == url && it.size > 0 && (it.digest == null || it.expectedSha256 != null)
  }
}
