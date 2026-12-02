package com.mdk.cosmetic.client.eyes;



import com.mdk.cosmetic.client.EquipmentResonanceTheme;

import com.mdk.cosmetic.CollectorSwordProgress;

import com.mdk.cosmetic.client.eyes.BodyMotionLibrary.Group;

import com.mdk.cosmetic.eyes.BodyNetwork;

import com.mdk.cosmetic.eyes.BodyNetwork.Feature;

import com.mojang.authlib.GameProfile;

import java.util.List;

import java.util.Locale;

import net.minecraft.util.Util;

import net.minecraft.client.Minecraft;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.minecraft.client.gui.screens.inventory.InventoryScreen;

import net.minecraft.client.player.AbstractClientPlayer;

import net.minecraft.client.player.RemotePlayer;

import net.minecraft.world.entity.player.PlayerSkin;

import net.minecraft.core.registries.BuiltInRegistries;

import net.minecraft.network.chat.Component;

import net.minecraft.world.entity.EquipmentSlot;

import net.minecraft.world.item.ItemStack;

import org.joml.Quaternionf;

import org.joml.Vector3f;



/** Settings and a local test model, with the same modal coordinates as the eye editor. */

final class BodyEditorOverlay {

    static final int WIDTH = 474;

    static final int HEIGHT = 280;

    private static final int CONTENT = 220, PANEL_END = 461;

    private static final int CAMERA_TOGGLES = 67, SKIN_TOGGLES = 86, ARMOR_TOGGLE = 105;

    private static final int SLIDER_TOP = 128, SLIDER_STEP = 22, COMBO_TOGGLE = 220;

    private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private static final String[] ARMOR_LABELS = {"helmet","chestplate","leggings","boots"};

    private static final int FIRST_ARMOR_ROW = 68, ARMOR_ROW_STEP = 23;

    private static final int NORMAL = 0xFFE4EEF8, MUTED = 0xFFA3BAC4;

    private static final Feature[] FEATURES = Feature.values();

    private static final Group[] GROUPS = Group.values();

    private static final String[] SLIDERS = {"sway_amount", "shoulder_side", "shoulder_height", "shoulder_distance"};

    private final Runnable back;

    private final Runnable saved;

    private RemotePlayer preview;

    private BodyClient.View camera;

    private int flags, pose, group, activeSlider = -1, sliderFocus = -1, x, y, accent;

    private boolean cameraTab, armorTab, saveFailed, paused, seeking, turning;

    private long previewStart;

    private float previewPhase, rotation;

    private double turnX;



    BodyEditorOverlay(Runnable back, Runnable saved) {

        this.back = back;

        this.saved = saved;

    }



    static Component tr(String key, Object... values) {

        return Component.translatable("screen.mdkcosmetic.body." + key, values);

    }



    void open(AbstractClientPlayer owner) {

        flags = BodyClient.flags(owner);

        camera = BodyClient.view();

        group = pose = 0;

        paused = seeking = turning = false;

        rotation = -.32f;

        cameraTab = armorTab = saveFailed = false;

        activeSlider = sliderFocus = -1;

        // A different UUID prevents the real player's eyes/editor state from being changed by this preview.

        preview = new RemotePlayer(Minecraft.getInstance().level, new GameProfile(java.util.UUID.randomUUID(), owner.getGameProfile().name())) {

            { getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, (byte) 127); }

            @Override public PlayerSkin getSkin() { return owner.getSkin(); }

        };

        preview.setNoGravity(true);

