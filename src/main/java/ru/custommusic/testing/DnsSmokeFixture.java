package ru.custommusic.testing;

import java.io.*;
import java.net.*;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.xbill.DNS.*;

/** Loopback-only DNS fixture. Excluded from the release JAR with the other test classes. */
public final class DnsSmokeFixture implements AutoCloseable {
    @FunctionalInterface public interface Handler { Message reply(Message query, boolean tcp) throws Exception; }
    private final ServerSocket tcp;
    private final DatagramSocket udp;
    private final Set<Socket> clients = ConcurrentHashMap.newKeySet();
    private final AtomicInteger udpCount = new AtomicInteger(), tcpCount = new AtomicInteger();
    public DnsSmokeFixture(Handler handler) throws IOException {
        var address = InetAddress.getByAddress(new byte[]{127,0,0,1});
        tcp = new ServerSocket(0, 8, address);
        try { udp = new DatagramSocket(new InetSocketAddress(address, tcp.getLocalPort())); }
        catch (IOException ex) { tcp.close(); throw ex; }
        Thread.startVirtualThread(() -> {
            while (!udp.isClosed()) try {
                var packet = new DatagramPacket(new byte[65535], 65535); udp.receive(packet); udpCount.incrementAndGet();
                var query = new Message(java.util.Arrays.copyOf(packet.getData(),packet.getLength()));
                var reply = handler.reply(query, false);
                if (reply != null) { byte[] bytes = reply.toWire(); udp.send(new DatagramPacket(bytes, bytes.length, packet.getSocketAddress())); }
            } catch (Exception ex) { if (udp.isClosed()) return; }
        });
        Thread.startVirtualThread(() -> {
            while (!tcp.isClosed()) try {
                var client = tcp.accept(); clients.add(client); client.setSoTimeout(5000);
                Thread.startVirtualThread(() -> {
                    try (client) {
                        var in = new DataInputStream(client.getInputStream()); var out = new DataOutputStream(client.getOutputStream());
                        while (!client.isClosed()) {
                            int size = in.readUnsignedShort(); if (size < 12) break;
                            byte[] query = in.readNBytes(size); if (query.length != size) break;
                            tcpCount.incrementAndGet(); var reply = handler.reply(new Message(query), true);
                            if (reply != null) { byte[] bytes = reply.toWire(); out.writeShort(bytes.length); out.write(bytes); out.flush(); }
                        }
                    } catch (Exception ignored) {} finally { clients.remove(client); }
                });
            } catch (IOException ex) { if (tcp.isClosed()) return; }
        });
    }
    public int port() { return tcp.getLocalPort(); }
    public String endpoint() { return "127.0.0.1:" + port(); }
    public int udpQueries() { return udpCount.get(); }
    public int tcpQueries() { return tcpCount.get(); }
    public static Message response(Message query, org.xbill.DNS.Record... records) {
        var reply = new Message(query.getHeader().getID());
        reply.getHeader().setFlag(Flags.QR); reply.getHeader().setFlag(Flags.RA);
        reply.addRecord(query.getQuestion(), Section.QUESTION);
        for (var record : records) reply.addRecord(record, Section.ANSWER);
        return reply;
    }
    public void close() throws IOException { udp.close(); tcp.close(); for (var client : clients) client.close(); }
}
