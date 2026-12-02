package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyOrbitCamera;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.LoggerFactory;
import java.lang.reflect.Method;
import java.util.function.Consumer;

/** Local native motion, rendered flight on an independent peer, and free orbit on the real camera. */
final class AirMovementLanTest {
    private static final String GUEST = "AirObserver";
    private static final Method OF = method("of", AbstractClientPlayer.class);
    private static final Method FALL = method("falling", float.class);
    private static final Method BALANCE = method("balance", float.class);
    private static final Method LAND = method("landing", float.class);

    private static Method method(String name, Class<?> type) {
        try {
            var m = Class.forName("com.mdk.cosmetic.client.eyes.BodyMotionState").getDeclaredMethod(name, type);
            m.setAccessible(true);
            return m;
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    static boolean run(LegacyClientContext c) {
        return LanClientFixture.runIfRequested(c, "MDK_AIR_MOVEMENT_LAN", "expressionsClient", "air-movement-lan", GUEST,
                server -> {}, AirMovementLanTest::host, AirMovementLanTest::guest);
    }

    private static float sample(AbstractClientPlayer p, Method m) {
        try { return (float)m.invoke(OF.invoke(null, p), .9f); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static void check(boolean truth, String text) { if (!truth) throw new AssertionError(text); }

    private static void host(LegacyClientContext c, LegacyClientContext.Server server, LanClientFixture f) {
        f.await(c, "second player joined", 240, mc -> mc.getConnection().getPlayerInfo(GUEST) != null);
        server.runOnServer(s -> {
            for (var pos : BlockPos.betweenClosed(-4, 99, -8, 4, 99, 25))
                IndustryClientTest.set(s.overworld(), pos, Blocks.POLISHED_DEEPSLATE);
            for (int z = 0; z <= 11; z++) for (int x = -1; x <= 1; x++) {
                int height = 103 - z / 4;
                for (int y=100; y<=height; y++) IndustryClientTest.set(s.overworld(),new BlockPos(x,y,z),Blocks.STONE);
            }
            var peer = s.getPlayerList().getPlayerByName(GUEST);
            peer.connection.teleport(.5,100,-6.5,0,-16);
            var owner=s.getPlayerList().getPlayers().stream().filter(p->p!=peer).findFirst().orElseThrow();
            var helpers = new net.minecraft.nbt.CompoundTag();
            for (String branch : com.mdk.cosmetic.CollectorHelpers.BRANCHES) helpers.putInt(branch, 1);
            owner.getPersistentData().put("MDKHelpers", helpers);
            com.mdk.cosmetic.CollectorHelpers.sync(owner);
            owner.setGameMode(GameType.SURVIVAL);
            owner.connection.teleport(.5,104,1.5,0,0);
        });
        f.await(c,"standing at stair head",mc->mc.player.onGround() && Math.abs(mc.player.getY()-104)<.02);
        c.runOnClient(mc->{mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true);});
        float maxBalance=0, maxShortFall=0;
        boolean shortStepPhoto=false;
        for(int i=0;i<170;i++) {
            float[] frame=c.computeOnClient(mc->new float[]{(float)mc.player.getZ(),sample(mc.player,BALANCE),sample(mc.player,FALL)});
            if(frame[0]>10.5) break;
            if (!shortStepPhoto && frame[1]>.4f) {
                c.runOnClient(mc->{mc.options.hideGui=true;mc.getToasts().clear();});
                c.takeScreenshot("body-running-step");
                shortStepPhoto=true;
            }
            maxBalance=Math.max(maxBalance,frame[1]); maxShortFall=Math.max(maxShortFall,frame[2]); c.waitTick();
        }
        c.runOnClient(mc->{mc.options.keyUp.setDown(false);mc.options.keySprint.setDown(false);});
        check(c.computeOnClient(mc->mc.player.getZ()>10.5) && maxBalance>.2f && maxShortFall==0, "descending stairs must keep a balanced stride: balance="+maxBalance+" fall="+maxShortFall);
        // A regular sprint jump also stays below the high-drop threshold.
        f.await(c,"footing before a two-block descent",mc->mc.player.onGround());
        runningJump(c, f, "descending ledge");
        server.runOnServer(s->s.getPlayerList().getPlayerByName(f.read("host")).connection.teleport(-2.5,100,1.5,0,0));
        f.await(c,"footing on flat runway",mc->mc.player.onGround() && Math.abs(mc.player.getY()-100)<.05 && mc.player.getX()<-2);
        c.waitTicks(8);
        runningJump(c,f,"flat runway");
        c.runOnClient(AirCapeCheck::run);
        server.runOnServer(s->s.getPlayerList().getPlayerByName(f.read("host")).connection.teleport(.5,117,16.5,0,0));
        f.await(c,"high descent opens arms",mc -> !mc.player.onGround() && sample(mc.player,FALL)>.85f);
        c.runOnClient(mc->{mc.options.hideGui=true;mc.getToasts().clear();});
        c.takeScreenshot("body-high-fall");
        f.await(c,"soft touchdown",mc -> mc.player.onGround() && sample(mc.player,LAND)>.15f);
        server.runOnServer(s->{
            var p=s.getPlayerList().getPlayerByName(f.read("host"));
            p.setHealth(p.getMaxHealth()); p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying=true;p.onUpdateAbilities();
            p.connection.teleport(.5,104,-1.5,180,0);
        });
        f.await(c,"lotus flight",mc->BodyClient.lotus(mc.player,1)>.98f);
        c.takeScreenshot("body-lotus-local");
        f.await(c,"observer rendered folded legs and both elbows",mc->f.has("lotus-seen"));
        OrbitFacingLanCheck.host(c,server,f);
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_AIR_CAMERA_LAN_OK stairs balance={} deepFall={} high descent and touchdown, peer lotus, neck aim and keyboard steering",maxBalance,maxShortFall);
    }

    private static void runningJump(LegacyClientContext c, LanClientFixture f, String label) {
        c.runOnClient(mc->{mc.options.keyUp.setDown(true);mc.options.keySprint.setDown(true);mc.options.keyJump.setDown(true);});
        f.await(c,"jump in progress",mc->!mc.player.onGround() && sample(mc.player,BALANCE)>.1);
        c.runOnClient(mc->mc.options.keyJump.setDown(false));
        boolean landed = false;
        float maxKnee = 0;
        for (int i=0; i<30; i++) {
            if (c.computeOnClient(mc -> mc.player.onGround())) { landed = true; break; }
            check(c.computeOnClient(mc->sample(mc.player,FALL))==0, label+" entered deep fall");
            float knee = c.computeOnClient(mc -> {
                var actor = mc.player;
                var renderer=(net.minecraft.client.renderer.entity.player.PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(actor);
                var model=renderer.getModel();
                model.setupAnim(actor,actor.walkAnimation.position(.5f),actor.walkAnimation.speed(.5f),actor.tickCount+.5f,0,0);
                return Math.max(com.mdk.cosmetic.client.eyes.BodyRig.bend(model.leftLeg),com.mdk.cosmetic.client.eyes.BodyRig.bend(model.rightLeg));
            });
            maxKnee = Math.max(maxKnee,knee);
            c.waitTick();
        }
        c.runOnClient(mc->{mc.options.keyUp.setDown(false);mc.options.keySprint.setDown(false);});
        check(landed && maxKnee > .2f,label+" landed with bent knees: "+maxKnee);
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_AIR_RUNNING_JUMP_OK {} knee={}",label,maxKnee);
    }

    private static void guest(LegacyClientContext c,LanClientFixture f) {
        f.await(c,"observer in world",90,mc->mc.player!=null && mc.level!=null);
        float[] last = new float[2];
        Consumer<RenderPlayerEvent.Post> capture = event -> {
            if (!(event.getEntity() instanceof net.minecraft.client.player.RemotePlayer actor) || BodyClient.lotus(actor,1)<.99f) return;
            var model=event.getRenderer().getModel();
            float knee=com.mdk.cosmetic.client.eyes.BodyRig.bend(model.leftLeg);
            float elbow=com.mdk.cosmetic.client.eyes.BodyRig.bend(model.rightArm);
            if(knee>1.7 && elbow<-.8) {last[0]=knee;last[1]=elbow;}
        };
        c.runOnClient(mc->{mc.options.hideGui=true;mc.getToasts().clear();NeoForge.EVENT_BUS.addListener(capture);});
        try {
            f.await(c,"rendered other player lotus",120,mc->last[0]>1.7f);
            c.takeScreenshot("body-lotus-observer");
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_AIR_LOTUS_REMOTE_OK knee={} elbow={}",last[0],last[1]);
            f.signal("lotus-seen");
            OrbitFacingLanCheck.guest(c,f);
            f.await(c,"host complete",mc->f.has("finished"));
        } finally {c.runOnClient(mc->NeoForge.EVENT_BUS.unregister(capture));}
    }
}
