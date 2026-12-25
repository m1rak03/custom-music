package ru.custommusic.console;

/** Fixed-size 64 by 36 physical screen. Rendered only as original geometric pixels. */
public final class ConsoleFrame {
 public static final int W=64,H=36;
 public static final int[] PALETTE={
  0x111722,0x24364a,0x3c526d,0x678098,0xa5bed0,0xeaf0ec,0x794b44,0xbd6853,
  0xefaf73,0xffd98f,0x215b57,0x378c79,0x71c8a9,0xc3e7a5,0x584372,0x9278ba,
  0x142522,0x304837,0x536d3b,0x9aa85b,0x4c3b39,0x855e46,0xca9e73,0xdec8a8,
  0x16416d,0x216d99,0x4fb3cc,0xa4e1e9,0x8c2938,0xd54762,0xf2a4ad,0xffffff
 };
 private final byte[] pixels=new byte[W*H];
 public int get(int x,int y){return pixels[y*W+x];}
 public void clear(int c){java.util.Arrays.fill(pixels,(byte)Math.clamp(c,0,31));}
 public void rect(int x,int y,int w,int h,int c){
  int x0=Math.max(0,x),y0=Math.max(0,y),x1=(int)Math.clamp((long)x+w,0,W),y1=(int)Math.clamp((long)y+h,0,H);
  if(x0>=x1||y0>=y1)return;
  byte v=(byte)Math.clamp(c,0,31);
  for(int yy=y0;yy<y1;yy++)java.util.Arrays.fill(pixels,yy*W+x0,yy*W+x1,v);
 }
 public byte[] bytes(){return pixels.clone();}
 public static ConsoleFrame decode(byte[] data){
  if(data==null||data.length!=W*H)return null;
  var f=new ConsoleFrame();for(int i=0;i<data.length;i++){if(data[i]<0||data[i]>31)return null;f.pixels[i]=data[i];}return f;
 }
 public void digit(int x,int y,int digit,int color){
  int[] font={0x7b6f,0x2492,0x73e7,0x73cf,0x5bc9,0x79cf,0x79ef,0x7249,0x7bef,0x7bcf};
  int m=font[Math.clamp(digit,0,9)];for(int j=0;j<5;j++)for(int i=0;i<3;i++)if((m&(1<<(14-j*3-i)))!=0)rect(x+i,y+j,1,1,color);
 }
}
