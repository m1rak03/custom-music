package ru.custommusic;
import java.util.*;
import net.minecraft.nbt.*;
/** Server-only, bounded exact identities. Malformed saved rankings fail closed. */
public final class MediaPriorities {
 private MediaPriorities(){}
 public static void save(CompoundTag parent,List<MediaRouteBinding> ranks){
  if(ranks.isEmpty())return;
  var list=new ListTag();for(var r:ranks){var t=new CompoundTag();r.save(t,"Binding");list.add(t);}parent.put("MediaPriorities",list);
 }
 public static List<MediaRouteBinding> read(CompoundTag parent){
  if(!parent.contains("MediaPriorities"))return List.of();
  if(!(parent.get("MediaPriorities") instanceof ListTag list)||list.size()>PriorityOrder.LIMIT||list.isEmpty())return List.of(MediaRouteBinding.INVALID);
  var result=new ArrayList<MediaRouteBinding>();var ids=new HashSet<UUID>();
  for(var elem:list){if(!(elem instanceof CompoundTag tag))return List.of(MediaRouteBinding.INVALID);
   var r=MediaRouteBinding.read(tag,"Binding");if(r==null||!r.valid()||!r.ownerKnown()||!ids.add(r.id()))return List.of(MediaRouteBinding.INVALID);result.add(r);}
  return List.copyOf(result);
 }
}
