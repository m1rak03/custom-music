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
import static org.junit.jupiter.api.Assertions.*;

final class ClientUiConfigTest {
    @Test void configAppliesOnlyExplicitChoiceAndSurvivesReload(@TempDir Path directory)throws Exception{
        assertEquals(100,ClientUiConfig.scale());
        assertFalse(ClientUiConfig.apply(175)); // not loaded; no write
        // Real loader and TOML file in a disposable directory, not the user's game config.
        FMLPaths.loadAbsolutePaths(directory);
        FMLConfig.load();
        FMLConfig.updateConfig(FMLConfig.ConfigValue.DISABLE_CONFIG_WATCHER,true);
        var info=(IModInfo)Proxy.newProxyInstance(IModInfo.class.getClassLoader(),new Class<?>[]{IModInfo.class},(object,method,args)->{
            if(method.getName().equals("getModId"))return "custommusic_ui_test";
            if(method.getName().equals("toString"))return "custommusic_ui_test";
            throw new UnsupportedOperationException(method.getName());
        });
        var container=new ModContainer(info){public IEventBus getEventBus(){return null;}};
        var tracker=new ConfigTracker();
        tracker.registerConfig(ModConfig.Type.CLIENT,ClientUiConfig.SPEC,container,"custommusic-ui-client.toml");
        Path path=directory.resolve("custommusic-ui-client.toml");
        tracker.loadConfigs(ModConfig.Type.CLIENT,directory);
        try{
            assertEquals(100,ClientUiConfig.scale());
            String previous=Files.readString(path);
            var draft=new UiScaleDraft(ClientUiConfig.scale());
            draft.step(1);draft.step(1);draft.reset();draft.cancel();
            assertEquals(previous,Files.readString(path));assertEquals(100,ClientUiConfig.scale());
            assertFalse(ClientUiConfig.apply(137));
            assertTrue(ClientUiConfig.apply(175));assertEquals(175,ClientUiConfig.scale());
            assertTrue(Files.readString(path).contains("menuScale = 175"));
            Path backup=directory.resolve("valid.toml");
            Files.move(path,backup);Files.createDirectory(path);
            try{
                assertFalse(ClientUiConfig.apply(200));assertEquals(175,ClientUiConfig.scale());
                assertTrue(Files.readString(backup).contains("menuScale = 175"));
            }finally{Files.delete(path);Files.move(backup,path);}
            tracker.unloadConfigs(ModConfig.Type.CLIENT);
            tracker.loadConfigs(ModConfig.Type.CLIENT,directory);
            assertEquals(175,ClientUiConfig.scale());
            assertTrue(ClientUiConfig.apply(100));assertEquals(100,ClientUiConfig.scale());
        }finally{tracker.unloadConfigs(ModConfig.Type.CLIENT);}
    }
}
