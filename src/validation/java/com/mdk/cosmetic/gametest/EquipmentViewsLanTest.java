package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CinderRegistry;
import com.mdk.cosmetic.CollectorEquipmentData;
import com.mdk.cosmetic.CollectorEquipmentMenu;
import com.mdk.cosmetic.CollectorStyleNetwork;
import com.mdk.cosmetic.CollectorSwordProgress;
import com.mdk.cosmetic.client.CollectorStyleClient;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

public final class EquipmentViewsLanTest {
    private static String smokeOwner;
    private static int smoke, hearts;

    public static void observeSmoke(ParticleOptions type, double x, double y, double z) {
        if (smokeOwner == null || type != ParticleTypes.LARGE_SMOKE && type != ParticleTypes.HEART) return;
        var world = Minecraft.getInstance().level;
        if (world != null && world.players().stream().anyMatch(player -> player.getScoreboardName().equals(smokeOwner)
                && player.distanceToSqr(x, y, z) < 3.5)) {
            if (type == ParticleTypes.HEART) hearts++;
            else smoke++;
        }
    }

    static boolean run(LegacyClientContext ctx) {
        return LanClientFixture.runIfRequested(ctx, "MDK_EQUIPMENT_VIEWS_LAN", "expressionsClient",
                "equipment-views", "GearPeer", server -> {}, EquipmentViewsLanTest::host, EquipmentViewsLanTest::guest);
    }

