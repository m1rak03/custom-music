package ru.custommusic.client;

import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import java.util.*;

public class EngineeringScreen extends AbstractContainerScreen<EngineeringMenu> {
    private EditBox search;
    private Button assemble, previous, next;
    private final List<Button> rows=new ArrayList<>();
    private String category="";
    private int page;
    private List<Integer> filtered=List.of();
    public EngineeringScreen(EngineeringMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=310;imageHeight=240;inventoryLabelX=8;inventoryLabelY=185;}
    private String tr(String key){return Component.translatable("engineering.custommusic."+key).getString();}
    @Override protected void init(){
        super.init();rows.clear();
        for(int i=0;i<6;i++){
            String cat=EngineeringRecipe.CATEGORIES.get(i);
            Button b=addRenderableWidget(new StudioUi.ActionButton(leftPos+8+i*49,topPos+23,48,18,tr("short."+cat),()->{category=category.equals(cat)?"":cat;page=0;refresh();chooseVisible();},false,false,()->category.equals(cat)));
            b.setTooltip(Tooltip.create(Component.translatable("engineering.custommusic.category."+cat)));
        }
        search=addRenderableWidget(new EditBox(font,leftPos+9,topPos+46,104,17,Component.translatable("engineering.custommusic.search")));
        search.setMaxLength(128);search.setHint(Component.translatable("engineering.custommusic.search"));search.setResponder(s->{page=0;refresh();chooseVisible();});
        for(int i=0;i<5;i++) {final int row=i;rows.add(addRenderableWidget(new StudioUi.ActionButton(leftPos+8,topPos+66+i*14,106,13,"",()->{int at=page*5+row;if(at<filtered.size())select(filtered.get(at));},false,true,()->{int at=page*5+row;return at<filtered.size()&&filtered.get(at)==menu.selectedIndex();})));}
        previous=addRenderableWidget(new StudioUi.ActionButton(leftPos+8,topPos+137,24,18,"<",()->{page--;refresh();}));
        next=addRenderableWidget(new StudioUi.ActionButton(leftPos+60,topPos+137,24,18,">",()->{page++;refresh();}));
        assemble=addRenderableWidget(new StudioUi.ActionButton(leftPos+225,topPos+137,77,18,tr("craft"),()->{if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0);},true,false,()->false));
        assemble.setTooltip(Tooltip.create(Component.translatable("engineering.custommusic.help")));
        refresh();
    }
    private EngineeringRecipe displayed(){return filtered.contains(menu.selectedIndex())?menu.selected():null;}
    private void chooseVisible(){if(!filtered.isEmpty()&&!filtered.contains(menu.selectedIndex()))select(filtered.get(0));}
    private void select(int index){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,index+1);}
    private void refresh(){
        if(search==null||previous==null)return;
        String query=search.getValue().toLowerCase(Locale.ROOT);List<Integer> found=new ArrayList<>();
        for(int i=0;i<menu.recipes.size();i++){var holder=menu.recipes.get(i);var r=holder.value();if((category.isEmpty()||category.equals(r.category()))&&(r.result().getHoverName().getString().toLowerCase(Locale.ROOT).contains(query)||holder.id().toString().contains(query)))found.add(i);}
        filtered=found;page=Math.clamp(page,0,Math.max(0,(filtered.size()-1)/5));
        for(int i=0;i<rows.size();i++){int at=page*5+i;Button row=rows.get(i);row.visible=at<filtered.size();if(row.visible){var r=menu.recipes.get(filtered.get(at)).value();row.setMessage(r.result().getHoverName());row.setTooltip(Tooltip.create(r.result().getHoverName()));}}
        previous.active=page>0;next.active=(page+1)*5<filtered.size();assemble.active=displayed()!=null&&menu.ready();
    }
    @Override protected void containerTick(){super.containerTick();refresh();}
    @Override public boolean keyPressed(int key,int scan,int modifiers){if(search.isFocused()&&key!=256){return search.keyPressed(key,scan,modifiers)||search.canConsumeInput();}return super.keyPressed(key,scan,modifiers);}
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);StudioUi.panel(g,leftPos+119,topPos+44,183,90);
        EngineeringRecipe r=displayed();
        if(r!=null){g.renderItem(r.result(),leftPos+125,topPos+48);g.renderItemDecorations(font,r.result(),leftPos+125,topPos+48);
            for(int i=0;i<r.materials().size();i++){var part=r.materials().get(i);int x=leftPos+125+(i%3)*58,y=topPos+76+(i/3)*27;boolean enough=menu.owned(part)>=part.count();StudioUi.slot(g,x,y,enough);ItemStack[] options=part.ingredient().getItems();if(options.length>0)g.renderFakeItem(options[(int)((System.currentTimeMillis()/1500)%options.length)],x,y);g.drawString(font,Math.min(menu.owned(part),part.count())+"/"+part.count(),x+19,y+4,enough?StudioUi.GREEN:StudioUi.RED,false);if(!enough){g.fill(x-1,y-1,x+17,y,StudioUi.RED);g.fill(x-1,y+16,x+17,y+17,StudioUi.RED);}}
        }
        for(var slot:menu.slots)StudioUi.slot(g,leftPos+slot.x,topPos+slot.y,false);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,10,7,StudioUi.INK,false);
        EngineeringRecipe r=displayed();if(r!=null){g.drawString(font,font.plainSubstrByWidth(r.result().getHoverName().getString(),150),145,51,StudioUi.INK,false);g.drawString(font,tr("materials"),125,65,StudioUi.MUTED,false);}
        if(filtered.isEmpty())g.drawWordWrap(font,Component.translatable("engineering.custommusic.empty"),12,70,96,StudioUi.MUTED);
        g.drawString(font,(page+1)+"/"+Math.max(1,(filtered.size()+4)/5),35,142,StudioUi.MUTED,false);
        g.drawString(font,playerInventoryTitle,8,185,StudioUi.MUTED,false);
        if(r!=null&&!menu.ready())g.drawString(font,tr("missing"),8,160,StudioUi.RED,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        super.render(g,mx,my,partial);renderTooltip(g,mx,my);EngineeringRecipe r=displayed();if(r==null)return;
        if(isHovering(125,48,16,16,mx,my))g.renderTooltip(font,r.result(),mx,my);
        for(int i=0;i<r.materials().size();i++)if(isHovering(125+(i%3)*58,76+(i/3)*27,54,18,mx,my)){
            var part=r.materials().get(i);var options=part.ingredient().getItems();List<Component> lines=new ArrayList<>();for(ItemStack item:options)if(lines.size()<6)lines.add(item.getHoverName());
            lines.add(Component.translatable("engineering.custommusic.required",part.count(),menu.owned(part)).withStyle(menu.owned(part)>=part.count()?net.minecraft.ChatFormatting.GREEN:net.minecraft.ChatFormatting.RED));g.renderComponentTooltip(font,lines,mx,my);
        }
    }
}
