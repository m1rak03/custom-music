import unittest,json
from pathlib import Path
root=Path(__file__).resolve().parents[1]
assets=root/'src/main/resources/assets/custommusic'
class SchedulePanel(unittest.TestCase):
 def test_old_art_is_retained_on_item_but_not_drawn_over_moving_hands(self):
  read=lambda name:json.loads((assets/name).read_text())
  self.assertFalse(any(el['faces']['up']['texture']=='#hands' for el in read('models/block/schedule_controller.json')['elements']))
  self.assertTrue(any(el['faces']['up']['texture']=='#hands' for el in read('models/item/schedule_controller.json')['elements']))
 def test_all_clock_facings_have_the_same_armed_indicator(self):
  variants=json.loads((assets/'blockstates/schedule_controller.json').read_text())['variants']
  for facing,angle in [('south',0),('west',90),('north',180),('east',270)]:
   for armed in (False,True):
    v=variants['armed='+str(armed).lower()+',facing='+facing];self.assertEqual(angle,v.get('y',0))
    self.assertEqual('custommusic:block/schedule_controller'+('_on' if armed else ''),v['model'])
 def test_no_private_configuration_in_visual_updates(self):
  src=(root/'src/main/java/ru/custommusic/ScheduleControllerEntity.java').read_text()
  self.assertIn('getUpdateTag(HolderLookup.Provider lookup){return new CompoundTag();}',src)
  self.assertIn('blockEvent(',src)
  ren=(root/'src/main/java/ru/custommusic/client/SchedulePanelRenderer.java').read_text()
  self.assertIn('level.getDayTime()',ren);self.assertIn('ScheduleControllerBlock.ARMED',ren)
  self.assertIn('CustomMusic.SCHEDULE_ENTITY.get()',ren)
if __name__=='__main__':unittest.main()
