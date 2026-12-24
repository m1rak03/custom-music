package ru.custommusic;

import org.junit.jupiter.api.Test;
import ru.custommusic.AdaptiveQualityPolicy.Profile;
import ru.custommusic.desktop.RelayPacket;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/** Production hosted-wall capture controller and actual headless JPEG/packet codec.
 * Inputs are synthetic wall pixels and monotonic fixture times, never a browser, URL or media asset. */
final class WebWallQualityControllerIntegrationTest {
    private static final long SECOND=1_000_000_000L, START=100*SECOND;
    private static final long CONNECTION_CAP=8L*1024*1024;
    private static final Profile CEILING=new Profile(1920,1080,60,95);
    private static final Profile MANUAL=new Profile(1280,720,30,82);

    @Test void unloadedConfigPreservesTheExistingManualDefaults(){
        assertFalse(MediaTransportConfig.autoQuality(), "Auto is opt-in, not a migration of existing quality presets");
        assertEquals(MANUAL,MediaTransportConfig.profile());
    }

    @Test void captureDecisionUsesConfiguredCadenceAndDoesNotQueueAnAlreadyPendingFrame(){
        var wall=new WebWallQualityController();
        long budget=WebWallQualityController.videoBudget(CONNECTION_CAP,1);
        var first=wall.capture(MANUAL,false,START,budget,false);
        assertNotNull(first);
        assertEquals(MANUAL,first.profile());
        assertTrue(wall.current(first));
        assertTrue(wall.captured(first));
        long interval=MANUAL.intervalNanos();
        assertNull(wall.capture(MANUAL,false,START+interval-1,budget,false),"FPS throttles capture before allocating pixels");
        assertNull(wall.capture(MANUAL,false,START+interval,budget,true),"Bounded raw slot already contains a frame");
        assertNull(wall.capture(MANUAL,false,START+interval,budget,false),"Do not turn one due capture into repeated pending-slot attempts");
        wall.completed(first,START,START+interval,2_000_000L,12_000,true);
        var next=wall.capture(MANUAL,false,START+interval*2,budget,false);
        assertNotNull(next);
        assertEquals(MANUAL,next.profile());
    }

    @Test void manualAndAutoControllersReactDifferentlyToTheSameSustainedSenderPressure() throws Exception {
        var manual=new WebWallQualityController();
        var auto=new WebWallQualityController();
        long budget=WebWallQualityController.videoBudget(1024L*1024,2);
        long t=START;
        int manualOffers=0,autoOffers=0;
        // A real sender's single-slot congestion and failed bounded post; all timings deterministic.
        for(int i=0;i<1_800;i++,t+=34_000_000L){
            boolean pending=i%2!=0;
            var m=manual.capture(CEILING,false,t,budget,pending);
            if(m!=null){
                assertEquals(CEILING,m.profile(),"Manual preset remains authoritative under congestion");
                assertTrue(manual.captured(m));
                manual.completed(m,t,t+25_000_000L,25_000_000L,DesktopFrameCodec.MAX_FRAME_BYTES-1,false);
                manualOffers++;
            }
            var a=auto.capture(CEILING,true,t,budget,pending);
            if(a!=null){
                assertWithin(a.profile(),CEILING);
                assertTrue(auto.captured(a));
                auto.completed(a,t,t+25_000_000L,25_000_000L,DesktopFrameCodec.MAX_FRAME_BYTES-1,false);
                autoOffers++;
            }
        }
        assertTrue(manualOffers>0&&autoOffers>0,"Both actual capture decision paths exercised");
        assertEquals(CEILING,manual.effective());
        assertNotEquals(CEILING,auto.effective(),"Adaptive wall reacts to real capture/post pressure supplied to its production intake");
        assertWithin(auto.effective(),CEILING);
        var selected=auto.capture(CEILING,true,t+SECOND,budget,false);
        assertNotNull(selected);
        assertTrue(auto.captured(selected));
        var profile=selected.profile();
        assertWithin(profile,CEILING);
        // Real production codec uses the exact stamped profile, not a simulated codec or changing ceiling.
        var packet=encodeSynthetic(selected,t/1_000_000);
        var decoded=DesktopFrameCodec.decodeFrame(packet.data());
        assertEquals(profile.width(),decoded.width());
        assertEquals(profile.height(),decoded.height());
        assertEquals(profile.width()*profile.height(),decoded.rgb().length);
        auto.completed(selected,t+SECOND,t+SECOND+2_000_000L,2_000_000L,packet.data().length,true);
        assertWithin(auto.effective(),CEILING);
    }

