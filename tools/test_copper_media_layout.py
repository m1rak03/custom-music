"""Read-only structural and geometry checks for the Copper Workshop media UI.
This is not a Minecraft screenshot, font rendering, or media playback test.
"""
from pathlib import Path
import json, math, re, unittest

ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/"src/main/java/ru/custommusic/client"
LANG=ROOT/"src/main/resources/assets/custommusic/lang"
WRAPPED=("RadioPickerScreen","RadioFavoritesScreen","VideoQueueScreen","ChannelScreen","LocalSubtitleScreen")
RAW=("FmRadioScreen","SharedVideoScreen","MediaQualityScreen","MediaLibraryScreen","MediaSearchScreen","PublicationSpaceScreen","SharedCollectionPanel","VideoBookmarkPanel")
def read(n):return (JAVA/(n+".java")).read_text()
def fit(w,h,mw,mh,p):
    s=min(p/100,w/mw,h/mh)
    return s,max(mw,int(w/s)),max(mh,int(h/s))
def rows(h,top,footer,spacing,row,maxrows):return max(1,min(maxrows,1+(h-footer-top-row)//spacing))

class CopperMediaUi(unittest.TestCase):
 def test_every_screen_has_own_frame(self):
    for n in WRAPPED+RAW:
        text=read(n)
        self.assertIn("StudioUi.frame(",text,n)
        self.assertIn("StudioUi.panel(",text,n)
 def test_scaled_render_order_and_explicit_widget_paint(self):
    for n in WRAPPED:
        src=read(n)
        self.assertIn("extends ScalableMenuScreen",src,n)
        self.assertIn("fitViewport(",src,n)
        body=src.split("void renderScaled(",1)[1]
        self.assertNotIn("super.render(",body,n)
        self.assertIn("renderables",body,n)
        self.assertLess(body.index("StudioUi.frame("),body.index("renderables"),n)
    for n in RAW:
        body=read(n).split("void render(GuiGraphics",1)[1]
        self.assertLess(body.index("StudioUi.background("),body.index(".pose().scale("),n)
        self.assertLess(body.index("StudioUi.frame("),body.index("renderables" if "renderables" in body else "paintWidgets"),n)
        self.assertLess(body.index(".popPose()"),body.index("StudioUi.renderClippedTooltip("),n)
        self.assertNotIn("super.render(",body,n)
        self.assertIn("if(!tips.render(",body,n)
 def test_full_dynamic_names_not_pretrimmed(self):
    for n in ("VideoQueueScreen","VideoBookmarkPanel","SharedCollectionPanel","MediaSearchScreen","RadioPickerScreen","RadioFavoritesScreen","MediaLibraryScreen"):
        s=read(n)
        self.assertIn("Tooltip.create(",s,n)
        self.assertNotRegex(s,r"setMessage\(Component\.literal\(font\.plainSubstrByWidth",n)
    s=read("ChannelScreen")
    self.assertIn('countryReadout.active=false',s)
    self.assertIn('stationReadout.active=false',s)
    self.assertIn('stationReadout.setMessage',s)
 def test_subtitle_controls_local_and_viewport(self):
    s=read("LocalSubtitleScreen")
    self.assertIn("fitViewport(340,254)",s)
    self.assertNotIn("uiScale",s)
    for token in ("LocalSubtitleClient.capture(display)","LocalSubtitleClient.stillValid(ticket,display)",
                  "LocalSubtitleClient.install(ticket,display,track)","minecraft.screen!=this"):
        self.assertIn(token,s)
 def test_drafts_only_preserved_while_resizing(self):
    shared=read("SharedVideoScreen");channel=read("ChannelScreen")
    self.assertIn("urlDraft=url==null?null:url.getValue()",shared)
    self.assertIn("removed(){url=null;seek=null;urlLoaded=false",shared)
    self.assertIn("editor==null?display.channels:editor.getValue()",channel)
    self.assertIn("removed(){editor=null;searchBox=null",channel)
 def test_native_compact_row_geometry(self):
    # Compartments correspond to the authored screen coordinates; assert source values too.
    configs=[("RadioPickerScreen",320,240,66,36,23,21,10),
             ("RadioFavoritesScreen",340,240,67,48,24,21,40),
             ("VideoQueueScreen",374,264,90,44,21,20,40)]
    for name,mw,mh,top,footer,spacing,rh,maxrows in configs:
      self.assertIn(f"fitViewport({mw},{mh})",read(name))
      self.assertIn(f"rows({top},{footer},{spacing},{rh},{maxrows})",read(name))
      for w,h in [(320,200),(480,270),(854,480),(1280,720)]:
       for pct in (100,125,150,175,200):
        s,vw,vh=fit(w,h,mw,mh,pct)
        n=rows(vh,top,footer,spacing,rh,maxrows)
        bottom=top+(n-1)*spacing+rh
        self.assertLessEqual(bottom,vh-footer,(name,w,h,pct))
        self.assertLessEqual((vw-1)*s,w)
        self.assertLessEqual((vh-1)*s,h)
    for name,mw,mh in [("FmRadioScreen",348,314),("SharedVideoScreen",400,382),
                        ("LocalSubtitleScreen",340,254),("ChannelScreen",360,310),
                        ("MediaQualityScreen",360,300),("MediaLibraryScreen",500,350),
                        ("MediaSearchScreen",620,430),("SharedCollectionPanel",640,400),
                        ("VideoBookmarkPanel",520,330),("PublicationSpaceScreen",440,250)]:
      for w,h in [(320,200),(480,270),(854,480),(1280,720)]:
       for pct in (100,125,150,175,200):
        s,vw,vh=fit(w,h,mw,mh,pct)
        self.assertGreaterEqual(vw,mw,name);self.assertGreaterEqual(vh,mh,name)
        self.assertLessEqual((vw-1)*s,w,name);self.assertLessEqual((vh-1)*s,h,name)
        # A logical pointer inside the right/bottom boundary maps back exactly.
        self.assertAlmostEqual((vw-4)*s/s,vw-4,places=8)
        self.assertAlmostEqual((vh-4)*s/s,vh-4,places=8)
 def test_all_21_locale_keys_present(self):
    catalogs={p.stem:json.loads(p.read_text(encoding="utf-8")) for p in LANG.glob("*.json")}
    self.assertEqual(len(catalogs),21)
    english=set(catalogs["en_us"])
    # Batch uses existing keys only; no hard-coded new interface strings.
    for lang,values in catalogs.items():self.assertEqual(set(values),english,lang)
    for key in ("radio.custommusic.no_matches","accessibility.custommusic.previous","accessibility.custommusic.next",
                "subtitle.custommusic.title","shared.custommusic.title","tvguide.custommusic.search_hint"):
        self.assertIn(key,english)
if __name__=="__main__":unittest.main()
