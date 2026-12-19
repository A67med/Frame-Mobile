// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.domain.update

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.util.Base64

class UpdateManifestVerifierTest {
  private val keyPair =
    KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
  private val pubKeyB64 = Base64.getEncoder().encodeToString(keyPair.public.encoded)
  private val certSha = "a".repeat(64)
  private val fullSha = "b".repeat(64)
  private val srcSha = "c".repeat(64)
  private val patchSha = "d".repeat(64)
  private val tag = "v0.7.6"
  private val prefix = "https://github.com/A67med/Frame-Mobile/releases/download/"

  private val trustConfig =
    UpdateTrustConfig(
      allowedDownloadUrlPrefix = prefix,
      pinnedPublicKeyBase64 = pubKeyB64,
      pinnedKeyAlgorithm = "RSA",
      pinnedSignerCertSha256 = certSha,
      expectedPackageName = "com.a67med.frame",
      requireManifestSignature = true,
    )

  private fun sign(bytes: ByteArray): String {
    val sig = Signature.getInstance("SHA256withRSA")
    sig.initSign(keyPair.private)
    sig.update("Frame-Update-Manifest-v1\u0000".toByteArray(Charsets.UTF_8))
    sig.update(bytes)
    return Base64.getEncoder().encodeToString(sig.sign())
  }

  private fun sampleManifest(
    schemaVersion: Int = 1,
    packageId: String = "com.a67med.frame",
    targetVersionName: String = "0.7.6",
    targetVersionCode: Long = 10L,
    minSdk: Int = 26,
    signerCertSha256: String = certSha,
    downloadUrl: String = "$prefix$tag/Frame-v0.7.6-arm64-v8a.apk",
    patchUrl: String = "$prefix$tag/Frame-v0.7.5-to-v0.7.6-standard-arm64-v8a.hdiff",
  ): UpdateManifest =
    UpdateManifest(
      schemaVersion = schemaVersion,
      generatedAt = "2026-12-07T06:00:00Z",
      packageId = packageId,
      targetVersionName = targetVersionName,
      targetVersionCode = targetVersionCode,
      minSdk = minSdk,
      minimumSavingsPercent = 30,
      signerCertSha256 = signerCertSha256,
      artifacts =
        listOf(
          UpdateArtifactSpec(
            variant = "standard",
            abi = "arm64-v8a",
            apkName = "Frame-v0.7.6-arm64-v8a.apk",
            downloadUrl = downloadUrl,
            size = 64_000_000L,
            sha256 = fullSha,
            patches =
              listOf(
                UpdatePatchSpec(
                  sourceVersionName = "0.7.5",
                  sourceVersionCode = 9L,
                  sourceSha256 = srcSha,
                  sourceSize = 63_500_000L,
                  patchFormat = NativePatchEngine.FORMAT_NAME,
                  patchFormatVersion = NativePatchEngine.FORMAT_VERSION,
                  patchName = "Frame-v0.7.5-to-v0.7.6-standard-arm64-v8a.hdiff",
                  downloadUrl = patchUrl,
                  patchSize = 4_800_000L,
                  patchSha256 = patchSha,
                  targetSize = 64_000_000L,
                  targetSha256 = fullSha,
                ),
              ),
          ),
        ),
    )

  @Test
  fun acceptsValidSignedManifest() {
    val bytes = Json.encodeToString(sampleManifest()).toByteArray(Charsets.UTF_8)
    val result = UpdateManifestVerifier.verifyAndParse(bytes, sign(bytes), tag, deviceSdkInt = 35, trustConfig = trustConfig)
    assertTrue(result is ManifestVerificationResult.Verified)
    assertEquals(10L, (result as ManifestVerificationResult.Verified).manifest.targetVersionCode)
  }

  @Test
  fun rejectsTamperedPayloadOrInvalidSignature() {
    val bytes = Json.encodeToString(sampleManifest()).toByteArray(Charsets.UTF_8)
    val sig = sign(bytes)
    val tampered = bytes.copyOf().apply { this[size - 2] = ' '.code.toByte() }
    assertTrue(UpdateManifestVerifier.verifyAndParse(tampered, sig, tag, 35, trustConfig) is ManifestVerificationResult.Rejected)
    assertTrue(UpdateManifestVerifier.verifyAndParse(bytes, null, tag, 35, trustConfig) is ManifestVerificationResult.Rejected)
    assertTrue(UpdateManifestVerifier.verifyAndParse(bytes, "invalid-b64!!", tag, 35, trustConfig) is ManifestVerificationResult.Rejected)
  }

