package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyMotionLibrary;
import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;

/** Captures each individual piece on the real armor renderer, plus standing and articulated full sets. */
public final class ArmorFitClientTest {
    private static final EquipmentSlot[] SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final String[] PAGES = {"helmet", "chest", "legs", "boots", "set", "crouch", "strike", "stand", "zombie"};
    private static final String[] DIRECTIONS = {"Front", "Right", "Rear", "Left", "Above", "Below"};
    private static final float HALF_PI = (float) (Math.PI / 2);
    private static final Method PREVIEW = method("preview", LivingEntity.class, int.class, BodyMotionLibrary.Clip.class, float.class);
    private static final Method CLEAR = method("clearPreview");

    private ArmorFitClientTest() {}

    public static boolean runIfRequested(LegacyClientContext context) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_ARMOR_FIT"))) return false;
        try (var world = context.worldBuilder().create()) {
            context.getInput().resizeWindow(1280, 800);
            var sheet = context.computeOnClient(client -> {
                client.options.guiScale().set(1);
                client.resizeDisplay();
                var gallery = new ArmorSheet(actor(client), EntityType.ARMOR_STAND.create(client.level),
                        EntityType.ZOMBIE.create(client.level));
                client.setScreen(gallery);
                return gallery;
            });
            for (int tier = 1; tier <= 4; tier++) for (int part = 0; part < PAGES.length; part++) {
                int selectedTier = tier, selectedPart = part;
                int page = (tier - 1) * PAGES.length + part;
                context.runOnClient(client -> sheet.select(selectedTier, selectedPart));
                context.waitFor(client -> sheet.drawn == page);
                context.takeScreenshot("armor-fit-t" + tier + "-" + PAGES[part]);
            }
            context.runOnClient(client -> client.setScreen(null));
            LoggerFactory.getLogger("mdkcosmetic-test").info(
                    "MDK_ARMOR_FIT_OK items=16 angles_per_item=6 full_sets=4 player_poses=3 stand=4 zombie=4 pages={}",
                    4 * PAGES.length);
        }
        return true;
    }

    private static RemotePlayer actor(Minecraft client) {
        PlayerSkin skin = client.player.getSkin();
        var actor = new RemotePlayer(client.level, new GameProfile(UUID.randomUUID(), "ArmorFit")) {
            @Override public PlayerSkin getSkin() { return skin; }
        };
        actor.setId(-24038);
        actor.moveTo(client.player.getX() + 4, client.player.getY(), client.player.getZ(), 180, 0);
        actor.yBodyRot = actor.yBodyRotO = actor.yHeadRot = actor.yHeadRotO = 180;
        actor.tickCount = 800;
        actor.setOnGround(true);
        return actor;
    }

    private static Method method(String name, Class<?>... types) {
        try {
            var method = BodyClient.class.getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static void invoke(Method method, Object... arguments) {
        try {
            method.invoke(null, arguments);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static final class ArmorSheet extends Screen {
        private final RemotePlayer actor;
        private final LivingEntity stand, zombie;
        private LivingEntity subject;
        private int tier = 1, part, drawn = -1;

        ArmorSheet(RemotePlayer actor, LivingEntity stand, LivingEntity zombie) {
            super(Component.literal("MDK Cosmetic armor fit"));
            this.actor = actor;
            this.stand = stand;
            this.zombie = zombie;
            subject = actor;
            for (var entity : new LivingEntity[]{stand, zombie}) {
                entity.moveTo(actor.getX(), actor.getY(), actor.getZ(), 180, 0);
                entity.yBodyRot = entity.yBodyRotO = entity.yHeadRot = entity.yHeadRotO = 180;
                entity.tickCount = actor.tickCount;
            }
        }

        void select(int tier, int part) {
            this.tier = tier;
            this.part = part;
            subject = switch (part) {
                case 7 -> stand;
                case 8 -> zombie;
                default -> actor;
            };
            for (int index = 0; index < SLOTS.length; index++) {
                var slot = SLOTS[index];
                var stack = part == index || part >= SLOTS.length
                        ? new ItemStack(CollectorArmorTiers.piece(tier, slot)) : ItemStack.EMPTY;
                subject.setItemSlot(slot, stack);
            }
            subject.setItemSlot(EquipmentSlot.MAINHAND, part == 6 ? new ItemStack(Items.IRON_SWORD) : ItemStack.EMPTY);
            if (subject != actor) {
                invoke(CLEAR);
                return;
            }
            var id = switch (part) {
                case 5 -> "locomotion/crouch";
                case 6 -> "combat/iron_sword/1";
                default -> "idle/stand_easy";
            };
            var motions = BodyMotionLibrary.all();
            var clip = motions.get(id);
            if (clip == null && part == 6) {
                clip = motions.values().stream().filter(value -> value.id().startsWith("combat/iron_sword/"))
                        .findFirst().orElseThrow();
            }
            invoke(PREVIEW, actor, BodyNetwork.ALL, clip, part >= 5 ? .46f : 0);
        }

        @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
            Minecraft.getInstance().getToasts().clear();
            graphics.fill(0, 0, width, height, 0xFF101621);
            graphics.drawString(font, "MDK Cosmetic · T" + tier + " · " + PAGES[part].toUpperCase(Locale.ROOT),
                    20, 12, 0xFFE3ECF4);
            for (int index = 0; index < SLOTS.length; index++)
                graphics.renderItem(subject.getItemBySlot(SLOTS[index]), width - 104 + 22 * index, 8);
            int cellWidth = (width - 50) / 3;
            int cellHeight = (height - 53) / 2;
            int scale = Math.min(cellWidth - 42, cellHeight - 50) / 3;
            for (int angle = 0; angle < DIRECTIONS.length; angle++) {
                int x = 18 + (angle % 3) * (cellWidth + 6), y = 32 + (angle / 3) * cellHeight;
                graphics.fill(x, y, x + cellWidth, y + cellHeight - 7, 0xFF233044);
                graphics.drawString(font, DIRECTIONS[angle], x + 12, y + 9, 0xFFB3D5EC);
                float yaw = angle < 4 ? angle * HALF_PI : 0;
                float pitch = angle == 4 ? -HALF_PI : angle == 5 ? HALF_PI : 0;
                var view = new Quaternionf().rotateZ((float) Math.PI).rotateY(yaw).rotateX(pitch);
                graphics.enableScissor(x, y + 23, x + cellWidth, y + cellHeight - 7);
                graphics.pose().pushPose();
                try {
                    // A top or underside view spans the actor's full height along the GUI depth axis.
                    graphics.pose().translate(0, 0, 420);
                    InventoryScreen.renderEntityInInventory(graphics, x + cellWidth / 2, y + cellHeight / 2 + 8, scale,
                            new Vector3f(0, angle < 4 ? 1.24f : 0, 0), view, new Quaternionf(), subject);
                } finally {
                    graphics.pose().popPose();
                    graphics.disableScissor();
                }
            }
            drawn = (tier - 1) * PAGES.length + part;
        }

        @Override public void removed() { invoke(CLEAR); }
        @Override public boolean isPauseScreen() { return false; }
    }
}