    @SuppressWarnings("unchecked")
    private static CollectorStyleNetwork.Visual visual(AbstractClientPlayer player) {
        try {
            var field = CollectorStyleClient.class.getDeclaredField("VISUALS");
            field.setAccessible(true);
            return ((Map<UUID, CollectorStyleNetwork.Visual>) field.get(null)).get(player.getUUID());
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void click(Minecraft mc, int x, int y) {
        var screen = mc.screen;
        if (!(screen instanceof com.mdk.cosmetic.client.CollectorEquipmentScreen)) throw new AssertionError("Missing equipment UI");
        float scale = Math.max(.25f, Math.min(1f, Math.min((screen.width - 12f) / 500, (screen.height - 12f) / 308)));
        double mx = (Math.round((screen.width / scale - 500) / 2) + x) * scale;
        double my = (Math.round((screen.height / scale - 308) / 2) + y) * scale;
        if (!screen.mouseClicked(mx, my, 0)) throw new AssertionError("Missing equipment UI action at " + x + ", " + y);
        screen.mouseReleased(mx, my, 0);
    }

    private static void host(LegacyClientContext ctx, LegacyClientContext.Server server, LanClientFixture f) {
        String name = f.read("host");
        server.runOnServer(s -> {
            var actor = s.getPlayerList().getPlayerByName(name);
            var observer = s.getPlayerList().getPlayerByName("GearPeer");
            var level = s.overworld();
            // A level floor and the same daylight skyline for frame comparisons.
            for (var pos : BlockPos.betweenClosed(4, 180, 2, 19, 180, 56)) level.setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState());
            actor.connection.teleport(10.5, 181, 10.5, 0, 0);
            actor.setGameMode(GameType.SURVIVAL);
            actor.getInventory().clearContent();
            observer.setGameMode(GameType.SPECTATOR);
            observer.connection.teleport(13.0, 181.1, 12.75, 131, 12);
            for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
                actor.setItemSlot(slot, new ItemStack(CinderRegistry.item(slot)));
            actor.setItemInHand(InteractionHand.MAIN_HAND, CollectorSwordProgress.create(2));
            actor.setItemInHand(InteractionHand.OFF_HAND, CollectorSwordProgress.create(3));
            CollectorEquipmentData.set(actor, "SwordUnlocked", 4);
            actor.openMenu(new SimpleMenuProvider((id, inv, owner) -> new CollectorEquipmentMenu(id, inv), Component.literal("Gear")));
        });
        f.await(ctx, "equipment menu opened", mc -> mc.player.containerMenu instanceof CollectorEquipmentMenu);
        ctx.runOnClient(mc -> {
            click(mc, 158, 97);   // equipment effect catalogue
            click(mc, 330, 108);  // free Hearts effect
            click(mc, 336, 232);
            click(mc, 466, 25);   // back to equipment
            click(mc, 158, 119);  // weapon appearances
        });
        f.await(ctx, "four unlocked appearance choices on equipment screen", mc -> {
            try {
                var field = CollectorStyleClient.class.getDeclaredField("data");
                field.setAccessible(true);
                return ((net.minecraft.nbt.CompoundTag) field.get(null)).getInt("SwordUnlocked") == 4;
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        });
        ctx.runOnClient(mc -> {
            click(mc, 430, 79); // T4, main hand
            click(mc, 336, 190);
            click(mc, 383, 27); // switch the editing hand
            click(mc, 243, 79); // T1, off hand
            click(mc, 336, 190);
            click(mc, 330, 243); // cross at the back
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.particles().set(net.minecraft.client.ParticleStatus.ALL);
        });
        f.await(ctx, "different main/offhand sword models", mc -> CollectorStyleClient.model(mc.player.getMainHandItem(), mc.player) == 4
                && CollectorStyleClient.model(mc.player.getOffhandItem(), mc.player) == 1 && visual(mc.player).carry() == 1 && visual(mc.player).effect().equals("hearts"));
        ctx.waitTicks(4);
        ctx.takeScreenshot("equipment-independent-skins");
        ctx.runOnClient(mc -> { mc.player.closeContainer(); mc.options.hideGui = true; mc.getToasts().clear(); smokeOwner = name; smoke = hearts = 0; });
        ctx.waitTicks(30);
        f.signal("held");
        f.await(ctx, "peer saw T4+Aqua and smoke", mc -> f.has("peer-held"));
        if (smoke != 0 || hearts != 0) throw new AssertionError("Owner smoke/hearts visible in first person: " + smoke + "/" + hearts);
        ctx.takeScreenshot("equipment-first-standing");
        ctx.runOnClient(mc -> mc.options.keyShift.setDown(true));
        f.await(ctx, "crouched torso at horizon", mc -> mc.player.isCrouching());
        ctx.waitTicks(12);
        ctx.takeScreenshot("equipment-first-crouch");
        ctx.runOnClient(mc -> { mc.player.setXRot(24); mc.player.xRotO = 24; });
        ctx.waitTicks(4);
        ctx.takeScreenshot("equipment-first-crouch-24");
        ctx.runOnClient(mc -> { mc.player.setXRot(48); mc.player.xRotO = 48; });
        ctx.waitTicks(5);
        ctx.takeScreenshot("equipment-first-crouch-down");
        ctx.runOnClient(mc -> { mc.player.setXRot(75); mc.player.xRotO = 75; });
        ctx.waitTicks(4);
        ctx.takeScreenshot("equipment-first-crouch-75");
        ctx.runOnClient(mc -> {
            mc.options.keyShift.setDown(false); mc.player.setXRot(0); mc.player.xRotO = 0;
            mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true);
        });
        try {
            f.await(ctx, "sprinting in T4", mc -> mc.player.isSprinting());
            ctx.waitTicks(4);
            ctx.takeScreenshot("equipment-first-run");
        } finally { ctx.runOnClient(mc -> { mc.options.keyUp.setDown(false); mc.options.keySprint.setDown(false); }); }
        ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        f.await(ctx, "own smoke and selected equipment hearts appeared in F5", mc -> smoke > 0 && hearts > 0);
        ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        server.runOnServer(s -> {
            var actor = s.getPlayerList().getPlayerByName(name);
            actor.connection.teleport(10.5, 181, 10.5, 0, 0);
            s.getPlayerList().getPlayerByName("GearPeer").connection.teleport(10.5, 181.1, 7.35, 0, 10);
        });
        server.runOnServer(s -> {
            var actor = s.getPlayerList().getPlayerByName(name);
            actor.getInventory().setItem(4, actor.getOffhandItem());
            actor.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            actor.getInventory().selected = 2;
            actor.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(2));
        });
        f.signal("back");
        f.await(ctx, "peer saw crossed holsters", mc -> f.has("peer-back"));
        server.runOnServer(s -> {
            var actor = s.getPlayerList().getPlayerByName(name);
            actor.openMenu(new SimpleMenuProvider((id, inv, owner) -> new CollectorEquipmentMenu(id, inv), Component.literal("Gear")));
        });
        f.await(ctx, "equipment menu reopened", mc -> mc.player.containerMenu instanceof CollectorEquipmentMenu);
        ctx.runOnClient(mc -> { click(mc, 158, 119); click(mc, 423, 243); });
        f.await(ctx, "belt mode synchronized", mc -> visual(mc.player).carry() == 2);
        ctx.runOnClient(mc -> mc.player.closeContainer());
        f.signal("belt");
        f.await(ctx, "peer saw both hips", mc -> f.has("peer-belt"));
        server.runOnServer(s -> {
            var actor = s.getPlayerList().getPlayerByName(name);
            actor.getInventory().setItem(4, ItemStack.EMPTY);
        });
        f.signal("removed");
        f.await(ctx, "only one carried weapon on peer", mc -> f.has("peer-removed"));
        server.runOnServer(s -> {
            var actor = s.getPlayerList().getPlayerByName(name);
            var axe = new ItemStack(Items.DIAMOND_AXE);
            axe.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Portside"));
            actor.setItemInHand(InteractionHand.OFF_HAND, axe);
        });
        f.await(ctx, "retained main holster while actual offhand is drawn", mc -> mc.player.getOffhandItem().is(Items.DIAMOND_AXE));
        ctx.waitTicks(6);
        server.runOnServer(s -> {
            var actor = s.getPlayerList().getPlayerByName(name);
            actor.getInventory().setItem(7, actor.getOffhandItem());
            actor.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        });
        f.signal("mixed");
        f.await(ctx, "peer saw the original named axe", mc -> f.has("peer-mixed"));
        RelicViewsLanTest.host(ctx, server, f);
    }

