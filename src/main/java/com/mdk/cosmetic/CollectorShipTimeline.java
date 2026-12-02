package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.Objects;

/** One buffered server clock shared by client movement and rendering. Arrival times never restart a blend. */
public final class CollectorShipTimeline {
    public static final long DELAY_MILLIS=100;
    private static final double MILLIS_PER_TICK=50;
    private static final double MAX_PLAYBACK_RATE=1.1;
    private static final double LONG_FRAME_STEP=2;
    private static final double MAX_RECOVERY_BACKLOG=16;
    private static final int MAX_POINTS=128;
    private record Point(CollectorShipPose pose,long sequence,long tick){}
    private final ArrayList<Point> points=new ArrayList<>();
    private long firstTick,lastLocalMillis,latestSequence=-1,latestTick;
    private long rateWindowTick,rateWindowMillis,clockMillis,lastArrival;
    private double clockTick,tickMillis=MILLIS_PER_TICK,recentGap=MILLIS_PER_TICK;
    private long sampledAt=Long.MIN_VALUE;
    private double cursor=Double.NaN,arrivalFloor;
    private boolean slowSample;
    private CollectorShipPose sampledPose;

    /** New server ticks may share a motion sequence while stationary; stale ticks and older sequences are rejected. */
    public boolean push(CollectorShipPose pose,long sequence,long serverTick,long localMillis){
        Objects.requireNonNull(pose,"pose");
        if(!points.isEmpty() && (sequence<latestSequence || serverTick<=latestTick))return false;
        var point=new Point(pose,sequence,serverTick);
        if(points.isEmpty()){
            firstTick=serverTick;
            clockMillis=rateWindowMillis=lastLocalMillis=localMillis;
            clockTick=rateWindowTick=serverTick;
            cursor=serverTick;
        }else if(serverTick-rateWindowTick>=16){
            // Individual packets can arrive in bursts. Measure the tick rate over a window;
            // a permanently 50 ms clock would consume the buffer on a 16 TPS server.
            long ticks=serverTick-rateWindowTick;
            double measured=(double)(localMillis-rateWindowMillis)/ticks;
            if(measured>=45 && measured<=250){
                double projected=clockTick+(localMillis-clockMillis)/tickMillis;
                double phaseError=serverTick-projected;
                if(Math.abs(phaseError)>1 || Math.abs(measured-tickMillis)>3){
                    clockTick=projected+Math.clamp(phaseError*.5,-1,1);
                    clockMillis=localMillis;
                    tickMillis=Math.clamp(measured,50,250);
                }
            }
            rateWindowTick=serverTick;
            rateWindowMillis=localMillis;
        }
        if (!points.isEmpty() && localMillis > lastArrival)
            recentGap=Math.clamp(Math.max(localMillis-lastArrival,recentGap*.985),MILLIS_PER_TICK,1200);
        points.add(point);
        // A small batch after a long gap must not restart recovery behind the drawn hull.
        arrivalFloor=serverTick-3;
        double clockOnArrival=clockTick+(localMillis-clockMillis)/tickMillis-DELAY_MILLIS/MILLIS_PER_TICK;
        if(cursor>firstTick && clockOnArrival<cursor) arrivalFloor=Math.max(arrivalFloor,cursor);
        lastArrival=localMillis;
        latestSequence=sequence;latestTick=serverTick;
        // Preserve the cursor's old anchor if a hidden/minimized client has not sampled for a long time.
        while(points.size()>MAX_POINTS)points.remove(1);
        return true;
    }

    /**
     * Advances a monotonic playback cursor, capped at the newest known server tick.
     * No extrapolation: an unseen stop cannot overshoot and later pull a passenger backwards.
     */
    public CollectorShipPose sample(long localMillis){
        if(points.isEmpty())return null;
        long now=Math.max(lastLocalMillis,localMillis);
        if(sampledPose!=null && now==sampledAt)return sampledPose;
        double elapsed=((double)now-lastLocalMillis)/MILLIS_PER_TICK;
        double clockTarget=clockTick+((double)now-clockMillis)/tickMillis-DELAY_MILLIS/MILLIS_PER_TICK;
        // A clock fitted during a prolonged slow tick must immediately recognize the next
        // authoritative ticks once the server recovers. A stale oscillator cannot park the
        // visible deck several seconds behind its actual hitbox.
        // Continue playing already received poses between packets even while the long-term
        // clock is behind. A constant latestTick-3 leaves the hull pinned exactly three ticks
        // behind for the entire delivery interval, then releases it in steps.
        double arrivalTarget=arrivalFloor+Math.max(0,now-lastArrival)/tickMillis;
        double target=Math.clamp(Math.max(arrivalTarget,clockTarget),firstTick,latestTick);
        // Play short queued motions through a single dropped frame, including a passenger's jump.
        // A sustained slow client still keeps up with server time, and a resumed client skips old history.
        boolean longFrame=elapsed>LONG_FRAME_STEP;
        double catchUp=Math.clamp((latestTick-cursor-4)*.15,0,1.7);
        double advance=longFrame && !slowSample ? LONG_FRAME_STEP : elapsed*(MAX_PLAYBACK_RATE+catchUp);
        slowSample=longFrame;
        if(target-cursor>MAX_RECOVERY_BACKLOG && elapsed>MAX_RECOVERY_BACKLOG)cursor=target-LONG_FRAME_STEP;
        double available=latestTick-cursor;
        boolean nearTip=available<=2 && (target >= latestTick || recentGap > 150);
        if (nearTip && available > 0 && now-lastArrival < Math.max(400,recentGap*2.2)) {
            // A bursty server can consume the entire two-tick buffer. Approach the last
            // confirmed pose continuously while the next update is in flight.
            double releaseMillis=Math.max(Math.max(tickMillis,75),recentGap*.55);
            double release=available * -Math.expm1(-(now-lastLocalMillis)/releaseMillis);
            advance=Math.min(advance,release);
        }
        // A short shift in packet delivery changes the phase estimate, not the speed
        // of a cruising ship. Slew toward the estimate instead of stepping onto it
        // every time a snapshot arrives. Keep the existing recovery path for stalls.
        if (!longFrame && cursor > firstTick && available > 0 && available < 6
                && now-lastArrival < tickMillis*2 && recentGap < tickMillis*3) {
            double nominal = (now-lastLocalMillis)/tickMillis;
            double phase = target - (cursor + nominal);
            double correction = Math.clamp(phase * .10, -.18, .18);
            double step = nominal * (1 + correction);
            if (available < .6) step = Math.min(step, available * -Math.expm1(-nominal / .55));
            cursor = Math.min(latestTick, cursor + step);
        } else {
            cursor=Math.max(cursor,Math.min(target,cursor+advance));
        }
        lastLocalMillis=now;
        while(points.size()>2 && points.get(1).tick<=cursor)points.removeFirst();
        Point before=points.getFirst(),after=before;
        for(var point:points){
            if(point.tick>=cursor){after=point;break;}
            before=after=point;
        }
        sampledPose=before==after || after.tick==before.tick ? before.pose
                : before.pose.interpolate(after.pose,(float)Math.clamp((cursor-before.tick)/(after.tick-before.tick),0,1));
        sampledAt=now;
        return sampledPose;
    }

    public CollectorShipPose latest(){return points.isEmpty()?null:points.getLast().pose;}
    public long latestSequence(){return latestSequence;}
    public long latestServerTick(){return points.isEmpty()?-1:latestTick;}
    public double sampledServerTick(){return cursor;}
}
