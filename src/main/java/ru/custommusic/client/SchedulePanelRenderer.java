package ru.custommusic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import ru.custommusic.*;

@EventBusSubscriber(modid=CustomMusic.ID,bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class SchedulePanelRenderer implements BlockEntityRenderer<ScheduleControllerEntity> {
    private static final ResourceLocation MATERIAL=ResourceLocation.fromNamespaceAndPath("minecraft","textures/block/white_concrete.png");
    private final Map<ScheduleControllerEntity,ArmMotion> motion=new WeakHashMap<>();
    private static final class ArmMotion {
        double at=Double.NaN,value;
        double update(double t,boolean armed){
            double dest=armed?1:0,dt=t-at;at=t;
            if(!Double.isFinite(dt)||dt<0||dt>20)return value=dest;
            return value=dest+(value-dest)*Math.exp(-dt/1.7);
        }
    }
    public SchedulePanelRenderer(BlockEntityRendererProvider.Context ignored){}
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event){
        event.registerBlockEntityRenderer(CustomMusic.SCHEDULE_ENTITY.get(),SchedulePanelRenderer::new);
    }
    @Override public int getViewDistance(){return 32;}
    @Override public void render(ScheduleControllerEntity e,float partial,PoseStack ps,MultiBufferSource buffers,int light,int overlay){
        var level=e.getLevel();var state=e.getBlockState();
        if(e.isRemoved()||level==null||!(state.getBlock() instanceof ScheduleControllerBlock)){motion.remove(e);return;}
        var f=SchedulePanelGeometry.Facing.valueOf(state.getValue(ScheduleControllerBlock.FACING).name());
        double t=level.getGameTime()+Math.clamp(partial,0,1);
        double arm=motion.computeIfAbsent(e,k->new ArmMotion()).update(t,state.getValue(ScheduleControllerBlock.ARMED));
        var mesh=new RadioRenderer.Mesh(ps,buffers.getBuffer(RenderType.entityCutoutNoCull(MATERIAL)),light,overlay);
        ps.pushPose();
        try{
            ps.translate(.5,0,.5);ps.mulPose(Axis.YP.rotationDegrees((float)SchedulePanelGeometry.yaw(f)));
            ps.scale(1/16f,1/16f,1/16f);ps.translate(-8,0,-8);
            long day=level.getDayTime();
            hand(ps,mesh,SchedulePanelGeometry.hourDegrees(day),2.2f,.20f,5.11f,0xc9a16e);
            hand(ps,mesh,SchedulePanelGeometry.minuteDegrees(day),3.35f,.12f,5.26f,0xebe9ca);
            mesh.box(7.2f,5.26f,6.2f,7.8f,5.48f,6.8f,0x598476);
            for(int i=0;i<12;i++){
                double a=i*Math.PI/6;float x=(float)(7.5+3.67*Math.sin(a)),z=(float)(6.5-3.67*Math.cos(a)),w=i%3==0?.18f:.095f;
                mesh.box(x-w,5.015f,z-w,x+w,5.075f,z+w,0xa1b5a4);
            }
            ps.pushPose();
            try{
                ps.translate(4,4,13);ps.mulPose(Axis.YP.rotationDegrees((float)(e.visualKnobAngle(t)%360)));
                mesh.box(-.69f,0,-.69f,.69f,2.47f,.69f,0x414749);
                mesh.box(-.13f,2.47f,-.62f,.13f,2.5f,-.1f,0xd6bf91);
            }finally{ps.popPose();}
            mesh.box(7,4,12,9,4.45f,14,0x31393a);
            ps.pushPose();
            try{
                ps.translate(8,4.99,13);ps.mulPose(Axis.XP.rotationDegrees((float)(-22+44*arm)));
                mesh.box(-.82f,-.29f,-.87f,.82f,.32f,.87f,0x80918d);
                mesh.box(-.59f,.32f,-.70f,.59f,.36f,-.46f,0xe5d4a8);
            }finally{ps.popPose();}
        }finally{ps.popPose();}
    }
    private static void hand(PoseStack ps,RadioRenderer.Mesh mesh,double angle,float length,float width,float height,int color){
        ps.pushPose();try{
            ps.translate(7.5,height,6.5);ps.mulPose(Axis.YP.rotationDegrees((float)-angle));
            mesh.box(-width,0,-length,width,.10f,.30f,color);
        }finally{ps.popPose();}
    }
}
