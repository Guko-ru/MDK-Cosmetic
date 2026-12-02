package com.mdk.cosmetic.client.eyes;

import com.mdk.cosmetic.client.ForgeGuiEvent;
import com.mdk.cosmetic.combat.DualCombat;
import com.mdk.cosmetic.eyes.BodyNetwork.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.client.event.InputEvent;
import com.mdk.cosmetic.platform.ForgePayloads;

@EventBusSubscriber(modid="mdkcosmetic",value=Dist.CLIENT)
public final class DualCombatClient {
    private static AbstractClientPlayer hudOwner;
    private static net.minecraft.network.chat.Component hudLine;
    private static int hudEnd;
    private DualCombatClient() {}

    public static boolean controlsAttack(Minecraft mc) {
        var actor = mc.player;
        return actor != null && mc.gui.screen() == null && !actor.isSpectator() && !actor.isUsingItem()
                && !(actor.getVehicle() instanceof com.mdk.cosmetic.CollectorShipSeat)
                && !(actor.getVehicle() instanceof com.mdk.cosmetic.CollectorCannonOperatorSeat)
                && DualCombat.equipped(actor) && mc.getConnection() != null
                && com.mdk.cosmetic.platform.ForgePayloads.available(mc.getConnection().getConnection(), DualCombat.Input.TYPE);
    }

    @SubscribeEvent(priority=Priority.LOWEST)
    public static boolean input(InputEvent.InteractionKeyMappingTriggered e) {
        boolean canceled = false;
        listener: {
            var mc=Minecraft.getInstance();
            var actor=mc.player;
            if ((!(e instanceof net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered.Attack) && !(e instanceof net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered.UseItem)) || e.getHand()!=InteractionHand.MAIN_HAND || !controlsAttack(mc)) break listener;
            if (mc.hitResult==null || (e instanceof net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered.UseItem) && actor.isShiftKeyDown() && mc.hitResult.getType()==HitResult.Type.ENTITY) break listener;
            if (mc.hitResult instanceof EntityHitResult h && !(h.getEntity() instanceof LivingEntity)) break listener;
            var hit=DualCombat.pick(actor,1);
            if (mc.hitResult.getType()==HitResult.Type.BLOCK && (hit==null
                    || actor.getEyePosition().distanceToSqr(mc.hitResult.getLocation())<=actor.getEyePosition().distanceToSqr(hit.getLocation()))) {
                hit = null;
            }
            if (hit!=null && !(hit.getEntity() instanceof LivingEntity)) {
                if (mc.hitResult.getType()!=HitResult.Type.BLOCK) break listener;
                hit = null;
            }
            int target=hit==null ? -1 : hit.getEntity().getId();
            canceled = true;
            e.setSwingHand(false);
            ForgePayloads.sendToServer(new DualCombat.Input((e instanceof net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered.UseItem),target));
        
        }
        return canceled;
    }

    public static void receive(DualCombat.Swing swing) {
        var mc=Minecraft.getInstance();
        if (mc.level==null || !(mc.level.getEntity(swing.actor()) instanceof AbstractClientPlayer p)) return;
        var hand=swing.secondary()?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
        // The ordinary swing also supplies the first-person hand animation with body effects disabled.
        p.swing(hand, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
        if (swing.move().finisher()) DualSlashEffects.add(p,swing.move(),swing.secondary(),swing.radiusRank(),swing.waves(),swing.flight());
        if (p==mc.player) p.resetAttackStrengthTicker();
        if (p == mc.player && BodyClient.view().comboHints() && swing.sequence() >= 2 && swing.sequence() < 16) {
            var line = net.minecraft.network.chat.Component.empty();
            for (int bit = Integer.highestOneBit(swing.sequence()) >> 1; bit != 0; bit >>= 1) {
                if (!line.getSiblings().isEmpty()) line.append(" · ");
                line.append(net.minecraft.network.chat.Component.translatable((swing.sequence() & bit) == 0
                        ? "hud.mdkcosmetic.dual.main" : "hud.mdkcosmetic.dual.second"));
            }
            if (swing.sequence() >= 8) {
                var clip=BodyMotionLibrary.get(BodyMotionLibrary.Group.COMBAT,"dual/"+swing.move().clip);
                line.append("  ").append(clip.title(mc.getLanguageManager().getSelected().startsWith("ru")));
            }
            hudOwner=p;
            hudLine=line;
            hudEnd=p.tickCount+26;
        }
        int flags=BodyClient.flags(p);
        if (Feature.BODY.in(flags) && Feature.COMBAT.in(flags)) BodyMotionState.dualStrike(p,swing.move(),hand);
    }

    @SubscribeEvent
    public static void hud(com.mdk.cosmetic.client.ForgeGuiEvent.Post event) {
        var mc=Minecraft.getInstance();
        if (hudOwner!=mc.player || hudOwner==null || hudOwner.tickCount>hudEnd || !DualCombat.equipped(hudOwner)) {
            hudOwner=null;
            hudLine=null;
            return;
        }
        if (mc.gui.hud.isHidden() || mc.gui.screen()!=null || !BodyClient.view().comboHints()) return;
        var g=event.getGuiGraphics();
        g.text(mc.font,hudLine,6,g.guiHeight()-mc.font.lineHeight-6,0xfff2ddbc,true);
    }

    @SubscribeEvent
    public static void leave(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) {
        DualSlashEffects.clear();
        hudOwner=null;
        hudLine=null;
    }

    public static float spin(AbstractClientPlayer p,float partial) {
        var action = circularAction(p, partial);
        if (action == null) return 0;
        float phase=BodyMotionState.ease((action.phase()-.08f)/.81f);
        return (action.mirrored()?-360:360)*phase;
    }

    private static BodyMotionState.Action circularAction(AbstractClientPlayer player, float partial) {
        int flags = BodyClient.flags(player);
        if (!DualCombat.equipped(player) || !Feature.COMBAT.in(flags) || !Feature.BODY.in(flags)) return null;
        var action = BodyMotionState.of(player).action(player, partial);
        if (action == null) return null;
        var id = action.clip().id();
        return id.equals("combat/dual/wheel") || id.equals("combat/dual/windmill") ? action : null;
    }
}
