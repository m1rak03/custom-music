package ru.custommusic.mixin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import ru.custommusic.client.BrowserNetwork;

@Mixin(targets="com.cinemamod.mcef.CefUtil",remap=false)
public abstract class BrowserNetworkMixin {
 @ModifyArg(method="init",at=@At(value="INVOKE",target="Lorg/cef/CefApp;startup([Ljava/lang/String;)Z"),index=0)
 private static String[] custommusic$startup(String[] args){return BrowserNetwork.chromiumArguments(args);}
 @ModifyArg(method="init",at=@At(value="INVOKE",target="Lorg/cef/CefApp;getInstance([Ljava/lang/String;Lorg/cef/CefSettings;)Lorg/cef/CefApp;"),index=0)
 private static String[] custommusic$instance(String[] args){return BrowserNetwork.chromiumArguments(args);}
}
