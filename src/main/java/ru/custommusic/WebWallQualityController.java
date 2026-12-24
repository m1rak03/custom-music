package ru.custommusic;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import ru.custommusic.AdaptiveQualityPolicy.Profile;
import ru.custommusic.AdaptiveQualityPolicy.Sample;

/**
 * Per-host-lease capture cadence and local encoder measurement. Render and codec
 * threads share only this bounded, synchronized state. No receiver telemetry,
 * transport changes, persisted settings or external bandwidth measurements.
 */
public final class WebWallQualityController {
    public record Decision(Profile profile,long generation){}
    private final AdaptiveQualityPolicy policy=new AdaptiveQualityPolicy();
    private final HostTrafficMeter traffic=new HostTrafficMeter();
    private Decision decision;
    private Profile ceiling;
    private boolean automatic,closed,attempted;
    private long generation,windowStart,windowBudget,lastAttempt;
    private int captured,encoded,dropped;
    private long bytes,encodeTime,maxAge;

    /** Reserve 25% of configured shared allowance for audio/framing and one
     * possible concurrent desktop publisher. This is only a conservative local
     * demand comparison; the actual connection scheduler retains its own cap. */
    public static long videoBudget(long configuredBytesPerSecond,int activeWalls){
        long capped=Math.clamp(configuredBytesPerSecond,1,32L*1024*1024);
        int shares=Math.clamp(activeWalls,1,4)+1;
        return Math.max(1L,capped*3/4/shares);
    }

    public synchronized Decision capture(Profile ceiling,boolean auto,long nowNanos,long budgetBytesPerSecond,boolean rawPending){
        return capture(ceiling,auto,nowNanos,budgetBytesPerSecond,rawPending,true);
    }
    /** A cadence-due pending slot or locally non-writable channel in Auto mode
     * is backpressure. A null/unchanged framebuffer is neutral; an unready browser
     * never calls this. Manual ignores channel writability and retains its cadence. */
    public synchronized Decision capture(Profile ceiling,boolean auto,long nowNanos,long budgetBytesPerSecond,boolean rawPending,boolean channelWritable){
        if(closed)return null;
        Objects.requireNonNull(ceiling);
        long budget=Math.clamp(budgetBytesPerSecond,1,32L*1024*1024);
        if(decision==null||!ceiling.equals(this.ceiling)||auto!=automatic){
            traffic.clear();this.ceiling=ceiling;automatic=auto;
            decision=new Decision(policy.update(ceiling,auto,null),++generation);
            resetWindow(nowNanos,budget);
        }else{
            windowBudget=Math.min(windowBudget,budget);
            long elapsed=nowNanos-windowStart;
            if(elapsed<0){
                policy.reset();decision=new Decision(policy.update(ceiling,auto,null),++generation);
                attempted=false;resetWindow(nowNanos,budget);
            }else if(elapsed>=AdaptiveQualityPolicy.MIN_WINDOW_NANOS){
                if(auto){
                    var sample=new Sample(nowNanos,elapsed,captured,encoded,dropped,bytes,encodeTime,maxAge,windowBudget);
                    var effective=policy.update(ceiling,true,sample);
                    if(!effective.equals(decision.profile()))decision=new Decision(effective,++generation);
                }
                resetWindow(nowNanos,budget);
            }
        }
        traffic.sample(nowNanos,budget);
        if(attempted&&nowNanos-lastAttempt<decision.profile().intervalNanos())return null;
        attempted=true;lastAttempt=nowNanos;
        if(rawPending||(automatic&&!channelWritable)){if(automatic)dropped++;return null;}
        return decision;
    }

    public synchronized boolean current(Decision ticket){return !closed&&ticket!=null&&ticket==decision;}
    public synchronized HostTrafficMeter.Window localTraffic(long now){return closed?null:traffic.read(now);}
    public synchronized Profile effective(){return decision==null?null:decision.profile();}
    /** Linearize local posting against a changed/retired capture decision.
     * The action is only a bounded local enqueue, never a network wait. */
    public synchronized boolean post(Decision ticket,BooleanSupplier sender){return post(ticket,()->true,sender);}
    /** Recheck local outbound-buffer writability immediately before enqueue.
     * Manual never consults this signal. This is not a delivery acknowledgement. */
    public synchronized boolean post(Decision ticket,BooleanSupplier locallyWritable,BooleanSupplier sender){
        return current(ticket)&&(!automatic||locallyWritable.getAsBoolean())&&sender.getAsBoolean();
    }
    public synchronized boolean captured(Decision ticket){
        if(!current(ticket))return false;if(automatic)captured++;return true;
    }
    public synchronized void captureFailed(Decision ticket){if(current(ticket)&&automatic)dropped++;}

    /** Record the actual JPEG completion; posted means accepted for local raw
     * transport processing, not socket delivery or a receiver acknowledgement. */
    public synchronized void completed(Decision ticket,long captureAtNanos,long finishedAtNanos,long encodeNanos,int encodedBytes,boolean posted){
        if(!current(ticket))return;
        traffic.completed(encodedBytes,posted);
        if(!automatic)return;
        if(encodedBytes<1||encodedBytes>512*1024){encodeFailed(ticket,captureAtNanos,finishedAtNanos,encodeNanos);return;}
        encoded++;bytes+=encodedBytes;timing(captureAtNanos,finishedAtNanos,encodeNanos);
        if(!posted)dropped++;
    }
    public synchronized void encodeFailed(Decision ticket,long captureAtNanos,long finishedAtNanos,long encodeNanos){
        if(!current(ticket)||!automatic)return;dropped++;timing(captureAtNanos,finishedAtNanos,encodeNanos);
    }
    private void timing(long captureAt,long finishedAt,long encoderTime){
        encodeTime+=Math.max(0,encoderTime);maxAge=Math.max(maxAge,Math.max(0,finishedAt-captureAt));
    }
    private void resetWindow(long now,long budget){
        windowStart=now;windowBudget=budget;captured=encoded=dropped=0;bytes=encodeTime=maxAge=0;
    }
    /** A retired lease cannot reuse or submit any previous capture decision. */
    public synchronized void close(){closed=true;decision=null;policy.reset();traffic.clear();}
}