    @Test void unchangedSurfaceNeverCreatesFalsePressureAndOldGenerationCannotPoisonANewProfile() throws Exception {
        var wall=new WebWallQualityController();
        long budget=WebWallQualityController.videoBudget(CONNECTION_CAP,1);
        var old=wall.capture(CEILING,true,START,budget,false);
        assertNotNull(old);
        assertTrue(wall.captured(old));
        var changed=wall.capture(MANUAL,true,START+SECOND,budget,false);
        assertNotNull(changed);
        assertEquals(MANUAL,changed.profile());
        assertFalse(wall.current(old),"Settings changes retire older decisions before an encoder posts");
        assertFalse(wall.captured(old),"Late render completion cannot occupy the fresh generation");
        assertTrue(wall.current(changed));
        // A genuinely unchanged surface produces no completed capture, even though the due decisions poll.
        // Late failures from the retired frame must not turn this idle interval into congestion.
        for(int i=2;i<=60;i++){
            long t=START+i*SECOND;
            wall.completed(old,START,t,500_000_000L,DesktopFrameCodec.MAX_FRAME_BYTES-1,false);
            wall.encodeFailed(old,START,t,500_000_000L);
            wall.captureFailed(old);
            var idle=wall.capture(MANUAL,true,t,budget,false);
            assertNotNull(idle);
            assertEquals(MANUAL,idle.profile());
        }
        assertEquals(MANUAL,wall.effective());
        // Manual profile switch still uses a fresh, exact ticket at the lower selected configuration.
        var lower=new Profile(640,360,20,78);
        var fresh=wall.capture(lower,false,START+61*SECOND,budget,false);
        assertNotNull(fresh);
        assertEquals(lower,fresh.profile());
        assertFalse(wall.current(changed));
        assertTrue(wall.captured(fresh));
        var packet=encodeSynthetic(fresh,61_000);
        assertEquals(lower.width(),DesktopFrameCodec.decodeFrame(packet.data()).width());
        assertEquals(lower.height(),DesktopFrameCodec.decodeFrame(packet.data()).height());
    }

    @Test void leaseControllersDoNotShareTicketsAndCloseRetiresLateWorkerResults(){
        var oldWall=new WebWallQualityController();
        var newWall=new WebWallQualityController();
        long budget=WebWallQualityController.videoBudget(CONNECTION_CAP,2);
        var previous=oldWall.capture(MANUAL,true,START,budget,false);
        var replacement=newWall.capture(MANUAL,true,START,budget,false);
        assertNotNull(previous);
        assertNotNull(replacement);
        assertTrue(oldWall.captured(previous));
        assertTrue(newWall.current(replacement));
        assertFalse(newWall.current(previous),"A decision from another lease/wall must never become current by matching timestamps or settings");
        assertFalse(newWall.captured(previous));
        oldWall.close();
        oldWall.close();
        assertFalse(oldWall.current(previous));
        assertFalse(oldWall.captured(previous));
        assertNull(oldWall.capture(MANUAL,true,START+SECOND,budget,false));
        oldWall.completed(previous,START,START+SECOND,100_000_000L,50_000,false);
        oldWall.encodeFailed(previous,START,START+SECOND,100_000_000L);
        assertTrue(newWall.current(replacement));
        assertTrue(newWall.captured(replacement));
        assertEquals(MANUAL,newWall.effective(),"Old worker's completion cannot influence the replacement lease");
    }

    @Test void estimatedVideoBudgetOnlyShrinksAsHostedWallsShareTheConnectionCap(){
        for(long cap:new long[]{1024L*1024,CONNECTION_CAP,32L*1024*1024}){
            long prior=cap;
            for(int walls=1;walls<=4;walls++){
                long budget=WebWallQualityController.videoBudget(cap,walls);
                assertTrue(budget>0&&budget<=prior);
                assertTrue(budget*(walls+1)<=cap*3/4,
                        "Wall + potential desktop shares cannot exceed video reservation; remaining budget reserved for audio");
                prior=budget;
            }
        }
    }

    private static void assertWithin(Profile actual,Profile ceiling){
        assertNotNull(actual);
        assertTrue(actual.width()>=320&&actual.width()<=ceiling.width());
        assertTrue(actual.height()>=180&&actual.height()<=ceiling.height());
        assertTrue(actual.fps()>=5&&actual.fps()<=ceiling.fps());
        assertTrue(actual.quality()>=40&&actual.quality()<=ceiling.quality());
    }

    private static RelayPacket encodeSynthetic(WebWallQualityController.Decision decision,long time) throws Exception {
        Profile p=decision.profile();
        int w=p.width(),h=p.height();
        int[] rgb=new int[w*h];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++)
            rgb[y*w+x]=((x*255/w)<<16)|((y*255/h)<<8)|((x/16+y/16)%2==0?33:196);
        var frame=new DesktopFrameCodec.Frame(w,h,rgb);
        byte[] jpeg;
        try(var encoder=new DesktopFrameCodec.Encoder(frame.width(),frame.height())){
            jpeg=encoder.encode(frame.rgb(),p.quality()/100f);
        }
        assertTrue(jpeg.length>0&&jpeg.length<=DesktopFrameCodec.MAX_FRAME_BYTES);
        var packet=new RelayPacket(RelayPacket.IMAGE,time,jpeg);
        var bytes=new ByteArrayOutputStream();
        try(var output=new DataOutputStream(bytes)){packet.write(output);}
        try(var input=new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))){
            var roundTrip=RelayPacket.read(input);
            assertEquals(RelayPacket.IMAGE,roundTrip.kind());
            assertEquals(time,roundTrip.time());
            assertArrayEquals(jpeg,roundTrip.data());
            assertEquals(-1,input.read());
        }
        return packet;
    }
}
