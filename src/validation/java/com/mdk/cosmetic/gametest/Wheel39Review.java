package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.CollectorEquipmentKeys;
import com.mdk.cosmetic.client.CollectorRadial;
import com.mdk.cosmetic.client.CollectorStyleClient;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.network.PacketDistributor;

final class Wheel39Review {
    private static ServerPlayer caster(MinecraftServer server, LanClientFixture pair) {
        return server.getPlayerList().getPlayers().stream().filter(p -> !p.getScoreboardName().equals(pair.read("host"))).findFirst().orElseThrow();
    }
    static void host(LegacyClientContext ctx, LegacyClientContext.Server server, LanClientFixture pair) {
        Husk[] target = new Husk[1];
        server.runOnServer(game -> {
            var level = game.overworld();
            var p = caster(game,pair);
            var observer = game.getPlayerList().getPlayerByName(pair.read("host"));
            observer.setGameMode(GameType.CREATIVE);
            p.setGameMode(GameType.SURVIVAL);
            for (var pos : BlockPos.betweenClosed(191,93,190,201,93,201))
                level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            p.closeContainer(); observer.closeContainer();
            observer.teleportTo(level,196.5,94,199.5,java.util.Set.of(),180,8);
            p.teleportTo(level,196.5,94,194.5,java.util.Set.of(),0,0);
            var main = CollectorSwordProgress.create(2);
            var off = CollectorSwordProgress.create(2);
            PedestalSkills.setLevel(off,PedestalSkills.Skill.PUSH,1);
            PedestalSkills.setLevel(main,PedestalSkills.Skill.ECHO,1);
            p.setItemInHand(InteractionHand.MAIN_HAND,main);
            p.setItemInHand(InteractionHand.OFF_HAND,off);
            var chest = new ItemStack(CollectorArmorTiers.piece(4,EquipmentSlot.CHEST));
            var head = new ItemStack(CollectorArmorTiers.piece(4,EquipmentSlot.HEAD));
            PedestalSkills.setLevel(chest,PedestalSkills.Skill.TAUNT,100);
            PedestalSkills.setLevel(head,PedestalSkills.Skill.FEAR,100);
            p.setItemSlot(EquipmentSlot.CHEST,chest);
            p.setItemSlot(EquipmentSlot.HEAD,head);
            p.setHealth(p.getMaxHealth());
            var data = p.getPersistentData();
            for (var key : java.util.List.of("MDKFearCooldown","MDKTauntCooldown","MDKTauntUntil","MDKSwordCooldown2")) data.remove(key);
            var mob = EntityType.HUSK.create(level);
            mob.moveTo(196.5,94,196.5,0,0);
            mob.setNoAi(true); mob.setPersistenceRequired(); level.addFreshEntity(mob);
            mob.setTarget(p); p.invulnerableTime=0;
            p.hurt(level.damageSources().mobAttack(mob),4);
            check(mob.getPersistentData().hasUUID("MDKFrightened") && mob.getTarget()==null, "learned helmet must frighten an attacker");
            mob.setTarget(p);
            check(mob.getTarget()==null,"fear must reject immediate retargeting");
            target[0]=mob;
        });
        pair.signal("wheel39-ready");
        pair.await(ctx,"second client sees source-specific skill levels", m -> {
            var remote = m.level.players().stream().filter(p -> p != m.player).findFirst().orElse(null);
            return remote != null && PedestalSkills.level(remote.getOffhandItem(),PedestalSkills.Skill.PUSH)==1
                    && PedestalSkills.level(remote.getMainHandItem(),PedestalSkills.Skill.PUSH)==0
                    && PedestalSkills.level(remote.getItemBySlot(EquipmentSlot.HEAD),PedestalSkills.Skill.FEAR)==100;
        });
        pair.await(ctx,"guest received taunt acknowledgement",m->pair.has("wheel39-taunted"));
        server.runOnServer(game->{
            var p=caster(game,pair);
            var mob=target[0];
            check(mob.getTarget()==p && mob.getPersistentData().hasUUID("MDKTaunted")
                    && !mob.getPersistentData().hasUUID("MDKFrightened"),"chest taunt must win over existing fear");
            mob.setTarget(game.getPlayerList().getPlayerByName(pair.read("host")));
            check(mob.getTarget()==p,"taunted mob must keep its caster when another player is targeted");
            p.getPersistentData().remove("MDKFearCooldown");
            p.invulnerableTime=0;
            p.hurt(p.damageSources().mobAttack(mob),4);
            check(mob.getTarget()==p && !mob.getPersistentData().hasUUID("MDKFrightened"),"taunt must suppress passive fear");
            var slots=p.getPersistentData().getCompound("MDKCollectorStyle");
            check(CollectorCombatWheel.choice(slots,7)==CollectorCombatWheel.Choice.TAUNT
                    && CollectorCombatWheel.choice(slots,6)==CollectorCombatWheel.Choice.PUSH_OFF
                    && CollectorCombatWheel.choice(slots,4)==CollectorCombatWheel.Choice.EMPTY,"favorite persistence/source checks");
        });
        pair.signal("wheel39-taunt-checked");
        pair.await(ctx,"guest activated offhand push",m->pair.has("wheel39-guest-done"));
        server.runOnServer(game->{
            var p=caster(game,pair);
            check(CollectorSwordAbilities.remaining(p,2)>0,"offhand favorite server cast");
            target[0].discard();
            p.getPersistentData().remove("MDKTauntUntil");
        });
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_WHEEL39_OK clients=2 slots=8 fear=on-hit taunt=wheel offhand=wheel");
    }

