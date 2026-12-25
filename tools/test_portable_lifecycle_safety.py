"""Static ordering checks for Minecraft lifecycle paths (native tests complement these)."""
import unittest
import re
from pathlib import Path

JAVA=Path(__file__).resolve().parents[1]/'src/main/java/ru/custommusic'

class PortableLifecycleSafety(unittest.TestCase):
    def test_new_modular_placement_discards_copied_live_session(self):
        code=(JAVA/'ComputerEntity.java').read_text()
        method=re.search(r'void resetPlacedIdentity\([^\n]*\n',code).group()
        guard=re.search(r'if\(isTower\(\)\)\s*\{([^}]+)}',method)
        self.assertIsNotNone(guard,'New tower placement must explicitly reset live presentation as well as power')
        for assignment in ['powered=false','presenting=false','desktopLayout=""','storageSource=""']:
            self.assertIn(assignment,guard.group(1))
        self.assertIn('stationPeer=null',method)
        self.assertIn('presentationGeneration=new Object()',method)
    def test_failed_initial_read_never_exposes_writable_note_handle(self):
        code=(JAVA/'client/PortableLaptopScreen.java').read_text()
        guard=re.search(r'if\(notes==null\)\{([^}]+)}',code).group(1)
        self.assertNotIn('notes=new PortableNoteStore',guard,'Store handle must not be assigned before successful read')
        self.assertRegex(guard,r'\.read\(\);\s*notes=')
        self.assertIn('save.active=on&&notes!=null',code)

if __name__=='__main__':unittest.main()
