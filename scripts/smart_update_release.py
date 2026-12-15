#!/usr/bin/env python3
"""
SPDX-License-Identifier: AGPL-3.0-or-later

Frame Mobile Smart Update release generator & verifier.

Responsibilities:
1. Validates the final signed target APK(s) using `aapt2` and `apksigner`.
2. Retrieves up to `--max-history` (default 5) eligible historical stable releases
   (>= `--min-source-version`, default `0.7.5`) from GitHub Releases or a local directory.
3. Verifies every historical APK's package name, versionCode, ABI, SHA-256 digest,
   and signing certificate match before generating any delta.
4. Generates direct source-to-target HDiffPatch (`hdiffz -SD -c-zlib`) patches.
5. Reconstructs the target APK from every generated patch via `hpatchz -s-2m`,
   verifies byte-for-byte SHA-256 equality with the official target APK, and verifies
   its APK signature with `apksigner`.
6. Rejects patches that fail verification or save less than `--min-savings` (default 0.30).
7. Emits versioned `update-manifest.json` (`schemaVersion = 1`) and signs/verifies
   `update-manifest.json.sig` via `scripts/ManifestSigner.java`.
"""

from __future__ import annotations

import argparse
import datetime
import hashlib
import json
import os
import platform
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.request
import zipfile
from pathlib import Path
from typing import Any

# Pinned official HDiffPatch v5.1.3 release archives and SHA-256 checksums.
HDIFFPATCH_VERSION = "v5.1.3"
HDIFFPATCH_ARCHIVES = {
    ("Linux", "x86_64"): (
        f"https://github.com/sisong/HDiffPatch/releases/download/{HDIFFPATCH_VERSION}/hdiffpatch_{HDIFFPATCH_VERSION}_bin_linux64.zip",
        "628963bf2ee9108a97260fa5eef44acd9ec94369b76090a957c9182b3abbb558",
        "linux64/hdiffz",
        "linux64/hpatchz",
    ),
    ("Windows", "AMD64"): (
        f"https://github.com/sisong/HDiffPatch/releases/download/{HDIFFPATCH_VERSION}/hdiffpatch_{HDIFFPATCH_VERSION}_bin_windows64.zip",
        "77f141386e5d8f785c1c846e10fbbc19b6c05aa00e3f59cc44670fb3f0e2ae94",
        "windows64/hdiffz.exe",
        "windows64/hpatchz.exe",
    ),
    ("Darwin", "arm64"): (
        f"https://github.com/sisong/HDiffPatch/releases/download/{HDIFFPATCH_VERSION}/hdiffpatch_{HDIFFPATCH_VERSION}_bin_macos.zip",
        "9e9d7318db1ea5607dbdde41e6614cfe5b73c589034b38ee91a79f4ca80a940c",
        "macos/hdiffz",
        "macos/hpatchz",
    ),
    ("Darwin", "x86_64"): (
        f"https://github.com/sisong/HDiffPatch/releases/download/{HDIFFPATCH_VERSION}/hdiffpatch_{HDIFFPATCH_VERSION}_bin_macos.zip",
        "9e9d7318db1ea5607dbdde41e6614cfe5b73c589034b38ee91a79f4ca80a940c",
        "macos/hdiffz",
        "macos/hpatchz",
    ),
}

