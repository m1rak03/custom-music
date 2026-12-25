"""Offline check of actual source selector wiring. Native GameTests cover real blocks/power."""
from pathlib import Path
import re
import subprocess
import tempfile
import unittest

J=Path(__file__).resolve().parents[1]/'src/main/java/ru/custommusic'
def read(name):return (J/name).read_text()

class ComputerSourceNavigation(unittest.TestCase):
    def test_existing_previous_and_next_buttons_dispatch_distinct_commands(self):
        screen=read('client/ComputerScreen.java')
        previous=re.search(r'button\(g,w,x,selectY,31,"<",\(\)->\{if\(audio\)command\(([^)]+)\)',screen)[1]
        forward=re.search(r'button\(g,w,x\+usable-33,selectY,33,">",\(\)->\{if\(audio\)command\(([^)]+)\)',screen)[1]
        self.assertNotEqual(previous,forward,'left audio target arrow must not advance to the next source')
        self.assertEqual(previous,'AudioSourceNavigation.PREVIOUS')
        self.assertEqual(forward,'AudioSourceNavigation.NEXT')
        server=read('ComputerEntity.java')
        self.assertIn('AudioSourceNavigation.step(sources,selectedSource,command==AudioSourceNavigation.PREVIOUS)',server)

    def test_actual_navigation_policy_wraps_handles_empty_and_missing_selection(self):
        actual=read('AudioSourceNavigation.java').replace('package ru.custommusic;','').replace('public final class AudioSourceNavigation','final class AudioSourceNavigation')
        probe="""import java.util.*;
class SourceNavigationProbe {
 static void eq(String name,Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError(name+": "+actual);}
 public static void main(String[] args){
  var items=List.of("one","two","three");
  eq("previous wraps","three",AudioSourceNavigation.step(items,"one",true));
  eq("next wraps","one",AudioSourceNavigation.step(items,"three",false));
  eq("previous moves back","one",AudioSourceNavigation.step(items,"two",true));
  eq("next moves forward","three",AudioSourceNavigation.step(items,"two",false));
  eq("null initial forward","one",AudioSourceNavigation.step(items,null,false));
  eq("null initial backward","three",AudioSourceNavigation.step(items,null,true));
  eq("removed source forward","one",AudioSourceNavigation.step(items,"lost",false));
  eq("removed source backward","three",AudioSourceNavigation.step(items,"lost",true));
  eq("empty",null,AudioSourceNavigation.step(List.of(),"lost",false));
  eq("single wraps","one",AudioSourceNavigation.step(List.of("one"),"one",true));
  eq("forward ID",15,AudioSourceNavigation.NEXT);eq("previous ID",3,AudioSourceNavigation.PREVIOUS);
 }
}
"""
        actual=actual.replace('import java.util.List;','')
        with tempfile.TemporaryDirectory() as d:
            source=Path(d)/'SourceNavigationProbe.java';source.write_text(probe+actual)
            result=subprocess.run(['java',str(source)],cwd=d,capture_output=True,text=True)
            self.assertEqual(result.returncode,0,result.stderr)

    def test_disconnected_live_server_player_cannot_keep_a_station_menu(self):
        menu=read('ComputerMenu.java')
        self.assertIn('server.hasDisconnected()',menu)
        self.assertIn('!server.isFakePlayer()',menu)
        self.assertIn('stillValid(p)&&computer().allowed(p)',menu)

if __name__=='__main__':unittest.main()
