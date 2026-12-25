"""Offline layout and behavior-boundary checks for copper desktop and utility screens.
These are source/geometry tests, not Minecraft GUI screenshots."""
from pathlib import Path
import unittest
import re

SRC=Path(__file__).resolve().parents[1]/'src/main/java/ru/custommusic/client'
def text(name):return (SRC/(name+'.java')).read_text(encoding='utf-8')

def luminance(color):
    rgb=[int(color[i:i+2],16)/255 for i in (0,2,4)]
    a=[v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4 for v in rgb]
    return .2126*a[0]+.7152*a[1]+.0722*a[2]
def contrast(a,b):
    x,y=sorted((luminance(a),luminance(b)))
    return (y+.05)/(x+.05)

class CopperDesktopBatch(unittest.TestCase):
    def test_window_chrome_title_reservation_and_exact_control_hitboxes(self):
        c=text('ComputerScreen')
        self.assertIn('caption(g,w,Component.literal(shortcutFor(w.app).label()),w.x+9,w.y+7,w.w-54,DesktopUi.INK)',c)
        self.assertIn('new Hit(w,w.x+w.w-40,w.y+2,19,19,"minimize"',c)
        self.assertIn('new Hit(w,w.x+w.w-21,w.y+2,19,19,"close"',c)
        self.assertIn('caption(g,w,tr("volume",c==null?0:c.music.getInt("Volume")),x+small+6,y+91,small-4',c)
        self.assertIn('caption(g,w,tr("bass",c==null?0:c.music.getInt("Bass")),x+small+6,y+114,small-4',c)
        for width in range(240,801):
            self.assertLessEqual(9+(width-54),width-40)
            usable=width-20;small=(usable-8)//3
            self.assertLessEqual(small+6+(small-4),2*(small+4))
        self.assertIn('finally{g.pose().popPose();}\n  clippedDesktopTooltip(g,mx,my)',c)
        self.assertIn('c.window==target&&c.contains(mx,my)',c)

    def test_wallpaper_input_browser_and_navigation_unchanged(self):
        c=text('ComputerScreen')
        for invariant in ('palette.background()','palette.stripes()','palette.bar()','DesktopViewportPolicy.fit',
                          'g.enableScissor(w.x+4,w.y+22,w.x+w.w-4,w.y+w.h-4)',
                          'g.pose().translate(w.x+4,w.y+22,0)','w.browser.render(g,mx-w.x-4,my-w.y-22,partial)',
                          'desktopFocus.move','visibleKeyboardHits','h.action.run()',
                          'command(AudioSourceNavigation.PREVIOUS)','command(AudioSourceNavigation.NEXT)'):
            self.assertIn(invariant,c)
        # Warm direct button palette remains high contrast with the foundation text token.
        self.assertGreaterEqual(contrast('68503e','f1f4f6'),4.5)
        self.assertGreaterEqual(contrast('e4d5c2','382b26'),4.5)

    def test_appearance_shortcut_recent_preserve_data_paths(self):
        for screen in ('DesktopAppearanceScreen','DesktopShortcutScreen','RecentAppsScreen'):
            c=text(screen);self.assertIn('StudioUi.label(',c);self.assertIn('extends ScalableMenuScreen',c)
            self.assertIn('for(var widget:renderables)widget.render',c)
        a=text('DesktopAppearanceScreen')
        for invariant in ('appearance.theme(', 'appearance.pins()', 'appearance.toggle(app)', 'appearance.move(app,-1)', 'appearance.move(app,1)', 'appearance.reset()', 'palette.bar()', 'palette.background()', 'palette.stripes()'):
            self.assertIn(invariant,a)
        s=text('DesktopShortcutScreen')
        for invariant in ('profile.put(selected','profile.save()','profile.move(selected,-1)','profile.move(selected,1)','profile.defaults()','togglePerformance()','url.setEditable'):
            self.assertIn(invariant,s)
        recent=text('RecentAppsScreen')
        for invariant in ('history.rows()', 'launch.accept(app)', 'history.clear()', 'clearPending.run()', 'all = false', 'all = true'):
            self.assertIn(invariant,recent)

    def test_guide_search_pagination_and_accessibility_state_retained(self):
        guide=text('GuideScreen')
        for invariant in ('filter(q);rebuild("search")','font.split(', 'search.getCursorPosition()', 'movePage(', 'selectChapter(n)', 'GLFW.GLFW_KEY_PAGE_UP','StudioUi.label(g,font,Component.literal(chapters.get(chapter).title)'):
            self.assertIn(invariant,guide)
        self.assertGreaterEqual(contrast('44372a','eadfc4'),4.5)
        accessibility=text('UiAccessibilityScreen')
        for invariant in ('fitViewport(MIN_WIDTH,MIN_HEIGHT,draft.requested())','draft.step(direction)','draft.reset()','draft.applied()','draft.cancel()','ClientUiConfig.apply(draft.requested())','StudioUi.wrapLabel','StudioUi.centeredLabel'):
            self.assertIn(invariant,accessibility)

    def test_quiet_only_uses_same_local_state_and_rendered_slider(self):
        c=text('LocalMixScreen')
        for invariant in ('model==LocalPlaybackGain.current()','minecraft.getConnection()==connection',
                          'model.enabled=!model.enabled','model.add(dim()','model.remove(dim()','if(current())change.accept(selected())',
                          'StudioUi.slider(g,getX(),getY(),getWidth(),getHeight(),value,getMessage().getString()',
                          'LocalPlaybackGain.changed(model)'):
            self.assertIn(invariant,c)
        for retired in ('DJ','HeadphonesClient','PortableLaptop','requestDownload','getSoundManager'):
            self.assertNotIn(retired,c)

if __name__=='__main__':unittest.main()
