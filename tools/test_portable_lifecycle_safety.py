"""Regression guards for restored standalone PC and inert legacy saved devices."""
import re
import unittest
from pathlib import Path

JAVA=Path(__file__).resolve().parents[1]/'src/main/java/ru/custommusic'

class PortableLifecycleSafety(unittest.TestCase):
    def test_new_standalone_placement_discards_copied_live_session(self):
        code=(JAVA/'ComputerEntity.java').read_text()
        method=re.search(r'void resetPlacedIdentity\([^\n]*\n',code).group()
        self.assertNotIn('if(isTower())',method,'The active standalone placement must discard copied session state too')
        for assignment in ['powered=false','presenting=false','desktopLayout=""','storageSource=""','stationPeer=null','presentationGeneration=new Object()']:
            self.assertIn(assignment,method)
    def test_removed_laptop_has_no_menu_or_local_file_ui(self):
        item=(JAVA/'PortableLaptopItem.java').read_text()
        self.assertIn('extends Item',item)
        self.assertNotIn('use(',item)
        self.assertNotIn('CustomData',item)
        for name in ('PortableLaptopMenu.java','PortableLaptopState.java','client/PortableLaptopScreen.java','client/LaptopBrowserScreen.java'):
            self.assertFalse((JAVA/name).exists(),name)
        # Bounded file helper remains generic; old private data on disk is not deleted.
        self.assertTrue((JAVA/'client/PortableNoteStore.java').is_file())
    def test_retired_tower_and_monitor_are_opaque_world_compatibility_only(self):
        entity=(JAVA/'ComputerEntity.java').read_text()
        self.assertIn('powered=!isTower()&&t.getBoolean("Powered")',entity)
        self.assertIn('if(isTower())return;',entity)
        self.assertIn('if(isTower()||!canView(p))return null;',entity)
        station=(JAVA/'StationLinks.java').read_text()
        self.assertIn('StationPeer',station)
        for operation in ('bindAdjacent(', 'monitor(', 'tower(', 'detach('):self.assertNotIn(operation,station)
        self.assertFalse((JAVA/'client/ComputerMonitorRenderer.java').exists())
        self.assertIn('return InteractionResult.PASS;', (JAVA/'ComputerMonitorBlock.java').read_text())
if __name__=='__main__':unittest.main()
