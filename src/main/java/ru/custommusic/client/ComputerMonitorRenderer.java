package ru.custommusic.client;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.*;
import ru.custommusic.*;
/** R4 physical 12×8 face. Only the game lease is rendered; the paired workstation keeps its own priority. */
public final class ComputerMonitorRenderer implements BlockEntityRenderer<ComputerMonitorEntity>{
 public ComputerMonitorRenderer(BlockEntityRendererProvider.Context context){}
 @Override public void render(ComputerMonitorEntity e,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
  var frame=e.consoleFrame();var player=Minecraft.getInstance().player;
  if(frame==null||!e.consoleView(player))return;
  GameConsoleDisplay.drawFrame(frame,e.getBlockState().getValue(ComputerMonitorBlock.FACING),.75,.5,.625,-.202f,100,pose,buffers);
 }
}
