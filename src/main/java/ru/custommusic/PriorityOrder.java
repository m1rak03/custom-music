package ru.custommusic;
import java.util.*;
import java.util.function.Predicate;
/** Ranked routes never imply an unranked alternative. */
public final class PriorityOrder {
 private PriorityOrder(){}
 public static final int LIMIT=4;
 public static boolean valid(Collection<?> ranks){
  return ranks!=null&&ranks.size()<=LIMIT&&ranks.stream().noneMatch(Objects::isNull)&&new HashSet<>(ranks).size()==ranks.size();
 }
 public static <T>T first(List<T> ordered,Predicate<T> allowed){
  if(!valid(ordered))return null;
  for(T option:ordered)if(allowed.test(option))return option;
  return null;
 }
}
