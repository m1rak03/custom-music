"""Run actual display and web wall renderer Java with deterministic stubbed GL state.
No Minecraft GPU is present; state/pose call contracts are tested, not rendering quality."""
from pathlib import Path
import tempfile, subprocess, re, unittest
SRC=Path(__file__).resolve().parents[1]/'src/main/java/ru/custommusic/client'
def stripped(name):
 s=(SRC/name).read_text()
 s=re.sub(r'package [^;]+;|import [^;]+;|public final class ',lambda m:'final class ' if m[0]=='public final class ' else '',s)
 return s.replace('org.lwjgl.opengl.','').replace('net.minecraft.client.Minecraft','Minecraft')
STUBS=r'''
import java.util.*;
import java.util.function.Supplier;
class GL13 {static final int GL_ACTIVE_TEXTURE=1,GL_TEXTURE0=20;static void glActiveTexture(int n){GL11.active=n;}}
class GL11 {
 static final int GL_TEXTURE_BINDING_2D=2,GL_CULL_FACE=3,GL_DEPTH_TEST=4,GL_BLEND=5;
 static int active=21;static Map<Integer,Integer> bindings=new HashMap<>();static boolean cull=false,depth=false,blend=true;
 static int glGetInteger(int k){return k==GL13.GL_ACTIVE_TEXTURE?active:bindings.getOrDefault(active,0);}
 static boolean glIsEnabled(int k){return k==GL_CULL_FACE?cull:k==GL_DEPTH_TEST?depth:blend;}
}
class ShaderInstance {}
class RenderSystem {
 static int tex=71; static ShaderInstance shader=new ShaderInstance(); static float[] color={.2f,.3f,.4f,.5f};
 static void activeTexture(int n){GL13.glActiveTexture(n);} static void bindTexture(int id){GL11.bindings.put(GL11.active,id);}
 static int getShaderTexture(int unit){return tex;} static void setShaderTexture(int unit,int t){tex=t;}
 static ShaderInstance getShader(){return shader;} static void setShader(Supplier<ShaderInstance> s){shader=s.get();}
 static float[] getShaderColor(){return color;} static void setShaderColor(float a,float b,float c,float d){color=new float[]{a,b,c,d};}
 static void disableCull(){GL11.cull=false;} static void enableCull(){GL11.cull=true;}
 static void enableDepthTest(){GL11.depth=true;} static void disableDepthTest(){GL11.depth=false;}
 static void enableBlend(){GL11.blend=true;} static void disableBlend(){GL11.blend=false;}
}
class StreamTexture {static void bind(int t){RenderSystem.bindTexture(0);RenderSystem.bindTexture(t);}}
class PoseStack {int depth; void pushPose(){depth++;} void popPose(){depth--;}; void translate(double x,double y,double z){} void mulPose(Object q){} Pose last(){return new Pose();}static class Pose{Object pose(){return new Object();}}}
class Axis {static final Axis YP=new Axis(); Object rotationDegrees(float angle){return new Object();}}
class MultiBufferSource {static class BufferSource extends MultiBufferSource {void endBatch(){}}}
interface BlockEntityRenderer<T>{}
class BlockEntityRendererProvider {static class Context{}}
enum Direction {NORTH,EAST,SOUTH,WEST}
class BlockState {Direction getValue(Object o){return Direction.NORTH;}}
class WebDisplayBlock{static final Object FACING=new Object();}
class DisplayBlock{static final Object FACING=new Object();}
class Minecraft{Object player=new Object();static Minecraft getInstance(){return new Minecraft();}}
class WebDisplayEntity {int width=4,height=3;UUID surface=UUID.randomUUID();boolean controller(){return true;}BlockState getBlockState(){return new BlockState();}boolean isRemoved(){return false;}Object getLevel(){return this;}}
class WebWallClient {static int id=42;static void observe(WebDisplayEntity e,boolean b){} static int texture(UUID s){return id;}}
class DisplayEntity{
 boolean enabled=true;int brightness=100,aspect=0,presentedApp=-1;UUID computerId=UUID.randomUUID();List<Integer> presentedLayout=List.of();
 CinemaNotice cinemaNotice=new CinemaNotice();boolean canView(Object p){return true;}boolean hasSharedVideo(){return false;}BlockState getBlockState(){return new BlockState();}boolean isRemoved(){return false;}Object getLevel(){return this;}
}
class CinemaNotice {int phase(Object o){return 0;}}
class DisplayPhysicalRenderer {static void draw(Object... args){}}
enum DisplayType {OLD,CHANNELS,NEW;double width=2,height=2;static DisplayType of(BlockState s){return NEW;}}
class DisplayVisualPolicy {static boolean content(boolean e,int b,boolean p){return e&&b>0&&p;}static VideoFit.Size consoleFit(double w,double h,int aspect){return VideoFit.fit(w,h,aspect,16d/9);}}
class CinemaWaitingCard {static void draw(Object... args){}}
class DesktopRelayClient {static int id;static void observe(DisplayEntity e){}static boolean isPublishing(UUID id){return false;}static int textureFor(DisplayEntity e){return id;}static double textureAspect(DisplayEntity e,int t){return 1;}}
class VideoSessions {record Frame(float u0,float v0,float u1,float v1,double aspect){boolean valid(){return true;}} static class Browser{int browserTextureId(){return 0;}} static class Session{Browser browser=new Browser();Frame frame=null;}static Session forDisplay(DisplayEntity e){return null;}}
class DesktopLocalCapture {static int textureFor(DisplayEntity e){return 0;}static double textureAspect(int id){return 1;}}
class DesktopPresentation {static final int BROWSER=0;}
class DesktopPresentationRenderer {static void draw(Object... args){}}
class LocalSubtitleRenderer {static void draw(Object... args){}}
class VideoFit {record Size(double width,double height){}static Size fit(double w,double h,int ar,double a){return new Size(w,h);}}
class GameRenderer {static ShaderInstance getPositionTexColorShader(){return new ShaderInstance();}static ShaderInstance getPositionColorShader(){return new ShaderInstance();}}
class VertexFormat{enum Mode{QUADS}}
class DefaultVertexFormat {static final Object POSITION_TEX_COLOR=new Object(),POSITION_COLOR=new Object();}
class Tesselator {static Tesselator getInstance(){return new Tesselator();}Builder begin(VertexFormat.Mode m,Object f){return new Builder();}}
class Builder {Builder addVertex(Object m,float x,float y,float z){return this;}Builder setUv(float u,float v){return this;}Builder setColor(int a,int b,int c,int d){return this;}Object buildOrThrow(){return this;}}
class BufferUploader {static int failAt,draws;static void drawWithShader(Object o){if(++draws==failAt)throw new IllegalStateException("simulated draw failure");}}
'''
MAIN=r'''
class Proof {
 static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 static void run(boolean web,int failAt,boolean signal,boolean cull,boolean depth,boolean blend){
   GL11.active=21;GL11.bindings.clear();GL11.bindings.put(20,111);GL11.bindings.put(21,222);
   GL11.cull=cull;GL11.depth=depth;GL11.blend=blend;RenderSystem.tex=71;ShaderInstance shader=new ShaderInstance();RenderSystem.shader=shader;
   RenderSystem.color=new float[]{.2f,.3f,.4f,.5f};float[] col=RenderSystem.color.clone();
   var p=new PoseStack();BufferUploader.failAt=failAt;BufferUploader.draws=0;WebWallClient.id=signal?42:0;DesktopRelayClient.id=signal?43:0;boolean caught=false;
   try{if(web)new WebDisplayRenderer(null).render(new WebDisplayEntity(),0,p,new MultiBufferSource.BufferSource(),0,0);
     else new DisplayRenderer(null).render(new DisplayEntity(),0,p,new MultiBufferSource.BufferSource(),0,0);
   }catch(IllegalStateException ex){if(!"simulated draw failure".equals(ex.getMessage()))throw ex;caught=true;}
   check(caught==(failAt!=0),"exception handling");
   String name=(web?"web":"TV")+" failAt="+failAt+" content="+signal;
   check(p.depth==0,name+" leaked pose");
   check(GL11.cull==cull&&GL11.depth==depth&&GL11.blend==blend,name+" leaked cull/depth/blend state");
   check(GL11.active==21&&GL11.bindings.get(20)==111&&GL11.bindings.get(21)==222,name+" leaked active unit/binding");
   check(Arrays.equals(col,RenderSystem.color)&&RenderSystem.tex==71&&RenderSystem.shader==shader,name+" leaked shader/texture/color");
 }
 public static void main(String[] args){boolean web=args[0].equals("web");for(boolean signal:List.of(false,true))for(boolean initial:List.of(false,true)){run(web,0,signal,initial,initial,!initial);run(web,1,signal,initial,initial,!initial);if(!web&&signal)run(false,2,true,initial,initial,!initial);}}
}
'''
class PictureState(unittest.TestCase):
 def exercise(self,kind):
  with tempfile.TemporaryDirectory() as td:
   path=Path(td)/'Proof.java'
   actual=[stripped('WebDisplayRenderer.java'),stripped('DisplayRenderer.java')]
   helper=SRC/'PictureRenderState.java'
   if helper.exists():actual.append(stripped(helper.name))
   path.write_text(STUBS+'\n'+'\n'.join(actual)+'\n'+MAIN)
   compile=subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main',str(path)],cwd=td,capture_output=True,text=True)
   self.assertEqual(compile.returncode,0,compile.stderr)
   result=subprocess.run(['java','-cp',td,'Proof',kind],cwd=td,capture_output=True,text=True)
   self.assertEqual(result.returncode,0,result.stderr)
 def test_web_wall_restoration(self):self.exercise('web')
 def test_tv_restoration(self):self.exercise('TV')
if __name__=='__main__':unittest.main(verbosity=2)
