package com.mdk.cosmetic.client;

import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;


final class CollectorMonitorPalette {
    private static final int WIDTH=226, HEIGHT=146;
    private static final int INK=0xFFE8F4FF, MUTED=0xFF9CB5C6, WARN=0xFFFFAEAD;
    private static final int COLUMNS=8;
    private static final int[] COLORS={
            0xFFFFFF,0xE1EFF7,0xB6C2CC,0x8395A4,0xFFB8C8,0xFFD6AE,0xF6E59C,0xC0E9AD,
            0xFF7691,0xFF9E55,0xFFD565,0x9FDB72,0x55D6AE,0x72CFF2,0x9BBDFF,0xCCA4FF,
            0xEC5467,0xD28555,0xC9A05E,0x69B76F,0x3EAAAF,0x598DDE,0x9972D8,0xE284CA
    };
    private static final Pattern HEX_VALUE=Pattern.compile("(?i)#?[0-9a-f]{6}");

    private enum Format {
        HEX("HEX","#?[0-9a-fA-F]{0,6}",7,"color_hex_hint"),
        RRGGBB("RRGGBB","[0-9a-fA-F]{0,6}",6,"color_rrggbb_hint"),
        RGB("RGB","[0-9 ,]{0,13}",13,"color_rgb_hint");

        final String label, hint;
        final Pattern input;
        final int limit;

        Format(String label,String input,int limit,String hint) {
            this.label=label;
            this.hint=hint;
            this.input=Pattern.compile(input);
            this.limit=limit;
        }

        Integer parse(String text) {
            if(this!=RGB) return parseHex(text);
            String[] channels=text.strip().split("[, ]+",-1);
            if(channels.length!=3)return null;
            int combined=0;
            for(String channel:channels) {
                if(channel.isEmpty() || channel.length()>3)return null;
                int value=Integer.parseInt(channel);
                if(value>255)return null;
                combined=(combined<<8)|value;
            }
            return combined;
        }

        String display(int rgb) {
            return switch(this) {
                case HEX -> hex(rgb);
                case RRGGBB -> hex(rgb).substring(1);
                case RGB -> (rgb>>16&255)+", "+(rgb>>8&255)+", "+(rgb&255);
            };
        }
    }

    private final Font font;
    private final EquipmentResonanceTheme theme;
    private final IntConsumer change;
    private final int x, y;
    private final EditBox manual;
    private Format format=Format.HEX;
    private int selected;
    private boolean open, updating, clearable;

    CollectorMonitorPalette(Font font,EquipmentResonanceTheme theme,int x,int y,IntConsumer change) {
        this.font=font;
        this.theme=theme;
        this.x=x;
        this.y=y;
        this.change=change;
        manual=new EditBox(font,x+15,y+114,WIDTH-44,11,tr("color_manual"));
        manual.setBordered(false);
        manual.setTextColor(INK);
        manual.setResponder(value -> {
            if(!updating) {
                Integer rgb=format.parse(value);
                if(rgb!=null) select(rgb);
            }
        });
    }

    static Integer parseHex(String text) {
        if(!HEX_VALUE.matcher(text).matches())return null;
        return Integer.parseInt(text.charAt(0)=='#' ? text.substring(1) : text,16);
    }

    static String hex(int rgb) { return String.format(Locale.ROOT,"#%06X",rgb&0xFFFFFF); }

    boolean isOpen() { return open; }

    void open(int rgb,boolean clearable) {
        selected=rgb;
        this.clearable=clearable;
        open=true;
        setFormat(format);
    }

    void close() {
        open=false;
        manual.setFocused(false);
    }

    private void select(int rgb) {
        selected=rgb;
        change.accept(rgb);
    }

    private void setFormat(Format next) {
        format=next;
        updating=true;
        com.mdk.cosmetic.platform.client.EditBoxFilter.set(manual, value -> next.input.matcher(value).matches());
        manual.setMaxLength(next.limit);
        manual.setValue(next.display(selected));
        updating=false;
    }

