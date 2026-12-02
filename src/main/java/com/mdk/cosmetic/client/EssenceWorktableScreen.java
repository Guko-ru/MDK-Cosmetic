package com.mdk.cosmetic.client;

import com.mdk.cosmetic.EssenceWorktableMenu;
import com.mdk.cosmetic.EssenceWorktableBlockEntity;
import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Fixed native slot coordinates; two independently animated extractor lanes. */
public final class EssenceWorktableScreen extends AbstractContainerScreen<EssenceWorktableMenu> {
    public EssenceWorktableScreen(EssenceWorktableMenu menu, Inventory inv, Component title) {
        super(menu, inv, title, 176, 218); inventoryLabelY = 124;
    }
    private void slot(GuiGraphicsExtractor g, int x, int y, int accent) {
        g.fill(x-1, y-1, x+17, y+17, 0xFF344A59);
        g.fill(x, y, x+16, y+16, 0xFF080F19);
        g.fill(x-1, y-1, x+6, y, accent);
    }
    private void ghost(GuiGraphicsExtractor g, ItemStack icon, int x, int y) {
        g.item(icon, x, y);
        g.pose().pushMatrix(); g.nextStratum();
        g.fill(x, y, x+16, y+16, 0xBB101A29);
        g.pose().popMatrix();
    }
    @Override public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial) {
        renderMachineBackground(graphics, partial, mouseX, mouseY);
        super.extractContents(graphics, mouseX, mouseY, partial);
    }

    private void renderMachineBackground(GuiGraphicsExtractor g, float partial, int mx, int my) {
        int x = leftPos, y = topPos;
        g.fill(x-1, y-1, x+177, y+219, 0xFF52616D);
        g.fillGradient(x, y, x+176, y+218, 0xFF1C2031, 0xFF0B1420);
        g.fill(x+5, y+20, x+171, y+21, 0xFF41405C);
        long time = System.currentTimeMillis();
        int sweep = (int)((time / 22) % 148);
        g.fill(x+6+sweep, y, x+24+sweep, y+1, 0xFFE4C8FF);
        for (int lane = 0; lane < 2; lane++) {
            int row = y+24+lane*58, sy = y+39+lane*58;
            int color = lane == 0 ? 0xFFBE8FF1 : 0xFFFFD27A;
            g.fill(x+6, row, x+170, row+41, 0xFF121B2A);
            g.fill(x+6, row, x+8, row+41, color);
            slot(g, x+27, sy, color); slot(g, x+132, sy, color);
            if (menu.getSlot(lane*2).getItem().isEmpty()) {
                var icon = new ItemStack(lane==0?MDKCosmetic.CHARGED_POWER_ESSENCE.get():MDKCosmetic.PURIFIED_COLLECTOR_COIN.get());
                ghost(g, icon, x+27, sy);
            }
            if (menu.getSlot(lane*2+1).getItem().isEmpty()) {
                var icon = new ItemStack(lane==0?MDKCosmetic.POWER_ESSENCE.get():MDKCosmetic.CHARGED_POWER_ESSENCE.get());
                ghost(g, icon, x+132, sy);
            }
            int fill = menu.getProgress(lane);
            g.fill(x+56, sy+4, x+120, sy+10, 0xFF080D17);
            if (fill > 0) g.fillGradient(x+56, sy+4, x+56+fill, sy+10, color, 0xFF494364);
            g.fill(x+121, sy+5, x+124, sy+9, color);
            g.fill(x+124, sy+6, x+126, sy+8, color);
            if (fill > 0) {
                int pulse = (int)((time / 38) % fill);
                g.fill(x+56+pulse, sy+4, x+57+pulse, sy+10, 0xAAFFFFFF);
            }
        }
        g.text(font,Component.translatable("gui.mdkcosmetic.essence."+(menu.connected()?"network":"fuel")),x+9,y+70,menu.connected()?0xFF82E5C2:0xFFACBFD0,false);
        if(!menu.connected()){slot(g,x+146,y+67,0xFFCBA4F2);if(menu.getSlot(4).getItem().isEmpty())ghost(g,new ItemStack(MDKCosmetic.POWER_ESSENCE.get()),x+146,y+67);}
        for (var s : menu.slots) if (s.index >= EssenceWorktableMenu.PLAYER_START)
            slot(g, x+s.x, y+s.y, 0xFF516374);
    }
    @Override protected void extractLabels(GuiGraphicsExtractor g, int mx, int my) {
        g.centeredText(font, title, 88, 7, 0xFFE6DDF0);
        for (int lane = 0; lane < 2; lane++) {
            g.centeredText(font, Component.translatable("gui.mdkcosmetic.essence.channel_"+lane), 88, 27+lane*58, lane == 0 ? 0xFFCCA7EF : 0xFFFFD98D);
            g.centeredText(font, "1 → " + (lane==0?EssenceWorktableBlockEntity.SHARD_PAYOUT:EssenceWorktableBlockEntity.PAYOUT), 88, 53+lane*58, 0xFFA2B5C8);
        }
        g.text(font, playerInventoryTitle, 8, 124, 0xFF9BB1C1, false);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        extractBackground(g, mx, my, partial); super.extractRenderState(g, mx, my, partial); extractTooltip(g, mx, my);
        if(hoveredSlot!=null&&hoveredSlot.index==4&&!menu.connected())g.setTooltipForNextFrame(font,Component.translatable("gui.mdkcosmetic.essence.fuel_desc"),mx,my);
        if (hoveredSlot != null && hoveredSlot.index < 4 && !hoveredSlot.hasItem()) {
            int lane = hoveredSlot.index/2;
            g.setTooltipForNextFrame(font, Component.translatable("gui.mdkcosmetic.essence.recipe_"+lane), mx, my);
        }
    }
}
