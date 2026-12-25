package ru.custommusic.client;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
class LocalMixStateTest {
 @Test void boundedQuietSpheresAndIndependentEqualPowerDecks(@TempDir Path temp)throws Exception{LocalMixChecks.exercise(temp);}
}
