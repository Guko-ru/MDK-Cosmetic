package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MysteryBlocks;
import com.mdk.cosmetic.MysterySkins;
import java.util.List;
import java.util.Locale;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.PacketDistributor;

public final class MysterySkinScreen extends Screen {
    private static final int WIDTH=284, HEIGHT=254, COLS=11, ROWS=6, CELL=21;
    private final List<Block> catalogue;
    private final EquipmentResonanceTheme theme=new EquipmentResonanceTheme();
    private List<Block> visible;
    private Block selected;
    private EditBox search;
    private int left,top,row;
    private boolean dragging;
    private int radius;
    private boolean staticAttachment;
    private float scale;

    private MysterySkinScreen(MysterySkins.Open packet) {
        super(Component.translatable("screen.mdkcosmetic.mystery_skin.for_item",
                (packet.main() ? Minecraft.getInstance().player.getMainHandItem() : Minecraft.getInstance().player.getOffhandItem()).getHoverName()));
        var game=Minecraft.getInstance();
        catalogue=packet.faces().stream().map(BuiltInRegistries.BLOCK::getOptional).flatMap(java.util.Optional::stream).toList();
        var held=packet.main() ? game.player.getMainHandItem() : game.player.getOffhandItem();
        selected=MysteryBlocks.skin(held);
        var attachment=MysteryBlocks.attachment(held);
        radius=attachment.radius();
        staticAttachment=attachment.isStatic();
        visible=catalogue;
    }

    public static void open(MysterySkins.Open payload) {
        var game=Minecraft.getInstance();
        if(game.level!=null && game.player!=null)game.setScreen(new MysterySkinScreen(payload));
    }

    private static Component tr(String key){return Component.translatable("screen.mdkcosmetic.mystery_skin."+key);}

    @Override protected void init() {
        scale=Math.min(1F,Math.min((width-8F)/WIDTH,(height-8F)/HEIGHT));
        left=Math.round((width/scale-WIDTH)/2);
        top=Math.round((height/scale-HEIGHT)/2);
        search=addWidget(new EditBox(font,left+13,top+32,252,18,tr("search")));
        search.setHint(tr("search"));
        search.setMaxLength(128);
        search.setResponder(query -> {
            String q=query.strip().toLowerCase(Locale.ROOT);
            visible=catalogue.stream().filter(b->b.getName().getString().toLowerCase(Locale.ROOT).contains(q)
                    || BuiltInRegistries.BLOCK.getKey(b).toString().contains(q)).toList();
            row=0;
        });
    }

