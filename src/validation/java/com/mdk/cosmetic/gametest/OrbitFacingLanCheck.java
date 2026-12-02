package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.client.eyes.BodyOrbitCamera;
import com.mdk.cosmetic.client.eyes.OrbitCrosshair;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.slf4j.LoggerFactory;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicReference;

final class OrbitFacingLanCheck {
    private static final BlockPos BARREL = new BlockPos(3,102,20);
    private static final Vec3 HOME = new Vec3(.5,100,17.5);
    private static final float TOLERANCE = 2;

    private static boolean near(float angle, float goal) {return Math.abs(Mth.wrapDegrees(angle-goal)) < TOLERANCE;}

    static void host(LegacyClientContext ctx, LegacyClientContext.Server server, LanClientFixture f) {
        ctx.runOnClient(mc->{mc.options.setCameraType(CameraType.FIRST_PERSON); mc.options.hideGui=false;mc.gui.getChat().clearMessages(true);});
        ctx.waitTicks(3);
        server.runOnServer(s->{
            var player=s.getPlayerList().getPlayerByName(f.read("host"));
            for (var pos : BlockPos.betweenClosed(-3,99,13,8,99,24)) IndustryClientTest.set(s.overworld(),pos,Blocks.POLISHED_DEEPSLATE);
            player.getAbilities().flying=false;
            player.onUpdateAbilities();
            player.getPersistentData().remove("MDKHelpers");
            com.mdk.cosmetic.CollectorHelpers.sync(player);
            player.connection.teleport(HOME.x,HOME.y,HOME.z,0,0);
            IndustryClientTest.set(s.overworld(),BARREL.below(2),Blocks.POLISHED_BLACKSTONE_BRICKS);
            IndustryClientTest.set(s.overworld(),BARREL.below(),Blocks.POLISHED_BLACKSTONE_BRICKS);
            IndustryClientTest.set(s.overworld(),BARREL,Blocks.BARREL);
            var peer=s.getPlayerList().getPlayers().stream().filter(p->p!=player).findFirst().orElseThrow();
            peer.connection.teleport(-2.5,100,21.5,-140,4);
        });
        f.await(ctx,"new surface and position for orbit test",mc->mc.player.position().distanceTo(HOME)<.05
                && mc.player.onGround() && mc.level.getBlockState(BARREL).is(Blocks.BARREL));
        ctx.runOnClient(mc->mc.options.keyUp.setDown(true));
        f.await(ctx,"walking south establishes a south-facing torso",mc->mc.player.getZ()>HOME.z+.15&&near(mc.player.yBodyRot,0));
        ctx.runOnClient(mc->mc.options.keyUp.setDown(false));
        ctx.waitTicks(10);
        ctx.runOnClient(mc->mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        ctx.waitTicks(2);
        f.signal("neck-forward");
        f.await(ctx,"observer captured forward reference",mc->f.has("neck-forward-seen"));
        turn(ctx,134,17);
        f.await(ctx,"right neck limit and real camera beyond it",mc->near(mc.player.yBodyRot,0)
                && near(mc.player.getYRot(),80) && near(mc.player.getXRot(),17) && near(mc.gameRenderer.getMainCamera().getYRot(),134));
        f.signal("neck-right");
        f.await(ctx,"observer saw actual rotated head and fixed torso",mc->f.has("neck-rendered"));
        server.runOnServer(s->s.getPlayerList().getPlayers().stream().filter(p->!p.getScoreboardName().equals(f.read("host")))
                .findFirst().orElseThrow().connection.teleport(-2.5,100,24.5,-156,3));
        float[] authoritative=new float[3];
        server.runOnServer(s->{var player=s.getPlayerList().getPlayerByName(f.read("host"));
            authoritative[0]=player.getYRot();authoritative[1]=player.getXRot();authoritative[2]=player.yBodyRot;});
        if (!near(authoritative[0],80)||!near(authoritative[1],17)||!near(authoritative[2],0))
            throw new AssertionError("Bad server aim "+java.util.Arrays.toString(authoritative));
        ctx.takeScreenshot("body-orbit-side");
        turn(ctx,-174,17);
        ctx.waitTicks(2);
        ctx.runOnClient(mc->{if (!near(mc.player.getYRot(),80)) throw new AssertionError("Neck snapped at rear camera seam");});
        turn(ctx,-125,-11);
        f.await(ctx,"left neck limit",mc->near(mc.player.yBodyRot,0)&&near(mc.player.getYRot(),-80)&&near(mc.player.getXRot(),-11));
        Vec3 look = Vec3.atCenterOf(BARREL).subtract(ctx.computeOnClient(mc->mc.player.getEyePosition()));
        turn(ctx,(float)Math.toDegrees(Math.atan2(-look.x,look.z)),(float)-Math.toDegrees(Math.atan2(look.y,look.horizontalDistance())));
        f.await(ctx,"vanilla pick finds the barrel off the body's forward axis",mc->{
            mc.gameRenderer.pick(1);
            return mc.hitResult instanceof BlockHitResult hit&&hit.getBlockPos().equals(BARREL)&&near(mc.player.yBodyRot,0);
        });
        ctx.waitTicks(4);
        ctx.takeScreenshot("orbit-aim-barrel");
        ctx.runOnClient(mc->KeyMapping.click(mc.options.keyUse.getKey()));
        f.await(ctx,"right click opened that barrel on the server",mc->mc.player.containerMenu instanceof ChestMenu);
        ctx.runOnClient(mc->mc.player.closeContainer());
        crosshair(ctx, f);
        actionRays(ctx,server,f);
        turn(ctx,0,0);
        walk(ctx,f,mc->mc.options.keyLeft,-90);
        walk(ctx,f,mc->mc.options.keyRight,90);
        walk(ctx,f,mc->mc.options.keyDown,180);
        turn(ctx,-90,0);
        walk(ctx,f,mc->mc.options.keyUp,-90);
        ctx.runOnClient(mc->mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        ctx.waitTicks(5);
        ctx.runOnClient(mc->{
            if(!near(mc.player.yBodyRot,-90)||!near(mc.gameRenderer.getMainCamera().getYRot(),90)) throw new AssertionError("F5 front turned the torso");
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        });
        ctx.waitTicks(3);
        ctx.runOnClient(mc->{
            float old=mc.player.getYRot();
            if (BodyOrbitCamera.turn(mc.player,180,0)) throw new AssertionError("Orbit intercepted ordinary first-person input");
            mc.player.turn(180,0);
            if (!near(mc.player.getYRot(),old+27)) throw new AssertionError("Normal first-person look not restored");
        });
        f.signal("neck-finished");
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ORBIT_AIM_LAN_OK server yaw={} pitch={} torso={}; both neck limits, off-axis barrel, movement and F5",authoritative[0],authoritative[1],authoritative[2]);
    }

    private static void walk(LegacyClientContext ctx,LanClientFixture f,
                             java.util.function.Function<net.minecraft.client.Minecraft,KeyMapping> key,float expectedYaw) {
        Vec3 start=ctx.computeOnClient(mc->mc.player.position());
        Vec3 direction=Vec3.directionFromRotation(0,expectedYaw);
        ctx.runOnClient(mc->key.apply(mc).setDown(true));
        try {
            f.await(ctx,"keyboard steers body and movement to "+expectedYaw,mc->near(mc.player.yBodyRot,expectedYaw)
                    && mc.player.position().subtract(start).dot(direction)>.45);
        } finally {ctx.runOnClient(mc->key.apply(mc).setDown(false));}
        ctx.waitTicks(8);
    }

    private record ReticleFrame(boolean barrel, float x, float y, double depth, float aimError) {}

    private static void crosshair(LegacyClientContext ctx, LanClientFixture f) {
        float center = ctx.computeOnClient(mc -> BodyOrbitCamera.yaw());
        float pitch = ctx.computeOnClient(mc -> BodyOrbitCamera.pitch());
        turn(ctx,center - 12,pitch);
        ctx.runOnClient(mc -> mc.options.hideGui = true);
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> mc.options.hideGui = false);
        ctx.waitTicks(5);
        var frames = new ArrayList<ReticleFrame>();
        Field x = reticleField("x"), y = reticleField("y"), depth = reticleField("inverseDepth");
        Field visible = reticleField("visible");
        int[] rendered = {0};
        Consumer<RenderFrameEvent.Pre> sweep = event -> {
            if (rendered[0] >= 70) return;
            // Traverse both barrel edges before returning to its centre.
            int frame = rendered[0];
            float offset = frame < 32 ? -12 + frame * .75f : Math.max(0, 12 - (frame - 32) * .75f);
            // Stress the real ordering in which a tick updates the head immediately before mouse look.
            BodyOrbitCamera.preparePick(Minecraft.getInstance().player);
            BodyOrbitCamera.turn(Minecraft.getInstance().player, Mth.wrapDegrees(center + offset - BodyOrbitCamera.yaw()) / .15, 0);
        };
        Consumer<RenderFrameEvent.Post> sample = event -> {
            if (rendered[0]++ >= 70) return;
            var mc = Minecraft.getInstance();
            var hit = mc.hitResult;
            boolean barrel = hit instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK && block.getBlockPos().equals(BARREL);
            try {
                if (visible.getBoolean(null)) frames.add(new ReticleFrame(barrel, x.getFloat(null), y.getFloat(null),
                        depth.getDouble(null), Math.abs(Mth.wrapDegrees(BodyOrbitCamera.yaw() - mc.player.getYRot()))));
            } catch (IllegalAccessException exception) {
                throw new AssertionError(exception);
            }
        };
        ctx.runOnClient(mc -> {
            NeoForge.EVENT_BUS.addListener(sweep);
            NeoForge.EVENT_BUS.addListener(sample);
        });
        try {
            f.await(ctx, "actual render frames for the third-person reticle", mc -> rendered[0] >= 70);
        } finally {
            ctx.runOnClient(mc -> {
                NeoForge.EVENT_BUS.unregister(sweep);
                NeoForge.EVENT_BUS.unregister(sample);
            });
        }
        int transitions = 0;
        double maxStep = 0, maxDepthStep = 0, maxAimError = 0;
        for (int i = 1; i <= 48 && i < frames.size(); i++) {
            ReticleFrame before = frames.get(i - 1), next = frames.get(i);
            maxStep = Math.max(maxStep, Math.hypot(next.x() - before.x(), next.y() - before.y()));
            maxDepthStep = Math.max(maxDepthStep, Math.abs(next.depth() - before.depth()));
            maxAimError = Math.max(maxAimError, next.aimError());
            if (before.barrel() != next.barrel()) transitions++;
        }
        if (frames.size() != 70 || transitions < 2 || maxDepthStep > .00001 || maxAimError > .003 || maxStep > 1.0) {
            throw new AssertionError("Reticle sweep: frames=" + frames.size() + ", transitions=" + transitions
                    + ", max depth step=" + maxDepthStep + ", max step=" + maxStep + ", max neck angle error=" + maxAimError);
        }
        f.await(ctx, "reticle at the physical barrel hit point once the pan stops", mc -> {
            if (!(mc.hitResult instanceof BlockHitResult block) || !block.getBlockPos().equals(BARREL)) return false;
            try {return Math.abs(1 / depth.getDouble(null) - block.getLocation().distanceTo(mc.player.getEyePosition())) < .025;}
            catch (IllegalAccessException inaccessible) {throw new AssertionError(inaccessible);}
        });
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ORBIT_RETICLE_OK frames={} targetTransitions={} maxGuiPixelStep={} maxDepthStep={} maxNeckError={} settledDistanceError<0.025",
                frames.size(), transitions, maxStep, maxDepthStep, maxAimError);
    }