    static void guest(LegacyClientContext ctx, LanClientFixture pair) {
        pair.await(ctx, "caster equipped on guest",mc -> pair.has("wheel39-ready")
                && CollectorCombatWheel.Choice.TAUNT.rank(mc.player)==100 && CollectorCombatWheel.Choice.PUSH_OFF.rank(mc.player)==1);
        int previousScale = ctx.computeOnClient(mc -> mc.options.guiScale().get());
        ctx.runOnClient(mc -> {
            mc.setScreen(null); mc.setWindowActive(true); mc.options.hideGui=false;
            mc.options.guiScale().set(2); mc.resizeDisplay();
            mc.gui.getChat().clearMessages(true); mc.getToasts().clear();
            mc.options.keyShift.setDown(true); CollectorEquipmentKeys.SWORD_WHEEL.setDown(true);
            KeyMapping.click(CollectorEquipmentKeys.SWORD_WHEEL.getKey());
        });
        pair.await(ctx,"combat editor via Shift and existing binding",mc->mc.screen!=null && mc.screen.getTitle().equals(CollectorCombatWheel.label("edit")));
        ctx.runOnClient(mc -> {
            mc.options.keyShift.setDown(false); CollectorEquipmentKeys.SWORD_WHEEL.setDown(false);
            var buttons=mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).toList();
            check(buttons.size()>=15,"eight favorite slots, six actions and Done");
            buttons.get(7).onPress();
            buttons.stream().filter(b->b.getMessage().equals(CollectorCombatWheel.Choice.TAUNT.title())).findFirst().orElseThrow().onPress();
        });
        pair.await(ctx,"editor accepted equipped chest",mc->CollectorStyleClient.favorite(7)==CollectorCombatWheel.Choice.TAUNT);
        ctx.runOnClient(mc -> {
            send(CollectorCombatWheel.ASSIGN,CollectorCombatWheel.encode(7,CollectorCombatWheel.Choice.PUSH_MAIN));
            send(CollectorCombatWheel.ASSIGN,CollectorCombatWheel.encode(6,CollectorCombatWheel.Choice.PUSH_OFF));
        });
        pair.await(ctx,"off hand accepted and forged main-hand assignment rejected",mc->CollectorStyleClient.favorite(6)==CollectorCombatWheel.Choice.PUSH_OFF
                && CollectorStyleClient.favorite(7)==CollectorCombatWheel.Choice.TAUNT);
        photo(ctx,"combat-wheel39-favorites");
        ctx.runOnClient(mc->mc.screen.onClose());
        cast(ctx,pair,7,4);
        pair.signal("wheel39-taunted");
        pair.await(ctx,"server checked taunt source and fear suppression",m->pair.has("wheel39-taunt-checked"));
        cast(ctx,pair,6,2);
        ctx.runOnClient(mc->{mc.options.guiScale().set(previousScale);mc.resizeDisplay();});
        pair.signal("wheel39-guest-done");
    }

    private static void cast(LegacyClientContext ctx,LanClientFixture pair,int slot,int ability) {
        ctx.runOnClient(mc->{
            mc.setWindowActive(true);
            CollectorEquipmentKeys.SWORD_WHEEL.setDown(true);
            KeyMapping.click(CollectorEquipmentKeys.SWORD_WHEEL.getKey());
        });
        pair.await(ctx,"eight-way wheel opens",m->CollectorRadial.isOpen());
        double angle=slot*Math.PI/4 - Math.PI/2;
        ctx.runOnClient(mc->CollectorRadial.move(160*Math.cos(angle),160*Math.sin(angle)));
        ctx.waitTicks(2);
        if (ability==4) photo(ctx,"combat-wheel39-cast");
        ctx.runOnClient(mc->CollectorEquipmentKeys.SWORD_WHEEL.setDown(false));
        pair.await(ctx,"server accepted selected source "+ability,m->CollectorStyleClient.cooldown(ability)>0);
    }
    private static void photo(LegacyClientContext ctx,String name) {
        ctx.runOnClient(mc->{mc.gui.getChat().clearMessages(true); mc.getToasts().clear();});
        ctx.waitTicks(4);
        ctx.takeScreenshot(name);
    }
    private static void send(int action,int value) { PacketDistributor.sendToServer(new CollectorStyleNetwork.Action(action,value)); }
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
