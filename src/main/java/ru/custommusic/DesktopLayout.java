package ru.custommusic;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Small public window geometry. No browser URLs, tabs, files, keystrokes or pixels. */
public final class DesktopLayout {
 public static final int MAX_WINDOWS=7;
 public record Window(int app,int x,int y,int width,int height,boolean minimized) {
  public boolean valid(){return DesktopPresentation.valid(app)&&x>=0&&x<=1000&&y>=0&&y<=1000
    &&width>=1&&height>=1&&x+width<=1000&&y+height<=1000;}
 }
 private DesktopLayout(){}
 public static String encode(List<Window> windows){
  if(windows==null||windows.size()>MAX_WINDOWS)return "";
  StringBuilder out=new StringBuilder();var apps=new HashSet<Integer>();
  for(var w:windows){if(w==null||!w.valid()||!apps.add(w.app()))return "";
   if(!out.isEmpty())out.append(';');
   out.append(w.app()).append(',').append(w.x()).append(',').append(w.y()).append(',')
      .append(w.width()).append(',').append(w.height()).append(',').append(w.minimized()?1:0);
  }
  return out.toString();
 }
 /** Reject the *whole* malformed packet; never render partially trusted input. */
 public static List<Window> decode(String text){
  if(text==null||text.isEmpty())return List.of();
  if(text.length()>224)return List.of();
  String[] rows=text.split(";",-1);
  if(rows.length>MAX_WINDOWS)return List.of();
  var result=new ArrayList<Window>();var apps=new HashSet<Integer>();
  try {for(String row:rows){String[] cols=row.split(",",-1);if(cols.length!=6)return List.of();
   int[] n=new int[6];for(int i=0;i<6;i++){if(cols[i].length()>4||cols[i].isEmpty())return List.of();
    for(int j=0;j<cols[i].length();j++)if(cols[i].charAt(j)<'0'||cols[i].charAt(j)>'9')return List.of();
    n[i]=Integer.parseInt(cols[i]);}
   if(n[5]>1)return List.of();var w=new Window(n[0],n[1],n[2],n[3],n[4],n[5]==1);
   if(!w.valid()||!apps.add(w.app()))return List.of();result.add(w);
  }}catch(NumberFormatException e){return List.of();}
  return List.copyOf(result);
 }
 /** Canonical, length-limited wire representation for client-to-server updates. */
 public static String validated(String text){var rows=decode(text);return text!=null&&(text.isEmpty()||!rows.isEmpty())?encode(rows):null;}
}
