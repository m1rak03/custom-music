package ru.custommusic.client;
import ru.custommusic.DesktopFrameCodec;
import net.minecraft.client.renderer.texture.DynamicTexture;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.*;
import org.lwjgl.system.MemoryUtil;
/** One bounded direct upload buffer per viewed stream; no per-pixel NativeImage calls. */
public final class StreamTexture implements AutoCloseable {
 private DynamicTexture texture;private java.nio.IntBuffer pixels;private int width,height;
 public static void bind(int texture){RenderSystem.bindTexture(0);RenderSystem.bindTexture(texture);}
 public int getId(){return texture==null?0:texture.getId();}
 double aspect(){return ProjectionPicture.captureAspect(width,height);}
 public void upload(DesktopFrameCodec.Frame frame){
  RenderSystem.assertOnRenderThread();if(texture==null||width!=frame.width()||height!=frame.height()){close();width=frame.width();height=frame.height();texture=new DynamicTexture(width,height,true);pixels=MemoryUtil.memAllocInt(width*height);}
  pixels.clear();for(int c:frame.rgb())pixels.put(c|0xff000000);pixels.flip();int old=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D),alignment=GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT),row=GL11.glGetInteger(GL12.GL_UNPACK_ROW_LENGTH),skipX=GL11.glGetInteger(GL12.GL_UNPACK_SKIP_PIXELS),skipY=GL11.glGetInteger(GL12.GL_UNPACK_SKIP_ROWS),pbo=GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
  try{GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER,0);GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT,4);GL11.glPixelStorei(GL12.GL_UNPACK_ROW_LENGTH,0);GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_PIXELS,0);GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_ROWS,0);bind(texture.getId());GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D,0,0,0,width,height,GL12.GL_BGRA,GL11.GL_UNSIGNED_BYTE,pixels);}finally{GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT,alignment);GL11.glPixelStorei(GL12.GL_UNPACK_ROW_LENGTH,row);GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_PIXELS,skipX);GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_ROWS,skipY);GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER,pbo);bind(old);}
 }
 public void close(){if(texture!=null){texture.close();texture=null;}if(pixels!=null){MemoryUtil.memFree(pixels);pixels=null;}}
}
