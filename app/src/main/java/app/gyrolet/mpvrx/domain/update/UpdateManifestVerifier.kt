/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Cryptographic verifier & structural validator for Frame Smart Update manifests.
 */

package app.gyrolet.mpvrx.domain.update

import kotlinx.serialization.json.Json
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

sealed interface ManifestVerificationResult {
  data class Verified(val manifest: UpdateManifest) : ManifestVerificationResult
  data class Rejected(val reason: FallbackReason, val detail: String) : ManifestVerificationResult
}

object UpdateManifestVerifier {
  const val SUPPORTED_SCHEMA_VERSION = 1

  /**
   * Pinned official Frame Mobile release signing public key (RSA-4096 X.509 SPKI).
   * Matches CN=Frame, O=A67med, C=EG (SPKI SHA-256: 283a8a510b7d796055e0bdf5d45491ddc549fd9fb8f9464867518e239da8bdcd).
   */
  const val OFFICIAL_PUBLIC_KEY_SPKI_B64 =
    "MIICIjANBgkqhkiG9w0BAQEFAAOCAg8AMIICCgKCAgEA2FqOg+m8YFY0B/IAXrdLTbHo2zetT0ksgf0OIA7RUnu+" +
      "jE8qoXZN6BUl2jyetXhgMKWg1QA4QSfGJsAqFTg1wXzALFkrBH/DDibZZMuPIIrG7sCPLPY/bFt6MDFAn9FQy9zgw0gTsGgdU6ZB8yMgcJ8K+R7nSMnxHZwhyJ8jxmwDm5ArFXw+JA5Qw7I+Bk1qRi3zPO9gM4VHwbkeJiWw503LTPkg3HRLNqoKWze4GWJEDkfdxe510a3trTWdCFf7q+BcL62BFNjin26iSRt2PmfM/TOnkzxfN3h/E1qsCkng+47DeEy6lUCtVWGOt/pg09za6T/JXBoFB2F5cjdsqZqozLmAjXLp8qLF41MqPazZOeza9fVbmDdZ9+z/fuSyEqfBKIPDiVqXU2pGWkGnOOxLabYatf6Wbx+WYsk40ao1pSwOtgfTrUmCI+yeQ1EhyXoVRD8tC8wbNd0icmG52eX35fiIsk+qywaBAHNHBQ2PHkpLU2/NHpYRK7grxwIMB3QSrQQq0NwVKwdpnhCAGQlQDBCk9FXbxQHsIFhmbhhzyjJwiYVlEy/BlRYIsvT908Tyrw3uEKmrxHtIr7+qkz90SznlLAIrnaaVv2kQ9gBhvhJqdGKOnR2qeICOtM5pzwtILu1bhXGBhANL3ATgObLgA/XFxAZTr5iAT0e6Vt0CAwEAAQ=="

  const val OFFICIAL_CERT_SHA256 = "35501291961d2000a3b38c8186afd7b760563ae076ded46041b58dff6a09c021"

  private val DOMAIN_PREFIX = "Frame-Update-Manifest-v1\u0000".toByteArray(Charsets.UTF_8)
  private val SHA256_REGEX = Regex("^[0-9a-f]{64}$")
  private val SAFE_ASSET_NAME_REGEX = Regex("^[A-Za-z0-9._-]+$")

  private val json =
    Json {
      ignoreUnknownKeys = true
      coerceInputValues = false
    }

  fun verifyAndParse(
    manifestBytes: ByteArray,
    signatureBase64: String?,
    releaseTag: String,
    deviceSdkInt: Int,
    trustConfig: UpdateTrustConfig,
  ): ManifestVerificationResult {
    if (manifestBytes.isEmpty() || manifestBytes.size > UpdateTrustConfig.MAX_MANIFEST_BYTES) {
      return ManifestVerificationResult.Rejected(FallbackReason.MANIFEST_UNTRUSTED, "Manifest size out of bounds")
    }

    if (trustConfig.requireManifestSignature) {
      val cleanSig = signatureBase64?.replace(Regex("\\s+"), "").orEmpty()
      if (cleanSig.isEmpty() || cleanSig.length > UpdateTrustConfig.MAX_SIG_BYTES) {
        return ManifestVerificationResult.Rejected(FallbackReason.MANIFEST_UNTRUSTED, "Manifest signature missing or invalid length")
      }
      val verified =
        runCatching {
          verifySignature(
            manifestBytes = manifestBytes,
            signatureBase64 = cleanSig,
            publicKeySpkiBase64 = trustConfig.pinnedPublicKeyBase64,
            keyAlgorithm = trustConfig.pinnedKeyAlgorithm,
          )
        }.getOrDefault(false)
      if (!verified) {
        return ManifestVerificationResult.Rejected(FallbackReason.MANIFEST_UNTRUSTED, "Manifest cryptographic signature failed")
      }
    }

    val manifest =
      runCatching {
        json.decodeFromString<UpdateManifest>(manifestBytes.toString(Charsets.UTF_8))
      }.getOrElse { error ->
        return ManifestVerificationResult.Rejected(FallbackReason.MANIFEST_UNTRUSTED, "Malformed manifest JSON: ${error.message}")
      }

    return validateStructure(manifest, releaseTag, deviceSdkInt, trustConfig)
  }

