package com.mdk.cosmetic.client;



import com.mdk.cosmetic.CollectorAutocraft;

import com.mdk.cosmetic.CollectorLinkMenu;

import com.mdk.cosmetic.CollectorLinkBlockEntity;

import com.mdk.cosmetic.CollectorMemoryQueryPayload;

import com.mdk.cosmetic.CollectorOffers;

import java.util.Locale;

import java.util.ArrayList;

import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.minecraft.client.gui.components.EditBox;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import net.minecraft.core.registries.BuiltInRegistries;

import net.minecraft.network.chat.Component;

import net.minecraft.world.entity.player.Inventory;

import net.minecraft.world.inventory.ContainerInput;

import net.minecraft.world.item.Item;

import net.minecraft.world.item.ItemStack;

import com.mdk.cosmetic.platform.Networking;





/** Compact, resolution-adaptive screen. All inventory slot positions are defined in CollectorLinkMenu. */

public final class CollectorLinkScreen extends AbstractContainerScreen<CollectorLinkMenu> {

    private static final int W = 606, H = 308;

    private static final int STORE_X = 310, STORE_Y = 91;

    private static final int SCROLL_X = 546, SCROLL_Y = 91, SCROLL_H = 72;

    private static final int SEARCH_X = 305, SEARCH_Y = 53;



    private final EquipmentResonanceTheme theme=new EquipmentResonanceTheme();

    private final CollectorRouletteOverlay roulette;

    public CollectorRouletteOverlay roulette(){return roulette;}

    private CollectorStorePanel store;

    private CollectorAutocraftPanel autocraft;

    private CollectorSmelterPanel smelter;

    private CollectorMemoryAccessPanel access;

    public static void receiveAccess(com.mdk.cosmetic.CollectorMemoryAccessPayload.Snapshot packet) {

        if (net.minecraft.client.Minecraft.getInstance().gui.screen() instanceof CollectorLinkScreen screen

                && screen.menu.containerId == packet.menu() && screen.access != null) screen.access.receive(packet);

    }

    public boolean marketEnabled(){return store!=null&&store.enabled();}

    public static void receiveMarket(com.mdk.cosmetic.CollectorMarket.Snapshot packet){

        if(net.minecraft.client.Minecraft.getInstance().gui.screen() instanceof CollectorLinkScreen screen && screen.menu.containerId==packet.menu() && screen.store!=null)screen.store.receive(packet);

    }

    void receiveAutocraft(CollectorAutocraft.Snapshot packet){

        if (autocraft != null) autocraft.accept(packet);

    }

    private boolean draggingMemoryScrollbar;

    private int capturedMemoryButton = -1;

    private float uiScale = 1.0F;

    private EditBox search;

    private List<SearchEntry> localDictionary;

    private record SearchEntry(String id, String name) { }



    public CollectorLinkScreen(CollectorLinkMenu menu, Inventory playerInv, Component title) {

        super(menu,playerInv,title,W,H);

        roulette=new CollectorRouletteOverlay(menu);

        

        

        inventoryLabelX = 61;

        inventoryLabelY = 196;

    }



    @Override protected void init() {

        // Vanilla GUI scale can leave fewer than 308 logical pixels. Scale EVERYTHING,

        // including slots, tooltips and mouse hit tests, rather than clipping the menu.

        uiScale = Math.min(1.0F, Math.min((float)(width - 8) / W, (float)(height - 8) / H));

        uiScale = Math.max(0.25F, uiScale);

        super.init();

        leftPos = Math.round((width / uiScale - imageWidth) / 2.0F);

        topPos = Math.round((height / uiScale - imageHeight) / 2.0F);

        store=new CollectorStorePanel(menu,theme,leftPos,topPos);

        if (autocraft == null) autocraft=new CollectorAutocraftPanel(menu,theme,store.categories(),leftPos,topPos);

        else autocraft.move(leftPos,topPos);

        access=new CollectorMemoryAccessPanel(menu,theme,leftPos,topPos);

        smelter=new CollectorSmelterPanel(menu,theme,leftPos,topPos);

        search = new EditBox(font, leftPos + SEARCH_X + 3, topPos + SEARCH_Y + 4, 230, 14,

                Component.translatable("screen.mdkcosmetic.search"));

        search.setMaxLength(64);

        search.setHint(Component.translatable("screen.mdkcosmetic.search"));

        search.setBordered(false);

        search.setTextColor(0xFFE8CEFC);

        search.setResponder(this::requestSearch);

        addRenderableWidget(search);

    }