    private static AbstractClientPlayer actor(Minecraft mc, String name) {
        return mc.level.players().stream().filter(p -> p.getScoreboardName().equals(name)).findFirst().orElse(null);
    }

    private static void verifyGuard(Minecraft mc, AbstractClientPlayer actor) {
        var model = ((net.minecraft.client.renderer.entity.player.PlayerRenderer)
                mc.getEntityRenderDispatcher().getRenderer(actor)).getModel();
        var oldMain = actor.getMainHandItem();
        var oldOff = actor.getOffhandItem();
        try {
            for (int tier = 1; tier <= 4; tier++) {
                var stack = CollectorSwordProgress.create(tier);
                final int appearance = tier;
                net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                        stack, tag -> tag.putInt("StylePreview", appearance));
                actor.setItemInHand(InteractionHand.MAIN_HAND, stack);
                actor.setItemInHand(InteractionHand.OFF_HAND, stack.copy());
                float[] previous = new float[2];
                float maxDelta = 0;
                // One full authored 44-tick idle cycle at eight sub-tick sample points.
                for (int frame = 0; frame <= 352; frame++) {
                    model.setupAnim(actor, 0, 0, actor.tickCount + frame * .125f, 0, 0);
                    for (int side = 0; side < 2; side++) {
                        var arm = side == 0 ? model.leftArm : model.rightArm;
                        float angle = arm.getChild("mdk_grip").xRot;
                        if (frame > 0) maxDelta = Math.max(maxDelta, Math.abs(angle - previous[side]));
                        previous[side] = angle;
                    }
                }
                org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_PAIRED_GUARD tier={} maxSubtickGripDegrees={}",
                        tier, Math.toDegrees(maxDelta));
                if (!Float.isFinite(maxDelta) || maxDelta < .000001f || maxDelta > .012)
                    throw new AssertionError("Invalid guard motion in tier " + tier + ": " + Math.toDegrees(maxDelta)
                            + ", crouch=" + actor.isCrouching() + ", sprint=" + actor.isSprinting() + ", grounded=" + actor.onGround()
                            + ", flags=" + com.mdk.cosmetic.client.eyes.BodyClient.flags(actor) + ", wrist=" + previous[1]);
            }
        } finally {
            actor.setItemInHand(InteractionHand.MAIN_HAND, oldMain);
            actor.setItemInHand(InteractionHand.OFF_HAND, oldOff);
        }
    }

    private static void guest(LegacyClientContext ctx, LanClientFixture f) {
        String name = f.read("host");
        ctx.runOnClient(mc -> {
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.particles().set(net.minecraft.client.ParticleStatus.ALL);
            smokeOwner = name; smoke = hearts = 0;
        });
        f.await(ctx, "full Create peer saw both independent held appearances", mc -> {
            var p = actor(mc, name);
            return f.has("held") && p != null && CollectorStyleClient.model(p.getMainHandItem(), p) == 4
                    && CollectorStyleClient.model(p.getOffhandItem(), p) == 1 && smoke > 0 && hearts > 0;
        });
        ctx.waitTicks(7);
        ctx.runOnClient(mc -> verifyGuard(mc, actor(mc, name)));
        ctx.takeScreenshot("equipment-peer-dual-guard");
        f.signal("peer-held");
        for (var step : new String[]{"back", "belt", "removed", "mixed"}) {
            int carry = step.equals("back") ? 1 : 2;
            f.await(ctx, "peer rendered " + step, mc -> {
                var p = actor(mc, name);
                var v = p == null ? null : visual(p);
                return f.has(step) && v != null && v.carry() == carry && !v.main().isEmpty() && p.getMainHandItem().isEmpty()
                        && CollectorSwordProgress.tier(v.main()) == 2 && CollectorStyleClient.model(v.main(), null) == 4
                        && (step.equals("mixed") ? v.off().is(Items.DIAMOND_AXE) && v.off().getHoverName().getString().equals("Portside")
                        : step.equals("removed") ? v.off().isEmpty() : !v.off().isEmpty()
                        && CollectorSwordProgress.tier(v.off()) == 3 && CollectorStyleClient.model(v.off(), null) == 1);
            });
            if (step.equals("back")) {
                // Both swords are now holstered. The equipped chest supplies its own smoke.
                ctx.runOnClient(mc -> { smoke = hearts = 0; });
                f.await(ctx, "armor-only smoke and selected Hearts effect on observer", mc -> smoke > 0 && hearts > 0);
            }
            ctx.waitTicks(6);
            ctx.takeScreenshot("equipment-peer-" + step);
            f.signal("peer-" + step);
        }
        RelicViewsLanTest.guest(ctx, f);
    }
}
