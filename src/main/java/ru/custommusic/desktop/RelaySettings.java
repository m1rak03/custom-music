package ru.custommusic.desktop;
import java.nio.file.*;import java.util.*;import java.io.*;
/** Administrator-owned endpoint config, independent of the browser proxy and game transport. */
public record RelaySettings(boolean enabled,String bind,int port,String publicHost,int publicPort){
 public static RelaySettings load(Path file,int defaultPort)throws IOException{var p=new Properties();if(Files.exists(file)){try(var in=Files.newInputStream(file)){p.load(in);}}else{Files.createDirectories(file.getParent());p.setProperty("enabled","true");p.setProperty("bind","0.0.0.0");p.setProperty("port",Integer.toString(defaultPort));p.setProperty("publicHost","");p.setProperty("publicPort","0");try(var out=Files.newOutputStream(file,StandardOpenOption.CREATE_NEW)){p.store(out,"CustomMusic TLS video relay. Restart server after changes. Forward this TCP port. publicHost empty = same host as Minecraft. publicPort 0 = listener port.");}}
  int port=Integer.parseInt(System.getProperty("custommusic.desktop.port",p.getProperty("port",Integer.toString(defaultPort))));int external=Integer.parseInt(p.getProperty("publicPort","0"));String host=p.getProperty("publicHost","").strip();if(port<0||port>65535||external<0||external>65535||host.length()>255||!host.matches("[a-zA-Z0-9.:%_\\-]*"))throw new IOException("Invalid relay endpoint settings");return new RelaySettings(Boolean.parseBoolean(p.getProperty("enabled","true")),System.getProperty("custommusic.desktop.bind",p.getProperty("bind","0.0.0.0")),port,host,external);
 }
}
