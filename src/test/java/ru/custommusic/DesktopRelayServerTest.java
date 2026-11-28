package ru.custommusic;

import org.junit.jupiter.api.Test;
import ru.custommusic.desktop.DesktopRelayServer;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import static org.junit.jupiter.api.Assertions.*;

/** Network tests run without a Minecraft client once Gradle dependencies are available. */
public class DesktopRelayServerTest {
    private static Socket connect(int port, UUID ticket) throws IOException {
        Socket socket = new Socket("127.0.0.1",port);
        socket.setSoTimeout(5_000);
        var out = new DataOutputStream(socket.getOutputStream());
        out.writeInt(DesktopRelayServer.MAGIC);
        out.writeLong(ticket.getMostSignificantBits());
        out.writeLong(ticket.getLeastSignificantBits());
        out.flush();
        return socket;
    }
    @Test void deliversSameFrameToTwoWatchersAndRevokesAccess() throws Exception {
        UUID device=UUID.randomUUID(), host=UUID.randomUUID(), a=UUID.randomUUID(), b=UUID.randomUUID();
        Set<UUID> permitted=ConcurrentHashMap.newKeySet();
        permitted.addAll(List.of(host,a,b));
        try(var relay=new DesktopRelayServer(InetAddress.getLoopbackAddress(),0,
                (player,id,publisher)->device.equals(id)&&permitted.contains(player));
            var origin=connect(relay.port(),relay.grant(host,device,true));
            var viewerA=connect(relay.port(),relay.grant(a,device,false));
            var viewerB=connect(relay.port(),relay.grant(b,device,false))) {
            // Prevent timing races between TCP handshake and first published frame.
            Thread.sleep(100);
            int[] image=new int[DesktopFrameCodec.WIDTH*DesktopFrameCodec.HEIGHT];
            Arrays.fill(image,0x2468ac);
            byte[] jpeg=DesktopFrameCodec.encode(image,DesktopFrameCodec.WIDTH,DesktopFrameCodec.HEIGHT);
            var out=new DataOutputStream(origin.getOutputStream());out.writeInt(jpeg.length);out.write(jpeg);out.flush();
            for(var viewer:List.of(viewerA,viewerB)){
                var input=new DataInputStream(viewer.getInputStream());
                int length=input.readInt();assertEquals(jpeg.length,length);
                byte[] received=new byte[length];input.readFully(received);
                assertArrayEquals(jpeg,received);
            }
            permitted.remove(b);relay.sweep();
            assertEquals(-1,viewerB.getInputStream().read());
            assertNotEquals(-1,viewerA.getInputStream().available());
        }
    }
    @Test void rejectsTicketsNotIssuedByGameAndChecksDimensions() throws Exception {
        try(var relay=new DesktopRelayServer(InetAddress.getLoopbackAddress(),0,(a,b,c)->true);
            var unauthorized=connect(relay.port(),UUID.randomUUID())) {
            assertEquals(-1,unauthorized.getInputStream().read());
            assertThrows(IllegalArgumentException.class,()->DesktopFrameCodec.encode(new int[5],5,1));
            assertThrows(IOException.class,()->DesktopFrameCodec.decode(new byte[DesktopFrameCodec.MAX_FRAME_BYTES+1]));
        }
    }
}
