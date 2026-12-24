"""Exercise the public artifact-check CLI without packaging Minecraft or any media."""
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
import warnings
from zipfile import ZipFile

CHECKER = Path(__file__).with_name('check_mod_version.py')
PROPERTIES = CHECKER.resolve().parents[1] / 'gradle.properties'
DEFAULT = next(line.partition('=')[2].strip() for line in PROPERTIES.read_text().splitlines()
               if line.startswith('modVersion='))
OTHER = '0.0.0-alpha.2' if DEFAULT != '0.0.0-alpha.2' else '0.0.0-alpha.3'


class ModVersionTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.directory = Path(tmp.name)

    def jar(self, filename_version, embedded, modid='custommusic', duplicate=False):
        jar = self.directory / f'custommusic-1.21.1-{filename_version}.jar'
        toml = f'[[mods]]\nmodId="{modid}"\nversion="{embedded}"\n'
        with ZipFile(jar, 'w') as archive:
            archive.writestr('META-INF/neoforge.mods.toml', toml)
            if duplicate:
                with warnings.catch_warnings():
                    warnings.simplefilter('ignore', UserWarning)
                    archive.writestr('META-INF/neoforge.mods.toml', toml)

    def invoke(self, *extra):
        return subprocess.run([sys.executable, '-B', str(CHECKER), '--dir',
                               str(self.directory), *extra], capture_output=True, text=True)

    def test_default_reads_committed_version(self):
        self.jar(DEFAULT, DEFAULT)
        result = self.invoke()
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn(f'contains custommusic {DEFAULT}', result.stdout)

    def test_explicit_override_checks_that_exact_file(self):
        self.jar(OTHER, OTHER)
        result = self.invoke('--version', OTHER)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn(f'contains custommusic {OTHER}', result.stdout)

    def test_stale_filename_fails(self):
        self.jar(OTHER, DEFAULT)
        self.assertNotEqual(self.invoke().returncode, 0)

    def test_stale_metadata_fails(self):
        self.jar(DEFAULT, OTHER)
        self.assertNotEqual(self.invoke().returncode, 0)

    def test_wrong_mod_fails(self):
        self.jar(DEFAULT, DEFAULT, modid='custommusic_smoke')
        self.assertNotEqual(self.invoke().returncode, 0)

    def test_duplicate_descriptor_fails(self):
        self.jar(DEFAULT, DEFAULT, duplicate=True)
        self.assertNotEqual(self.invoke().returncode, 0)

    def test_invalid_expected_version_fails_before_file_lookup(self):
        result = self.invoke('--version', '../1.0.0')
        self.assertNotEqual(result.returncode, 0)
        self.assertIn('Unexpected mod version', result.stderr)


if __name__ == '__main__':
    unittest.main()