    @Override public void containerTick() {

        super.containerTick();

        roulette.tick();

        if(store!=null)store.tick();

        if(autocraft!=null)autocraft.tick();

        if (search != null) search.setEditable(menu.isMemoryReady());

    }



    /** Never let the inventory key (normally E) close the screen while typing in search. */

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent mdkKey) {
        int keyCode = mdkKey.key(), scanCode = mdkKey.keycode(), modifiers = mdkKey.modifiers();

        if(access.open())return access.key(keyCode,scanCode,modifiers);

        if(roulette.isOpen())return roulette.keyPressed(keyCode,modifiers);

        if(autocraft.key(keyCode,scanCode,modifiers))return true;

        if(!autocraft.isOpen()&&store.key(keyCode,scanCode,modifiers))return true;

        if (search != null && search.isFocused()) {

            if (keyCode == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {

                search.setFocused(false);

                return true;

            }

            search.keyPressed(mdkKey);

            return true;

        }

        return super.keyPressed(mdkKey);

    }



    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent mdkCharacter) {
        char codePoint = (char) mdkCharacter.codepoint(); int modifiers = 0;

        if(access.open()){access.type(codePoint,modifiers);return true;}

        if(roulette.isOpen()||autocraft.type(codePoint,modifiers)||!autocraft.isOpen()&&store.type(codePoint,modifiers))return true;

        if (search != null && search.isFocused()) {

            search.charTyped(mdkCharacter);

            return true;

        }

        return super.charTyped(mdkCharacter);

    }



    private void requestSearch(String value) {

        if (minecraft == null || minecraft.player == null || !menu.isMemoryReady()) return;

        String normalized = value.trim().toLowerCase(Locale.ROOT);

        StringBuilder ids = new StringBuilder();

        if (!normalized.isBlank()) {

            if (localDictionary == null) {

                localDictionary = new ArrayList<>();

                for (Item item : BuiltInRegistries.ITEM) {

                    String id = BuiltInRegistries.ITEM.getKey(item).toString();

                    String name = new ItemStack(item).getHoverName().getString().toLowerCase(Locale.ROOT);

                    localDictionary.add(new SearchEntry(id, name));

                }

            }

            for (SearchEntry item : localDictionary) {

                if (item.name().contains(normalized) || item.id().contains(normalized)) {

                    if (ids.length() + item.id().length() + 1 > 15000) break;

                    if (!ids.isEmpty()) ids.append(',');

                    ids.append(item.id());

                }

            }

        }

        Networking.sendToServer(new CollectorMemoryQueryPayload(menu.containerId, value, ids.toString()));

    }



    private void rect(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {

        g.fill(leftPos + x, topPos + y, leftPos + x + w, topPos + y + h, theme.tint(color));

    }

    private void border(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {

        rect(g, x, y, w, 1, color); rect(g, x, y + h - 1, w, 1, color);

        rect(g, x, y, 1, h, color); rect(g, x + w - 1, y, 1, h, color);

    }

    private void slotBg(GuiGraphicsExtractor g, int x, int y) {

        rect(g, x - 1, y - 1, 18, 18, 0xFF8566A4);

        rect(g, x, y, 16, 16, 0xFF231829);

    }

    private void action(int id) {

        if (minecraft != null && minecraft.gameMode != null)

            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);

    }

    private int thumbHeight() {

        int totalRows = Math.max(1, (menu.getMemoryTotal() + CollectorLinkMenu.MEMORY_COLUMNS - 1) / CollectorLinkMenu.MEMORY_COLUMNS);

        return Math.clamp(SCROLL_H * CollectorLinkMenu.MEMORY_ROWS / totalRows, 12, SCROLL_H);

    }

    private void seekMemory(double logicalY) {

        int h = thumbHeight();

        double ratio = Math.clamp((logicalY - topPos - SCROLL_Y - h / 2.0D) / Math.max(1, SCROLL_H - h), 0.0D, 1.0D);

        action(3000 + (int)Math.round(ratio * 1000.0D));

    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble) {
        double mouseX = mdkMouse.x(), mouseY = mdkMouse.y(); int button = mdkMouse.button();

        if(capturedMemoryButton==button)capturedMemoryButton=-1;

        // Entry points receive physical GUI coordinates, then convert to the virtual canvas.

        double vx = mouseX / uiScale, vy = mouseY / uiScale;

        int x = (int)vx - leftPos, y = (int)vy - topPos;

        if(access.open()){access.click(vx,vy,button);return true;}

        if(roulette.isOpen())return roulette.mouseClicked(x,y,button);

        if(autocraft.isOpen()&&autocraft.click(vx,vy,button)){search.setFocused(false);return true;}

        if(!menu.smelterOpen()&&autocraft.clickOpen(vx,vy,button,leftPos,topPos)){

            search.setFocused(false);

            draggingMemoryScrollbar=false;

            store.dismissFilter();

            return true;

        }

        if(!autocraft.isOpen()){

            int result=store.click(vx,vy,button);

            if(result>=0){search.setFocused(false);if(result>0)action(result-1);return true;}

            if(!store.market()&&button==0&&x>=55&&x<245&&y>=163&&y<182){

                search.setFocused(false);draggingMemoryScrollbar=false;roulette.open();return true;

            }

        }

        if(!autocraft.isOpen() && !store.modal() && !menu.smelterOpen() && menu.isMemoryOwner() && button==0

                && x>=438 && x<553 && y>=217 && y<235) {

            search.setFocused(false); access.show(); return true;

        }

        if(smelter.hitsAuto(vx,vy,button)){

            search.setFocused(false); store.dismissFilter();

            if(autocraft.toggleSmelt()) action(CollectorLinkMenu.SMELT_TOGGLE);

            return true;

        }

        if(smelter.click(vx,vy,button)){search.setFocused(false);return true;}

        if (menu.isMemoryReady() && (button == 0 || button == 1)

                && x >= STORE_X && x < STORE_X + CollectorLinkMenu.MEMORY_COLUMNS * 18

                && y >= STORE_Y && y < STORE_Y + CollectorLinkMenu.MEMORY_ROWS * 18) {

            int col = (x - STORE_X) / 18, row = (y - STORE_Y) / 18;

            if ((x - STORE_X) % 18 < 16 && (y - STORE_Y) % 18 < 16

                    && minecraft != null && minecraft.gameMode != null && minecraft.player != null) {

                minecraft.gameMode.handleContainerInput(menu.containerId,

                        CollectorLinkMenu.MEMORY_START + row * CollectorLinkMenu.MEMORY_COLUMNS + col,

                        button, button == 0 && mdkMouse.hasShiftDown() ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP,

                        minecraft.player);

                capturedMemoryButton = button;

                return true;

            }

        }

        if (button == 0) {

            if (menu.isMemoryReady() && x >= SCROLL_X - 2 && x < SCROLL_X + 13

                    && y >= SCROLL_Y && y < SCROLL_Y + SCROLL_H) {

                draggingMemoryScrollbar = true; seekMemory(vy); return true;

            }

        }

        return super.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(vx, vy, mdkMouse.buttonInfo()), mdkDouble);

    }

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy) {
        double mouseX = mdkMouse.x(), mouseY = mdkMouse.y(); int button = mdkMouse.button();

        if(capturedMemoryButton==button)return true;

        if(roulette.isOpen())return true;

        if(access.open())return true;

        if (autocraft.isOpen()&&(autocraft.drag(mouseY/uiScale,button)||autocraft.covers(mouseX/uiScale,mouseY/uiScale))) return true;

        if (!autocraft.isOpen()&&store.drag(mouseY / uiScale,button)) return true;

        if (smelter.drag(mouseY/uiScale,button)) return true;

        if (draggingMemoryScrollbar && button == 0) { seekMemory(mouseY / uiScale); return true; }

        return super.mouseDragged(new net.minecraft.client.input.MouseButtonEvent(mouseX / uiScale, mouseY / uiScale, mdkMouse.buttonInfo()), dx / uiScale, dy / uiScale);

    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent mdkMouse) {
        double mouseX = mdkMouse.x(), mouseY = mdkMouse.y(); int button = mdkMouse.button();

        if(capturedMemoryButton==button){capturedMemoryButton=-1;return true;}

        if(roulette.isOpen())return true;

        store.release();

        if(access.open())return true;

        smelter.release();

        draggingMemoryScrollbar = false;

        if (autocraft.release()||autocraft.covers(mouseX/uiScale,mouseY/uiScale)) return true;

        return super.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(mouseX / uiScale, mouseY / uiScale, mdkMouse.buttonInfo()));

    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {

        if(roulette.isOpen())return roulette.mouseScrolled(scrollY);

        if(access.open()){access.scroll(scrollY);return true;}

        if (autocraft.isOpen()&&autocraft.scroll(mouseX/uiScale,mouseY/uiScale,scrollY))return true;

        if (smelter.scroll(mouseX/uiScale,mouseY/uiScale,scrollY))return true;

        double x = mouseX / uiScale - leftPos, y = mouseY / uiScale - topPos;

        if (menu.isMemoryReady() && x >= 302 && x < 565 && y >= 82 && y < 169) {

            int n = Math.max(1, Math.min(4, (int)Math.ceil(Math.abs(scrollY))));

            for (int i = 0; i < n; i++) action(scrollY > 0 ? 2000 : 2001);

            return true;

        }

        if(!autocraft.isOpen()&&store.scroll(mouseX/uiScale,mouseY/uiScale,scrollY))return true;

        return super.mouseScrolled(mouseX / uiScale, mouseY / uiScale, scrollX, scrollY);

    }



    private void renderMachineBackground(GuiGraphicsExtractor g, float partial, int mouseX, int mouseY) {

        theme.update(minecraft==null?null:minecraft.player);

        theme.background(g,leftPos,topPos,W,H,net.minecraft.util.Util.getMillis()/1000.0);

        theme.panel(g,leftPos+9,topPos+22,277,164);

        theme.panel(g,leftPos+9,topPos+191,277,108);

        theme.panel(g,leftPos+293,topPos+22,304,277);

        g.fill(leftPos+289,topPos+22,leftPos+291,topPos+299,theme.accent());

        rect(g,55,163,190,19,0xFF513367);border(g,55,163,190,19,0xFFBA86E0);

        rect(g,58,165,184,1,0x6676C7E5);

        g.centeredText(font,Component.translatable("roulette.mdkcosmetic.open"),leftPos+150,topPos+169,0xFFF1D8FF);

        slotBg(g, 42, 140); slotBg(g, 222, 140); slotBg(g, 571, 29);

        rect(g, 75, 145, 132, 6, 0xFF160F22);

        int progress = menu.getProgress();

        if (progress > 0) rect(g, 76, 146,

                Math.min(130, progress * 130 / CollectorLinkBlockEntity.TRADE_TICKS), 4, 0xFFC187EB);

        for (int i = 0; i < 36; i++) {

            int x = 61 + (i % 9) * 18;

            int y = i < 27 ? 211 + (i / 9) * 18 : 273;

            slotBg(g, x, y);

        }

        rect(g, 305, 40, 248, 7, 0xFF190F24);

        int stress = menu.getStress();

        rect(g, 306, 41, stress * 246 / 100, 5,

                stress >= 80 ? 0xFFE04472 : stress >= 50 ? 0xFFDAA04E : 0xFF9D69D4);

        rect(g, SEARCH_X, SEARCH_Y, 241, 22, 0xFF23182C);

        border(g, SEARCH_X, SEARCH_Y, 241, 22, 0xFF9567B1);

        rect(g, 304, 84, 255, 91, 0xFF241A30);

        rect(g, 304, 183, 255, 111, 0xFF271B35);

        // Split the bottom row: crafting on the left, smelting beside it.

        rect(g, 433, 192, 1, 91, 0xFF82589E);

        if (menu.isMemoryReady()) {

            for (int i = 0; i < CollectorLinkMenu.MEMORY_SIZE; i++)

                slotBg(g, STORE_X + (i % CollectorLinkMenu.MEMORY_COLUMNS) * 18,

                        STORE_Y + (i / CollectorLinkMenu.MEMORY_COLUMNS) * 18);

            rect(g, SCROLL_X, SCROLL_Y, 10, SCROLL_H, 0xFF171022);

            int th = thumbHeight();

            int maxRow = Math.max(1, menu.getMemoryMaxRow());

            int offset = (SCROLL_H - th) * menu.getMemoryRow() / maxRow;

            rect(g, SCROLL_X + 1, SCROLL_Y + offset, 8, th, 0xFF9F65C6);

            border(g, SCROLL_X + 1, SCROLL_Y + offset, 8, th, 0xFFE0B2FB);

            if (!menu.smelterOpen()) {

                for (int i = 0; i < 9; i++) slotBg(g, 319 + i % 3 * 18, 207 + i / 3 * 18);

                slotBg(g, 393, 225);

                autocraft.renderOpen(g, mouseX, mouseY, leftPos, topPos);

            }

            smelter.render(g,mouseX,mouseY);

        }

    }



    @Override protected void extractLabels(GuiGraphicsExtractor g, int mx, int my) {

        g.centeredText(font, title, imageWidth / 2, 7, 0xFFE9C8FB);

        int selected=menu.getSelectedOffer();

        String label=font.plainSubstrByWidth(CollectorOffers.preview(selected).getHoverName().getString(),260);

        g.centeredText(font,CollectorOffers.bundled(selected)?label+" ×"+CollectorOffers.quantity(selected):label,147,127,CollectorOffers.requiresMemory(selected)?0xFFFFD27A:0xFFE6CBF6);

        g.centeredText(font,Component.translatable("screen.mdkcosmetic.selected_cost",CollectorOffers.cost(selected),new ItemStack(CollectorOffers.currency(selected)).getHoverName()),147,135,CollectorOffers.purifiedPrice(selected)?0xFFFFD27A:0xFFBBA5CC);

        g.text(font, Component.translatable("screen.mdkcosmetic.stress"), 306, 27, 0xFFE6CBF6, false);

        g.text(font, menu.getStress() + "%", 530, 27, 0xFFFAEEFF, false);

        g.text(font, Component.translatable("container.inventory"), 61, 196, 0xFFD6BBEA, false);

        if (menu.isMemoryReady()) {

            g.text(font, Component.translatable("screen.mdkcosmetic.memory"), 310, 78, 0xFFE8CCFC, false);

            g.text(font, Integer.toString(menu.getMemoryTotal()), 524, 78, 0xFFC19AD7, false);

            if (!menu.smelterOpen())

                g.text(font, Component.translatable("screen.mdkcosmetic.crafting"), 310, 188, 0xFFE8CCFC, false);

        } else {

            g.centeredText(font, Component.translatable(menu.isPrivateMemory() ? "memory_access.mdkcosmetic.private" : menu.isUnclaimedMemory() ? "memory_access.mdkcosmetic.unclaimed" : "screen.mdkcosmetic.memory_locked"), 446, 128, 0xFFCAA9D9);

        }

        if (!menu.isActive() && (store==null || !store.market()))

            g.centeredText(font, Component.translatable("screen.mdkcosmetic.structure_required"), 147, 184, 0xFFFF9A9A);

    }



    private static String compactCount(long count) {

        if (count >= 1_000_000_000_000L) return (count / 1_000_000_000_000L) + "T";

        if (count >= 1_000_000_000L) return (count / 1_000_000_000L) + "G";

        if (count >= 1_000_000L) return (count / 1_000_000L) + "M";

        if (count >= 1000L) return (count / 1000L) + "k";

        return Long.toString(count);

    }

    /** Scissor coordinates use scaled screen pixels, not the virtual GUI canvas. */

    private void clipItemStart(GuiGraphicsExtractor g, int localX, int localY) {

        int x1 = Math.round((leftPos + localX) * uiScale);

        int y1 = Math.round((topPos + localY) * uiScale);

        int x2 = Math.round((leftPos + localX + 16) * uiScale);

        int y2 = Math.round((topPos + localY + 16) * uiScale);

        g.enableScissor(x1, y1, Math.max(x1 + 1, x2), Math.max(y1 + 1, y2));

    }



    @Override protected void extractSlot(GuiGraphicsExtractor g, net.minecraft.world.inventory.Slot slot, int mouseX, int mouseY) {

        // Only the virtual 12x4 memory grid needs clipping. Its slot preview can

        // contain oversized animated 3D items (e.g. the Collector sword).

        boolean memoryCell = menu.isMemoryReady()

                && slot.x >= STORE_X && slot.x < STORE_X + CollectorLinkMenu.MEMORY_COLUMNS * 18

                && slot.y >= STORE_Y && slot.y < STORE_Y + CollectorLinkMenu.MEMORY_ROWS * 18;

        if (memoryCell) clipItemStart(g, slot.x, slot.y);

        super.extractSlot(g, slot, mouseX, mouseY);

        if (memoryCell) g.disableScissor();

    }



    private void renderMemoryCounts(GuiGraphicsExtractor g) {

        if (!menu.isMemoryReady()) return;

        // Render AFTER vanilla slots. Otherwise the item sprites cover count labels.

        g.pose().pushMatrix();

        g.nextStratum(); g.pose().translate(0, 0);

        for (int i = 0; i < CollectorLinkMenu.MEMORY_SIZE; i++) {

            long count = menu.getMemoryQuantity(i);

            if (count <= 1) continue;

            String label = compactCount(count);

            int x = leftPos + STORE_X + (i % CollectorLinkMenu.MEMORY_COLUMNS) * 18;

            int y = topPos + STORE_Y + (i / CollectorLinkMenu.MEMORY_COLUMNS) * 18;

            g.text(font, label, x + 17 - font.width(label), y + 10, 0xFFFFE8FF, true);

        }

        g.pose().popMatrix();

    }



    // mdk: unified scaled canvas; native callbacks must not draw a second machine background.

    @Override public void extractBackground(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float partial) {}



    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {

        // Keep the vignette behind everything at the real GUI resolution.

        extractTransparentBackground(g);

        g.pose().pushMatrix();

        g.pose().scale(uiScale, uiScale);

        int logicalX = (int)(mx / uiScale), logicalY = (int)(my / uiScale);

        renderMachineBackground(g,partial,logicalX,logicalY);

        boolean covered=autocraft.covers(logicalX,logicalY);

        super.extractRenderState(g, roulette.isOpen()||covered?-10000:logicalX, roulette.isOpen()||covered?-10000:logicalY, partial);

        renderMemoryCounts(g);

        if(!roulette.isOpen()){

            if(!covered&&(autocraft.isOpen()||!store.modal())){

                extractTooltip(g,logicalX,logicalY);

                smelter.tooltip(g,logicalX,logicalY);

            }

            if(autocraft.isOpen())autocraft.render(g,logicalX,logicalY,partial);

            else store.render(g,logicalX,logicalY,partial);

        }

        g.pose().popMatrix();

        if(access.open()) {

            g.nextStratum();

            g.pose().pushMatrix();

            g.nextStratum(); g.pose().translate(0, 0);

            g.fill(0,0,width,height,0xC00B0712);

            g.pose().scale(uiScale, uiScale);

            access.render(g,logicalX,logicalY,partial);

            g.pose().popMatrix();

        }

        if(roulette.isOpen()){

            g.nextStratum();

            extractBlurredBackground(g);

            g.fill(0,0,width,height,0xA20B0712);

            g.pose().pushMatrix();g.pose().scale(uiScale, uiScale);

            roulette.render(g,leftPos,topPos,uiScale,logicalX,logicalY);

            g.pose().popMatrix();

        }

    }

}

