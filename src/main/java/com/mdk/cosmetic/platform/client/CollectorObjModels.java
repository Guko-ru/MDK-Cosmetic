package com.mdk.cosmetic.platform.client;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.block.model.TextureSlots;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;

/** Bakes Collector OBJ resources into the same vanilla item model pipeline as standard items. */
public final class CollectorObjModels {
    private static final String MOD = "mdkcosmetic";
    private static final List<String> MODELS = List.of(
            "collector_sword", "collector_sword_t1", "collector_sword_t2", "collector_sword_t3", "collector_sword_t4",
            "collector_soul", "collector_memory", "collector_backpack_link_key", "power_essence",
            "charged_power_essence", "purified_collector_coin");

    private CollectorObjModels() {}

    public static void initialize() {
        PreparableModelLoadingPlugin.register((resources, executor) ->
                        CompletableFuture.supplyAsync(() -> load(resources), executor),
                (meshes, context) -> {
                    context.addModels(meshes.keySet());
                    context.modifyModelOnLoad().register((model, source) -> {
                        var mesh = meshes.get(source.id());
                        return mesh == null || model == null ? model : new ObjModel(model, mesh);
                    });
                });
    }

    private static Map<ResourceLocation, Mesh> load(ResourceManager resources) {
        var meshes = new HashMap<ResourceLocation, Mesh>();
        for (var path : MODELS) {
            var key = ResourceLocation.fromNamespaceAndPath(MOD, "item/" + path);
            try (var reader = resources.openAsReader(key.withPath("models/" + key.getPath() + ".json"))) {
                var model = JsonParser.parseReader(reader).getAsJsonObject();
                if (!model.has("loader") || !model.get("loader").getAsString().endsWith(":obj")) continue;
                var file = ResourceLocation.parse(model.get("model").getAsString());
                boolean flipV = model.has("flip_v") && model.get("flip_v").getAsBoolean();
                boolean shard = path.equals("power_essence");
                meshes.put(key, loadMesh(resources, file, flipV, shard));
            } catch (IOException | RuntimeException exception) {
                LoggerFactory.getLogger(MOD).error("Could not read mesh for {}", key, exception);
            }
        }
        return Map.copyOf(meshes);
    }

    private static Mesh loadMesh(ResourceManager resources, ResourceLocation file, boolean flipV, boolean shard) throws IOException {
        var positions = new ArrayList<Vector3f>();
        var textureCoords = new ArrayList<Vector2f>();
        var materials = new HashMap<String, Surface>();
        var faces = new ArrayList<Face>();
        String material = "";
        try (var reader = resources.openAsReader(file)) {
            for (String source; (source = reader.readLine()) != null;) {
                var line = source.strip().split("\\s+");
                switch (line[0]) {
                    case "mtllib" -> readMaterials(resources, file.withPath(file.getPath().substring(0, file.getPath().lastIndexOf('/') + 1)
                            + line[1]), materials);
                    case "usemtl" -> material = line[1];
                    case "v" -> positions.add(new Vector3f(Float.parseFloat(line[1]), Float.parseFloat(line[2]), Float.parseFloat(line[3])));
                    case "vt" -> {
                        var v = Float.parseFloat(line[2]);
                        textureCoords.add(new Vector2f(Float.parseFloat(line[1]), flipV ? 1 - v : v));
                    }
                    case "f" -> {
                        var surface = materials.get(material);
                        if (surface == null) throw new IOException("No material for mesh face: " + material);
                        var vertices = new Point[line.length - 1];
                        for (int i = 1; i < line.length; i++) {
                            var indices = line[i].split("/", -1);
                            var uv = indices.length < 2 || indices[1].isBlank() ? new Vector2f()
                                    : textureCoords.get(index(indices[1], textureCoords.size()));
                            vertices[i - 1] = new Point(positions.get(index(indices[0], positions.size())), uv);
                        }
                        int tint = shard && material.equals("crystal") ? 0 : -1;
                        if (vertices.length == 4) {
                            faces.add(new Face(vertices, surface, tint));
                        } else {
                            for (int i = 1; i + 1 < vertices.length; i++) {
                                faces.add(new Face(new Point[]{vertices[0], vertices[i], vertices[i + 1], vertices[i + 1]}, surface, tint));
                            }
                        }
                    }
                    default -> {}
                }
            }
        }
        if (faces.isEmpty()) throw new IOException("Empty OBJ mesh " + file);
        return new Mesh(List.copyOf(faces));
    }

