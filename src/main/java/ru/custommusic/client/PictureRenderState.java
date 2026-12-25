package ru.custommusic.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

/** Direct screen quads borrow GL state from the world renderer (including unit zero). */
final class PictureRenderState implements AutoCloseable {
 private final int active=GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
 private final boolean cull=GL11.glIsEnabled(GL11.GL_CULL_FACE),depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST),blend=GL11.glIsEnabled(GL11.GL_BLEND);
 private final float[] color=RenderSystem.getShaderColor().clone();
 private final int shaderTexture=RenderSystem.getShaderTexture(0);
 private final ShaderInstance shader=RenderSystem.getShader();
 private final int binding;
 PictureRenderState(){
  RenderSystem.activeTexture(GL13.GL_TEXTURE0);GL13.glActiveTexture(GL13.GL_TEXTURE0);
  binding=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
 }
 @Override public void close(){
  RenderSystem.activeTexture(GL13.GL_TEXTURE0);GL13.glActiveTexture(GL13.GL_TEXTURE0);StreamTexture.bind(binding);
  RenderSystem.setShaderTexture(0,shaderTexture);if(shader!=null)RenderSystem.setShader(()->shader);
  RenderSystem.setShaderColor(color[0],color[1],color[2],color[3]);
  if(cull)RenderSystem.enableCull();else RenderSystem.disableCull();
  if(depth)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();
  if(blend)RenderSystem.enableBlend();else RenderSystem.disableBlend();
  RenderSystem.activeTexture(active);GL13.glActiveTexture(active);
 }
}
