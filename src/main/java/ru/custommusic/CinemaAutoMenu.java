package ru.custommusic;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.SimpleContainerData;
import ru.custommusic.media.MediaCatalog;

/** Menu-local preview: a button cannot arm a changed source, or use another menu's preview. */
final class CinemaAutoMenu {
 final SimpleContainerData data=new SimpleContainerData(43);
 private CinemaScheduledStart preview;
 private void reset(){preview=null;for(int i=1;i<data.getCount();i++)data.set(i,0);}
 void refresh(CinemaControllerEntity c,net.minecraft.world.entity.player.Player p){
  if(c==null||c.program==null||!p.getUUID().equals(c.owner)||c.program.ready||preview!=null&&c.program!=preview.program())reset();
  data.set(0,c!=null&&c.program!=null&&p.getUUID().equals(c.owner)&&c.program.automatic!=null?2:preview!=null?1:0);
 }
 boolean action(CinemaControllerMenu menu,CinemaControllerEntity c,ServerPlayer p,int action,Map<UUID,MediaCatalog.Entry> catalog,Path dir){
  if(p.isFakePlayer()||c.program==null||c.program.ready||c.program.due<=p.serverLevel().getDayTime()||!p.getUUID().equals(c.owner)||p.containerMenu!=menu||!menu.stillValid(p)||!CinemaProgram.manage(c,p,c.program))return false;
  boolean ok=false;
  if(action==47){reset();if(c.program.automatic==null){preview=CinemaScheduledStart.inspect(c,p,catalog,dir);if(preview!=null){
   String label=preview.entry().id().toString().substring(0,8)+" · "+preview.entry().title().replaceAll("[\\p{C}]"," ");
   int end=Math.min(label.length(),data.getCount()-1);if(end>0&&Character.isHighSurrogate(label.charAt(end-1)))end--;
   for(int i=0;i<end;i++)data.set(i+1,label.charAt(i));ok=true;
  }}}
  if(action==48){var seen=preview;reset();if(seen!=null&&c.program.automatic==null&&seen.sameNow(c,p,catalog,dir)){c.program.automatic=seen;ok=true;}}
  if(action==49){ok=preview!=null||c.program.automatic!=null;reset();c.program.automatic=null;}
  refresh(c,p);return ok;
 }
 String label(){var s=new StringBuilder();for(int i=1;i<data.getCount();i++){char ch=(char)data.get(i);if(ch==0)break;s.append(ch);}return s.toString();}
}
