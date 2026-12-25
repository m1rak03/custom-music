"""A registry inventory prevents accidentally adding an unscaled native menu."""
import re
import unittest
from pathlib import Path
JAVA=Path(__file__).resolve().parents[1]/'src/main/java/ru/custommusic/client'
def read(name):return (JAVA/(name+'.java')).read_text()

class NativeUiCoverage(unittest.TestCase):
    def test_registered_mod_menu_surfaces_explicit_native_or_delegated_scale(self):
        names=set(re.findall(r'event\.register\(CustomMusic\.\w*MENU\.get\(\),\s*(\w+)::new\)',read('ClientSetup')))
        expected={'WebMenuScreen','DisplayScreen','ProjectorScreen','MusicScreen','EngineeringScreen','GameConsoleScreen','SpeakerScreen','ScheduleControllerScreen','PocketRemoteScreen','StructureLocatorScreen','WirelessScreen','PortableLaptopScreen','ComputerScreen','ServerStorageScreen','CinemaControllerScreen'}
        self.assertEqual(names,expected)
        for screen in names-{'WebMenuScreen','ComputerScreen','ServerStorageScreen'}:
            self.assertRegex(read(screen),r'extends Scalable(?:ControlMenu|NativeInventory)Screen')
        self.assertIn('DesktopViewportPolicy.fit',read('ComputerScreen'))
        self.assertIn('WebControlScreen',read('WebMenuScreen'));self.assertIn('UiViewport.fit',read('WebControlScreen'))
        self.assertIn('StoragePanel',read('ServerStorageScreen'));self.assertIn('extends ScalableMenuScreen',read('StoragePanel'))
    def test_native_inventories_share_single_inverse_pointer_mapping(self):
        screen=read('ScalableControlMenuScreen')
        self.assertIn('g.pose().scale(geometry.scale(),geometry.scale(),1)',screen)
        for method in ('Clicked','Released','Moved','Dragged','Scrolled'):self.assertRegex(screen,rf'public final (?:boolean|void) mouse{method}\(')
        self.assertIn('extends ScalableNativeInventoryScreen',read('EngineeringScreen'))
        self.assertIn('extends ScalableNativeInventoryScreen',read('MusicScreen'))
    def test_secondary_dialogs_and_owned_browser_wrappers_covered(self):
        for name in ('ChannelScreen','DesktopAppearanceScreen','DesktopShortcutScreen','DeviceAccessScreen','HeadphoneBluetoothScreen','HeadphoneProfileScreen','HeadphoneTimerScreen','HeadphonesScreen','LocalMixScreen','RecentAppsScreen','WebDevicesScreen'):
            self.assertIn('extends ScalableMenuScreen',read(name))
        for name in ('AccessibleBrowserScreen','ExpandedBrowserScreen','LaptopBrowserScreen','SharedBrowserScreen','WebControlScreen'):
            source=read(name)
            self.assertIn('UiViewport.fit',source)
            self.assertIn('ui.logical',source)
            self.assertIn('ui.scale()',source)
        self.assertIn('new AccessibleBrowserScreen',read('BrowserScreenBridge'))
    def test_external_page_resolution_not_replaced_by_preferences_or_new_media_command(self):
        browser=read('AccessibleBrowserScreen')
        self.assertNotIn('executeJavaScript',browser);self.assertNotIn('openTab(',browser)
        self.assertIn('browser.init(minecraft,ui.width(),ui.height())',browser)
        self.assertIn('browser.mouseClicked(ui.logical(x),ui.logical(y),b)',browser)

if __name__=='__main__':unittest.main()
