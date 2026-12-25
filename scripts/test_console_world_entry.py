"""Guard the NeoForge entrypoint; GameConsoleGameTests exercises actual server dispatch."""
from pathlib import Path
import json
import unittest
ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/'src/main/java/ru/custommusic'
class ConsoleWorldEntry(unittest.TestCase):
 def test_normal_use_runs_before_display_fallback(self):
  item=(JAVA/'GamePadItem.java').read_text()
  self.assertIn('onItemUseFirst(ItemStack stack,UseOnContext ctx)',item)
  entry=item.partition('onItemUseFirst(ItemStack stack,UseOnContext ctx)')[2].partition('/** Owner gives')[0]
  self.assertNotIn('p==null||!p.isShiftKeyDown()',entry)
  self.assertIn('instanceof DisplayBlock',entry)
  self.assertIn('instanceof ComputerMonitorBlock',entry)
 def test_console_gives_first_step_with_empty_hand(self):
  block=(JAVA/'GameConsoleBlock.java').read_text()
  self.assertIn('useWithoutItem(',block)
  self.assertIn('console.custommusic.setup_pad',block)
 def test_front_led_tracks_actual_console_session_in_all_facings(self):
  assets=ROOT/'src/main/resources/assets/custommusic'
  for name in ('aurora_console','ember_console'):
   variants=json.loads((assets/f'blockstates/{name}.json').read_text())['variants']
   for direction in ('north','east','south','west'):
    off=variants[f'facing={direction},lit=false'];on=variants[f'facing={direction},lit=true']
    self.assertNotEqual(off['model'],on['model'])
    self.assertEqual(off.get('y',0),on.get('y',0))
    model=json.loads((assets/f'models/block/{name}_idle.json').read_text())
    self.assertIn('led',model['textures']);self.assertEqual('custommusic:block/'+name,model['parent'])
 def test_competing_display_claim_checked_before_release(self):
  interface=(JAVA/'ConsoleDisplayPort.java').read_text()
  self.assertIn('boolean canClaimConsole(GameConsoleEntity console)',interface)
  c=(JAVA/'GameConsoleEntity.java').read_text()
  bind=c.partition('public boolean bind(')[2].partition('public boolean start(')[0]
  self.assertIn('!d.canClaimConsole(this)',bind)
  self.assertLess(bind.index('!d.canClaimConsole(this)'),bind.index('release();'))
  for name in ('DisplayEntity.java','ComputerMonitorEntity.java'):
   port=(JAVA/name).read_text()
   self.assertIn('boolean canClaimConsole(GameConsoleEntity c)',port)
   claim=port.partition('boolean claimConsole(')[2].partition('void releaseConsole(')[0]
   self.assertIn('!canClaimConsole(c)',claim)
 def test_tv_view_keeps_same_menu_and_unobstructed_world(self):
  ui=(JAVA/'client/GameConsoleScreen.java').read_text()
  self.assertIn('GLFW.GLFW_KEY_F8',ui)
  self.assertIn('if(!tvView){super.renderPanel(',ui)
  self.assertIn('if(tvView)return true;',ui)
  self.assertIn('GameConsoleNetwork.send(menu,sequence++,mask)',ui)
 def test_all_languages_give_distinct_actionable_steps(self):
  keys=('setup_pad','setup_display','setup_near','setup_unavailable')
  for f in (ROOT/'src/main/resources/assets/custommusic/lang').glob('*.json'):
   d=json.loads(f.read_text());messages=[d.get('console.custommusic.'+k,'').strip() for k in keys]
   self.assertNotIn('',messages,f.name);self.assertEqual(len(set(messages)),len(keys),f.name)
if __name__=='__main__':unittest.main()
