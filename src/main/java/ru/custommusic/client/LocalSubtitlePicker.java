package ru.custommusic.client;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
/** Native picker, called only by the player's Load button. */
final class LocalSubtitlePicker {
 private LocalSubtitlePicker(){}
 static void choose(String title,String description,Consumer<Path> callback){
  CompletableFuture.supplyAsync(()->{
   try(var stack=org.lwjgl.system.MemoryStack.stackPush()){
    var patterns=stack.mallocPointer(2);patterns.put(stack.UTF8("*.srt"));patterns.put(stack.UTF8("*.vtt"));patterns.flip();
    String path=org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog(title,"",patterns,description,false);
    return path==null?null:Path.of(path);
   }catch(RuntimeException ex){return null;}
  },net.minecraft.Util.nonCriticalIoPool()).thenAccept(path->Minecraft.getInstance().execute(()->{MouseCaptureGuard.arm();callback.accept(path);}));
 }
}
