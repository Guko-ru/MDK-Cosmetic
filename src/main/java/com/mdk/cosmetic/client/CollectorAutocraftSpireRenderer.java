package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorAutocraftSpireBlockEntity;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorMeteorAssembly;
import com.mdk.cosmetic.CollectorResonanceData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static com.mdk.cosmetic.client.CollectorMachineMesh.conduit;
import static com.mdk.cosmetic.client.CollectorMachineMesh.quad;
import static com.mdk.cosmetic.client.CollectorMachineMesh.spark;

final class CollectorAutocraftSpireRenderer implements BlockEntityRenderer<CollectorAutocraftSpireBlockEntity> {
    private static final Vec3 EMITTER = new Vec3(.5, 2.882, .5);
    private final ItemRenderer items;

    CollectorAutocraftSpireRenderer(BlockEntityRendererProvider.Context context) {
        items = context.getItemRenderer();
    }

    @Override public int getViewDistance() { return 72; }

    public AABB getRenderBoundingBox(CollectorAutocraftSpireBlockEntity tower) {
        return new AABB(tower.getBlockPos()).expandTowards(0, 2, 0).inflate(3.5, 0, 3.5);
    }

    @Override
    public void render(CollectorAutocraftSpireBlockEntity tower, float partial, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, net.minecraft.world.phys.Vec3 camera) {
        var level = tower.getLevel();
        if (level == null) return;
        double time = level.getGameTime() + partial;
        var corePos = tower.core();
        var coreEntity=corePos==null ? null : CollectorShipRenderer.renderingShip()
                ? CollectorShipRenderer.renderedEntity(corePos) : level.getBlockEntity(corePos);
        CollectorResonanceData resonance = corePos != null
                && coreEntity instanceof CollectorMemoryCoreBlockEntity core
                && core.resonance().powered() ? core.resonance() : null;
        boolean active = resonance != null;
        double rate = time * .002;
        int color = active ? resonance.palette(rate) : 0x554266;
        int secondary = active ? resonance.palette(rate + .18) : 0x332742;
        double elapsed = tower.start() < 0 ? -1 : time - tower.start();
        boolean casting = active && elapsed >= 0 && elapsed < CollectorMeteorAssembly.DURATION;
        double bob = active ? Math.sin(time * .10) * .078 : 0;

        var facets = buffers.getBuffer(CollectorMachineRenderTypes.SURFACE);
        crystal(pose, facets, 1.505 + bob, .179, -.214, 0, .229,
                active ? time * .038 : Math.PI * .25, color, active);
        crystal(pose, facets, 2.735, .172, -.213, -.107, .248, Math.PI * .25, secondary, active);

        if (!active) return;
        var glow = buffers.getBuffer(CollectorMachineRenderTypes.ENERGY);
        float pulse = (float) (.73 + .17 * Math.sin(time * .091));
        socketLights(pose, glow, resonance, rate, pulse);
        orbit(pose, glow, resonance, time, 1.49 + bob * .45);
        spark(pose, glow, .5, 1.55 + bob, .5, casting ? .32 : .24, color, pulse);
        spark(pose, glow, EMITTER.x, EMITTER.y, EMITTER.z, casting ? .27 : .17, secondary, pulse);
        if (casting) drawCast(tower, pose, buffers, overlay, resonance, elapsed, time);
    }

    private static void crystal(PoseStack pose, VertexConsumer facets, double center, double radius,
            double bottom, double lowerRim, double top, double angle, int color, boolean active) {
        Vec3 tip = new Vec3(.5, center + top, .5);
        Vec3 foot = new Vec3(.5, center + bottom, .5);
        Vec3[] rim = new Vec3[4];
        for (int i = 0; i < rim.length; i++) {
            double at = angle + i * Math.PI / 2;
            rim[i] = new Vec3(.5 + Math.cos(at) * radius, center, .5 + Math.sin(at) * radius);
        }
        double[] shade = {.70, .94, .48, .80};
        int bright = CollectorResonanceData.mix(color, 0xFFFFFF, active ? .34 : .12);
        int dark = CollectorResonanceData.mix(color, 0x130B1E, .45);
        float alpha = active ? .95F : 1;
        for (int i = 0; i < rim.length; i++) {
            Vec3 a = rim[i], b = rim[(i + 1) % rim.length];
            int face = CollectorResonanceData.mix(dark, bright, shade[i]);
            quad(pose, facets, vertices(a, b, tip, tip), new int[]{face, face, bright, bright}, alpha);
            if (lowerRim < 0) {
                Vec3 downA = a.add(0, lowerRim, 0), downB = b.add(0, lowerRim, 0);
                quad(pose, facets, vertices(downA, downB, b, a), new int[]{dark, dark, face, face}, alpha);
                a = downA;
                b = downB;
            }
            quad(pose, facets, vertices(foot, foot, b, a), new int[]{dark, dark, face, face}, alpha);
        }
    }

    private static double[][] vertices(Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
        return new double[][]{{a.x, a.y, a.z}, {b.x, b.y, b.z}, {c.x, c.y, c.z}, {d.x, d.y, d.z}};
    }

