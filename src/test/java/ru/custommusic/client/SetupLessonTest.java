package ru.custommusic.client;
import java.nio.file.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import ru.custommusic.MediaNetworkDiagnostics.*;
import ru.custommusic.SetupLesson;
import ru.custommusic.MediaNetworkMapNetwork;
class SetupLessonTest {
    static Node node(int x,Kind k,Status s){return new Node(x,0,0,k,s);}
    static Input net(Status anchor,Status endpoint){return new Input(false,List.of(node(0,Kind.COMPUTER,anchor),node(1,Kind.CABLE,Status.READY),node(2,Kind.DISPLAY,endpoint)),List.of(new Edge(0,1),new Edge(1,2)));}
    @Test void onlyLiveCorrectChoicesAdvance(){
        var s=new SetupLesson(0);var a=net(Status.READY,Status.CONNECTED);s.bind(a);
        assertFalse(s.choose(a,1));assertTrue(s.choose(a,0));assertEquals(1,s.step());
        assertFalse(s.choose(a,2));assertTrue(s.choose(a,1));assertEquals(2,s.step());
        assertTrue(s.choose(a,2));assertFalse(s.answer(a,false));assertTrue(s.answer(a,true));assertEquals(4,s.step());
        s.restart();assertEquals(0,s.step());assertFalse(s.back());assertFalse(s.answer(a,true));
    }
    @Test void offPendingAndUnknownAreNotSuccess(){
        for(var st:List.of(Status.PENDING,Status.OFF)){
            var a=net(st,Status.CONNECTED);var s=new SetupLesson(2);s.bind(a);assertFalse(s.choose(a,2));}
        var a=net(Status.READY,Status.PENDING);var s=new SetupLesson(3);s.bind(a);
        assertFalse(s.answer(a,true));assertTrue(s.answer(a,false));
    }
    @Test void replacedOrExpiredSnapshotCannotCompleteOrLeakOldExamples(){
        var a=net(Status.READY,Status.CONNECTED);var b=net(Status.READY,Status.OFF);
        var s=new SetupLesson(3);s.bind(a);s.bind(b);assertFalse(s.answer(a,true));assertFalse(s.answer(b,true));
        s.clear();assertTrue(s.examples(b).isEmpty());assertFalse(s.answer(b,false));
    }
    @Test void partialTopologyNeverInventsCableOrEndpoint(){
        var a=new Input(true,List.of(node(0,Kind.COMPUTER,Status.READY)),List.of());
        var s=new SetupLesson(1);s.bind(a);assertEquals(List.of(0),s.examples(a));assertEquals(-1,s.target(a));
        assertFalse(s.choose(a,0));assertTrue(s.back());assertEquals(0,s.step());
    }
    @Test void onlyDirectCableAndConventionalEndpointsAreExamples(){
        var a=new Input(false,List.of(node(0,Kind.COMPUTER,Status.READY),node(1,Kind.CABLE,Status.READY),
            node(2,Kind.CABLE,Status.READY),node(3,Kind.STORAGE,Status.READY)),List.of(new Edge(0,1),new Edge(1,2),new Edge(2,3)));
        var s=new SetupLesson(1);s.bind(a);assertFalse(s.choose(a,2));assertTrue(s.choose(a,1));
        assertEquals(-1,s.target(a));assertFalse(s.choose(a,3));assertTrue(s.examples(a).size()<=3);
    }
    @Test void cursorOnlyPersistsAcrossReopen(@TempDir Path temp)throws Exception{
        Path f=temp.resolve("nested/cursor");assertEquals(0,SetupLesson.read(f));
        assertTrue(SetupLesson.save(f,2));assertEquals("1:2",Files.readString(f));
        var s=new SetupLesson(SetupLesson.read(f));assertEquals(2,s.step());assertFalse(s.choose(null,2));
        Files.writeString(f,"9:2");assertEquals(0,SetupLesson.read(f));
        assertFalse(SetupLesson.save(f,8));Files.writeString(f,"1:99");assertEquals(0,SetupLesson.read(f));
    }
    @Test void backFromCompletedDoesNotRepresentLiveSuccess(){
        var s=new SetupLesson(4);assertTrue(s.back());assertEquals(3,s.step());assertFalse(s.answer(null,true));
        s.restart();assertEquals(0,s.step());assertTrue(s.examples(null).isEmpty());
    }
    private static MediaNetworkMapNetwork.Snapshot packet(MediaNetworkMapNetwork.Status origin){
        return new MediaNetworkMapNetwork.Snapshot(net.minecraft.core.BlockPos.ZERO,java.util.UUID.randomUUID(),1,1L,false,
            List.of(new MediaNetworkMapNetwork.Node(0,0,0,MediaNetworkMapNetwork.Kind.COMPUTER,origin),
                new MediaNetworkMapNetwork.Node(1,0,0,MediaNetworkMapNetwork.Kind.CABLE,MediaNetworkMapNetwork.Status.READY),
                new MediaNetworkMapNetwork.Node(2,0,0,MediaNetworkMapNetwork.Kind.DISPLAY,MediaNetworkMapNetwork.Status.CONNECTED)),
            List.of(new MediaNetworkMapNetwork.Edge(0,1),new MediaNetworkMapNetwork.Edge(1,2)));
    }
    @Test void lessonJumpConsumesSemanticallyInvalidAnchorWithoutCrashOrStaleSelection(){
        var jump=new MediaNetworkMapScreen.LessonJump();jump.arm(2);
        // Structurally valid, but the diagnostic model rejects CONNECTED as an origin status.
        var malformed=packet(MediaNetworkMapNetwork.Status.CONNECTED);
        assertEquals(-1,jump.consume(malformed));
        assertEquals(-1,jump.consume(packet(MediaNetworkMapNetwork.Status.READY)));
    }
    @Test void lessonJumpIsOneShotAndCanBeClearedWhenContextIsLost(){
        var jump=new MediaNetworkMapScreen.LessonJump();var ready=packet(MediaNetworkMapNetwork.Status.READY);
        jump.arm(2);assertEquals(2,jump.consume(ready));assertEquals(-1,jump.consume(ready));
        jump.arm(1);jump.clear();assertEquals(-1,jump.consume(ready));
        jump.arm(2);assertEquals(-1,jump.consume(packet(MediaNetworkMapNetwork.Status.OFF)));assertEquals(-1,jump.consume(ready));
        jump.arm(4);assertEquals(-1,jump.consume(ready));
    }
}
