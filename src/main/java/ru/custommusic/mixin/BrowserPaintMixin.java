package ru.custommusic.mixin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=com.cinemamod.mcef.MCEFRenderer.class,remap=false)
public abstract class BrowserPaintMixin {
 @Inject(method={"onPaint(Ljava/nio/ByteBuffer;II)V","onPaint(Ljava/nio/ByteBuffer;IIII)V"},at=@At("TAIL"))
 private void custommusic$painted(CallbackInfo info){ru.custommusic.client.BrowserSurfaceCapture.dirty(this);}
}
