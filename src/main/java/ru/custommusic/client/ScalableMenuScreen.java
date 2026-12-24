package ru.custommusic.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.custommusic.ClientUiConfig;

/** Shared transform for native list/dialog screens; all mouse coordinates and drag deltas are logical.
 * The Screen's actual width/height remain Minecraft's values, not the logical viewport. */
abstract class ScalableMenuScreen extends Screen {
    private UiViewport viewport=new UiViewport(1f,1,1);
    protected ScalableMenuScreen(Component title){super(title);}
    protected final void fitViewport(int minWidth,int minHeight){fitViewport(minWidth,minHeight,ClientUiConfig.scale());}
    protected final void fitViewport(int minWidth,int minHeight,int percent){viewport=UiViewport.fit(width,height,minWidth,minHeight,percent);}
    protected final UiViewport viewport(){return viewport;}
    protected final int viewWidth(){return viewport.width();}
    protected final int viewHeight(){return viewport.height();}
    protected abstract void renderScaled(GuiGraphics g,int x,int y,float partial);
    @Override public final void render(GuiGraphics g,int x,int y,float partial){
        StudioUi.background(g,width,height);
        g.pose().pushPose();
        try {
            g.pose().scale(viewport.scale(),viewport.scale(),1);
            renderScaled(g,(int)viewport.logical(x),(int)viewport.logical(y),partial);
        } finally {g.pose().popPose();}
    }
    @Override public boolean mouseClicked(double x,double y,int b){
        boolean handled=super.mouseClicked(viewport.logical(x),viewport.logical(y),b);
        // A click can rebuild the screen before vanilla assigns focus to its originating widget.
        // Never leave an obsolete control focused or activate it by keyboard.
        if(getFocused()!=null&&!children().contains(getFocused()))setFocused(null);
        return handled;
    }
    @Override public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(viewport.logical(x),viewport.logical(y),b);}
    @Override public void mouseMoved(double x,double y){super.mouseMoved(viewport.logical(x),viewport.logical(y));}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(viewport.logical(x),viewport.logical(y),b,viewport.logical(dx),viewport.logical(dy));}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){return super.mouseScrolled(viewport.logical(x),viewport.logical(y),dx,dy);}
}
