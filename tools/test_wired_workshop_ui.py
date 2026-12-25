"""Offline regression checks for the actual native wired overlay sources and viewport."""
from pathlib import Path
import subprocess,tempfile,unittest
ROOT=Path(__file__).resolve().parents[1]; UI=ROOT/'src/main/java/ru/custommusic/client'
def read(name): return (UI/(name+'.java')).read_text()
SCREENS=('MediaNetworkMapScreen','NamedOutputGroupScreen','NetworkTemplateScreen','VirtualSwitchScreen','AnnouncementSelectionScreen','AnnouncementAudienceScreen','DeviceAccessScreen','ServerStatusScreen','SetupLessonScreen','SettingsBackupScreen')
SCALED=('MediaNetworkMapScreen','NamedOutputGroupScreen','NetworkTemplateScreen','VirtualSwitchScreen','AnnouncementSelectionScreen','AnnouncementAudienceScreen','ServerStatusScreen','SetupLessonScreen')
class WiredWorkshopUi(unittest.TestCase):
 def test_all_direct_overlays_honor_scale_and_draw_without_background_blur(self):
  for name in SCALED:
   with self.subTest(name=name):
    s=read(name)
    self.assertRegex(s,r'Layout\.fit\(width,height,(?:ru\.custommusic\.)?ClientUiConfig\.scale\(\)\)')
    self.assertNotIn('super.render(g,',s)
    self.assertIn('StudioUi.renderClippedTooltip(',s)
    self.assertRegex(s,r'\.popPose\(\);StudioUi\.renderClippedTooltip\(')
    self.assertIn('layout.width(),layout.height()',s)
 def test_long_localized_text_is_bounded(self):
  for name in SCREENS:
   with self.subTest(name=name):
    s=read(name)
    self.assertNotIn('drawWordWrap(',s)
    self.assertRegex(s,r'StudioUi\.(?:label|centeredLabel|wrapLabel)\(')
 def test_device_access_status_is_inside_control_with_explicit_state_label(self):
  s=read('DeviceAccessScreen')
  self.assertNotIn('viewWidth()/2+124',s)
  self.assertIn('policy.get().shared(',s)
  self.assertIn('StudioUi.GREEN',s);self.assertIn('StudioUi.MUTED',s)
  self.assertIn('fitViewport(360,210)',s)
 def test_logical_viewports_fit_and_hit_coordinates_round_trip(self):
  with tempfile.TemporaryDirectory() as d:
   p=Path(d)/'Probe.java';p.write_text("""package ru.custommusic.client;
public class Probe {
 public static void main(String[] args) {
  for(int[] size:new int[][]{{320,180},{640,360},{854,480},{1920,1080},{176,112}})
   for(int pct=100;pct<=200;pct+=25)
    for(int[] min:new int[][]{{600,395},{360,210},{430,350}}) {
     var l=UiViewport.fit(size[0],size[1],min[0],min[1],pct);
     if(l.width()<min[0]||l.height()<min[1]||l.width()*l.scale()>size[0]+.01||l.height()*l.scale()>size[1]+.01||Math.abs(l.logical(137.5*l.scale())-137.5)>1e-5) throw new AssertionError(l);
    }
  for(int[] size:new int[][]{{320,180},{640,360},{854,480},{1920,1080},{176,112}})
   for(int pct=100;pct<=200;pct+=25){
    var map=MediaNetworkMapViewState.Layout.fit(size[0],size[1],pct);
    var groups=NamedOutputGroupViewState.Layout.fit(size[0],size[1],pct);
    if(map.footerY()+20>map.height()||map.rowY(6)+18>map.paginationY()||map.detailsY()+72>map.footerY()
       ||groups.footerY()+20>groups.height()||groups.rowY(groups.rows()-1)+18>groups.pagesY()
       ||groups.statusY()+4*9>groups.footerY()||map.height()-27-26<294+4*9
       ||NetworkTemplateLayout.normalY(NetworkTemplateLayout.normalRows(map.height())-1)+19>map.height()-134
       ||NetworkTemplateLayout.previewY(NetworkTemplateLayout.previewRows(map.height())-1)+38>map.height()-89)
      throw new AssertionError("overlap " + map + " / " + groups);
    var backup=SettingsBackupLayout.of(UiViewport.fit(size[0],size[1],430,350,pct));
    if(backup.row(6)+12>=266||266+5*9>=backup.confirmY())throw new AssertionError("backup overlap " + backup);
   }
 }
}""")
   p1=subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-d',d,str(p),str(UI/'UiViewport.java'),str(UI/'UiScaleDraft.java'),str(UI/'MediaNetworkMapViewState.java'),str(UI/'NamedOutputGroupViewState.java'),str(UI/'NetworkTemplateLayout.java'),str(UI/'SettingsBackupLayout.java')],capture_output=True,text=True);self.assertEqual(p1.returncode,0,p1.stderr)
   p2=subprocess.run(['java','-cp',d,'ru.custommusic.client.Probe'],capture_output=True,text=True);self.assertEqual(p2.returncode,0,p2.stderr)
if __name__=='__main__':unittest.main(verbosity=2)
