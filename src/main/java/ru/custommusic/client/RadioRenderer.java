package ru.custommusic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import ru.custommusic.ExteriorPanelSpace;
import ru.custommusic.MusicBlock;
import ru.custommusic.MusicEntity;
import ru.custommusic.RadioPanelLayout;
import ru.custommusic.RadioPanelLayout.Rect;

import java.util.Map;
import java.util.WeakHashMap;

/** Raised, animated controls over the existing baked radio cabinet. No playback or input work. */
public final class RadioRenderer implements BlockEntityRenderer<MusicEntity> {
    // Neutral vanilla surface tinted by the original radio's charcoal/copper palette.
    // The existing cabinet, item model and radio textures are deliberately left untouched.
    private static final ResourceLocation SURFACE = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/block/white_concrete.png");
    private static final int PLATE = 0x33271d, DARK = 0x211e1a, RIM = 0x74502d;
    private static final int STEEL = 0x77736a, BRASS = 0xc49b50, IVORY = 0xf2dda3;
    private static final float PIXEL = 1f / 32f;
    // Weak entity identity: no position-keyed state surviving chunk/world replacement.
    private final Map<MusicEntity, RadioRenderMotion> motion = new WeakHashMap<>();

    private final Map<MusicEntity,ru.custommusic.WorkshopGeometry.Motion> workshopMotion=new WeakHashMap<>();
    public RadioRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public void render(MusicEntity entity, float partialTick, PoseStack poses,
                                 MultiBufferSource buffers, int light, int overlay) {
        if (entity.isRemoved()) { motion.remove(entity);workshopMotion.remove(entity);return; }
        if(entity.getLevel()==null)return;
        if(!entity.radio()){renderWorkshop(entity,partialTick,poses,buffers,light,overlay);return;}
        var level = entity.getLevel();
        Direction facing = entity.getBlockState().getValue(MusicBlock.FACING);
        boolean drawFront = ExteriorPanelSpace.visible(level,entity.getBlockPos(),facing);
        boolean drawTop = ExteriorPanelSpace.visible(level,entity.getBlockPos(),Direction.UP);
        double ticks = (double) level.getGameTime() + Math.clamp(partialTick, 0, 1);
        var state = motion.computeIfAbsent(entity, ignored -> new RadioRenderMotion()).update(ticks,
                entity.volumePercent, entity.radioFrequency, entity.playing, entity.radioAntennaExtended(),
                entity.radioPresetMask(), entity.radioSelectedPreset());
        if (!drawFront && !drawTop) return;

        poses.pushPose();
        try {
            poses.translate(.5, 0, .5);
            poses.mulPose(Axis.YP.rotationDegrees(switch (facing) {
                case EAST -> -90;
                case SOUTH -> 180;
                case WEST -> 90;
                default -> 0;
            }));
            // Buffered native vertices carry the transformed normal, packed world light and overlay.
            // Don't change global GL state or flush other renderers' buffers.
            var mesh = new Mesh(poses, buffers.getBuffer(RenderType.entityCutoutNoCull(SURFACE)), light, overlay);
            if (drawFront) {
                pieces(mesh, RadioFaceStyle.fixed());
                pieces(mesh, RadioFaceStyle.header(entity.radioFrequency));
                pieces(mesh, RadioFaceStyle.dial(state.tuning()));
                knob(mesh, RadioPanelLayout.VOLUME, state.volume(), false);
                knob(mesh, RadioPanelLayout.TUNING, state.tuning(), true);
                power(mesh, state);
                for (int i = 0; i < RadioPanelLayout.PRESETS.size(); i++) preset(mesh, i, state);
            }
            if (drawTop) {
                antenna(mesh, state.antenna());
                for (int i=0;i<RadioPanelLayout.TOP_PRESETS.size();i++) topPreset(mesh,i,state);
            }
        } finally {
            poses.popPose();
        }
    }

    @Override public AABB getRenderBoundingBox(MusicEntity entity) {
        var box = new AABB(entity.getBlockPos());
        // Finite frustum bounds including the raised controls and longest antenna.
        return entity.radio() ? box.inflate(.06, 0, .06).expandTowards(0, .76, 0) : box.inflate(.05,0,.05);
    }

