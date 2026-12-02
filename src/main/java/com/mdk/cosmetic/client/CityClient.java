package com.mdk.cosmetic.client;

import net.minecraft.client.renderer.rendertype.RenderTypes;

import com.mdk.cosmetic.city.CityPayload;
import com.mdk.cosmetic.city.ShardCityPiece;
import com.mdk.cosmetic.client.ForgeGuiEvent;
import com.mdk.cosmetic.progression.ActorSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import org.joml.Vector3f;




public final class CityClient {

    private static final DustParticleOptions RED_MIST = new DustParticleOptions(net.minecraft.util.ARGB.colorFromFloat(1, .64f, .074f, .13f), 3.6f);

    private static final DustParticleOptions BLUE_MIST = new DustParticleOptions(net.minecraft.util.ARGB.colorFromFloat(1, .12f, .44f, .67f), 3.1f);

    private static final RandomSource RANDOM = RandomSource.create();

    private static CityPayload city;

    private static Object previousLevel;

    private static long syncedAt, firstInjury, flashEnd;

    private static int flashScene;



    private CityClient() {}



    public static void register(BusGroup bus) {

        net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers.BUS.addListener(CityHumanoidRenderer::register);


        CityMapCompatibility.register();

        net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(CityClient::tick);

        net.minecraftforge.client.event.ViewportEvent.RenderFog.BUS.addListener((java.util.function.Predicate<net.minecraftforge.client.event.ViewportEvent.RenderFog>)CityClient::fog);

        net.minecraftforge.client.event.ViewportEvent.ComputeFogColor.BUS.addListener(CityClient::color);

        com.mdk.cosmetic.client.ForgeGuiEvent.Post.BUS.addListener(CityClient::hud);

        com.mdk.cosmetic.client.RenderLevelStageEvent.BUS.addListener(CityClient::distantMist);

        com.mdk.cosmetic.client.RenderLevelStageEvent.BUS.addListener(CityClient::compositeMist);

    }



    public static void receive(CityPayload state) {

        var mc = Minecraft.getInstance();

        if (mc.level == null || state.tier() < 0) {

            city = null;

            return;

        }

        syncedAt = mc.level.getGameTime();

        if (state.injured() && (city == null || !city.injured() || !city.center().equals(state.center()))) firstInjury = syncedAt;

        if (state.flash() > 0) {

            flashScene = state.flash();

            flashEnd = syncedAt + 5;

        }

        city = state;

        CityMapCompatibility.closeOpenMap(mc);

    }