    void render(GuiGraphicsExtractor g,int mx,int my,float partial,double time) {
        g.nextStratum();
        g.pose().pushMatrix();
        g.nextStratum(); g.pose().translate(0, 0);
        g.fill(x+3,y+4,x+WIDTH+3,y+HEIGHT+4,0xBA030509);
        g.fill(x,y,x+WIDTH,y+HEIGHT,0xFF131E2A);
        EquipmentResonanceTheme.frame(g,x,y,WIDTH,HEIGHT,theme.accent());
        g.text(font,tr(clearable ? "fill_palette" : "color_palette"),x+9,y+9,INK,false);
        g.text(font,hex(selected),x+(clearable ? 136 : 151),y+9,MUTED,false);
        if (clearable) {
            theme.button(g,x+182,y+5,17,15,false,within(mx,my,182,5,17,15),time);
            g.centeredText(font,"∅",x+190,y+8,INK);
        }
        theme.button(g,x+204,y+5,15,15,false,within(mx,my,204,5,15,15),time);
        g.centeredText(font,"×",x+211,y+8,INK);
        for(int i=0;i<COLORS.length;i++) {
            int spotX=9+i%COLUMNS*26, spotY=26+i/COLUMNS*18;
            int color=COLORS[i];
            int border=color==selected ? 0xFFF5FAFE : within(mx,my,spotX,spotY,24,16) ? theme.accent() : 0xFF3D505D;
            EquipmentResonanceTheme.frame(g,x+spotX,y+spotY,24,16,border);
            g.fill(x+spotX+2,y+spotY+2,x+spotX+22,y+spotY+14,0xFF000000|color);
        }
        for(var item:Format.values()) {
            int tabX=9+item.ordinal()*70;
            theme.button(g,x+tabX,y+83,66,18,item==format,within(mx,my,tabX,83,66,18),time);
            g.centeredText(font,item.label,x+tabX+33,y+88,item==format ? INK : MUTED);
        }
        boolean valid=format.parse(manual.getValue())!=null;
        g.fill(x+9,y+107,x+217,y+129,0xFF090F17);
        EquipmentResonanceTheme.frame(g,x+9,y+107,208,22,valid ? manual.isFocused() ? theme.accent() : 0xFF3D505D : WARN);
        g.fill(x+202,y+113,x+211,y+123,0xFF000000|selected);
        manual.extractRenderState(g,mx,my,partial);
        g.text(font,tr(format.hint),x+9,y+133,valid ? MUTED : WARN,false);
        if (clearable && within(mx,my,182,5,17,15)) g.setTooltipForNextFrame(font,tr("fill_none"),mx,my);
        g.nextStratum();
        g.pose().popMatrix();
    }

    void click(double mx,double my,int button) {
        if(button!=0) return;
        if(!within(mx,my,0,0,WIDTH,HEIGHT) || within(mx,my,204,5,15,15)) {
            close();
            return;
        }
        if (clearable && within(mx,my,182,5,17,15)) {
            change.accept(-1);
            close();
            return;
        }
        if(within(mx,my,9,107,208,22)) {
            manual.setFocused(true);
            manual.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(mx,my,new net.minecraft.client.input.MouseButtonInfo(button, 0)),false);
            return;
        }
        manual.setFocused(false);
        for(int i=0;i<COLORS.length;i++) {
            if(!within(mx,my,9+i%COLUMNS*26,26+i/COLUMNS*18,24,16))continue;
            select(COLORS[i]);
            setFormat(format);
            return;
        }
        for(var item:Format.values()) {
            if(!within(mx,my,9+item.ordinal()*70,83,66,18))continue;
            setFormat(item);
            manual.setFocused(true);
            manual.setHighlightPos(0);
            return;
        }
    }

    void keyPressed(int key,int scanCode,int modifiers) {
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE || key==com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || key==com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) {
            if(key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE || format.parse(manual.getValue())!=null)close();
        } else if(manual.isFocused()) manual.keyPressed(new net.minecraft.client.input.KeyEvent(key,scanCode,modifiers));
    }

    void charTyped(char character,int modifiers) {
        if(manual.isFocused()) manual.charTyped(new net.minecraft.client.input.CharacterEvent(character));
    }

    private boolean within(double mx,double my,int localX,int localY,int width,int height) {
        return mx>=x+localX && mx<x+localX+width && my>=y+localY && my<y+localY+height;
    }

    private static Component tr(String key) { return Component.translatable("screen.mdkcosmetic.monitor."+key); }
}
