package ru.custommusic.console;
import java.util.UUID;
public final class ConsoleChecks {
 static int n;
 static void ok(boolean b){if(!b)throw new AssertionError("case "+(n+1));n++;}
 public static void main(String[] args){run();System.out.println(n+" checks passed");}
 static void run(){
  var f=new ConsoleFrame();f.clear(31);f.rect(-3,-3,8,7,5);ok(f.get(0,0)==5);ok(f.get(4,3)==5);ok(f.get(5,3)==31);
  var copy=ConsoleFrame.decode(f.bytes());ok(copy.get(4,3)==5);ok(copy.get(63,35)==31);ok(ConsoleFrame.decode(new byte[5])==null);
  var raw=f.bytes();raw[0]=-1;ok(f.get(0,0)==5);ok(ConsoleFrame.decode(raw)==null);
  var r=new ConsoleRecords();ok(r.best(0)==0);ok(!r.record(-1,15));ok(!r.record(0,0));ok(r.record(0,400));ok(!r.record(0,500));ok(r.record(0,399));ok(r.best(0)==399);
  var values=r.save();values[0]=1;ok(r.best(0)==399);ok(ConsoleRecords.load(new int[]{-1}).best(0)==0);ok(ConsoleRecords.load(r.save()).best(0)==399);
  var uuid=UUID.randomUUID();var nonce=UUID.randomUUID();var guard=new ConsoleInput(uuid,nonce);
  ok(!guard.accept(uuid,UUID.randomUUID(),1,1,1));ok(!guard.accept(UUID.randomUUID(),nonce,1,1,1));ok(guard.accept(uuid,nonce,1,1,1));
  ok(!guard.accept(uuid,nonce,1,2,2));ok(!guard.accept(uuid,nonce,2,1,1));ok(!guard.accept(uuid,nonce,2,2,128));ok(guard.accept(uuid,nonce,2,2,ConsoleGame.LEFT));
  ok(guard.mask(3)==ConsoleGame.LEFT);ok(guard.mask(13)==0);
 }
}
