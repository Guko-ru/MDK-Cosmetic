package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyMotionLibrary;
import com.mdk.cosmetic.client.eyes.EyeTexturePainter;
import com.mdk.cosmetic.client.eyes.SkinOverlays;
import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;

final class SkinOverlayReview {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "qa/jointed_skin");
    private static final String PEER = "SkinReviewPeer";

    static boolean run(LegacyClientContext context) {
        return CreatePackLanReview.runPair(context, PEER, server -> {},
                (c, server, f) -> {
                    visual(c);
                    OrbitFacingLanCheck.host(c, server, f);
                    ArmorVisibilityReview.host(c, server, f);
                    FirstPersonBodyReview.host(c, server, f);
                },
                (c, f) -> {
                    visual(c);
                    OrbitFacingLanCheck.guest(c, f);
                    ArmorVisibilityReview.guest(c, f);
                    FirstPersonBodyReview.guest(c, f);
                },
                () -> context.worldBuilder().create());
    }

    private static void visual(LegacyClientContext context) {
        boolean external = context.computeOnClient(mc -> SkinOverlays.thirdPartyPresent());
        try {
            context.runOnClient(mc -> {
                mc.getTextureManager().register(TEXTURE, new DynamicTexture(testTexture()));
                verifyMeshes(mc, external);
                if (external) {
                    // The pack uses baked fast meshes. Exercise the feature renderer's pixel meshes in this same client.
                    withExternalSettings(false, () -> verifyMeshes(mc, true));
                }
                mc.setScreen(new Preview(player(mc, PlayerSkin.Model.WIDE)));
            });
            context.waitTicks(18);
            context.takeScreenshot(external ? "skin-lotus-external" : "skin-lotus-native");
            LoggerFactory.getLogger("mdkcosmetic-test").info(
                    "MDK_SKIN_LAYERS_OK native={} wide slim left/right knee, elbow, layer toggle and real captured vertices", !external);
        } finally {
            context.runOnClient(mc -> {
                if (mc.screen instanceof Preview) mc.setScreen(null);
                pose(null, null);
                mc.getTextureManager().release(TEXTURE);
            });
        }
    }

    private static void verifyMeshes(Minecraft mc, boolean external) {
        for (PlayerSkin.Model size : PlayerSkin.Model.values()) {
            var actor = player(mc, size);
            // Warm the external provider and capture its normal appearance before checking the bend.
            var upright = capture(mc, actor, null);
            var lotus = capture(mc, actor, lotus());
            var near = select(lotus, 8, 12, 48, 52);
            var log = LoggerFactory.getLogger("mdkcosmetic-test");
            log.info("MDK_SKIN_MESH_PROBE native={} model={} vertices={} sole={} initial={}",
                    !external, size, lotus.size(), near.size(), select(upright, 8, 12, 48, 52).size());
            if (!external) check(near.size() >= 16, "Near pants had only a flat quad");
            else {
                var model = ((PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(actor)).getModel();
                check(externalMesh(actor) || externalMesh(model.leftPants), "No external pants mesh was loaded");
            }
            assertContact("left leg", lotus, 24, 28, 8, 12, 48, 52);
            assertContact("right leg", lotus, 8, 12, 8, 12, 16, 20, 32);
            int armWidth = size == PlayerSkin.Model.SLIM ? 3 : 4;
            assertContact("left arm", lotus, 36 + armWidth, 36 + 2 * armWidth,
                    52 + armWidth, 52 + 2 * armWidth, 48, 52);
            var resting = center(upright, 8, 12, 48, 52);
            var bent = center(lotus, 8, 12, 48, 52);
            check(resting.distance(bent) > .3, "The lower overlay did not change pose");
            actor.layers((byte) 111);
            check(select(capture(mc, actor, lotus()), 8, 12, 48, 52).isEmpty(), "Left pants toggle leaked geometry");
            actor.layers((byte) 127);
            var flat = capture(mc, actor, lotus(), BodyClient.View.DEFAULT.skin3d(false));
            check(select(flat, 8, 12, 48, 52).size() == 4, "Disabling volume restores the flat pants face");
            actor.setPos(actor.position().add(150, 0, 0));
            var distant = capture(mc, actor, lotus());
            check(select(distant, 8, 12, 48, 52).size() == 4, "The distant skin must use one flat face");
            check(center(flat, 8, 12, 48, 52).distance(center(distant, 8, 12, 48, 52)) < .002f,
                    "Volume preference uses the same pose and geometry as the flat distance fallback");
        }
    }

    private static void withExternalSettings(boolean fast, Runnable checks) {
        try {
            Object config = Class.forName("dev.tr7zw.skinlayers.SkinLayersModBase").getField("config").get(null);
            var fastRender = config.getClass().getField("fastRender");
            var compatibility = config.getClass().getField("compatibilityMode");
            boolean savedFast = fastRender.getBoolean(config), savedCompat = compatibility.getBoolean(config);
            try {
                fastRender.setBoolean(config, fast);
                compatibility.setBoolean(config, fast);
                checks.run();
            } finally {
                fastRender.setBoolean(config, savedFast);
                compatibility.setBoolean(config, savedCompat);
            }
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static NativeImage testTexture() {
        var image = new NativeImage(64, 64, true);
        for (var rect : new int[][]{{0,0,32,16},{0,16,64,32},{16,48,48,64}})
            fill(image, rect[0], rect[1], rect[2], rect[3], 0xff4d382f);
        fill(image, 8, 8, 16, 16, 0xff94bcde);
        fill(image, 9, 11, 11, 12, 0xff503683);
        fill(image, 13, 11, 15, 12, 0xff503683);
        for (int oy : new int[]{32, 48}) {
            fill(image, 0, oy, 16, oy + 4, 0xff4acbff);
            fill(image, 0, oy + 11, 16, oy + 16, 0xffebecff);
            fill(image, 2, oy + 10, 14, oy + 11, 0xff9e52e3);
            fill(image, 5, oy + 8, 8, oy + 10, 0xff9e52e3);
        }
        fill(image, 40, 32, 56, 36, 0xff4acbff);
        fill(image, 40, 42, 56, 46, 0xff9e52e3);
        fill(image, 48, 48, 64, 52, 0xff4acbff);
        fill(image, 48, 57, 64, 63, 0xff9e52e3);
        fill(image, 20, 38, 36, 41, 0xffa25ded);
        fill(image, 21, 42, 26, 44, 0xffc8a0ff);
        fill(image, 40, 0, 48, 4, 0xff92c8f5);
        fill(image, 32, 8, 64, 10, 0xff4acbff);
        return image;
    }

    private static void fill(NativeImage image, int x1, int y1, int x2, int y2, int color) {
        int rgba = EyeTexturePainter.rgba(color);
        for (int y = y1; y < y2; y++) for (int x = x1; x < x2; x++) image.setPixelRGBA(x, y, rgba);
    }

    private static ModelSubject player(Minecraft mc, PlayerSkin.Model kind) {
        var actor = new ModelSubject(mc, kind);
        actor.setPos(mc.player.position());
        actor.layers((byte) 127);
        return actor;
    }

    private static final class ModelSubject extends RemotePlayer {
        private final PlayerSkin.Model kind;
        ModelSubject(Minecraft mc, PlayerSkin.Model kind) {
            super(mc.level, new GameProfile(UUID.randomUUID(), "SkinCapture"));
            this.kind = kind;
        }
        @Override public PlayerSkin getSkin() { return new PlayerSkin(TEXTURE, null, null, null, kind, false); }
        void layers(byte value) { getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, value); }
    }

    private static boolean externalMesh(Object owner) {
        for (String method : new String[]{"getLeftLegMesh", "getInjectedMesh"}) {
            try {
                if (owner.getClass().getMethod(method).invoke(owner) != null) return true;
            } catch (NoSuchMethodException ignored) {
                // Skin Layers stores the mesh on the player or the model part.
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        }
        return false;
    }

    private static BodyMotionLibrary.Clip lotus() {
        try {
            var get = BodyMotionLibrary.class.getDeclaredMethod("get", BodyMotionLibrary.Group.class, String.class);
            get.setAccessible(true);
            return (BodyMotionLibrary.Clip) java.util.Objects.requireNonNull(get.invoke(null, BodyMotionLibrary.Group.LOCOMOTION, "lotus_flight"));
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static void pose(RemotePlayer actor, BodyMotionLibrary.Clip clip) {
        pose(actor, clip, BodyClient.View.DEFAULT);
    }

    private static void pose(RemotePlayer actor, BodyMotionLibrary.Clip clip, BodyClient.View settings) {
        try {
            var method = BodyClient.class.getDeclaredMethod("preview", net.minecraft.world.entity.LivingEntity.class,
                    int.class, BodyMotionLibrary.Clip.class, float.class, BodyClient.View.class);
            method.setAccessible(true);
            method.invoke(null, actor, BodyNetwork.ALL, clip, .42f, settings);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static List<Vertex> capture(Minecraft mc, RemotePlayer actor, BodyMotionLibrary.Clip clip) {
        return capture(mc, actor, clip, BodyClient.View.DEFAULT);
    }

    private static List<Vertex> capture(Minecraft mc, RemotePlayer actor, BodyMotionLibrary.Clip clip, BodyClient.View view) {
        pose(actor, clip, view);
        var renderer = (PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(actor);
        var capture = new Capture();
        renderer.render(actor, 0, .5f, new PoseStack(), type -> capture, LightTexture.FULL_BRIGHT);
        return List.copyOf(capture.vertices);
    }

    private static void assertContact(String part, List<Vertex> vertices, int baseMin, int baseMax,
                                      int layerMin, int layerMax, int startV, int endV) {
        assertContact(part, vertices, baseMin, baseMax, layerMin, layerMax, startV, endV, startV);
    }

    private static void assertContact(String part, List<Vertex> vertices, int baseMin, int baseMax,
                                      int layerMin, int layerMax, int startV, int endV, int layerV) {
        Vector3f base = center(vertices, baseMin, baseMax, startV, endV);
        Vector3f layer = center(vertices, layerMin, layerMax, layerV, layerV + endV - startV);
        check(base.distance(layer) < .15, part + " sole/palm floats away by " + base.distance(layer));
    }

    private static List<Vertex> select(List<Vertex> vertices, int u0, int u1, int v0, int v1) {
        var subset = new ArrayList<Vertex>();
        for (int i = 0; i + 3 < vertices.size(); i += 4) {
            var face = vertices.subList(i, i + 4);
            float u = 0, v = 0;
            for (var vertex : face) {
                u += vertex.u * .25f;
                v += vertex.v * .25f;
            }
            if (u > u0 && u < u1 && v > v0 && v < v1) subset.addAll(face);
        }
        return subset;
    }

    private static Vector3f center(List<Vertex> vertices, int u0, int u1, int v0, int v1) {
        var subset = select(vertices, u0, u1, v0, v1);
        check(!subset.isEmpty(), "No sampled UV vertices at " + u0 + "," + v0);
        var sum = new Vector3f();
        for (var v : subset) sum.add(v.pos);
        return sum.div(subset.size());
    }

    private static void check(boolean pass, String reason) { if (!pass) throw new AssertionError(reason); }
    private record Vertex(Vector3f pos, float u, float v) {}

    private static final class Capture implements VertexConsumer {
        private final List<Vertex> vertices = new ArrayList<>();
        private Vector3f current = new Vector3f();
        @Override public VertexConsumer addVertex(float x, float y, float z) { current = new Vector3f(x, y, z); return this; }
        @Override public VertexConsumer setUv(float u, float v) { vertices.add(new Vertex(current, u * 64, v * 64)); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    private static final class Preview extends Screen {
        private final RemotePlayer actor;
        Preview(RemotePlayer actor) { super(Component.literal("Overlay Review")); this.actor = actor; }
        @Override public void render(GuiGraphics graphics, int mx, int my, float partial) {
            graphics.fill(0, 0, width, height, 0xff1c1928);
            pose(actor, lotus());
            InventoryScreen.renderEntityInInventory(graphics, width/2, height/2, Math.min(width, height)/3,
                    new Vector3f(0, .82f, 0), new Quaternionf().rotateZ((float)Math.PI).rotateY(2.70f).rotateX(-.16f),
                    new Quaternionf(), actor);
        }
        @Override public boolean isPauseScreen() { return false; }
    }

    private SkinOverlayReview() {}
}

