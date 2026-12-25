package ru.custommusic.client;

import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import java.util.*;

public class EngineeringScreen extends ScalableNativeInventoryScreen<EngineeringMenu> {
    private EditBox search;
    private Button assemble, previous, next,researchButton,applySkin,restoreSkin;
    private final List<Button> rows=new ArrayList<>();
    private String category="",query="";
    private ResearchClient research;
    private ProgressionNetwork.Snapshot presented;
    private int page;
    private List<Integer> filtered=List.of();
    public EngineeringScreen(EngineeringMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=310;imageHeight=240;inventoryLabelX=8;inventoryLabelY=185;}
    private String tr(String key){return Component.translatable("engineering.custommusic."+key).getString();}
    @Override protected void init(){
        if(search!=null)query=search.getValue();
        super.init();rows.clear();
        if(research==null||!research.current())research=new ResearchClient(this,menu,menu.containerId);
        research.tick();
        researchButton=addRenderableWidget(new StudioUi.ActionButton(leftPos+205,topPos+4,97,16,ResearchLabels.tr("open"),this::openResearch));
        researchButton.setTooltip(Tooltip.create(ResearchLabels.tr("title")));
        for(int i=0;i<6;i++){
            String cat=EngineeringRecipe.CATEGORIES.get(i);
            Button b=addRenderableWidget(new StudioUi.ActionButton(leftPos+8+i*49,topPos+23,48,18,tr("short."+cat),()->{category=category.equals(cat)?"":cat;page=0;refresh();chooseVisible();},false,false,()->category.equals(cat)));
            b.setTooltip(Tooltip.create(Component.translatable("engineering.custommusic.category."+cat)));
        }
        search=addRenderableWidget(new EditBox(font,leftPos+9,topPos+46,104,17,Component.translatable("engineering.custommusic.search")));
        search.setMaxLength(128);search.setHint(Component.translatable("engineering.custommusic.search"));search.setValue(query);search.setResponder(s->{query=s;page=0;refresh();chooseVisible();});
        for(int i=0;i<5;i++) {final int row=i;rows.add(addRenderableWidget(new StudioUi.ActionButton(leftPos+8,topPos+66+i*14,106,13,"",()->{int at=page*5+row;if(at<filtered.size())select(filtered.get(at));},false,true,()->{int at=page*5+row;return at<filtered.size()&&filtered.get(at)==menu.selectedIndex();})));}
        previous=addRenderableWidget(new StudioUi.ActionButton(leftPos+8,topPos+137,24,18,"<",()->{page--;refresh();}));
        next=addRenderableWidget(new StudioUi.ActionButton(leftPos+60,topPos+137,24,18,">",()->{page++;refresh();}));
        assemble=addRenderableWidget(new StudioUi.ActionButton(leftPos+225,topPos+137,77,18,tr("craft"),()->{var r=displayed();if(r!=null&&menu.ready()&&!locked(gate(r))&&minecraft.gameMode!=null&&minecraft.player!=null&&minecraft.player.containerMenu==menu){minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0);if(research!=null)research.refresh();}},true,false,()->false));
        applySkin=skinButton(198,"apply",EngineeringMenu.APPLY_SHOWER_SKIN);
        restoreSkin=skinButton(218,"restore",EngineeringMenu.RESTORE_STANDARD_SKIN);
        assemble.setTooltip(Tooltip.create(Component.translatable("engineering.custommusic.help")));
        refresh();
    }
    private Button skinButton(int y,String label,int id){
        Component name=Component.translatable("cosmetic.custommusic."+label);
        var button=addRenderableWidget(new StudioUi.ActionButton(leftPos+8,topPos+y,59,17,name.getString(),()->{
            if(minecraft!=null&&minecraft.gameMode!=null&&minecraft.player!=null&&minecraft.player.containerMenu==menu&&menu.stillValid(minecraft.player))
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
        }));
        button.setTooltip(Tooltip.create(Component.translatable("cosmetic.custommusic.slots")));return button;
    }
    private void openResearch(){
        if(minecraft==null||minecraft.player==null||minecraft.player.containerMenu!=menu||!menu.stillValid(minecraft.player))return;
        var gate=gate(displayed());String preferred=locked(gate)&&!gate.missingMilestones().isEmpty()?gate.missingMilestones().getFirst():null;
        minecraft.setScreen(new ResearchTreeScreen(this,menu,menu.containerId,preferred));
    }
    void researchReply(ProgressionNetwork.Snapshot value){if(research!=null){research.accept(value);refresh();}}
    private ProgressionNetwork.Gate gate(EngineeringRecipe recipe){
        var snapshot=research==null?null:research.snapshot();
        if(snapshot==null||recipe==null)return null;
        var id=BuiltInRegistries.ITEM.getKey(recipe.result().getItem());
        return id==null?null:snapshot.gate(id.toString());
    }
    private boolean locked(ProgressionNetwork.Gate gate){
        var snapshot=research==null?null:research.snapshot();
        return gate!=null&&snapshot!=null&&snapshot.progressAvailable()&&snapshot.mode()==ProgressionNetwork.Mode.GATED&&!snapshot.creative()
            &&gate.status()==TechnologyProgression.GateStatus.LOCKED;
    }
    private Component gateHint(ProgressionNetwork.Gate gate){
        if(locked(gate)){String names=String.join(", ",gate.missingMilestones().stream().map(id->ResearchLabels.milestone(id).getString()).toList());
            return Component.literal(ResearchLabels.tr("recipe_locked").getString()+(names.isBlank()?"":"\n"+ResearchLabels.tr("recipe_requires",names).getString()));}
        var snapshot=research==null?null:research.snapshot();
        if((snapshot!=null&&!snapshot.progressAvailable())||(gate!=null&&gate.status()==TechnologyProgression.GateStatus.PROGRESS_UNAVAILABLE))return ResearchLabels.tr("recipe_unavailable");
        return null;
    }
    private Component recipeName(int index){
        var holder=menu.recipes.get(index);
        var name=holder.value().result().getHoverName();
        return holder.id().getNamespace().equals(CustomMusic.ID)&&holder.id().getPath().startsWith("component_")
            ?Component.literal("[+] ").append(name):name;
    }
    private EngineeringRecipe displayed(){return filtered.contains(menu.selectedIndex())?menu.selected():null;}
    private void chooseVisible(){if(!filtered.isEmpty()&&!filtered.contains(menu.selectedIndex()))select(filtered.get(0));}
    private void select(int index){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,index+1);}
    private void refresh(){
        if(search==null||previous==null||assemble==null)return;
        presented=research==null?null:research.snapshot();
        if(researchButton!=null){Component state=presented==null?ResearchLabels.tr(research!=null&&research.status()==ResearchClient.Status.LOADING?"loading":"state_unknown"):
            ResearchLabels.tr(!presented.progressAvailable()?"state_unknown":presented.creative()?"creative":presented.mode()==ProgressionNetwork.Mode.LEGACY?"legacy":"gated");
            researchButton.setTooltip(Tooltip.create(Component.literal(ResearchLabels.tr("title").getString()+"\n"+state.getString())));}
        String needle=search.getValue().toLowerCase(Locale.ROOT);List<Integer> found=new ArrayList<>();
        for(int i=0;i<menu.recipes.size();i++){var holder=menu.recipes.get(i);var r=holder.value();if((category.isEmpty()||category.equals(r.category()))&&(r.result().getHoverName().getString().toLowerCase(Locale.ROOT).contains(needle)||holder.id().toString().contains(needle)))found.add(i);}
        filtered=found;page=Math.clamp(page,0,Math.max(0,(filtered.size()-1)/5));
        for(int i=0;i<rows.size();i++){int at=page*5+i;Button row=rows.get(i);row.visible=at<filtered.size();if(row.visible){var r=menu.recipes.get(filtered.get(at)).value();var gate=gate(r);Component name=recipeName(filtered.get(at)), hint=gateHint(gate);row.setMessage(locked(gate)?Component.literal("! "+name.getString()):name);row.setTooltip(Tooltip.create(hint==null?name:Component.literal(name.getString()+"\n"+hint.getString())));}}
        if(applySkin!=null&&restoreSkin!=null){applySkin.active=menu.finishReady(HeadphoneFinish.Style.SHOWER_HEAD);restoreSkin.active=menu.finishReady(HeadphoneFinish.Style.STANDARD);}
        previous.active=page>0;next.active=(page+1)*5<filtered.size();
        var r=displayed();var gate=gate(r);boolean locked=locked(gate);
        assemble.active=r!=null&&menu.ready()&&!locked;assemble.setMessage(locked?ResearchLabels.tr("recipe_locked_short"):Component.literal(tr("craft")));
        var hint=gateHint(gate);assemble.setTooltip(Tooltip.create(hint==null?Component.translatable("engineering.custommusic.help"):hint));
    }
    @Override protected void containerTick(){super.containerTick();if(menu.takeResearchEntry()&&minecraft.screen==this&&minecraft.player!=null&&minecraft.player.containerMenu==menu&&menu.stillValid(minecraft.player)){openResearch();return;}if(research!=null)research.tick();refresh();}
    @Override public void removed(){if(research!=null){research.close();research=null;presented=null;}super.removed();}
    @Override public boolean keyPressed(int key,int scan,int modifiers){if(search!=null&&search.isFocused()&&key!=256&&key!=org.lwjgl.glfw.GLFW.GLFW_KEY_TAB){return search.keyPressed(key,scan,modifiers)||search.canConsumeInput();}return super.keyPressed(key,scan,modifiers);}
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);StudioUi.panel(g,leftPos+119,topPos+44,183,90);
        EngineeringRecipe r=displayed();
        if(r!=null){g.renderItem(r.result(),leftPos+125,topPos+48);g.renderItemDecorations(font,r.result(),leftPos+125,topPos+48);
            for(int i=0;i<r.materials().size();i++){var part=r.materials().get(i);int x=leftPos+125+(i%3)*58,y=topPos+76+(i/3)*27;boolean enough=menu.owned(part)>=part.count();StudioUi.slot(g,x,y,enough);ItemStack[] options=part.ingredient().getItems();if(options.length>0)g.renderFakeItem(options[(int)((System.currentTimeMillis()/1500)%options.length)],x,y);g.drawString(font,Math.min(menu.owned(part),part.count())+"/"+part.count(),x+19,y+4,enough?StudioUi.GREEN:StudioUi.RED,false);if(!enough){g.fill(x-1,y-1,x+17,y,StudioUi.RED);g.fill(x-1,y+16,x+17,y+17,StudioUi.RED);}}
        }
        for(var slot:menu.slots)StudioUi.slot(g,leftPos+slot.x,topPos+slot.y,false);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,font.plainSubstrByWidth(title.getString(),188),10,7,StudioUi.INK,false);
        EngineeringRecipe r=displayed();if(r!=null){g.drawString(font,font.plainSubstrByWidth(recipeName(menu.selectedIndex()).getString(),150),145,51,StudioUi.INK,false);g.drawString(font,tr("materials"),125,65,StudioUi.MUTED,false);}
        if(filtered.isEmpty())g.drawWordWrap(font,Component.translatable("engineering.custommusic.empty"),12,70,96,StudioUi.MUTED);
        g.drawString(font,(page+1)+"/"+Math.max(1,(filtered.size()+4)/5),35,142,StudioUi.MUTED,false);
        wrapLabel(g,playerInventoryTitle,8,185,60,1,StudioUi.MUTED);
        if(r!=null&&locked(gate(r)))wrapLabel(g,ResearchLabels.tr("recipe_locked_short"),8,160,60,2,StudioUi.RED);
        else if(r!=null&&!menu.ready())wrapLabel(g,Component.translatable("engineering.custommusic.missing"),8,160,60,2,StudioUi.RED);
    }
    /** The inventory frame begins at x73. Labels in its left rail must not paint over actual slots. */
    private void wrapLabel(GuiGraphics g,Component label,int x,int y,int width,int maxLines,int color){
        var lines=font.split(label,width);
        for(int i=0;i<Math.min(maxLines,lines.size());i++)g.drawString(font,lines.get(i),x,y+i*font.lineHeight,color,false);
    }
    @Override protected void beforePanelRender(){if(research!=null&&research.snapshot()!=presented)refresh();}
    @Override protected void panelTooltips(GuiGraphics g,int mx,int my,int sx,int sy){
        super.panelTooltips(g,mx,my,sx,sy);EngineeringRecipe r=displayed();if(r==null)return;
        if(isHovering(125,48,16,16,mx,my))g.renderTooltip(font,r.result(),sx,sy);
        for(int i=0;i<r.materials().size();i++)if(isHovering(125+(i%3)*58,76+(i/3)*27,54,18,mx,my)){
            var part=r.materials().get(i);var options=part.ingredient().getItems();List<Component> lines=new ArrayList<>();for(ItemStack item:options)if(lines.size()<6)lines.add(item.getHoverName());
            lines.add(Component.translatable("engineering.custommusic.required",part.count(),menu.owned(part)).withStyle(menu.owned(part)>=part.count()?net.minecraft.ChatFormatting.GREEN:net.minecraft.ChatFormatting.RED));g.renderComponentTooltip(font,lines,sx,sy);
        }
    }
}