    private static int index(String text, int size) {
        int value = Integer.parseInt(text);
        return value < 0 ? size + value : value - 1;
    }

    private static void readMaterials(ResourceManager resources, ResourceLocation file, Map<String, Surface> materials) throws IOException {
        String name = "";
        int emission = 0;
        try (var reader = resources.openAsReader(file)) {
            for (String source; (source = reader.readLine()) != null;) {
                var line = source.strip().split("\\s+");
                switch (line[0]) {
                    case "newmtl" -> {
                        name = line[1];
                        emission = 0;
                    }
                    case "Ka" -> emission = Math.round(15 * Mth.clamp(Float.parseFloat(line[1]), 0, 1));
                    case "map_Kd" -> materials.put(name, new Surface(ResourceLocation.parse(line[line.length - 1]), emission));
                    default -> {}
                }
            }
        }
    }

    private record Surface(ResourceLocation texture, int light) {}
    private record Point(Vector3f pos, Vector2f uv) {}
    private record Face(Point[] vertices, Surface surface, int tint) {}
    private record Mesh(List<Face> faces) {}

    private record ObjModel(UnbakedModel original, Mesh mesh) implements UnbakedModel {
        @Override public void resolveDependencies(Resolver resolver) { original.resolveDependencies(resolver); }
        @Override public Boolean getAmbientOcclusion() { return original.getAmbientOcclusion(); }
        @Override public GuiLight getGuiLight() { return original.getGuiLight(); }
        @Override public ItemTransforms getTransforms() { return original.getTransforms(); }
        @Override public TextureSlots.Data getTextureSlots() { return original.getTextureSlots(); }
        @Override public UnbakedModel getParent() { return original.getParent(); }

        @Override public BakedModel bake(TextureSlots slots, ModelBaker baker, ModelState state, boolean ambient,
                boolean blockLight, ItemTransforms transforms) {
            var quads = new ArrayList<BakedQuad>(mesh.faces.size());
            var sprites = new HashMap<ResourceLocation, TextureAtlasSprite>();
            var rotation = state.getRotation().getMatrix();
            for (var face : mesh.faces) {
                var sprite = sprites.computeIfAbsent(face.surface.texture,
                        texture -> baker.sprites().get(new Material(TextureAtlas.LOCATION_BLOCKS, texture)));
                var data = new int[32];
                var points = new Vector3f[4];
                for (int i = 0; i < 4; i++) {
                    var vertex = face.vertices[i];
                    var pos = rotation.transformPosition(new Vector3f(vertex.pos).sub(.5f, .5f, .5f)).add(.5f, .5f, .5f);
                    points[i] = pos;
                    int offset = i * 8;
                    data[offset] = Float.floatToRawIntBits(pos.x);
                    data[offset + 1] = Float.floatToRawIntBits(pos.y);
                    data[offset + 2] = Float.floatToRawIntBits(pos.z);
                    data[offset + 3] = -1;
                    data[offset + 4] = Float.floatToRawIntBits(sprite.getU(vertex.uv.x));
                    data[offset + 5] = Float.floatToRawIntBits(sprite.getV(vertex.uv.y));
                }
                var edge = new Vector3f(points[1]).sub(points[0]);
                var normal = edge.cross(new Vector3f(points[2]).sub(points[0])).normalize();
                Direction direction = Direction.getApproximateNearest(normal.x, normal.y, normal.z);
                quads.add(new BakedQuad(data, face.tint, direction, sprite, true, face.surface.light));
            }
            var culled = new EnumMap<Direction, List<BakedQuad>>(Direction.class);
            for (var direction : Direction.values()) culled.put(direction, List.of());
            return new SimpleBakedModel(quads, culled, ambient, blockLight, true, quads.getFirst().getSprite(), transforms);
        }
    }
}