        for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})

            preview.setItemSlot(slot, owner.getItemBySlot(slot).copy());

        updatePreview();

    }



    void close() {

        activeSlider = sliderFocus = -1;

        seeking = turning = false;

        preview = null;

        BodyClient.clearPreview();

    }



    private void updatePreview() {

        var clip = clip();

        var stack = clip.item() == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(clip.item()));

        if (clip.id().startsWith("combat/collector_t")) stack = CollectorSwordProgress.create(clip.id().charAt(18) - '0');

        preview.setItemSlot(EquipmentSlot.MAINHAND, stack);

        preview.setItemSlot(EquipmentSlot.OFFHAND,clip.id().startsWith("combat/dual/") ? stack.copy() : ItemStack.EMPTY);

        previewStart = Util.getMillis();

        previewPhase = 0;

        BodyClient.preview(preview, flags, clip, 0, camera);

    }



    private List<BodyMotionLibrary.Clip> clips() { return BodyMotionLibrary.group(GROUPS[group]); }

    private BodyMotionLibrary.Clip clip() { return clips().get(pose); }



    void render(GuiGraphicsExtractor g, int parentLeft, int parentTop, int parentWidth, int parentHeight, int mx, int my, int color) {

        x = parentLeft + (parentWidth - WIDTH) / 2;

        y = parentTop + (parentHeight - HEIGHT) / 2;

        accent = color;

        g.pose().pushMatrix();

        g.nextStratum(); g.pose().translate(0, 0);

        g.fill(parentLeft, parentTop, parentLeft + parentWidth, parentTop + parentHeight, 0xDC08121C);

        rect(g, 0, 0, WIDTH, HEIGHT, 0xFF101B28);

        EquipmentResonanceTheme.frame(g, x, y, WIDTH, HEIGHT, accent);

        g.fillGradient(x + 1, y + 1, x + WIDTH - 1, y + 34, EquipmentResonanceTheme.mix(0xFF192A3A, accent, .21), 0xFF101B28);

        label(g, tr("title"), 13, 10, 305, NORMAL);

        button(g, tr("back"), 358, 7, 103, 19, false, true, mx, my);

        panel(g, 12, 39, 195, 201);

        panel(g, CONTENT, 39, PANEL_END - CONTENT, 201);

        button(g, tr("tab_motion"), CONTENT + 5, 44, 111, 18, !cameraTab, true, mx, my);

        button(g, tr("tab_camera"), CONTENT + 122, 44, 114, 18, cameraTab, true, mx, my);

        renderPreview(g, mx, my);

        if (armorTab) drawArmor(g, mx, my);

        else if (cameraTab) drawCamera(g, mx, my);

        else drawMotion(g, mx, my);

        if (saveFailed) label(g, tr("save_failed"), 14, 256, 236, 0xFFFF9A91);

        button(g, tr("reset"), 222, 248, 116, 21, false, true, mx, my);

        button(g, EyeEditorOverlay.tr("save"), 345, 248, 116, 21, true, true, mx, my);

        g.pose().popMatrix();

    }



    private void renderPreview(GuiGraphicsExtractor g, int mx, int my) {

        var clip = clip();

        button(g, tr("group_" + GROUPS[group].key()).copy().append("   " + (pose + 1) + "/" + clips().size()),

                20, 44, 128, 16, false, true, mx, my);

        button(g, tr(paused ? "preview_play" : "preview_pause"), 153, 44, 45, 16, paused, true, mx, my);

        for (int j = 0; j < 9; j++) rect(g, 23 + j * 20, 65, 1, 125, 0x24315C77);

        for (int j = 0; j < 6; j++) rect(g, 21, 65 + j * 23, 176, 1, 0x24315C77);

        if (clip.floor()) rect(g, 27, 180, 160, 1, EquipmentResonanceTheme.mix(0xFF39526A, accent, .3));

        if (!paused) {

            float elapsed = (Util.getMillis() - previewStart) / 50f;

            float period = clip.duration() + (clip.loop() ? 0 : 13);

            previewPhase = Math.min(elapsed % period / clip.duration(), 1);

        }

        if (preview != null) {

            preview.tickCount = (int) (Util.getMillis() / 50);

            BodyClient.preview(preview, flags, clip, previewPhase, camera);

            preview.yBodyRot = preview.yBodyRotO = 180;

            preview.yHeadRot = preview.yHeadRotO = 180;

            preview.setYRot(180);

            preview.setXRot(0);

            boolean sleeping = clip.id().equals("locomotion/sleep");

            float tilt = sleeping ? (float) Math.PI / 2 : 0;

            var modelRotation = new Quaternionf().rotateZ((float) Math.PI + tilt).rotateY(rotation);

            var modelCenter = sleeping ? new Vector3f(-.90f, 0, 0) : new Vector3f(0, .90f, 0);

            g.enableScissor(x + 16, y + 64, x + 203, y + 193);

            try {

                com.mdk.cosmetic.client.GuiEntityPreview.draw(g, x + 16, y + 64, x + 202, y + 196, 56, modelCenter,

                        modelRotation, new Quaternionf(), preview);

            } finally {

                g.disableScissor();

            }

        }

        int point = 22 + Math.round(previewPhase * 172);

        rect(g, 22, 199, 172, 3, 0xFF324052);

        rect(g, 22, 199, point - 22, 3, accent);

        rect(g, point - 2, 196, 4, 8, NORMAL);

        button(g, Component.literal("‹"), 20, 210, 21, 19, false, true, mx, my);

        button(g, Component.literal("›"), 177, 210, 21, 19, false, true, mx, my);

        var game = Minecraft.getInstance();

        Component caption = clip.title(game.options.languageCode.startsWith("ru"));

        label(g, caption, 47, 215, 125, NORMAL);

        if (inside(mx, my, x + 43, y + 209, 132, 19) && game.font.width(caption) > 125)

            g.setTooltipForNextFrame(game.font, caption, mx, my);

    }



    private void drawMotion(GuiGraphicsExtractor g, int mx, int my) {

        for (int i = 0; i < FEATURES.length; i++) {

            Feature feature = FEATURES[i];

            int row = 66 + i * 15;

            boolean enabled = feature.in(flags);

            boolean available = feature == Feature.BODY || Feature.BODY.in(flags);

            button(g, tr("feature." + feature.name().toLowerCase(Locale.ROOT)), CONTENT + 5, row, 231, 14,

                    enabled && available, available, mx, my);

            int mark = enabled && available ? accent : 0xFF526572;

            rect(g, PANEL_END - 24, row + 5, 13, 5, 0xFF111923);

            rect(g, PANEL_END - (enabled && available ? 16 : 24), row + 4, 5, 7, mark);

        }

    }



    private void drawCamera(GuiGraphicsExtractor g, int mx, int my) {

        boolean externalBody = FirstPersonBody.externalRendererPresent();

        button(g, tr("combo_hints",Component.translatable(camera.comboHints() ? "options.on" : "options.off")),

                CONTENT + 5, COMBO_TOGGLE, 231, 16, camera.comboHints(), true, mx, my);

        button(g, tr("camera_sway"), CONTENT + 5, CAMERA_TOGGLES, 111, 17, camera.sway(), true, mx, my);

        button(g, tr("camera_shoulder"), CONTENT + 122, CAMERA_TOGGLES, 114, 17, camera.shoulder(), true, mx, my);

        button(g, tr("first_person_body"), CONTENT + 5, SKIN_TOGGLES, 111, 17,

                camera.firstPersonBody() && !externalBody, !externalBody, mx, my);

        button(g, tr("skin_3d"), CONTENT + 122, SKIN_TOGGLES, 114, 17, camera.skin3d(), true, mx, my);

        button(g, tr("armor_slots"), CONTENT + 5, ARMOR_TOGGLE, 231, 17, false, true, mx, my);

        for (int i = 0; i < SLIDERS.length; i++) {

            int row = SLIDER_TOP + i * SLIDER_STEP;

            int number = sliderValue(i);

            boolean enabled = sliderEnabled(i);

            label(g, tr(SLIDERS[i], i == 0 ? Integer.toString(number) : displayBlocks(i, number)),

                    CONTENT + 10, row, 216, enabled ? NORMAL : MUTED);

            int rail = CONTENT + 12, length = 215;

            int thumb = rail + Math.round(length * (number - sliderMin(i)) / (float) (sliderMax(i) - sliderMin(i)));

            rect(g, rail, row + 12, length, 3, 0xFF31475A);

            rect(g, rail, row + 12, thumb - rail, 3, enabled ? accent : 0xFF516778);

            rect(g, thumb - 2, row + 9, 5, 9, enabled ? NORMAL : 0xFF536477);

            if (i == sliderFocus) EquipmentResonanceTheme.frame(g, x + rail - 4, y + row + 8, length + 8, 11, accent);

        }

        var font = Minecraft.getInstance().font;

        if (inside(mx, my, x + CONTENT + 5, y + CAMERA_TOGGLES, 111, 17))

            g.setTooltipForNextFrame(font, tr("camera_sway_tip"), mx, my);

        else if (inside(mx, my, x + CONTENT + 122, y + CAMERA_TOGGLES, 114, 17))

            g.setTooltipForNextFrame(font, tr("camera_shoulder_tip"), mx, my);

        else if (externalBody && inside(mx, my, x + CONTENT + 5, y + SKIN_TOGGLES, 111, 17))

            g.setTooltipForNextFrame(font, tr("first_person_body_external"), mx, my);

    }



    private void drawArmor(GuiGraphicsExtractor g, int mx, int my) {

        for (int i = 0; i < ARMOR_SLOTS.length; i++) {

            int row = FIRST_ARMOR_ROW + i * ARMOR_ROW_STEP;

            var slot = ARMOR_SLOTS[i];

            boolean shown = (flags & BodyNetwork.armorBit(slot)) == 0;

            var caption = tr("armor_" + ARMOR_LABELS[i]).copy().append("   ").append(tr(shown ? "armor_shown" : "armor_hidden"));

            button(g, caption, CONTENT + 25, row, 211, 20, shown, true, mx, my);

            var worn = preview.getItemBySlot(slot);

            if (!worn.isEmpty()) g.item(worn, x + CONTENT + 6, y + row + 2);

        }

        button(g, tr((flags & BodyNetwork.HIDE_ARMOR) == BodyNetwork.HIDE_ARMOR ? "armor_show_all" : "armor_hide_all"),

                CONTENT + 5, 166, 231, 19, false, true, mx, my);

        g.textWithWordWrap(Minecraft.getInstance().font, tr("armor_cosmetic_tip"), x + CONTENT + 6, y + 191, 228, MUTED);

        button(g, tr("armor_back"), CONTENT + 5, 216, 231, 19, false, true, mx, my);

    }



    private static String displayBlocks(int slider, int number) {

        return String.format(Locale.ROOT, slider == 3 ? "%.1f" : "%.2f", number / (slider == 3 ? 10.0 : 100.0));

    }



    boolean click(double outerX, double outerY, int button, int parentWidth, int parentHeight) {

        if (button != 0) return true;

        double mouseX = outerX - (parentWidth - WIDTH) / 2;

        double mouseY = outerY - (parentHeight - HEIGHT) / 2;

        if (inside(mouseX, mouseY, 358, 7, 103, 19)) back.run();

        else if (inside(mouseX, mouseY, 345, 248, 116, 21)) {

            if (BodyClient.save(flags, camera)) saved.run();

            else saveFailed = true;

        } else if (inside(mouseX, mouseY, 222, 248, 116, 21)) {

            if (armorTab) flags &= ~BodyNetwork.HIDE_ARMOR;

            else if (cameraTab) camera = BodyClient.View.DEFAULT;

            else flags = BodyNetwork.ALL | (flags & BodyNetwork.HIDE_ARMOR);

            updatePreview();

        } else if (inside(mouseX, mouseY, 20, 210, 21, 19)) cycle(-1);

        else if (inside(mouseX, mouseY, 177, 210, 21, 19)) cycle(1);

        else if (inside(mouseX, mouseY, 20, 44, 128, 16)) group(1);

        else if (inside(mouseX, mouseY, 153, 44, 45, 16)) playback();

        else if (inside(mouseX, mouseY, 20, 193, 179, 13)) { seeking = true; seek(mouseX); }

        else if (inside(mouseX, mouseY, 20, 62, 179, 129)) { turning = true; turnX = mouseX; }

        else if (inside(mouseX, mouseY, CONTENT + 5, 44, 111, 18)) cameraTab = armorTab = false;

        else if (inside(mouseX, mouseY, CONTENT + 122, 44, 114, 18)) { cameraTab = true; armorTab = false; }

        else if (armorTab) {

            for (int i = 0; i < ARMOR_SLOTS.length; i++) {

                if (inside(mouseX,mouseY,CONTENT+5,FIRST_ARMOR_ROW+i*ARMOR_ROW_STEP,231,20)) {

                    flags ^= BodyNetwork.armorBit(ARMOR_SLOTS[i]);

                    updatePreview();

                    return true;

                }

            }

            if (inside(mouseX,mouseY,CONTENT+5,166,231,19)) {

                if ((flags & BodyNetwork.HIDE_ARMOR) == BodyNetwork.HIDE_ARMOR) flags &= ~BodyNetwork.HIDE_ARMOR;

                else flags |= BodyNetwork.HIDE_ARMOR;

                updatePreview();

            } else if (inside(mouseX,mouseY,CONTENT+5,216,231,19)) armorTab=false;

        } else if (cameraTab) {

            if (inside(mouseX, mouseY, CONTENT + 5, COMBO_TOGGLE, 231, 16)) camera = camera.comboHints(!camera.comboHints());

            else if (inside(mouseX, mouseY, CONTENT + 5, CAMERA_TOGGLES, 111, 17)) camera = camera.sway(!camera.sway());

            else if (inside(mouseX, mouseY, CONTENT + 122, CAMERA_TOGGLES, 114, 17)) camera = camera.shoulder(!camera.shoulder());

            else if (inside(mouseX, mouseY, CONTENT + 5, SKIN_TOGGLES, 111, 17) && !FirstPersonBody.externalRendererPresent())

                camera = camera.firstPersonBody(!camera.firstPersonBody());

            else if (inside(mouseX, mouseY, CONTENT + 122, SKIN_TOGGLES, 114, 17)) camera = camera.skin3d(!camera.skin3d());

            else if (inside(mouseX, mouseY, CONTENT + 5, ARMOR_TOGGLE, 231, 17)) armorTab = true;

            else for (int i = 0; i < SLIDERS.length; i++) {

                if (sliderEnabled(i) && inside(mouseX, mouseY, CONTENT + 6, SLIDER_TOP + 5 + i * SLIDER_STEP, 230, 15)) {

                    activeSlider = sliderFocus = i;

                    slide(i, mouseX);

                    break;

                }

            }

        } else for (int i = 0; i < FEATURES.length; i++) {

            if (inside(mouseX, mouseY, CONTENT + 5, 66 + i * 15, 231, 14)

                    && (i == 0 || Feature.BODY.in(flags))) {

                flags ^= FEATURES[i].bit();

                updatePreview();

                break;

            }

        }

        return true;

    }



    boolean drag(double outerX, int button, int parentWidth) {

        if (button != 0) return true;

        double x = outerX - (parentWidth - WIDTH) / 2;

        if (activeSlider >= 0) slide(activeSlider, x);

        else if (seeking) seek(x);

        else if (turning) {

            rotation += (float) (x - turnX) * .025f;

            turnX = x;

        }

        return true;

    }



    boolean release() {

        activeSlider = -1;

        seeking = turning = false;

        return true;

    }



    boolean key(int key) {

        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE && armorTab) armorTab = false;

        else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) back.run();

        else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_SPACE) playback();

        else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP) group(-1);

        else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEDOWN) group(1);

        else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT || key == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT) {

            int step = key == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT ? -1 : 1;

            if (cameraTab && !armorTab && sliderFocus >= 0 && sliderEnabled(sliderFocus)) setSlider(sliderFocus, sliderValue(sliderFocus) + step);

            else cycle(step);

        }

        return true;

    }



    private void cycle(int delta) {

        pose = Math.floorMod(pose + delta, clips().size());

        updatePreview();

    }



    private void group(int delta) {

        group = Math.floorMod(group + delta, GROUPS.length);

        pose = 0;

        updatePreview();

    }



    private void seek(double position) {

        paused = true;

        previewPhase = Math.clamp((float) (position - 22) / 172, 0, 1);

    }



    private void playback() {

        paused = !paused;

        if (!paused) previewStart = Util.getMillis() - Math.round(previewPhase * clip().duration() * 50);

    }



    private boolean sliderEnabled(int index) { return index == 0 ? camera.sway() : camera.shoulder(); }

    private static int sliderMin(int index) { return switch (index) { case 1 -> -90; case 2 -> -45; case 3 -> 25; default -> 0; }; }

    private static int sliderMax(int index) { return switch (index) { case 1 -> 90; case 2 -> 55; case 3 -> 60; default -> 100; }; }

    private int sliderValue(int index) {

        return switch (index) {

            case 0 -> camera.amount();

            case 1 -> camera.side();

            case 2 -> camera.height();

            default -> camera.distance();

        };

    }

    private void slide(int index, double mouseX) {

        double factor = Math.clamp((mouseX - CONTENT - 12) / 215, 0, 1);

        setSlider(index, (int) Math.round(sliderMin(index) + factor * (sliderMax(index) - sliderMin(index))));

    }

    private void setSlider(int index, int value) {

        camera = switch (index) {

            case 0 -> camera.amount(value);

            case 1 -> camera.side(value);

            case 2 -> camera.height(value);

            default -> camera.distance(value);

        };

    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {

        return mx >= x && mx < x + w && my >= y && my < y + h;

    }

    private void rect(GuiGraphicsExtractor g, int px, int py, int w, int h, int color) { g.fill(x + px, y + py, x + px + w, y + py + h, color); }

    private void panel(GuiGraphicsExtractor g, int px, int py, int w, int h) {

        rect(g, px, py, w, h, 0xFF142432);

        EquipmentResonanceTheme.frame(g, x + px, y + py, w, h, 0xFF304858);

    }

    private void label(GuiGraphicsExtractor g, Component text, int px, int py, int width, int color) {

        var font = Minecraft.getInstance().font;

        g.text(font, font.plainSubstrByWidth(text.getString(), width), x + px, y + py, color, false);

    }

    private void button(GuiGraphicsExtractor g, Component text, int px, int py, int w, int h,

                        boolean current, boolean enabled, int mx, int my) {

        boolean hit = enabled && inside(mx, my, x + px, y + py, w, h);

        int fill = EquipmentResonanceTheme.mix(0xFF192B3C, accent, current ? .24 : hit ? .13 : 0);

        rect(g, px, py, w, h, fill);

        EquipmentResonanceTheme.frame(g, x + px, y + py, w, h, enabled && (current || hit) ? accent : 0xFF405667);

        label(g, text, px + 6, py + (h - 8) / 2, w - 12, enabled ? NORMAL : MUTED);

    }

}

