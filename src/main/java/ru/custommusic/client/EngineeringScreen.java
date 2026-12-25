package ru.custommusic.client;

import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import java.util.*;

public class EngineeringScreen extends ScalableNativeInventoryScreen<EngineeringMenu> {
    private EditBox search;
    private Button assemble, previous, next,applySkin,restoreSkin;
    private final List<Button> rows=new ArrayList<>();
    private String category="",query="";
    private final EngineeringRecipeView view=new EngineeringRecipeView();
    private EngineeringRecipe.Allocation drawnAllocation;
    public EngineeringScreen(EngineeringMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=310;imageHeight=240;inventoryLabelX=8;inventoryLabelY=185;}
    private String tr(String key){return Component.translatable("engineering.custommusic."+key).getString();}
    @Override protected void init(){
        if(search!=null)query=search.getValue();
        super.init();rows.clear();
        for(int i=0;i<6;i++){
            String cat=EngineeringRecipe.CATEGORIES.get(i);
            Button b=addRenderableWidget(new StudioUi.ActionButton(leftPos+8+i*49,topPos+23,48,18,tr("short."+cat),()->{category=category.equals(cat)?"":cat;view.firstPage();refresh();chooseVisible();},false,false,()->category.equals(cat)));
            b.setTooltip(Tooltip.create(Component.translatable("engineering.custommusic.category."+cat)));
        }
        search=addRenderableWidget(new EditBox(font,leftPos+9,topPos+46,104,17,Component.translatable("engineering.custommusic.search")));
        search.setMaxLength(128);search.setHint(Component.translatable("engineering.custommusic.search"));search.setValue(query);search.setResponder(s->{query=s;view.firstPage();refresh();chooseVisible();});
        for(int i=0;i<EngineeringRecipeView.ROWS;i++){
            final int row=i;rows.add(addRenderableWidget(new StudioUi.ActionButton(leftPos+8,topPos+66+i*14,106,13,"",
                ()->select(view.row(row)),false,true,()->view.row(row)>=0&&view.row(row)==view.displayedIndex(menu.selectedIndex()))));
        }
        previous=addRenderableWidget(new StudioUi.ActionButton(leftPos+EngineeringRecipeView.PREV_X,topPos+137,EngineeringRecipeView.ARROW_WIDTH,18,"<",()->movePage(-1)));
        next=addRenderableWidget(new StudioUi.ActionButton(leftPos+EngineeringRecipeView.NEXT_X,topPos+137,EngineeringRecipeView.ARROW_WIDTH,18,">",()->movePage(1)));
        assemble=addRenderableWidget(new StudioUi.ActionButton(leftPos+225,topPos+137,77,18,tr("craft"),()->{var r=displayed();if(r!=null&&menu.ready()&&currentMenu()){minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0);}},true,false,()->false));
        applySkin=skinButton(198,"apply",EngineeringMenu.APPLY_SHOWER_SKIN);
        restoreSkin=skinButton(218,"restore",EngineeringMenu.RESTORE_STANDARD_SKIN);
        assemble.setTooltip(Tooltip.create(Component.translatable("engineering.custommusic.help")));
        refresh();chooseVisible();
    }
    private Button skinButton(int y,String label,int id){
        Component name=Component.translatable("cosmetic.custommusic."+label);
        var button=addRenderableWidget(new StudioUi.ActionButton(leftPos+8,topPos+y,59,17,name.getString(),()->{
            if(currentMenu())
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
        }));
        button.setTooltip(Tooltip.create(Component.translatable("cosmetic.custommusic.slots")));return button;
    }
    private Component recipeName(int index){
        var holder=menu.recipes.get(index);
        var name=holder.value().result().getHoverName();
        return holder.id().getNamespace().equals(CustomMusic.ID)&&holder.id().getPath().startsWith("component_")
            ?Component.literal("[+] ").append(name):name;
    }
    private boolean currentMenu(){
        return minecraft!=null&&minecraft.gameMode!=null&&minecraft.player!=null&&minecraft.player.containerMenu==menu&&menu.stillValid(minecraft.player);
    }
    private EngineeringRecipe displayed(){return view.displayedIndex(menu.selectedIndex())>=0?menu.selected():null;}
    private void movePage(int delta){view.movePage(delta);refresh();chooseVisible();}
    private void chooseVisible(){
        if(!currentMenu()){updateCraft();return;}
        int index=view.chooseVisible(menu.selectedIndex());
        if(index>=0)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,index+1);
        updateCraft();
    }
    private void select(int index){
        if(currentMenu()&&view.request(index))minecraft.gameMode.handleInventoryButtonClick(menu.containerId,index+1);
        updateCraft();
    }
    private void updateCraft(){if(assemble!=null)assemble.active=displayed()!=null&&menu.ready();}
    private void refresh(){
        if(search==null||previous==null||assemble==null)return;
        String needle=search.getValue().toLowerCase(Locale.ROOT);List<Integer> found=new ArrayList<>();
        for(int i=0;i<menu.recipes.size();i++){var holder=menu.recipes.get(i);var r=holder.value();if((category.isEmpty()||category.equals(r.category()))&&(r.result().getHoverName().getString().toLowerCase(Locale.ROOT).contains(needle)||holder.id().toString().contains(needle)))found.add(i);}
        view.bind(found);
        for(int i=0;i<rows.size();i++){
            int index=view.row(i);Button row=rows.get(i);row.visible=index>=0;
            if(row.visible){Component name=recipeName(index);row.setMessage(name);row.setTooltip(Tooltip.create(name));}
        }
        if(applySkin!=null&&restoreSkin!=null){applySkin.active=menu.finishReady(HeadphoneFinish.Style.SHOWER_HEAD);restoreSkin.active=menu.finishReady(HeadphoneFinish.Style.STANDARD);}
        previous.active=view.hasPrevious();next.active=view.hasNext();updateCraft();
    }
    @Override protected void containerTick(){super.containerTick();refresh();}
    @Override public boolean keyPressed(int key,int scan,int modifiers){if(search!=null&&search.isFocused()&&key!=256&&key!=org.lwjgl.glfw.GLFW.GLFW_KEY_TAB){return search.keyPressed(key,scan,modifiers)||search.canConsumeInput();}return super.keyPressed(key,scan,modifiers);}
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);
        StudioUi.panel(g,leftPos+5,topPos+21,300,22);
        StudioUi.panel(g,leftPos+5,topPos+44,112,90);
        StudioUi.panel(g,leftPos+119,topPos+44,183,90);
        StudioUi.panel(g,leftPos+87,topPos+134,133,22);
        StudioUi.panel(g,leftPos+70,topPos+156,169,80);
        StudioUi.panel(g,leftPos+5,topPos+156,63,80);
        EngineeringRecipe r=displayed();
        drawnAllocation=r==null?null:r.allocation(menu.resources());
        if(r!=null){g.renderItem(r.result(),leftPos+125,topPos+48);g.renderItemDecorations(font,r.result(),leftPos+125,topPos+48);
            var supplied=drawnAllocation.supplied();
            for(int i=0;i<r.materials().size();i++){var part=r.materials().get(i);int x=leftPos+125+(i%3)*58,y=topPos+76+(i/3)*27;boolean enough=supplied[i]>=part.count();StudioUi.slot(g,x,y,enough);ItemStack[] options=part.ingredient().getItems();if(options.length>0)g.renderFakeItem(options[(int)((System.currentTimeMillis()/1500)%options.length)],x,y);StudioUi.label(g,font,Component.literal(supplied[i]+"/"+part.count()),x+19,y+4,35,enough?StudioUi.GREEN:StudioUi.RED);if(!enough){g.fill(x-1,y-1,x+17,y,StudioUi.RED);g.fill(x-1,y+16,x+17,y+17,StudioUi.RED);}}
        }
        for(var slot:menu.slots)StudioUi.slot(g,leftPos+slot.x,topPos+slot.y,false);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        StudioUi.label(g,font,title,10,7,292,StudioUi.INK);
        EngineeringRecipe r=displayed();if(r!=null){StudioUi.label(g,font,recipeName(menu.selectedIndex()),145,51,150,StudioUi.INK);StudioUi.label(g,font,Component.translatable("engineering.custommusic.materials"),125,65,168,StudioUi.MUTED);}
        if(view.isEmpty())StudioUi.wrapLabel(g,font,Component.translatable("engineering.custommusic.empty"),12,70,96,5,StudioUi.MUTED);
        StudioUi.centeredLabel(g,font,Component.literal(view.counter()),EngineeringRecipeView.COUNTER_CENTER,142,EngineeringRecipeView.COUNTER_WIDTH,StudioUi.MUTED);
        wrapLabel(g,playerInventoryTitle,8,185,60,1,StudioUi.MUTED);
        if(r!=null&&drawnAllocation!=null&&!drawnAllocation.complete())wrapLabel(g,Component.translatable("engineering.custommusic.missing"),8,160,60,2,StudioUi.RED);
    }
    /** The inventory frame begins at x73. Labels in its left rail must not paint over actual slots. */
    private void wrapLabel(GuiGraphics g,Component label,int x,int y,int width,int maxLines,int color){
        StudioUi.wrapLabel(g,font,label,x,y,width,maxLines,color);
    }
    @Override protected void panelTooltips(GuiGraphics g,int mx,int my,int sx,int sy){
        super.panelTooltips(g,mx,my,sx,sy);EngineeringRecipe r=displayed();if(r==null||drawnAllocation==null)return;
        if(isHovering(125,48,16,16,mx,my))g.renderTooltip(font,r.result(),sx,sy);
        for(int i=0;i<r.materials().size();i++)if(isHovering(125+(i%3)*58,76+(i/3)*27,54,18,mx,my)){
            var part=r.materials().get(i);var options=part.ingredient().getItems();List<Component> lines=new ArrayList<>();for(ItemStack item:options)if(lines.size()<6)lines.add(item.getHoverName());
            int supplied=drawnAllocation.supplied()[i];
            lines.add(Component.translatable("engineering.custommusic.required",part.count(),supplied).withStyle(supplied>=part.count()?net.minecraft.ChatFormatting.GREEN:net.minecraft.ChatFormatting.RED));g.renderComponentTooltip(font,lines,sx,sy);
        }
    }
}