    private static Field reticleField(String name) {
        try {
            Field field = OrbitCrosshair.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static void actionRays(LegacyClientContext ctx, LegacyClientContext.Server server,LanClientFixture f) {
        String host=f.read("host");
        var flight=new AtomicReference<Vec3>();
        Consumer<EntityJoinLevelEvent> projectile=event->{
            if (!event.getLevel().isClientSide && event.getEntity() instanceof Snowball snow && snow.getOwner()!=null
                    && snow.getOwner().getScoreboardName().equals(host)) flight.set(snow.getDeltaMovement().normalize());
        };
        server.runOnServer(s->{
            NeoForge.EVENT_BUS.addListener(projectile);
            var player=s.getPlayerList().getPlayerByName(host);
            player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.SNOWBALL,4));
        });
        try {
            turn(ctx,120,-18);
            f.await(ctx,"held projectile and clamped firing angle",mc->mc.player.getMainHandItem().is(Items.SNOWBALL)&&near(mc.player.getYRot(),80));
            ctx.runOnClient(mc->KeyMapping.click(mc.options.keyUse.getKey()));
            f.await(ctx,"server spawned a real projectile",mc->flight.get()!=null);
            double dot=flight.get().dot(Vec3.directionFromRotation(-18,80));
            if (dot<.99) throw new AssertionError("Snowball did not follow clamped aim: "+flight.get());
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ORBIT_PROJECTILE directionDot={}",dot);
        } finally {server.runOnServer(s->NeoForge.EVENT_BUS.unregister(projectile));}

        int[] target={-1};
        server.runOnServer(s->{
            var player=s.getPlayerList().getPlayerByName(host);
            var cow=EntityType.COW.create(player.serverLevel());
            cow.setNoAi(true);
            cow.setPos(player.position().add(Vec3.directionFromRotation(0,75).scale(2.5)));
            player.serverLevel().addFreshEntity(cow);
            target[0]=cow.getId();
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_SWORD));
            player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.IRON_SWORD));
        });
        turn(ctx,75,13);
        f.await(ctx,"off-hand blade picks the target on the neck's ray",mc->{
            var hit=com.mdk.cosmetic.combat.DualCombat.pick(mc.player,1);
            return mc.player.getOffhandItem().is(Items.IRON_SWORD) && hit!=null && hit.getEntity().getId()==target[0];
        });
        ctx.runOnClient(mc->KeyMapping.click(mc.options.keyUse.getKey()));
        f.await(ctx,"server applied real off-hand damage at 75 degrees",mc->mc.level.getEntity(target[0]) instanceof Cow cow && cow.getHealth()<cow.getMaxHealth());
        server.runOnServer(s->{var cow=(Cow)s.overworld().getEntity(target[0]);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ORBIT_OFFHAND_DAMAGE amount={}",cow.getMaxHealth()-cow.getHealth());
            cow.discard();});
    }

    private static void turn(LegacyClientContext ctx,float yaw,float pitch) {
        ctx.runOnClient(mc->BodyOrbitCamera.turn(mc.player,Mth.wrapDegrees(yaw-BodyOrbitCamera.yaw())/.15,
                (pitch-BodyOrbitCamera.pitch())/.15));
    }

    static void guest(LegacyClientContext ctx,LanClientFixture f) {
        float[] pose={Float.NaN,Float.NaN};
        Consumer<RenderPlayerEvent.Post> rendered=event->{
            if (!(event.getEntity() instanceof RemotePlayer actor) || !near(actor.yBodyRot,0)) return;
            var head=event.getRenderer().getModel().head;
            if (near(head.yRot*Mth.RAD_TO_DEG,80)&&near(head.xRot*Mth.RAD_TO_DEG,17)) {
                pose[0]=head.yRot*Mth.RAD_TO_DEG;
                pose[1]=head.xRot*Mth.RAD_TO_DEG;
            }
        };
        ctx.runOnClient(mc->NeoForge.EVENT_BUS.addListener(rendered));
        try {
            f.await(ctx,"other player facing forward before motion",mc->f.has("neck-forward")&&mc.level.players().stream()
                    .anyMatch(actor->actor instanceof RemotePlayer&&near(actor.yBodyRot,0)&&near(actor.yHeadRot,0)));
            ctx.takeScreenshot("orbit-observer-forward");
            f.signal("neck-forward-seen");
            f.await(ctx,"observer rendered neck direction on a stationary body",mc->f.has("neck-right")&&Float.isFinite(pose[0]));
            ctx.takeScreenshot("orbit-observer-neck");
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ORBIT_HEAD_REMOTE meshYaw={} meshPitch={}",pose[0],pose[1]);
            f.signal("neck-rendered");
            f.await(ctx,"host finishes keyboard and ray tests",mc->f.has("neck-finished"));
        } finally {ctx.runOnClient(mc->NeoForge.EVENT_BUS.unregister(rendered));}
    }
}
