"""Source integration contract for the dormant window fallback. No client, streams or assets."""
import pathlib
import re
import unittest
ROOT=pathlib.Path(__file__).resolve().parents[1]
CLIENT=ROOT/'src/main/java/ru/custommusic/client'
def read(name):return (CLIENT/(name+'.java')).read_text()
class DesktopFallbackBrightness(unittest.TestCase):
 def test_dormant_windows_do_not_bypass_color_policy(self):
  renderer=read('DesktopPresentationRenderer')
  body=renderer.split('private static void drawWindows(',1)[1].split('private static void rect(',1)[0]
  self.assertNotRegex(body,r'0x[0-9a-fA-F]{8}')
  self.assertIn('int brightness=display.brightness;',body)
  self.assertIn('DesktopFallbackTone tone,int brightness',renderer)
  self.assertIn('int argb=tone.at(brightness);',renderer)
  self.assertIn('font.drawInBatch(clipped,x,y,tone.at(brightness)',renderer)
  calls=re.findall(r'\b(?:rect|text)\([^;]+;',body)
  self.assertEqual(len(calls),11)
  self.assertTrue(all('brightness' in call for call in calls))
 def test_actual_no_frame_fallback_unchanged(self):
  renderer=read('DesktopPresentationRenderer')
  live=renderer.split('public static void draw(',1)[1].split('private static void drawWindows(',1)[0]
  self.assertEqual(renderer.count('drawWindows('),1) # definition only; stay dormant
  self.assertIn('DisplayVisualPolicy.content(display.enabled,display.brightness,',live)
  self.assertEqual(live.count('DisplayVisualPolicy.dim('),3)
  for caller in ('DisplayRenderer','ProjectionScreenRenderer'):
   self.assertIn('DesktopPresentationRenderer.draw(',read(caller))
if __name__=='__main__':unittest.main()
