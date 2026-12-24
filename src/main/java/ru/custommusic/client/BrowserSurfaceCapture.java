package ru.custommusic.client;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import ru.custommusic.*;
import org.lwjgl.opengl.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** GPU downsampling and reusable readback surfaces. Only changed Chromium frames are encoded. */
public final class BrowserSurfaceCapture {
 private static final Map<Object,Long> REVISIONS=Collections.synchronizedMap(new WeakHashMap<>());
 private static final Map<BrowserScreen,Target> TARGETS=new IdentityHashMap<>();
 public static long revision(BrowserScreen browser){return REVISIONS.getOrDefault(browser.surfaceRenderer(),0L);}
 public static boolean ready(Object renderer){return REVISIONS.getOrDefault(renderer,0L)>0;}
 public static void dirty(Object renderer){synchronized(REVISIONS){REVISIONS.put(renderer,REVISIONS.getOrDefault(renderer,0L)+1);}}
 public static void release(BrowserScreen browser){var target=TARGETS.remove(browser);if(target!=null)target.close();}
 public static int[] rgb(BrowserScreen browser){var frame=capture(browser,DesktopFrameCodec.WIDTH,DesktopFrameCodec.HEIGHT);return frame==null?null:frame.rgb();}
 public static DesktopFrameCodec.Frame capture(BrowserScreen browser,int width,int height){return capture(browser,width,height,null);}
 public static DesktopFrameCodec.Frame capture(BrowserScreen browser,int width,int height,VideoSessions.Frame crop){
  RenderSystem.assertOnRenderThread();int source=browser.browserTextureId();if(source<=0)return null;
  var target=TARGETS.get(browser);if(target==null||target.width!=width||target.height!=height)target=replaceTarget(TARGETS,browser,()->new Target(width,height),Target::close);
  long revision=REVISIONS.getOrDefault(browser.surfaceRenderer(),0L),now=System.nanoTime();if(target.revision==revision&&java.util.Objects.equals(target.crop,crop)&&now-target.captured<1_000_000_000L)return null;
  int oldTexture=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D),read=GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING),draw=GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);boolean scissor=GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
  try{StreamTexture.bind(source);int w=GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D,0,GL11.GL_TEXTURE_WIDTH),h=GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D,0,GL11.GL_TEXTURE_HEIGHT);if(w<1||h<1||w>4096||h>4096)return null;
   GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,target.read);GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER,GL30.GL_COLOR_ATTACHMENT0,GL11.GL_TEXTURE_2D,source,0);
   GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,target.draw);GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER,GL30.GL_COLOR_ATTACHMENT0,GL11.GL_TEXTURE_2D,target.texture,0);
   if(GL30.glCheckFramebufferStatus(GL30.GL_READ_FRAMEBUFFER)!=GL30.GL_FRAMEBUFFER_COMPLETE||GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER)!=GL30.GL_FRAMEBUFFER_COMPLETE)return null;
   GL11.glDisable(GL11.GL_SCISSOR_TEST);int sx=0,sy=0,ex=w,ey=h,dx=0,dy=0,dw=width,dh=height;if(crop!=null&&crop.valid()){sx=Math.clamp((int)(crop.u0()*w),0,w-1);sy=Math.clamp((int)(crop.v0()*h),0,h-1);ex=Math.clamp((int)(crop.u1()*w),sx+1,w);ey=Math.clamp((int)(crop.v1()*h),sy+1,h);double scale=Math.min(width/(double)(ex-sx),height/(double)(ey-sy));dw=Math.max(1,(int)((ex-sx)*scale));dh=Math.max(1,(int)((ey-sy)*scale));dx=(width-dw)/2;dy=(height-dh)/2;float[] clear=new float[4];GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE,clear);GL11.glClearColor(0,0,0,1);GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);GL11.glClearColor(clear[0],clear[1],clear[2],clear[3]);}GL30.glBlitFramebuffer(sx,sy,ex,ey,dx,dy,dx+dw,dy+dh,GL11.GL_COLOR_BUFFER_BIT,GL11.GL_LINEAR);target.crop=crop;
   int[] rgb=readPixels(target);for(int i=0;i<rgb.length;i++){int c=rgb[i];rgb[i]=((c&255)<<16)|(c&0xff00)|((c>>>16)&255);}target.revision=revision;target.captured=now;return new DesktopFrameCodec.Frame(width,height,rgb);
  }finally{GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,read);GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,draw);if(scissor)GL11.glEnable(GL11.GL_SCISSOR_TEST);StreamTexture.bind(oldTexture);}
 }
 /** Remove a retired target before disposing or allocating its replacement. A failed
  * adaptive resize leaves no dangling closed entry and can retry on the next capture. */
 static <K,V> V replaceTarget(Map<K,V> targets,K key,Supplier<V> create,Consumer<V> close){
  V old=targets.remove(key);if(old!=null)close.accept(old);
  V replacement=create.get();targets.put(key,replacement);return replacement;
 }
 // Other renderers may leave a pixel buffer or a non-default row layout bound.
 private static int[] readPixels(Target target){
  int buffer=GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
  int alignment=GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT);
  int row=GL11.glGetInteger(GL11.GL_PACK_ROW_LENGTH);
  int skipX=GL11.glGetInteger(GL11.GL_PACK_SKIP_PIXELS);
  int skipY=GL11.glGetInteger(GL11.GL_PACK_SKIP_ROWS);
  try{
   GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER,0);
   GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT,4);
   GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH,0);
   GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS,0);
   GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS,0);
   StreamTexture.bind(target.texture);
   target.pixels.downloadTexture(0,false);
   return target.pixels.getPixelsRGBA();
  }finally{
   GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT,alignment);
   GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH,row);
   GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS,skipX);
   GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS,skipY);
   GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER,buffer);
  }
 }
 private static final class Target {final int width,height,texture,read,draw;final NativeImage pixels;VideoSessions.Frame crop;long revision=-1,captured;
  Target(int width,int height){
   this.width=width;this.height=height;
   int old=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D),createdTexture=0,createdRead=0,createdDraw=0;NativeImage createdPixels=null;
   try{
    try{createdTexture=GL11.glGenTextures();RenderSystem.bindTexture(createdTexture);GL11.glTexImage2D(GL11.GL_TEXTURE_2D,0,GL11.GL_RGBA8,width,height,0,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,(java.nio.ByteBuffer)null);GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MIN_FILTER,GL11.GL_LINEAR);GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER,GL11.GL_LINEAR);}
    finally{RenderSystem.bindTexture(old);}
    createdRead=GL30.glGenFramebuffers();createdDraw=GL30.glGenFramebuffers();createdPixels=new NativeImage(width,height,false);
   }catch(RuntimeException|Error failure){
    if(createdPixels!=null)createdPixels.close();
    if(createdTexture!=0)GL11.glDeleteTextures(createdTexture);
    if(createdRead!=0)GL30.glDeleteFramebuffers(createdRead);
    if(createdDraw!=0)GL30.glDeleteFramebuffers(createdDraw);
    throw failure;
   }
   texture=createdTexture;read=createdRead;draw=createdDraw;pixels=createdPixels;
  }
  void close(){pixels.close();GL11.glDeleteTextures(texture);GL30.glDeleteFramebuffers(read);GL30.glDeleteFramebuffers(draw);}
 }
}
