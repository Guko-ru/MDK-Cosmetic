package com.mdk.cosmetic.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mdk.cosmetic.CollectorAutocraftSpire;
import com.mojang.math.Axis;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.joml.Matrix3x2f;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;





/** The same assembly coordinates as the wiki website, drawn with in-game block models. */

final class CollectorWikiStructureView extends CollectorWikiPage {

    private final Screen previous;

    private final JsonObject structure;

    private final boolean landscape;

    private final EquipmentResonanceTheme theme = new EquipmentResonanceTheme();

    private final List<Box> boxes = new ArrayList<>();

    private final List<Polygon> polygons = new ArrayList<>();

    private int layer;

    private int variant;

    private boolean lower = true;

    private boolean dragging;

    private boolean rebuildWorld = true;

    private double yaw = 2.45;

    private double pitch = .58;

    private double zoom = 1;

    private Bounds bounds;

    private Button mode;

    private Button showLower;

    private Button size;



    CollectorWikiStructureView(Screen previous, JsonObject structure) {

        super(Component.literal(structure.get("title").getAsString()));

        this.previous = previous;

        this.structure = structure;

        landscape = "world".equals(structure.get("kind").getAsString());

    }



    @Override protected void init() {

        addRenderableWidget(new Action(10, 9, 23, 20, Component.translatable("gui.back"), "‹", click -> onClose()));

        addRenderableWidget(new Action(width - 116, 9, 106, 20, label("reset", "Сбросить ракурс"), click -> reset()));

        if (!landscape) {

            int center = width / 2;

            mode = addRenderableWidget(new Action(center - 58, height - 26, 116, 20, Component.empty(), click -> changeLayer()));

            int toggleWidth = Math.min(110, center - 66);

            if (toggleWidth > 28) {

                showLower = addRenderableWidget(new Action(center + 62, height - 26, toggleWidth, 20, Component.empty(), click -> {

                    lower = !lower;

                    populate();

                }));

            }

            if (structure.has("variants")) {

                int sizeWidth = Math.max(32, Math.min(100, center - 70));

                size = addRenderableWidget(new Action(10, height - 26, sizeWidth, 20, Component.empty(), click -> {

                    variant = (variant + 1) % structure.getAsJsonArray("variants").size();

                    layer = 0;

                    populate();

                }));

            }

        }

        populate();

    }



    private static Component label(String key, String fallback, Object... values) {

        return Component.translatableWithFallback("screen.mdkcosmetic.wiki.structure." + key, fallback, values);

    }



    private JsonObject definition() {

        return structure.has("variants") ? structure.getAsJsonArray("variants").get(variant).getAsJsonObject() : structure;

    }



    private void changeLayer() {

        layer = (layer + 1) % (definition().getAsJsonArray("layers").size() + 1);

        populate();

    }



    private void reset() {

        yaw = 2.45;

        pitch = .58;

        zoom = 1;

        rebuildWorld = true;

    }



    private void populate() {

        boxes.clear();

        JsonObject definition = definition();

        if (landscape) {

            for (var entry : structure.getAsJsonArray("boxes")) {

                var box = entry.getAsJsonArray();

                String id = box.get(6).getAsString();

                boxes.add(new Box(number(box, 0), number(box, 1), number(box, 2),

                        number(box, 3), number(box, 4), number(box, 5), id, null));

            }

        } else {

            JsonArray levels = definition.getAsJsonArray("layers");

            int chosen = layer > 0 ? levels.get(layer - 1).getAsJsonArray().get(0).getAsInt() : Integer.MAX_VALUE;

            addCells(levels, chosen, lower);

            if (layer == 0 && definition.has("formed")) {

                addCells(definition.getAsJsonArray("formed"), Integer.MAX_VALUE, true);

            }

            mode.setMessage(layer == 0 ? label("complete", "Вся конструкция") : label("layer", "Слой %s", chosen));

            if (showLower != null) {

                showLower.active = layer > 0;

                showLower.setMessage(lower ? label("lower", "С нижними") : label("only", "Только этот слой"));

            }

            if (size != null) size.setMessage(label("size", "Размер %s", definition.get("label").getAsString()));

        }

        if (layer == 0 || bounds == null) bounds = Bounds.around(boxes);

        rebuildWorld = true;

    }



