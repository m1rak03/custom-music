package ru.custommusic.browser;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/**
 * Installs the browser files already embedded in this JAR. Called by MCEF's own
 * background bootstrap, before its checksum/download request. This class has no
 * Minecraft, native-library or networking dependency and is never called by a
 * dedicated server. Unsupported clients fail without a hidden network download.
 */
public final class OfflineBrowserNatives {
    private static final String BASE="/custommusic-offline/";
    private static final int MAX_FILES=200;
    private static final long MAX_FILE=256L*1024*1024,MAX_TOTAL=384L*1024*1024;
    private static final System.Logger LOG=System.getLogger("CustomMusic offline browser");
    private record Entry(String name,long bytes,String hash) {}
    @FunctionalInterface public interface Input { InputStream open() throws IOException; }
    private OfflineBrowserNatives() {}

    public static void prepareBundled(Path libraryRoot) throws IOException {
        String os=System.getProperty("os.name","").toLowerCase(Locale.ROOT);
        String arch=System.getProperty("os.arch","").toLowerCase(Locale.ROOT);
        if(!os.startsWith("windows")||!(arch.equals("amd64")||arch.equals("x86_64")))
            throw new IOException("This offline JAR includes Chromium for Windows x64 clients only. No external download was attempted. Dedicated servers do not need Chromium.");
        install(libraryRoot,()->resource("windows_amd64.manifest"),()->new org.tukaani.xz.XZInputStream(resource("windows_amd64.zip.xz"), 16384));
    }

    private static InputStream resource(String name) throws IOException {
        InputStream in=OfflineBrowserNatives.class.getResourceAsStream(BASE+name);
        if(in==null)throw new IOException("Missing bundled Chromium resource: "+name+". Use the full offline CustomMusic JAR.");
        return in;
    }

    /** Streaming entry point also used by the reproducible isolated installer test. */
    public static synchronized void install(Path libraryRoot,Input manifestInput,Input archiveInput) throws IOException {
        Map<String,Entry> manifest=readManifest(manifestInput);
        Files.createDirectories(libraryRoot);
        Path root=libraryRoot.toRealPath();
        Path destination=root.resolve("windows_amd64");
        Files.createDirectories(destination);
        Path realDestination=destination.toRealPath();
        if(!realDestination.startsWith(root))throw new IOException("Browser output leaves its library directory");
        boolean complete=true;
        for(Entry entry:manifest.values())if(!validExisting(realDestination,entry)){complete=false;break;}
        if(complete){LOG.log(System.Logger.Level.INFO,"Bundled Chromium files verified; no download needed");return;}
        LOG.log(System.Logger.Level.INFO,"Unpacking Chromium from the mod JAR (offline)");
        var seen=new HashSet<String>();long total=0;
        try(InputStream raw=archiveInput.open();ZipInputStream zip=new ZipInputStream(new BufferedInputStream(raw,131072))){
            ZipEntry part;
            while((part=zip.getNextEntry())!=null){
                String name=part.getName();
                if(part.isDirectory()||!safeName(name)||!seen.add(name))throw new IOException("Invalid/duplicate bundled browser archive entry");
                Entry expected=manifest.get(name);
                if(expected==null||seen.size()>MAX_FILES||part.getSize()>expected.bytes)throw new IOException("Unlisted or oversized browser entry");
                Path file=realDestination.resolve(name).normalize();
                if(!file.startsWith(realDestination))throw new IOException("Browser archive path traversal");
                Files.createDirectories(file.getParent());
                Path parent=file.getParent().toRealPath();
                if(!parent.startsWith(realDestination))throw new IOException("Browser archive directory redirects outside target");
                file=parent.resolve(file.getFileName());
                Path temporary=Files.createTempFile(parent,".custommusic-native-",".tmp");
                long written=0;var digest=sha256();
                try{
                    try(OutputStream out=new BufferedOutputStream(Files.newOutputStream(temporary),131072)){
                        byte[] buffer=new byte[131072];int n;
                        while((n=zip.read(buffer))!=-1){
                            written+=n;total+=n;
                            if(written>expected.bytes||written>MAX_FILE||total>MAX_TOTAL)throw new IOException("Bundled Chromium size limit exceeded");
                            digest.update(buffer,0,n);out.write(buffer,0,n);
                        }
                    }
                    if(written!=expected.bytes||!HexFormat.of().formatHex(digest.digest()).equals(expected.hash))
                        throw new IOException("Bundled Chromium integrity check failed: "+name);
                    try{Files.move(temporary,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
                    catch(AtomicMoveNotSupportedException e){Files.move(temporary,file,StandardCopyOption.REPLACE_EXISTING);}
                }finally{Files.deleteIfExists(temporary);}
                zip.closeEntry();
            }
        }
        if(seen.size()!=manifest.size())throw new IOException("Incomplete bundled Chromium archive");
        LOG.log(System.Logger.Level.INFO,"Bundled Chromium installed and verified: "+seen.size()+" files; no network download");
    }

    private static Map<String,Entry> readManifest(Input input) throws IOException {
        var result=new LinkedHashMap<String,Entry>();long total=0;
        try(var in=new BufferedReader(new InputStreamReader(input.open(),StandardCharsets.US_ASCII))){
            String line;int lines=0;
            while((line=in.readLine())!=null){
                if(++lines>MAX_FILES+10||line.length()>512)throw new IOException("Invalid browser manifest limits");
                if(line.isBlank()||line.startsWith("#"))continue;
                String[] fields=line.split("\t",-1);
                if(fields.length!=3||!fields[0].matches("[a-f0-9]{64}")||!safeName(fields[2]))throw new IOException("Invalid browser manifest entry");
                long bytes;try{bytes=Long.parseLong(fields[1]);}catch(NumberFormatException e){throw new IOException("Invalid browser file size",e);}
                total+=bytes;
                if(bytes<1||bytes>MAX_FILE||total>MAX_TOTAL||result.size()>=MAX_FILES||result.putIfAbsent(fields[2],new Entry(fields[2],bytes,fields[0]))!=null)
                    throw new IOException("Browser manifest size/duplicate limit");
            }
        }
        if(result.isEmpty()||!result.containsKey("libcef.dll")||!result.containsKey("jcef.dll")||!result.containsKey("jcef_helper.exe"))
            throw new IOException("Incomplete browser manifest");
        return result;
    }

    private static boolean safeName(String name){
        return name!=null&&name.length()<180&&name.matches("[A-Za-z0-9_./-]+")&&!name.startsWith("/")&&!name.contains("..")&&!name.contains("//")&&!name.endsWith("/");
    }
    private static boolean validExisting(Path root,Entry entry) throws IOException {
        Path file=root.resolve(entry.name).normalize();
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)!=entry.bytes||!file.toRealPath().startsWith(root))return false;
        var digest=sha256();
        try(var in=new BufferedInputStream(Files.newInputStream(file),131072)){byte[] bytes=new byte[131072];int n;while((n=in.read(bytes))!=-1)digest.update(bytes,0,n);}
        return HexFormat.of().formatHex(digest.digest()).equals(entry.hash);
    }
    private static MessageDigest sha256(){try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
}
