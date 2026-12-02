package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

/** Assembly state, block-aligned parts and shape tables shared by the four processing machines. */
public final class CollectorMachineAssembly {
    public static final BooleanProperty ASSEMBLED = BooleanProperty.create("assembled");
    public static final IntegerProperty CELL = IntegerProperty.create("assembly_cell", 0, 81);
    private static final Map<BlockState, Port[]> PORTS = new ConcurrentHashMap<>();

    public record Port(double seat, double x, double z) {}

    private record Cell(int x, int y, int z, int role) {
        void at(BlockPos.MutableBlockPos position, BlockPos base, Direction right, Direction front) {
            position.set(base.getX() + right.getStepX() * x - front.getStepX() * z, base.getY() + y,
                    base.getZ() + right.getStepZ() * x - front.getStepZ() * z);
        }
    }

    public enum Kind {
        DRUM(CollectorGeology.GENERATOR_ID, 3, 1, 0), ORE(CollectorGeology.COMPRESSOR_ID, 3, 1, 27),
        PLANT(CollectorEssenceIndustry.PLANT_PRESS_ID, 3, 0, 0),
        TIMBER(CollectorEssenceIndustry.WOOD_PRESS_ID, 4, 0, 0),
        CRUSHER(CollectorGeology.CRUSHER_ID, 3, 1, 54);

        private final String id;
        private final int depth, controllerY, offset;
        private final List<Cell> shell;
        private final List<Cell> cavity;

        Kind(String id, int depth, int controllerY, int offset) {
            this.id = id;
            this.depth = depth;
            this.controllerY = controllerY;
            this.offset = offset;
            var shell = new ArrayList<Cell>();
            var cavity = new ArrayList<Cell>();
            for (int y = 0; y < 3; y++) for (int z = 0; z < depth; z++) for (int x = -1; x <= 1; x++) {
                if (x == 0 && y == controllerY && z == 0) continue;
                var cell = new Cell(x, y, z, 2 + x + 3 * z + 3 * depth * y + offset);
                (y == 1 && x == 0 && z > 0 && z < depth - 1 ? cavity : shell).add(cell);
            }
            this.shell = List.copyOf(shell);
            this.cavity = List.copyOf(cavity);
        }

        public String id() { return id; }
        public int depth() { return depth; }
        public int controllerY() { return controllerY; }
        private int controllerRole() { return 2 + 3 * depth * controllerY + offset; }

        private Block casing() {
            return switch (this) {
                case DRUM, ORE, CRUSHER -> CollectorGeology.CASING.get();
                case PLANT -> CollectorEssenceIndustry.PLANT_PRESS_CASING.get();
                case TIMBER -> CollectorEssenceIndustry.WOOD_PRESS_CASING.get();
            };
        }
    }

    private CollectorMachineAssembly() {}

    public static Kind controller(BlockState state) {
        if (state.is(CollectorGeology.GENERATOR.getKey())) return Kind.DRUM;
        if (state.is(CollectorGeology.COMPRESSOR.getKey())) return Kind.ORE;
        if (state.is(CollectorGeology.CRUSHER.getKey())) return Kind.CRUSHER;
        if (state.is(CollectorEssenceIndustry.PLANT_PRESS.getKey())) return Kind.PLANT;
        if (state.is(CollectorEssenceIndustry.WOOD_PRESS.getKey())) return Kind.TIMBER;
        return null;
    }

    private static Kind casing(BlockState state) {
        if (state.is(CollectorGeology.CASING.getKey())) {
            int cell = state.getValue(CELL);
            return cell > 54 ? Kind.CRUSHER : cell > 27 ? Kind.ORE : Kind.DRUM;
        }
        if (state.is(CollectorEssenceIndustry.PLANT_PRESS_CASING.getKey())) return Kind.PLANT;
        return Kind.TIMBER;
    }

    private static Direction front(BlockState state) { return state.getValue(BlockStateProperties.HORIZONTAL_FACING); }

