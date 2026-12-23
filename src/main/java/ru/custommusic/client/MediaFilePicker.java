package ru.custommusic.client;
import java.nio.file.Path;import java.util.function.Consumer;
/** LWJGL native dialog works even when the launcher sets java.awt.headless=true. */
public final class MediaFilePicker {
 private MediaFilePicker(){}
 public static void choose(Consumer<Path> selected){choose(false,selected);}
 public static void choose(boolean mp3Only,Consumer<Path> selected){java.util.concurrent.CompletableFuture.supplyAsync(()->{try(var stack=org.lwjgl.system.MemoryStack.stackPush()){var patterns=stack.mallocPointer(6);for(String ext:mp3Only?new String[]{"*.mp3"}:new String[]{"*.mp4","*.webm","*.mkv","*.avi","*.mov","*.mp3"})patterns.put(stack.UTF8(ext));patterns.flip();String file=org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog("CustomMusic", "",patterns,"Media files",false);return file==null?null:Path.of(file);}catch(RuntimeException ex){return null;}},net.minecraft.Util.nonCriticalIoPool()).thenAccept(file->net.minecraft.client.Minecraft.getInstance().execute(()->{MouseCaptureGuard.arm();selected.accept(file);}));}
}