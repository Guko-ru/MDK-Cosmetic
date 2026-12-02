package com.mdk.cosmetic.endcity;

import static com.mdk.cosmetic.endcity.ArchonCityPlan.Building.*;
import net.minecraft.world.level.block.Blocks;
import static net.minecraft.world.level.block.Blocks.*;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;

/** Vanilla End structures profile the skyline. Streets, interiors and gateways belong to our city plan. */
final class ArchonCityArchitecture {
    private static final BlockState LADDER_SOUTH = LADDER.defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
    private static final List<TemplatePart> SKYLINE = skyline();

    private record TemplatePart(Identifier id, int x, int y, int z, Rotation rotation) {}

    private ArchonCityArchitecture() {}

    private static List<TemplatePart> skyline() {
        var result = new ArrayList<TemplatePart>();
        for (var lot : ArchonCityPlan.LOTS) {
            int x = lot.x(), z = lot.z();
            Rotation rotation = x < 0 ? Rotation.COUNTERCLOCKWISE_90 : Rotation.CLOCKWISE_90;
            switch (lot.style()) {
                case TOWER -> {
                    add(result, "fat_tower_base", x, 0, z, rotation);
                    int cap = towerCrown(lot);
                    for (int y = 4; y < cap; y += 8) add(result, "fat_tower_middle", x, y, z, rotation);
                    add(result, "fat_tower_top", x, cap, z, rotation);
                }
                case OBSERVATORY -> {
                    add(result, "base_floor", x, 0, z, Rotation.NONE);
                    add(result, "second_floor_2", x, 0, z, rotation);
                    add(result, "second_roof", x, 8, z, rotation);
                    add(result, "tower_base", x, 9, z, rotation);
                    add(result, "tower_floor", x, 16, z, rotation);
                    int cap = towerCrown(lot);
                    for (int y = 20; y < cap; y += 4) add(result, "tower_piece", x, y, z, rotation);
                    add(result, "tower_top", x, cap, z, rotation);
                }
                case HOUSE -> {
                    add(result, "base_floor", x, 0, z, Rotation.NONE);
                    add(result, "second_floor_1", x, 0, z, rotation);
                    if (Math.abs(x) > 53) {
                        add(result, "third_floor_1", x, 4, z, rotation);
                        add(result, "third_roof", x, 12, z, rotation);
                    } else add(result, "second_roof", x, 8, z, rotation);
                }
                case FORGE -> {
                    add(result, "base_floor", x, 0, z - 4, Rotation.NONE);
                    add(result, "base_roof", x, 4, z - 4, rotation);
                }
                default -> {}
            }
        }
        return List.copyOf(result);
    }

    private static void add(List<TemplatePart> list, String name, int x, int y, int z, Rotation rotation) {
        list.add(new TemplatePart(Identifier.withDefaultNamespace("end_city/" + name), x, y, z, rotation));
    }

    static void placeTemplates(WorldGenLevel level, BlockPos center, BoundingBox chunk, RandomSource random) {
        var manager = level.getLevel().getStructureTemplateManager();
        for (var part : SKYLINE) {
            int x = center.getX() + part.x(), z = center.getZ() + part.z();
            if (x + 10 < chunk.minX() || x - 10 > chunk.maxX() || z + 10 < chunk.minZ() || z - 10 > chunk.maxZ()) continue;
            var found = manager.get(part.id());
            if (found.isEmpty()) continue;
            var template = found.get();
            var size = template.getSize();
            var pivot = new BlockPos((size.getX() - 1) / 2, 0, (size.getZ() - 1) / 2);
            var origin = center.offset(part.x(), part.y(), part.z()).subtract(pivot);
            var settings = new StructurePlaceSettings().setRotation(part.rotation()).setRotationPivot(pivot)
                    .setIgnoreEntities(true).setKnownShape(true).setBoundingBox(chunk)
                    .addProcessor(BlockIgnoreProcessor.STRUCTURE_AND_AIR);
            if (template.getBoundingBox(settings, origin).intersects(chunk))
                template.placeInWorld(level, origin, origin, settings, random, 2);
        }
    }

