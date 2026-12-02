package com.mdk.cosmetic;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** Three physical blocks form a single spire. Only its base owns animation state. */
public final class CollectorAutocraftSpire extends Block implements EntityBlock {
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    private static final MapCodec<CollectorAutocraftSpire> CODEC = simpleCodec(CollectorAutocraftSpire::new);
    private static final int OFFSET = 5;
    private static final VoxelShape BASE = Shapes.or(box(.5, 0, .5, 15.5, 2, 15.5),
            box(1.5, 2, 1.5, 14.5, 14, 14.5), box(1, 14, 1, 15, 16, 15));
    private static final VoxelShape CHAMBER = Shapes.or(box(2, 0, 2, 14, 2, 14),
            box(2, 14, 2, 14, 16, 14), box(3, 2, 3, 5, 14, 5), box(11, 2, 3, 13, 14, 5),
            box(3, 2, 11, 5, 14, 13), box(11, 2, 11, 13, 14, 13));
    private static final VoxelShape CROWN = Shapes.or(box(2, 0, 2, 14, 3, 14),
            box(.5, 3, .5, 15.5, 8, 15.5), box(2, 8, 2, 14, 10, 14),
            box(5.5, 9, 5.5, 10.5, 15.75, 10.5));

    public enum Part implements StringRepresentable {
        BASE("base", 0), CHAMBER("chamber", 1), CROWN("crown", 2);
        private final String name;
        private final int height;

        Part(String name, int height) {
            this.name = name;
            this.height = height;
        }

        @Override public String getSerializedName() { return name; }
    }

    public CollectorAutocraftSpire(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PART, Part.BASE).setValue(ACTIVE, false));
    }

    @Override protected MapCodec<CollectorAutocraftSpire> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART, ACTIVE);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos base = context.getClickedPos();
        var player = context.getPlayer();
        for (Part part : new Part[]{Part.CHAMBER, Part.CROWN}) {
            BlockPos pos = base.above(part.height);
            var state = defaultBlockState().setValue(PART, part);
            if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || !level.getBlockState(pos).canBeReplaced() || !level.isUnobstructed(state, pos,
                    player == null ? CollisionContext.empty() : CollisionContext.of(player))
                    || player != null && (!level.mayInteract(player, pos)
                    || !player.mayUseItemAt(pos, Direction.UP, context.getItemInHand()))) return null;
        }
        return defaultBlockState();
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (level.isClientSide() || state.getValue(PART) != Part.BASE) return;
        for (Part part : new Part[]{Part.CHAMBER, Part.CROWN}) {
            level.setBlock(pos.above(part.height), state.setValue(PART, part), Block.UPDATE_ALL);
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(PART)) {
            case BASE -> BASE;
            case CHAMBER -> CHAMBER;
            case CROWN -> CROWN;
        };
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (!level.isClientSide() && !replacement.is(this) && !CollectorShip.moving()) {
            BlockPos base = pos.below(state.getValue(PART).height);
            for (Part part : Part.values()) {
                BlockPos at = base.above(part.height);
                if (!at.equals(pos) && isPart(level, at, part)) level.removeBlock(at, false);
            }
        }
        super.onRemove(state, level, pos, replacement, moving);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == Part.BASE ? new CollectorAutocraftSpireBlockEntity(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide() || state.getValue(PART) != Part.BASE || type != MDKCosmetic.COLLECTOR_AUTOCRAFT_SPIRE_BE.get()) return null;
        return (world, pos, current, entity) -> {
            if (entity instanceof CollectorAutocraftSpireBlockEntity spire) spire.serverTick();
        };
    }

    private static boolean isPart(Level level, BlockPos pos, Part part) {
        if (!level.hasChunkAt(pos)) return false;
        BlockState state = level.getBlockState(pos);
        return state.is(MDKCosmetic.COLLECTOR_AUTOCRAFT_SPIRE.get()) && state.getValue(PART) == part;
    }

    private static Direction front(ServerLevel level, BlockPos center) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            var state = level.getBlockState(center.relative(direction));
            if (state.is(MDKCosmetic.COLLECTOR_LINK.get()) && state.getValue(CollectorLinkBlock.FACING) == direction) return direction;
        }
        return null;
    }

    private static Direction side(Direction front, int index) {
        return switch (index) {
            case 0 -> front.getClockWise();
            case 1 -> front.getOpposite();
            default -> front.getCounterClockWise();
        };
    }

    private static @Nullable CollectorAutocraftSpireBlockEntity spireAt(ServerLevel level, BlockPos pos) {
        for (Part part : Part.values()) if (!isPart(level, pos.above(part.height), part)) return null;
        return level.getBlockEntity(pos) instanceof CollectorAutocraftSpireBlockEntity tower ? tower : null;
    }

    private static @Nullable Direction readyFront(CollectorMemoryCoreBlockEntity core) {
        if (!(core.getLevel() instanceof ServerLevel level) || !core.automationReady()) return null;
        BlockPos base = core.getBlockPos();
        BlockPos center = CollectorMemoryStructure.soulCenter(base);
        Direction facing = front(level, center);
        if (facing == null) return null;
        for (int face = 0; face < 3; face++) if (spireAt(level, base.relative(side(facing, face), OFFSET)) == null) return null;
        return CollectorVoidPortalController.hasFinalShell(level, center) ? facing : null;
    }

    public static boolean ready(CollectorMemoryCoreBlockEntity core) { return readyFront(core) != null; }

    static @Nullable BlockPos connection(ServerLevel level, BlockPos spire) {
        for (Direction inward : Direction.Plane.HORIZONTAL) {
            BlockPos pos = spire.relative(inward, OFFSET);
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof CollectorMemoryCoreBlockEntity core)) continue;
            Direction facing = readyFront(core);
            if (facing != null && facing != inward.getOpposite()) return pos;
        }
        return null;
    }

    static void updateLights(ServerLevel level, BlockPos base, boolean lit) {
        for (Part part : Part.values()) {
            BlockPos pos = base.above(part.height);
            if (!isPart(level, pos, part)) continue;
            var state = level.getBlockState(pos);
            if (state.getValue(ACTIVE) != lit) level.setBlock(pos, state.setValue(ACTIVE, lit), Block.UPDATE_CLIENTS);
        }
    }

    /** Presents an active recipe using display-only items. */
    public static void craft(CollectorMemoryCoreBlockEntity core, List<ItemStack> grid) {
        if (!(core.getLevel() instanceof ServerLevel level) || grid.size() != 27) return;
        Direction facing = readyFront(core);
        if (facing == null) return;
        BlockPos base = core.getBlockPos();
        for (int face = 0; face < 3; face++) {
            var tower = spireAt(level, base.relative(side(facing, face), OFFSET));
            if (tower != null) tower.animate(base, grid.subList(face * 9, face * 9 + 9));
        }
    }

    /** End this core's cast even if the connecting structure was removed. */
    public static void cancel(CollectorMemoryCoreBlockEntity core) {
        if (!(core.getLevel() instanceof ServerLevel level)) return;
        BlockPos base = core.getBlockPos();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos pos = base.relative(direction, OFFSET);
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof CollectorAutocraftSpireBlockEntity tower
                    && base.equals(tower.core())) tower.stopCast();
        }
    }
}
