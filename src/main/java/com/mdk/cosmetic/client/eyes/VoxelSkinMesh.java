package com.mdk.cosmetic.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Builds a thin shell from visible skin texels, joining adjacent texels across cube edges. */
final class VoxelSkinMesh {
    private static final float UNIT = 1f / 16;
    private static final float ATLAS = 1f / 64;
    private final float[] vertices;

    private VoxelSkinMesh(List<Tile> tiles, int width, int height, int depth, int x, int y, int z, float lift) {
        var edges = new HashMap<Integer, Integer>();
        for (var tile : tiles) {
            for (int i = 0; i < 4; i++) edges.merge(edge(tile, i), 1, Integer::sum);
        }
        int exposedEdges = (int) edges.values().stream().filter(count -> count == 1).count();
        vertices = new float[(tiles.size() + exposedEdges) * 20];
        int offset = 0;
        for (var tile : tiles) {
            for (int i = 0; i < 4; i++) {
                float u = tile.u + ((i == 0 || i == 3) ? 1 : 0);
                float v = tile.v + (i > 1 ? 1 : 0);
                put(offset, tile.corners[i], width, height, depth, x, y, z, lift, u, v);
                offset += 5;
            }
            for (int i = 0; i < 4; i++) {
                if (edges.get(edge(tile, i)) != 1) continue;
                int next = (i + 1) % 4;
                float u = tile.u + .5f, v = tile.v + .5f;
                put(offset, tile.corners[next], width, height, depth, x, y, z, lift, u, v);
                put(offset + 5, tile.corners[i], width, height, depth, x, y, z, lift, u, v);
                put(offset + 10, tile.corners[i], width, height, depth, x, y, z, -.015f, u, v);
                put(offset + 15, tile.corners[next], width, height, depth, x, y, z, -.015f, u, v);
                offset += 20;
            }
        }
    }

    static VoxelSkinMesh build(EyeTexturePainter skin, int u, int v, int x, int y, int z,
                               int width, int height, int depth, float lift) {
        var tiles = new ArrayList<Tile>();
        face(skin, tiles, u + depth, v + depth, width, height, 0, 0, 0, 1, 0, 0, 0, 1, 0);
        face(skin, tiles, u + depth * 2 + width, v + depth, width, height, width, 0, depth, -1, 0, 0, 0, 1, 0);
        face(skin, tiles, u, v + depth, depth, height, 0, 0, depth, 0, 0, -1, 0, 1, 0);
        face(skin, tiles, u + depth + width, v + depth, depth, height, width, 0, 0, 0, 0, 1, 0, 1, 0);
        face(skin, tiles, u + depth, v, width, depth, 0, 0, depth, 1, 0, 0, 0, 0, -1);
        face(skin, tiles, u + depth + width, v, width, depth, 0, height, 0, 1, 0, 0, 0, 0, 1);
        return new VoxelSkinMesh(tiles, width, height, depth, x, y, z, lift);
    }

    private static void face(EyeTexturePainter skin, List<Tile> tiles, int u, int v, int across, int down,
                             int x, int y, int z, int ux, int uy, int uz, int vx, int vy, int vz) {
        for (int row = 0; row < down; row++) {
            for (int col = 0; col < across; col++) {
                if (!skin.overlayPixel(u + col, v + row)) continue;
                int origin = corner(x + ux * col + vx * row, y + uy * col + vy * row, z + uz * col + vz * row);
                int right = corner(ux, uy, uz), bottom = corner(vx, vy, vz);
                tiles.add(new Tile(new int[]{origin + right, origin, origin + bottom, origin + right + bottom}, u + col, v + row));
            }
        }
    }

    private record Tile(int[] corners, int u, int v) {}
    private static int corner(int x, int y, int z) { return x + y * 16 + z * 256; }
    private static int edge(Tile tile, int i) {
        int a = tile.corners[i], b = tile.corners[(i + 1) % 4];
        return (Math.min(a, b) << 12) | Math.max(a, b);
    }

    private void put(int at, int corner, int w, int h, int d, int x, int y, int z, float lift, float u, float v) {
        int px = corner & 15, py = corner >> 4 & 15, pz = corner >> 8;
        vertices[at] = (x + px + lift * (2f * px / w - 1)) * UNIT;
        vertices[at + 1] = (y + py + lift * (2f * py / h - 1)) * UNIT;
        vertices[at + 2] = (z + pz + lift * (2f * pz / d - 1)) * UNIT;
        vertices[at + 3] = u * ATLAS;
        vertices[at + 4] = v * ATLAS;
    }

    boolean empty() { return vertices.length == 0; }

    void draw(ModelPart part, PoseStack poses, VertexConsumer output, int light, int overlay, int color, Drawing drawing) {
        if (empty()) return;
        poses.pushPose();
        part.translateAndRotate(poses);
        PoseStack.Pose pose = poses.last();
        boolean bent = drawing.warp.prepare(part);
        for (int at = 0; at < vertices.length; at += 20) {
            for (int i = 0; i < 4; i++) {
                int corner = at + i * 5;
                Vector4f point = drawing.quad[i].set(vertices[corner], vertices[corner + 1], vertices[corner + 2], 1);
                if (bent) drawing.warp.deform(point);
            }
            drawing.normal.set(0, 0, 1);
            drawing.warp.normal(drawing.quad, drawing.normal, false);
            for (int i = 0; i < 4; i++) {
                Vector4f point = drawing.quad[i];
                int corner = at + i * 5;
                output.addVertex(pose, point.x, point.y, point.z).setColor(color)
                        .setUv(vertices[corner + 3], vertices[corner + 4]).setOverlay(overlay).setLight(light)
                        .setNormal(pose, drawing.normal.x, drawing.normal.y, drawing.normal.z);
            }
        }
        poses.popPose();
    }

    static final class Drawing {
        final SkinOverlayWarp warp = new SkinOverlayWarp();
        final Vector3f normal = new Vector3f();
        final Vector4f[] quad = {new Vector4f(), new Vector4f(), new Vector4f(), new Vector4f()};
    }
}

