# SPDX-License-Identifier: AGPL-3.0-or-later
"""Release pipeline tests. They run the pinned HDiffPatch binaries and the real manifest signer.

Run from the repository root: python -m unittest discover -s scripts/tests
Needs Java on PATH; HDiffPatch is downloaded once (checksum pinned) unless FRAME_HDIFFPATCH_DIR holds it.
"""

import contextlib
import io
import json
import os
import random
import shutil
import subprocess
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import smart_update_release as release  # noqa: E402

REPO = Path(__file__).resolve().parents[2]
CERT, OFFICIAL_KEY = release.official_identity(REPO)
MB = 1024 * 1024


def fake_apk(path: Path, code: int, name: str, payload: bytes, cert: str = CERT, abi: str = "arm64-v8a", package: str = "com.a67med.frame") -> Path:
    """An APK stand-in: a real zip whose identity is stored inside, read back by fake_inspect."""
    with zipfile.ZipFile(path, "w", zipfile.ZIP_STORED) as apk:
        for entry, data in (
            ("identity.json", json.dumps({"code": code, "name": name, "cert": cert, "abi": abi, "package": package}).encode()),
            (f"lib/{abi}/libplayer.so", payload),
        ):
            apk.writestr(zipfile.ZipInfo(entry, (2020, 1, 1, 0, 0, 0)), data)
    return path


def fake_inspect(path: Path, _aapt2: str, _apksigner: str) -> dict:
    with zipfile.ZipFile(path) as apk:
        identity = json.loads(apk.read("identity.json"))
    return {
        "path": path,
        "packageId": identity["package"],
        "versionCode": identity["code"],
        "versionName": identity["name"],
        "minSdk": 26,
        "signerCertSha256": identity["cert"],
        "abi": identity["abi"],
        "size": path.stat().st_size,
        "sha256": release.sha256_file(path),
    }


class PipelineTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.shared = tempfile.TemporaryDirectory()
        tools = Path(os.environ.get("FRAME_HDIFFPATCH_DIR") or Path(cls.shared.name) / "hdiffpatch")
        cls.hdiffz, cls.hpatchz = release.ensure_hdiffpatch_tools(tools, None, None)
        randomizer = random.Random(7)
        cls.old_payload = randomizer.randbytes(MB)
        # 5% of the payload changes, so a delta is worthwhile.
        cls.new_payload = cls.old_payload[: MB // 2] + randomizer.randbytes(MB // 20) + cls.old_payload[MB // 2 :]
        cls.unrelated_payload = randomizer.randbytes(MB)

    @classmethod
    def tearDownClass(cls):
        cls.shared.cleanup()

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.dir = Path(tmp.name)
        self.history = self.dir / "history"
        self.history.mkdir()
        self.out = self.dir / "out"
        self.target = fake_apk(self.dir / "target.apk", 20, "1.2.0", self.new_payload)
        self.source = fake_apk(self.history / "source.apk", 19, "1.1.0", self.old_payload)

    def patch_result(self, source=None, savings=0.30, hdiffz=None, hpatchz=None):
        self.patch = self.dir / "update.hdiff"
        real_run = subprocess.run

        def run(command, **kwargs):
            # Stand-in APKs carry no Android signature; the byte comparison before this still runs.
            if command[0] == "apksigner":
                return subprocess.CompletedProcess(command, 0)
            tool = {"hdiffz": hdiffz, "hpatchz": hpatchz}.get(Path(command[0]).stem)
            if tool:
                return tool(command)
            return real_run(command, **{"stdout": subprocess.DEVNULL, **kwargs})

        with mock.patch.object(release.subprocess, "run", run), contextlib.redirect_stderr(io.StringIO()) as self.err:
            with contextlib.redirect_stdout(io.StringIO()):
                return release.generate_and_verify_patch(
                    self.hdiffz,
                    self.hpatchz,
                    "apksigner",
                    fake_inspect(source or self.source, "", ""),
                    fake_inspect(self.target, "", ""),
                    self.patch,
                    savings,
                    self.dir,
                )

    def run_release(self, *extra, tag="v1.2.0"):
        real_run = subprocess.run

        def run(command, **kwargs):
            if command[0] == "apksigner":
                return subprocess.CompletedProcess(command, 0)
            return real_run(command, **{"stdout": subprocess.DEVNULL, **kwargs})

        with (
            mock.patch.object(release, "inspect_apk", fake_inspect),
            mock.patch.object(release, "find_sdk_tool", lambda name, _sdk: name),
            mock.patch.object(release.subprocess, "run", run),
            contextlib.redirect_stdout(io.StringIO()),
            contextlib.redirect_stderr(io.StringIO()),
        ):
            code = release.main(
                [
                    "--tag", tag, "--apk", str(self.target), "--output-dir", str(self.out),
                    "--historical-apk-dir", str(self.history), "--skip-github-history", "--no-sign",
                    "--hdiffz", self.hdiffz, "--hpatchz", self.hpatchz, *extra,
                ]
            )
        self.assertEqual(0, code)
        return json.loads((self.out / "update-manifest.json").read_bytes())

    def reconstruct(self, source: Path, patch: Path) -> tuple[int, Path]:
        rebuilt = self.dir / "rebuilt.apk"
        rebuilt.unlink(missing_ok=True)
        done = subprocess.run([self.hpatchz, "-f", "-s-2m", str(source), str(patch), str(rebuilt)], capture_output=True)
        return done.returncode, rebuilt

    # --- Delta generation and reconstruction ---

    def test_patch_reconstructs_the_target_byte_for_byte(self):
        result = self.patch_result()
        self.assertIsNotNone(result)
        self.assertLessEqual(result["patchSize"], self.target.stat().st_size * 0.7)
        self.assertEqual(release.sha256_file(self.patch), result["patchSha256"])
        code, rebuilt = self.reconstruct(self.source, self.patch)
        self.assertEqual(0, code)
        self.assertEqual(self.target.read_bytes(), rebuilt.read_bytes())

    def test_corrupt_truncated_or_mismatched_patches_never_yield_the_target(self):
        self.patch_result()
        good = self.patch.read_bytes()
        flipped = bytearray(good)
        flipped[len(good) // 2] ^= 0xFF
        broken = self.dir / "broken.hdiff"
        cases = {"corrupt": bytes(flipped), "truncated": good[: len(good) // 2], "empty": b""}
        for name, data in cases.items():
            with self.subTest(name):
                broken.write_bytes(data)
                code, rebuilt = self.reconstruct(self.source, broken)
                same = rebuilt.is_file() and rebuilt.read_bytes() == self.target.read_bytes()
                self.assertTrue(code != 0 or not same)
        with self.subTest("other source"):
            other = fake_apk(self.dir / "other.apk", 18, "1.0.0", self.unrelated_payload)
            code, rebuilt = self.reconstruct(other, self.patch)
            self.assertFalse(code == 0 and rebuilt.read_bytes() == self.target.read_bytes())

    def test_a_failing_generator_or_reconstruction_drops_the_patch(self):
        def fail(command):
            raise subprocess.CalledProcessError(1, command)

        def wrong_bytes(command):
            Path(command[-1]).write_bytes(b"\0" * self.target.stat().st_size)

        def garbage(command):
            Path(command[-1]).write_bytes(b"not a patch")

        def short(command):
            Path(command[-1]).write_bytes(b"short")

        for name, tools in {
            "generation fails": {"hdiffz": fail},
            "unreadable patch": {"hdiffz": garbage},
            "reconstruction fails": {"hpatchz": fail},
            "checksum differs": {"hpatchz": wrong_bytes},
            "size differs": {"hpatchz": short},
        }.items():
            with self.subTest(name):
                self.assertIsNone(self.patch_result(**tools))
                self.assertFalse(self.patch.exists())
                self.assertIn("REJECTING", self.err.getvalue())
                self.assertEqual([], list(self.dir.glob("reconstructed-*")))

    # --- Publication decision ---

    def test_savings_rule_is_exact_at_seventy_percent(self):
        for full in (10, 100, 1_000, 60_000_010, 73_456_780, 99_999_990):
            limit = full * 7 // 10
            self.assertTrue(release.meets_savings_rule(limit, full, 0.30), full)
            self.assertFalse(release.meets_savings_rule(limit + 1, full, 0.30), full)
        self.assertFalse(release.meets_savings_rule(0, 100, 0.30))

    def test_a_large_delta_is_not_published(self):
        unrelated = fake_apk(self.dir / "unrelated.apk", 18, "1.0.0", self.unrelated_payload)
        self.assertIsNone(self.patch_result(source=unrelated))
        self.assertFalse(self.patch.exists())

    def test_release_lists_only_verified_patches_and_always_the_full_apk(self):
        fake_apk(self.history / "unrelated.apk", 18, "1.0.0", self.unrelated_payload)
        manifest = self.run_release()
        artifact = manifest["artifacts"][0]
        self.assertEqual(["1.1.0"], [p["sourceVersionName"] for p in artifact["patches"]])
        self.assertEqual("Frame-v1.2.0-arm64-v8a.apk", artifact["apkName"])
        self.assertEqual(self.target.read_bytes(), (self.out / artifact["apkName"]).read_bytes())
        self.assertEqual(
            {artifact["apkName"], artifact["patches"][0]["patchName"], "update-manifest.json"},
            {p.name for p in self.out.iterdir()},
        )
        patch = artifact["patches"][0]
        self.assertEqual(release.sha256_file(self.source), patch["sourceSha256"])
        self.assertEqual(self.source.stat().st_size, patch["sourceSize"])
        self.assertEqual(artifact["sha256"], patch["targetSha256"])

    def test_incompatible_sources_are_ignored_and_the_full_apk_still_ships(self):
        self.source.unlink()
        for number, (code, name, options) in enumerate(
            [
                (7, "0.7.4", {}),  # cannot apply patches
                (8, "0.7.5", {}),  # full APK only by policy
                (20, "1.1.1", {}),  # not older than the target
                (19, "1.3.0", {}),  # newer version name
                (19, "1.1.0-beta", {}),
                (19, "1.1.0", {"cert": "0" * 64}),
                (19, "1.1.0", {"abi": "x86_64"}),
                (19, "1.1.0", {"package": "com.example.other"}),
            ]
        ):
            fake_apk(self.history / f"{number}.apk", code, name, self.old_payload, **options)
        (self.history / "broken.apk").write_bytes(b"not an apk")
        manifest = self.run_release()
        self.assertEqual([], manifest["artifacts"][0]["patches"])
        self.assertTrue((self.out / "Frame-v1.2.0-arm64-v8a.apk").is_file())

    def test_wrong_target_identity_stops_the_release(self):
        for name, options, tag in (
            ("signer", {"cert": "0" * 64}, "v1.2.0"),
            ("package", {"package": "com.example.other"}, "v1.2.0"),
            ("version", {}, "v1.2.1"),
        ):
            with self.subTest(name):
                fake_apk(self.target, 20, "1.2.0", self.new_payload, **options)
                with self.assertRaises(SystemExit):
                    self.run_release(tag=tag)
                self.assertFalse((self.out / "update-manifest.json").exists())

    def test_missing_target_stops_the_release(self):
        self.target.unlink()
        with self.assertRaises(SystemExit):
            self.run_release()

    # --- Staging ---

    def test_files_from_an_earlier_run_stop_the_release(self):
        self.out.mkdir()
        stale = self.out / "Frame-v1.0.0-to-v1.1.0-standard-arm64-v8a.hdiff"
        stale.write_bytes(b"old")
        with self.assertRaisesRegex(SystemExit, "not empty"):
            self.run_release()
        self.assertEqual(b"old", stale.read_bytes())

    def test_staged_files_must_match_the_manifest(self):
        manifest = self.run_release()
        release.verify_staged_release(self.out, manifest, 0.30)
        artifact = manifest["artifacts"][0]
        patch = self.out / artifact["patches"][0]["patchName"]
        original = patch.read_bytes()

        patch.write_bytes(original[:-1] + bytes([original[-1] ^ 1]))
        with self.assertRaisesRegex(RuntimeError, "changed"):
            release.verify_staged_release(self.out, manifest, 0.30)
        patch.unlink()
        with self.assertRaisesRegex(RuntimeError, "differ"):
            release.verify_staged_release(self.out, manifest, 0.30)
        patch.write_bytes(original)
        (self.out / "extra.hdiff").write_bytes(b"x")
        with self.assertRaisesRegex(RuntimeError, "differ"):
            release.verify_staged_release(self.out, manifest, 0.30)
        (self.out / "extra.hdiff").unlink()
        with self.assertRaisesRegex(RuntimeError, "too large"):
            release.verify_staged_release(self.out, manifest, 0.99)
        artifact["patches"][0]["sourceVersionCode"] = manifest["targetVersionCode"]
        with self.assertRaisesRegex(RuntimeError, "upgrade"):
            release.verify_staged_release(self.out, manifest, 0.30)

    def test_downloads_with_the_wrong_checksum_are_deleted(self):
        source = self.dir / "asset.bin"
        source.write_bytes(b"asset")
        dest = self.dir / "download.bin"
        with self.assertRaisesRegex(RuntimeError, "mismatch"):
            release.download_file_verified(source.as_uri(), dest, "0" * 64, None)
        self.assertFalse(dest.exists())
        release.download_file_verified(source.as_uri(), dest, release.sha256_file(source), None)
        self.assertEqual(b"asset", dest.read_bytes())


@unittest.skipUnless(shutil.which("java") and shutil.which("keytool"), "needs a JDK")
class ManifestSignatureTest(unittest.TestCase):
    """Uses a throwaway key; the official key never takes part in tests."""

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.dir = Path(tmp.name)
        self.env = {k: v for k, v in os.environ.items() if not k.startswith("FRAME_KEY")}
        self.env |= {
            "FRAME_KEYSTORE_PATH": str(self.dir / "test.jks"),
            "FRAME_KEYSTORE_PASSWORD": "test-only",
            "FRAME_KEY_ALIAS": "test",
            "FRAME_KEY_PASSWORD": "test-only",
        }
        subprocess.run(
            [
                "keytool", "-genkeypair", "-keystore", self.env["FRAME_KEYSTORE_PATH"], "-storepass", "test-only",
                "-keypass", "test-only", "-alias", "test", "-keyalg", "RSA", "-keysize", "2048", "-dname", "CN=Test",
            ],
            check=True,
            capture_output=True,
        )
        self.manifest = self.dir / "update-manifest.json"
        self.manifest.write_text('{"schemaVersion": 1}\n')
        self.signature = self.dir / "update-manifest.json.sig"

    def signer(self, command, *options):
        return subprocess.run(
            [
                "java", str(REPO / "scripts/ManifestSigner.java"), command,
                "--keystore-props", str(self.dir / "none"), "--manifest", str(self.manifest), *options,
            ],
            env=self.env,
            capture_output=True,
            text=True,
        ).returncode

    def test_signature_covers_the_manifest_and_the_key(self):
        self.assertEqual(0, self.signer("sign", "--output", str(self.signature)))
        verify = ("verify", "--sig", str(self.signature))
        self.assertEqual(0, self.signer(*verify))
        self.assertNotEqual(0, self.signer(*verify, "--pubkey-b64", OFFICIAL_KEY), "test key passed as official")
        self.manifest.write_text('{"schemaVersion": 1, "changed": true}\n')
        self.assertNotEqual(0, self.signer(*verify), "changed manifest passed")


if __name__ == "__main__":
    unittest.main()