    private void renderWorkshop(MusicEntity e,float partial,PoseStack ps,MultiBufferSource buffers,int light,int overlay){
        boolean writer=e.writer();
        if(!writer&&!e.getBlockState().is(ru.custommusic.CustomMusic.PLAYER.get()))return;
        var level=e.getLevel();var facing=e.getBlockState().getValue(MusicBlock.FACING);
        if(!ExteriorPanelSpace.visible(level,e.getBlockPos(),facing))return;
        var selected=e.getItem(writer?0:Math.clamp(e.selected,0,e.getContainerSize()-1));
        var state=workshopMotion.computeIfAbsent(e,k->new ru.custommusic.WorkshopGeometry.Motion()).update(
            (double)level.getGameTime()+Math.clamp(partial,0,1f),!selected.isEmpty(),!writer&&e.playing,e.volumePercent,e.selected);
        var mesh=new Mesh(ps,buffers.getBuffer(RenderType.entityCutoutNoCull(SURFACE)),light,overlay);
        ps.pushPose();
        try{
            ps.translate(.5,0,.5);ps.mulPose(Axis.YP.rotationDegrees(switch(facing){case EAST->-90;case SOUTH->180;case WEST->90;default->0;}));
            ps.scale(1/16f,1/16f,1/16f);ps.translate(-8,0,-8);
            if(writer){
                mesh.box(4.5f,6.45f,-.11f,11.5f,7.55f,-.02f,DARK);
                // The slot lip rises only with an actual inserted disc. No disk spin, recording or source detail is invented.
                float h=(float)state.tray()*.48f;mesh.box(5.1f,6.53f,-.16f,10.9f,6.64f+h,-.11f,STEEL);
                mesh.box(6.9f,2.9f,-.25f,9.1f,5.1f,-.02f,RIM);
                mesh.box(7.23f,3.23f,-.30f,8.77f,4.77f,-.25f,selected.isEmpty()?DARK:BRASS);
                mesh.box(7.75f,3.52f,-.32f,8.20f,4.22f,-.30f,IVORY);
            }else{
                mesh.box(1.65f,2.5f,-.10f,14.35f,5.1f,-.02f,PLATE);
                for(var key:ru.custommusic.WorkshopGeometry.Key.values()){
                    if(!key.on(ru.custommusic.WorkshopGeometry.Device.PLAYER))continue;
                    ps.pushPose();
                    try{
                        ps.translate(16-key.u(),key.y(),-.1);
                        if(key==ru.custommusic.WorkshopGeometry.Key.VOLUME||key==ru.custommusic.WorkshopGeometry.Key.SLOT){
                            boolean volume=key==ru.custommusic.WorkshopGeometry.Key.VOLUME;
                            ps.mulPose(Axis.ZP.rotationDegrees((float)(-130+260*(volume?state.volume():state.slot()))));
                            mesh.disc(.93f,0,.38f,volume?BRASS:STEEL,DARK,true);
                            mesh.box(-.08f,.18f,-.42f,.08f,.76f,-.38f,IVORY);
                        }else{
                            boolean pause=key==ru.custommusic.WorkshopGeometry.Key.PAUSE;
                            float depth=pause?(float)(.25+.15*state.activity()):.29f;
                            mesh.box(-.89f,-.82f,-depth,.89f,.82f,-.01f,STEEL);
                            if(pause){
                                mesh.box(-.42f,-.45f,-depth-.03f,-.14f,.45f,-depth,DARK);
                                mesh.box(.14f,-.45f,-depth-.03f,.42f,.45f,-depth,DARK);
                            }else mesh.box(-.39f,-.39f,-depth-.03f,.39f,.39f,-depth,DARK);
                        }
                    }finally{ps.popPose();}
                }
                // Independent state indicators: the selected slot is occupied; the local transport is active.
                mesh.box(2.2f,5.6f,-.18f,2.8f,6.2f,-.03f,selected.isEmpty()?DARK:IVORY);
                mesh.box(3.0f,5.6f,-.18f,3.6f,6.2f,-.03f,e.playing?BRASS:DARK);
            }
        }finally{ps.popPose();}
    }

