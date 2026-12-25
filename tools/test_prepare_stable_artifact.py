"""All archives in these tests are invented metadata-only fixtures, never a playable mod or media."""
from pathlib import Path
import tempfile
import subprocess
import unittest
from zipfile import ZipFile
from prepare_stable_artifact import (
    JAR_NAME, MANIFEST_NAME, CHECKSUM_NAME, REQUIRED_ENTRIES,
    prepare, verify_staged, extract_download, git_source
)
COMMIT="a"*40
TREE="b"*40
class StableArtifactTest(unittest.TestCase):
    def setUp(self):
        temp=tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root=Path(temp.name)
        self.source=self.root/'source';self.source.mkdir()
        (self.source/'gradle.properties').write_text('modVersion=1.0.0\n')
        self.jars=self.root/'build';self.jars.mkdir()
        self.output=self.root/'output'
    def fixture(self, version="1.0.0", extra=(), omit=()):
        with ZipFile(self.jars/JAR_NAME, "w") as archive:
            for name in REQUIRED_ENTRIES:
                if name in omit:continue
                data=f'[[mods]]\nmodId="custommusic"\nversion="{version}"\n' if name.endswith('.toml') else 'synthetic fixture'
                archive.writestr(name,data)
            for name in extra:archive.writestr(name,'not a real media file')
    def stage(self):
        return prepare(self.source,self.jars,self.output,COMMIT,TREE,"123", "1")
    def test_exact_stable_stage_and_download_roundtrip(self):
        self.fixture();meta=self.stage()
        self.assertEqual(meta['filename'],JAR_NAME)
        self.assertEqual(meta['build_commit'],COMMIT)
        self.assertEqual(meta['build_tree'],TREE)
        self.assertEqual(meta['size_bytes'],(self.output/JAR_NAME).stat().st_size)
        self.assertEqual(set(p.name for p in self.output.iterdir()),{JAR_NAME,MANIFEST_NAME,CHECKSUM_NAME})
        self.assertEqual(verify_staged(self.output,COMMIT,TREE),meta)
        bundle=self.root/'download.zip'
        with ZipFile(bundle,'w') as archive:
            for p in self.output.iterdir():archive.write(p,p.name)
        extracted=self.root/'downloaded'
        self.assertEqual(extract_download(bundle,extracted,COMMIT,TREE),meta)
        self.assertEqual((extracted/JAR_NAME).read_bytes(),(self.output/JAR_NAME).read_bytes())
    def test_alpha_source_rejected_even_with_stable_jar(self):
        self.fixture()
        (self.source/'gradle.properties').write_text('modVersion=1.0.0-alpha.5\n')
        with self.assertRaises(ValueError):self.stage()
        self.assertFalse(self.output.exists())
    def test_duplicate_source_version_rejected(self):
        self.fixture()
        (self.source/'gradle.properties').write_text('modVersion=1.0.0\nmodVersion=1.0.0\n')
        with self.assertRaises(ValueError):self.stage()
    def test_stale_embedded_version_rejected(self):
        self.fixture("1.0.0-alpha.5")
        with self.assertRaises(ValueError):self.stage()
    def test_missing_offline_browser_rejected(self):
        self.fixture(omit=('custommusic-offline/windows_amd64.zip.xz',))
        with self.assertRaises(ValueError):self.stage()
    def test_test_harness_and_media_rejected(self):
        for extra in ('ru/custommusic/testing/Example.class','assets/custommusic/sounds/example.mp3'):
            self.fixture(extra=(extra,))
            with self.assertRaises(ValueError):self.stage()
    def test_tampered_content_and_wrong_provenance_rejected(self):
        self.fixture();self.stage()
        with self.assertRaises(ValueError):verify_staged(self.output,"c"*40,TREE)
        with (self.output/JAR_NAME).open('ab') as stream:stream.write(b'wrong')
        with self.assertRaises(ValueError):verify_staged(self.output,COMMIT,TREE)
    def test_unrelated_zip_member_rejected(self):
        self.fixture();self.stage()
        bundle=self.root/'extra.zip'
        with ZipFile(bundle,'w') as archive:
            for p in self.output.iterdir():archive.write(p,p.name)
            archive.writestr('../unexpected.txt','not allowed')
        with self.assertRaises(ValueError):extract_download(bundle,self.root/'extracted',COMMIT,TREE)
        self.assertFalse((self.root/'unexpected.txt').exists())
    def test_output_must_be_fresh(self):
        self.fixture();self.output.mkdir()
        with self.assertRaises(FileExistsError):self.stage()
    def test_git_source_checks_actual_head_and_tracked_dirty_file(self):
        def git(*args):
            return subprocess.check_output(["git","-C",str(self.source),*args],text=True,stderr=subprocess.DEVNULL).strip()
        git("init","-q")
        git("add","gradle.properties")
        git("-c","user.name=Fixture","-c","user.email=fixture@example.invalid","commit","-qm","fixture")
        commit=git("rev-parse","HEAD")
        self.assertEqual(git_source(self.source,commit),git("rev-parse","HEAD^{tree}"))
        with self.assertRaises(ValueError):git_source(self.source,COMMIT)
        (self.source/'gradle.properties').write_text('modVersion=1.0.0-alpha.5\n')
        with self.assertRaises(ValueError):git_source(self.source,commit)
    def test_invalid_commit_rejected_before_io(self):
        self.fixture()
        with self.assertRaises(ValueError):prepare(self.source,self.jars,self.output,"../wrong",TREE,"123","1")
if __name__=='__main__':unittest.main()
