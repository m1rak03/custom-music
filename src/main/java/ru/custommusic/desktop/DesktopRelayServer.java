package ru.custommusic.desktop;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Bounded, separate JPEG transport. No image bytes pass through Minecraft's packet channel.
 * Game-thread authorization and revocation are supplied by the caller. */
public final class DesktopRelayServer implements AutoCloseable {
    public static final int MAX_FRAME = 512 * 1024;
    public static final int MAX_CLIENTS = 24;
    public static final int MAGIC = 0x434d4432; // CMDT
    public record Grant(UUID token, UUID player, UUID computer, boolean publisher, long expires) {}
    public interface Authorization { boolean allowed(UUID player, UUID computer, boolean publisher); }
    private final ServerSocket listener;
    private final Authorization authorization;
    private final Map<UUID, Grant> grants = new ConcurrentHashMap<>();
    private final Set<Connection> active = ConcurrentHashMap.newKeySet();
    private final ExecutorService workers = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "CustomMusic desktop TCP"); t.setDaemon(true); return t;
    });
    private final AtomicBoolean closed = new AtomicBoolean();
    private final Semaphore pending = new Semaphore(16);
    private final Semaphore clientSlots = new Semaphore(MAX_CLIENTS);

    public DesktopRelayServer(InetAddress bind, int port, Authorization authorization) throws IOException {
        this(bind,port,authorization,javax.net.ServerSocketFactory.getDefault());
    }
    public DesktopRelayServer(InetAddress bind,int port,Authorization authorization,javax.net.ServerSocketFactory factory)throws IOException {
        this.authorization = Objects.requireNonNull(authorization);
        listener = factory.createServerSocket();
        listener.bind(new InetSocketAddress(bind, port), 32);
        workers.execute(this::accept);
    }
    public int port() { return listener.getLocalPort(); }
    public UUID grant(UUID player, UUID computer, boolean publisher) {
        if (closed.get() || grants.size() >= 128) return null;
        UUID ticket = UUID.randomUUID();
        grants.put(ticket, new Grant(ticket, player, computer, publisher, System.currentTimeMillis() + 12_000));
        return ticket;
    }
    /** Called on Minecraft's server thread only. */
    public void sweep() {
        long now = System.currentTimeMillis();
        grants.values().removeIf(g -> g.expires < now || !authorization.allowed(g.player, g.computer, g.publisher));
        for (Connection c : List.copyOf(active)) {
            if (!authorization.allowed(c.grant.player, c.grant.computer, c.grant.publisher)) c.close();
        }
    }
    public void revoke(UUID computer) {
        grants.values().removeIf(g -> g.computer.equals(computer));
        for (Connection c : List.copyOf(active)) if (c.grant.computer.equals(computer)) c.close();
    }
    public void revokePlayer(UUID player) {
        grants.values().removeIf(g -> g.player.equals(player));
        for (Connection c : List.copyOf(active)) if (c.grant.player.equals(player)) c.close();
    }
    private void accept() {
        while (!closed.get()) {
            try {
                Socket socket = listener.accept();
                socket.setSoTimeout(15_000);
                socket.setTcpNoDelay(true);
                if (active.size() >= MAX_CLIENTS || !pending.tryAcquire()) { socket.close(); continue; }
                workers.execute(() -> { try { authenticate(socket); } finally { pending.release(); } });
            } catch (IOException e) { if (!closed.get()) break; }
        }
    }
    private void authenticate(Socket socket) {
        try {
            DataInputStream in = new DataInputStream(socket.getInputStream());
            if (in.readInt() != MAGIC) { socket.close(); return; }
            Grant grant = grants.remove(new UUID(in.readLong(), in.readLong()));
            if (grant == null || grant.expires < System.currentTimeMillis()) { socket.close(); return; }
            // A ticket grants one connection only. Revocation checked by game-thread sweep.
            if (!clientSlots.tryAcquire()) { socket.close(); return; }
            Connection c = new Connection(socket, in, grant);
            if (grant.publisher) for (Connection other : List.copyOf(active))
                if (other.grant.publisher && other.grant.computer.equals(grant.computer)) other.close();
            active.add(c);
            try{socket.getOutputStream().write(1);socket.getOutputStream().flush();}catch(IOException ex){c.close();return;}
            if (grant.publisher) workers.execute(() -> receive(c));
            else workers.execute(() -> send(c));
        } catch (IOException e) { try { socket.close(); } catch (IOException ignored) {} }
    }
    private void receive(Connection source) {
        try {
            while (!closed.get() && !source.done.get()) {
                RelayPacket packet=RelayPacket.read(source.in);
                long now=System.nanoTime();
                if(packet.kind()==RelayPacket.IMAGE){if(now-source.frameWindow>1_000_000_000L){source.frameWindow=now;source.frames=0;}if(++source.frames>40)break;if(packet.data().length<4||(packet.data()[0]&255)!=255||(packet.data()[1]&255)!=216)break;}
                else {if(packet.data().length<8||packet.data().length%4!=0)break;int rate=java.nio.ByteBuffer.wrap(packet.data()).getInt();if(rate<8000||rate>96000)break;if(now-source.audioWindow>1_000_000_000L){source.audioWindow=now;source.audioBytes=0;}source.audioBytes+=packet.data().length;if(source.audioBytes>420000)break;}
                for(Connection viewer:active)if(!viewer.grant.publisher&&viewer.grant.computer.equals(source.grant.computer)){if(packet.kind()==RelayPacket.IMAGE)viewer.latestImage.set(packet);else {if(!viewer.audio.offer(packet)){viewer.audio.poll();viewer.audio.offer(packet);}}}

            }
        } catch (IOException ignored) {} finally { source.close(); }
    }
    private void send(Connection viewer) {
        try {
            DataOutputStream out = new DataOutputStream(viewer.socket.getOutputStream());
            while (!closed.get() && !viewer.done.get()) {
                RelayPacket audio=viewer.audio.poll(15,TimeUnit.MILLISECONDS);RelayPacket image=viewer.latestImage.getAndSet(null);if(image!=null)image.write(out);if(audio!=null)audio.write(out);
            }
        } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
        catch (IOException ignored) {}
        finally { viewer.close(); }
    }
    private final class Connection implements AutoCloseable {
        final Socket socket; final DataInputStream in; final Grant grant;
        final ArrayBlockingQueue<RelayPacket> audio=new ArrayBlockingQueue<>(16);final java.util.concurrent.atomic.AtomicReference<RelayPacket> latestImage=new java.util.concurrent.atomic.AtomicReference<>();
        final AtomicBoolean done = new AtomicBoolean();
        long frameWindow,audioWindow;int frames,audioBytes;
        Connection(Socket s, DataInputStream i, Grant g) { socket=s; in=i; grant=g; }
        public void close() { if (done.compareAndSet(false,true)) { active.remove(this); audio.clear();latestImage.set(null); try { socket.close(); } catch (IOException ignored) {} finally { clientSlots.release(); } } }
    }
    @Override public void close() {
        if (!closed.compareAndSet(false,true)) return;
        try { listener.close(); } catch (IOException ignored) {}
        for (Connection c : List.copyOf(active)) c.close();
        grants.clear(); workers.shutdownNow();
    }
}
