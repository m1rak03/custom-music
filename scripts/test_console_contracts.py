import json,pathlib,subprocess,sys,unittest
ROOT=pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'tools'))
import check_recipe_balance as balance
J=ROOT/'src/main/java/ru/custommusic'
def text(p):return (J/p).read_text()
class ConsoleContracts(unittest.TestCase):
 def test_bounded_pair_permissions_nonce(self):
  pad=text('GamePadItem.java')
  console=text('GameConsoleEntity.java')
  menu=text('GameConsoleMenu.java')
  network=text('GameConsoleNetwork.java')
  resolve=pad.split('private static GameConsoleEntity resolve(',1)[1].split('@Override',1)[0]
  for check in ('level.hasChunkAt(link.position)','!p.getUUID().equals(link.owner)','!link.console.equals(c.id())','!level.dimension().location().toString().equals(link.dimension)'):
   self.assertIn(check,resolve)
  self.assertIn('p.distanceToSqr(pos.getCenter())>64',pad)
  self.assertIn('p.mayUseItemAt(pos,ctx.getClickedFace(),ctx.getItemInHand())',pad)
  self.assertIn('instanceof ConsoleDisplayPort display',pad)
  lookup=console.split('private ConsoleDisplayPort display(){',1)[1].split('private boolean ready(',1)[0]
  for check in ('level.hasChunkAt(displayPos)','displayId.equals(d.consoleDisplayId())','!d.consoleBlock().isRemoved()'):
   self.assertIn(check,lookup)
  ready=console.split('private boolean ready(',1)[1].split('public boolean pairReady(',1)[0]
  for check in ('owns(p)','d.consoleBlock().getLevel()==level','d.consoleReady(p)',
                'level.mayInteract(p,d.consoleBlock().getBlockPos())','worldPosition.distSqr(d.consoleBlock().getBlockPos())<=LINK_LIMIT'):
   self.assertIn(check,ready)
  self.assertIn('LINK_LIMIT=144',console) # 12-block pairing radius squared
  bind=console.split('public boolean bind(',1)[1].split('public boolean start(',1)[0]
  self.assertIn('!ready(p,d)||p.distanceToSqr(d.consoleBlock().getBlockPos().getCenter())>64',bind)
  self.assertIn('held==initial',menu)
  self.assertIn('nonce.equals(token)',menu)
  self.assertIn('p.containerMenu==menu',network)
  self.assertIn('p.containerMenu!=active',console)
  guest=console.split('public boolean guestCanJoin(',1)[1].split('public boolean join(',1)[0]
  self.assertIn('d.consoleView(p)&&d.claimedBy(this)&&level.mayInteract(p,d.consoleBlock().getBlockPos())',guest)

 def test_each_display_port_enforces_its_actual_policy(self):
  display=text('DisplayEntity.java')
  tv=display.split('boolean consoleReady(',1)[1].split('boolean consoleView(',1)[0]
  for check in ('instanceof DisplayBlock','enabled&&allowed(p)&&canView(p)','!hasSharedVideo()','presentedApp<0','cinemaNotice.phase(this)==0'):
   self.assertIn(check,tv)
  self.assertIn('access.permits(p,owner,DeviceAccess.Right.CONTROL)',display)
  self.assertIn('access.permits(p,owner,DeviceAccess.Right.VIEW)',display)
  monitor=text('ComputerMonitorEntity.java')
  config=monitor.split('boolean canConfigure(',1)[1].split('void placed(',1)[0]
  self.assertIn('owner==null||owner.equals(p.getUUID())||p.hasPermissions(2)',config)
  idle=monitor.split('boolean freeForConsole()',1)[1].split('boolean consoleReady(',1)[0]
  self.assertIn('peer==null||c!=null&&!c.powered',idle)
  port=monitor.split('boolean consoleReady(',1)[1].split('boolean consoleView(',1)[0]
  for check in ('p.serverLevel()==level','p.isAlive()','!p.isSpectator()','canConfigure(p)&&freeForConsole()'):
   self.assertIn(check,port)
  self.assertIn('p!=null&&(c==null||c.canView(p))',monitor)
  # Capture both concrete server GameTest routes in the source; execution on NeoForge remains a separate gate.
  native=text('testing/GameConsoleGameTests.java')
  for check in ('gamepadAndDisplayPairingAndLease','modularMonitorAcceptsGameButKeepsStationPriority',
                '!m.consoleReady(outsider)','m.station()==station&&station.powered&&!m.claimedBy(c)'):
   self.assertIn(check,native)

 def test_game_catalogue_and_control_labels(self):
  catalogue=text('console/ConsoleGames.java')
  for id,game in enumerate(('SignalRally','RelayRunner','RelayWorkshop')):
   self.assertIn(f'case {id}->new {game}(records)',catalogue)
  self.assertIn('return id>=0&&id<=2',catalogue)
  ui=text('client/GameConsoleScreen.java')
  for key in ('tr("game"+i)','console.runner.stage','console.workshop.stage',
              'console.runner.controls','console.workshop.controls','console.dual.guest_controls','console.dual.owner_controls'):
   self.assertIn(key,ui)
  assets=ROOT/'src/main/resources/assets/custommusic/lang'
  keys={f'console.custommusic.game{i}' for i in range(3)}|{f'console.{game}.stage{i}' for game in ('runner','workshop') for i in range(3)}
  keys|={'console.runner.controls','console.workshop.controls','console.dual.guest_controls','console.dual.owner_controls'}
  for locale in assets.glob('*.json'):
   d=json.loads(locale.read_text())
   for key in keys:
    self.assertTrue(d.get(key,'').strip(),(locale,key))
 def test_three_separate_recipes_and_materials(self):
  data=ROOT/'src/main/resources/data/custommusic'
  recipes=balance.load_recipes(data/'recipe')
  reachable=set().union(*balance.material_batches(recipes,False))
  for name in ('aurora_console','ember_console','console_gamepad'):
   r=json.loads((data/f'recipe/{name}.json').read_text())
   self.assertEqual('custommusic:'+name,r['result']['id'])
   self.assertEqual(1,r['result']['count'])
   self.assertNotIn('custommusic:console_gamepad',{v['ingredient'].get('item') for v in r['materials']})
   self.assertIn(name,reachable)
   self.assertEqual(balance.parse(name,r),recipes[name])
 def test_languages_and_art(self):
  assets=ROOT/'src/main/resources/assets/custommusic'
  names=['block.custommusic.aurora_console','block.custommusic.ember_console','item.custommusic.console_gamepad']
  locales=list((assets/'lang').glob('*.json'));self.assertEqual(21,len(locales))
  keys={k for k in json.loads((assets/'lang/en_us.json').read_text()) if k.startswith('console.custommusic.')}
  self.assertGreaterEqual(len(keys),18)
  for locale in locales:self.assertTrue(set(names).union(keys)<=json.loads(locale.read_text()).keys())
  for n in ('aurora_console','ember_console','console_gamepad'):self.assertTrue((assets/f'models/item/{n}.json').is_file())
if __name__=='__main__':unittest.main()
