import unittest
import check_engineering_components as c
from integrate_engineering_components import BEFORE,AFTER
class MaterialsTests(unittest.TestCase):
 def test_all_shipped_materials_and_old_recipes(self):
  r=c.audit();self.assertEqual((r['materials'],r['legacy'],r['alternates']),(30,52,8))
  self.assertEqual(r['activeAlternates'],7)
  self.assertEqual({k:sum(v) for k,v in r['materialBatches'].items()},{'False':93,'True':95})
  self.assertTrue(all(len(v)==38 for v in r['costs'].values()))
 def test_postmerge_only_new_devices_and_slot_limits(self):
  self.assertFalse(set(BEFORE)&set(c.CONTRACT['baselineSha256']))
  self.assertEqual(BEFORE.keys(),AFTER.keys())
  self.assertTrue(all(1<=len(v)<=6 for v in AFTER.values()))
if __name__=='__main__':unittest.main()
