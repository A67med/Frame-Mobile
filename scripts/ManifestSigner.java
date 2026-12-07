/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * JDK 21 single-file cryptographic signer & verifier for Frame Smart Update manifests.
 *
 * Usage:
 *   java scripts/ManifestSigner.java sign   --manifest <path> --output <sig-path> [--keystore-props keystore.properties]
 *   java scripts/ManifestSigner.java verify --manifest <path> --sig <sig-path> --pubkey-b64 <base64-spki>
 *   java scripts/ManifestSigner.java pubkey [--keystore-props keystore.properties]
 *
 * Supports keystore credentials via either --keystore-props (local keystore.properties)
 * or environment variables:
 *   FRAME_KEYSTORE_PATH, FRAME_KEYSTORE_PASSWORD, FRAME_KEY_ALIAS, FRAME_KEY_PASSWORD
 */

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Properties;

public final class ManifestSigner {
  private static final byte[] DOMAIN_PREFIX =
      "Frame-Update-Manifest-v1\u0000".getBytes(StandardCharsets.UTF_8);

  public static void main(String[] args) throws Exception {
    if (args.length < 1) {
      System.err.println("Usage: ManifestSigner <sign|verify|pubkey> [options]");
      System.exit(2);
    }
    String command = args[0];
    Map<String, String> opts = parseArgs(args, 1);
    switch (command) {
      case "sign" -> signManifest(opts);
      case "verify" -> verifyManifest(opts);
      case "pubkey" -> printPublicKey(opts);
      default -> {
        System.err.println("Unknown command: " + command);
        System.exit(2);
      }
    }
  }

  private static Map<String, String> parseArgs(String[] args, int start) {
    Map<String, String> map = new HashMap<>();
    for (int i = start; i < args.length; i++) {
      if (args[i].startsWith("--") && i + 1 < args.length) {
        map.put(args[i].substring(2), args[i + 1]);
        i++;
      }
    }
    return map;
  }

  private static KeyStoreBundle loadKeyStore(Map<String, String> opts) throws Exception {
    Properties props = new Properties();
    String propsPath = opts.getOrDefault("keystore-props", "keystore.properties");
    File propsFile = new File(propsPath);
    if (propsFile.isFile()) {
      try (FileInputStream fis = new FileInputStream(propsFile)) {
        props.load(fis);
      }
    }
    String storePath =
        firstNonBlank(opts.get("keystore"), System.getenv("FRAME_KEYSTORE_PATH"), props.getProperty("storeFile"));
    String storePass =
        firstNonBlank(opts.get("store-password"), System.getenv("FRAME_KEYSTORE_PASSWORD"), props.getProperty("storePassword"));
    String keyAlias =
        firstNonBlank(opts.get("key-alias"), System.getenv("FRAME_KEY_ALIAS"), props.getProperty("keyAlias"));
    String keyPass =
        firstNonBlank(opts.get("key-password"), System.getenv("FRAME_KEY_PASSWORD"), props.getProperty("keyPassword"));

    if (storePath == null || storePass == null || keyAlias == null || keyPass == null) {
      throw new IllegalStateException("Missing release keystore credentials (env FRAME_KEYSTORE_* or keystore.properties).");
    }

    KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
    try (FileInputStream fis = new FileInputStream(storePath)) {
      ks.load(fis, storePass.toCharArray());
    }
    X509Certificate cert = (X509Certificate) ks.getCertificate(keyAlias);
    if (cert == null) {
      throw new IllegalStateException("Certificate not found for alias: " + keyAlias);
    }
    PrivateKey privateKey = (PrivateKey) ks.getKey(keyAlias, keyPass.toCharArray());
    if (privateKey == null) {
      throw new IllegalStateException("Private key not found for alias: " + keyAlias);
    }
    return new KeyStoreBundle(privateKey, cert);
  }

  private static String firstNonBlank(String... values) {
    for (String value : values) {
      if (value != null && !value.isBlank()) return value.trim();
    }
    return null;
  }

