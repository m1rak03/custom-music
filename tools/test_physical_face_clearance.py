"""The real renderer paths must not discard an entire face for a thin obstruction."""
import unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]/"src/main/java/ru/custommusic"
class PhysicalFaceClearance(unittest.TestCase):
    def test_renderer_paths(self):
        for renderer,calls in (("RadioRenderer",3),("SpeakerControlsRenderer",1)):
            with self.subTest(renderer=renderer):
                source=(ROOT/"client"/(renderer+".java")).read_text()
                self.assertGreaterEqual(source.count("ExteriorPanelSpace.visible("),calls)
                self.assertNotIn("getCollisionShape(",source)
    def test_render_guard_is_loaded_and_only_rejects_a_whole_occluding_cube(self):
        source=(ROOT/"ExteriorPanelSpace.java").read_text()
        self.assertLess(source.index("hasChunkAt("),source.index("getBlockState("))
        self.assertIn("canOcclude()",source)
        self.assertIn("isCollisionShapeFullBlock(",source)
if __name__=='__main__': unittest.main()
