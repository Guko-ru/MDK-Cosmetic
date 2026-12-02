package com.mdk.cosmetic.client;

import com.mdk.cosmetic.progression.TraderContract;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

public final class VoidPactScreen extends Screen {
    private final TraderContract.Prompt prompt;
    private int left, top, panelWidth;
    private java.util.List<net.minecraft.util.FormattedCharSequence> lines;

    private VoidPactScreen(TraderContract.Prompt prompt) {
        super(Component.translatable("entity.mdkcosmetic.void_trader"));
        this.prompt = prompt;
    }
    public static void open(TraderContract.Prompt prompt) {
        Minecraft.getInstance().setScreen(new VoidPactScreen(prompt));
    }
    private Component label(String key) { return Component.translatable("dialog.mdkcosmetic.trader."+key); }
    @Override protected void init() {
        panelWidth = Math.min(width - 16, 400);
        left = (width-panelWidth)/2;
        boolean hunt = prompt.stage() == TraderContract.Stage.HUNT;
        boolean replace = prompt.stage() == TraderContract.Stage.REPLACE;
        lines = font.split(label(hunt?"hunt":replace?"replace":"offer"), panelWidth-28);
        top = (height - (lines.size()*font.lineHeight + (hunt?70:94))) / 2;
        int y = top + 34 + lines.size()*font.lineHeight;
        if (!hunt) {
            addRenderableWidget(Button.builder(label(replace?"switch":"accept"), b -> {
                net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new TraderContract.Answer(prompt.id(),prompt.trader(),replace));
                onClose();
            }).bounds(left+12,y,panelWidth-24,20).build());
            y+=24;
        }
        addRenderableWidget(Button.builder(label(hunt?"close":"decline"), b -> onClose()).bounds(left+12,y,panelWidth-24,20).build());
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial) {
        g.fill(0,0,width,height,0x80090712);
        int bottom = top+lines.size()*font.lineHeight+(prompt.stage()==TraderContract.Stage.HUNT?64:88);
        g.fill(left,top,left+panelWidth,bottom,0xff171523);
        g.outline(left,top,panelWidth,bottom-top,0xff8f76bc);
        g.text(font,title,left+14,top+10,0xffdbc7ff);
        int y=top+27;
        for(var line:lines) {g.text(font,line,left+14,y,0xffe4deed,false); y+=font.lineHeight;}
        super.extractRenderState(g,mx,my,partial);
    }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) { }
    @Override public boolean isPauseScreen() {return false;}
}
