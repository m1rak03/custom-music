package ru.custommusic.mixin;

import java.io.IOException;
import java.nio.file.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.custommusic.browser.OfflineBrowserNatives;

/** MCEF calls this on its startup worker before any HTTP request. Client config only. */
@Mixin(targets="com.cinemamod.mcef.MCEFDownloader",remap=false)
public abstract class OfflineBrowserMixin {
    @Inject(method="downloadJavaCefChecksum",at=@At("HEAD"),cancellable=true)
    private void custommusic$unpackBundledBrowser(CallbackInfoReturnable<Boolean> callback) throws IOException {
        String libraries=System.getProperty("mcef.libraries.path");
        if(libraries==null||libraries.isBlank())throw new IOException("MCEF library directory is not initialized");
        try {
            Class<?> type=Class.forName("com.cinemamod.mcef.internal.MCEFDownloadListener");
            type.getMethod("setTask",String.class).invoke(type.getField("INSTANCE").get(null),"Unpacking bundled Chromium (offline)");
        } catch(ReflectiveOperationException ignored) { /* Cosmetic only; integrity checks remain mandatory. */ }
        OfflineBrowserNatives.prepareBundled(Path.of(libraries));
        // True means that an already-matching runtime exists. MCEF then marks
        // bootstrap complete and skips both checksum and archive downloads.
        callback.setReturnValue(true);
    }
}
