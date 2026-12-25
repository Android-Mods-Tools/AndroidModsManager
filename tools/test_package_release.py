"""実際の署名鍵やビルドを使わずに配布時の検査を確認する。"""
from pathlib import Path
from tempfile import TemporaryDirectory
from types import SimpleNamespace
from unittest import TestCase
from unittest.mock import patch
import zipfile

import package_release as release


class DistributionChecks(TestCase):
    signature = release.CERTIFICATE + "\nVerified using v1 scheme (JAR signing): false\n"

    def test_requires_pinned_certificate_and_explicit_v1_result(self):
        release.verify_distribution_signature(self.signature, {"classes.dex"})
        for invalid in (release.CERTIFICATE, self.signature.replace("false", "true"),
                        self.signature.replace(release.CERTIFICATE, "other")):
            with self.assertRaises(RuntimeError):
                release.verify_distribution_signature(invalid, set())

    def test_rejects_all_v1_entries(self):
        for entry in ("MANIFEST.MF", "CERT.SF", "CERT.RSA", "CERT.DSA", "CERT.EC", "other.sf"):
            with self.subTest(entry=entry), self.assertRaises(RuntimeError):
                release.verify_distribution_signature(self.signature, {"META-INF/" + entry})

    def test_unsigned_structure_and_signed_only_checks(self):
        badging = "name='dev.ryuya.androidmods' minSdkVersion:'35' targetSdkVersion:'37'"
        catalog = (release.ROOT / "catalog/apps.json").read_bytes()
        with TemporaryDirectory() as folder, patch.object(release, "run", return_value=SimpleNamespace(stdout=badging)):
            tools = Path(folder)
            apk = tools / "fixture.apk"

            def write(body, entry):
                with zipfile.ZipFile(apk, "w") as archive:
                    archive.writestr("assets/catalog.json", body)
                    archive.writestr(entry, b"")

            write(catalog, "META-INF/MANIFEST.MF")
            release.validate(apk, tools)
            with self.assertRaises(RuntimeError):
                release.validate(apk, tools, signature=self.signature)
            for body, name in [(b"{}", "classes.dex"), (catalog, "META-INF/xposed/java_init.list")]:
                write(body, name)
                for signature in (None, self.signature):
                    with self.assertRaises(RuntimeError):
                        release.validate(apk, tools, signature=signature)