    private int maxRow(){return Math.max(0,(visible.size()+COLS-1)/COLS-ROWS);}

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial) {
        extractTransparentBackground(g);
        theme.update(minecraft.player);
        var time=Util.getMillis()/1000D;
        int x=(int)(mx/scale)-left,y=(int)(my/scale)-top;
        g.pose().pushMatrix();
        g.pose().scale(scale,scale);
        theme.background(g,left,top,WIDTH,HEIGHT,time);
        g.text(font,font.plainSubstrByWidth(title.getString(),WIDTH-26),left+13,top+13,0xFFE8F4FF,false);
        search.extractRenderState(g,(int)(mx/scale),(int)(my/scale),partial);
        Block hovered=null;
        for(int j=0;j<COLS*ROWS && row*COLS+j<visible.size();j++) {
            var block=visible.get(row*COLS+j);
            int sx=14+j%COLS*CELL, sy=55+j/COLS*CELL;
            boolean hit=x>=sx && x<sx+CELL && y>=sy && y<sy+CELL;
            theme.button(g,left+sx,top+sy,20,20,block==selected,hit,time);
            g.fakeItem(block.asItem().getDefaultInstance(),left+sx+2,top+sy+2);
            if(hit)hovered=block;
        }
        int track=126, thumb=Math.max(14,track*ROWS/(Math.max(ROWS,maxRow()+ROWS)));
        int offset=maxRow()==0 ? 0 : row*(track-thumb)/maxRow();
        g.fill(left+251,top+55,left+262,top+181,0xFF0C1926);
        g.fill(left+252,top+55+offset,left+261,top+55+offset+thumb,theme.accent());
        theme.button(g,left+14,top+184,114,17,false,x>=14 && x<128 && y>=184 && y<201,time);
        g.centeredText(font,tr("reset"),left+71,top+189,0xFFE8F4FF);
        g.fill(left+14,top+204,left+267,top+205,theme.accent());
        g.text(font,tr("radius"),left+15,top+213,0xFFE8F4FF,false);
        for(int i=1;i<=5;i++) {
            int sx=131+(i-1)*27;
            theme.button(g,left+sx,top+208,25,17,i==radius,x>=sx && x<sx+25 && y>=208 && y<225,time);
            g.centeredText(font,Integer.toString(i),left+sx+12,top+213,0xFFE8F4FF);
        }
        boolean modeHover=x>=14 && x<135 && y>=229 && y<247;
        boolean previewHover=x>=139 && x<267 && y>=229 && y<247;
        theme.button(g,left+14,top+229,121,18,staticAttachment,modeHover,time);
        g.centeredText(font,tr(staticAttachment ? "relay" : "grab"),left+74,top+234,0xFFE8F4FF);
        theme.button(g,left+139,top+229,128,18,MysteryAttachmentPreview.enabled,previewHover,time);
        g.centeredText(font,tr(MysteryAttachmentPreview.enabled ? "zones_on" : "zones_off"),left+203,top+234,0xFFE8F4FF);
        if(modeHover || previewHover || y>=208 && y<225 && x>=14 && x<267) {
            var hint=tr(modeHover ? "mode_hint" : previewHover ? "preview_hint" : "radius_hint");
            g.setTooltipForNextFrame(font,font.split(hint,208),(int)(mx/scale),(int)(my/scale));
        }
        if(hovered!=null)g.setTooltipForNextFrame(font,hovered.asItem().getDefaultInstance(),(int)(mx/scale),(int)(my/scale));
        g.pose().popMatrix();
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble) {
        double mx = mdkMouse.x(), my = mdkMouse.y(); int button = mdkMouse.button();
        double x=mx/scale-left,y=my/scale-top;
        if(button==0 && x>=251 && x<263 && y>=55 && y<181){dragging=true; scroll(y);return true;}
        if(button==0 && x>=14 && x<245 && y>=55 && y<181) {
            int index=((int)(y-55)/CELL+row)*COLS+(int)(x-14)/CELL;
            if(index<visible.size())select(visible.get(index));
            return true;
        }
        if(button==0 && x>=14 && x<128 && y>=184 && y<201){select(null);return true;}
        if(button==0 && y>=208 && y<225 && x>=131 && x<266) {
            int cell=(int)(x-131);
            if(cell%27<25){radius=1+cell/27;configure();}
            return true;
        }
        if(button==0 && y>=229 && y<247) {
            if(x>=14 && x<135){staticAttachment=!staticAttachment;configure();return true;}
            if(x>=139 && x<267){MysteryAttachmentPreview.enabled=!MysteryAttachmentPreview.enabled;return true;}
        }
        return super.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(mx/scale, my/scale, mdkMouse.buttonInfo()), mdkDouble);
    }

    private void select(Block block) {
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new MysterySkins.Select(block==null ? "" : BuiltInRegistries.BLOCK.getKey(block).toString()));
        selected=block;
    }
    private void configure() {net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new MysterySkins.Configure(radius,staticAttachment));}

    private void scroll(double y){row=(int)Math.round(Math.clamp((y-62)/112D,0,1)*maxRow());}
    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();
        if(!dragging)return super.mouseDragged(new net.minecraft.client.input.MouseButtonEvent(x/scale, y/scale, mdkMouse.buttonInfo()), dx/scale, dy/scale);
        scroll(y/scale-top);return true;
    }
    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent mdkMouse){
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();dragging=false;return super.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(x/scale, y/scale, mdkMouse.buttonInfo()));}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){row=Math.clamp(row+(dy<0?1:-1),0,maxRow());return true;}
    @Override public boolean isPauseScreen(){return false;}
}

