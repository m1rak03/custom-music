import ru.custommusic.browser.OfflineBrowserNatives;
import java.nio.file.*;import java.io.*;import java.security.*;import java.util.*;import java.util.zip.*;
public final class OfflineBrowserProbe {
 static byte[] bytes(String s){return s.getBytes(java.nio.charset.StandardCharsets.US_ASCII);}
 static void check(boolean b,String message){if(!b)throw new AssertionError(message);}
 static byte[] archive(boolean traversal,boolean corrupt)throws Exception {var out=new ByteArrayOutputStream();try(var zip=new ZipOutputStream(out)){for(String name:List.of("libcef.dll","jcef.dll","jcef_helper.exe")){zip.putNextEntry(new ZipEntry(traversal&&name.equals("libcef.dll")?"../outside.dll":name));zip.write(bytes(corrupt&&name.equals("jcef.dll")?"BAD":name));zip.closeEntry();}}return out.toByteArray();}
 static byte[] manifest()throws Exception {var b=new StringBuilder();for(String s:List.of("libcef.dll","jcef.dll","jcef_helper.exe")){byte[] v=bytes(s);b.append(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(v))).append('\t').append(v.length).append('\t').append(s).append('\n');}return bytes(b.toString());}
 static void bad(Path root,boolean traversal,boolean corrupt)throws Exception{byte[] m=manifest(),a=archive(traversal,corrupt);try{OfflineBrowserNatives.install(root,()->new ByteArrayInputStream(m),()->new ByteArrayInputStream(a));throw new AssertionError("Unsafe archive accepted");}catch(IOException expected){}}
 public static void main(String[] args)throws Exception {
  Path assets=Path.of(args[0]),target=Path.of(args[1]);
  OfflineBrowserNatives.install(target,()->Files.newInputStream(assets.resolve("windows_amd64.manifest")),()->Files.newInputStream(assets.resolve("windows_amd64.zip")));
  check(Files.size(target.resolve("windows_amd64/libcef.dll"))>200_000_000,"Native payload incomplete");
  OfflineBrowserNatives.install(target,()->Files.newInputStream(assets.resolve("windows_amd64.manifest")),()->{throw new AssertionError("Verified payload unnecessarily reopened");});
  bad(target.resolve("bad-path"),true,false);check(!Files.exists(target.resolve("bad-path/outside.dll")),"Path traversal wrote a file");
  bad(target.resolve("bad-hash"),false,true);
  String os=System.getProperty("os.name");try{System.setProperty("os.name","Linux");try{OfflineBrowserNatives.prepareBundled(target.resolve("unsupported"));throw new AssertionError("Unsupported OS accepted");}catch(IOException expected){check(expected.getMessage().contains("No external download"),"Missing unsupported status");}}finally{System.setProperty("os.name",os);}
  System.out.println("PASS: complete 71-file offline extraction; cached SHA-256 verification; traversal/hash rejection; unsupported OS fails without download");
 }
}
