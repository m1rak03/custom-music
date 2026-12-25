package ru.custommusic.client;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import ru.custommusic.PortableLaptopMenu;

/** Self-contained local workstation, never grants a position-bound desktop or media-network lease. */
public final class PortableLaptopScreen extends AbstractContainerScreen<PortableLaptopMenu> {
    private int page,offset; private String folder="",selected="",confirm="",status="",draft="",savedDraft="";
    private EditBox note,name;
    private List<VirtualDrive.Entry> files=List.of();
    private PortableNoteStore notes;
    private VirtualDrive drive;
    private Button power,theme,filesButton,notesButton,browserButton,save,up,prev,next,mkdir,rename,delete,open,export;
    public PortableLaptopScreen(PortableLaptopMenu m,Inventory inv,Component t){super(m,inv,t);imageWidth=294;imageHeight=220;}
    private static Component tr(String id){return Component.translatable(id);}
    private Button b(int x,int y,int w,Component label,Runnable action){
        return addRenderableWidget(StudioUi.button(label,v->{if(current())action.run();}).bounds(leftPos+x,topPos+y,w,18).tooltip(Tooltip.create(label)).build());
    }
    boolean current(){return minecraft!=null&&minecraft.player!=null&&minecraft.player.containerMenu==menu&&menu.stillValid(minecraft.player);}
    private void command(int i){if(current()&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,i);}
    private void ensureStorage(){
        if(notes!=null&&drive!=null||!current())return;
        try{
            var server=minecraft.getCurrentServer();
            String endpoint=server==null?"singleplayer":server.ip;
            var root=minecraft.gameDirectory.toPath().resolve("config/custommusic/portable-laptops").resolve(VirtualDrive.scope(endpoint,minecraft.player.getUUID().toString(),menu.laptopId().toString()));
            if(notes==null){var store=new PortableNoteStore(root.resolve("notes"));String text=store.read();notes=store;draft=text;savedDraft=text;}
            if(drive==null)drive=new VirtualDrive(root.resolve("files"));
        }catch(Exception ex){status="files.custommusic.manage_reason.io";}
    }
    private void list(){
        try{files=drive==null?List.of():drive.list(folder);offset=Math.clamp(offset,0,Math.max(0,files.size()-1)/3*3);}
        catch(Exception ex){files=List.of();status="files.custommusic.manage_reason.io";}
    }
    private void selectPage(int value){if(!menu.powered())return;page=value;confirm="";status="";rebuildWidgets();}
    private void action(String operation){
        if(!menu.powered()||drive==null||name==null)return;
        try{
            switch(operation){
                case "export"->drive.createText(folder,name.getValue(),draft);
                case "mkdir"->drive.mkdir(folder,name.getValue());
                case "rename"->{if(selected.isEmpty())return;drive.rename(folder,selected,name.getValue());selected="";}
                case "delete"->{if(selected.isEmpty())return;if(!selected.equals(confirm)){confirm=selected;status="files.custommusic.confirm_delete";return;}drive.delete(folder,selected);selected="";}
                default->{return;}
            }
            confirm="";status="laptop.custommusic.saved";list();rebuildWidgets();
        }catch(Exception ex){confirm="";status="files.custommusic.manage_reason.io";}
    }
    @Override protected void init(){
        super.init();ensureStorage();
        power=b(8,24,64,tr("computer.custommusic.power"),()->command(0));
        theme=b(76,24,91,tr("computer.custommusic.theme"),()->{if(menu.powered())command(1);});
        browserButton=b(173,24,113,tr("computer.custommusic.app.browser"),()->{if(menu.powered())minecraft.setScreen(new LaptopBrowserScreen(this));});
        filesButton=b(8,47,135,tr("computer.custommusic.app.files"),()->selectPage(1));
        notesButton=b(148,47,138,tr("laptop.custommusic.notes"),()->selectPage(0));
        if(page==0){
            note=new EditBox(font,leftPos+10,topPos+82,274,20,tr("laptop.custommusic.notes"));note.setMaxLength(PortableNoteStore.MAX_CHARS);note.setValue(draft);note.setResponder(s->draft=s);addRenderableWidget(note);
            save=b(10,110,274,tr("computer.custommusic.save"),()->{if(!menu.powered()||notes==null)return;try{notes.save(draft);savedDraft=draft;status="laptop.custommusic.saved";}catch(Exception ex){status="files.custommusic.manage_reason.io";}});
        }else{
            list();
            up=b(10,70,37,Component.literal("↑"),()->{folder=folder.contains("/")?folder.substring(0,folder.lastIndexOf('/')):"";offset=0;selected="";confirm="";rebuildWidgets();});
            prev=b(201,70,34,Component.literal("<"),()->{offset=Math.max(0,offset-3);rebuildWidgets();});
            next=b(250,70,34,Component.literal(">"),()->{offset+=3;rebuildWidgets();});
            for(int i=0;i<3;i++){int index=offset+i;if(index>=files.size())break;var file=files.get(index);
                b(10,91+i*19,274,Component.literal((file.directory()?"▸ ":"")+font.plainSubstrByWidth(file.name(),230)),()->{
                    if(!menu.powered())return;selected=file.name();confirm="";
                    if(name!=null)name.setValue(file.name());
                });
            }
            open=b(10,149,134,tr("files.custommusic.open"),()->{
                if(!menu.powered()||selected.isEmpty()||drive==null)return;
                try{
                    var item=files.stream().filter(v->v.name().equals(selected)).findFirst().orElseThrow();
                    if(item.directory()){folder=folder.isEmpty()?selected:folder+"/"+selected;selected="";offset=0;rebuildWidgets();}
                    else {if(!savedDraft.equals(draft)){status="computer.custommusic.save";return;}draft=drive.readText(folder,item.name());selectPage(0);}
                }catch(Exception ex){status="files.custommusic.manage_reason.io";}
            });
            export=b(150,149,134,tr("computer.custommusic.save"),()->action("export"));
            name=new EditBox(font,leftPos+10,topPos+168,274,17,tr("files.custommusic.name"));name.setMaxLength(80);name.setValue(selected);addRenderableWidget(name);
            mkdir=b(10,188,89,tr("files.custommusic.mkdir"),()->action("mkdir"));
            rename=b(102,188,89,tr("files.custommusic.rename"),()->action("rename"));
            delete=b(194,188,90,tr("files.custommusic.delete"),()->action("delete"));
        }
        containerTick();
    }
    @Override protected void containerTick(){
        super.containerTick();if(power==null)return;if(!current()){onClose();return;}
        boolean on=menu.powered();for(var child:children())if(child instanceof AbstractWidget widget&&widget!=power)widget.visible=on;power.setMessage(tr(on?"pocketremote.custommusic.turn_off":"computer.custommusic.power"));
        theme.active=browserButton.active=filesButton.active=notesButton.active=on;
        if(page==0&&note!=null&&save!=null){note.setEditable(on&&notes!=null);save.active=on&&notes!=null;}
        if(page==1&&up!=null){
            up.active=on&&!folder.isEmpty();prev.active=on&&offset>0;next.active=on&&offset+3<files.size();
            mkdir.active=export.active=on&&drive!=null;open.active=rename.active=delete.active=on&&drive!=null&&!selected.isEmpty();if(name!=null)name.setEditable(on);
        }
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);
        int color=switch(menu.theme()){case 1->0xff42364d;case 2->0xff234e47;default->0xff2a3e50;};
        g.fill(leftPos+6,topPos+4,leftPos+imageWidth-6,topPos+20,color);
    }
    private void row(GuiGraphics g,String value,int x,int y,int max,int color){g.drawString(font,font.plainSubstrByWidth(value,max),x,y,color,false);}
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        row(g,title.getString(),10,8,180,StudioUi.INK);
        row(g,(menu.powered()?"●":"○")+"  "+menu.theme(),245,8,40,menu.powered()?StudioUi.GREEN:StudioUi.MUTED);
        if(!menu.powered())return;
        if(page==0){row(g,Component.translatable("laptop.custommusic.local").getString(),10,70,274,StudioUi.MUTED);
            row(g,draft.length()+" / "+PortableNoteStore.MAX_CHARS,10,135,274,StudioUi.MUTED);
            if(!status.isEmpty())row(g,tr(status).getString(),10,155,274,StudioUi.COPPER);
        }else{
            row(g,folder.isEmpty()?"/":"/"+folder,53,75,140,StudioUi.INK);
            if(!status.isEmpty())row(g,tr(status).getString(),10,209,274,StudioUi.COPPER);
        }
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){super.render(g,mx,my,partial);renderTooltip(g,mx,my);}
}
