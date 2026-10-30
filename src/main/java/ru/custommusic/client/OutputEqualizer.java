package ru.custommusic.client;
/** RBJ biquad sections, double precision state. */
public final class OutputEqualizer {
 private final double rate;private final BassFilter low;private final Section mid=new Section(),high=new Section(),lp1=new Section(),lp2=new Section();private double pre=1;private boolean sub;
 public OutputEqualizer(double rate){this.rate=rate;low=new BassFilter(rate);configure(0,0,0,false,120);}
 public void configure(int bass,int middle,int treble,boolean sub,int cutoff){bass=Math.clamp(bass,-12,12);middle=Math.clamp(middle,-12,12);treble=Math.clamp(treble,-12,12);low.setGain(bass);this.sub=sub;pre=Math.pow(10,-(Math.max(0,bass)+Math.max(0,middle)+Math.max(0,treble))/20.0);double a=Math.pow(10,middle/40.0),w=2*Math.PI*1000/rate,c=Math.cos(w),s=Math.sin(w)/2;mid.set(1+s*a,-2*c,1-s*a,1+s/a,-2*c,1-s/a);a=Math.pow(10,treble/40.0);w=2*Math.PI*Math.min(4000,rate*.4)/rate;c=Math.cos(w);double beta=2*Math.sqrt(a)*Math.sin(w)/Math.sqrt(2);high.set(a*((a+1)+(a-1)*c+beta),-2*a*((a-1)+(a+1)*c),a*((a+1)+(a-1)*c-beta),(a+1)-(a-1)*c+beta,2*((a-1)-(a+1)*c),(a+1)-(a-1)*c-beta);w=2*Math.PI*Math.clamp(cutoff,60,200)/rate;c=Math.cos(w);s=Math.sin(w)/Math.sqrt(2);lp1.set((1-c)/2,1-c,(1-c)/2,1+s,-2*c,1-s);lp2.set((1-c)/2,1-c,(1-c)/2,1+s,-2*c,1-s);}
 public double process(double input){double out=high.process(mid.process(low.process(input*pre)));if(sub)out=lp2.process(lp1.process(out));return Math.tanh(out);}
 private static final class Section {double b0=1,b1,b2,a1,a2,z1,z2;void set(double b0,double b1,double b2,double a0,double a1,double a2){this.b0=b0/a0;this.b1=b1/a0;this.b2=b2/a0;this.a1=a1/a0;this.a2=a2/a0;}double process(double x){double y=b0*x+z1;z1=b1*x-a1*y+z2;z2=b2*x-a2*y;return y;}}
}
