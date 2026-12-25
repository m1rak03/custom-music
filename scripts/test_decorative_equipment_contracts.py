"""Compatibility and retirement checks for former active equipment (no game/decoder execution)."""
import json
import pathlib
import re
import sys
import unittest

ROOT=pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'tools'))
import check_recipe_balance as balance
J=ROOT/'src/main/java/ru/custommusic'
R=ROOT/'src/main/resources'
A=R/'assets/custommusic'
def text(p):return (J/p).read_text(encoding='utf-8')
def data(p):return json.loads(p.read_text(encoding='utf-8'))


class EquipmentRetirement(unittest.TestCase):
 def test_creative_and_authoritative_crafting_share_one_exact_filter(self):
  registry=text('CustomMusic.java');menu=text('EngineeringMenu.java')
  predicate=re.search(r'boolean retiredCatalogueItem\(Item item\)\s*\{\s*return ([^;]+);}',registry)[1]
  terms=set(re.sub(r'\s+','',predicate).split('||'))
  self.assertEqual(terms,{'item==TRANSMITTER_ITEM.get()', 'item==WIRELESS_RECEIVER_ITEM.get()',
                         'item==COMPUTER_TOWER_ITEM.get()', 'item==COMPUTER_MONITOR_ITEM.get()', 'item==LAPTOP.get()',
                         'item==CINEMA_LIGHT_ITEM.get()', 'item==SCHEDULE_CONTROLLER_ITEM.get()',
                         'item==EQUIPMENT.get(AudioEquipment.DJ).get().asItem()'})
  self.assertIn('icon(()->newItemStack(COMPUTER_ITEM.get()))',re.sub(r'\s+','',registry))
  self.assertIn('if(!retiredCatalogueItem(item.get()))out.accept(item.get())',registry)
  self.assertIn('return !CustomMusic.retiredCatalogueItem(recipe.result().getItem())',menu)
  self.assertIn('.filter(h->activeRecipe(h.value()))',menu)
  self.assertIn('r==original.value()&&activeRecipe(r)',menu)
  self.assertIn('result.isEmpty()||CustomMusic.retiredCatalogueItem(result.getItem())',menu)
  self.assertLess(menu.index('retiredCatalogueItem(result.getItem())'), menu.index('recipe.consumption(stacks)'))
  self.assertRegex(registry,r'BLOCKS\.register\("wireless_transmitter"')
  self.assertRegex(registry,r'BLOCKS\.register\("wireless_receiver"')
  self.assertIn('ENTITIES.register("wireless"',registry)

 def test_retired_device_runtime_surfaces_are_gone(self):
  gone={'GamePadItem','GameConsoleMenu','GameConsoleNetwork','GameConsoleScreen','GameConsoleDisplay','ConsoleDisplayPort',
        'WirelessMenu','WirelessScreen','LegacyWirelessScreen','WirelessDiscoveryNetwork','WirelessTransmitterIndex',
        'WirelessSignalCodec','HeadphonePairings','WirelessHeadsetRouting','HeadphoneBluetoothScreen',
        'HeadphonesClient','HeadphonesScreen','HeadphoneProfiles','HeadphoneProfileScreen',
        'HeadphoneSleepTimer','HeadphoneTimerScreen','WirelessHeadsetSound',
        'PortablePlayerClient','PortablePlayerNetwork','PortablePlayerSound','PortablePlayerSessions','PortablePlayerPolicy',
        'PortableTrackIndex','PortableAudioPipe','PortableFileChoice'}
  self.assertFalse(list((J/'console').glob('*.java')))
  refs=re.compile(r'\b(?:'+'|'.join(sorted(gone))+r')\b')
  for f in J.rglob('*.java'):
   if 'testing' in f.parts:continue
   self.assertNotIn(f.stem,gone)
   self.assertIsNone(refs.search(f.read_text(encoding='utf-8')),msg=str(f.relative_to(J)))
  for token in ('GAME_CONSOLE_MENU','WIRELESS_MENU'):
   self.assertNotIn(token,text('CustomMusic.java'))
   self.assertNotIn(token,text('client/ClientSetup.java'))
  for f in ('GameConsoleBlock.java','GameConsoleEntity.java','WirelessBlock.java','WirelessEntity.java'):
   self.assertTrue((J/f).is_file(),'old world block/entity retained: '+f)

 def test_wired_media_and_audio_are_not_removed_with_wireless(self):
  audio=text('network/AudioNetworks.java');media=text('network/MediaNetworks.java')
  for source,name in ((audio,'AudioCableBlock'),(media,'MediaCableBlock')):
   self.assertIn(name,source)
   self.assertIn('CableGraph.Kind.CABLE',source)
   self.assertIn('CableGraph.Kind.SPEAKER',source)
   self.assertNotIn('WirelessBlock',source)
   self.assertNotIn('WirelessEntity',source)
  for token in ('CustomMusic.COMPUTER.get()','ProjectorBlock','DisplayBlock','SpeakerBlock'):
   self.assertIn(token,media)
  self.assertIn('CustomMusic.COMPUTER.get()',audio)
  self.assertTrue((J/'ComputerEntity.java').is_file())
  for name in ('computer_tower','computer_monitor','portable_laptop'):
   self.assertTrue((A/'models/item'/(name+'.json')).is_file(),'saved item art retained: '+name)
  self.assertTrue((J/'client/DisplayVisualPolicy.java').is_file())

 def test_decorative_items_are_separate_recipes_with_same_reviewed_costs(self):
  recipes=balance.load_recipes(balance.DATA/'recipe')
  reachable=set().union(*balance.material_batches(recipes,False))
  for name in ('aurora_console','ember_console','console_gamepad','headphones','portable_music_player','receiver'):
   self.assertIn(name,reachable)
   r=data(balance.DATA/'recipe'/(name+'.json'))
   self.assertEqual(r['result']['id'],'custommusic:'+name)
   self.assertEqual(balance.parse(name,r),recipes[name])
   if name in ('aurora_console','ember_console','console_gamepad'):
    self.assertEqual(1,r['result']['count'])
    self.assertNotIn('custommusic:console_gamepad',{v['ingredient'].get('item') for v in r['materials']})
   self.assertNotIn(r['result']['id'],balance.RETIRED_OUTPUTS)
  self.assertTrue({'multimedia_computer','component_computer'}<=reachable)
  self.assertTrue({x.removeprefix(balance.CM) for x in balance.RETIRED_OUTPUTS}.isdisjoint(reachable))

 def test_console_art_and_author_credit_survive_without_session_led(self):
  names=('aurora_console','ember_console','console_gamepad')
  for name in names:
   self.assertTrue((A/'models/item'/(name+'.json')).is_file())
  for name in names[:2]:
   states=data(A/'blockstates'/(name+'.json'))['variants']
   for direction in ('north','east','south','west'):
    off=states[f'facing={direction},lit=false'];on=states[f'facing={direction},lit=true']
    self.assertEqual(off,on,'No gameplay-controlled console lighting')
    model=A/'models'/off['model'].split(':')[1]
    self.assertTrue(model.with_suffix('.json').is_file())
  credit=text('client/GameConsoleAttribution.java')
  self.assertIn('Screen.hasShiftDown()',credit);self.assertIn('by Naygiger',credit)
  locales=list((A/'lang').glob('*.json'));self.assertEqual(21,len(locales))
  for locale in locales:
   d=data(locale)
   for key in ('block.custommusic.aurora_console','block.custommusic.ember_console','item.custommusic.console_gamepad'):
    self.assertTrue(d[key].strip())
   self.assertTrue(all(not k.startswith(('console.dual.','console.runner.','console.workshop.')) for k in d))

 def test_headgear_achievement_exists(self):
  advancement=data(R/'data/custommusic/advancement/meloman.json')
  self.assertTrue(advancement['criteria'])
  self.assertEqual('advancement.custommusic.meloman.title',advancement['display']['title']['translate'])
  self.assertEqual('advancement.custommusic.meloman.description',advancement['display']['description']['translate'])
  self.assertEqual({'equipped':{'trigger':'minecraft:impossible'}},advancement['criteria'])
  self.assertEqual([['equipped']],advancement['requirements'])
  self.assertIn('EquipmentSlot.HEAD',text('HeadphonesItem.java'))
  award=text('HeadphoneAdvancement.java')
  self.assertIn('p.getItemBySlot(EquipmentSlot.HEAD).is(CustomMusic.HEADPHONES.get())',award)
  self.assertIn('award(advancement,"equipped")',award)
  self.assertIn('p.isFakePlayer()',award)

 def test_portable_belt_has_real_worn_slot_speed_not_audio(self):
  code=text('PortablePlayerBelt.java')
  self.assertIn('portable_player_belt_speed',code)
  self.assertIn('ADD_MULTIPLIED_TOTAL',code)
  self.assertRegex(code,r'\b0\.10?\b')
  self.assertIn('addTransientModifier',code)
  self.assertIn('removeModifier',code)
  self.assertIn('belt',code)
  self.assertIn('custommusic:portable_music_player',data(R/'data/curios/tags/item/belt.json')['values'])
  slots=data(R/'data/custommusic/curios/entities/portable_belt.json')
  self.assertIn('minecraft:player',slots['entities']);self.assertIn('belt',slots['slots'])
  self.assertIn('ModList.get().isLoaded("curios")&&CuriosBeltAccess.worn(player)',code)
  access=text('compat/CuriosBeltAccess.java')
  self.assertIn('getStacksHandler("belt")',access)
  self.assertIn('belt.getStacks()',access)
  self.assertIn('isSlotActive("belt",i)',access)
  self.assertNotIn('.getCosmeticStacks(',access)
  self.assertIn('stack.is(CustomMusic.PORTABLE_MUSIC_PLAYER.get())',access)


if __name__=='__main__':unittest.main()
