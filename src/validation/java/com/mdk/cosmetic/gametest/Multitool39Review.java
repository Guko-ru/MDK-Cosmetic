package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.MultitoolControl;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.HashSet;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.slf4j.LoggerFactory;

final class Multitool39Review {
    private static final BlockPos WALL = new BlockPos(186, 172, 184);
    private static final BlockPos ORE = WALL.south().east();
    private static final BlockPos PROTECTED = WALL.east(3);
    private static final BlockPos CONTAINER = WALL.west(3);
    private static final String PREFIX = "mt39-";
    private Multitool39Review() {}

    static void host(LegacyClientContext ctx, LegacyClientContext.Server server, LanClientFixture pair) {
        server.runOnServer(s -> {
            var level = s.overworld();
            var host = s.getPlayerList().getPlayerByName(pair.read("host"));
            var peer = s.getPlayerList().getPlayers().stream().filter(p -> p != host).findFirst().orElseThrow();
            for (var p : s.getPlayerList().getPlayers()) {
                p.closeContainer();
                p.setGameMode(GameType.SURVIVAL);
                p.getInventory().clearContent();
                p.removeAllEffects();
                p.teleportTo(level, WALL.getX() + (p == host ? 5.5 : .5), WALL.getY() - 1, WALL.getZ() - 2.5, 0, 0);
                level.setBlockAndUpdate(p.blockPosition().below(), Blocks.IRON_BLOCK.defaultBlockState());
            }
            var tool = new ItemStack(MDKCosmetic.COLLECTOR_PICKAXE.get());
            for (var face : Direction.values()) for (int n = 1; n <= 9; n++) {
                var cells = MultitoolExcavation.footprint(WALL, face, n);
                check(cells.contains(WALL) && new HashSet<>(cells).size() == n * n, "geometry " + face + " " + n);
                for (var p : cells) check(p.get(face.getAxis()) == WALL.get(face.getAxis()), "depth of excavation");
            }
            check(!MultitoolExcavation.select(tool, 2), "undiscovered size rejected");
            for (int tier = 1; tier <= 4; tier++) {
                check(PedestalSkills.tier(tool) == tier, "calibration");
                PedestalSkills.setLevel(tool, PedestalSkills.Skill.EXCAVATION, Math.min(100,PedestalSkills.cap(tier)));
                int size = MultitoolExcavation.maxSize(PedestalSkills.cap(tier));
                check(MultitoolExcavation.select(tool, size) && !MultitoolExcavation.select(tool, size + 1), "cap at T" + tier);
                if (tier < 4) {
                    for (var price : PedestalSkills.calibrationPrice(tool)) peer.getInventory().add(price.copy());
                    check(PedestalSkills.calibrate(peer, tool), "calibration payment");
                }
            }
            PedestalSkills.setLevel(tool, PedestalSkills.Skill.DRILL_SPEED,100);
            PedestalSkills.setLevel(tool, PedestalSkills.Skill.GEO_SCAN, 100);
            var restored = ItemStack.parseOptional(s.registryAccess(),
                    (net.minecraft.nbt.CompoundTag) tool.save(s.registryAccess()));
            check(MultitoolExcavation.selectedSize(restored) == 9 && PedestalSkills.tier(restored) == 4
                    && PedestalSkills.level(restored, PedestalSkills.Skill.GEO_SCAN) == 100, "saved tool retains size and calibration");
            MultitoolExcavation.select(tool, 1);
            peer.setItemInHand(InteractionHand.MAIN_HAND, tool);
            peer.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            for (var pos : MultitoolExcavation.footprint(WALL, Direction.NORTH, 9))
                level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
            level.setBlockAndUpdate(ORE, Blocks.DIAMOND_ORE.defaultBlockState());
            level.setBlockAndUpdate(ORE.above(), Blocks.DIAMOND_ORE.defaultBlockState());
            level.setBlockAndUpdate(CONTAINER, Blocks.CHEST.defaultBlockState());
            peer.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 1200, 30, false, false));
        });
        pair.signal(PREFIX + "ready");
        pair.await(ctx, "guest set the pick to 9 × 9 and surveyed the vein", mc -> pair.has(PREFIX + "configured"));
        Consumer<BlockEvent.BreakEvent> protect = e -> { if (e.getPos().equals(PROTECTED)) e.setCanceled(true); };
        server.runOnServer(s -> NeoForge.EVENT_BUS.addListener(protect));
        try {
            pair.signal(PREFIX + "cut");
            pair.await(ctx, "host sees excavation made by the second client", mc -> mc.level.isEmptyBlock(WALL)
                    && mc.level.isEmptyBlock(WALL.above(4).west(4)) && mc.level.isEmptyBlock(WALL.below(4).east(4)));
            server.runOnServer(s -> {
                var level = s.overworld();
                int retained = 0;
                for (var p : MultitoolExcavation.footprint(WALL, Direction.NORTH, 9)) if (!level.isEmptyBlock(p)) retained++;
                check(retained == 2 && level.getBlockState(PROTECTED).is(Blocks.DIRT)
                        && level.getBlockState(CONTAINER).is(Blocks.CHEST), "protected cell and block entity survive");
                var host = s.getPlayerList().getPlayerByName(pair.read("host"));
                var peer = s.getPlayerList().getPlayers().stream().filter(p -> p != host).findFirst().orElseThrow();
                var tool = peer.getMainHandItem();
                check(tool.getDamageValue() == 79, "one durability per harvested block, got " + tool.getDamageValue());
                check(!level.getEntitiesOfClass(ItemEntity.class, new AABB(WALL).inflate(5)).isEmpty(), "native drops");
                peer.setGameMode(GameType.CREATIVE);
                for (var p : MultitoolExcavation.footprint(WALL, Direction.NORTH, 2))
                    level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
                MultitoolExcavation.select(tool, 2);
                start(peer, WALL);
                for (var p : MultitoolExcavation.footprint(WALL, Direction.NORTH, 2)) check(level.isEmptyBlock(p), "creative 2 × 2");
                check(tool.getDamageValue() == 79, "creative durability");
                level.setBlockAndUpdate(PROTECTED.west(), Blocks.STONE.defaultBlockState());
                start(peer, PROTECTED);
                check(level.getBlockState(PROTECTED.west()).is(Blocks.STONE), "denied origin must not trigger extras");
                var floor = peer.blockPosition().below();
                MultitoolExcavation.select(tool, 4);
                for (var p : BlockPos.betweenClosed(floor.offset(-3, 0, -3), floor.offset(3, 0, 3)))
                    level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
                peer.gameMode.handleBlockBreakAction(floor, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK,
                        Direction.UP, level.getMaxBuildHeight(), 0);
                for (var p : BlockPos.betweenClosed(floor.offset(-3, 0, -3), floor.offset(3, 0, 3))) {
                    int dx = p.getX() - floor.getX(), dz = p.getZ() - floor.getZ();
                    check(level.isEmptyBlock(p) == (dx >= -1 && dx <= 2 && dz >= -2 && dz <= 1), "even floor boundary " + p);
                }
                level.setBlockAndUpdate(floor, Blocks.IRON_BLOCK.defaultBlockState());
                MultitoolExcavation.select(tool, 2);
                peer.setGameMode(GameType.SURVIVAL);
                checkOreDrops(peer);
                checkSwappedTool(peer);
            });
        } finally {
            server.runOnServer(s -> NeoForge.EVENT_BUS.unregister(protect));
        }
        pair.signal(PREFIX + "finished");
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_MULTITOOL39_OK clients=2 sizes=1..9 faces=6 survival=79 creative=4 protected=2 scan=vein");
    }

    private static void start(ServerPlayer player, BlockPos pos) {
        player.gameMode.handleBlockBreakAction(pos, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK,
                Direction.NORTH, player.level().getMaxBuildHeight(), 0);
    }

    private static void checkOreDrops(ServerPlayer peer) {
        var world = peer.serverLevel();
        var area = MultitoolExcavation.footprint(WALL, Direction.NORTH, 2);
        for (var pos : area) world.setBlockAndUpdate(pos, Blocks.DIAMOND_ORE.defaultBlockState());
        var harvested = new HashSet<BlockPos>();
        int[] xp = {0};
        Consumer<net.neoforged.neoforge.event.level.BlockDropsEvent> drops = e -> {
            if (e.getBreaker() == peer && area.contains(e.getPos())) {
                check(harvested.add(e.getPos()), "duplicate harvest event");
                xp[0] += e.getDroppedExperience();
            }
        };
        NeoForge.EVENT_BUS.addListener(drops);
        try {
            start(peer, WALL);
            // A server can finish harvesting on a later game-mode tick when a material is not instant mine.
            if (!world.isEmptyBlock(WALL)) peer.gameMode.destroyBlock(WALL);
        } finally { NeoForge.EVENT_BUS.unregister(drops); }
        var bounds = new AABB(WALL).inflate(5);
        int diamonds = world.getEntitiesOfClass(ItemEntity.class, bounds).stream().map(ItemEntity::getItem)
                .filter(s -> s.is(net.minecraft.world.item.Items.DIAMOND)).mapToInt(ItemStack::getCount).sum();
        int actualXp = world.getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class, bounds).stream()
                .mapToInt(orb -> orb.getValue() * orb.saveWithoutId(new net.minecraft.nbt.CompoundTag()).getInt("Count")).sum();
        check(harvested.size() == 4 && diamonds == 4 && xp[0] > 0 && xp[0] == actualXp,
                "four native ore drops, exact XP (diamonds=" + diamonds + ", expectedXP=" + xp[0] + ", actualXP=" + actualXp + ")");
    }

    private static void checkSwappedTool(ServerPlayer peer) {
        var level = peer.serverLevel();
        var area = MultitoolExcavation.footprint(WALL, Direction.NORTH, 2);
        for (var pos : area) level.setBlockAndUpdate(pos, Blocks.OBSIDIAN.defaultBlockState());
        var old = peer.getMainHandItem();
        start(peer, WALL);
        peer.setItemInHand(InteractionHand.MAIN_HAND, old.copy());
        peer.gameMode.destroyBlock(WALL);
        check(area.stream().filter(pos -> level.getBlockState(pos).is(Blocks.OBSIDIAN)).count() == 3, "swapped tool must not resume a pending area");
        var tool = peer.getMainHandItem();
        tool.setDamageValue(tool.getMaxDamage() - 1);
        level.setBlockAndUpdate(WALL, Blocks.DIRT.defaultBlockState());
        start(peer, WALL);
        check(area.stream().filter(pos -> level.getBlockState(pos).is(Blocks.OBSIDIAN)).count() == 3, "no area when center broke the tool");
    }

    static void guest(LegacyClientContext ctx, LanClientFixture pair) {
        pair.await(ctx, "multitool and loaded gallery", mc -> pair.has(PREFIX + "ready") && mc.level != null
                && mc.player != null && PedestalSkills.level(mc.player.getMainHandItem(), PedestalSkills.Skill.EXCAVATION) == 100
                && mc.level.getBlockState(ORE).is(Blocks.DIAMOND_ORE) && mc.level.getBlockState(WALL).is(Blocks.DIRT));
        open(ctx);
        cleanScreenshot(ctx, "multitool39-settings-guest");
        ctx.runOnClient(mc -> {
            var button = mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(b -> b.getMessage().getString().equals("9 × 9")).findFirst().orElseThrow();
            check(button.active, "9 × 9 available");
            button.onPress();
        });
        pair.await(ctx, "mode synced into the actual stack", mc -> MultitoolExcavation.selectedSize(mc.player.getMainHandItem()) == 9);
        ctx.runOnClient(mc -> {
            var pace=mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(b -> b.getMessage().getString().equals("×3")).findFirst().orElseThrow();
            check(pace.active, "drill speed is available");pace.onPress();
        });
        pair.await(ctx,"guest receives the selected drill speed",mc->com.mdk.cosmetic.MultitoolTuning.mode(mc.player.getMainHandItem(),20)==4);
        ctx.clickScreenButton("multitool.mdkcosmetic.survey");
        pair.await(ctx, "client sees the survey action bar", mc -> {
            try {
                var field = net.minecraft.client.gui.Gui.class.getDeclaredField("overlayMessageString");
                field.setAccessible(true);
                var message = (net.minecraft.network.chat.Component) field.get(mc.gui);
                return message != null && message.getString().contains("X " + ORE.getX()) && message.getString().contains("Z " + ORE.getZ());
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        });
        cleanScreenshot(ctx, "multitool39-survey-guest");
        Object[] previous={null};
        ctx.runOnClient(mc->previous[0]=reading());
        check(previous[0]!=null,"manual survey reached guest");
        open(ctx);
        ctx.runOnClient(mc->{
            var interval=net.minecraft.network.chat.Component.translatable("multitool.mdkcosmetic.seconds","1").getString();
            var button=mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(b->b.getMessage().getString().equals(interval)).findFirst().orElseThrow();
            check(button.active,"one-second survey is available");button.onPress();
        });
        pair.await(ctx,"automatic survey reaches guest from server",mc->com.mdk.cosmetic.MultitoolTuning.mode(mc.player.getMainHandItem(),10)==4
                && reading()!=null && reading()!=previous[0]);
        ctx.clickScreenButton("multitool.mdkcosmetic.manual");
        pair.await(ctx,"manual cadence restored",mc->com.mdk.cosmetic.MultitoolTuning.mode(mc.player.getMainHandItem(),10)==0);
        ctx.runOnClient(mc->mc.screen.onClose());
        pair.signal(PREFIX + "configured");
        pair.await(ctx, "host installed per-block protection", mc -> pair.has(PREFIX + "cut"));
        ctx.runOnClient(mc -> mc.gameMode.startDestroyBlock(WALL, Direction.NORTH));
        pair.await(ctx, "guest sees result and intact protected blocks", mc -> mc.level.isEmptyBlock(WALL)
                && mc.level.getBlockState(PROTECTED).is(Blocks.DIRT) && mc.level.getBlockState(CONTAINER).is(Blocks.CHEST));
        pair.await(ctx, "survival and creative validation finished", mc -> pair.has(PREFIX + "finished"));
    }

    private static Object reading(){
        try {
            var field=MultitoolControl.class.getDeclaredField("reading");
            field.setAccessible(true);
            return field.get(null);
        } catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }

    private static void cleanScreenshot(LegacyClientContext ctx, String name) {
        ctx.runOnClient(mc -> {
            mc.getToasts().clear();
            mc.gui.getChat().clearMessages(false);
        });
        ctx.waitTicks(3);
        ctx.takeScreenshot(name);
    }

    private static void open(LegacyClientContext ctx) {
        ctx.runOnClient(mc -> {
            mc.player.input.shiftKeyDown=false;
            mc.player.setXRot(-89);mc.player.xRotO=-89;
            mc.gameRenderer.pick(1);
            check(mc.hitResult!=null && mc.hitResult.getType()==net.minecraft.world.phys.HitResult.Type.MISS,"aimed into empty air");
            try {
                var method = net.minecraft.client.Minecraft.class.getDeclaredMethod("startUseItem");
                method.setAccessible(true);
                method.invoke(mc);
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }

            check(mc.screen instanceof MultitoolControl.Settings, "Use in air opens the tool without sneaking");
        });
    }

    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