  internal fun verifySignature(
    manifestBytes: ByteArray,
    signatureBase64: String,
    publicKeySpkiBase64: String,
    keyAlgorithm: String,
  ): Boolean {
    val spki = Base64.getDecoder().decode(publicKeySpkiBase64.replace(Regex("\\s+"), ""))
    val signatureBytes = Base64.getDecoder().decode(signatureBase64.replace(Regex("\\s+"), ""))
    val keySpec = X509EncodedKeySpec(spki)
    val publicKey = KeyFactory.getInstance(keyAlgorithm).generatePublic(keySpec)
    val sigAlgorithm =
      when {
        keyAlgorithm.equals("EC", ignoreCase = true) -> "SHA256withECDSA"
        keyAlgorithm.equals("RSA", ignoreCase = true) -> "SHA256withRSA"
        else -> return false
      }
    val verifier = Signature.getInstance(sigAlgorithm)
    verifier.initVerify(publicKey)
    verifier.update(DOMAIN_PREFIX)
    verifier.update(manifestBytes)
    return verifier.verify(signatureBytes)
  }

  private fun validateStructure(
    manifest: UpdateManifest,
    releaseTag: String,
    deviceSdkInt: Int,
    trustConfig: UpdateTrustConfig,
  ): ManifestVerificationResult {
    if (manifest.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
      return ManifestVerificationResult.Rejected(
        FallbackReason.MANIFEST_UNTRUSTED,
        "Unsupported manifest schema version: ${manifest.schemaVersion}",
      )
    }
    if (manifest.packageId != trustConfig.expectedPackageName) {
      return ManifestVerificationResult.Rejected(
        FallbackReason.MANIFEST_UNTRUSTED,
        "Manifest packageId mismatch: ${manifest.packageId}",
      )
    }
    val expectedVersionName = releaseTag.removePrefix("v")
    if (manifest.targetVersionName != expectedVersionName) {
      return ManifestVerificationResult.Rejected(
        FallbackReason.MANIFEST_UNTRUSTED,
        "Manifest targetVersionName ${manifest.targetVersionName} != $expectedVersionName",
      )
    }
    if (manifest.targetVersionCode <= 0L) {
      return ManifestVerificationResult.Rejected(FallbackReason.MANIFEST_UNTRUSTED, "Invalid targetVersionCode")
    }
    if (manifest.minSdk > deviceSdkInt) {
      return ManifestVerificationResult.Rejected(FallbackReason.MANIFEST_UNTRUSTED, "Device SDK below manifest minSdk")
    }
    val normalizedSigner = manifest.signerCertSha256.lowercase()
    if (!SHA256_REGEX.matches(normalizedSigner)) {
      return ManifestVerificationResult.Rejected(FallbackReason.MANIFEST_UNTRUSTED, "Invalid signerCertSha256")
    }
    if (trustConfig.pinnedSignerCertSha256.isNotBlank() &&
      normalizedSigner != trustConfig.pinnedSignerCertSha256.lowercase()
    ) {
      return ManifestVerificationResult.Rejected(FallbackReason.MANIFEST_UNTRUSTED, "Manifest signerCertSha256 mismatch")
    }

    val expectedPrefix = "${trustConfig.allowedDownloadUrlPrefix}$releaseTag/"
    for (artifact in manifest.artifacts) {
      if (!isValidArtifact(artifact, expectedPrefix)) {
        return ManifestVerificationResult.Rejected(
          FallbackReason.MANIFEST_UNTRUSTED,
          "Invalid artifact entry: ${artifact.apkName}",
        )
      }
      for (patch in artifact.patches) {
        if (!isValidPatch(patch, artifact, expectedPrefix, manifest.targetVersionCode)) {
          return ManifestVerificationResult.Rejected(
            FallbackReason.MANIFEST_UNTRUSTED,
            "Invalid patch entry: ${patch.patchName}",
          )
        }
      }
    }

    return ManifestVerificationResult.Verified(manifest)
  }

  private fun isValidArtifact(
    artifact: UpdateArtifactSpec,
    expectedPrefix: String,
  ): Boolean {
    if (artifact.variant.isBlank() || artifact.abi.isBlank()) return false
    if (!SAFE_ASSET_NAME_REGEX.matches(artifact.apkName) || !artifact.apkName.endsWith(".apk")) return false
    if (artifact.downloadUrl != expectedPrefix + artifact.apkName) return false
    if (artifact.size <= 0L || artifact.size > UpdateTrustConfig.MAX_APK_BYTES) return false
    if (!SHA256_REGEX.matches(artifact.sha256.lowercase())) return false
    return true
  }

  private fun isValidPatch(
    patch: UpdatePatchSpec,
    artifact: UpdateArtifactSpec,
    expectedPrefix: String,
    targetVersionCode: Long,
  ): Boolean {
    if (patch.sourceVersionName.isBlank() || patch.sourceVersionCode <= 0L || patch.sourceVersionCode >= targetVersionCode) {
      return false
    }
    if (!SHA256_REGEX.matches(patch.sourceSha256.lowercase())) return false
    if (patch.sourceSize <= 0L || patch.sourceSize > UpdateTrustConfig.MAX_APK_BYTES) return false
    if (!SAFE_ASSET_NAME_REGEX.matches(patch.patchName) || !patch.patchName.endsWith(".hdiff")) return false
    if (patch.downloadUrl != expectedPrefix + patch.patchName) return false
    if (patch.patchSize <= 0L || patch.patchSize >= artifact.size) return false
    if (!SHA256_REGEX.matches(patch.patchSha256.lowercase())) return false
    if (patch.targetSize != artifact.size) return false
    if (!patch.targetSha256.equals(artifact.sha256, ignoreCase = true)) return false
    if (patch.maxMemoryBytes <= 0L || patch.maxMemoryBytes > NativePatchEngine.MAX_STEP_MEM_BYTES) return false
    return true
  }
}
