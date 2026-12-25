package ru.custommusic.client;

import ru.custommusic.RadioPanelLayout;
import ru.custommusic.RadioPresets;
import java.util.ArrayList;
import java.util.List;

/** Original 32-unit engraving and stepped control surfaces, shared with the offline art preview.
 * Drawings use the same facing/projection as the existing radio hit zones. No gameplay or audio state is changed. */
final class RadioFaceStyle {
 static final int PANEL=0x293535,WELL=0x172221,COPPER=0xb67e48,GOLD=0xe6b978,
     IVORY=0xf5ebca,TEAL=0x84b9a3,DARK=0x192726,STEEL=0x8eaaa4,
     KEY_EMPTY=0x394b48,KEY_SAVED=0x547b6d,KEY_ACTIVE=0xd6a368;
 record Piece(double x0,double y0,double x1,double y1,float back,float front,int color){
   Piece{new RadioPanelLayout.Rect(x0,y0,x1,y1);if(!Float.isFinite(back)||!Float.isFinite(front)||back<0||front<back||front>.055f)throw new IllegalArgumentException("Invalid control depth");}
 }
 private RadioFaceStyle(){}
 static List<Piece> glyphs(String text,double x,double y,double size,float depth,int color){
   if(text==null||text.isEmpty()||!Double.isFinite(size)||size<=0)throw new IllegalArgumentException("Invalid label");
   var result=new ArrayList<Piece>();
   int offset=0;
   for(int i=0;i<text.length();i++){
    int width=glyphWidth(text.charAt(i));
    String form=switch(text.charAt(i)){
     case '0'->"111101101101111";case '1'->"010110010010111";case '2'->"111001111100111";
     case '3'->"111001111001111";case '4'->"101101111001001";case '5'->"111100111001111";
     case '6'->"111100111101111";case '7'->"111001010010010";case '8'->"111101111101111";
     case '9'->"111101111001111";case '.'->"000000000000010";
     case 'F'->"111100110100100";case 'M'->"1000111011101011000110001";case 'H'->"101101111101101";
     case 'Z'->"111001010100111";case 'z'->"000111010100111";case 'V'->"101101101101010";case 'O'->"111101101101111";
     case 'L'->"100100100100111";case 'P'->"110101110100100";case 'W'->"1000110001101011010101010";
     case 'R'->"110101110101101";case 'T'->"111010010010010";case 'U'->"101101101101111";
     case 'N'->"1000111001101011001110001";case 'E'->"111100110100111";
     case '+'->"000010111010000";case '-'->"000000111000000";
     default->throw new IllegalArgumentException("Unsupported panel glyph");
    };
    for(int row=0;row<5;row++)for(int col=0;col<width;){
      if(form.charAt(row*width+col)=='0'){col++;continue;}
      int end=col+1;while(end<width&&form.charAt(row*width+end)=='1')end++;
      double u=x+(offset+col)*size,v=y+row*size;
      result.add(new Piece(u,v,x+(offset+end)*size,v+size,depth,depth,color));col=end;
    }
    offset+=width+1;
   }return List.copyOf(result);
 }
 private static void box(List<Piece> out,double x,double y,double X,double Y,float back,float front,int color){out.add(new Piece(x,y,X,Y,back,front,color));}
 private static void plate(List<Piece> out,double x,double y,double X,double Y,int color){box(out,x,y,X,Y,.001f,.005f,color);}
 private static int glyphWidth(char ch){return ch=='M'||ch=='N'||ch=='W'?5:3;}
 private static void label(List<Piece> o,String text,double center,double y,double size,float depth,int color){
   int width=text.length()-1;for(int i=0;i<text.length();i++)width+=glyphWidth(text.charAt(i));
   o.addAll(glyphs(text,center-width*size/2,y,size,depth,color));
 }
 static String frequency(int tenths){int f=Math.clamp(tenths,RadioPresets.MIN_FREQUENCY,RadioPresets.MAX_FREQUENCY);return f/10+"."+f%10;}
 private static final List<Piece> FIXED=makeFixed();
 static List<Piece> fixed(){return FIXED;}
 private static List<Piece> makeFixed(){
  var a=new ArrayList<Piece>();
  // Fine copper inset on the original walnut cabinet. All old painted lettering sits behind this mask.
  plate(a,2.7,.85,29.3,3.8,WELL);
  box(a,3.1,1.15,8.35,3.5,.005f,.008f,COPPER);
  label(a,"FM",5.725,1.35,.37,.009f,DARK);
  label(a,"MHz",25.7,1.42,.34,.007f,TEAL);
  plate(a,3.0,4.0,29.0,10.0,COPPER);
  box(a,3.25,4.27,28.75,9.73,.005f,.008f,WELL);
  // Mark the rail using the existing virtual frequencies, never fabricated signal strength.
  box(a,3.40,8.30,28.60,8.45,.008f,.009f,TEAL);
  for(int f=880;f<=1080;f+=10){
    boolean major=f==880||f==940||f==1000||f==1080;double x=needleX((f-875)/205d),h=major?.90:.45;
    box(a,x-.055,8.30-h,x+.055,8.30,.009f,.009f,major?IVORY:TEAL);
  }
  for(int f:new int[]{880,940,1000,1080}){
    double x=Math.clamp(needleX((f-875)/205d),4.6,27.0);
    label(a,Integer.toString(f/10),x,4.69,.28,.009f,IVORY);
  }
  plate(a,3.0,19.02,29.0,20.86,PANEL);
  label(a,"VOL",7.5,19.11,.32,.007f,IVORY);
  label(a,"PWR",16,19.11,.32,.007f,IVORY);
  label(a,"TUNE",24.5,19.11,.32,.007f,IVORY);
  return List.copyOf(a);
 }
 static List<Piece> header(int tenths){
   var a=new ArrayList<Piece>();
   // The number updates immediately from committed metadata; the needle eases to its actual new position.
   label(a,frequency(tenths),16.6,1.16,.43,.007f,IVORY);return List.copyOf(a);
 }
 static double needleX(double value){return 3.40+25.20*Math.clamp(value,0,1);}
 static List<Piece> dial(double value){
   double x=needleX(value);var a=new ArrayList<Piece>();
   box(a,x-.18,6.42,x+.18,9.33,.009f,.014f,DARK);
   box(a,x-.083,6.37,x+.083,9.41,.014f,.017f,GOLD);
   box(a,x-.32,9.10,x+.32,9.42,.014f,.019f,GOLD);
   return List.copyOf(a);
 }
 static float presetDepth(double depression){return (float)(.038-.019*Math.clamp(depression,0,1));}
 static List<Piece> preset(int index,double depression,boolean occupied,boolean selected){
   var r=RadioPanelLayout.PRESETS.get(index);double x=r.x0(),y=r.y0(),X=r.x1(),Y=r.y1();
   var a=new ArrayList<Piece>();float depth=presetDepth(depression);
   plate(a,x,y,X,Y,WELL);
   // Three-level sculpted cap with softened (stepped) corners, not a painted flat square.
   box(a,x+.16,y+.65,X-.16,Y-.65,.005f,depth-.008f,COPPER);
   box(a,x+.48,y+.32,X-.48,Y-.32,.005f,depth-.005f,COPPER);
   int fill=selected?KEY_ACTIVE:occupied?KEY_SAVED:KEY_EMPTY;
   box(a,x+.44,y+.71,X-.44,Y-.71,depth-.005f,depth,fill);
   box(a,x+.72,y+.43,X-.72,y+.71,depth-.005f,depth,fill);
   box(a,x+.72,Y-.71,X-.72,Y-.43,depth-.005f,depth,fill);
   // Real numerals, not tally marks; current selection is also encoded by cap depression.
   label(a,Integer.toString(index+1),r.centerX(),y+.94,.46,depth+.002f,selected?DARK:IVORY);
   box(a,x+1.05,Y-.96,X-1.05,Y-.68,depth+.001f,depth+.003f,selected?IVORY:occupied?TEAL:DARK);
   return List.copyOf(a);
 }
}
