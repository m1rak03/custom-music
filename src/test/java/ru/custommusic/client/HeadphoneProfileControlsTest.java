package ru.custommusic.client;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HeadphoneProfileControlsTest {
    @Test void aSelectedPersistedProfileChangesOnlyLocalLevelAndBass(@TempDir Path dir) throws Exception {
        int oldVolume=HeadphonesClient.volume,oldBass=HeadphonesClient.bass;
        String title=HeadphonesClient.title();
        boolean loading=HeadphonesClient.loading,playing=HeadphonesClient.playing();
        try {
            var file=dir.resolve("settings.json");var b=new HeadphoneProfiles(file);
            b.save("Ночь",17,-6,false);
            assertEquals(oldVolume,HeadphonesClient.volume);
            b.select("Ночь");
            HeadphonesClient.applyProfile(new HeadphoneProfiles(file).active());
            assertEquals(17,HeadphonesClient.volume);assertEquals(-6,HeadphonesClient.bass);
            assertEquals(title,HeadphonesClient.title());assertEquals(loading,HeadphonesClient.loading);
            assertEquals(playing,HeadphonesClient.playing());
        } finally {HeadphonesClient.volume=oldVolume;HeadphonesClient.bass=oldBass;}
    }
}
