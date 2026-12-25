package ru.custommusic.client;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class OutputEqualizerTest {
 private double rms(int hz,int bass,int mid,int high,boolean sub){var e=new OutputEqualizer(44100);e.configure(bass,mid,high,sub,120);double sum=0;for(int i=0;i<44100;i++){double y=e.process(.1*Math.sin(2*Math.PI*hz*i/44100));if(i>=22050)sum+=y*y;}return Math.sqrt(sum/22050);}
 @Test void displayedLinearResponseMatchesActualFilters(){
   for(boolean sub:new boolean[]{false,true})for(int[] gains:new int[][]{{0,0,0},{9,-4,6},{-9,8,-2}})
     for(int hz:new int[]{50,120,400,1000,7000}){
       var e=new OutputEqualizer(44100);e.configure(gains[0],gains[1],gains[2],sub,120);
       double input=0,output=0;
       for(int n=0;n<44100;n++){double x=.02*Math.sin(2*Math.PI*hz*n/44100.);double y=e.process(x);
         if(n>=22050){input+=x*x;output+=y*y;}
       }
       assertEquals(10*Math.log10(output/input),e.responseDb(hz),.05);
     }
 }
 @Test void invalidGraphFrequencyRejected(){var e=new OutputEqualizer(44100);
   for(double hz:new double[]{Double.NaN,0,-10,22050,Double.POSITIVE_INFINITY})assertThrows(IllegalArgumentException.class,()->e.responseDb(hz));
 }
 @Test void subwooferActuallyRemovesHighFrequencies(){assertTrue(rms(60,0,0,0,true)>rms(1000,0,0,0,true)*100);}
 @Test void threeBandsChangeFrequencyResponse(){assertTrue(rms(60,12,0,0,false)>rms(2000,12,0,0,false)*2);assertTrue(rms(1000,0,12,0,false)>rms(100,0,12,0,false)*3);assertTrue(rms(10000,0,0,12,false)>rms(100,0,0,12,false)*3);}
 @Test void bassBoostShouldActuallyRaiseBassLevel(){assertTrue(rms(60,12,0,0,false)>rms(60,0,0,0,false)*1.7,"Bass boost must not become a global mute");}
 @Test void boostAndCorrelatedSpeakersStayBounded(){var e=new OutputEqualizer(8000);e.configure(12,12,12,true,200);for(int i=0;i<100000;i++){double sample=e.process(Math.sin(i*.1));assertTrue(Double.isFinite(sample));assertTrue(Math.abs(sample)<=1);for(int n=1;n<=64;n++)assertTrue(Math.abs(n*(sample/n))<=1.000000001);}}
}