    private static void pieces(Mesh mesh, java.util.List<RadioFaceStyle.Piece> pieces) {
        for (var p : pieces) {
            if (p.front() == p.back()) frontFace(mesh, p.x0(), p.y0(), p.x1(), p.y1(), p.front(), p.color());
            else frontBox(mesh, p.x0(), p.y0(), p.x1(), p.y1(), p.back(), p.front(), p.color());
        }
    }

    private static void knob(Mesh mesh, Rect rect, double value, boolean tuning) {
        // Original full-cube hit regions are unchanged; the old painted controls are hidden.
        frontBox(mesh, rect.x0(), rect.y0(), rect.x1(), rect.y1(), .001f, .004f, RadioFaceStyle.WELL);
        var point=RadioPanelLayout.front(RadioPanelLayout.Facing.NORTH,cx(rect),cy(rect),0);
        float radius=(float)Math.min(rect.x1()-rect.x0(),rect.y1()-rect.y0())*.46f*PIXEL;
        mesh.poses.pushPose();
        try {
            mesh.poses.translate(point.x()-.5,point.y(),point.z()-.5);
            // Recessed graphite gasket and concentric brushed-metal bevel.
            mesh.disc(radius,.004f,.010f,RadioFaceStyle.DARK,RadioFaceStyle.PANEL,false);
            mesh.disc(radius*.94f,.010f,.016f,RadioFaceStyle.COPPER,RadioFaceStyle.DARK,false);
            mesh.disc(radius*.86f,.016f,.020f,RadioFaceStyle.STEEL,RadioFaceStyle.COPPER,false);
            mesh.poses.mulPose(Axis.ZP.rotationDegrees((float)(-135+270*value)));
            int cap=tuning?RadioFaceStyle.COPPER:RadioFaceStyle.PANEL;
            mesh.disc(radius*.79f,.020f,.038f,cap,RadioFaceStyle.DARK,true);
            mesh.disc(radius*.62f,.038f,.041f,tuning?RadioFaceStyle.GOLD:RadioFaceStyle.KEY_EMPTY,cap,false);
            // Engraved radial index and raised contrasting center rivet are on the moving cap.
            mesh.box(-radius*.08f,radius*.18f,-.046f,radius*.08f,radius*.68f,-.0415f,tuning?RadioFaceStyle.DARK:RadioFaceStyle.IVORY);
            mesh.disc(radius*.14f,.041f,.045f,tuning?RadioFaceStyle.DARK:RadioFaceStyle.COPPER,RadioFaceStyle.PANEL,false);
        } finally { mesh.poses.popPose(); }
    }

    private static void power(Mesh mesh, RadioRenderMotion.Frame state) {
        Rect rect=RadioPanelLayout.POWER;
        frontBox(mesh,rect.x0(),rect.y0(),rect.x1(),rect.y1(),.001f,.006f,RadioFaceStyle.WELL);
        frontBox(mesh,rect.x0()+.23,rect.y0()+.22,rect.x1()-.23,rect.y1()-.22,.006f,.009f,RadioFaceStyle.COPPER);
        var point=RadioPanelLayout.front(RadioPanelLayout.Facing.NORTH,cx(rect),cy(rect),0);
        float w=(float)((rect.x1()-rect.x0())*.40*PIXEL),h=(float)((rect.y1()-rect.y0())*.39*PIXEL);
        mesh.poses.pushPose();
        try{
            mesh.poses.translate(point.x()-.5,point.y(),point.z()-.5);
            mesh.poses.translate(0,0,-.024);
            mesh.poses.mulPose(Axis.XP.rotationDegrees((float)(-13+26*state.rocker())));
            // Recessed bevel under a dark rocker; the inset bar is the real commanded on/off state.
            mesh.box(-w,-h,-.010f,w,h,.006f,RadioFaceStyle.STEEL);
            mesh.box(-w*.86f,-h*.85f,-.014f,w*.86f,h*.85f,-.010f,RadioFaceStyle.PANEL);
            mesh.box(-w*.55f,h*.29f,-.017f,w*.55f,h*.55f,-.0145f,
                state.playing()?RadioFaceStyle.TEAL:RadioFaceStyle.WELL);
            mesh.box(-w*.24f,-h*.50f,-.016f,w*.24f,-h*.31f,-.014f,RadioFaceStyle.IVORY);
        }finally{mesh.poses.popPose();}
    }

