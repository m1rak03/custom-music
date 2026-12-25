package ru.custommusic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import ru.custommusic.SpeakerBlock;
import ru.custommusic.SpeakerEntity;
import ru.custommusic.SpeakerFaceGeometry;
import ru.custommusic.SpeakerFaceGeometry.Control;

/** Three small mounted controls aligned with each original cabinet, never an audio visualizer. */
public final class SpeakerControlsRenderer implements BlockEntityRenderer<SpeakerEntity>{
 private static final ResourceLocation SURFACE=ResourceLocation.fromNamespaceAndPath("minecraft","textures/block/white_concrete.png");
 private final Map<SpeakerEntity,SpeakerFaceGeometry.Motion> motion=new WeakHashMap<>();
 public SpeakerControlsRenderer(BlockEntityRendererProvider.Context ignored){}
 @Override public int getViewDistance(){return 24;}
 @Override public AABB getRenderBoundingBox(SpeakerEntity e){return new AABB(e.getBlockPos()).inflate(.045);}
 @Override public void render(SpeakerEntity e,float partial,PoseStack ps,MultiBufferSource buffers,int light,int overlay){
   if(e.isRemoved()||e.getLevel()==null||!(e.getBlockState().getBlock() instanceof SpeakerBlock)){motion.remove(e);return;}
   var facing=e.getBlockState().getValue(SpeakerBlock.FACING);var c=SpeakerFaceGeometry.Cabinet.valueOf(e.equipment().name());
   if(c.plane()==0){var front=e.getBlockPos().relative(facing);var l=e.getLevel();
     if(!l.hasChunkAt(front)||!l.getBlockState(front).getCollisionShape(l,front).isEmpty())return;}
   var frame=motion.computeIfAbsent(e,k->new SpeakerFaceGeometry.Motion()).update((double)e.getLevel().getGameTime()+Math.clamp(partial,0,1.0f),
     new SpeakerFaceGeometry.Values(e.enabled,e.volumePercent,e.bassDb));
   var mesh=new RadioRenderer.Mesh(ps,buffers.getBuffer(RenderType.entityCutoutNoCull(SURFACE)),light,overlay);
   ps.pushPose();
   try{
     ps.translate(.5,0,.5);ps.mulPose(Axis.YP.rotationDegrees(switch(facing){case EAST->-90;case SOUTH->180;case WEST->90;default->0;}));
     ps.scale(1/16f,1/16f,1/16f);ps.translate(-8,c.y(),c.plane()-8);
     // A low graphite bezel avoids covering the speaker grille. Pixel coordinates and hit testing share one layout.
     mesh.box(3.60f,-1.25f,-.08f,12.40f,1.25f,-.015f,0x29323a);
     for(var key:Control.values()){
       ps.pushPose();
       try{
         ps.translate(16-key.u(),0,-.08);
         if(key==Control.ENABLE){
           ps.mulPose(Axis.XP.rotationDegrees((float)(-14+28*frame.power())));
           mesh.box(-.73f,-.75f,-.40f,.73f,.75f,-.09f,0x646e72);
           mesh.box(-.47f,.18f,-.44f,.47f,.42f,-.40f,e.enabled?0x93d8ba:0x263839);
         }else{
           boolean volume=key==Control.VOLUME;
           mesh.disc(.96f,.0f,.12f,0x6a6e68,0x222b30,false);
           ps.mulPose(Axis.ZP.rotationDegrees((float)(-130+260*(volume?frame.volume():frame.bass()))));
           mesh.disc(.78f,.12f,.45f,volume?0xb9844d:0x758d99,0x343b3e,true);
           mesh.box(-.085f,.17f,-.49f,.085f,.67f,-.45f,0xf2e5c4);
           if(!volume)mesh.box(.19f,.24f,-.49f,.30f,.51f,-.45f,0x26343e);
         }
       }finally{ps.popPose();}
     }
   }finally{ps.popPose();}
 }
}