STABLE_SEMVER_RE = re.compile(r"^v?(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$")
KNOWN_ABIS = ("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
PATCH_FORMAT_NAME = "hdiffpatch-zlib"
PATCH_FORMAT_VERSION = 1
MAX_PATCH_MEMORY_BYTES = 4 * 1024 * 1024
TEMP_STORAGE_HEADROOM_BYTES = 32 * 1024 * 1024


def parse_semver(tag: str) -> tuple[int, int, int] | None:
    m = STABLE_SEMVER_RE.match(tag.strip())
    if not m:
        return None
    return (int(m.group(1)), int(m.group(2)), int(m.group(3)))


def eligible_source(version: tuple[int, int, int], minimum: tuple[int, int, int], target: tuple[int, int, int]) -> bool:
    # The first 0.7.5 rollout is full-APK only, even when an engine is present.
    return max(minimum, (0, 7, 5)) <= version < target and version != (0, 7, 5)


def official_identity(repo_root: Path) -> tuple[str, str]:
    verifier = (repo_root / "app/src/main/java/app/gyrolet/mpvrx/domain/update/UpdateManifestVerifier.kt").read_text(encoding="utf-8")
    key_block = verifier.split("const val OFFICIAL_PUBLIC_KEY_SPKI_B64 =", 1)[1].split("const val OFFICIAL_CERT_SHA256", 1)[0]
    public_key = "".join(re.findall(r'"([A-Za-z0-9+/=]+)"', key_block))
    cert = re.search(r'OFFICIAL_CERT_SHA256 = "([a-f0-9]{64})"', verifier)
    if not cert or not public_key:
        raise RuntimeError("Missing official signing pins")
    return cert.group(1), public_key


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        while True:
            chunk = f.read(1024 * 1024)
            if not chunk:
                break
            h.update(chunk)
    return h.hexdigest().lower()


def find_sdk_tool(tool_base: str, sdk_dir: Path | None) -> str:
    candidates = []
    if sdk_dir:
        bt_root = sdk_dir / "build-tools"
        if bt_root.is_dir():
            for version_dir in sorted(bt_root.iterdir(), reverse=True):
                if platform.system() == "Windows":
                    candidates.append(version_dir / f"{tool_base}.bat")
                    candidates.append(version_dir / f"{tool_base}.exe")
                else:
                    candidates.append(version_dir / tool_base)
    for c in candidates:
        if c.is_file():
            return str(c)
    on_path = shutil.which(tool_base)
    if on_path:
        return on_path
    raise FileNotFoundError(f"Required Android build-tool '{tool_base}' not found (sdk_dir={sdk_dir})")


def detect_sdk_dir(repo_root: Path, explicit: str | None) -> Path | None:
    if explicit:
        return Path(explicit)
    for env_key in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        val = os.environ.get(env_key)
        if val and Path(val).is_dir():
            return Path(val)
    local_sdk = repo_root / ".android-sdk"
    if local_sdk.is_dir():
        return local_sdk
    return None


def inspect_apk(apk_path: Path, aapt2: str, apksigner: str) -> dict[str, Any]:
    badging = subprocess.check_output([aapt2, "dump", "badging", str(apk_path)], text=True, stderr=subprocess.STDOUT)
    pkg_match = re.search(r"package:\s+name='([^']+)'\s+versionCode='(\d+)'\s+versionName='([^']+)'", badging)
    if not pkg_match:
        raise RuntimeError(f"Could not parse package metadata from {apk_path}")
    min_sdk_match = re.search(r"minSdkVersion:'(\d+)'", badging) or re.search(r"sdkVersion:'(\d+)'", badging)
    min_sdk = int(min_sdk_match.group(1)) if min_sdk_match else 26

    verify_out = subprocess.check_output(
        [apksigner, "verify", "--verbose", "--print-certs", str(apk_path)],
        text=True,
        stderr=subprocess.STDOUT,
    )
    cert_match = re.search(r"Signer #1 certificate SHA-256 digest:\s*([0-9a-fA-F]{64})", verify_out)
    if not cert_match:
        raise RuntimeError(f"apksigner did not report Signer #1 SHA-256 digest for {apk_path}")

    with zipfile.ZipFile(apk_path, "r") as zf:
        abis = sorted({name.split("/")[1] for name in zf.namelist() if name.startswith("lib/") and len(name.split("/")) >= 3 and name.split("/")[1] in KNOWN_ABIS})
    abi = abis[0] if len(abis) == 1 else ("universal" if len(abis) > 1 else "universal")

    return {
        "path": apk_path,
        "packageId": pkg_match.group(1),
        "versionCode": int(pkg_match.group(2)),
        "versionName": pkg_match.group(3),
        "minSdk": min_sdk,
        "signerCertSha256": cert_match.group(1).lower(),
        "abi": abi,
        "size": apk_path.stat().st_size,
        "sha256": sha256_file(apk_path),
    }


def ensure_hdiffpatch_tools(tool_dir: Path, explicit_hdiffz: str | None, explicit_hpatchz: str | None) -> tuple[str, str]:
    if explicit_hdiffz and explicit_hpatchz:
        return explicit_hdiffz, explicit_hpatchz
    sys_key = (platform.system(), platform.machine())
    if sys_key not in HDIFFPATCH_ARCHIVES:
        raise RuntimeError(f"Unsupported host platform for pinned HDiffPatch download: {sys_key}")
    url, expected_sha, rel_diff, rel_patch = HDIFFPATCH_ARCHIVES[sys_key]
    hdiffz_path = tool_dir / rel_diff
    hpatchz_path = tool_dir / rel_patch
    if hdiffz_path.is_file() and hpatchz_path.is_file():
        return str(hdiffz_path), str(hpatchz_path)

    tool_dir.mkdir(parents=True, exist_ok=True)
    archive_path = tool_dir / f"hdiffpatch_{HDIFFPATCH_VERSION}.zip"
    print(f"Downloading pinned HDiffPatch {HDIFFPATCH_VERSION} from {url} ...")
    urllib.request.urlretrieve(url, archive_path)
    actual_sha = sha256_file(archive_path)
    if actual_sha != expected_sha:
        archive_path.unlink(missing_ok=True)
        raise RuntimeError(f"HDiffPatch archive SHA-256 mismatch: {actual_sha} != {expected_sha}")
    with zipfile.ZipFile(archive_path, "r") as zf:
        zf.extractall(tool_dir)
    archive_path.unlink(missing_ok=True)
    if platform.system() != "Windows":
        os.chmod(hdiffz_path, 0o755)
        os.chmod(hpatchz_path, 0o755)
    return str(hdiffz_path), str(hpatchz_path)


def fetch_github_releases(repo: str, token: str | None) -> list[dict[str, Any]]:
    url = f"https://api.github.com/repos/{repo}/releases?per_page=30"
    headers = {"Accept": "application/vnd.github+json", "User-Agent": "Frame-SmartUpdate-Release"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


def download_file_verified(url: str, dest: Path, expected_sha: str | None, token: str | None) -> None:
    headers = {"User-Agent": "Frame-SmartUpdate-Release"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=180) as resp, dest.open("wb") as out:
        shutil.copyfileobj(resp, out)
    if expected_sha:
        actual = sha256_file(dest)
        if actual != expected_sha.lower():
            dest.unlink(missing_ok=True)
            raise RuntimeError(f"Downloaded historical APK SHA-256 mismatch for {dest.name}: {actual} != {expected_sha}")


def generate_and_verify_patch(
    hdiffz: str,
    hpatchz: str,
    apksigner: str,
    source_meta: dict[str, Any],
    target_meta: dict[str, Any],
    out_patch_path: Path,
    min_savings_ratio: float,
    work_dir: Path,
) -> dict[str, Any] | None:
    subprocess.run(
        [hdiffz, "-f", "-SD", "-c-zlib", str(source_meta["path"]), str(target_meta["path"]), str(out_patch_path)],
        check=True,
    )
    patch_size = out_patch_path.stat().st_size
    target_size = target_meta["size"]
    savings_ratio = 1.0 - (patch_size / float(target_size))
    if savings_ratio < min_savings_ratio:
        print(
            f"Skipping patch {out_patch_path.name}: savings {savings_ratio * 100:.2f}% < threshold {min_savings_ratio * 100:.2f}%"
        )
        out_patch_path.unlink(missing_ok=True)
        return None

    # Reconstruct target APK with bounded 2MB streaming cache and verify byte-for-byte + apksigner.
    reconstructed = work_dir / f"reconstructed-{out_patch_path.stem}.apk"
    try:
        subprocess.run(
            [hpatchz, "-f", "-s-2m", str(source_meta["path"]), str(out_patch_path), str(reconstructed)],
            check=True,
        )
        if reconstructed.stat().st_size != target_size:
            raise RuntimeError("Reconstructed APK size does not match official target APK")
        rec_sha = sha256_file(reconstructed)
        if rec_sha != target_meta["sha256"]:
            raise RuntimeError(f"Reconstructed APK SHA-256 mismatch: {rec_sha} != {target_meta['sha256']}")
        subprocess.run([apksigner, "verify", "--print-certs", str(reconstructed)], check=True, stdout=subprocess.DEVNULL)
    except Exception as exc:
        print(f"REJECTING patch {out_patch_path.name}: verification failed ({exc})", file=sys.stderr)
        out_patch_path.unlink(missing_ok=True)
        return None
    finally:
        reconstructed.unlink(missing_ok=True)

    return {
        "patchName": out_patch_path.name,
        "patchSize": patch_size,
        "patchSha256": sha256_file(out_patch_path),
        "savingsPercent": round(savings_ratio * 100.0, 2),
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate & verify Frame Smart Update release assets and manifest.")
    parser.add_argument("--tag", required=True, help="Release tag, e.g. v0.7.5")
    parser.add_argument("--apk", action="append", required=True, help="Signed target APK path (repeatable per ABI)")
    parser.add_argument("--output-dir", required=True, help="Directory to stage release assets and manifest")
    parser.add_argument("--repo", default="A67med/Frame-Mobile", help="GitHub owner/repo")
    parser.add_argument("--download-prefix", default=None, help="Override release download URL prefix")
    parser.add_argument("--variant", default="standard", help="APK flavor/variant identifier")
    parser.add_argument("--max-history", type=int, default=5, help="Max eligible historical stable releases for direct patches")
    parser.add_argument("--min-savings", type=float, default=0.30, help="Minimum fractional savings threshold (0.30 = 30%%)")
    parser.add_argument("--min-source-version", default="0.7.5", help="Oldest version capable of applying Smart Updates")
    parser.add_argument("--historical-apk-dir", default=None, help="Optional local directory of historical APKs (offline/test mode)")
    parser.add_argument("--skip-github-history", action="store_true", help="Do not query GitHub API for historical releases")
    parser.add_argument("--sdk-dir", default=None, help="Android SDK root directory")
    parser.add_argument("--hdiffz", default=None, help="Path to hdiffz binary")
    parser.add_argument("--hpatchz", default=None, help="Path to hpatchz binary")
    parser.add_argument("--keystore-props", default="keystore.properties", help="Path to keystore.properties for signing manifest")
    parser.add_argument("--no-sign", action="store_true", help="Skip signing manifest (testing only)")
    args = parser.parse_args()
    if not 0 <= args.max_history <= 5 or not 0.30 <= args.min_savings <= 1.0:
        parser.error("Use 0–5 history entries and a savings threshold of 0.30–1.00")
    if args.variant != "standard":
        parser.error("Only Standard release APKs are supported")

    target_semver = parse_semver(args.tag)
    if target_semver is None:
        raise SystemExit(f"Invalid stable release tag: {args.tag}")
    min_source_semver = parse_semver(args.min_source_version)
    if min_source_semver is None:
        raise SystemExit(f"Invalid --min-source-version: {args.min_source_version}")

    repo_root = Path(__file__).resolve().parent.parent
    official_cert, official_key = official_identity(repo_root)
    sdk_dir = detect_sdk_dir(repo_root, args.sdk_dir)
    aapt2 = find_sdk_tool("aapt2", sdk_dir)
    apksigner = find_sdk_tool("apksigner", sdk_dir)
    out_dir = Path(args.output_dir).resolve()
    out_dir.mkdir(parents=True, exist_ok=True)

    download_prefix = args.download_prefix or f"https://github.com/{args.repo}/releases/download/"
    if not download_prefix.endswith("/"):
        download_prefix += "/"

    # Step 1: Inspect and stage all target signed APKs under canonical public names.
    target_artifacts: list[dict[str, Any]] = []
    package_id: str | None = None
    target_version_name: str | None = None
    target_version_code: int | None = None
    signer_sha256: str | None = None
    min_sdk = 26

    for apk_arg in args.apk:
        apk_src = Path(apk_arg).resolve()
        if not apk_src.is_file():
            raise SystemExit(f"Target APK not found: {apk_src}")
        meta = inspect_apk(apk_src, aapt2, apksigner)
        if meta["packageId"] != "com.a67med.frame" or meta["signerCertSha256"] != official_cert:
            raise SystemExit("Target APK does not match the official Frame package and signer")
        if any(a["abi"] == meta["abi"] for a in target_artifacts):
            raise SystemExit("Duplicate target ABI")
        expected_vname = args.tag.lstrip("v")
        if meta["versionName"] != expected_vname:
            raise SystemExit(f"APK versionName '{meta['versionName']}' != tag '{expected_vname}' for {apk_src}")
        if package_id is None:
            package_id = meta["packageId"]
            target_version_name = meta["versionName"]
            target_version_code = meta["versionCode"]
            signer_sha256 = meta["signerCertSha256"]
            min_sdk = meta["minSdk"]
        else:
            if meta["packageId"] != package_id or meta["versionCode"] != target_version_code or meta["signerCertSha256"] != signer_sha256:
                raise SystemExit(f"Inconsistent APK identity/signing across target APKs: {apk_src}")

        canonical_name = f"Frame-v{target_version_name}-{meta['abi']}.apk"
        staged_apk = out_dir / canonical_name
        if apk_src != staged_apk:
            shutil.copy2(apk_src, staged_apk)
        meta["path"] = staged_apk
        meta["canonicalName"] = canonical_name
        target_artifacts.append(meta)

    assert package_id and target_version_name and target_version_code and signer_sha256

    # Step 2: Gather eligible historical source APKs (>= min_source_semver and < target_semver).
    with tempfile.TemporaryDirectory(prefix="frame-smart-update-") as tmp_str:
        work_dir = Path(tmp_str)
        historical_candidates: list[dict[str, Any]] = []

        if args.historical_apk_dir and args.max_history:
            hist_dir = Path(args.historical_apk_dir)
            for candidate_apk in sorted(hist_dir.glob("*.apk")):
                try:
                    meta = inspect_apk(candidate_apk, aapt2, apksigner)
                except Exception as exc:
                    print(f"Skipping unreadable/unsigned historical APK {candidate_apk.name}: {exc}")
                    continue
                sv = parse_semver(meta["versionName"])
                if (
                    sv is not None
                    and eligible_source(sv, min_source_semver, target_semver)
                    and meta["packageId"] == package_id
                    and meta["versionCode"] < target_version_code
                    and meta["signerCertSha256"] == signer_sha256
                ):
                    historical_candidates.append(meta)

        if not args.skip_github_history and args.max_history > 0:
            token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN")
            releases = fetch_github_releases(args.repo, token)

            eligible_releases = []
            for rel in releases:
                if rel.get("draft") or rel.get("prerelease"):
                    continue
                sv = parse_semver(rel.get("tag_name", ""))
                if sv is not None and eligible_source(sv, min_source_semver, target_semver):
                    eligible_releases.append((sv, rel))
            eligible_releases.sort(key=lambda pair: pair[0], reverse=True)
            eligible_releases = eligible_releases[: args.max_history]

            for _, rel in eligible_releases:
                rel_tag = rel["tag_name"]
                for target_meta in target_artifacts:
                    expected_name = f"Frame-v{rel_tag.lstrip('v')}-{target_meta['abi']}.apk"
                    matched_asset = next((a for a in rel.get("assets", []) if a.get("name") == expected_name), None)
                    if not matched_asset:
                        continue
                    digest = matched_asset.get("digest") or ""
                    expected_sha = digest.split(":", 1)[1] if digest.lower().startswith("sha256:") else None
                    dest = work_dir / expected_name
                    try:
                        if not expected_sha:
                            raise RuntimeError("Missing published APK digest")
                        download_file_verified(matched_asset["browser_download_url"], dest, expected_sha, None)
                        meta = inspect_apk(dest, aapt2, apksigner)
                        if (
                            meta["versionName"] == rel_tag.lstrip("v")
                            and meta["packageId"] == package_id
                            and meta["versionCode"] < target_version_code
                            and meta["signerCertSha256"] == signer_sha256
                            and meta["abi"] == target_meta["abi"]
                        ):
                            historical_candidates.append(meta)
                    except Exception as exc:
                        raise RuntimeError(f"Could not validate historical APK {expected_name}") from exc

        # Keep up to max_history distinct source versions per ABI (newest first).
        hdiffz_bin = None
        hpatchz_bin = None
        if historical_candidates:
            hdiffz_bin, hpatchz_bin = ensure_hdiffpatch_tools(work_dir / "hdiffpatch_tools", args.hdiffz, args.hpatchz)

        manifest_artifacts = []
        for target_meta in target_artifacts:
            matching_sources = [c for c in historical_candidates if c["abi"] == target_meta["abi"]]
            matching_sources.sort(key=lambda c: parse_semver(c["versionName"]) or (0, 0, 0), reverse=True)
            seen_versions = set()
            deduped_sources = []
            for src in matching_sources:
                if src["versionName"] not in seen_versions:
                    seen_versions.add(src["versionName"])
                    deduped_sources.append(src)
                if len(deduped_sources) >= args.max_history:
                    break

            patches_json = []
            for src in deduped_sources:
                assert hdiffz_bin and hpatchz_bin
                patch_name = f"Frame-v{src['versionName']}-to-v{target_version_name}-{args.variant}-{target_meta['abi']}.hdiff"
                patch_path = out_dir / patch_name
                patch_result = generate_and_verify_patch(
                    hdiffz=hdiffz_bin,
                    hpatchz=hpatchz_bin,
                    apksigner=apksigner,
                    source_meta=src,
                    target_meta=target_meta,
                    out_patch_path=patch_path,
                    min_savings_ratio=args.min_savings,
                    work_dir=work_dir,
                )
                if patch_result is None:
                    continue
                print(
                    f"Validated patch {patch_name}: {patch_result['patchSize']} bytes "
                    f"({patch_result['savingsPercent']}% smaller than {target_meta['size']} bytes)"
                )
                patches_json.append(
                    {
                        "sourceVersionName": src["versionName"],
                        "sourceVersionCode": src["versionCode"],
                        "sourceSha256": src["sha256"],
                        "sourceSize": src["size"],
                        "patchFormat": PATCH_FORMAT_NAME,
                        "patchFormatVersion": PATCH_FORMAT_VERSION,
                        "patchName": patch_result["patchName"],
                        "downloadUrl": f"{download_prefix}{args.tag}/{patch_result['patchName']}",
                        "patchSize": patch_result["patchSize"],
                        "patchSha256": patch_result["patchSha256"],
                        "targetSize": target_meta["size"],
                        "targetSha256": target_meta["sha256"],
                        "requiredTempBytes": target_meta["size"] + patch_result["patchSize"] + TEMP_STORAGE_HEADROOM_BYTES,
                        "maxMemoryBytes": MAX_PATCH_MEMORY_BYTES,
                    }
                )

            manifest_artifacts.append(
                {
                    "variant": args.variant,
                    "abi": target_meta["abi"],
                    "apkName": target_meta["canonicalName"],
                    "downloadUrl": f"{download_prefix}{args.tag}/{target_meta['canonicalName']}",
                    "size": target_meta["size"],
                    "sha256": target_meta["sha256"],
                    "patches": patches_json,
                }
            )

    manifest = {
        "schemaVersion": 1,
        "generatedAt": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "packageId": package_id,
        "targetVersionName": target_version_name,
        "targetVersionCode": target_version_code,
        "minSdk": min_sdk,
        "minimumSavingsPercent": int(round(args.min_savings * 100)),
        "signerCertSha256": signer_sha256,
        "artifacts": manifest_artifacts,
    }

    manifest_path = out_dir / "update-manifest.json"
    manifest_bytes = (json.dumps(manifest, indent=2) + "\n").encode("utf-8")
    manifest_path.write_bytes(manifest_bytes)
    print(f"Wrote {manifest_path} ({len(manifest_bytes)} bytes, {sum(len(a['patches']) for a in manifest_artifacts)} verified patch(es))")

    if not args.no_sign:
        sig_path = out_dir / "update-manifest.json.sig"
        signer_java = repo_root / "scripts" / "ManifestSigner.java"
        subprocess.run(
            [
                "java",
                str(signer_java),
                "sign",
                "--manifest",
                str(manifest_path),
                "--output",
                str(sig_path),
                "--keystore-props",
                args.keystore_props,
            ],
            check=True,
        )
        subprocess.run(
            [
                "java",
                str(signer_java),
                "verify",
                "--manifest",
                str(manifest_path),
                "--sig",
                str(sig_path),
                "--pubkey-b64",
                official_key,
            ],
            check=True,
        )

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
