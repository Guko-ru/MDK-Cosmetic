package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.combat.DualCombat;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.LoggerFactory;

/** Input from the real client, then exact server tick intervals for equal-strength damage and area calibration. */
final class DualImpactLanTest {
    private static final double X=32.5, Y=160, Z=32.5;
    private static final BlockPos WALL=BlockPos.containing(X-1.6,Y,Z);
    private final MinecraftServer server;
    private final ServerPlayer owner, peer;
    private final boolean originalPvp;
    private final Husk direct, back, side, outside, behindWall, aligned, raised;
    private float baseline, peerHealth, directBefore;
    private boolean absorb;
    private int absorbed;

    private DualImpactLanTest(MinecraftServer s) {
        server=s;
        peer=s.getPlayerList().getPlayerByName("DualGuest");
        owner=s.getPlayerList().getPlayers().stream().filter(p->p!=peer).findFirst().orElseThrow();
        originalPvp=s.isPvpAllowed();
        for(int x=-5;x<=6;x++)for(int z=-5;z<=8;z++)s.overworld().setBlockAndUpdate(BlockPos.containing(X+x,Y-1,Z+z),Blocks.STONE.defaultBlockState());
        owner.setGameMode(GameType.SURVIVAL);peer.setGameMode(GameType.SURVIVAL);
        owner.teleportTo(s.overworld(),X,Y,Z,0,4);
        peer.teleportTo(s.overworld(),X+1.65,Y,Z-1.55,0,0);
        owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_SWORD));
        owner.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        direct=target(0,0,5.1);
        back=target(0,0,-2.15);side=target(2.9,0,0);outside=target(-3.75,0,-1.25);
        behindWall=target(-2.9,0,0);aligned=target(.78,0,2.5);raised=target(-.76,1.4,3.65);
        for(int h=0;h<=2;h++)s.overworld().setBlockAndUpdate(WALL.above(h),Blocks.STONE.defaultBlockState());
        s.setPvpAllowed(false);peerHealth=peer.getHealth();
    }

    static void run(LegacyClientContext ctx,LegacyClientContext.Server server,LanClientFixture f) {
        var originalView=ctx.computeOnClient(mc->com.mdk.cosmetic.client.eyes.BodyClient.view());
        check(!com.mdk.cosmetic.client.eyes.BodyClient.View.DEFAULT.comboHints(),"HUD enabled by default");
        ctx.runOnClient(mc->{
            if(originalView.comboHints()) toggleHud(mc);
            check(!com.mdk.cosmetic.client.eyes.BodyClient.view().comboHints(),"editor failed to disable HUD");
            toggleHud(mc);
            check(com.mdk.cosmetic.client.eyes.BodyClient.view().comboHints(),"editor failed to enable HUD");
        });
        DualImpactLanTest[] ref={null};
        server.runOnServer(s->ref[0]=new DualImpactLanTest(s));
        var scene=ref[0];
        try {
            f.await(ctx,"single sword and aim at extended target",mc->mc.player.distanceToSqr(X,Y,Z)<.02 && mc.player.getOffhandItem().isEmpty());
            ctx.runOnClient(mc->{mc.player.setYRot(0);mc.player.setXRot(4);});
            ctx.waitTicks(30);
            DualCombatLanTest.click(ctx,false);
            ctx.waitTicks(12);
            server.runOnServer(s->{
                check(scene.direct.getHealth()==100,"single weapon gained reach");
                scene.owner.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.DIAMOND_AXE));
            });
            f.await(ctx,"extended crosshair for native right mouse input",mc->DualCombat.equipped(mc.player) && DualCombat.pick(mc.player,1)!=null
                    && DualCombat.pick(mc.player,1).getEntity().getId()==scene.direct.getId());
            ctx.waitTicks(20);
            DualCombatLanTest.click(ctx,true);
            ctx.waitTicks(13);
            ctx.runOnClient(mc->{
                try {
                    var id=com.mdk.cosmetic.client.eyes.DualCombatClient.class.getDeclaredField("hudOwner");
                    id.setAccessible(true);check(id.get(null)==mc.player,"enabled HUD did not receive final input");
                }catch(ReflectiveOperationException t){throw new AssertionError(t);}
            });
            ctx.takeScreenshot("dual32-hints");
            server.runOnServer(s->{
                float left=scene.direct.getHealth();
                int wear=scene.owner.getOffhandItem().getDamageValue();
                check(left<94 && wear==2,"native +3 RMB health="+left+" axe wear="+wear);
                var blocker=BlockPos.containing(X,Y+1,Z+1.5);
                s.overworld().setBlockAndUpdate(blocker,Blocks.STONE.defaultBlockState());
                check(DualCombat.attack(scene.owner,new DualCombat.Input(true,scene.direct.getId()))==null,"fabricated target through wall");
                s.overworld().setBlockAndUpdate(blocker,Blocks.AIR.defaultBlockState());
                var far=scene.target(0,0,8);
                check(DualCombat.attack(scene.owner,new DualCombat.Input(false,far.getId()))==null,"fabricated target out of range");
                far.discard();
            });
            var chest=BlockPos.containing(X,Y,Z+2.5);
            server.runOnServer(s->s.overworld().setBlockAndUpdate(chest,Blocks.CHEST.defaultBlockState()));
            ctx.runOnClient(mc->{mc.player.setYRot(0);mc.player.setXRot(25);});
            f.await(ctx,"chest under ordinary crosshair",mc->{
                mc.gameRenderer.pick(1);
                return mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult h && h.getBlockPos().equals(chest);
            });
            DualCombatLanTest.click(ctx,true);
            f.await(ctx,"ordinary chest menu with both weapons equipped",mc->mc.screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen);
            ctx.runOnClient(mc->{mc.screen.onClose();mc.player.setYRot(0);mc.player.setXRot(4);});
            server.runOnServer(s->s.overworld().setBlockAndUpdate(chest,Blocks.AIR.defaultBlockState()));
            var done=new AtomicBoolean();
            var error=new AtomicReference<Throwable>();
            int[] age={0};
            Consumer<ServerTickEvent.Post> steps=e->{
                if(e.getServer()!=scene.server||done.get())return;
                try {scene.step(age[0]++);if(age[0]>381)done.set(true);}
                catch(Throwable t){error.set(t);done.set(true);}
            };
            Consumer<net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent> protection=e->{
                if(scene.absorb && e.getEntity()==scene.direct && e.getSource().getDirectEntity()==scene.owner) {
                    scene.absorbed++; e.setAmount(0);
                }
            };
            server.runOnServer(s->{
                NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,protection);
                NeoForge.EVENT_BUS.addListener(steps);
            });
            try {f.await(ctx,"authoritative reach, damage, LOS and both slash volumes",75,mc->done.get());}
            finally {server.runOnServer(s->{NeoForge.EVENT_BUS.unregister(steps);NeoForge.EVENT_BUS.unregister(protection);});}
            if(error.get()!=null)throw new AssertionError("impact measurements",error.get());
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_DUAL_IMPACT_OK survival single=out-of-range dual=5.1 nativeRMB=true chestMenu=true baseline={} finisher={} circleSideBack=true verticalRaisedAligned=true wall=false outside=false pvpOff=false teammate=false pvpOn=true zeroDamageProtection=true",
                    scene.baseline,scene.baseline+2);
        } finally {
            server.runOnServer(s->s.setPvpAllowed(scene.originalPvp));
            ctx.runOnClient(mc->{if(com.mdk.cosmetic.client.eyes.BodyClient.view().comboHints()!=originalView.comboHints())toggleHud(mc);});
        }
    }

    private static void toggleHud(net.minecraft.client.Minecraft mc) {
        try {
            var cls=Class.forName("com.mdk.cosmetic.client.eyes.BodyEditorOverlay");
            var constructor=cls.getDeclaredConstructor(Runnable.class,Runnable.class);
            constructor.setAccessible(true);
            var editor=constructor.newInstance((Runnable)()->{},(Runnable)()->{});
            var open=cls.getDeclaredMethod("open",net.minecraft.client.player.AbstractClientPlayer.class);
            var click=cls.getDeclaredMethod("click",double.class,double.class,int.class,int.class,int.class);
            var close=cls.getDeclaredMethod("close");
            open.setAccessible(true);click.setAccessible(true);close.setAccessible(true);
            open.invoke(editor,mc.player);
            try {
                click.invoke(editor,408d,52d,0,474,280);
                click.invoke(editor,286d,226d,0,474,280);
                click.invoke(editor,393d,256d,0,474,280);
            } finally {close.invoke(editor);}
        }catch(ReflectiveOperationException t){throw new AssertionError(t);}
    }

    private Husk target(double x,double y,double z) {
        var e=EntityType.HUSK.create(server.overworld());
        e.setNoAi(true);e.setNoGravity(true);e.setSilent(true);e.setPersistenceRequired();e.setBaby(false);
        e.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);e.setHealth(100);
        e.getAttribute(Attributes.ARMOR).setBaseValue(0);e.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        e.moveTo(X+x,Y+y,Z+z,180,0);server.overworld().addFreshEntity(e);
        return e;
    }

    private void step(int t) {
        switch(t) {
            case 35 -> {
                float before=direct.getHealth();
                check(DualCombat.attack(owner,new DualCombat.Input(false,direct.getId()))==DualCombat.Move.CUT,"baseline sequence");
                baseline=before-direct.getHealth();check(baseline>0,"baseline missed");
            }
            case 72,90,202,220,270,288 -> air(false);
            case 108 -> {
                directBefore=direct.getHealth();
                check(DualCombat.attack(owner,new DualCombat.Input(false,direct.getId()))==DualCombat.Move.WHEEL,"circle finale");
                check(Math.abs(directBefore-direct.getHealth()-baseline-2)<.01,"circle bonus "+(directBefore-direct.getHealth())+"/"+baseline);
                check(back.getHealth()<100 && side.getHealth()<100,"circle missed side or back");
                check(behindWall.getHealth()==100 && outside.getHealth()==100,"circle wall target HP="+behindWall.getHealth()+" outer target HP="+outside.getHealth());
                check(peer.getHealth()==peerHealth,"PvP off still hurt the second player");
                for(var e:java.util.List.of(back,side,aligned,raised))e.setHealth(100);
            }
            case 146,164 -> air(true);
            case 182 -> {
                directBefore=direct.getHealth();
                check(DualCombat.attack(owner,new DualCombat.Input(false,direct.getId()))==DualCombat.Move.HAMMER,"vertical finale");
                check(Math.abs(directBefore-direct.getHealth()-baseline-2)<.01,"vertical bonus");
                check(aligned.getHealth()<100 && raised.getHealth()<100,"vertical missed aligned/raised");
                check(back.getHealth()==100 && side.getHealth()==100 && behindWall.getHealth()==100 && outside.getHealth()==100,"vertical escaped plane");
                server.setPvpAllowed(true);
                var team=server.getScoreboard().addPlayerTeam("dual_team");
                team.setAllowFriendlyFire(false);
                server.getScoreboard().addPlayerToTeam(owner.getScoreboardName(),team);
                server.getScoreboard().addPlayerToTeam(peer.getScoreboardName(),team);
            }
            case 238 -> {
                check(DualCombat.attack(owner,new DualCombat.Input(false,-1))==DualCombat.Move.WHEEL,"unfocused circle");
                check(peer.getHealth()==peerHealth,"friendly-fire protection ignored");
                server.getScoreboard().removePlayerTeam(server.getScoreboard().getPlayerTeam("dual_team"));
            }
            case 306 -> {
                check(DualCombat.attack(owner,new DualCombat.Input(false,-1))==DualCombat.Move.WHEEL,"unfocused PvP circle");
                check(peer.getHealth()<peerHealth,"PvP enabled circle failed");
                check(behindWall.getHealth()==100 && outside.getHealth()==100,"area without primary escaped");
            }
            case 344,362 -> air(true);
            case 380 -> {
                absorb=true;
                float health=direct.getHealth();
                check(DualCombat.attack(owner,new DualCombat.Input(false,direct.getId()))==DualCombat.Move.HAMMER,"protected final swing");
                check(absorbed==1 && direct.getHealth()==health,"finisher revived damage absorbed by a mod");
            }
        }
    }

    private void air(boolean off) {
        check(DualCombat.attack(owner,new DualCombat.Input(off,-1))!=null,"server rejected preparatory attack");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}

