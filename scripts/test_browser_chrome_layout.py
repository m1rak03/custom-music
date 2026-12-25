"""Execute actual pure browser GUI geometry and Hit clipping against tiny Java fixtures."""
from pathlib import Path
import subprocess,tempfile,unittest
src=Path(__file__).resolve().parents[1]/'src/main/java/ru/custommusic/client'
def method(text,sig):
 i=text.index(sig);a=text.index('{',i);d=1
 for j in range(a+1,len(text)):
  d+=(text[j]=='{')-(text[j]=='}')
  if not d:return text[i:j+1]
def run(body):
 with tempfile.TemporaryDirectory() as td:
  p=Path(td)/'Proof.java';p.write_text(body)
  return subprocess.run(['java',str(p)],capture_output=True,text=True,cwd=td)
class BrowserChromeLayout(unittest.TestCase):
 def test_browser_viewport_does_not_cover_footer(self):
  s=(src/'BrowserScreen.java').read_text()
  methods='\n'.join(method(s,x) for x in ['private int webTop()','private int footer()','private int webBottom()'])
  fixture='class Proof { boolean presentation;int height;'+methods+'''
   public static void main(String[] args){var p=new Proof();for(int h:new int[]{124,150,240,360,720}){p.height=h;if(p.webBottom()!=h-p.footer()||p.webBottom()<=p.webTop())throw new AssertionError("browser overlaps footer at height "+h);}
   p.presentation=true;p.height=360;if(p.webBottom()!=360||p.webTop()!=0||p.footer()!=0)throw new AssertionError("presentation resized");}
   }'''
  result=run(fixture);self.assertEqual(result.returncode,0,result.stderr)
 def test_sidebar_layout_reserves_separate_rows_and_pager(self):
  s=(src/'BrowserScreen.java').read_text()
  if 'record PanelLayout' not in s:
   # Actual pre-change constants of drawPanel: first row y=87..113, pager y=bottom-24..bottom-6.
   self.assertIn('int y=87+i*29',s);self.assertIn('bottom-24,35,18',s)
   self.assertLessEqual(87+26,108-24,'first history row overlaps pager at min embedded height')
  helper=method(s,'record PanelLayout')
  fixture='class Proof { '+helper+'''
   static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
   public static void main(String[] args){for(int bottom:new int[]{108,114,130,141,142,165,224,344,704}){var a=PanelLayout.fit(bottom);
    check(a.rows()>0,"at least one row");
    check(a.rowTop()+(a.rows()-1)*a.rowStep()+a.rowHeight()<=bottom-2,"row clips footer");
    if(a.compact())check(a.pagerY()+18<=a.rowTop(),"compact pager overlays row");
    else check(a.rowTop()+(a.rows()-1)*a.rowStep()+a.rowHeight()<=a.pagerY()-2,"list overlaps pager");
   }}
   }'''
  result=run(fixture);self.assertEqual(result.returncode,0,result.stderr)
 def test_only_clipped_sidebar_hits_removed(self):
  s=(src/'BrowserScreen.java').read_text()
  if 'private void clipPanelHits(' in s:clip=method(s,'private void clipPanelHits(')
  else:
   assert 'hits.removeIf(h->h.y<56||h.y+h.h>bottom-2)' in s
   clip='private void clipPanelHits(int first,int bottom){hits.removeIf(h->h.y<56||h.y+h.h>bottom-2);}'
  fixture='''import java.util.*; class Proof{
   record Hit(int y,int h){} final List<Hit> hits=new ArrayList<>();'''+clip+'''
   public static void main(String[] args){var p=new Proof();var nav=new Hit(30,20);var row=new Hit(62,20);
   p.hits.addAll(List.of(nav,row,new Hit(50,20),new Hit(98,20)));p.clipPanelHits(1,108);
   if(!p.hits.equals(List.of(nav,row)))throw new AssertionError("outside-clipped panel removes or retains wrong Hit");
   }}'''
  result=run(fixture);self.assertEqual(result.returncode,0,result.stderr)
 def test_webwall_video_does_not_overlap_status(self):
  s=(src/'WebControlScreen.java').read_text();layout=method(s,'private void layout()')
  fixture='''class Proof {
   static class W{int width=1,height=4;} W wall(){return new W();}
   static class T{int videoTop(){return 59;}} T toolbar=new T();
   int uiW(){return 360;}int uiH(){return 270;}int vx,vy,vw,vh;
   '''+layout+'''
   public static void main(String[] args){var p=new Proof();p.layout();
    if(p.vy+p.vh>p.uiH()-44)throw new AssertionError("web wall video under footer "+(p.vy+p.vh));
    if(p.vw<=0||p.vh<=0||p.vy<59)throw new AssertionError("bad content rect");
   }}'''
  result=run(fixture);self.assertEqual(result.returncode,0,result.stderr)
if __name__=='__main__':unittest.main(verbosity=2)