  private static void signManifest(Map<String, String> opts) throws Exception {
    String manifestPath = requireOpt(opts, "manifest");
    String outputPath = requireOpt(opts, "output");
    KeyStoreBundle bundle = loadKeyStore(opts);
    byte[] manifestBytes = Files.readAllBytes(Path.of(manifestPath));

    String algorithm = signatureAlgorithmFor(bundle.privateKey.getAlgorithm());
    Signature sig = Signature.getInstance(algorithm);
    sig.initSign(bundle.privateKey);
    sig.update(DOMAIN_PREFIX);
    sig.update(manifestBytes);
    byte[] signatureBytes = sig.sign();

    // Immediately verify with the certificate's own public key before writing.
    Signature check = Signature.getInstance(algorithm);
    check.initVerify(bundle.cert.getPublicKey());
    check.update(DOMAIN_PREFIX);
    check.update(manifestBytes);
    if (!check.verify(signatureBytes)) {
      throw new IllegalStateException("Self-verification of generated manifest signature failed.");
    }

    String b64 = Base64.getEncoder().encodeToString(signatureBytes) + "\n";
    Files.writeString(Path.of(outputPath), b64, StandardCharsets.UTF_8);
    System.out.println("Signed manifest -> " + outputPath + " (" + algorithm + ")");
  }

  private static void verifyManifest(Map<String, String> opts) throws Exception {
    String manifestPath = requireOpt(opts, "manifest");
    String sigPath = requireOpt(opts, "sig");
    String pubKeyB64 = opts.get("pubkey-b64");
    PublicKey publicKey;
    if (pubKeyB64 != null && !pubKeyB64.isBlank()) {
      byte[] spki = Base64.getDecoder().decode(pubKeyB64.replaceAll("\\s+", ""));
      String keyAlg = opts.getOrDefault("key-alg", "RSA");
      publicKey = KeyFactory.getInstance(keyAlg).generatePublic(new X509EncodedKeySpec(spki));
    } else {
      publicKey = loadKeyStore(opts).cert.getPublicKey();
    }
    byte[] manifestBytes = Files.readAllBytes(Path.of(manifestPath));
    byte[] signatureBytes =
        Base64.getDecoder().decode(Files.readString(Path.of(sigPath), StandardCharsets.UTF_8).replaceAll("\\s+", ""));
    String algorithm = signatureAlgorithmFor(publicKey.getAlgorithm());
    Signature sig = Signature.getInstance(algorithm);
    sig.initVerify(publicKey);
    sig.update(DOMAIN_PREFIX);
    sig.update(manifestBytes);
    if (!sig.verify(signatureBytes)) {
      System.err.println("Manifest signature verification FAILED.");
      System.exit(1);
    }
    System.out.println("Manifest signature verification PASSED (" + algorithm + ").");
  }

  private static void printPublicKey(Map<String, String> opts) throws Exception {
    KeyStoreBundle bundle = loadKeyStore(opts);
    byte[] certDer = bundle.cert.getEncoded();
    byte[] spki = bundle.cert.getPublicKey().getEncoded();
    MessageDigest md = MessageDigest.getInstance("SHA-256");
    System.out.println("KEY_ALG=" + bundle.cert.getPublicKey().getAlgorithm());
    System.out.println("CERT_SHA256=" + HexFormat.of().formatHex(md.digest(certDer)));
    System.out.println("SPKI_SHA256=" + HexFormat.of().formatHex(md.digest(spki)));
    System.out.println("SPKI_B64=" + Base64.getEncoder().encodeToString(spki));
  }

  private static String signatureAlgorithmFor(String keyAlgorithm) {
    if ("EC".equalsIgnoreCase(keyAlgorithm)) return "SHA256withECDSA";
    if ("RSA".equalsIgnoreCase(keyAlgorithm)) return "SHA256withRSA";
    throw new IllegalArgumentException("Unsupported signing key algorithm: " + keyAlgorithm);
  }

  private static String requireOpt(Map<String, String> opts, String key) {
    String val = opts.get(key);
    if (val == null || val.isBlank()) {
      throw new IllegalArgumentException("Missing required option --" + key);
    }
    return val;
  }

  private record KeyStoreBundle(PrivateKey privateKey, X509Certificate cert) {}
}
