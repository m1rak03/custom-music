"""Compatibility/retirement invariants: old IDs and models survive but cannot signal functionality."""
import unittest,json
from pathlib import Path
root=Path(__file__).resolve().parents[1]
assets=root/'src/main/resources/assets/custommusic'
java=root/'src/main/java/ru/custommusic'
class RetiredPanels(unittest.TestCase):
 def test_static_old_model_and_eight_state_keys_preserved_without_live_indicator(self):
  read=lambda name:json.loads((assets/name).read_text())
  self.assertEqual(read('models/block/schedule_controller.json'),read('models/item/schedule_controller.json'))
  variants=read('blockstates/schedule_controller.json')['variants'];self.assertEqual(8,len(variants))
  for facing,angle in [('south',0),('west',90),('north',180),('east',270)]:
   for armed in (False,True):
    v=variants['armed='+str(armed).lower()+',facing='+facing];self.assertEqual(angle,v.get('y',0))
    self.assertEqual('custommusic:block/schedule_controller',v['model'])
 def test_all_legacy_lamp_states_use_unlit_asset(self):
  v=json.loads((assets/'blockstates/cinema_light.json').read_text())['variants']
  for closed in ('false','true'):
   for power in range(16):
    state={'power':str(power),'shutter_closed':closed}
    matches=[e['model'] for key,e in v.items() if all(state[k]==value for k,value in (part.split('=') for part in key.split(',')))]
    self.assertEqual(['custommusic:block/cinema_light_off'],matches)
  item=json.loads((assets/'models/item/cinema_light.json').read_text())
  self.assertEqual('custommusic:block/cinema_light_off',item['parent'])
 def test_opaque_legacy_data_and_no_active_gui_ticker_or_renderer(self):
  src=(java/'ScheduleControllerEntity.java').read_text()
  self.assertIn('getUpdateTag(HolderLookup.Provider lookup){return new CompoundTag();}',src)
  for forbidden in ('PocketRemoteControl','getPlayerList','MenuProvider','createMenu','configure(','blockEvent(','schedule.take('):
   self.assertNotIn(forbidden,src)
  block=(java/'ScheduleControllerBlock.java').read_text()
  self.assertIn('return InteractionResult.PASS;',block)
  self.assertIn('BlockEntityType<T> type){return null;}',block)
  for name in ('ScheduleControllerMenu.java','DailyEquipmentSchedule.java','SchedulePanelGeometry.java','client/ScheduleControllerScreen.java','client/SchedulePanelRenderer.java'):
   self.assertFalse((java/name).exists(),name)
  self.assertNotIn('SCHEDULE_MENU',(java/'client/ClientSetup.java').read_text())
 def test_retired_lamp_has_no_redstone_or_interaction(self):
  src=(java/'CinemaLightBlock.java').read_text()
  self.assertIn('emission(BlockState ignored){return 0;}',src)
  self.assertIn('return InteractionResult.PASS;',src)
  self.assertNotIn('neighborChanged(',src)
  self.assertNotIn('getBestNeighborSignal(',src)
if __name__=='__main__':unittest.main()
