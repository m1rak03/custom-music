"""Copper native screens: static geometry/visual boundaries, not a GPU capture.
The input transform and native menu tests are independently covered by the existing suite."""
import unittest
from pathlib import Path

CLIENT=Path(__file__).resolve().parents[1]/"src/main/java/ru/custommusic/client"
def read(name):return (CLIENT/(name+".java")).read_text()

class NativeCopperPanels(unittest.TestCase):
    def test_native_background_callback_paints_panel_in_front_of_canvas_once(self):
        # NeoForge 21.1.262 calls renderBackground, posts its background event, then
        # renders widgets and native slots. It does NOT issue a second renderBg call.
        # Engineering's costs, material icons and empty slot outlines all live in renderBg.
        import re
        callback=re.search(r"void\s+renderBackground\s*\([^)]*\)\s*\{([^}]*)\}",read("ScalableControlMenuScreen")).group(1)
        draws=re.findall(r"(StudioUi\.background|renderBg|super\.renderBackground)\s*\(",callback)
        self.assertEqual(draws,["StudioUi.background","renderBg"])
        self.assertRegex(callback,r"renderBg\s*\(\s*g\s*,\s*partial\s*,\s*x\s*,\s*y\s*\)")
        # Internet radio bypasses vanilla slots on purpose; use the same callback,
        # without painting the panel twice (would also repeat fake-item rendering).
        radio=read("MusicScreen").split("void renderPanel(",1)[1].split("super.renderPanel(",1)[0]
        self.assertEqual(re.findall(r"\b(renderBackground|renderBg)\s*\(",radio),["renderBackground"])
        self.assertLess(radio.index("renderBackground("),radio.index("widget.render("))
        self.assertLess(radio.index("widget.render("),radio.index("renderLabels("))

    def test_delegated_panels_respect_cancelled_screen_initialization(self):
        # NeoForge's cancellable ScreenEvent.Init.Pre can leave the wrapper's
        # panel uncreated, or the detached web screen's widgets unavailable.
        for name in ("WebMenuScreen","ServerStorageScreen"):
            source=read(name)
            with self.subTest(screen=name):
                self.assertIn("if(panel!=null)panel.tick()",source)
                self.assertIn("if(panel!=null)panel.render(g,x,y,p)",source)
                self.assertIn("else StudioUi.unavailablePanel(",source)
                self.assertIn("panel!=null&&panel.mouseClicked(",source)
                self.assertIn("panel!=null&&panel.mouseReleased(",source)
                self.assertIn("if(panel!=null)panel.mouseMoved(",source)
                self.assertIn("panel!=null&&panel.mouseDragged(",source)
                self.assertIn("panel!=null&&panel.mouseScrolled(",source)
                self.assertIn("panel!=null&&panel.keyReleased(",source)
                self.assertIn("panel!=null&&panel.charTyped(",source)
        self.assertIn("if(k==256){onClose();return true;}",read("WebMenuScreen"))
        web=read("WebControlScreen")
        self.assertIn("address!=null&&children().contains(address)",web)
        self.assertIn("if(!hasControls())return;",web)
        self.assertIn("if(!hasControls()){StudioUi.unavailablePanel(",web)
        for signature in ("mouseClicked(double","mouseReleased(double","mouseDragged(double","mouseScrolled(double",
                          "keyReleased(int","charTyped(char"):
            method=web.split(signature,1)[1].split("{",1)[1]
            self.assertTrue(method.startswith("if(!hasControls())return false;"),signature)
        self.assertIn("if(!hasControls()){if(key==256){onClose();return true;}return false;}",web)

    def test_visual_sections_use_shared_palette_not_separate_colors(self):
        for name in ("EngineeringScreen","MusicScreen","SpeakerScreen","DisplayScreen","ProjectorScreen",
                     "CinemaControllerScreen","PocketRemoteScreen","StructureLocatorScreen","StoragePanel"):
            source=read(name)
            self.assertIn("StudioUi.frame(g,",source,name)
            self.assertIn("StudioUi.panel(g,",source,name)
            self.assertIn("StudioUi.label(g,",source,name)
            self.assertNotRegex(source,r"0xff[0-9a-fA-F]{6}",name)
        graph=read("SpeakerResponseView")
        self.assertIn("StudioUi.GREEN",graph)
        self.assertNotRegex(graph,r"0xff[0-9a-fA-F]{6}")

    def test_bounded_native_text_lanes_do_not_occupy_controls(self):
        # Coordinates are the existing native widget lanes, not new click zones.
        self.assertIn('StudioUi.wrapLabel(g,font,tr(status==PocketRemoteMenu.UNPAIRED?"hint":"unavailable"),12,27,imageWidth-24,3',read("PocketRemoteScreen"))
        self.assertLessEqual(27+3*9,65) # hint before first control
        self.assertIn("isHovering(12,27,imageWidth-24,30,mx,my)",read("PocketRemoteScreen"))
        self.assertIn("145,52+i*22,208",read("SpeakerScreen"))
        self.assertGreater(145-104,35);self.assertLess(145+104,255)
        self.assertIn("147,54+i*23,210",read("ProjectorScreen"))
        self.assertGreater(147-105,38);self.assertLess(147+105,256)
        self.assertIn("144,79,210",read("CinemaControllerScreen"))
        self.assertGreater(144-105,35);self.assertLess(144+105,253)
        m=read("MusicScreen")
        self.assertIn("12,106,146,StudioUi.INK",m);self.assertIn("fitLabel(font,Component.literal(time),70)",m)
        self.assertLess(12+146,232-70)
        self.assertIn("font.width(track)>146",m)
        self.assertIn("g.renderTooltip(font,Component.literal(track),sx,sy)",m)

    def test_list_panes_leave_room_for_status_and_unchanged_row_hit_targets(self):
        s=read("StoragePanel")
        self.assertIn("int y=76+i*22",s)
        self.assertIn("g.fill(8,y,vw-8,y+20",s)
        self.assertIn("ControlPanelGeometry.row(viewport(),x,y,Math.min(rows.size(),visible()))",s)
        self.assertIn("StudioUi.panel(g,6,73,vw-12,vh-229)",s)
        # Last visible 20px row fits the newly painted list well at every supported height.
        for vh in range(320,1201):
            rows=max(1,min(10,(vh-230)//22))
            self.assertLessEqual(76+(rows-1)*22+20,vh-156)
            self.assertLess(vh-154+9,vh-133)
        l=read("StructureLocatorScreen")
        self.assertIn("int y=66,rh=rowH()",l)
        self.assertIn("int footer=68+rowH()*ROWS",l)
        for height in range(240,253):
            rh=max(12,min(22,(height-128)//5))
            footer=68+rh*5
            self.assertLessEqual(66+rh*5,footer)
            self.assertLessEqual(footer+20+11+18,height)

    def test_storage_delegate_and_engineering_slot_tooltip_remain_native(self):
        s=read("ServerStorageScreen")
        self.assertIn("panel.render(g,x,y,p)",s)
        self.assertIn("panel.mouseClicked(x,y,b)",s)
        a=read("EngineeringScreen")
        self.assertIn("StudioUi.slot(g,leftPos+slot.x,topPos+slot.y,false)",a)
        self.assertIn("isHovering(125+(i%3)*58,76+(i/3)*27,54,18,mx,my)",a)
        self.assertIn("wrapLabel(g,playerInventoryTitle,8,185,60,1,StudioUi.MUTED)",a)
        self.assertIn("wrapLabel(g,Component.translatable(\"engineering.custommusic.missing\"),8,160,60,2,StudioUi.RED)",a)

if __name__=="__main__":unittest.main()
