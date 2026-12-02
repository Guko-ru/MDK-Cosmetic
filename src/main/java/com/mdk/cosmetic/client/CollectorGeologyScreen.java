package com.mdk.cosmetic.client;



import com.mdk.cosmetic.CollectorExtractCatalog;

import com.mdk.cosmetic.CollectorGeology;

import com.mdk.cosmetic.CollectorGeologyMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.minecraft.network.chat.Component;

import net.minecraft.world.entity.player.Inventory;

import net.minecraft.world.item.ItemStack;



final class CollectorGeologyScreen extends CollectorAutomationScreen<CollectorGeologyMenu> {

    private static final CollectorGeology.Stone[] STONES = CollectorGeology.Stone.values();

    private static final int ROWS = CollectorGeology.Stone.IRON_ORE.ordinal();

    private Boolean oresTab;



    private int firstRecipe() {

        return (oresTab == null ? menu.selection() >= ROWS : oresTab) ? ROWS : 0;

    }



    private static final int READY = 0xFF9BE5BA, NOTICE = 0xFFFFC992, MUTED = 0xFFAFBEC8;



    CollectorGeologyScreen(CollectorGeologyMenu menu, Inventory inventory, Component title) {

        super(menu, inventory, title);

    }



    private static Component label(String key, Object... args) { return CollectorGeology.label(key, args); }

    @Override protected Component headerBadge() { return label(menu.crusher() ? "crusher_badge" : menu.compressor() ? "compressor_badge" : "generator_badge"); }



    @Override protected void renderMachineBackground(GuiGraphicsExtractor g, float partial, int mx, int my) {

        int status = menu.status();

        header(g, label("status." + status), status == 1 ? READY : status == 0 ? MUTED : NOTICE);

        panel(g, 12, 53, 192, 243);

        panel(g, 214, 53, 194, 140);

        panel(g, 214, 198, 194, 98);

        text(g, playerInventoryTitle, 230, 205, 164, MUTED);

        for (var slot : menu.slots) if (slot.isActive()) theme.slot(g, leftPos + slot.x, topPos + slot.y);

        if (menu.crusher()) {

            text(g, label("crusher_input"), 25, 66, 160, theme.accent());

            info(g, label("crusher_hint"), 25, 91, 156);

            info(g, label("crusher_speed", (100 - (menu.tier() - 1) * 5) / 20.0), 25, 185, 156);

        } else if (menu.compressor()) {

            text(g, label("compressor_input"), 25, 66, 158, theme.accent());

            info(g, label("compressor_hint"), 25, 91, 156);

            var input = menu.getSlot(CollectorGeologyMenu.INPUT).getItem();

            var id = CollectorGeology.liquidFor(input);

            if (id != null) {

                var liquid = CollectorExtractCatalog.get(id);

                text(g, label("compressor_yield", 250), 25, 158, 159, TEXT);

                text(g, liquid == null ? id : liquid.name().getString(), 25, 176, 159, theme.accent());

            }

        } else {

            int first = firstRecipe();

            button(g, 21, 56, 84, 19, label("rocks_tab"), first == 0, mx, my);

            button(g, 110, 56, 84, 19, label("ores_tab"), first == ROWS, mx, my);

            for (int i = first; i < Math.min(first + ROWS, STONES.length); i++) {

                var stone = STONES[i];

                int y = 79 + (i - first) * 20;

                boolean unlocked = menu.tier() >= stone.tier;

                button(g, 21, y, 173, 19, Component.empty(), menu.selection() == i, mx, my);

                g.item(new ItemStack(stone.output()), leftPos + 27, topPos + y + 1);

                text(g, stone.output().getName(), 48, y + 6, 108, unlocked ? TEXT : MUTED);

                if (!unlocked) text(g, label("tier_short", stone.tier), 160, y + 6, 30, NOTICE);

            }

        }

        button(g, 21, 266, 173, 20, menu.tier() == CollectorGeologyMenu.MAX_TIER

                    ? label("upgrade_max") : label("upgrade", menu.tier() + 1, CollectorGeologyMenu.upgradeCost(menu.tier())),

                    false, mx, my);

        text(g, label(menu.powered() ? "fuel_network" : "fuel", menu.fuelSeconds()), 228, 63, 166, menu.powered() ? READY : MUTED);

        text(g, label("slot_input"), 225, 81, 43, MUTED);

        if (!menu.powered()) text(g, label("slot_fuel"), 272, 81, 45, MUTED);

        if (!menu.compressor()) {

            text(g, label("slot_output"), 319, 81, 45, MUTED);

            text(g, label(menu.crusher() ? "slot_output" : "slot_bonus"), 365, 81, 38, MUTED);

        }

        if (!menu.compressor() && !menu.crusher()) {

            var selected = STONES[menu.selection()];

            if (selected.needsInput())

                text(g, label("required_input", selected.input.getDefaultInstance().getHoverName()), 228, 114, 165, MUTED);

        }

        g.fill(leftPos + 229, topPos + 124, leftPos + 394, topPos + 129, theme.tint(0xFF365064));

        g.fill(leftPos + 229, topPos + 124, leftPos + 229 + 165 * menu.progress() / 1000, topPos + 129, theme.accent());

        button(g, 229, 140, 164, 20, label(menu.enabled() ? "pause" : "start"), menu.enabled(), mx, my);

        if (menu.storageAvailable()) button(g, 220, 166, 180, 21,

                label(menu.compressor() ? "auto_import" : "auto_export", label(menu.memoryTransfer() ? "on" : "off")),

                menu.memoryTransfer(), mx, my);

        if (!menu.powered()) text(g, label("fuel_hint"), 230, 174, 162, MUTED);

    }



