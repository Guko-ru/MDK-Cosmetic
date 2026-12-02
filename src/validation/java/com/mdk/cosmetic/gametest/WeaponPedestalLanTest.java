package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.CollectorWeaponUpgrades.Branch;
import com.mdk.cosmetic.combat.DualCombat;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

final class WeaponPedestalLanTest {
    private static final BlockPos BASE = new BlockPos(0, 165, 0);
    private static final BlockPos TABLE = BASE.south(2).above();
    private static final BlockPos STAND = BASE.south(8);
    private static final String PEER = "RunePeer";
    static boolean run(LegacyClientContext client) {
        return LanClientFixture.runIfRequested(client, "MDK_UPGRADES_LAN", "expressionsClient", "pedestal38", PEER,
                s -> {}, WeaponPedestalLanTest::host, WeaponPedestalLanTest::guest);
    }

    private static void host(LegacyClientContext ctx, LegacyClientContext.Server fixture, LanClientFixture f) {
        fixture.runOnServer(s -> {
            var owner = owner(s, f);
            var world = s.overworld();
            for (var pos : BlockPos.betweenClosed(BASE.offset(-4,-1,-3), BASE.offset(4,-1,11)))
                world.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            var peer = s.getPlayerList().getPlayerByName(PEER);
            peer.teleportTo(world, 3.5,165,2, 54,10);
            owner.teleportTo(world,.5,165,.5,0,0);
            owner.setGameMode(GameType.SURVIVAL);
            owner.getInventory().clearContent();
            world.setBlockAndUpdate(TABLE, Blocks.CRAFTING_TABLE.defaultBlockState());
            var left = CollectorSwordProgress.create(1);
            var right = CollectorSwordProgress.create(2);
            CollectorWeaponUpgrades.setLevel(left, Branch.SPEED, 1);
            CollectorWeaponUpgrades.setLevel(right, Branch.SPEED, 2);
            CollectorWeaponUpgrades.setLevel(left, Branch.STRENGTH, 1);
            CollectorWeaponUpgrades.setLevel(right, Branch.STRENGTH, 2);
            CollectorWeaponUpgrades.setLevel(left, Branch.HEALTH, 2);
            CollectorWeaponUpgrades.setLevel(right, Branch.HEALTH, 5);
            CollectorWeaponUpgrades.setLevel(left, Branch.POISON, 100);
            CollectorWeaponUpgrades.setLevel(right, Branch.SLOWNESS, 100);
            CustomData.update(DataComponents.CUSTOM_DATA, left, tag -> tag.putInt("CollectorSwordKills", 1999));
            owner.setItemInHand(InteractionHand.MAIN_HAND,left);
            owner.setItemInHand(InteractionHand.OFF_HAND,right);
            for (int n : new int[]{0,16,17,47,48,200}) {
                CollectorWeaponUpgrades.setLevel(left, Branch.WITHER, n);
                var price=CollectorWeaponUpgrades.price(left,Branch.WITHER);
                check(price.is(n<=16?MDKCosmetic.CHARGED_POWER_ESSENCE.get():MDKCosmetic.PURIFIED_COLLECTOR_COIN.get())
                        && price.getCount()==(n<=16?32+n*2:Math.min(64,(n-16)*2)), "coin price at "+n);
            }
            CollectorWeaponUpgrades.setLevel(left, Branch.WITHER,0);
            var commands=s.getCommands();
            commands.performPrefixedCommand(s.createCommandSourceStack(),"mdkadmin quick "+PEER+" sword_200");
            var issued=peer.getInventory().items.stream().filter(CollectorWeaponUpgrades::accepts).findFirst().orElseThrow();
            for(var branch:Branch.values()) check(CollectorWeaponUpgrades.level(issued,branch)==200,"quick "+branch);
            check(CollectorSwordProgress.tier(issued)==4,"tier four quick grant");
            commands.performPrefixedCommand(s.createCommandSourceStack(),"mdkadmin give "+owner.getScoreboardName()+" weapon \"upgrade/armor\" 3");
            check(CollectorWeaponUpgrades.level(left,Branch.ARMOR)==3,"database grant");
        });
        f.await(ctx, "equipped by server", m -> m.player.getY() >= 165 && DualCombat.equipped(m.player));
        ctx.runOnClient(m -> {m.player.setYRot(0);m.player.setXRot(0);});
        f.await(ctx, "aimed at solid crafting table", m -> {
            m.gameRenderer.pick(1);
            return m.hitResult instanceof BlockHitResult h && h.getBlockPos().equals(TABLE);
        });
        f.signal("ready");
        for(int i=0;i<3;i++) {DualCombatLanTest.click(ctx,true);ctx.waitTicks(7);}
        f.await(ctx,"remote windmill after three secondary inputs over a block",m->f.has("swing"));
        int[] targets = new int[2];
        fixture.runOnServer(s -> {
            var p=owner(s,f);
            var plain=CollectorSwordProgress.create(1);
            var attributes=new double[]{p.getAttributeBaseValue(Attributes.ATTACK_DAMAGE),p.getAttributeBaseValue(Attributes.ATTACK_SPEED)};
            plain.forEachModifier(net.minecraft.world.entity.EquipmentSlot.MAINHAND,(attr,mod)->{
                if (attr.equals(Attributes.ATTACK_DAMAGE)) attributes[0]+=mod.amount();
                if (attr.equals(Attributes.ATTACK_SPEED)) attributes[1]+=mod.amount();
            });
            check(Math.abs(p.getAttributeValue(Attributes.ATTACK_DAMAGE)-attributes[0]-3)<.0001
                    && Math.abs(p.getAttributeValue(Attributes.ATTACK_SPEED)-attributes[1]-3)<.0001,"both swords stack damage and speed");
            check(p.containerMenu==p.inventoryMenu && p.getMaxHealth()==27
                    && p.getAttributeValue(Attributes.ARMOR)==3,"held stats and RMB precedence");
            var world=s.overworld();
            world.removeBlock(TABLE,false);
            for (int i=0;i<2;i++) {
                var golem=EntityType.IRON_GOLEM.create(world);
                golem.setNoAi(true);
                golem.moveTo(.5,165,2.5,180,0);
                world.addFreshEntity(golem);
                if(i==0) {
                    var copy=p.getOffhandItem().copy();
                    p.setItemInHand(InteractionHand.OFF_HAND,copy); // start a fresh chain
                }
                targets[i]=golem.getId();
                if(i==0) golem.moveTo(.5,165,5.5,180,0);
            }
        });
        ctx.waitTicks(28);
        fixture.runOnServer(s -> {
            var p=owner(s,f);
            var w=s.overworld();
            var main=(net.minecraft.world.entity.LivingEntity)w.getEntity(targets[0]);
            var off=(net.minecraft.world.entity.LivingEntity)w.getEntity(targets[1]);
            off.teleportTo(3.5,165,4.5);main.teleportTo(.5,165,2.5);
            check(DualCombat.attack(p,new DualCombat.Input(false,main.getId()))!=null,"main attack accepted");
            check(main.hasEffect(MobEffects.POISON) && !main.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),"primary effect");
            main.discard();off.teleportTo(.5,165,2.5);
        });
        ctx.waitTicks(12);
        fixture.runOnServer(s -> {
            var p=owner(s,f);
            var off=(net.minecraft.world.entity.LivingEntity)s.overworld().getEntity(targets[1]);
            check(DualCombat.attack(p,new DualCombat.Input(true,off.getId()))!=null,"off attack accepted");
            check(!off.hasEffect(MobEffects.POISON) && off.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),"secondary effect");
            off.setHealth(1);off.invulnerableTime=0;
            off.hurt(p.damageSources().playerAttack(p),100);
            check(CollectorSwordProgress.tier(p.getMainHandItem())==2 && CollectorWeaponUpgrades.level(p.getMainHandItem(),Branch.POISON)==100,"tier up preserves progress");
            p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            var sword=p.getMainHandItem();
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            p.getInventory().setItem(1,sword);
            p.getInventory().setItem(2,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),64));
            p.getInventory().setItem(3,new ItemStack(RunicProgression.rune(1)));
            s.getPlayerList().op(p.getGameProfile());
            s.getCommands().performPrefixedCommand(p.createCommandSourceStack(),"mdkadmin build pedestal");
            check(s.overworld().getBlockEntity(STAND) instanceof CollectorWeaponPedestal.Stand,"quick build");
            p.teleportTo(s.overworld(),.5,165,6,0,12);
            var viewer=s.getPlayerList().getPlayerByName(PEER);
            viewer.getInventory().clearContent();
            viewer.inventoryMenu.broadcastChanges();
            viewer.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            viewer.teleportTo(s.overworld(), 2.8,165,5.3,34,12);
        });
        ctx.waitTicks(5);
        ctx.runOnClient(m -> {
            var piece = STAND.east();
            m.gameMode.useItemOn(m.player, InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(piece).add(0,0,-.5),Direction.NORTH,piece,false));
        });
        f.await(ctx,"connected non-origin tile opens interface",m -> m.player.containerMenu instanceof CollectorPedestalMenu menu
                && CollectorWeaponUpgrades.accepts(menu.getSlot(29).getItem()));
        ctx.runOnClient(m->m.gameMode.handleInventoryMouseClick(m.player.containerMenu.containerId,29,0,ClickType.QUICK_MOVE,m.player));
        f.await(ctx,"central slot receives sword",m->m.player.containerMenu instanceof CollectorPedestalMenu menu && CollectorWeaponUpgrades.accepts(menu.weapon()));
        ctx.runOnClient(m->m.gameMode.handleInventoryButtonClick(m.player.containerMenu.containerId,Branch.HEALTH.ordinal()));
        f.await(ctx,"paid branch persisted on sword",m->m.player.containerMenu instanceof CollectorPedestalMenu menu
                && CollectorWeaponUpgrades.level(menu.weapon(),Branch.HEALTH)==3 && m.player.getInventory().countItem(MDKCosmetic.POWER_ESSENCE.get())==0);
        ctx.getInput().setCursorPos(0,0);
        ctx.runOnClient(m->{m.getToasts().clear();m.gui.getChat().clearMessages(false);});
        ctx.waitTicks(8);
        ctx.takeScreenshot("pedestal38-branches");
        ctx.runOnClient(m->m.player.closeContainer());
        fixture.runOnServer(s->{
            var p=owner(s,f);
            p.teleportTo(s.overworld(),-.5,165,3.8,-9,9);
            sixTiles(s.overworld());
            check(((CollectorWeaponPedestal.Stand)s.overworld().getBlockEntity(STAND)).weapon().getCount()==1,"server display");
        });
        ctx.waitTicks(40);
        displayPhoto(ctx,"host");
        f.await(ctx,"peer saw upgraded sword",m->f.has("display"));
        fixture.runOnServer(s->{
            check(owner(s,f).getMaxHealth()==20 && owner(s,f).getAttributeValue(Attributes.ARMOR)==0,"stats removed after unequip");
            var stand=(CollectorWeaponPedestal.Stand)s.overworld().getBlockEntity(STAND);
            check(CollectorWeaponUpgrades.level(stand.weapon(),Branch.HEALTH)==3,"saved in pedestal after GUI closed");
            var restored = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(STAND,
                    stand.getBlockState(), stand.saveWithFullMetadata(s.registryAccess()), s.registryAccess());
            check(restored instanceof CollectorWeaponPedestal.Stand saved &&
                    ItemStack.matches(saved.weapon(), stand.weapon()), "disk round-trip preserves the displayed sword and upgrades");
            s.overworld().destroyBlock(STAND.east(),true);
            check(s.overworld().isEmptyBlock(STAND),"teardown from side tile");
            var drops=s.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(STAND).inflate(4));
            check(drops.stream().filter(e->CollectorWeaponUpgrades.accepts(e.getItem())).mapToInt(e->e.getItem().getCount()).sum()==1,
                    "one weapon dropped");
        });
        fixture.runOnServer(s -> checkRotatedPlacement(s.overworld(), STAND.east(6)));
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_UPGRADES38_OK payment tier-change dual-effects stacked-health admin-give admin-build remote-slot teardown");
        f.signal("done");
        WayfinderBotanyReview.host(ctx,fixture,f);
        BackpackSkins38.host(ctx,fixture,f);
    }
    private static void checkRotatedPlacement(net.minecraft.server.level.ServerLevel world, BlockPos anchor) {
        for (var facing : Direction.Plane.HORIZONTAL) {
            var right = facing.getClockWise();
            var occupied = anchor.relative(right).relative(facing);
            world.setBlockAndUpdate(occupied, Blocks.STONE.defaultBlockState());
            check(!CollectorWeaponPedestal.place(world, anchor, facing) && world.isEmptyBlock(anchor)
                    && world.getBlockState(occupied).is(Blocks.STONE), "obstructed placement leaves all cells unchanged");
            world.removeBlock(occupied, false);
            check(CollectorWeaponPedestal.place(world, anchor, facing), "place facing " + facing);
            for (int i=0;i<6;i++) {
                var at=anchor.relative(right,i%3-1).relative(facing,i/3);
                var state=world.getBlockState(at);
                check(state.getValue(CollectorWeaponPedestal.TILE)==i && !state.getCollisionShape(world,at).isEmpty(),
                        "position and collision in rotated tile "+i);
            }
            world.removeBlock(occupied,false);
            for (int i=0;i<6;i++) check(world.isEmptyBlock(anchor.relative(right,i%3-1).relative(facing,i/3)),
                    "secondary tile removes all six parts");
        }
    }
    private static void guest(LegacyClientContext ctx,LanClientFixture f) {
        f.await(ctx,"remote finisher over vanilla workbench",m->{
            if (!f.has("ready")) return false;
            var owner=m.level.players().stream().filter(p->p!=m.player).findFirst().orElse(null);
            var action=owner==null?null:BodyContextLanTest.action(owner,.5f);
            return action!=null && action.id().equals("combat/dual/windmill");
        });
        f.signal("swing");
        f.await(ctx,"upgraded display stack arrived at second client",m->m.level.getBlockEntity(STAND) instanceof CollectorWeaponPedestal.Stand stand
                && CollectorWeaponUpgrades.level(stand.weapon(),Branch.HEALTH)==3);
        ctx.waitTicks(45);
        displayPhoto(ctx,"peer");
        f.signal("display");
        f.await(ctx,"teardown",m->f.has("done") && m.level.isEmptyBlock(STAND));
        WayfinderBotanyReview.guest(ctx,f);
        BackpackSkins38.guest(ctx,f);
    }
    private static void sixTiles(net.minecraft.world.level.Level level) {
        for (int x=-1;x<=1;x++) for (int z=0;z<2;z++)
            check(level.getBlockState(STAND.offset(x,0,z)).is(CollectorWeaponPedestal.BLOCK.get()), "missing tile " + x + "," + z);
    }
    private static void displayPhoto(LegacyClientContext ctx,String viewer) {
        boolean hidden=ctx.computeOnClient(m->m.options.hideGui);
        var count=new java.util.concurrent.atomic.AtomicInteger();
        java.util.function.Consumer<net.neoforged.neoforge.client.event.RenderFrameEvent.Post> frame=e->count.incrementAndGet();
        try {
            ctx.runOnClient(m->{
                m.options.hideGui=true;m.getToasts().clear();m.setWindowActive(true);
                m.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                sixTiles(m.level);
                check(((CollectorWeaponPedestal.Stand)m.level.getBlockEntity(STAND)).weapon().getCount()==1,"client display");
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(frame);
            });
            ctx.waitFor(m -> count.get()>=15);
            ctx.takeScreenshot("pedestal38-display-"+viewer);
        } finally {
            ctx.runOnClient(m->{m.options.hideGui=hidden;net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(frame);});
        }
    }
    private static ServerPlayer owner(MinecraftServer s,LanClientFixture f) {return s.getPlayerList().getPlayerByName(f.read("host"));}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
