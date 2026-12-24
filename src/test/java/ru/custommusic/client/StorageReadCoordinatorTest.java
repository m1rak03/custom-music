package ru.custommusic.client;

import ru.custommusic.StorageReadProtocol;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class StorageReadCoordinatorTest {
    @Test void delayedMetadataAndDenialCannotCompleteNewDataRead()throws Exception{
        var state=new StorageReadCoordinator();var scope=state.update(new Object(),new Object(),new Object());
        var route=new Object();var file=UUID.randomUUID();
        var old=state.begin(scope,route,file,0,true);assertTrue(state.dispatch(old));
        var previous=StorageReadProtocol.parse(old.requestText());
        state.finish(old);
        var next=state.begin(scope,route,file,0,false);assertTrue(state.dispatch(next));
        var current=StorageReadProtocol.parse(next.requestText());
        assertFalse(state.receive(file,0,previous.reply("8|video/mp4"),new byte[0]));
        assertFalse(state.receive(file,-1,previous.reply("denied"),new byte[0]));
        assertFalse(state.receive(file,0,"8|video/mp4",new byte[]{9}),"Uncorrelated old-peer replies are ambiguous");
        assertFalse(next.result.isDone());
        byte[] bytes={1,2,3};
        assertTrue(state.receive(file,0,current.reply("8|video/mp4"),bytes));
        assertArrayEquals(bytes,next.result.join().data());
        assertEquals("8|video/mp4",next.result.join().text());
        state.finish(next);
    }

    @Test void newWorldCancelsPendingAndStaleQueuedCallbacksEvenOnSameConnection()throws Exception{
        var state=new StorageReadCoordinator();var connection=new Object();
        var scope=state.update(connection,new Object(),new Object());var route=new Object();var file=UUID.randomUUID();
        var old=state.begin(scope,route,file,0,false);
        var newScope=state.update(connection,new Object(),new Object());
        assertNotSame(scope,newScope);
        assertTrue(old.result.isCompletedExceptionally());
        assertFalse(state.dispatch(old));
        assertThrows(IOException.class,()->state.begin(scope,route,file,0,false));
        var current=state.begin(newScope,new Object(),file,0,false);
        assertTrue(state.dispatch(current));
        assertFalse(state.receive(file,0,StorageReadProtocol.parse(old.requestText()).reply("1|video/mp4"),new byte[]{9}));
        assertTrue(state.receive(file,0,StorageReadProtocol.parse(current.requestText()).reply("1|video/mp4"),new byte[]{1}));
        assertArrayEquals(new byte[]{1},current.result.join().data());
    }

    @Test void logoutReconnectAndEvictedRouteCannotDispatchOrConsumeOldWork()throws Exception{
        var state=new StorageReadCoordinator();var scope=state.update(new Object(),new Object(),new Object());
        var route=new Object();var file=UUID.randomUUID();
        var old=state.begin(scope,route,file,0,false);assertTrue(state.dispatch(old));
        state.forgetRoute(route);assertTrue(old.result.isCompletedExceptionally());
        var queued=state.begin(scope,new Object(),file,0,false);
        state.logout();var reconnected=state.update(new Object(),new Object(),new Object());
        assertTrue(queued.result.isCompletedExceptionally());
        assertFalse(state.dispatch(queued));assertFalse(state.current(scope));assertTrue(state.current(reconnected));
        var current=state.begin(reconnected,new Object(),file,1,false);assertTrue(state.dispatch(current));
        assertFalse(state.receive(file,0,StorageReadProtocol.parse(current.requestText()).reply("4|video/mp4"),new byte[]{1}));
        assertTrue(state.receive(file,-1,StorageReadProtocol.parse(current.requestText()).reply("denied"),new byte[0]));
        assertEquals(-1,current.result.join().offset());
    }
    @Test void unloadInvalidatesImmediatelyBeforeMinecraftReplacesItsWorldFields()throws Exception{
        var state=new StorageReadCoordinator();var connection=new Object();var world=new Object();var player=new Object();
        var scope=state.update(connection,world,player);
        var queued=state.begin(scope,new Object(),UUID.randomUUID(),0,false);
        assertNull(state.unload(world));
        assertTrue(queued.result.isCompletedExceptionally());assertFalse(state.dispatch(queued));
        assertNull(state.update(connection,world,player),"Old queued callback cannot restore the unloaded world");
        var newWorld=new Object();var newPlayer=new Object();
        var replacement=state.update(connection,newWorld,newPlayer);
        assertNotNull(replacement);
        assertSame(replacement,state.unload(world),"Late event must not clear a replacement world");
        state.logout();
        assertNull(state.update(connection,newWorld,newPlayer),"Old logout connection cannot be restored");
        assertNotNull(state.update(new Object(),new Object(),new Object()));
    }

    @Test void respawnWithSameWorldAndConnectionStillInvalidatesOldPlayerScope()throws Exception{
        var state=new StorageReadCoordinator();var connection=new Object();var world=new Object();
        var scope=state.update(connection,world,new Object());
        var pending=state.begin(scope,new Object(),UUID.randomUUID(),0,false);
        var next=state.update(connection,world,new Object());
        assertNotSame(scope,next);assertTrue(pending.result.isCompletedExceptionally());
        assertFalse(state.dispatch(pending));
    }
    @Test void timedOutQueuedDispatchCannotSendAfterAReplacementReadBegins()throws Exception{
        var state=new StorageReadCoordinator();var scope=state.update(new Object(),new Object(),new Object());
        var route=new Object();var file=UUID.randomUUID();
        var old=state.begin(scope,route,file,0,true);
        var queued=new java.util.concurrent.CountDownLatch(1);
        var released=new java.util.concurrent.CountDownLatch(1);
        var worker=java.util.concurrent.Executors.newSingleThreadExecutor();
        try{
            var delayed=worker.submit(()->{
                queued.countDown();
                if(!released.await(3,java.util.concurrent.TimeUnit.SECONDS))throw new java.io.IOException("test latch timed out");
                return state.dispatch(old);
            });
            assertTrue(queued.await(3,java.util.concurrent.TimeUnit.SECONDS));
            state.finish(old);
            var current=state.begin(scope,route,file,0,false);
            released.countDown();
            assertFalse(delayed.get(3,java.util.concurrent.TimeUnit.SECONDS));
            assertTrue(state.dispatch(current));
            assertTrue(state.receive(file,0,StorageReadProtocol.parse(current.requestText()).reply("1|video/mp4"),new byte[]{7}));
            assertArrayEquals(new byte[]{7},current.result.join().data());
        }finally{released.countDown();worker.shutdownNow();}
    }
}