    private static void socketLights(PoseStack pose, VertexConsumer glow, CollectorResonanceData resonance,
            double phase, float pulse) {
        for (var d : Direction.Plane.HORIZONTAL) {
            pose.pushPose();
            pose.translate(.5, 0, .5);
            pose.mulPose(Axis.YP.rotationDegrees(180 - d.toYRot()));
            int accent = resonance.palette(phase + d.ordinal() * .041);
            int pale = CollectorResonanceData.mix(accent, 0xFFFFFF, .37);
            // The rune and rectangular lens are inset into their corresponding baked sockets.
            double z = -.402;
            quad(pose, glow, new double[][]{{-.109,.504,z},{0,.621,z},{.109,.504,z},{0,.387,z}},
                    new int[]{accent, pale, accent, accent}, pulse * .47F);
            quad(pose, glow, new double[][]{{-.031,.504,z-.001},{0,.553,z-.001},{.031,.504,z-.001},{0,.455,z-.001}},
                    new int[]{accent, pale, accent, pale}, pulse);
            z = -.433;
            quad(pose, glow, new double[][]{{-.042,2.286,z},{-.042,2.410,z},{.042,2.410,z},{.042,2.286,z}},
                    new int[]{accent, pale, pale, accent}, pulse);
            pose.popPose();
        }
        int color = resonance.palette(phase + .2);
        for (double x : new double[]{.252, .748}) for (double z : new double[]{.252, .748}) {
            conduit(pose, glow, x, 1.175, z, x, 1.828, z, color, pulse * .5F);
        }
    }

    private static void orbit(PoseStack pose, VertexConsumer glow, CollectorResonanceData resonance, double time, double y) {
        for (int i = 0; i < 18; i++) {
            double phase = i / 18.0;
            double first = time * .051 + phase * Math.PI * 2;
            double last = first + .225;
            double height = y + Math.sin(first - time * .013) * .102;
            double endHeight = y + Math.sin(last - time * .013) * .102;
            int color = resonance.palette(time * .002 + phase * .42);
            if (i % 6 == 0) {
                spark(pose, glow, .5 + Math.cos(first) * .36, height, .5 + Math.sin(first) * .36, .035, color, .85F);
            } else {
                conduit(pose, glow, .5 + Math.cos(first) * .36, height, .5 + Math.sin(first) * .36,
                        .5 + Math.cos(last) * .36, endHeight, .5 + Math.sin(last) * .36, color, .66F);
            }
        }
    }

    private void drawCast(CollectorAutocraftSpireBlockEntity tower, PoseStack pose, MultiBufferSource buffers, int overlay,
            CollectorResonanceData resonance, double elapsed, double time) {
        var pos = tower.getBlockPos();
        var core = tower.core();
        if (core == null) return;
        int dx = Integer.compare(pos.getX(), core.getX()), dz = Integer.compare(pos.getZ(), core.getZ());
        var glow = buffers.getBuffer(CollectorMachineRenderTypes.ENERGY);
        for (int slot = 0; slot < 9; slot++) {
            if (tower.item(slot).isEmpty()) continue;
            double age = elapsed - (8 + slot * 7);
            if (age < 0 || age > 36) continue;
            int lateral = slot % 3 - 1;
            Vec3 destination = new Vec3(.5 - dx * 2.47 + dz * lateral, 3.5 - slot / 3,
                    .5 - dz * 2.47 + dx * lateral);
            int color = resonance.palette(time * .003 + slot * .061);
            double travel = Math.clamp((age - 2) / 25, 0, 1);
            float alpha = (float) Math.min(1, Math.min(age / 4, (36 - age) / 6));
            conduit(pose, glow, EMITTER.x, EMITTER.y, EMITTER.z,
                    destination.x, destination.y, destination.z, color, alpha * .72F);
            var marker = EMITTER.lerp(destination, travel);
            spark(pose, glow, marker.x, marker.y, marker.z, .093, color, alpha);
            if (age >= 24) spark(pose, glow, destination.x, destination.y, destination.z, .16, color, alpha);
        }
        for (int slot = 0; slot < 9; slot++) {
            var item = tower.item(slot);
            double age = elapsed - (8 + slot * 7);
            if (item.isEmpty() || age < 2 || age > 30) continue;
            int lateral = slot % 3 - 1;
            var target = new Vec3(.5 - dx * 2.47 + dz * lateral, 3.5 - slot / 3, .5 - dz * 2.47 + dx * lateral);
            var marker = EMITTER.lerp(target, Math.clamp((age - 2) / 25, 0, 1));
            float size = (float) (.21 * Math.min(1, Math.min((age - 2) / 4, (30 - age) / 5)));
            pose.pushPose();
            pose.translate(marker.x, marker.y, marker.z);
            pose.mulPose(Axis.YP.rotationDegrees((float) time * 6 + slot * 30));
            pose.scale(size, size, size);
            items.renderStatic(item, ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT, overlay,
                    pose, buffers, tower.getLevel(), slot);
            pose.popPose();
        }
    }
}