    public static boolean assembled(BlockState state) {
        if (!(state.getBlock() instanceof CasingBlock) && controller(state) == null) return false;
        return state.hasProperty(ASSEMBLED) ? state.getValue(ASSEMBLED) : state.hasProperty(CELL) && state.getValue(CELL) != 0;
    }

    public static VoxelShape shape(BlockState state) {
        if (!assembled(state)) return Shapes.block();
        var kind = state.hasProperty(CELL) ? casing(state) : controller(state);
        int role = state.hasProperty(CELL) ? state.getValue(CELL) : kind.controllerRole();
        var rotations = AssemblyShapes.VALUES.get(kind.id).get(role);
        return rotations == null ? Shapes.block() : rotations.get(front(state));
    }

    /** Find an actual assembly face for an offset pipe flange. Cache by state, not by world position. */
    public static Port pipePort(BlockState state, Direction towardMachine) {
        return PORTS.computeIfAbsent(state, CollectorMachineAssembly::ports)[towardMachine.ordinal()];
    }

    private static Port[] ports(BlockState state) {
        var result = new Port[Direction.values().length];
        var boxes = shape(state).toAabbs();
        for (Direction towards : Direction.values()) {
            var outward = towards.getOpposite();
            int axis = outward.getAxis().ordinal();
            boolean positive = outward.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            double closest = Double.POSITIVE_INFINITY;
            for (var box : boxes) {
                double[] low = {box.minX, box.minY, box.minZ}, high = {box.maxX, box.maxY, box.maxZ};
                double distance = positive ? 1 - high[axis] : low[axis];
                var center = new double[3];
                double score = distance * distance;
                for (int d = 0; d < 3; d++) {
                    if (d == axis) continue;
                    double midpoint = (low[d] + high[d]) * .5 - .5;
                    double tolerance = Math.max(0, (high[d] - low[d]) * .5 - .12);
                    center[d] = midpoint + Math.clamp(-midpoint, -tolerance, tolerance);
                    score += center[d] * center[d] * 1.8;
                }
                if (score >= closest) continue;
                closest = score;
                var offset = towards.getRotation().conjugate().transform(
                        new Vector3f((float)center[0], (float)center[1], (float)center[2]));
                result[towards.ordinal()] = new Port(.505 + distance, offset.x, offset.z);
            }
        }
        return result;
    }

    public static AABB bounds(BlockPos controller, BlockState state, Kind kind) {
        Direction front = front(state);
        Direction right = front.getClockWise();
        BlockPos base = controller.below(kind.controllerY);
        return AABB.encapsulatingFullBlocks(base.relative(right.getOpposite()),
                base.relative(right).relative(front.getOpposite(), kind.depth - 1).above(2));
    }

    static boolean assemblyTick(ServerLevel level, BlockPos pos) {
        return Math.floorMod(level.getGameTime() + pos.asLong(), 20) == 0;
    }