    private void addCells(JsonArray levels, int chosen, boolean cumulative) {

        for (var layerRow : levels) {

            var row = layerRow.getAsJsonArray();

            int y = row.get(0).getAsInt() - 1;

            if (y + 1 > chosen || (!cumulative && y + 1 != chosen && chosen != Integer.MAX_VALUE)) continue;

            for (var entry : row.get(1).getAsJsonArray()) {

                var cell = entry.getAsJsonArray();

                String id = cell.get(2).getAsString();

                boxes.add(new Box(number(cell, 0), y, number(cell, 1), 1, 1, 1, id, state(id)));

            }

        }

    }



    private static int number(JsonArray array, int i) {

        return array.get(i).getAsInt();

    }



    private static BlockState state(String id) {

        String pedestalTile = "mdkcosmetic:collector_weapon_pedestal_tile_";

        if (id.startsWith(pedestalTile) && id.length() == pedestalTile.length()+1) {

            int tile = id.charAt(pedestalTile.length())-'0';

            if (tile>=0 && tile<6) return com.mdk.cosmetic.CollectorWeaponPedestal.BLOCK.get().defaultBlockState()

                    .setValue(com.mdk.cosmetic.CollectorWeaponPedestal.TILE,tile);

        }

        if (id.equals("mdkcosmetic:empty_sacrificial_field")) return null;

        if (id.equals("mdkcosmetic:spire_chamber") || id.equals("mdkcosmetic:spire_crown")) {

            var spire = BuiltInRegistries.BLOCK.getValue(Identifier.parse("mdkcosmetic:collector_autocraft_spire"));

            return spire.defaultBlockState().setValue(CollectorAutocraftSpire.PART,

                    id.endsWith("chamber") ? CollectorAutocraftSpire.Part.CHAMBER : CollectorAutocraftSpire.Part.CROWN);

        }

        var block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));

        return block == Blocks.AIR ? null : block.defaultBlockState();

    }



    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {

        theme.update(minecraft.player);

        g.fill(0, 0, width, height, WIKI_BACKGROUND);

        theme.panel(g, 10, 34, width - 20, height - 70);

        g.enableScissor(11, 35, width - 11, height - 37);

        if (landscape) renderWorld(g);

        else renderAssembly(g);

        g.disableScissor();

        var heading = font.plainSubstrByWidth(title.getString(), Math.max(36, width - 163));

        g.text(font, heading, 41, 15, theme.accent());

        g.centeredText(font, label("controls", "Перетащите для поворота, колесо для масштаба"),

                width / 2, height - (landscape ? 22 : 36), 0xFFC4B8DB);

        super.extractRenderState(g, mouseX, mouseY, partialTick);

    }



    public static void registerPreview(net.minecraftforge.client.event.RegisterPictureInPictureRendererEvent event) {
        event.register(new AssemblyRenderer());
    }

    private void renderAssembly(GuiGraphicsExtractor graphics) {
        graphics.getRenderState().addPicturesInPictureState(new AssemblyState(
                11, 35, width - 11, height - 37, (float)scale(), (float)yaw, (float)pitch, bounds,
                List.copyOf(boxes), structure.get("id").getAsString().equals("sacrificial") && layer == 0,
                new Matrix3x2f(graphics.pose()), ((com.mdk.cosmetic.mixin.client.GuiScissorStackAccessor) (Object) graphics.getScissorStack()).mdk$peek()));
    }

    private record AssemblyState(int x0, int y0, int x1, int y1, float factor, float yaw, float pitch, Bounds center,
                                 List<Box> boxes, boolean field, Matrix3x2f pose, ScreenRectangle scissorArea)
            implements PictureInPictureRenderState {
        @Override public float scale() { return 1f; }

        @Override public ScreenRectangle bounds() {
            var area = new ScreenRectangle(x0, y0, x1 - x0, y1 - y0).transformMaxBounds(pose);
            return scissorArea == null ? area : area.intersection(scissorArea);
        }
    }

    private static final class AssemblyRenderer extends PictureInPictureRenderer<AssemblyState> {
        @Override public Class<AssemblyState> getRenderStateClass() { return AssemblyState.class; }
        @Override protected String getTextureLabel() { return "MDK wiki structure"; }
        @Override protected float getTranslateY(int height, int guiScale) { return height / 2f; }

        @Override protected void renderToTexture(AssemblyState state, PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector queue) {
            var client = Minecraft.getInstance();
            client.gameRenderer.lighting().setupFor(Lighting.Entry.ITEMS_3D);
            float factor = state.factor;
            pose.scale(factor, factor, factor);
            pose.rotate(Axis.ZP.rotationDegrees(180));
            pose.rotate(Axis.XP.rotation(-state.pitch));
            pose.rotate(Axis.YP.rotation(state.yaw));
            pose.translate(-state.center.x, -state.center.y, -state.center.z);
            var resolver = new net.minecraft.client.renderer.block.BlockModelResolver(client.getModelManager());
            var stateModel = new net.minecraft.client.renderer.block.BlockModelRenderState();
            var modelContext = net.minecraft.client.renderer.block.model.BlockDisplayContext.create();
            for (var box : state.boxes) {
                if (box.state == null) continue;
                pose.pushPose();
                pose.translate(box.x, box.y, box.z);
                resolver.update(stateModel, box.state, modelContext);
                stateModel.submit(pose, queue, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
                pose.popPose();
            }
            if (!state.field) return;
            try (var geometry = new DeferredGeometry(queue)) {
            var surface = geometry.getBuffer(CollectorMachineRenderTypes.SURFACE);
            int[] colors = {0x21102D, 0x21102D, 0x21102D, 0x21102D};
            for (var box : state.boxes) {
                if (!box.id.equals("mdkcosmetic:empty_sacrificial_field")) continue;
                double y = box.y + .73;
                CollectorMachineMesh.quad(pose, surface, new double[][]{
                        {box.x, y, box.z}, {box.x, y, box.z + 1}, {box.x + 1, y, box.z + 1}, {box.x + 1, y, box.z}
                }, colors, .96f);
            }
            }
        }
    }

    private double scale() {

        double sin = Math.abs(Math.sin(yaw)), cos = Math.abs(Math.cos(yaw));

        double spanX = cos * bounds.width + sin * bounds.depth;

        double spanY = Math.abs(Math.sin(pitch)) * (sin * bounds.width + cos * bounds.depth)

                + Math.abs(Math.cos(pitch)) * bounds.height;

        return Math.min((width - 32) / Math.max(1, spanX), (height - 80) / Math.max(1, spanY)) * .90 * zoom;

    }



    private void renderWorld(GuiGraphicsExtractor g) {

        if (rebuildWorld) {

            polygons.clear();

            double sin = Math.sin(yaw), cos = Math.cos(yaw);

            for (var box : boxes) {

                double x = box.x, y = box.y, z = box.z;

                double a = x + box.width, b = y + box.height, c = z + box.depth;

                int color = color(box.id);

                polygons.add(projectPolygon(new double[][]{{x, b, z}, {x, b, c}, {a, b, c}, {a, b, z}}, color));

                double dx = sin >= 0 ? a : x;

                double dz = cos >= 0 ? c : z;

                polygons.add(projectPolygon(new double[][]{{dx, b, z}, {dx, y, z}, {dx, y, c}, {dx, b, c}}, shade(color, .73)));

                polygons.add(projectPolygon(new double[][]{{x, b, dz}, {x, y, dz}, {a, y, dz}, {a, b, dz}}, shade(color, .85)));

            }

            polygons.sort(Comparator.comparingDouble(Polygon::depth));

            rebuildWorld = false;

        }

        drawPolygons(g, polygons);

    }



    private static int color(String id) {

        if (id.contains("sculk")) return 0xFF213A44;

        if (id.contains("meteor")) return 0xFF563C60;

        if (id.contains("grass") || id.contains("mossy") || id.contains("leaves")) return 0xFF6C8650;

        if (id.contains("copper") || id.contains("netherrack")) return 0xFF8C5454;

        if (id.contains("end_stone") || id.contains("sand")) return 0xFFB2A77C;

        if (id.contains("planks") || id.contains("log") || id.contains("dirt")) return 0xFF85694F;

        if (id.contains("deepslate") || id.contains("blackstone")) return 0xFF4C4658;

        return 0xFF7C7487;

    }



    private static int shade(int color, double scale) {

        return 0xFF000000 | (int) ((color >> 16 & 255) * scale) << 16

                | (int) ((color >> 8 & 255) * scale) << 8 | (int) ((color & 255) * scale);

    }



    private Polygon projectPolygon(double[][] corners, int color) {

        float[] points = new float[8];

        double depth = 0;

        double scale = scale();

        double sin = Math.sin(yaw), cos = Math.cos(yaw);

        double pSin = Math.sin(pitch), pCos = Math.cos(pitch);

        for (int i = 0; i < 4; i++) {

            double dx = corners[i][0] - bounds.x, dy = corners[i][1] - bounds.y, dz = corners[i][2] - bounds.z;

            double forward = dx * sin + dz * cos;

            points[2 * i] = (float) (width / 2.0 + (dx * cos - dz * sin) * scale);

            points[2 * i + 1] = (float) (height / 2.0 + (forward * pSin - dy * pCos) * scale);

            depth += forward * pCos + dy * pSin;

        }

        return new Polygon(points, depth / 4, color);

    }



    private static void drawPolygons(GuiGraphicsExtractor g, List<Polygon> polygons) {

        var mesh = new GuiQuadMesh();

        for (var polygon : polygons) {

            float[] points = polygon.points;

            float winding = (points[2] - points[0]) * (points[5] - points[1])

                    - (points[3] - points[1]) * (points[4] - points[0]);

            for (int i = 0; i < 4; i++) {

                int vertex = 2 * (winding <= 0 ? i : 3 - i);

                mesh.vertex(points[vertex], points[vertex + 1], polygon.color);

            }

        }
        mesh.submit(g);
    }



    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();

        if (button == 0 && inside(x, y)) {

            dragging = true;

            return true;

        }

        return super.mouseClicked(mdkMouse, mdkDouble);

    }



    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent mdkMouse) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();

        if (button == 0 && dragging) {

            dragging = false;

            return true;

        }

        return super.mouseReleased(mdkMouse);

    }



    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();

        if (button != 0 || !dragging) return super.mouseDragged(mdkMouse, dx, dy);

        yaw -= dx / 85;

        pitch = Math.clamp(pitch + dy / 100, -.08, 1.55);

        rebuildWorld = true;

        return true;

    }



    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {

        if (!inside(x, y)) return super.mouseScrolled(x, y, horizontal, vertical);

        changeZoom(vertical);

        return true;

    }



    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent mdkKey) {
        int key = mdkKey.key(), scanCode = mdkKey.keycode(), modifiers = mdkKey.modifiers();

        switch (key) {

            case com.mojang.blaze3d.platform.InputConstants.KEY_LEFT -> yaw += .15;

            case com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT -> yaw -= .15;

            case com.mojang.blaze3d.platform.InputConstants.KEY_UP -> pitch = Math.min(1.55, pitch + .13);

            case com.mojang.blaze3d.platform.InputConstants.KEY_DOWN -> pitch = Math.max(-.08, pitch - .13);

            case com.mojang.blaze3d.platform.InputConstants.KEY_EQUALS, com.mojang.blaze3d.platform.InputConstants.KEY_ADD -> changeZoom(1);

            case com.mojang.blaze3d.platform.InputConstants.KEY_MINUS -> changeZoom(-1);

            default -> { return super.keyPressed(mdkKey); }

        }

        rebuildWorld = true;

        return true;

    }



    private void changeZoom(double amount) {

        zoom = Math.clamp(zoom * Math.pow(1.12, amount), .43, 4.2);

        rebuildWorld = true;

    }



    private boolean inside(double x, double y) {

        return x > 10 && x < width - 10 && y > 34 && y < height - 36;

    }



    @Override public void onClose() { minecraft.gui.setScreen(previous); }



    private record Box(double x, double y, double z, int width, int height, int depth, String id, BlockState state) {}

    private record Polygon(float[] points, double depth, int color) {}



    private record Bounds(double x, double y, double z, double width, double height, double depth) {

        static Bounds around(List<Box> boxes) {

            if (boxes.isEmpty()) return new Bounds(0, 0, 0, 1, 1, 1);

            double x0 = Double.POSITIVE_INFINITY, y0 = Double.POSITIVE_INFINITY, z0 = Double.POSITIVE_INFINITY;

            double x1 = Double.NEGATIVE_INFINITY, y1 = Double.NEGATIVE_INFINITY, z1 = Double.NEGATIVE_INFINITY;

            for (var box : boxes) {

                x0 = Math.min(x0, box.x);

                y0 = Math.min(y0, box.y);

                z0 = Math.min(z0, box.z);

                x1 = Math.max(x1, box.x + box.width);

                y1 = Math.max(y1, box.y + box.height);

                z1 = Math.max(z1, box.z + box.depth);

            }

            return new Bounds((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2, x1 - x0, y1 - y0, z1 - z0);

        }

    }

}

