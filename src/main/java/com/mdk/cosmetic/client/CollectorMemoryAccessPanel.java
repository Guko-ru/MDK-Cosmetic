package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorLinkMenu;
import com.mdk.cosmetic.CollectorMemoryAccess;
import com.mdk.cosmetic.CollectorMemoryAccessPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

final class CollectorMemoryAccessPanel {
    private static final int ROWS = 7;
    private static final int INK = 0xFFF1ECFF, MUTED = 0xFFABB8CA;
    private final CollectorLinkMenu menu;
    private final EquipmentResonanceTheme theme;
    private final int left,top;
    private final EditBox name;
    private final List<Member> members = new ArrayList<>();
    private record Member(String name,int flags) {}
    private boolean open;
    private String owner = "", feedback = "";
    private int flags = CollectorMemoryAccess.STORAGE, offset;

    CollectorMemoryAccessPanel(CollectorLinkMenu menu,EquipmentResonanceTheme theme,int x,int y) {
        this.menu=menu;
        this.theme=theme;
        left=x+108;
        top=y+49;
        name=new EditBox(Minecraft.getInstance().font,left+181,top+60,196,18,text("name"));
        name.setMaxLength(16);
        name.setHint(text("name"));
    }

    boolean open() { return open; }
    void show() {
        open=true; feedback=""; offset=0; members.clear();
        name.setValue(""); name.setFocused(true); flags=CollectorMemoryAccess.STORAGE;
        send("",-1);
    }
    void receive(CollectorMemoryAccessPayload.Snapshot packet) {
        if (!open || packet.data()==null) return;
        owner=packet.data().getStringOr("OwnerName", "");
        members.clear();
        for(var element:packet.data().getListOrEmpty("Members")) {
            var entry=(CompoundTag)element;
            members.add(new Member(entry.getStringOr("Name", ""),entry.getIntOr("Flags", 0)));
        }
        members.sort(Comparator.comparing(Member::name,String.CASE_INSENSITIVE_ORDER));
        offset=Math.clamp(offset,0,Math.max(0,members.size()-ROWS));
        if(!packet.valid()) feedback="invalid";
        else if(feedback.equals("waiting")) feedback="saved";
    }
    private static Component text(String tail,Object...args) {
        return Component.translatable("memory_access.mdkcosmetic."+tail,args);
    }
    private void send(String nickname,int permission) {
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorMemoryAccessPayload.Request(menu.containerId,nickname,permission));
    }
    private boolean hit(int x,int y,int w,int h,double mx,double my) {
        return mx>=left+x && mx<left+x+w && my>=top+y && my<top+y+h;
    }
    private void button(GuiGraphicsExtractor g,int x,int y,int w,int h,Component label,boolean active,int mx,int my) {
        theme.button(g,left+x,top+y,w,h,active,hit(x,y,w,h,mx,my),Util.getMillis()/1000D);
        var font=Minecraft.getInstance().font;
        g.centeredText(font,font.plainSubstrByWidth(label.getString(),w-5),left+x+w/2,top+y+(h-8)/2,INK);
    }
    void render(GuiGraphicsExtractor g,int mx,int my,float partial) {
        var font=Minecraft.getInstance().font;
        theme.panel(g,left,top,390,211);
        theme.panel(g,left+8,top+36,163,165);
        theme.panel(g,left+175,top+36,207,165);
        g.text(font,text("open"),left+12,top+10,INK,false);
        g.text(font,text("owner",owner),left+12,top+23,MUTED,false);
        button(g,363,7,18,18,Component.literal("×"),false,mx,my);
        g.text(font,text("members"),left+15,top+44,MUTED,false);
        for (int i=0;i<ROWS && offset+i<members.size();i++) {
            var member=members.get(offset+i);
            button(g,14,59+19*i,146,17,Component.literal(member.name()),name.getValue().equalsIgnoreCase(member.name()),mx,my);
        }
        if(members.size()>ROWS){
            int thumb=133*ROWS/members.size();
            int y=top+59+offset*(133-thumb)/(members.size()-ROWS);
            g.fill(left+163,top+59,left+166,top+192,0xFF212535);
            g.fill(left+163,y,left+166,y+thumb,theme.accent());
        }
        g.text(font,text("name"),left+182,top+45,MUTED,false);
        name.extractRenderState(g,mx,my,partial);
        g.text(font,text("storage"),left+183,top+86,INK,false);
        button(g,181,101,196,18,text("engine"),(flags&2)!=0,mx,my);
        button(g,181,122,196,18,text("portal"),(flags&4)!=0,mx,my);
        mark(g,108,2); mark(g,129,4);
        button(g,181,149,96,19,text("save"),false,mx,my);
        button(g,281,149,96,19,text("revoke"),false,mx,my);
        if (!feedback.isBlank()) g.text(font,text(feedback),left+182,top+180,feedback.equals("invalid") ? 0xFFFFA1A1 : MUTED,false);
    }
    private void mark(GuiGraphicsExtractor g,int y,int bit) {
        g.fill(left+186,top+y-2,left+193,top+y+5,0xFF7F86A1);
        g.fill(left+187,top+y-1,left+192,top+y+4,(flags&bit)!=0 ? theme.accent() : 0xFF192236);
    }
    void scroll(double delta) {
        offset=Math.clamp(offset-(int)Math.signum(delta),0,Math.max(0,members.size()-ROWS));
    }
    void click(double x,double y,int mouseButton) {
        if(mouseButton!=0)return;
        if(hit(363,7,18,18,x,y)){open=false;return;}
        if(name.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false)){name.setFocused(true);return;}
        name.setFocused(false);
        for(int row=0;row<ROWS && row+offset<members.size();row++) {
            if(!hit(14,59+19*row,146,17,x,y))continue;
            var member=members.get(offset+row); name.setValue(member.name()); flags=member.flags(); feedback="";
            return;
        }
        if(hit(181,101,196,18,x,y)){flags^=CollectorMemoryAccess.ENGINE;return;}
        if(hit(181,122,196,18,x,y)){flags^=CollectorMemoryAccess.PORTAL;return;}
        if(hit(181,149,96,19,x,y))submit(flags);
        if(hit(281,149,96,19,x,y))submit(0);
    }
    private void submit(int value) {
        String nickname=name.getValue().trim();
        if(!nickname.matches("[A-Za-z0-9_]{1,16}") || nickname.equalsIgnoreCase(owner)){feedback="invalid";return;}
        feedback="waiting"; send(nickname,value);
    }
    boolean key(int key,int scan,int mods) {
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE){open=false;return true;}
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || key==com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER){submit(flags);return true;}
        if(name.isFocused())name.keyPressed(new net.minecraft.client.input.KeyEvent(key,scan,mods));
        return true;
    }
    void type(char ch,int mods){if(name.isFocused())name.charTyped(new net.minecraft.client.input.CharacterEvent(ch));}
}
