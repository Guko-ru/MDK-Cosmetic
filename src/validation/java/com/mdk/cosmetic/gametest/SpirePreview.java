package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorAutocraftSpire;
import com.mdk.cosmetic.CollectorAutocraftSpireBlockEntity;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static com.mdk.cosmetic.gametest.AutomationGameTests.check;

/** Native model, block-entity synchronization and emissive spell captures. */
final class SpirePreview {
    private static final BlockPos CENTER = new BlockPos(36, 102, 16);
    private static final BlockPos CORE = CENTER.below(2);
    private static final BlockPos TOWER = CORE.west(5);

    private SpirePreview() {}

    static void capture(LegacyClientContext context, LegacyClientContext.World world) {
        context.runOnClient(mc -> {
            mc.setScreen(null);
            mc.options.hideGui = true;
            mc.options.fov().set(53);
            mc.getToasts().clear();
        });
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = player.serverLevel();
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.setNoGravity(true);
            player.onUpdateAbilities();
            player.setDeltaMovement(Vec3.ZERO);
            level.setDayTime(12400);
            for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) {
                var floor = CORE.offset(x, -1, z);
                level.setBlock(floor, Blocks.POLISHED_DEEPSLATE.defaultBlockState(), Block.UPDATE_ALL);
                for (int y = 1; y <= 7; y++) level.removeBlock(floor.above(y), false);
            }
            CinderGameTests.shell(level, CENTER);
            MachineGameTests.gear(player, 2);
            ((CollectorMemoryCoreBlockEntity) level.getBlockEntity(CORE)).resonance().bind(player);
            place(player, TOWER);
            gaze(player, Vec3.atBottomCenterOf(TOWER).add(-25,3,7), Vec3.atCenterOf(TOWER));
        });
        context.waitTicks(46);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            player.setDeltaMovement(Vec3.ZERO);
            gaze(player, Vec3.atBottomCenterOf(TOWER).add(-3.1, .61, 3.05),
                    Vec3.atBottomCenterOf(TOWER).add(.15, 1.51, 0));
        });
        context.waitFor(mc -> mc.level.getBlockEntity(TOWER) instanceof CollectorAutocraftSpireBlockEntity);
        context.waitTicks(8);
        context.takeScreenshot("autocraft-spire-disconnected");
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            place(player, CORE.south(5));
            place(player, CORE.east(5));
            var memory = (CollectorMemoryCoreBlockEntity) player.serverLevel().getBlockEntity(CORE);
            memory.resonance().updatePower();
            check(CollectorAutocraftSpire.ready(memory), "The native client scene has an operational spire arrangement");
        });
        context.waitFor(mc -> mc.level.getBlockEntity(TOWER) instanceof CollectorAutocraftSpireBlockEntity tower
                && CORE.equals(tower.core()) && tower.getBlockState().getValue(CollectorAutocraftSpire.ACTIVE));
        context.waitTicks(8);
        context.takeScreenshot("autocraft-spire-active");
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            gaze(player, Vec3.atBottomCenterOf(TOWER).add(-3.15, 1.10, 4.8),
                    Vec3.atBottomCenterOf(TOWER).add(2.5, 1.64, 0));
        });
        context.waitTicks(12);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var memory = (CollectorMemoryCoreBlockEntity) player.serverLevel().getBlockEntity(CORE);
            List<ItemStack> cells = CinderGameTests.recipe(null, 0);
            CollectorAutocraftSpire.craft(memory, cells);
        });
        context.waitFor(mc -> mc.level.getBlockEntity(TOWER) instanceof CollectorAutocraftSpireBlockEntity tower
                && tower.start() >= 0 && !tower.item(4).isEmpty());
        context.waitTicks(38);
        context.takeScreenshot("autocraft-spire-crafting");
        context.runOnClient(mc -> mc.options.hideGui = false);
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_AUTOCRAFT_SPIRE_CLIENT_OK: native three-block model, lit resonance and visual ingredient packet");
    }

    private static void place(ServerPlayer player, BlockPos base) {
        var stack = new ItemStack(MDKCosmetic.COLLECTOR_AUTOCRAFT_SPIRE_ITEM.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(base), Direction.UP, base.below(), false);
        check(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(), "Spire preview placement");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    private static void gaze(ServerPlayer player, Vec3 feet, Vec3 target) {
        Vec3 path = target.subtract(feet.add(0, player.getEyeHeight(), 0));
        float yaw = (float) Math.toDegrees(Math.atan2(-path.x, path.z));
        float pitch = (float) Math.toDegrees(Math.atan2(-path.y, path.horizontalDistance()));
        player.connection.teleport(feet.x, feet.y, feet.z, yaw, pitch);
    }
}
