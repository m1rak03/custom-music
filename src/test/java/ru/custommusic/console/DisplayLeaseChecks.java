package ru.custommusic.console;
import java.util.UUID;
public final class DisplayLeaseChecks {
 static int n;
 static void ok(boolean v){if(!v)throw new AssertionError("case "+(n+1));n++;}
 public static void main(String[] args){run();System.out.println(n+" monitor-port lease checks passed");}
 static void run(){
  var a=UUID.randomUUID();var b=UUID.randomUUID();var lease=new ConsoleDisplayLease();
  ok(lease.id()==null&&!lease.matches(a,17));ok(lease.claim(a,17,false));ok(lease.matches(a,17));
  ok(!lease.claim(b,18,true)&&lease.matches(a,17));ok(!lease.claim(a,18,true)&&lease.matches(a,17));
  ok(!lease.release(b,17)&&lease.matches(a,17));ok(!lease.release(a,18));ok(lease.release(a,17)&&lease.id()==null);
  ok(lease.claim(a,17,false)&&lease.claim(b,18,false)&&lease.matches(b,18));
  ok(!lease.release(a,17));lease.clear();ok(lease.id()==null);
 }
}