    static void refresh(ServerLevel level, BlockPos pos, Kind kind) {
        var state = level.getBlockState(pos);
        if (!state.hasProperty(ASSEMBLED)) return;
        Direction front = front(state), right = front.getClockWise();
        BlockPos base = pos.below(kind.controllerY);
        if (!loaded(level, base, right, front, kind)) return;
        var cursor = new BlockPos.MutableBlockPos();
        var casing = kind.casing();
        boolean valid = true;
        boolean dirty = false;
        for (var cell : kind.shell) {
            cell.at(cursor, base, right, front);
            var next = level.getBlockState(cursor);
            if (!next.is(casing)) {
                valid = false;
                break;
            }
            if (next.getValue(CELL) == cell.role && front(next) == front) continue;
            if (next.getValue(CELL) != 0 && anotherAssemblyOwns(level, cursor, next, pos)) {
                valid = false;
                break;
            }
            dirty = true;
        }
        if (valid) for (var cell : kind.cavity) {
            cell.at(cursor, base, right, front);
            if (!level.isEmptyBlock(cursor)) {
                valid = false;
                break;
            }
        }
        if (valid == state.getValue(ASSEMBLED) && (!valid || !dirty)) return;
        if (valid) {
            for (var cell : kind.shell) {
                cell.at(cursor, base, right, front);
                var next = casing.defaultBlockState().setValue(CELL, cell.role)
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, front);
                if (level.getBlockState(cursor) != next) {
                    level.setBlock(cursor, next, Block.UPDATE_CLIENTS);
                    if (crossesChunk(cursor, pos)) level.scheduleTick(cursor.immutable(), casing, 600 + cell.role);
                }
            }
        } else clearCasings(level, pos, state, kind);
        level.setBlock(pos, state.setValue(ASSEMBLED, valid), Block.UPDATE_CLIENTS);
    }

    private static boolean loaded(ServerLevel world, BlockPos base, Direction right, Direction front, Kind kind) {
        return world.hasChunkAt(base.relative(right.getOpposite()))
                && world.hasChunkAt(base.relative(right))
                && world.hasChunkAt(base.relative(right.getOpposite()).relative(front.getOpposite(), kind.depth - 1))
                && world.hasChunkAt(base.relative(right).relative(front.getOpposite(), kind.depth - 1));
    }

    private static boolean anotherAssemblyOwns(ServerLevel world, BlockPos part, BlockState state, BlockPos candidate) {
        BlockPos owner = owner(part, state);
        if (owner.equals(candidate)) return false;
        if (!world.hasChunkAt(owner)) return true;
        return matchingController(world.getBlockState(owner), state);
    }

    private static boolean matchingController(BlockState controller, BlockState part) {
        return CollectorMachineAssembly.controller(controller) == casing(part)
                && controller.getValue(ASSEMBLED) && front(controller) == front(part);
    }

    private static boolean crossesChunk(BlockPos part, BlockPos owner) {
        return (part.getX() >> 4) != (owner.getX() >> 4) || (part.getZ() >> 4) != (owner.getZ() >> 4);
    }

    private static BlockPos owner(BlockPos part, BlockState state) {
        Kind kind = casing(state);
        int local = state.getValue(CELL) - 1 - kind.offset;
        Direction front = front(state);
        return part.relative(front.getClockWise(), 1 - local % 3).relative(front, local / 3 % kind.depth)
                .above(kind.controllerY - local / (3 * kind.depth));
    }

    static void clearCasings(ServerLevel world, BlockPos pos, BlockState state, Kind kind) {
        if (!state.getValue(ASSEMBLED)) return;
        Direction front = front(state), right = front.getClockWise();
        var base = pos.below(kind.controllerY);
        var cursor = new BlockPos.MutableBlockPos();
        var casing = kind.casing();
        for (var cell : kind.shell) {
            cell.at(cursor, base, right, front);
            if (!world.hasChunkAt(cursor)) continue;
            var block = world.getBlockState(cursor);
            if (block.is(casing) && block.getValue(CELL) == cell.role && front(block) == front)
                world.setBlock(cursor, casing.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private static final class AssemblyShapes {
        static final Map<String, Map<Integer, Map<Direction, VoxelShape>>> VALUES =
                CollectorAssemblyShapes.load("/assets/mdkcosmetic/machines/assembly_shapes.json");
    }

    abstract static class CasingBlock extends Block {
        CasingBlock(Properties properties) {
            super(properties.noOcclusion().dynamicShape());
            registerDefaultState(defaultBlockState().setValue(CELL, 0)
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(CELL, BlockStateProperties.HORIZONTAL_FACING);
        }

        @Override protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING, rotation.rotate(front(state)));
        }

        @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            int role = state.getValue(CELL);
            if (role == 0) return;
            var controller = owner(pos, state);
            if (!crossesChunk(pos, controller)) return;
            if (level.hasChunkAt(controller) && !matchingController(level.getBlockState(controller), state)) {
                level.setBlock(pos, defaultBlockState(), Block.UPDATE_CLIENTS);
                return;
            }
            level.scheduleTick(pos, this, 600 + role);
        }

        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shape(state);
        }
    }
}
