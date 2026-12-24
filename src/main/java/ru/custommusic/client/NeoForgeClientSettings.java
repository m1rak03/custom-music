package ru.custommusic.client;

import ru.custommusic.ClientUiConfig;
import ru.custommusic.MediaLimitsConfig;

/** Exactly the two local CLIENT specs. Never touch MediaTransportConfig or server/world config. */
final class NeoForgeClientSettings implements SettingsBackupController.Port {
    private static void requireLoaded(){
        if(!ClientUiConfig.SPEC.isLoaded()||!MediaLimitsConfig.SPEC.isLoaded())throw new IllegalStateException("Local settings unavailable");
    }
    @Override public ClientSettingsSnapshot current(){
        requireLoaded();
        return new ClientSettingsSnapshot(ClientUiConfig.SCALE.get(),MediaLimitsConfig.VIDEO.get(),MediaLimitsConfig.AUDIO.get(),
            MediaLimitsConfig.OUTPUTS.get(),MediaLimitsConfig.BROWSERS.get(),MediaLimitsConfig.WIDTH.get(),MediaLimitsConfig.HEIGHT.get());
    }
    @Override public void stage(ClientSettingsSnapshot s){
        requireLoaded();
        ClientUiConfig.SCALE.set(s.menuScale());MediaLimitsConfig.VIDEO.set(s.videoDecoders());
        MediaLimitsConfig.AUDIO.set(s.audioDecoders());MediaLimitsConfig.OUTPUTS.set(s.outputs());
        MediaLimitsConfig.BROWSERS.set(s.browserSurfaces());MediaLimitsConfig.WIDTH.set(s.textureWidth());MediaLimitsConfig.HEIGHT.set(s.textureHeight());
    }
    @Override public void persistUi(){requireLoaded();ClientUiConfig.SPEC.save();}
    @Override public void persistLimits(){requireLoaded();MediaLimitsConfig.SPEC.save();}
}