    static boolean westEastApproach(int x, int z) {
        int az = Math.abs(z);
        return Math.abs(Math.abs(x) - 40) <= 2 && az >= 61 && az <= 72;
    }

    static void decorate(ArchonCityPiece.Column out, int x, int z) {
        if (westEastApproach(x, z)) ramp(out, x, z);
        var lot = ArchonCityPlan.lot(x, z);
        if (lot == null) {
            if (Math.abs(x) == 32 && Math.abs(z) <= 15 && Math.abs(z) % 5 == 0) lights(out, 0);
            return;
        }
        int dx = x - lot.x(), dz = z - lot.z();
        switch (lot.style()) {
            case TOWER, OBSERVATORY -> tower(out, lot, dx, dz);
            case HOUSE -> house(out, lot, dx, dz);
            case FORGE -> forge(out, dx, dz);
            case MARKET -> market(out, lot, dx, dz);
            default -> {}
        }
    }

    private static int towerCrown(ArchonCityPlan.Lot lot) {
        return lot.style() == OBSERVATORY ? (lot.x() < 0 ? 28 : 24)
                : lot.height() >= 30 ? 36 : lot.height() >= 27 ? 28 : 20;
    }

    private static void tower(ArchonCityPiece.Column out, ArchonCityPlan.Lot lot, int x, int z) {
        int ax = Math.abs(x), az = Math.abs(z);
        int crown = towerCrown(lot);
        boolean wide = lot.style() == TOWER;
        if (x == 0 && z == 0) {
            for (int y = 0; y <= crown + 4; y++) out.put(y, PURPUR_PILLAR);
        } else if (x == 0 && z == 1) {
            for (int y = 1; y <= crown + 4; y++) out.put(y, LADDER_SOUTH);
            open(out, crown + 5, crown + 6);
        } else if (ax <= 4 && az <= 4) {
            for (int y = 6; y <= crown; y += 6) {
                int width = wide || y <= 12 ? 4 : 2;
                if (ax <= width && az <= width)
                    out.put(y, ax == width || az == width ? PURPUR_BLOCK : END_STONE_BRICKS);
            }
        }

        if (ax <= 1 && z >= 3 && z <= 8) {
            open(out, 0, 3);
            if (z == 3) out.put(0, PURPUR_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        }
        boolean xGateway = wide && az <= 1 && ax >= 3 && ax <= 8 && x * lot.x() < 0;
        boolean zGateway = ax <= 1 && az >= 2 && az <= 8 && (wide ? z * lot.z() < 0 : z * lot.z() > 0);
        if (xGateway || zGateway) {
            out.put(12, PURPUR_BLOCK);
            open(out, 13, 16);
        }
        if (ax == 9 && az == 8) lights(out, 0);
    }

    private static void house(ArchonCityPiece.Column out, ArchonCityPlan.Lot lot, int x, int z) {
        int ax = Math.abs(x), az = Math.abs(z);
        boolean tall = Math.abs(lot.x()) > 53;
        if (ax <= 1 && z >= 1 && z <= 6) {
            if (z < 5) out.put(0, PURPUR_BLOCK);
            open(out, z < 5 ? 1 : 0, 3);
            if (z == 5) out.put(0, PURPUR_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        }
        if (x == -2 && z == -2) {
            for (int y = 1; y <= (tall ? 13 : 5); y++) out.put(y, LADDER_SOUTH);
        }
        if (x == -2 && z == -3) {
            for (int y = 0; y <= (tall ? 12 : 4); y++) out.put(y, PURPUR_PILLAR);
        }
        if (z == -3 && ax == 3) {
            out.put(1, BOOKSHELF);
            out.put(2, BOOKSHELF);
        }
        if (az == 2 && x == 3) out.put(1, Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.PURPLE));
        if (tall && ax <= 1 && az >= 4 && az <= 7 && z * lot.z() > 0) {
            out.put(12, PURPUR_BLOCK);
            open(out, 13, 16);
        }
    }

    private static void forge(ArchonCityPiece.Column out, int x, int z) {
        int ax = Math.abs(x);
        if (z >= 1 && z <= 6 && ax <= 7)
            out.put(-1, (x + z & 1) == 0 ? DEEPSLATE_TILES : POLISHED_BLACKSTONE_BRICKS);
        if (ax <= 1 && z >= -3 && z <= 2) open(out, 0, 3);
        if (ax == 7 && z == 2) {
            out.put(0, x < 0 ? SMITHING_TABLE : BLAST_FURNACE);
        }
        if (x == 7 && z == 3) out.put(0, CAULDRON);
        if (ax == 5 && z == -1) {
            out.put(0, POLISHED_BLACKSTONE_BRICKS);
            out.put(1, x < 0 ? GRINDSTONE : ANVIL);
        }
        if (x == -3 && z == -7) {
            for (int y = 3; y <= 7; y++) out.put(y, POLISHED_BLACKSTONE_BRICKS);
            out.put(8, CAMPFIRE);
        }
    }

    private static void market(ArchonCityPiece.Column out, ArchonCityPlan.Lot lot, int x, int z) {
        int ax = Math.abs(x), az = Math.abs(z);
        if (ax > 11 || az > 8) return;
        out.put(-1, ax == 11 || az == 8 || ax % 4 == 0 ? PURPUR_BLOCK : SMOOTH_SANDSTONE);
        if (ax == 0 || az < 2 || az > 5) return;
        boolean post = (ax == 1 || ax == 6 || ax == 11) && (az == 2 || az == 5);
        if (post) for (int y = 0; y <= 4; y++) out.put(y, END_STONE_BRICK_WALL);
        var cloth = lot.x() > 0 ? Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.MAGENTA) : lot.z() > 0 ? Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.CYAN) : Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.PURPLE);
        out.put(4, ax % 2 == 0 ? cloth : Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE));
        if (az == 3 || az == 4) out.put(5, ax % 2 == 0 ? cloth : Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE));
        if ((ax == 3 || ax == 8) && az == 3) out.put(6, END_ROD);
        if (az == 3 && !post && ax % 5 != 1) out.put(0, PURPUR_SLAB);
        if (az == 5 && (ax == 2 || ax == 9)) out.put(0, z < 0 ? BARREL : CHISELED_BOOKSHELF);
        if (az == 5 && (ax == 4 || ax == 7)) out.put(0, z < 0 ? ENDER_CHEST : DECORATED_POT);
    }

    private static void ramp(ArchonCityPiece.Column out, int x, int z) {
        int step = Math.abs(z) - 61;
        int offset = Math.abs(Math.abs(x) - 40);
        for (int y = Math.max(-1, step - 2); y < step; y++) out.put(y, END_STONE_BRICKS);
        if (offset == 2) {
            out.put(step, PURPUR_BLOCK);
            out.put(step + 1, END_STONE_BRICK_WALL);
        } else {
            var facing = z > 0 ? Direction.SOUTH : Direction.NORTH;
            out.put(step, PURPUR_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
            open(out, step + 1, step + 3);
        }
        if (step % 4 == 0 && offset == 2) {
            for (int y = -1; y < step - 2; y++) out.put(y, PURPUR_PILLAR);
        }
    }

    private static void lights(ArchonCityPiece.Column out, int y) {
        out.put(y, PURPUR_PILLAR);
        out.put(y + 1, END_ROD);
    }

    private static void open(ArchonCityPiece.Column out, int start, int end) {
        for (int y = start; y <= end; y++) out.put(y, AIR);
    }
}
