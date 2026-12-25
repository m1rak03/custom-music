package ru.custommusic.console;
/** Positive tick records; independent slots, zero = no record. */
public final class ConsoleRecords {
 public static final int SLOTS=16,MAX=72000;
 private final int[] values=new int[SLOTS];
 public int best(int slot){return slot<0||slot>=SLOTS?0:values[slot];}
 public boolean record(int slot,int time){
  if(slot<0||slot>=SLOTS||time<1||time>MAX||(values[slot]>0&&values[slot]<=time))return false;
  values[slot]=time;return true;
 }
 public void reset(){java.util.Arrays.fill(values,0);}
 public int[] save(){return values.clone();}
 public static ConsoleRecords load(int[] data){
  var out=new ConsoleRecords();if(data!=null&&data.length==SLOTS)for(int i=0;i<SLOTS;i++)if(data[i]>=0&&data[i]<=MAX)out.values[i]=data[i];return out;
 }
}