    private static void preset(Mesh mesh,int index,RadioRenderMotion.Frame state){
        pieces(mesh,RadioFaceStyle.preset(index,state.key(index),state.occupied(index),state.selected()==index));
    }

    private static void topPreset(Mesh mesh,int slot,RadioRenderMotion.Frame state) {
        var r=RadioPanelLayout.TOP_PRESETS.get(slot);
        // Same NORTH-local projection as the server. Full-cube ray hits the cabinet top
        // under a low key; all four facings rotate in the outer pose.
        var a=RadioPanelLayout.top(RadioPanelLayout.Facing.NORTH,r.x1(),r.y0(),0);
        var b=RadioPanelLayout.top(RadioPanelLayout.Facing.NORTH,r.x0(),r.y1(),0);
        float x=(float)a.x()-.5f,z=(float)a.z()-.5f,X=(float)b.x()-.5f,Z=(float)b.z()-.5f;
        float h=(float)(1.041-.023*state.key(slot));
        mesh.box(x,1.001f,z,X,1.008f,Z,RadioFaceStyle.WELL);
        mesh.box(x+.011f,1.008f,z+.016f,X-.011f,h,Z-.016f,
                state.selected()==slot?RadioFaceStyle.KEY_ACTIVE:state.occupied(slot)?RadioFaceStyle.KEY_SAVED:RadioFaceStyle.KEY_EMPTY);
        // Raised index notches count from one to four even when seen edge-on.
        for(int i=0;i<=slot;i++){
            float m=(x+X)*.5f+(i-slot*.5f)*.024f;
            mesh.box(m-.004f,h,z+.04f,m+.004f,h+.002f,Z-.04f,RadioFaceStyle.IVORY);
        }
    }

    private static void antenna(Mesh mesh, double extension) {
        Rect base = RadioPanelLayout.ANTENNA;
        var p = RadioPanelLayout.top(RadioPanelLayout.Facing.NORTH, cx(base), cy(base), 0);
        float x = (float) (p.x()-.5), z = (float) (p.z()-.5);
        // Hinge and two nested telescoping segments. Folded along the top; lifted and lengthened on extension.
        // No collision or signal-strength simulation and no movement packets.
        mesh.box(x-.068f, 1.001f, z-.060f, x+.068f, 1.030f, z+.060f, PLATE);
        mesh.box(x-.036f, 1.030f, z-.036f, x+.036f, 1.070f, z+.036f, RIM);
        mesh.poses.pushPose();
        try {
            mesh.poses.translate(x, 1.050, z);
            mesh.poses.mulPose(Axis.ZP.rotationDegrees((float) (85 * extension)));
            float lower = (float) (.225 + .095*extension);
            float end = (float) (.272 + .418*extension);
            mesh.box(0, -.017f, -.017f, lower, .017f, .017f, RIM);
            mesh.box(lower-.040f, -.010f, -.010f, end, .010f, .010f, STEEL);
            mesh.box(end-.018f, -.017f, -.017f, end+.013f, .017f, .017f, BRASS);
            mesh.box(lower-.014f, -.019f, -.019f, lower+.006f, .019f, .019f, BRASS);
        } finally { mesh.poses.popPose(); }
    }

    private static double cx(Rect rect) { return (rect.x0()+rect.x1())*.5; }
    private static double cy(Rect rect) { return (rect.y0()+rect.y1())*.5; }

    private static void frontBox(Mesh mesh, double x0, double y0, double x1, double y1,
                                 float back, float front, int color) {
        // Shared hit-zone projection. North viewer-right points -X; the pose supplies other facings.
        var a = RadioPanelLayout.front(RadioPanelLayout.Facing.NORTH, x0, y0, back);
        var b = RadioPanelLayout.front(RadioPanelLayout.Facing.NORTH, x1, y1, front);
        mesh.box((float)(b.x()-.5), (float)b.y(), (float)(b.z()-.5),
                 (float)(a.x()-.5), (float)a.y(), (float)(a.z()-.5), color);
    }

