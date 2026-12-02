package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorShipPose;
import com.mdk.cosmetic.CollectorShipTimeline;
import com.mdk.cosmetic.CollectorShipFootsteps;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Pure timeline probes: no world blocks, client renderer or wall-clock sleeps. */
@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class CollectorShipTimelineTests {
    @GameTest(template="automation_empty")
    public static void serverClockInterpolationIgnoresArrivalJitter(GameTestHelper helper){
        verifyIrregularFrames();verifyCruiseSpeed();verifySlowServer();verifyBursts();verifyRateRecovery();verifyTurningCatchUp();verifyLateBacklog();verifyRecoveryBetweenArrivals();helper.succeed();
    }
    @GameTest(template="automation_empty")
    public static void lateStopAndReorderedPacketsNeverRewindPlayback(GameTestHelper helper){
        verifyLateStop();helper.succeed();
    }
    @GameTest(template="automation_empty")
    public static void physicsAndRenderShareAnIdempotentTimeline(GameTestHelper helper){
        verifySharedCursor();helper.succeed();
    }
    @GameTest(template="automation_empty")
    public static void stationaryKeepalivesPreserveTheBufferWhenCruiseRestarts(GameTestHelper helper){
        verifyStationaryRestart();helper.succeed();
    }

    @GameTest(template="automation_empty")
    public static void aDroppedClientFrameStillPlaysTheJumpCrest(GameTestHelper helper){
        verifyDroppedFrame();helper.succeed();
    }

    @GameTest(template="automation_empty")
    public static void slowFramesAndWorldChangesDoNotCarryOldShipTime(GameTestHelper helper){
        verifyRecovery();helper.succeed();
    }

    public static void main(String[] arguments){
        verifyIrregularFrames();verifyCruiseSpeed();verifySlowServer();verifyBursts();verifyRateRecovery();verifyTurningCatchUp();verifyLateBacklog();verifyRecoveryBetweenArrivals();verifyLateStop();verifySharedCursor();verifyStationaryRestart();verifyDroppedFrame();verifyRecovery();
        System.out.println("MDK_SHIP_TIMELINE_OK");
    }

    private static void verifyIrregularFrames(){
        var timeline=new CollectorShipTimeline();
        int nextTick=0;
        long now=0;
        int[] intervals={7,23,13,31,16,8,27};
        double previous=0;
        for(int frame=0;now<2000;frame++){
            while(nextTick*50<=now){
                // Alternating delivery delay remains inside the fixed interpolation buffer.
                long arrival=nextTick*50L+(nextTick%3)*9;
                if(arrival>now)break;
                timeline.push(pose(nextTick*.1,0),nextTick,nextTick,arrival);
                nextTick++;
            }
            var sample=timeline.sample(now);
            check(sample!=null,"First authoritative sample is available immediately");
            double expected=Math.max(0,(now-100)/50D)*.1;
            check(Math.abs(sample.center().x-expected)<1E-6,"Irregular native frames sample the fixed delayed server clock");
            check(sample.center().x>=previous,"Normal playback never steps backwards");
            previous=sample.center().x;
            now+=intervals[frame%intervals.length];
        }
    }

    /** A stable 20 TPS hull viewed from shore must not inherit changes in delivery phase. */
    private static void verifyCruiseSpeed() {
        var timeline = new CollectorShipTimeline();
        int tick = 0, samples = 0;
        double last = 0, squaredError = 0;
        for (int ms = 0; ms < 30000; ms += 8) {
            while (tick*50 + (int)(45*(1+Math.sin(tick*.07))) + (tick%7==0 ? 25 : 0) <= ms) {
                timeline.push(pose(tick*.2,0),tick,tick,ms);
                tick++;
            }
            if (tick == 0) continue;
            double x = timeline.sample(ms).center().x;
            if (ms > 3000) {
                double error = (x-last)/.032 - 1; // 0.2 blocks per tick at an 8 ms frame interval.
                squaredError += error*error;
                samples++;
            }
            last=x;
        }
        double rms = Math.sqrt(squaredError/samples);
        check(rms < .10, "Cruise frame speed deviated from nominal: RMS "+rms);
        System.out.println("MDK_SHIP_CRUISE_FRAME_SPEED rms="+rms+" samples="+samples);
    }

    private static void verifySlowServer(){
        var timeline=new CollectorShipTimeline();
        double previous=-1;
        for(int now=0;now<16000;now+=5){
            if(now%75==0)timeline.push(pose(now/75*.2,0),now/75,now/75,now);
            double x=timeline.sample(now).center().x;
            if(now>10000)check(x>previous && x-previous<.025,"Sustained 13.33 TPS must still move on each 5 ms render frame");
            previous=x;
        }
    }
    private static void verifyRateRecovery(){
        var timeline = new CollectorShipTimeline();
        int tick=0,nextTick=0;
        double x=0,previous=0,v=0,peakError=0;
        for(int now=0;now<=37000;now+=10){
            if(now==nextTick){
                v=tick<380 ? Math.min(.20,v+.025) : Math.max(0,v-.008);
                x+=v;
                timeline.push(pose(x,0),tick,tick,now);
                nextTick+=tick>=80 && tick<160 ? 200 : 50;
                tick++;
            }
            double drawn=timeline.sample(now).center().x;
            peakError=Math.max(peakError,x-drawn);
            check(drawn+1e-6>=previous && drawn<=x+1e-6,"Acceleration and braking on a recovered server never rewind or overshoot");
            check(x-drawn<1.3,"A 5 to 20 TPS transition must keep the deck inside boarding reach, error="+(x-drawn)+" at "+now);
            if(tick>425) check(Math.abs(x-drawn)<1e-5,"Stopped server and drawn hull converge at the same spot");
            previous=drawn;
        }
        System.out.println("MDK_SHIP_RATE_RECOVERY maxPositionError="+peakError+" stoppedError="+(x-previous));
    }

    private static void verifyTurningCatchUp(){
        var timeline=new CollectorShipTimeline();
        var arrivals=new java.util.TreeMap<Long,java.util.List<Integer>>();
        var history=new java.util.ArrayList<CollectorShipPose>();
        double x=0,z=0;
        long elapsed=0;
        for(int tick=0;tick<=400;tick++){
            float yaw=net.minecraft.util.Mth.wrapDegrees(172f+Math.min(tick,340)*.86f);
            double speed=.2*Math.clamp((380-tick)/25.0,0,1);
            x+=Math.sin(Math.toRadians(yaw))*speed;
            z+=Math.cos(Math.toRadians(yaw))*speed;
            history.add(new CollectorShipPose(new Vec3(x,95,z),yaw,0,0,0));
            long delivery=tick>=160 && tick<240 ? (elapsed+199)/200*200 : elapsed;
            arrivals.computeIfAbsent(delivery,ignored->new java.util.ArrayList<>()).add(tick);
            elapsed+=tick<160 ? 125 : tick<240 ? 40 : 50;
        }
        double previous=-1,maxLag=0,steadyLag=0;
        CollectorShipPose displayed=null;
        for(long now=0;now<=elapsed+1000;now+=5){
            for(int tick:arrivals.getOrDefault(now,java.util.List.of()))timeline.push(history.get(tick),tick,tick,now);
            displayed=timeline.sample(now);
            double cursor=timeline.sampledServerTick();
            check(cursor>=previous,"Crew time is monotonic through a banked turn and frame bursts");
            int from=(int)Math.floor(cursor),to=(int)Math.ceil(cursor);
            var expected=history.get(from).interpolate(history.get(to),(float)(cursor-from));
            check(displayed.center().distanceTo(expected.center())<1.e-4
                    && Math.abs(net.minecraft.util.Mth.wrapDegrees(displayed.yaw()-expected.yaw()))<.002,
                    "Hull follows the authoritative sampled turn, including wrapped yaw");
            double lag=timeline.latestServerTick()-cursor;
            maxLag=Math.max(maxLag,lag);
            if(now>26000 && now<elapsed)steadyLag=Math.max(steadyLag,lag);
            previous=cursor;
        }
        check(maxLag<12 && steadyLag<=4,"Burst lag="+maxLag+", post-recovery cruising lag="+steadyLag);
        check(displayed.center().distanceTo(history.getLast().center())<.02,"The stopped turn ends on the true hull");
        System.out.println("MDK_SHIP_TURN_RECOVERY peakTicks="+maxLag+" steadyTicks="+steadyLag);
    }

    private static void verifyRecoveryBetweenArrivals(){
        var timeline=new CollectorShipTimeline();
        int tick=0,held=0,checked=0;
        double previous=0,minStep=Double.POSITIVE_INFINITY;
        for(int ms=0;ms<=10000;ms+=10){
            int delivered=0;
            if(ms<=4000 && ms%100==0)delivered=1;
            else if(ms>4000 && ms%200==0){
                delivered=switch((ms/200)%4){case 0->2;case 1->7;case 2->3;default->8;};
            }
            for(int count=0;count<delivered;count++){
                timeline.push(pose(tick*.201,0),tick,tick,ms);
                tick++;
            }
            double drawn=timeline.sample(ms).center().x;
            double delta=drawn-previous;
            if(ms>6000 && ms%200!=0 && timeline.latestServerTick()-timeline.sampledServerTick()>1){
                checked++;
                minStep=Math.min(minStep,delta);
                if(delta<1e-6)held++;
            }
            previous=drawn;
        }
        check(checked>60 && held==0,"Observer freezes between arriving batches despite buffered hull positions: "+held+"/"+checked);
        System.out.println("MDK_SHIP_INTERPACKET_RECOVERY movingFrames="+checked+" shortest10msStep="+minStep);
    }

    private static void verifyLateBacklog(){
        var timeline=new CollectorShipTimeline();
        double previous=0,largestStep=0;
        for(int ms=0;ms<8000;ms+=5){
            if(ms<=2000 && ms%50==0)timeline.push(pose(ms/50*.2,0),ms/50,ms/50,ms);
            if(ms==3500)for(int t=41;t<=70;t++)timeline.push(pose(t*.2,0),t,t,ms);
            if(ms>3500 && ms%50==0)timeline.push(pose(ms/50*.2,0),ms/50,ms/50,ms);
            double x=timeline.sample(ms).center().x;
            if(ms>=3500){
                largestStep=Math.max(largestStep,x-previous);
                check(x>=previous && x-previous<.06,"A thirty-tick delivery on a continuously rendered screen must not jump");
                if(ms>=5000)check(timeline.latestServerTick()-timeline.sampledServerTick()<4.1,"A thirty-tick burst catches up within 1.5 s");
            }
            previous=x;
        }
        System.out.println("MDK_SHIP_30_PACKET_BURST largest5msStep="+largestStep);
    }

    private static void verifyBursts(){
        var timeline=new CollectorShipTimeline();
        long tick=0;
        double previous=0;
        for(int millis=0;millis<18000;millis+=10){
            if(millis%650==0) for(int packet=0;packet<5;packet++){
                timeline.push(pose(tick*.2,0),tick,tick,millis);
                tick++;
            }
            double x=timeline.sample(millis).center().x;
            if(millis>5000)check(x>previous+1E-6 && x-previous<.06,
                    "An observer between 650 ms bursts still advances on each real frame: "+millis+" Δ="+(x-previous));
            previous=x;
        }
    }

    private static void verifyLateStop(){
        var timeline=new CollectorShipTimeline();
        timeline.push(pose(0,0),0,0,0);
        timeline.push(pose(1,0),1,1,50);
        timeline.push(pose(2,0),2,2,100);
        for(long now=0;now<=600;now+=10)timeline.sample(now);
        check(timeline.sampledServerTick()==2 && timeline.sample(600).center().x==2,
                "A packet gap holds the latest known tick instead of extrapolating through an unseen stop");
        check(!timeline.push(pose(100,0),1,1,610),"Older sequence cannot replace a newer authoritative sample");
        check(!timeline.push(pose(100,0),3,1,610),"An older server tick cannot rewind the timeline even with a newer sequence");
        check(!timeline.push(pose(100,0),3,2,610),"The same server tick cannot replace a frame even with a newer sequence");
        timeline.push(pose(2,0),3,3,650);
        timeline.push(pose(2,0),4,4,690);
        double previous=timeline.sample(690).center().x;
        for(long now=700;now<=900;now+=7){
            var sample=timeline.sample(now);
            check(sample.center().x==previous,"A delayed stop never overshoots or pulls the hull backwards");
            previous=sample.center().x;
        }
        timeline.push(pose(3,0),5,5,950);
        double before=timeline.sample(950).center().x;
        timeline.push(pose(4,0),6,6,950);
        check(timeline.sample(950).center().x==before,"A packet arriving between physics and render cannot move the same timestamp");
        double tick=timeline.sampledServerTick();
        double resumed=timeline.sample(960).center().x;
        check(resumed>=before && resumed-before<=.221 && timeline.sampledServerTick()-tick<=.221,
                "A late buffer resumes with bounded catch-up instead of jumping to wall time");
    }

    @GameTest(template = "automation_empty")
    public static void lateCrewPacketsPreserveTheJumpApexAndDeckFootsteps(GameTestHelper helper) {
        var feet = new com.mdk.cosmetic.CollectorShipFootsteps();
        feet.accept(100,1000,new Vec3(0,0,0),true);
        feet.accept(102,1400,new Vec3(.4,.75,0),false);
        feet.accept(104,1400,new Vec3(.8,1.25,0),false);
        feet.accept(106,1400,new Vec3(1.2,.84,0),false);
        feet.accept(108,1400,new Vec3(1.6,0,0),true);
        check(feet.at(104).y==1.25 && feet.at(103).y==1.0,"Batched snapshots preserve the crest in ship-local space");
        check(!feet.grounded(104) && feet.grounded(108),"Ground contact follows the sampled feet");
        check(Math.abs(feet.movement(103,1400).x-.2)<1e-8,"Stride uses elapsed server ticks even for packets delivered in one frame");
        check(feet.movement(110,1700).equals(Vec3.ZERO),"A stopped stream does not animate forever");
        feet.accept(120,2000,new Vec3(22,6,0),false);
        check(feet.at(119).equals(new Vec3(22,6,0)),"A fresh boarding does not slide through the space between ships");
        helper.succeed();
    }

    private static void verifySharedCursor(){
        var timeline=new CollectorShipTimeline();
        timeline.push(pose(0,179),10,1000,4000);
        timeline.push(pose(1,-179),11,1001,4050);
        var halfway=timeline.sample(4125);
        check(Math.abs(Math.abs(halfway.yaw())-180)<.001,"Yaw crosses the short arc at the angle boundary");
        double previous=timeline.sampledServerTick();
        for(int frame=0;frame<90;frame++){
            long now=4130+frame*7L;
            if(frame%7==0)timeline.push(pose(2+frame/7D,0),12+frame,1002+frame,now);
            var physics=timeline.sample(now);
            var render=timeline.sample(now);
            check(physics.equals(render),"Client physics and native rendering use one pose at one timestamp");
            check(timeline.sample(now-20).equals(render),"An earlier render clock cannot rewind playback");
            check(timeline.sampledServerTick()>=previous,"The shared sampling cursor stays monotonic");
            previous=timeline.sampledServerTick();
        }
        check(timeline.latestSequence()>11 && timeline.latestServerTick()>1001,"Authoritative sequence and tick remain available for rider packets");
    }

    private static void verifyStationaryRestart(){
        var timeline=new CollectorShipTimeline();
        check(timeline.sample(0)==null && timeline.latest()==null,"An uninitialized timeline has no invented pose");
        timeline.push(pose(0,0),50,0,0);
        timeline.sample(0);
        for(int tick=1;tick<=100;tick++){
            check(timeline.push(pose(0,0),50,tick,tick*50L),
                    "Stationary keepalives accept a later tick with the same motion sequence");
            for(long now=tick*50L;now<tick*50L+50;now+=17){
                var rendered=timeline.sample(now);
                check(rendered.center().x==0,"An idle keepalive never moves the hovering hull");
                check(Math.abs(timeline.sampledServerTick()-Math.max(0,(now-100)/50D))<1E-9,
                        "One hundred idle ticks retain the fixed 100ms interpolation buffer without cursor starvation");
            }
        }
        check(timeline.latestSequence()==50 && timeline.latestServerTick()==100,
                "Idle timing advances independently of the motion sequence");
        check(!timeline.push(pose(100,0),51,100,5036),"A higher sequence cannot overwrite a stale equal-tick keepalive");
        for(int tick=101;tick<=120;tick++){
            double x=(tick-100)*.25;
            check(timeline.push(pose(x,0),tick-50,tick,tick*50L),"Movement resumes immediately after the idle sequence");
            for(long now=tick*50L;now<tick*50L+50;now+=17){
                var rendered=timeline.sample(now);
                double expected=Math.max(0,(now-100)/50D-100)*.25;
                check(Math.abs(rendered.center().x-expected)<1E-6,
                        "Restarted movement appears after only the normal buffer, without an accumulated idle delay");
            }
        }
    }

    private static void verifyDroppedFrame() {
        var timeline = new CollectorShipTimeline();
        var feet = new CollectorShipFootsteps();
        long nextTick = 0;
        double maximumDisplayedHeight = 0;
        for (long now : new long[]{0, 50, 100, 150, 200, 250, 300, 350, 400, 800, 850, 900, 950}) {
            for (; nextTick <= now / 50; nextTick++) {
                timeline.push(pose(nextTick * .1, 0), nextTick, nextTick, now);
                if ((nextTick & 1) != 0) continue;
                double height = switch ((int) nextTick) {
                    case 8 -> .75;
                    case 10 -> 1.25;
                    case 12 -> 1.10;
                    case 14 -> .79;
                    default -> 0;
                };
                feet.accept(nextTick, now, new Vec3(0, height, 0), height == 0);
            }
            double previous = timeline.sampledServerTick();
            timeline.sample(now);
            double cursor = timeline.sampledServerTick();
            if (now == 800) check(cursor - previous <= 2, "Resuming after 400 ms replays the missed takeoff");
            maximumDisplayedHeight = Math.max(maximumDisplayedHeight, feet.at(cursor).y);
        }
        check(feet.at(10).y == 1.25 && maximumDisplayedHeight >= 1.2,
                "A real received jump reaches its crest despite a dropped client frame");
    }

    private static void verifyRecovery() {
        var timeline = new CollectorShipTimeline();
        timeline.push(pose(0, 0), 0, 0, 0);
        timeline.sample(0);
        long now = 0;
        for (long tick = 1; tick <= 200; tick++) {
            now = tick * 50;
            timeline.push(pose(tick * .1, 0), tick, tick, now);
            if (tick % 4 == 0) timeline.sample(now);
        }
        check(timeline.sampledServerTick() == 198, "Sustained low frame rate does not accumulate additional lag");
        for (long tick = 201; tick <= 400; tick++) {
            now = tick * 50;
            timeline.push(pose(tick * .1, 0), tick, tick, now);
        }
        timeline.sample(now);
        check(timeline.sampledServerTick() == 398, "Revealing a hidden client discards stale history and rejoins with the normal delay");

        var otherWorld = new CollectorShipTimeline();
        var boardingPose = pose(200, 90);
        otherWorld.push(boardingPose, 1, 6, now);
        check(otherWorld.sample(now).equals(boardingPose) && otherWorld.sampledServerTick() == 6,
                "A hull received after changing levels begins at the current boarding snapshot");
    }

    private static CollectorShipPose pose(double x,float yaw){return new CollectorShipPose(new Vec3(x,90,0),yaw,0,0,0);}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
