"""Regression: asset generators do not emit or own crafting recipes.

This intentionally inspects PowerShell source instead of running System.Drawing
or writing files into the resource tree. Catch literal resource paths, including
interpolated filenames, and the engineering payload used by the old generators.
"""
from pathlib import Path
import re
import unittest


ART = Path(__file__).resolve().parents[1] / "art"
RECIPE_OUTPUT = re.compile(r"""(?:^|['"/\\])recipes?(?:['"/\\]|$)|['"]custommusic:engineering['"]""", re.I)


class ArtRecipeOwnershipTests(unittest.TestCase):
    def test_no_recipe_paths_or_engineering_payloads(self):
        generators = sorted(ART.rglob("*.ps1"))
        self.assertTrue(generators, "no art generators found")
        for script in generators:
            for number, line in enumerate(script.read_text(encoding="utf-8-sig").splitlines(), start=1):
                if line.lstrip().startswith("#"):
                    continue
                with self.subTest(script=script.name, line=number):
                    self.assertIsNone(RECIPE_OUTPUT.search(line), "art scripts must not emit crafting recipes")


if __name__ == "__main__":
    unittest.main()
