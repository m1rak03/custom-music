import ru.custommusic.desktop.DesktopRelayServer;
import ru.custommusic.DesktopFrameCodec;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** JDK-only end-to-end TCP smoke: game packet authorization is separately reviewed. */
public final class DesktopRelaySmoke {
    static Socket connect(int port,UUID ticket) throws Exception {
        Socket s=new Socket("127.0.0.1",port);s.setSoTimeout(5000);
        DataOutputStream out=new DataOutputStream(s.getOutputStream());
        out.writeInt(DesktopRelayServer.MAGIC);out.writeLong(ticket.getMostSignificantBits());out.writeLong(ticket.getLeastSignificantBits());out.flush();
        return s;
    }
    static void check(boolean yes,String why){if(!yes)throw new AssertionError(why);}
    public static void main(String[] args) throws Exception {
        UUID computer=UUID.randomUUID(), sender=UUID.randomUUID(), watcher1=UUID.randomUUID(),watcher2=UUID.randomUUID();
        Set<UUID> allowed=ConcurrentHashMap.newKeySet();allowed.add(sender);allowed.add(watcher1);allowed.add(watcher2);
        try(var server=new DesktopRelayServer(InetAddress.getLoopbackAddress(),0,(user,id,publisher)->allowed.contains(user)&&computer.equals(id))) {
            try(Socket publisher=connect(server.port(),server.grant(sender,computer,true));
                Socket view1=connect(server.port(),server.grant(watcher1,computer,false));
                Socket view2=connect(server.port(),server.grant(watcher2,computer,false))) {
                Thread.sleep(100);
                int[] pixels=new int[512*288];Random random=new Random(42);
                for(int i=0;i<pixels.length;i++)pixels[i]=random.nextInt(0x1000000);
                byte[] jpeg=DesktopFrameCodec.encode(pixels,512,288);
                check(jpeg.length<=DesktopRelayServer.MAX_FRAME,"encoded frame exceeds limit");
                DataOutputStream tx=new DataOutputStream(publisher.getOutputStream());
                tx.writeInt(jpeg.length);tx.write(jpeg);tx.flush();
                for(Socket viewer:List.of(view1,view2)) {
                    DataInputStream rx=new DataInputStream(viewer.getInputStream());int size=rx.readInt();
                    check(size==jpeg.length,"wrong size");byte[] received=new byte[size];rx.readFully(received);
                    check(Arrays.equals(received,jpeg),"relay corrupted frame");
                    check(DesktopFrameCodec.decode(received).length==512*288,"decoder pixels");
                }
                allowed.remove(watcher2);server.sweep();
                check(view2.getInputStream().read()==-1,"revoked viewer still connected");
                check(server.grant(sender,computer,false)!=null,"grant issue");
            }
            Socket denied=connect(server.port(),UUID.randomUUID());
            check(denied.getInputStream().read()==-1,"unissued ticket accepted");denied.close();
        }
        System.out.println("PASS: two independent authorized viewers received identical JPEG, revoked watcher closed, invalid ticket rejected");
    }
}
