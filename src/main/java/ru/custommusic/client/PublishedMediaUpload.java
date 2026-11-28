package ru.custommusic.client;

import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import ru.custommusic.media.MediaCatalog;

/** Stream video from an explicitly selected local file; never load it into the heap. */
public final class PublishedMediaUpload {
 private PublishedMediaUpload(){}
 public static String send(Path path,String url)throws Exception{
  URI target=URI.create(url);
  String scheme=target.getScheme();
  if(target.getHost()==null||target.getUserInfo()!=null||target.getFragment()!=null||target.getRawQuery()!=null||!target.getPath().matches("/upload/[0-9a-f]{64}"))
   throw new IllegalArgumentException("Invalid upload endpoint");
  if(!"https".equalsIgnoreCase(scheme)&&!("http".equalsIgnoreCase(scheme)&&InetAddress.getByName(target.getHost()).isLoopbackAddress()))
   throw new IllegalArgumentException("HTTPS is required for remote publication");
  if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.isSymbolicLink(path))throw new IllegalArgumentException("File missing");
  HttpClient client=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(10)).build();
  HttpRequest req=HttpRequest.newBuilder(target).timeout(Duration.ofMinutes(15)).header("Content-Type","application/octet-stream")
   .PUT(HttpRequest.BodyPublishers.ofFile(path)).build();
  var response=client.send(req,HttpResponse.BodyHandlers.ofString());
  if(response.statusCode()!=201||response.body().length()>64||MediaCatalog.asset(response.body())==null)throw new java.io.IOException("Upload HTTP "+response.statusCode());
  return response.body();
 }
}
