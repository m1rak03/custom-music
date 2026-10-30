package ru.custommusic.mixin;
import com.mojang.blaze3d.audio.Library;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

/** Reserve up to 64 streaming channels while keeping the vanilla total-device channel budget. */
@Mixin(Library.class)
public abstract class AudioChannelPoolMixin {
    @Redirect(method="init",at=@At(value="INVOKE",target="Lnet/minecraft/util/Mth;clamp(III)I",ordinal=0),require=1)
    private int custommusic$streamingBudget(int squareRootOfTotal,int minimum,int maximum){
        return Math.clamp(squareRootOfTotal*squareRootOfTotal/2,minimum,64);
    }
}
