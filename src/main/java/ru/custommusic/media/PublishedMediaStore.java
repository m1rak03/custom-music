package ru.custommusic.media;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Bounded, persistent, explicitly published video files. No Minecraft access on HTTP threads. */
public final class PublishedMediaStore {
    public static final long MAX_FILE = 512L * 1024 * 1024;
    public static final long MAX_OWNER_BYTES = 2L * 1024 * 1024 * 1024;
    public static final long MAX_MP3_FILE = 64L * 1024 * 1024;
    public static final int MAX_OWNER_FILES = 64, MAX_FILES = 1024;
    // 80 UTF-16 units can require 240 UTF-8 bytes / 320 base64 bytes. With
    // UUIDs, lengths and duration, each of MAX_FILES entries fits in 512 bytes.
    private static final long MAX_INDEX_BYTES = 512L * MAX_FILES;
    public record Item(UUID id, UUID owner, String title, String extension, long bytes, long durationMs) {
        public Item(UUID id,UUID owner,String title,String extension,long bytes){this(id,owner,title,extension,bytes,0);}

        public Path path(Path root) { return root.resolve(id + extension); }
    }
    private final Path root, manifest;
    private final Map<UUID, Item> items = new LinkedHashMap<>();
    // In-flight copies reserve quota but are invisible to readers and listings.
    private final Map<UUID, Item> pending = new HashMap<>();
    public PublishedMediaStore(Path folder) throws IOException {
        if (Files.isSymbolicLink(folder)) throw new IOException("Symbolic media directory");
        Files.createDirectories(folder);
        root = folder.toRealPath();
        manifest = root.resolve("index.tsv");
        if (Files.isSymbolicLink(manifest)) throw new IOException("Symbolic index");
        if (Files.exists(manifest)) {
            if (Files.size(manifest) > MAX_INDEX_BYTES) throw new IOException("Oversized media index");
            for (String line : Files.readAllLines(manifest, StandardCharsets.UTF_8)) {
                String[] cells = line.split("\t", -1);
                if ((cells.length != 5 && cells.length != 6) || items.size() >= MAX_FILES) throw new IOException("Invalid media index");
                try {
                    UUID id = UUID.fromString(cells[0]), owner = UUID.fromString(cells[1]);
                    long bytes = Long.parseLong(cells[2]);
                    String extension = cells[3];
                    String title = new String(Base64.getUrlDecoder().decode(cells[4]), StandardCharsets.UTF_8);
                    if (!validTitle(title) || !allowedExtension(extension) || bytes <= 0 || bytes > (extension.equals(".mp3") ? MAX_MP3_FILE : MAX_FILE))
                        throw new IOException("Invalid entry");
                    long duration = cells.length == 6 ? Long.parseLong(cells[5]) : 0;
                    if (duration < 0 || duration > 24L*60*60*1000) throw new IOException("Invalid duration");
                    Item item = new Item(id, owner, title, extension, bytes, duration);
                    Path file = item.path(root);
                    if (Files.isSymbolicLink(file) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) != bytes || items.putIfAbsent(id, item) != null)
                        throw new IOException("Invalid media file/index");
                } catch (RuntimeException ex) { throw new IOException("Invalid media index", ex); }
            }
        }
        checkQuotas();
    }
    public static boolean validTitle(String name) {
        if (name == null || name.isBlank() || name.length() > 80 || name.startsWith(".") || name.endsWith(".") || name.endsWith(" ") || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0)
            return false;
        return name.chars().noneMatch(c -> c < 32 || c == 127 || c == ':' || c == '\t');
    }
    public static String extension(String name) {
        if (!validTitle(name)) return "";
        int at = name.lastIndexOf('.');
        if (at < 0) return "";
        String ext = name.substring(at).toLowerCase(Locale.ROOT);
        return allowedExtension(ext) ? ext : "";
    }
    private static boolean allowedExtension(String ext) {
        return ext.equals(".mp4") || ext.equals(".m4v") || ext.equals(".webm") || ext.equals(".mp3");
    }
    private void checkQuotas() throws IOException {
        Map<UUID, long[]> totals = new HashMap<>();
        for (Item item : items.values()) {
            long[] count = totals.computeIfAbsent(item.owner(), ignored -> new long[2]);
            count[0] += item.bytes(); count[1]++;
            if (count[0] > MAX_OWNER_BYTES || count[1] > MAX_OWNER_FILES) throw new IOException("Media owner quota exceeded");
        }
    }
    public synchronized Map<UUID, MediaCatalog.Entry> entries() {
        Map<UUID, MediaCatalog.Entry> result = new LinkedHashMap<>();
        for (Item item : items.values()) if (!item.extension().equals(".mp3")) result.put(item.id(), new MediaCatalog.Entry(item.id(), item.title(), item.path(root), true, Set.of(), 0));
        return Map.copyOf(result);
    }
    /** An audio publication is never admitted to the video catalog. Only trusted
     * server-side audio routing may resolve its path. */
    public synchronized Item audio(UUID id) {
        Item item = items.get(id);
        return item != null && item.extension().equals(".mp3") && item.durationMs()>0 ? item : null;
    }
    /** Persist verified MP3 duration once, on the HTTP worker, never scan on the game thread. */
    public synchronized void verifiedAudio(UUID id,long duration) throws IOException {
        Item item=items.get(id);
        if(item==null||!item.extension().equals(".mp3")||duration<1||duration>24L*60*60*1000)throw new IOException("Invalid audio duration");
        Item updated=new Item(item.id(),item.owner(),item.title(),item.extension(),item.bytes(),duration);
        items.put(id,updated);
        try{persist();}catch(IOException|RuntimeException ex){items.put(id,item);throw ex;}
    }
    public Path directory(){return root;}
    public synchronized int count() { return items.size(); }
    /** Only the publisher may list/unpublish these entries. The caller is not trusted with paths. */
    public synchronized List<Item> owned(UUID owner) {
        if (owner == null) return List.of();
        return items.values().stream().filter(i -> owner.equals(i.owner()))
            .sorted(Comparator.comparing(Item::title).thenComparing(Item::id)).toList();
    }
    /** Counts exactly the same committed and reserved entries used by upload admission. */
    public synchronized PublicationInspection.Usage usage(UUID owner) {
        Objects.requireNonNull(owner);
        long used=0,reserved=0;int files=0,queued=0;
        for(var item:items.values())if(owner.equals(item.owner())){used+=item.bytes();files++;}
        for(var item:pending.values())if(owner.equals(item.owner())){reserved+=item.bytes();queued++;}
        return new PublicationInspection.Usage(used,reserved,files,queued);
    }
    /** Disk IO is off the server thread and outside the catalog monitor. */
    public PublicationInspection.Report inspect(UUID owner) throws InterruptedIOException {
        Objects.requireNonNull(owner);
        return PublicationInspection.scan(root,owned(owner),i->owns(owner,i.id()));
    }
    public synchronized boolean owns(UUID owner, UUID asset) {
        Item item = asset == null ? null : items.get(asset);
        return item != null && item.owner().equals(owner);
    }
    /** Commit the index before unlinking: a crash can leave an orphan, never a broken index. */
    public synchronized boolean unpublish(UUID owner, UUID asset) throws IOException {
        if (!owns(owner, asset)) return false;
        Item item = items.get(asset);
        Path original = item.path(root);
        if (Files.isSymbolicLink(original) || !Files.isRegularFile(original, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Published file missing or unsafe");
        items.remove(asset);
        try { persist(); }
        catch (IOException | RuntimeException ex) { items.put(asset, item); throw ex; }
        // Existing readers lose their grant in MediaStreamServer. An unlink failure leaves
        // an unindexed orphan (not a readable/published entry) for administrator cleanup.
        try { Files.deleteIfExists(original); } catch (IOException ignored) { }
        return true;
    }
    private synchronized Item reserve(UUID owner, String title, long length) throws IOException {
        String ext=extension(title);
        if (owner == null || ext.isEmpty() || length < 1 || length > (ext.equals(".mp3") ? MAX_MP3_FILE : MAX_FILE))
            throw new IOException("Unsupported media or size");
        var own=usage(owner);
        if (items.size()+pending.size() >= MAX_FILES || own.freeFiles() == 0 || length > own.freeBytes())
            throw new IOException("Publication quota exceeded");
        UUID id;
        do { id=UUID.randomUUID(); } while (items.containsKey(id) || pending.containsKey(id));
        Item item = new Item(id, owner, title, ext, length);
        pending.put(id,item);
        return item;
    }

    public Item publish(UUID owner, String title, long length, InputStream input) throws IOException {
        return publish(owner,title,length,input,()->true);
    }

    /**
     * The caller linearizes cancellation against the final commit using
     * beginCommit. Never hold the game-facing monitor while reading a socket.
     */
    Item publish(UUID owner, String title, long length, InputStream input, BooleanSupplier beginCommit) throws IOException {
        Item item = reserve(owner,title,length);
        Path temporary = null, destination = item.path(root);
        boolean fileCommitted = false;
        try {
            temporary = Files.createTempFile(root, ".pending-", ".part");
            try (OutputStream output = Files.newOutputStream(temporary, StandardOpenOption.WRITE)) {
                byte[] buffer = new byte[65536]; long written = 0;
                while (true) {
                    int read = input.read(buffer);
                    if (read == -1) break;
                    if (read == 0) throw new IOException("No upload progress");
                    if (read > length - written) throw new IOException("Upload exceeds advertised length");
                    output.write(buffer, 0, read); written += read;
                }
                if (written != length) throw new IOException("Truncated upload");
            }
            synchronized (this) {
                if (!beginCommit.getAsBoolean()) throw new IOException("Upload revoked");
                try { Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE); }
                catch (AtomicMoveNotSupportedException ex) { Files.move(temporary, destination); }
                fileCommitted = true;
                pending.remove(item.id());
                items.put(item.id(), item);
                try { persist(); }
                catch (IOException | RuntimeException ex) { items.remove(item.id()); throw ex; }
            }
            return item;
        } catch (IOException | RuntimeException ex) {
            if (fileCommitted) try { Files.deleteIfExists(destination); }
            catch (IOException cleanup) { ex.addSuppressed(cleanup); }
            throw ex;
        } finally {
            synchronized (this) { pending.remove(item.id()); }
            if (temporary != null) Files.deleteIfExists(temporary);
        }
    }
    private void persist() throws IOException {
        Path temp = Files.createTempFile(root, ".index-", ".tmp");
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                for (Item i : items.values()) {
                    writer.write(i.id() + "\t" + i.owner() + "\t" + i.bytes() + "\t" + i.extension() + "\t" + Base64.getUrlEncoder().withoutPadding().encodeToString(i.title().getBytes(StandardCharsets.UTF_8)) + "\t" + i.durationMs());
                    writer.newLine();
                }
            }
            try { Files.move(temp, manifest, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ex) { Files.move(temp, manifest, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temp); }
    }
}
