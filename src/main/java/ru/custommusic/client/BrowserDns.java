package ru.custommusic.client;

import java.io.IOException;
import java.net.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.xbill.DNS.*;
import org.xbill.DNS.lookup.LookupSession;

/** Per-browser-gateway resolver. Never changes JVM/Windows DNS or proxy settings. */
public final class BrowserDns {
    public enum Mode { SYSTEM, CUSTOM }
    public record Settings(Mode mode, List<String> servers) {
        public static final Settings DEFAULT = new Settings(Mode.SYSTEM, List.of());
        public Settings {
            Objects.requireNonNull(mode);
            servers = servers == null ? List.of() : List.copyOf(servers);
            if (servers.size() > 4 || mode == Mode.CUSTOM && servers.isEmpty()) throw new IllegalArgumentException("dns_servers");
            for (String server : servers) endpoint(server);
        }
        public static Settings custom(String text) {
            return new Settings(Mode.CUSTOM, Arrays.stream(text.strip().split("[,;\\s]+"))
                .filter(s -> !s.isEmpty()).distinct().toList());
        }
    }

    private final Settings settings;
    private final int timeout;
    private final Executor executor;
    private final LookupSession session;
    private final ConcurrentMap<String, CompletableFuture<InetAddress[]>> pending = new ConcurrentHashMap<>();

    public BrowserDns(Settings settings, int timeout, Executor executor) {
        this.settings = settings; this.timeout = timeout; this.executor = executor;
        if (settings.mode() == Mode.SYSTEM) { session = null; return; }
        var resolvers = new ArrayList<Resolver>();
        for (String server : settings.servers()) {
            var resolver = new SimpleResolver(endpoint(server));
            resolver.setTimeout(Duration.ofMillis(Math.max(250, Math.min(2000, timeout / settings.servers().size()))));
            resolvers.add(resolver);
        }
        var resolver = new ExtendedResolver(resolvers);
        resolver.setRetries(1); resolver.setLoadBalance(false); resolver.setTimeout(Duration.ofMillis(timeout));
        var cache = new Cache(); cache.setMaxEntries(512); cache.setMaxCache(300); cache.setMaxNCache(10);
        session = LookupSession.builder().resolver(resolver).maxRedirects(8).clearSearchPath()
            .hostsFileParser(null).cache(cache).executor(executor).build();
    }

    /** DNS servers must be numeric IPs: their own addresses never require system DNS bootstrap. */
    public static InetSocketAddress endpoint(String value) {
        try {
            if (value.isBlank() || value.length() > 128 || value.chars().anyMatch(Character::isWhitespace)) throw new IllegalArgumentException();
            String ip = value; int port = 53;
            if (value.startsWith("[")) {
                int end = value.indexOf(']'); if (end < 0) throw new IllegalArgumentException();
                ip = value.substring(1, end);
                String tail = value.substring(end + 1);
                if (!tail.isEmpty()) { if (!tail.startsWith(":")) throw new IllegalArgumentException(); port = Integer.parseInt(tail.substring(1)); }
            } else if (value.indexOf(':') == value.lastIndexOf(':') && value.contains(":")) {
                int split = value.indexOf(':'); ip = value.substring(0, split); port = Integer.parseInt(value.substring(split + 1));
            }
            byte[] bytes = literal(ip);
            if (bytes == null || port < 1 || port > 65535) throw new IllegalArgumentException();
            var address = InetAddress.getByAddress(bytes);
            if (address.isAnyLocalAddress() || address.isMulticastAddress()) throw new IllegalArgumentException();
            return new InetSocketAddress(address, port);
        } catch (RuntimeException | UnknownHostException ex) { throw new IllegalArgumentException("dns_servers"); }
    }

    static byte[] literal(String host) {
        byte[] bytes = Address.toByteArray(host, Address.IPv4);
        return bytes != null ? bytes : Address.toByteArray(host, Address.IPv6);
    }

    public static String normalize(String input) {
        String host = input.strip();
        if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length()-1);
        if (literal(host) != null) return host;
        if (host.isEmpty() || host.length() > 253 || host.chars().anyMatch(Character::isISOControl)) throw new IllegalArgumentException("dns_host");
        return IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
    }

    public CompletableFuture<InetAddress[]> resolve(String input) {
        final String host;
        try { host = normalize(input); } catch (IllegalArgumentException ex) { return CompletableFuture.failedFuture(new UnknownHostException("Invalid DNS name")); }
        try {
            byte[] ip = literal(host);
            if (ip != null) return CompletableFuture.completedFuture(new InetAddress[]{InetAddress.getByAddress(host, ip)});
            if (host.equals("localhost") || host.endsWith(".localhost")) return CompletableFuture.completedFuture(new InetAddress[]{InetAddress.getByAddress(host, new byte[]{127,0,0,1})});
        } catch (UnknownHostException ex) { return CompletableFuture.failedFuture(ex); }
        var result = new CompletableFuture<InetAddress[]>();
        var existing = pending.putIfAbsent(host, result);
        // Only the resolver owns the shared lookup. Caller cancellation or
        // sorting/mutating its address array must not affect other callers.
        if (existing != null) return callerResult(existing);
        try {
            CompletableFuture<InetAddress[]> lookup;
            if (session == null) lookup = CompletableFuture.supplyAsync(() -> {
                try { return InetAddress.getAllByName(host); } catch (UnknownHostException ex) { throw new CompletionException(ex); }
            }, executor);
            else {
                var name = Name.fromString(host, Name.root);
                lookup = query(name, Type.A).thenCombine(query(name, Type.AAAA), (a,b) -> {
                    var addresses = new ArrayList<>(a.addresses()); addresses.addAll(b.addresses());
                    if (addresses.isEmpty()) throw new CompletionException(failure(a.failure() != null ? a.failure() : b.failure()));
                    return addresses.stream().distinct().limit(32).toArray(InetAddress[]::new);
                });
            }
            lookup.orTimeout(timeout, TimeUnit.MILLISECONDS).whenComplete((addresses, error) -> {
                pending.remove(host, result);
                if (error == null) result.complete(addresses); else result.completeExceptionally(failure(error));
            });
        } catch (Exception ex) { pending.remove(host, result); result.completeExceptionally(failure(ex)); }
        return callerResult(result);
    }

    private static CompletableFuture<InetAddress[]> callerResult(CompletableFuture<InetAddress[]> lookup) {
        return lookup.thenApply(addresses -> addresses.clone());
    }

    private record Answer(List<InetAddress> addresses, Throwable failure) {}
    private CompletableFuture<Answer> query(Name name, int type) {
        return session.lookupAsync(name, type).handle((value,error) -> {
            var addresses = new ArrayList<InetAddress>();
            if (value != null) for (var record : value.getRecords()) {
                if (record instanceof ARecord a) addresses.add(a.getAddress());
                else if (record instanceof AAAARecord a) addresses.add(a.getAddress());
            }
            return new Answer(addresses, error);
        }).toCompletableFuture();
    }

    private static IOException failure(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause())
            if (cause instanceof TimeoutException || cause instanceof SocketTimeoutException) return new SocketTimeoutException("DNS timeout");
        return new UnknownHostException("DNS lookup failed");
    }
}