    private static final int TEXT = 0xFFE5F1F8;



    private void info(GuiGraphicsExtractor g, Component message, int x, int y, int width) {

        int line = y;

        for (var text : font.split(message, width)) {

            g.text(font, text, leftPos + x, topPos + line, MUTED, false);

            line += 11;

        }

    }



    @Override public void extractBackground(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float partial) {}
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {

        super.extractRenderState(g, mx, my, partial);

        double x = mx / scale, y = my / scale;

        if (!menu.compressor() && !menu.crusher() && inside(x, y, 21, 79, 173, 179)) {

            var stone = STONES[firstRecipe() + ((int) y - topPos - 79) / 20];

            var explanation = stone.needsInput() ? label("required_input", stone.input.getDefaultInstance().getHoverName()) : label("cobble_hint");

            if (stone.bonusChance() > 0)

                g.setTooltipForNextFrame(font, java.util.List.of(explanation, label("bonus", stone.bonus().getDefaultInstance().getHoverName(), stone.bonusChance())),

                        java.util.Optional.empty(), mx, my);

            else g.setTooltipForNextFrame(font, explanation, mx, my);

        }

    }



    @Override protected boolean control(double x, double y) {

        if (inside(x, y, 229, 140, 164, 20)) { send(0); return true; }

        if (menu.storageAvailable() && inside(x, y, 220, 166, 180, 21)) { send(2); return true; }

        if (inside(x, y, 21, 266, 173, 20)) {

            if (menu.tier() < CollectorGeologyMenu.MAX_TIER) send(1);

            return true;

        }

        if (!menu.compressor() && !menu.crusher()) {

            if (inside(x, y, 21, 56, 84, 19)) { oresTab = false; return true; }

            if (inside(x, y, 110, 56, 84, 19)) { oresTab = true; return true; }

        }

        if (!menu.compressor() && !menu.crusher() && inside(x, y, 21, 79, 173, 179)) {

            int index = firstRecipe() + ((int) y - topPos - 79) / 20;

            if (STONES[index].tier <= menu.tier()) send(16 + index);

            return true;

        }

        return false;

    }

}

