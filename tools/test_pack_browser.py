"""Offline synthetic regression tests; never fetch or execute Chromium binaries."""
import hashlib
import io
import lzma
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
import warnings
import zipfile

from pack_browser import pack


class PackBrowserTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.src = self.root / "windows_amd64.zip"
        self.dst = self.root / "packed.zip.xz"
        self.manifest = self.src.with_suffix(".manifest")
        self.files = {"libcef.dll": b"synthetic cef", "jcef.dll": b"synthetic jcef",
                      "jcef_helper.exe": b"synthetic helper", "locales/en-US.pak": b"synthetic locale"}
        self.write_manifest(list(self.files.items()))

    def write_manifest(self, entries):
        self.manifest.write_text("# synthetic fixture\n" + "".join(
            f"{hashlib.sha256(data).hexdigest()}\t{len(data)}\t{name}\n" for name, data in entries), encoding="ascii")

    def write_archive(self, entries):
        with zipfile.ZipFile(self.src, "w", compression=zipfile.ZIP_DEFLATED) as z:
            for name, data in entries:
                z.writestr(name, data)

    def test_roundtrip_preserves_every_entry(self):
        self.write_archive(list(self.files.items()))
        pack(self.src, self.dst, self.manifest)
        with lzma.open(self.dst, "rb") as f, zipfile.ZipFile(io.BytesIO(f.read())) as z:
            self.assertEqual(z.namelist(), list(self.files))
            self.assertIsNone(z.testzip())
            self.assertTrue(all(i.compress_type == zipfile.ZIP_STORED for i in z.infolist()))
            self.assertEqual({name: z.read(name) for name in z.namelist()}, self.files)

    def test_hash_mismatch_does_not_replace_old_destination(self):
        changed = dict(self.files)
        changed["jcef.dll"] = b"!" * len(self.files["jcef.dll"])
        self.write_archive(list(changed.items()))
        self.dst.write_bytes(b"old complete archive")
        with self.assertRaisesRegex(ValueError, "integrity check failed"):
            pack(self.src, self.dst, self.manifest)
        self.assertEqual(self.dst.read_bytes(), b"old complete archive")
        self.assertEqual(list(self.root.glob("*.tmp")), [])

    def test_missing_extra_or_size_invalid_members_are_rejected(self):
        entries = list(self.files.items())
        cases = [
            (entries[:-1], "Incomplete browser archive"),
            (entries + [("unexpected.dll", b"x")], "unlisted"),
            ([item if item[0] != "jcef.dll" else ("jcef.dll", b"x") for item in entries], "size mismatch"),
            (entries + [("../outside.dll", b"x")], "unlisted"),
        ]
        for data, error in cases:
            with self.subTest(error=error):
                self.write_archive(data)
                with self.assertRaisesRegex(ValueError, error):
                    pack(self.src, self.dst, self.manifest)
                self.assertFalse(self.dst.exists())

    def test_duplicate_archive_entry_is_rejected(self):
        with warnings.catch_warnings():
            warnings.simplefilter("ignore", UserWarning)
            self.write_archive(list(self.files.items()) + [("jcef.dll", self.files["jcef.dll"])])
        with self.assertRaisesRegex(ValueError, "duplicate"):
            pack(self.src, self.dst, self.manifest)

    def test_invalid_or_duplicate_manifest_is_rejected(self):
        entries = list(self.files.items())
        for data in [entries[:-2], entries + [("JCEF.DLL", b"x")], entries + [("../outside.dll", b"x")]]:
            with self.subTest(data=data):
                self.write_manifest(data)
                self.write_archive(entries)
                with self.assertRaises(ValueError):
                    pack(self.src, self.dst, self.manifest)

    def test_lfs_pointer_has_actionable_diagnostic(self):
        self.src.write_text("version https://git-lfs.github.com/spec/v1\noid sha256:" + "0" * 64 + "\nsize 124342132\n")
        script = Path(__file__).with_name("pack_browser.py")
        result = subprocess.run([sys.executable, "-B", str(script), str(self.src), str(self.dst)],
                                capture_output=True, text=True)
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("git lfs pull", result.stderr)
        self.assertFalse(self.dst.exists())


if __name__ == "__main__":
    unittest.main(verbosity=2)
