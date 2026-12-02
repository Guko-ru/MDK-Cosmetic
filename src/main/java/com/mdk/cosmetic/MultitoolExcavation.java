package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;

@EventBusSubscriber(modid = MDKCosmetic.MOD_ID)
public final class MultitoolExcavation {
    private static final int[] REQUIRED = {0, 1, 10, 20, 30, 45, 60, 80, 100};
    private static final String MODE = "MdkExcavationSize";
    static final TagKey<Block> ORES = tag("scannable_ores");
    private static final TagKey<Block> EXCAVATABLE = tag("excavatable");

    private record Strike(ServerLevel level, BlockPos center, Block block, Direction face, ItemStack tool) {}
    private static final Map<ServerPlayer, Strike> STRIKES = new WeakHashMap<>();

    private MultitoolExcavation() {}

    private static TagKey<Block> tag(String name) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, name));
    }

    public static int requiredLevel(int size) {
        if (size < 1 || size > REQUIRED.length) throw new IllegalArgumentException("Invalid excavation size");
        return REQUIRED[size - 1];
    }

    public static int maxSize(int level) {
        int size = 1;
        while (size < REQUIRED.length && level >= REQUIRED[size]) size++;
        return size;
    }

    public static int selectedSize(ItemStack stack) {
        if (!(stack.getItem() instanceof CollectorMultitoolItem)) return 1;
        var data = stack.get(DataComponents.CUSTOM_DATA);
        int selected = data == null ? 1 : data.getUnsafe().getIntOr(MODE, 0);
        return Math.clamp(selected, 1, maxSize(PedestalSkills.level(stack, PedestalSkills.Skill.EXCAVATION)));
    }

    public static boolean select(ItemStack stack, int size) {
        if (!(stack.getItem() instanceof CollectorMultitoolItem) || size < 1
                || size > maxSize(PedestalSkills.level(stack, PedestalSkills.Skill.EXCAVATION))) return false;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(MODE, size));
        return true;
    }

    public static List<BlockPos> footprint(BlockPos center, Direction face, int size) {
        if (size < 1 || size > 9) throw new IllegalArgumentException("Invalid excavation size");
        int low = -(size - 1) / 2;
        var horizontal = switch (face) {
            case NORTH -> Direction.WEST;
            case WEST -> Direction.SOUTH;
            case SOUTH, UP, DOWN -> Direction.EAST;
            case EAST -> Direction.NORTH;
        };
        var vertical = face.getAxis().isVertical() ? Direction.NORTH : Direction.UP;
        var cells = new ArrayList<BlockPos>(size * size);
        for (int v = low; v < low + size; v++) {
            for (int u = low; u < low + size; u++) cells.add(center.relative(horizontal, u).relative(vertical, v));
        }
        return cells;
    }

    public static boolean eligible(Level level, BlockPos pos, ItemStack tool) {
        if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        BlockState state = level.getBlockState(pos);
        return !state.hasBlockEntity() && state.is(EXCAVATABLE) && state.getDestroySpeed(level, pos) >= 0
                && (!state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void begin(LeftClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!event.isCanceled() && event.getAction() == LeftClickBlock.Action.STOP) return;
        STRIKES.remove(player);
        var stack = player.getMainHandItem();
        var pos = event.getPos();
        if (event.isCanceled() || event.getAction() != LeftClickBlock.Action.START || event.getFace() == null || selectedSize(stack) == 1
                || !player.canInteractWithBlock(pos, 1.0) || !eligible(player.level(), pos, stack)) return;
        STRIKES.put(player, new Strike(player.serverLevel(), pos.immutable(), player.level().getBlockState(pos).getBlock(), event.getFace(), stack));
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) STRIKES.remove(player);
    }

    @SubscribeEvent public static void switchHand(LivingEquipmentChangeEvent event) {
        if (event.getSlot() != EquipmentSlot.MAINHAND || !(event.getEntity() instanceof ServerPlayer player)) return;
        var strike = STRIKES.get(player);
        if (strike != null && player.getMainHandItem() != strike.tool) STRIKES.remove(player);
    }

    /** Called after vanilla finishes the initiating block, including its loot, durability and protection checks. */
    public static void finished(ServerPlayer player, BlockPos center, boolean success) {
        var strike = STRIKES.get(player);
        if (strike == null || !strike.center.equals(center)) return;
        STRIKES.remove(player);
        var level = player.serverLevel();
        if (!success || strike.level != level || level.getBlockState(center).is(strike.block)
                || player.isSpectator() || player.getMainHandItem() != strike.tool) return;
        int size = selectedSize(strike.tool);
        if (size == 1) return;
        for (var neighbor : footprint(center, strike.face, size)) {
            if (strike.tool.isEmpty() || player.getMainHandItem() != strike.tool) break;
            if (!neighbor.equals(center) && eligible(level, neighbor, strike.tool) && level.mayInteract(player, neighbor)
                    && player.mayInteract(level, neighbor)) player.gameMode.destroyBlock(neighbor);
        }
    }
}
