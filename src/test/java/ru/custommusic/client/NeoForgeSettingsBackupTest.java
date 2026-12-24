package ru.custommusic.client;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.language.IModInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.custommusic.ClientUiConfig;
import ru.custommusic.MediaLimitsConfig;
import static org.junit.jupiter.api.Assertions.*;

final class NeoForgeSettingsBackupTest {
    @Test void actualClientSpecsAndDurableUndoAfterSecondFileFailure(@TempDir Path directory)throws Exception{
        assertFalse(ClientUiConfig.SPEC.isLoaded());assertFalse(MediaLimitsConfig.SPEC.isLoaded());
        FMLPaths.loadAbsolutePaths(directory);
        FMLConfig.load();
        FMLConfig.updateConfig(FMLConfig.ConfigValue.DISABLE_CONFIG_WATCHER,true);
        var info=(IModInfo)Proxy.newProxyInstance(IModInfo.class.getClassLoader(),new Class<?>[]{IModInfo.class},(object,method,args)->{
            if(method.getName().equals("getModId")||method.getName().equals("toString"))return "custommusic_backup_test";
            throw new UnsupportedOperationException(method.getName());
        });
        var container=new ModContainer(info){public IEventBus getEventBus(){return null;}};
        var tracker=new ConfigTracker();
        tracker.registerConfig(ModConfig.Type.CLIENT,ClientUiConfig.SPEC,container,"custommusic-ui-client.toml");
        tracker.registerConfig(ModConfig.Type.CLIENT,MediaLimitsConfig.SPEC,container,"custommusic-media-client.toml");
        var store=new SettingsBackupStore(directory.resolve("settings-backup"));
        var port=new NeoForgeClientSettings();
        var c=new SettingsBackupController(store,port);
        assertEquals(SettingsBackupController.Result.UNAVAILABLE,c.prepare(SettingsBackupController.Action.BACKUP));
        tracker.loadConfigs(ModConfig.Type.CLIENT,directory);
        try{
            var original=port.current();
            var changed=new ClientSettingsSnapshot(175,7,14,48,12,1920,1080);
            var ui=directory.resolve("custommusic-ui-client.toml");
            var limits=directory.resolve("custommusic-media-client.toml");
            assertEquals(100,original.menuScale());
            assertEquals(SettingsBackupController.Result.PREVIEW,c.prepare(SettingsBackupController.Action.BACKUP));
            assertEquals(SettingsBackupController.Result.BACKED_UP,c.confirm(c.preview()));
            port.stage(changed);port.persistUi();port.persistLimits();
            c.prepare(SettingsBackupController.Action.RESTORE);
            assertEquals(SettingsBackupController.Result.RESTORED,c.confirm(c.preview()));
            assertEquals(original,port.current());
            tracker.unloadConfigs(ModConfig.Type.CLIENT);tracker.loadConfigs(ModConfig.Type.CLIENT,directory);
            assertEquals(original,port.current());
            assertEquals(changed,store.read(SettingsBackupStore.Slot.PREVIOUS).settings());
            c.prepare(SettingsBackupController.Action.UNDO);
            assertEquals(SettingsBackupController.Result.RESTORED,c.confirm(c.preview()));
            assertEquals(changed,port.current());
            assertTrue(Files.readString(ui).contains("menuScale = 175"));
            // A blocking directory at the second config file forces a real write failure.
            // First applied file must be restored; previous snapshot must be durable.
            Path originalLimits=directory.resolve("limits-preserved.toml");
            Files.move(limits,originalLimits);Files.createDirectory(limits);
            try{
                c.prepare(SettingsBackupController.Action.RESTORE);
                assertEquals(SettingsBackupController.Result.RECOVERY_REQUIRED,c.confirm(c.preview()));
                assertEquals(changed,port.current());
                assertTrue(Files.readString(ui).contains("menuScale = 175"));
                assertTrue(Files.readString(originalLimits).contains("maxVideoDecoders = 7"));
                assertEquals(changed,store.read(SettingsBackupStore.Slot.PREVIOUS).settings());
            }finally{Files.delete(limits);Files.move(originalLimits,limits);}
            tracker.unloadConfigs(ModConfig.Type.CLIENT);tracker.loadConfigs(ModConfig.Type.CLIENT,directory);
            assertEquals(changed,port.current()); // reload after recovering writable path
        }finally{tracker.unloadConfigs(ModConfig.Type.CLIENT);}
    }
    @Test void previewGeometryWithAllSevenRowsAndConfirmation(){
        for(int percent=100;percent<=200;percent+=25)
            for(int[] wh:new int[][]{{1920,1080},{854,480},{640,360},{320,180},{176,112},{1,1}}){
                var viewport=UiViewport.fit(wh[0],wh[1],SettingsBackupLayout.MIN_WIDTH,SettingsBackupLayout.MIN_HEIGHT,percent);
                var geometry=SettingsBackupLayout.of(viewport);
                assertTrue(geometry.x()>=0&&geometry.x()+geometry.width()<=viewport.width());
                assertTrue(geometry.labelWidth()>0&&geometry.currentX()<geometry.targetX());
                assertTrue(geometry.row(SettingsBackupLayout.ROWS-1)+12<259+4);
                assertTrue(259+4*9<geometry.confirmY());
                assertTrue((geometry.confirmY()+22)*viewport.scale()<=wh[1]+.01);
            }
    }
}
