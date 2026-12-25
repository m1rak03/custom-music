import pathlib,unittest
ROOT=pathlib.Path(__file__).resolve().parents[1]
J=ROOT/'src/main/java/ru/custommusic'
class MonitorPortContracts(unittest.TestCase):
 def test_monitor_station_priority(self):
  monitor=(J/'ComputerMonitorEntity.java').read_text();console=(J/'GameConsoleEntity.java').read_text()
  for token in ('peer==null||c!=null&&!c.powered','canConfigure(p)&&freeForConsole()','!freeForConsole()','consoleLease.release(c.id(),c.getBlockPos().asLong())','level.hasChunkAt(pos)','consoleLease.matches(c.id(),pos.asLong())'):
   self.assertIn(token,monitor)
  self.assertIn('displayId.equals(d.consoleDisplayId())',console)
  self.assertIn('!ready(p,d)||!d.claimedBy(this)',console)
  self.assertIn('instanceof ConsoleDisplayPort display',(J/'GamePadItem.java').read_text())
 def test_render_and_tracking_only(self):
  monitor=(J/'ComputerMonitorEntity.java').read_text();renderer=(J/'client/ComputerMonitorRenderer.java').read_text()
  self.assertIn('GameConsoleDisplay.drawFrame(frame',renderer)
  self.assertIn('ComputerMonitorBlock.FACING',renderer)
  self.assertIn('COMPUTER_MONITOR_ENTITY.get(),ComputerMonitorRenderer::new',(J/'client/ClientSetup.java').read_text())
  save=monitor.split('protected void saveAdditional',1)[1].split('protected void loadAdditional',1)[0]
  self.assertNotIn('ConsoleLease',save)
  self.assertIn('t.putUUID("ConsoleLease"',monitor)
if __name__=='__main__':unittest.main()
