package ru.custommusic.browser;

import com.google.gson.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.security.SecureRandom;

/** Bounded asynchronous control plane. No Minecraft/client types, pages, cookies or frame data. */
public final class RemoteBrowserHub implements AutoCloseable {
 public record Worker(UUID computer,URI api,URI publicBase,String secret) {
  public String toString(){return "Worker[computer="+computer+", api="+api+", secret=<redacted>]";}
  public Worker {validate(api);validate(publicBase);if(secret==null||!secret.matches("[a-zA-Z0-9_-]{32,256}"))throw new IllegalArgumentException("Invalid worker API credential");}
 }
 public record Lease(String url,boolean control,String error){}
 private record Grant(String token,boolean control){}
 private static final SecureRandom RANDOM=new SecureRandom();
 private final ExecutorService executor;
 private final HttpClient http;
 private final Map<UUID,Cell> cells=new HashMap<>();private final int maxViewers;private volatile boolean closed;
 private static final class Cell {final Worker worker;Map<UUID,Grant> grants=new HashMap<>();long version,lastPulse;volatile long installed=-1,lastOk;volatile boolean busy;Cell(Worker w){worker=w;}}
 public RemoteBrowserHub(List<Worker> workers,int maxViewers){if(workers.size()>8||maxViewers<1||maxViewers>32)throw new IllegalArgumentException("Browser resource limit");this.maxViewers=maxViewers;var endpoints=new HashSet<URI>();var publicEndpoints=new HashSet<URI>();for(var w:workers)if(cells.putIfAbsent(w.computer,new Cell(w))!=null||!endpoints.add(w.api)||!publicEndpoints.add(w.publicBase))throw new IllegalArgumentException("Workers must have unique computer identities and endpoints");executor=Executors.newFixedThreadPool(2,r->{var t=new Thread(r,"CustomMusic-browser-control");t.setDaemon(true);return t;});http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).followRedirects(HttpClient.Redirect.NEVER).proxy(new ProxySelector(){public List<Proxy> select(URI uri){return List.of(Proxy.NO_PROXY);}public void connectFailed(URI uri,SocketAddress address,java.io.IOException ex){}}).build();}
 public static void validate(URI u){if(u==null||u.getHost()==null||u.getUserInfo()!=null||u.getQuery()!=null||u.getFragment()!=null||!u.getPath().endsWith("/")||!("https".equals(u.getScheme())||"http".equals(u.getScheme())&&Set.of("127.0.0.1","[::1]","::1").contains(u.getHost())))throw new IllegalArgumentException("Worker needs HTTPS (literal loopback HTTP only), no URL credentials/query, trailing slash");}
 public static RemoteBrowserHub load(Path file)throws Exception {if(!Files.exists(file)){Files.writeString(file,"{\"enabled\":false,\"maxViewersPerComputer\":16,\"workers\":[]}\n");return null;}if(Files.size(file)>65536)throw new IllegalArgumentException("Oversized browser config");var j=JsonParser.parseString(Files.readString(file)).getAsJsonObject();if(!j.get("enabled").getAsBoolean())return null;var workers=new ArrayList<Worker>();for(var row:j.getAsJsonArray("workers")){var w=row.getAsJsonObject();String env=w.get("apiSecretEnv").getAsString();if(!env.matches("CUSTOMMUSIC_BROWSER_[A-Z0-9_]{1,64}"))throw new IllegalArgumentException("Invalid secret environment variable");workers.add(new Worker(UUID.fromString(w.get("computer").getAsString()),URI.create(w.get("api").getAsString()),URI.create(w.get("publicBase").getAsString()),System.getenv(env)));}return new RemoteBrowserHub(workers,j.get("maxViewersPerComputer").getAsInt());}
 public boolean configured(UUID computer){return cells.containsKey(computer);}
 /** Called with an ACL snapshot from the server thread. Each entry has VIEW already checked. */
 public synchronized void sync(Map<UUID,Map<UUID,Boolean>> desired,long now){if(closed)return;for(var c:cells.values()){var next=new HashMap<UUID,Grant>();var wanted=desired.getOrDefault(c.worker.computer,Map.of());for(var e:wanted.entrySet().stream().sorted(Map.Entry.comparingByKey()).limit(maxViewers).toList()){var old=c.grants.get(e.getKey());next.put(e.getKey(),new Grant(old==null?token():old.token,e.getValue()));}if(!next.equals(c.grants)){c.grants=next;c.version++;c.installed=-1;}if(c.busy||now-c.lastPulse<1000)continue;c.lastPulse=now;c.busy=true;long version=c.version;var table=new JsonObject();for(var g:next.values()){var role=new JsonObject();role.addProperty("role",g.control?"controller":"viewer");role.add("slot",JsonNull.INSTANCE);role.addProperty("mk_control",false);table.add(g.token,role);}var payload=new JsonObject();payload.addProperty("computer",c.worker.computer.toString());payload.add("tokens",table);executor.execute(()->{try{var request=HttpRequest.newBuilder(c.worker.api.resolve("tokens")).timeout(Duration.ofSeconds(2)).header("Authorization","Bearer "+c.worker.secret).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(payload.toString())).build();var response=http.send(request,info->new LimitedBody());String body=new String(response.body(),java.nio.charset.StandardCharsets.UTF_8);if(response.statusCode()!=200)throw new IllegalStateException("Supervisor unavailable");var ack=JsonParser.parseString(body).getAsJsonObject();if(!ack.get("computer").getAsString().equals(c.worker.computer.toString())||!ack.get("isolationReady").getAsBoolean())throw new IllegalStateException("Unisolated or mismatched browser cell");c.installed=version;c.lastOk=System.nanoTime()/1_000_000;}catch(Exception ex){c.installed=-1;if(ex instanceof InterruptedException)Thread.currentThread().interrupt();}finally{c.busy=false;}});}}
 public synchronized Lease lease(UUID computer,UUID viewer,long now){var c=cells.get(computer);if(c==null)return new Lease("",false,"unconfigured");var g=c.grants.get(viewer);if(g==null)return new Lease("",false,"limit");if(c.installed!=c.version||now-c.lastOk>6000)return new Lease("",false,"connecting");return new Lease(c.worker.publicBase+"#token="+g.token,g.control,"");}
 private static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
  private final CompletableFuture<byte[]> result=new CompletableFuture<>();private final java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();private java.util.concurrent.Flow.Subscription subscription;
  public CompletionStage<byte[]> getBody(){return result;}public void onSubscribe(java.util.concurrent.Flow.Subscription s){subscription=s;s.request(1);}public void onNext(List<java.nio.ByteBuffer> buffers){for(var b:buffers){if(bytes.size()+b.remaining()>4096){subscription.cancel();result.completeExceptionally(new IllegalStateException("Response limit"));return;}byte[] part=new byte[b.remaining()];b.get(part);bytes.writeBytes(part);}subscription.request(1);}public void onError(Throwable error){result.completeExceptionally(error);}public void onComplete(){result.complete(bytes.toByteArray());}
 }
 private static String token(){byte[] b=new byte[32];RANDOM.nextBytes(b);return HexFormat.of().formatHex(b);}
 public synchronized void close(){closed=true;cells.values().forEach(c->{c.grants.clear();c.installed=-1;});executor.shutdownNow();http.shutdownNow();/* The independent supervisor expires all tokens even after a JVM crash. */}
}
