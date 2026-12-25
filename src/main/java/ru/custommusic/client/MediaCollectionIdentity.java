package ru.custommusic.client;

import java.net.IDN;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

/** Local identity only: no raw endpoint or world path is used as a persisted filename. */
final class MediaCollectionIdentity {
 private MediaCollectionIdentity(){}
 private static boolean validPlayer(UUID player){return player!=null&&!player.equals(new UUID(0,0));}

 static String local(Path canonicalRoot,UUID player){
  if(canonicalRoot==null||!canonicalRoot.isAbsolute()||!validPlayer(player))return null;
  return hash("local\0"+canonicalRoot.normalize()+"\0"+player);
 }

 /** Resolve syntax, not DNS: default port, DNS case/IDN and IPv6 literal spelling are normalized. */
 static String remote(String address,UUID player){
  if(address==null||!validPlayer(player))return null;
  String input=address.strip();
  if(input.isEmpty()||input.length()>512||input.codePoints().anyMatch(c->Character.isWhitespace(c)||Character.isISOControl(c))
      ||input.chars().anyMatch(c->"/\\?#@".indexOf(c)>=0))return null;
  String host=input;int port=25565;boolean bracketed=false;
  try{
   if(input.startsWith("[")){
    int end=input.indexOf(']');
    if(end<0)return null;
    host=input.substring(1,end);bracketed=true;
    if(end+1<input.length()){
     if(input.charAt(end+1)!=':')return null;
     port=port(input.substring(end+2));
    }
   }else{
    int colon=input.indexOf(':');
    if(colon>=0&&colon==input.lastIndexOf(':')){host=input.substring(0,colon);port=port(input.substring(colon+1));}
   }
   if(host.isEmpty()||port<1||port>65535)return null;
   String normalized;
   if(host.contains(":")){
    // A colon and ASCII-only IPv6 characters guarantee this is literal parsing, never DNS.
    if(!host.matches("[0-9A-Fa-f:.]+"))return null;
    byte[] literal=InetAddress.getByName(host).getAddress();
    normalized="ipv6:"+HexFormat.of().formatHex(literal);
   }else{
    if(bracketed)return null;
    if(host.endsWith("."))host=host.substring(0,host.length()-1);
    if(host.isEmpty())return null;
    normalized="host:"+IDN.toASCII(host,IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
   }
   return hash("remote\0"+normalized+"\0"+port+"\0"+player);
  }catch(IllegalArgumentException|java.net.UnknownHostException invalid){return null;}
 }

 private static int port(String value){
  if(!value.matches("[0-9]{1,5}"))throw new IllegalArgumentException("Invalid port");
  return Integer.parseInt(value);
 }
 private static String hash(String value){
  try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}
  catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
 }
}
