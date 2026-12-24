package ru.custommusic.client;
import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.client.RecentApplications.App.*;
import static ru.custommusic.client.DesktopAppearance.Theme.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DesktopAppearanceTest {
    @TempDir Path directory;
    private static final List<RecentApplications.App> DEFAULT = List.of(BROWSER,MUSIC,DEVICES,VIDEO,SETTINGS,FILES,SYSTEM,WEB_DISPLAY);

    @Test void defaultsPreserveExistingThemeAndTaskbar() {
        var appearance = new DesktopAppearance(directory.resolve("appearance.json"));
        assertEquals(FOLLOW_PC, appearance.theme());
        assertEquals(DEFAULT, appearance.pins());
        assertEquals(DEFAULT, appearance.taskbar(List.of()));
        assertEquals(0xff263f51, appearance.palette(0).background());
        assertEquals(0xff293449, appearance.palette(1).background());
        assertEquals(0xff48413c, appearance.palette(2).background());
        assertEquals(0xff1b2938, appearance.palette(0).bar());
    }

    @Test void localThemeOverridesSharedWithoutModifyingItAndCanFollowAgain() {
        var appearance = new DesktopAppearance(directory.resolve("appearance.json"));
        appearance.theme(FOREST);
        var forest=appearance.palette(0);
        assertNotEquals(0xff263f51, forest.background());
        assertNotEquals(0xff48413c, forest.background());
        assertEquals(forest,appearance.palette(2));
        appearance.theme(FOLLOW_PC);
        assertEquals(0xff48413c,appearance.palette(2).background());
    }

    @Test void userCanUnpinPinAndMoveWhileRunningAppsRemainReachable() {
        var appearance = new DesktopAppearance(directory.resolve("appearance.json"));
        appearance.toggle(BROWSER);
        appearance.toggle(MUSIC);
        assertFalse(appearance.pins().contains(BROWSER));
        assertFalse(appearance.taskbar(List.of()).contains(BROWSER));
        assertEquals(BROWSER, appearance.taskbar(List.of(BROWSER,BROWSER)).getLast());
        appearance.toggle(BROWSER);
        assertEquals(BROWSER,appearance.pins().getLast());
        appearance.move(BROWSER,-1);
        assertEquals(BROWSER,appearance.pins().get(5));
        appearance.move(BROWSER,1);
        assertEquals(BROWSER,appearance.pins().getLast());
        appearance.move(BROWSER,1);
        assertEquals(BROWSER,appearance.pins().getLast());
        appearance.toggle(GUIDE);
        assertFalse(appearance.pins().contains(GUIDE));
        assertFalse(appearance.taskbar(List.of(GUIDE)).contains(GUIDE));
    }

    @Test void customizationPersistsAndResetAffectsOnlyAppearance() {
        Path file=directory.resolve("appearance.json");
        Path recentFile=directory.resolve("apps.json");
        var history=new RecentApplications(recentFile);
        history.opened(DEVICES,true);
        var appearance=new DesktopAppearance(file);
        appearance.theme(MIDNIGHT);
        appearance.toggle(MUSIC);
        appearance.move(DEVICES,-1);
        var restored=new DesktopAppearance(file);
        assertEquals(MIDNIGHT, restored.theme());
        assertEquals(appearance.pins(),restored.pins());
        assertEquals(List.of(DEVICES),new RecentApplications(recentFile).rows());
        restored.reset();
        var reset=new DesktopAppearance(file);
        assertEquals(FOLLOW_PC,reset.theme());
        assertEquals(DEFAULT,reset.pins());
        assertEquals(List.of(DEVICES),new RecentApplications(recentFile).rows());
    }

    @Test void noPinnedAppsIsAValidReversibleChoice() {
        Path file=directory.resolve("appearance.json");
        var appearance=new DesktopAppearance(file);
        DEFAULT.forEach(appearance::toggle);
        var restored=new DesktopAppearance(file);
        assertEquals(List.of(),restored.pins());
        assertEquals(List.of(FILES),restored.taskbar(List.of(FILES)));
        restored.toggle(SETTINGS);
        assertEquals(List.of(SETTINGS),new DesktopAppearance(file).pins());
    }

    @Test void corruptOrFutureDataIsNeverOverwritten() throws Exception {
        Path file=directory.resolve("appearance.json");
        for(String bad:List.of("{}", "{\"schema\":1,\"theme\":\"URL\",\"pins\":[]}", "{\"schema\":1,\"theme\":\"FOREST\",\"pins\":[\"GUIDE\"]}",
            "{\"schema\":1,\"theme\":\"MIDNIGHT\",\"pins\":[\"FILES\",\"FILES\"]}", "{\"schema\":2,\"theme\":\"FOREST\",\"pins\":[]}")) {
            Files.writeString(file,bad);
            var appearance=new DesktopAppearance(file);
            assertTrue(appearance.hasError());
            assertEquals(FOLLOW_PC,appearance.theme());
            assertEquals(DEFAULT,appearance.pins());
            appearance.theme(FOREST);appearance.reset();
            assertEquals(bad,Files.readString(file));
        }
    }

    @Test void customizationsAreIsolatedByPlayerAndPC() {
        UUID pc=UUID.randomUUID(), player=UUID.randomUUID();
        Path original=DesktopLocalFile.scoped(directory,"server","overworld",player,pc);
        var appearance=new DesktopAppearance(original);
        appearance.theme(SAND);
        appearance.toggle(DEVICES);
        assertEquals(SAND,new DesktopAppearance(original).theme());
        var other=new DesktopAppearance(DesktopLocalFile.scoped(directory,"server","overworld",UUID.randomUUID(),pc));
        var nextPc=new DesktopAppearance(DesktopLocalFile.scoped(directory,"server","overworld",player,UUID.randomUUID()));
        assertEquals(FOLLOW_PC,other.theme());
        assertEquals(DEFAULT,other.pins());
        assertEquals(FOLLOW_PC,nextPc.theme());
        assertEquals(DEFAULT,nextPc.pins());
    }
}
