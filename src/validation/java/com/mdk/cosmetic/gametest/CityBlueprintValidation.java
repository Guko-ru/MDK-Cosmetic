package com.mdk.cosmetic.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.io.InputStreamReader;
import java.io.InputStream;
import java.util.Objects;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_city_blueprints_validation")
@PrefixGameTestTemplate(false)
public final class CityBlueprintValidation {
    private static final Set<String> WALL_CONNECTIONS = Set.of("north", "east", "south", "west", "up");

    @GameTest(template = "empty", timeoutTicks = 150)
    public static void everyHouseLoadsAndPlacesInTheWorld(GameTestHelper helper) {
        JsonArray houses;
        try (var reader = new InputStreamReader(resource("/data/mdkcosmetic_city_blueprints_validation/house_checks.json"), StandardCharsets.UTF_8)) {
            houses = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("houses");
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read the house validation manifest", exception);
        }
        helper.assertTrue(houses.size() == 100, "Expected 100 distinct houses");
        var tested = new HashSet<String>();
        for (int i = 0; i < houses.size(); i++) {
            var house = houses.get(i).getAsJsonObject();
            var id = house.get("id").getAsString();
            helper.assertTrue(tested.add(id), "Duplicate house " + id);
            Rotation rotation = i % 20 < 10 ? Rotation.CLOCKWISE_180 : Rotation.NONE;
            helper.runAtTickTime(i + 1, () -> validateHouse(helper, house, rotation));
        }
        helper.runAtTickTime(houses.size() + 2, () -> {
            LogUtils.getLogger().info("Placed and inspected all {} Shard City house templates.", tested.size());
            helper.succeed();
        });
    }

    private static InputStream resource(String file) {
        return Objects.requireNonNull(CityBlueprintValidation.class.getResourceAsStream(file), file);
    }
    private static void validateHouse(GameTestHelper helper, JsonObject house, Rotation rotation) {
        var id = house.get("id").getAsString();
        var level = helper.getLevel();
        var lookup = level.registryAccess().lookupOrThrow(Registries.BLOCK);
        var asset = "/assets/mdkcosmetic/city/shard_blueprints/" + id + ".nbt";
        try (var input = Objects.requireNonNull(com.mdk.cosmetic.MDKCosmetic.class.getResourceAsStream(asset), asset)) {
            var root = NbtIo.readCompressed(input, NbtAccounter.create(4_194_304));
            helper.assertTrue(root.getInt("DataVersion") == 3955, id + " targets the wrong world version");
            helper.assertTrue(root.getList("entities", Tag.TAG_COMPOUND).isEmpty(), id + " contains entities");
            var palette = root.getList("palette", Tag.TAG_COMPOUND);
            var byId = level.registryAccess().registryOrThrow(Registries.BLOCK);
            for (int i = 0; i < palette.size(); i++) {
                var entry = palette.getCompound(i);
                var key = ResourceLocation.parse(entry.getString("Name"));
                helper.assertTrue(byId.containsKey(key), id + " contains an unknown block " + key);
                var state = NbtUtils.readBlockState(lookup, entry);
                var stateData = NbtUtils.writeBlockState(state);
                var properties = entry.getCompound("Properties");
                for (var property : properties.getAllKeys()) {
                    helper.assertTrue(properties.getString(property).equals(stateData.getCompound("Properties").getString(property)),
                            id + " has an unknown block property " + key + " " + property);
                }
            }
            var template = new StructureTemplate();
            template.load(lookup, root);
            // The runner places barriers around its empty fixture. Keep the temporary lot clear of them.
            var origin = helper.absolutePos(new BlockPos(36, 4, 36));
            var settings = new StructurePlaceSettings().setRotation(rotation).setIgnoreEntities(true).setKnownShape(true);
            var cells = root.getList("blocks", Tag.TAG_COMPOUND);
            helper.assertTrue(cells.size() == house.get("blocks").getAsInt(), id + " block count differs from its catalog");
            helper.assertTrue(template.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS),
                    id + " did not place through the game structure engine");
            var positions = new HashSet<BlockPos>(cells.size());
            for (int cell = 0; cell < cells.size(); cell++) {
                var row = cells.getCompound(cell);
                helper.assertTrue(!row.contains("nbt"), id + " contains block entity data");
                var local = row.getList("pos", Tag.TAG_INT);
                var point = new BlockPos(local.getInt(0), local.getInt(1), local.getInt(2));
                var absolute = origin.offset(point.rotate(rotation));
                var expected = NbtUtils.readBlockState(lookup, palette.getCompound(row.getInt("state"))).rotate(rotation);
                var actual = level.getBlockState(absolute);
                boolean compatible = actual.equals(expected)
                        || actual.is(expected.getBlock()) && (sameWallMaterial(expected, actual)
                        || actual.equals(Block.updateFromNeighbourShapes(expected, level, absolute))
                        || expected.getBlock() instanceof HopperBlock
                        && actual.equals(expected.setValue(HopperBlock.ENABLED, actual.getValue(HopperBlock.ENABLED))));
                helper.assertTrue(compatible,
                        id + " changed a block state at " + point + " from " + expected + " to " + actual);
                if (level.getBlockEntity(absolute) instanceof Container container) {
                    helper.assertTrue(container.isEmpty(), id + " placed loot in a container at " + point);
                }
                positions.add(absolute);
            }
            JsonArray route = house.getAsJsonArray("entrance_route");
            for (int p = 0; p < route.size(); p++) {
                var point = route.get(p).getAsJsonArray();
                var local = new BlockPos(point.get(0).getAsInt(), point.get(1).getAsInt(), point.get(2).getAsInt());
                var foot = origin.offset(local.rotate(rotation));
                helper.assertTrue(level.getBlockState(foot).getCollisionShape(level, foot).isEmpty()
                                && level.getBlockState(foot.above()).getCollisionShape(level, foot.above()).isEmpty()
                                && !level.getBlockState(foot.below()).getCollisionShape(level, foot.below()).isEmpty(),
                        id + " has an obstructed or unsupported street approach at " + local);
            }
            var door = house.getAsJsonArray("door");
            var relativeDoor = new BlockPos(door.get(0).getAsInt(), door.get(1).getAsInt(), door.get(2).getAsInt());
            var doorPos = origin.offset(relativeDoor.rotate(rotation));
            var bottom = level.getBlockState(doorPos);
            var top = level.getBlockState(doorPos.above());
            helper.assertTrue(bottom.getBlock() instanceof DoorBlock && top.is(bottom.getBlock())
                            && bottom.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
                            && top.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER,
                    id + " has no paired Minecraft door at the end of its approach");
            for (var position : positions) {
                level.setBlock(position, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read city template " + id, exception);
        }
    }
    private static boolean sameWallMaterial(BlockState source, BlockState placed) {
        // Vanilla recalculates the wall's adjoining arms as its neighbours are placed.
        return source.getBlock() instanceof WallBlock && source.getProperties().stream()
                .filter(property -> !WALL_CONNECTIONS.contains(property.getName()))
                .allMatch(property -> source.getValue(property).equals(placed.getValue(property)));
    }
}