  @Test
  fun rejectsUnsupportedSchemaWrongPackageUntrustedUrlAndWrongSigner() {
    val invalidManifests =
      listOf(
        sampleManifest(schemaVersion = 99),
        sampleManifest(packageId = "com.evil.spoof"),
        sampleManifest(targetVersionName = "0.9.9"),
        sampleManifest(signerCertSha256 = "f".repeat(64)),
        sampleManifest(minSdk = 99),
        sampleManifest(downloadUrl = "https://evil.example/Frame-v0.7.6-arm64-v8a.apk"),
        sampleManifest(patchUrl = "https://evil.example/Frame-v0.7.5-to-v0.7.6-standard-arm64-v8a.hdiff"),
      )
    for (manifest in invalidManifests) {
      val bytes = Json.encodeToString(manifest).toByteArray(Charsets.UTF_8)
      val result = UpdateManifestVerifier.verifyAndParse(bytes, sign(bytes), tag, 35, trustConfig)
      assertTrue("Expected rejection for $manifest", result is ManifestVerificationResult.Rejected)
    }
  }

  @Test
  fun rejectsManifestSignedByDifferentRsaKey() {
    val otherKeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    val bytes = Json.encodeToString(sampleManifest()).toByteArray(Charsets.UTF_8)
    val sig =
      Signature.getInstance("SHA256withRSA").run {
        initSign(otherKeyPair.private)
        update("Frame-Update-Manifest-v1\u0000".toByteArray(Charsets.UTF_8))
        update(bytes)
        Base64.getEncoder().encodeToString(sign())
      }
    val result = UpdateManifestVerifier.verifyAndParse(bytes, sig, tag, 35, trustConfig)
    assertTrue(result is ManifestVerificationResult.Rejected)
    assertEquals(FallbackReason.MANIFEST_UNTRUSTED, (result as ManifestVerificationResult.Rejected).reason)
  }

  @Test
  fun rejectsIncompatibleSdkWithDedicatedFallbackReason() {
    val bytes = Json.encodeToString(sampleManifest(minSdk = 36)).toByteArray(Charsets.UTF_8)
    val result = UpdateManifestVerifier.verifyAndParse(bytes, sign(bytes), tag, deviceSdkInt = 35, trustConfig = trustConfig)
    assertTrue(result is ManifestVerificationResult.Rejected)
    assertEquals(FallbackReason.INCOMPATIBLE_SDK, (result as ManifestVerificationResult.Rejected).reason)
  }

  @Test
  fun rejectsMalformedPatchSpecsAndPathTraversalNames() {
    val base = sampleManifest()
    val baseArtifact = base.artifacts.first()
    val basePatch = baseArtifact.patches.first()
    val invalidManifests =
      listOf(
        // sourceVersionCode >= targetVersionCode
        base.copy(artifacts = listOf(baseArtifact.copy(patches = listOf(basePatch.copy(sourceVersionCode = 10L))))),
        // patch larger than full APK
        base.copy(artifacts = listOf(baseArtifact.copy(patches = listOf(basePatch.copy(patchSize = baseArtifact.size))))),
        // targetSha256 mismatch
        base.copy(artifacts = listOf(baseArtifact.copy(patches = listOf(basePatch.copy(targetSha256 = "e".repeat(64)))))),
        // maxMemoryBytes > 16 MiB
        base.copy(
          artifacts =
            listOf(
              baseArtifact.copy(
                patches = listOf(basePatch.copy(maxMemoryBytes = NativePatchEngine.MAX_STEP_MEM_BYTES + 1L)),
              ),
            ),
        ),
        // path traversal in apkName / patchName
        base.copy(
          artifacts =
            listOf(
              baseArtifact.copy(
                apkName = "../evil.apk",
                downloadUrl = "$prefix$tag/../evil.apk",
              ),
            ),
        ),
        base.copy(
          artifacts =
            listOf(
              baseArtifact.copy(
                patches =
                  listOf(
                    basePatch.copy(
                      patchName = "../evil.hdiff",
                      downloadUrl = "$prefix$tag/../evil.hdiff",
                    ),
                  ),
              ),
            ),
        ),
      )
    for (manifest in invalidManifests) {
      val bytes = Json.encodeToString(manifest).toByteArray(Charsets.UTF_8)
      val result = UpdateManifestVerifier.verifyAndParse(bytes, sign(bytes), tag, 35, trustConfig)
      assertTrue("Expected rejection for $manifest", result is ManifestVerificationResult.Rejected)
    }
  }

  @Test
  fun pinnedOfficialPublicKeyMatchesRecordedSpkiSha256() {
    val spki = Base64.getDecoder().decode(UpdateManifestVerifier.OFFICIAL_PUBLIC_KEY_SPKI_B64)
    val digest = MessageDigest.getInstance("SHA-256").digest(spki).joinToString("") { "%02x".format(it) }
    assertEquals("283a8a510b7d796055e0bdf5d45491ddc549fd9fb8f9464867518e239da8bdcd", digest)
  }
}