    private static void frontFace(Mesh mesh,double x0,double y0,double x1,double y1,float depth,int color) {
        var a=RadioPanelLayout.front(RadioPanelLayout.Facing.NORTH,x0,y0,depth);
        var b=RadioPanelLayout.front(RadioPanelLayout.Facing.NORTH,x1,y1,depth);
        mesh.frontFace((float)(b.x()-.5),(float)b.y(),(float)(b.z()-.5),(float)(a.x()-.5),(float)a.y(),color);
    }

    /** Standard buffered opaque geometry, no texture/shader state outside the render type. */
    static final class Mesh {
        final PoseStack poses;
        private final VertexConsumer out;
        private final int light, overlay;
        Mesh(PoseStack poses, VertexConsumer out, int light, int overlay) {
            this.poses = poses; this.out = out; this.light = light; this.overlay = overlay;
        }

        void box(float x0,float y0,float z0,float x1,float y1,float z1,int color) {
            int side = shade(color, .78f), bottom = shade(color, .64f);
            quad(x0,y0,z0, x0,y1,z0, x1,y1,z0, x1,y0,z0, 0,0,-1,color);
            quad(x1,y0,z1, x1,y1,z1, x0,y1,z1, x0,y0,z1, 0,0,1,side);
            quad(x0,y0,z1, x0,y1,z1, x0,y1,z0, x0,y0,z0, -1,0,0,side);
            quad(x1,y0,z0, x1,y1,z0, x1,y1,z1, x1,y0,z1, 1,0,0,side);
            quad(x0,y0,z1, x0,y0,z0, x1,y0,z0, x1,y0,z1, 0,-1,0,bottom);
            quad(x0,y1,z0, x0,y1,z1, x1,y1,z1, x1,y1,z0, 0,1,0,color);
        }

        // A single native quad per horizontal glyph stroke, no extra cuboid side faces.
        void frontFace(float x,float y,float z,float X,float Y,int color) {
            quad(x,y,z,x,Y,z,X,Y,z,X,y,z,0,0,-1,color);
        }

        // 12-sided cap and alternating side facets are deliberately blocky and inexpensive.
        void disc(float radius,float back,float front,int cap,int side,boolean fluted) {
            final int segments = 12;
            for (int i = 0; i < segments; i++) {
                double angle = i * Math.PI*2/segments, next = (i+1) * Math.PI*2/segments;
                float x=(float)Math.cos(angle)*radius, y=(float)Math.sin(angle)*radius;
                float xx=(float)Math.cos(next)*radius, yy=(float)Math.sin(next)*radius;
                float nx=(float)Math.cos((angle+next)*.5), ny=(float)Math.sin((angle+next)*.5);
                int flank = fluted && (i&1)==0 ? shade(cap,.72f) : side;
                quad(x,y,-back, x,y,-front, xx,yy,-front, xx,yy,-back, nx,ny,0,flank);
                // A degenerate fourth vertex closes each triangular fan wedge in the QUADS buffer.
                quad(0,0,-front, xx,yy,-front, x,y,-front, 0,0,-front, 0,0,-1,cap);
            }
        }

        private void quad(float ax,float ay,float az,float bx,float by,float bz,
                          float cx,float cy,float cz,float dx,float dy,float dz,
                          float nx,float ny,float nz,int color) {
            var pose = poses.last();
            vertex(pose,ax,ay,az,0,0,nx,ny,nz,color);
            vertex(pose,bx,by,bz,0,1,nx,ny,nz,color);
            vertex(pose,cx,cy,cz,1,1,nx,ny,nz,color);
            vertex(pose,dx,dy,dz,1,0,nx,ny,nz,color);
        }

        private void vertex(PoseStack.Pose pose,float x,float y,float z,float u,float v,
                            float nx,float ny,float nz,int rgb) {
            out.addVertex(pose,x,y,z).setColor((rgb>>16)&255,(rgb>>8)&255,rgb&255,255)
                    .setUv(u,v).setOverlay(overlay).setLight(light).setNormal(pose,nx,ny,nz);
        }

        private static int shade(int rgb,float factor) {
            return ((int)(((rgb>>16)&255)*factor)<<16) | ((int)(((rgb>>8)&255)*factor)<<8) | (int)((rgb&255)*factor);
        }
    }
}