    private static void tick(ClientTickEvent.Post event) {

        var mc = Minecraft.getInstance();

        if (previousLevel != mc.level) {

            previousLevel = mc.level;

            city = null;

            flashEnd = 0;

        }

        if (mc.level == null || mc.player == null || city == null) return;

        long time = mc.level.getGameTime();

        if (time - syncedAt > 30) {

            city = null;

            return;

        }



        CityMapCompatibility.closeOpenMap(mc);

        if (time % 6 == 0) driftMist(mc);

        if (city.tier() == 0 && city.injured() && (time - firstInjury) % 145 == 20) {

            var sound = switch (RANDOM.nextInt(4)) {

                case 0 -> ActorSounds.CITIZEN.get();

                case 1 -> ActorSounds.SCOFF.get();

                case 2 -> SoundEvents.WOODEN_DOOR_CLOSE;

                default -> SoundEvents.BELL_BLOCK;

            };

            mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, .55f + RANDOM.nextFloat() * .3f, .31f));

        }

    }



    private static void driftMist(Minecraft mc) {

        var center = city.center();

        double playerX = mc.player.getX() - center.getX(), playerZ = mc.player.getZ() - center.getZ();

        int radius = city.radius();

        var mist = city.tier() == 0 ? RED_MIST : BLUE_MIST;

        int samples = city.tier() >= 2 ? 7 : 33;

        boolean eastWest = Math.abs(playerX) > Math.abs(playerZ);

        for (int i = 0; i < samples; i++) {

            double along = (RANDOM.nextDouble() - .5) * 2 * radius;

            double depth = (RANDOM.nextDouble() - .5) * 17;

            double dx = eastWest ? Math.copySign(radius - 2, playerX) + depth : along;

            double dz = eastWest ? along : Math.copySign(radius - 2, playerZ) + depth;

            if (city.inside()) {

                dx = Mth.clamp(playerX + (RANDOM.nextDouble() - .5) * 36, -radius, radius);

                dz = Mth.clamp(playerZ + (RANDOM.nextDouble() - .5) * 36, -radius, radius);

            }

            double y = center.getY() + .6 + RANDOM.nextDouble() * (city.inside() ? 4.8 : 15.0);

            mc.level.addAlwaysVisibleParticle(mist, true, center.getX() + dx, y, center.getZ() + dz, 0, .01, 0);

        }

    }



    private static void distantMist(com.mdk.cosmetic.client.RenderLevelStageEvent event) {

        if (event.getStage() != com.mdk.cosmetic.client.RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES

                || city == null || city.inside()) return;

        var mc = Minecraft.getInstance();

        if (mc.level == null) return;

        var view = event.getCamera().position();

        var center = city.center();

        float amount = city.tier() == 0 ? .32f : city.tier() == 1 ? .22f : .055f;

        float red = city.tier() == 0 ? .54f : .18f;

        float green = city.tier() == 0 ? .10f : .42f;

        float blue = city.tier() == 0 ? .14f : .63f;

        var type = net.minecraft.client.renderer.rendertype.RenderTypes.debugQuads();

        var buffers = new com.mdk.cosmetic.client.DeferredGeometry(event.submissions());

        var out = buffers.getBuffer(type);

        var poses = com.mdk.cosmetic.client.ForgeRenderStage.poses(event);

        poses.pushPose();

        poses.translate(center.getX() - view.x, center.getY() - view.y, center.getZ() - view.z);

        var pose = poses.last();

        double time = (mc.level.getGameTime() % 24000) / 45.0;

        int radius = city.radius();

        for (int layer = 0; layer < 5; layer++) {

            float edge = radius + 3 - layer * 4;

            for (int side = 0; side < 4; side++) {

                for (int cell = 0; cell < 14; cell++) {

                    float a = -edge + 2 * edge * cell / 14;

                    float b = -edge + 2 * edge * (cell + 1) / 14;

                    float crestA = 17 + (float) Math.sin(cell * .43 + layer + side + time) * 5;

                    float crestB = 17 + (float) Math.sin((cell + 1) * .43 + layer + side + time) * 5;

                    float density = amount * (.26f + .14f * (float) Math.sin(cell * .74 + layer - time));

                    mistVertex(out, pose, side, edge, a, 0, red, green, blue, density * .3f);

                    mistVertex(out, pose, side, edge, b, 0, red, green, blue, density * .3f);

                    mistVertex(out, pose, side, edge, b, 8, red, green, blue, density);

                    mistVertex(out, pose, side, edge, a, 8, red, green, blue, density);

                    mistVertex(out, pose, side, edge, a, 8, red, green, blue, density);

                    mistVertex(out, pose, side, edge, b, 8, red, green, blue, density);

                    mistVertex(out, pose, side, edge, b, crestB, red, green, blue, 0);

                    mistVertex(out, pose, side, edge, a, crestA, red, green, blue, 0);

                }

            }

        }

        buffers.flush(type);

        poses.popPose();

    }



    private static void mistVertex(com.mojang.blaze3d.vertex.VertexConsumer out,

            com.mojang.blaze3d.vertex.PoseStack.Pose pose, int side, float edge, float along, float y,

            float red, float green, float blue, float alpha) {

        float sign = (side & 1) == 0 ? 1 : -1;

        float x = side < 2 ? edge * sign : along;

        float z = side < 2 ? along : edge * sign;

        out.addVertex(pose, x, y, z).setColor(red, green, blue, alpha);

    }



    private static float intensity() {

        if (city == null) return 0;

        if (city.inside()) return 1;

        var player = Minecraft.getInstance().player;

        if (player == null) return 0;

        BlockPos center = city.center();

        double distance = Math.max(Math.abs(player.getX() - center.getX()), Math.abs(player.getZ() - center.getZ())) - city.radius();

        return Mth.clamp((float) (1 - distance / ShardCityPiece.FOG_APPROACH), 0, 1);

    }



    private static boolean fog(ViewportEvent.RenderFog event) {
        boolean canceled = false;
        listener: {
            float amount = intensity();
    
            if (amount <= 0 || city.tier() >= 2 || event.getType() != FogType.NONE) break listener;
    
            float target = city.tier() == 0 ? 10 : 56;
    
            float currentFar = event.getFarPlaneDistance();
    
            if (currentFar <= 0) break listener;
    
            float far = Math.min(currentFar, Mth.lerp(amount, currentFar, target));
    
            event.setNearPlaneDistance(Math.min(far - 1, Mth.lerp(amount, event.getNearPlaneDistance(), city.tier() == 0 ? 1 : 13)));
    
            event.setFarPlaneDistance(far);
    
            event.getData().skyEnd = Math.min(event.getData().skyEnd, far);
            event.getData().cloudEnd = Math.min(event.getData().cloudEnd, far);
    
            canceled = true;
    
        
        }
        return canceled;
    }



    private static void color(ViewportEvent.ComputeFogColor event) {

        float amount = intensity();

        if (amount <= 0 || event.getCamera().getFluidInCamera() != FogType.NONE) return;

        amount *= city.tier() >= 2 ? .13f : .94f;

        boolean red = city.tier() == 0;

        event.setRed(Mth.lerp(amount, event.getRed(), red ? .33f : .11f));

        event.setGreen(Mth.lerp(amount, event.getGreen(), red ? .065f : .24f));

        event.setBlue(Mth.lerp(amount, event.getBlue(), red ? .09f : .38f));

    }



    public static boolean mapsObscured() { return city != null && city.tier() == 0 && intensity() > 0; }



    public static boolean restrictsVisibility() { return city != null && city.tier() < 2 && intensity() > 0; }



    private static void compositeMist(com.mdk.cosmetic.client.RenderLevelStageEvent event) {

        if (event.getStage() != com.mdk.cosmetic.client.RenderLevelStageEvent.Stage.AFTER_LEVEL

                || city == null || city.tier() >= 2 || event.getCamera().getFluidInCamera() != FogType.NONE) return;

        boolean red = city.tier() == 0;

        CityMistComposite.render(event, intensity(), red ? 1 : 13, red ? 10 : 56,

                red ? .33f : .11f, red ? .065f : .24f, red ? .09f : .38f, false);

    }



    private static void hud(ForgeGuiEvent.Post event) {

        var mc = Minecraft.getInstance();

        if (city == null || intensity() <= 0 || mc.level == null || mc.player == null) return;

        GuiGraphicsExtractor g = event.getGuiGraphics();

        long time = mc.level.getGameTime();

        int w = g.guiWidth(), h = g.guiHeight();

        if (city.tier() > 0) {

            if (city.tier() == 1 && time % 40 < 4) distortion(g, w, h, time, false);

            return;

        }

        if (!city.injured()) return;

        if (time < flashEnd) memory(g, w, h, flashScene);

        else if ((time - firstInjury) % 40 < 5) distortion(g, w, h, time, true);

    }



    private static void distortion(GuiGraphicsExtractor g, int w, int h, long time, boolean strong) {

        var random = RandomSource.create(time / 40 * 55213);

        int bands = strong ? 3 + random.nextInt(10) : 3;

        for (int i = 0; i < bands; i++) {

            int y = random.nextInt(h);

            int x = random.nextInt(Math.max(1, w / 3));

            int width = w / 3 + random.nextInt(Math.max(1, w / 2));

            int color = strong ? (i % 3 == 0 ? 0x665e122e : 0x510d0714) : 0x20199dcb;

            g.fill(x, y, Math.min(w, x + width), Math.min(h, y + 1 + random.nextInt(strong ? 9 : 2)), color);

            if (strong) g.fill(Math.max(0, x - 5), y + 1, Math.min(w, x + width / 2), y + 2, 0x3291d5ff);

        }

    }



    /** Temporary recollections drawn in the game's pixel style while the final frames are prepared. */

    private static void memory(GuiGraphicsExtractor g, int w, int h, int scene) {

        var random = RandomSource.create(scene * 92431L);

        int sky = scene == 1 ? 0xff8a4437 : scene == 2 ? 0xff4b5675 : 0xff766649;

        int gold = scene == 1 ? 0xffedc589 : 0xffd3c79c;

        int horizon = h * 2 / 3;

        g.fillGradient(0, 0, w, horizon, sky, gold);

        g.fill(0, horizon, w, h, 0xff2c2029);

        g.fill(w * 3 / 5, h / 9, w * 3 / 5 + h / 6, h / 9 + h / 6, gold);

        for (int x = -15; x < w; ) {

            int width = 13 + random.nextInt(Math.max(13, w / 11));

            int roof = horizon - 20 - random.nextInt(Math.max(20, h / 3));

            g.fill(x, roof, x + width, horizon, 0xff332833);

            g.fill(x - 2, roof - 3, x + width + 2, roof + 1, 0xff231c29);

            for (int column = x + 5; column + 4 < x + width; column += 10)

                for (int y = roof + 10; y < horizon - 4; y += 12)

                    if (random.nextBoolean()) g.fill(column, y, column + 3, y + 5, gold);

            x += width + 2;

        }

        g.fillGradient(0, h - 16, w, h, 0x00251b28, 0xc0251b28);

    }

}



