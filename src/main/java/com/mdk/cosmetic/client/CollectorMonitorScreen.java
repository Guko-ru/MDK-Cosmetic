package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorMonitor;
import com.mdk.cosmetic.CollectorMonitorBlockEntity;
import com.mdk.cosmetic.CollectorMonitorDocument;
import net.minecraft.ChatFormatting;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** Local document editor with the same layout as the published wall. */
public final class CollectorMonitorScreen extends Screen {
    private static final int WIDTH=574, HEIGHT=316, HINT_ROWS=4;
    private static final int INK=0xFFE8F4FF, MUTED=0xFF9CB5C6;
    private static final Box DATA=new Box(17,34,100,21), HELP=new Box(121,34,106,21);
    private static final Box CLOSE=new Box(537,12,19,18), SAVE=new Box(446,280,110,22);
    private static final Box TEXT=new Box(24,100,316,141), PREVIEW=new Box(355,65,201,207);
    private static final Box PREVIEW_MODE=new Box(483,70,66,16), PREVIEW_VIEW=new Box(363,91,185,173);
    private static final String[] TABLE_TOOLS={"add_row","remove_row","add_column","remove_column"};
    private static final Box HEADING_MENU=new Box(24,96,144,82), SIZE_MENU=new Box(47,96,147,82),
            TABLE_MENU=new Box(222,96,118,137);
    private static final int[] SIZES={8,9,10,11,12,13,14,16,18,20,22,24};

    private enum Tool {
        HEADING(24,20,"tool_heading",""), SIZE(47,22,"tool_size",""),
        BOLD(72,17,"tool_bold","B",ChatFormatting.BOLD), ITALIC(92,17,"tool_italic","I",ChatFormatting.ITALIC),
        UNDERLINE(112,17,"tool_underline","U",ChatFormatting.UNDERLINE),
        STRIKE(132,17,"tool_strike","S",ChatFormatting.STRIKETHROUGH),
        COLOR(152,20,"tool_color","A"), FILL(175,20,"tool_fill",""),
        LEFT(198,17,"align_left",""), CENTER(218,17,"align_center",""), RIGHT(238,17,"align_right",""),
        BULLETS(258,17,"tool_bullets",""), NUMBERS(278,17,"tool_numbers",""),
        TABLE(298,17,"tool_table",""), CLEAR(318,22,"tool_clear","");

        final Box box;
        final String label;
        final Component glyph;
        Tool(int x,int width,String label,String glyph,ChatFormatting... style) {
            box=new Box(x,74,width,19);
            this.label=label;
            this.glyph=Component.literal(glyph).withStyle(style);
        }
    }

    private enum Menu { NONE, HEADING, SIZE, TABLE }
    private static final Hint[] HINTS = {
            new Hint("{memory.count:minecraft:diamond}","hint_memory_count"),
            new Hint("{icon:minecraft:diamond}","hint_icon"),
            new Hint("{memory.types}","hint_memory_types"),
            new Hint("{exchange.progress}","hint_exchange_progress"),
            new Hint("{recycler.raw}","hint_recycler_raw"),
            new Hint("{recycler.processed}","hint_recycler_processed"),
            new Hint("{recycler.produced}","hint_recycler_produced"),
            new Hint("{import.moved}","hint_import_moved"),
            new Hint("{export.moved}","hint_export_moved"),
            new Hint("{import.filter}","hint_import_filter"),
            new Hint("{export.filter}","hint_export_filter"),
            new Hint("{transfer.moved}","hint_transfer_moved"),
            new Hint("{transfer.filter}","hint_transfer_filter"),
            new Hint("{exchange.coin_progress}","hint_exchange_coin_progress"),
            new Hint("{exchange.connected}","hint_exchange_connected"),
            new Hint("{recycler.active}","hint_recycler_active"),
            new Hint("{transfer.last}","hint_transfer_last"),
            new Hint("{transfer.buffer}","hint_transfer_buffer"),
            new Hint("{transfer.status}","hint_transfer_status"),
            new Hint("{transfer.enabled}","hint_transfer_enabled"),
            new Hint("{transfer.linked}","hint_transfer_linked"),
            new Hint("{transfer.blacklist}","hint_transfer_blacklist"),
            new Hint("{transfer.exact}","hint_transfer_exact"),
            new Hint("{transfer.redstone}","hint_transfer_redstone"),
            new Hint("{ship.engine}","hint_ship_engine"),
            new Hint("{ship.fuel_cost}","hint_ship_fuel_cost"),
            new Hint("{ship.fuel}","hint_ship_fuel"),
            new Hint("{ship.fuel_interval}","hint_ship_fuel_interval"),
            new Hint("{ship.fuel_remaining}","hint_ship_fuel_remaining"),
            new Hint("{ship.gear}","hint_ship_gear"),
            new Hint("{ship.mechanisms}","hint_ship_mechanisms"),
            new Hint("{ship.mechanism_count}","hint_ship_mechanism_count"),
            new Hint("{ship.mechanism.1.state}","hint_ship_mechanism_state"),
            new Hint("{ship.mechanism.1.length}","hint_ship_mechanism_length"),
            new Hint("{ship.mechanism.1.id}","hint_ship_mechanism_id")
    };

    private final EquipmentResonanceTheme theme=new EquipmentResonanceTheme();
    private final BlockPos pos;
    private CollectorMonitor.Snapshot snapshot;
    private CollectorMonitorTextBox text;
    private CollectorMonitorPalette palette;
    private CompoundTag baseline, pending, staged, sourcePreview, draftPreview;
    private CollectorMonitorTextLayout.Page previewLayout;
    private boolean help, draggingHints, selectingFill, loading, wallPreview;
    private float previewScroll, previewMaximum;
    private int left, top, hintRow;
    private float scale;
    private double time;
    private Menu menu=Menu.NONE;
    private Component status=Component.empty();

    private record Box(int x,int y,int w,int h) {
        boolean at(double px,double py) {return px>=x && px<x+w && py>=y && py<y+h;}
    }
    private record Hint(String token,String label) {}

    private CollectorMonitorScreen(CollectorMonitor.Snapshot snapshot) {
        super(tr("title"));
        this.snapshot=snapshot;
        pos=snapshot.pos();
        baseline=CollectorMonitorDocument.normalize(snapshot.page());
    }

    public static void open(CollectorMonitor.Snapshot snapshot) {
        var game=Minecraft.getInstance();
        if (game.gui.screen() instanceof CollectorMonitorScreen editor && editor.pos.equals(snapshot.pos())) {
            editor.accept(snapshot);
        } else game.gui.setScreen(new CollectorMonitorScreen(snapshot));
    }

    private static Component tr(String key,Object... args) {
        return Component.translatable("screen.mdkcosmetic.monitor."+key,args);
    }

    @Override protected void init() {
        var restore=text==null ? baseline : draft();
        scale=Math.max(.20F,Math.min(1F,Math.min((width-8F)/WIDTH,(height-8F)/HEIGHT)));
        left=Math.round((width/scale-WIDTH)/2);
        top=Math.round((height/scale-HEIGHT)/2);
        text=addWidget(new CollectorMonitorTextBox(font,left+TEXT.x,top+TEXT.y,TEXT.w,TEXT.h,
                CollectorMonitorDocument.MAX_TEXT,scale,tr("page_text")));
        text.onChange(() -> {
            staged=null;
            draftPreview=null;
            previewLayout=null;
            if (!loading) status=Component.empty();
        });
        palette=new CollectorMonitorPalette(font,theme,left+114,top+96,this::chooseColor);
        menu=Menu.NONE;
        load(restore);
        text.visible=!help;
    }

    private void load(CompoundTag page) {
        loading=true;
        text.load(page);
        text.defaults(page.getIntOr("Color", 0),page.getIntOr("Size", 0));
        text.readOnly(!snapshot.editable());
        staged=null;
        draftPreview=null;
        previewLayout=null;
        loading=false;
    }

    private CompoundTag draft() {
        if (staged==null) {
            var page=text.document();
            page.putInt("Color",baseline.getIntOr("Color", 0));
            page.putInt("Size",baseline.getIntOr("Size", 0));
            staged=CollectorMonitorDocument.normalize(page);
        }
        return staged;
    }

    private void accept(CollectorMonitor.Snapshot incoming) {
        var previous=draft();
        var received=CollectorMonitorDocument.normalize(incoming.page());
        boolean follow=pending==null && previous.equals(baseline);
        boolean saved=pending!=null && pending.equals(received);
        boolean replace=follow || saved && previous.equals(pending);
        snapshot=incoming;
        baseline=received;
        staged=null;
        draftPreview=null;
        previewLayout=null;
        if (replace || !incoming.editable()) load(received);
        text.readOnly(!incoming.editable());
        if (saved) {pending=null; status=tr("saved");}
    }

    private void save() {
        if (!snapshot.editable()) return;
        pending=draft().copy();
        status=tr("saving");
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorMonitor.Save(pos,pending));
    }

    private void chooseColor(int rgb) {
        if (selectingFill) text.highlight(rgb);
        else text.color(rgb);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial) {
        extractTransparentBackground(g);
        time=Util.getMillis()/1000.0;
        theme.update(minecraft.player);
        int x=(int)(mx/scale)-left,y=(int)(my/scale)-top;
        g.pose().pushMatrix();
        g.pose().scale(scale,scale);
        theme.background(g,left,top,WIDTH,HEIGHT,time);
        label(g,title,20,16,346,INK);
        label(g,tr("dimensions",snapshot.width(),snapshot.height()),438,17,96,MUTED);
        button(g,CLOSE,Component.literal("×"),false,true,x,y);
        button(g,DATA,tr("data"),!help,true,x,y);
        button(g,HELP,tr("help"),help,true,x,y);
        if (help) renderHelp(g,x,y);
        else renderEditor(g,x,y,partial);
        button(g,SAVE,tr("save"),false,snapshot.editable(),x,y);
        var footer=status;
        if (footer.getString().isEmpty()) {
            if (!snapshot.editable()) footer=tr("read_only");
            else if (!draft().equals(baseline)) footer=tr("unsaved");
        }
        label(g,footer,20,289,404,MUTED);
        if (palette.isOpen()) palette.render(g,left+x,top+y,partial,time);
        else if (menu!=Menu.NONE) renderMenu(g,x,y);
        else if (!help && snapshot.editable()) {
            for (Tool tool:Tool.values()) if (tool.box.at(x,y))
                g.setTooltipForNextFrame(font,tr(tool.label),left+x,top+y);
            if(PREVIEW_MODE.at(x,y))g.setTooltipForNextFrame(font,tr("preview_switch"),left+x,top+y);
        }
        g.pose().popMatrix();
    }

    private void renderEditor(GuiGraphicsExtractor g,int x,int y,float partial) {
        panel(g,new Box(17,65,330,207));
        for (Tool tool:Tool.values()) renderTool(g,tool,x,y);
        text.extractRenderState(g,left+x,top+y,partial);
        if(snapshot.editable() && text.inTable()) {
            for(int i=0;i<TABLE_TOOLS.length;i++)button(g,tableTool(i),tr(TABLE_TOOLS[i]),false,true,x,y);
        }
        panel(g,PREVIEW);
        label(g,tr("published"),365,75,181,theme.accent());
        button(g,PREVIEW_MODE,tr(wallPreview ? "preview_wall" : "preview_read"),false,true,x,y);
        renderPreview(g);
    }

    private void renderTool(GuiGraphicsExtractor g,Tool tool,int x,int y) {
        var b=tool.box;
        int flags=text.formattingFlags();
        boolean selected=switch(tool) {
            case HEADING -> text.heading()!=0 || menu==Menu.HEADING;
            case SIZE -> menu==Menu.SIZE;
            case BOLD,ITALIC,UNDERLINE,STRIKE -> (flags & 1<<(tool.ordinal()-Tool.BOLD.ordinal()))!=0;
            case COLOR,FILL -> palette.isOpen() && selectingFill==(tool==Tool.FILL);
            case LEFT,CENTER,RIGHT -> text.alignment()==tool.ordinal()-Tool.LEFT.ordinal();
            case BULLETS,NUMBERS -> text.list()==tool.ordinal()-Tool.BULLETS.ordinal()+1;
            case TABLE -> menu==Menu.TABLE;
            default -> false;
        };
        boolean enabled=snapshot.editable();
        theme.button(g,left+b.x,top+b.y,b.w,b.h,selected && enabled,enabled && b.at(x,y),time);
        int ink=enabled ? selected ? theme.accent() : INK : MUTED;
        switch(tool) {
            case HEADING -> glyph(g,b,tr("tool_heading_glyph"),ink);
            case SIZE -> glyph(g,b,Component.literal(Integer.toString(text.size())),ink);
            case COLOR -> {
                centered(g,tool.glyph,b.x+b.w/2,b.y+4,ink);
                fill(g,new Box(b.x+5,b.y+14,b.w-10,2),0xFF000000 | text.textColor());
            }
            case FILL -> {
                int fill=text.backgroundColor();
                int rgb=fill>=0 ? 0xFF000000 | fill : ink;
                fill(g,new Box(b.x+7,b.y+5,7,7),rgb);
                fill(g,new Box(b.x+5,b.y+14,b.w-10,2),rgb);
            }
            case LEFT,CENTER,RIGHT -> alignmentIcon(g,b,tool.ordinal()-Tool.LEFT.ordinal(),ink);
            case BULLETS,NUMBERS -> listIcon(g,b,tool==Tool.NUMBERS,ink);
            case TABLE -> {
                for(int i=0;i<3;i++) {
                    fill(g,new Box(b.x+4,b.y+5+i*4,9,1),ink);
                    fill(g,new Box(b.x+4+i*4,b.y+5,1,9),ink);
                }
            }
            case CLEAR -> glyph(g,b,Component.literal("T×"),ink);
            default -> glyph(g,b,tool.glyph,ink);
        }
    }

    private void alignmentIcon(GuiGraphicsExtractor g,Box b,int direction,int ink) {
        for (int row=0;row<3;row++) {
            int length=row==1 ? 5 : 9;
            int pad=switch(direction) {case 1 -> (9-length)/2; case 2 -> 9-length; default -> 0;};
            fill(g,new Box(b.x+4+pad,b.y+5+row*4,length,1),ink);
        }
    }

    private void listIcon(GuiGraphicsExtractor g,Box b,boolean numbered,int ink) {
        for (int row=0;row<3;row++) {
            int y=b.y+5+row*4;
            fill(g,new Box(b.x+8,y,6,1),ink);
            fill(g,new Box(b.x+3,y,numbered ? 3 : 1,numbered ? 1 : 2),ink);
            if (numbered) fill(g,new Box(b.x+5,y-1,1,2),ink);
        }
    }

    private CompoundTag previewFrame() {
        var level=minecraft.level;
        var published=level!=null && level.getBlockEntity(pos) instanceof CollectorMonitorBlockEntity tile
                ? tile.frame() : snapshot.frame();
        if (published==sourcePreview && draftPreview!=null) return draftPreview;
        sourcePreview=published;
        previewLayout=null;
        if (!snapshot.editable() || draft().equals(baseline)) draftPreview=published;
        else {
            var values=published.getCompoundOrEmpty("Values");
            draftPreview=CollectorMonitorDocument.frame(draft(),token -> values.contains(token) ? values.getStringOr(token, "") : "—");
        }
        return draftPreview;
    }

    private void renderPreview(GuiGraphicsExtractor g) {
        int bw=Math.max(1,snapshot.width()), bh=Math.max(1,snapshot.height());
        var display=wallPreview ? fit(PREVIEW_VIEW,bw,bh) : PREVIEW_VIEW;
        fill(g,display,0xFF060A12);
        EquipmentResonanceTheme.frame(g,left+display.x,top+display.y,display.w,display.h,0xFF405663);
        int vw=wallPreview ? bw*CollectorMonitorRenderer.PIXELS_PER_BLOCK : display.w-6;
        int vh=wallPreview ? bh*CollectorMonitorRenderer.PIXELS_PER_BLOCK : 2560;
        int padding=wallPreview ? CollectorMonitorRenderer.PADDING : 4;
        var frame=previewFrame();
        if (previewLayout==null) {
            previewLayout=CollectorMonitorTextLayout.layout(font,frame,padding,padding,vw-2*padding,vh-2*padding,1F);
            float bottom=0;
            for(var part:previewLayout.parts())bottom=Math.max(bottom,part.y()+Math.max(font.lineHeight,16)*part.scale());
            for(var surface:previewLayout.surfaces())bottom=Math.max(bottom,surface.bottom());
            previewMaximum=wallPreview ? 0 : Math.max(0,bottom-display.h+6);
            previewScroll=Math.clamp(previewScroll,0,previewMaximum);
        }
        if (previewLayout.parts().isEmpty() && previewLayout.surfaces().isEmpty()) {
            if (display.h>=24) label(g,tr("empty_page"),display.x+5,display.y+6,display.w-10,MUTED);
            return;
        }
        int trim=wallPreview ? 0 : 6;
        g.enableScissor((int)Math.floor((left+display.x)*scale),(int)Math.floor((top+display.y)*scale),
                (int)Math.ceil((left+display.x+display.w-trim)*scale),(int)Math.ceil((top+display.y+display.h)*scale));
        g.pose().pushMatrix();
        g.pose().translate(left+display.x,top+display.y-previewScroll);
        if(wallPreview)g.pose().scale(display.w/(float)vw, display.h/(float)vh);
        for (var surface:previewLayout.surfaces())
            g.fill((int)Math.floor(surface.left()),(int)Math.floor(surface.top()),(int)Math.ceil(surface.right()),
                    (int)Math.ceil(surface.bottom()),0xFF000000 | surface.color());
        g.nextStratum();
        for (var part:previewLayout.parts()) {
            g.pose().pushMatrix();
            g.pose().translate(part.x(), part.y());
            g.pose().scale(part.scale(), part.scale());
            if (part.icon().isEmpty()) g.text(font,part.text(),0,0,0xFF000000 | part.color(),false);
            else g.fakeItem(part.icon(),0,0);
            g.pose().popMatrix();
        }
        g.pose().popMatrix();
        g.disableScissor();
        if(previewMaximum>0) {
            int thumb=Math.max(16,Math.round(display.h*display.h/(display.h+previewMaximum)));
            int offset=Math.round(previewScroll*(display.h-thumb)/previewMaximum);
            fill(g,new Box(display.x+display.w-4,display.y+offset,3,thumb),theme.accent());
        }
    }

    private static Box fit(Box bounds,int width,int height) {
        float ratio=width/(float)height;
        int w=Math.max(1,Math.min(bounds.w,Math.round(bounds.h*ratio)));
        int h=Math.max(1,Math.min(bounds.h,Math.round(bounds.w/ratio)));
        return new Box(bounds.x+(bounds.w-w)/2,bounds.y+(bounds.h-h)/2,w,h);
    }

    private void renderHelp(GuiGraphicsExtractor g,int x,int y) {
        panel(g,new Box(17,65,539,207));
        label(g,tr("link_title"),25,74,510,theme.accent());
        var instruction=font.split(tr("link_instruction"),505);
        for(int line=0;line<Math.min(2,instruction.size());line++)
            g.text(font,instruction.get(line),left+25,top+89+line*11,MUTED,false);
        for(int row=0;row<HINT_ROWS && hintRow+row<HINTS.length;row++) {
            int yrow=121+row*36;
            var hint=HINTS[hintRow+row];
            fill(g,new Box(25,yrow,513,34),row%2==0 ? 0xF009141F : 0xF00F1C2A);
            label(g,Component.literal(hint.token),33,yrow+4,380,theme.accent());
            var info=font.split(tr(hint.label),393);
            for(int line=0;line<Math.min(2,info.size());line++)
                g.text(font,info.get(line),left+33,top+yrow+14+line*11,MUTED,false);
            button(g,hintButton(row),tr("insert"),false,snapshot.editable(),x,y);
        }
        fill(g,new Box(542,121,6,140),0xFF121E2A);
        fill(g,new Box(542,121+hintRow*112/Math.max(1,HINTS.length-HINT_ROWS),6,28),theme.accent());
    }

    private static Box hintButton(int row) {return new Box(441,128+row*36,90,18);}

    private void renderMenu(GuiGraphicsExtractor g,int x,int y) {
        g.pose().pushMatrix();
        g.nextStratum();
        switch(menu) {
            case HEADING -> {
                popup(g,HEADING_MENU);
                for(int i=0;i<4;i++) button(g,headingOption(i),tr("heading_"+i),i==text.heading(),true,x,y);
            }
            case SIZE -> {
                popup(g,SIZE_MENU);
                for(int i=0;i<SIZES.length;i++) button(g,sizeOption(i),Component.literal(Integer.toString(SIZES[i])),
                        text.size()==SIZES[i],true,x,y);
            }
            case TABLE -> {
                popup(g,TABLE_MENU);
                label(g,tr("table_dimensions"),TABLE_MENU.x+6,TABLE_MENU.y+7,TABLE_MENU.w-12,INK);
                int columns=0, rows=0;
                for (int row=0;row<6;row++) for (int column=0;column<6;column++)
                    if (tableCell(column,row).at(x,y)) {columns=column+1; rows=row+1;}
                for (int row=0;row<6;row++) for (int column=0;column<6;column++) {
                    var box=tableCell(column,row);
                    fill(g,box,column<columns && row<rows ? 0xFF426581 : 0xFF0B1621);
                    EquipmentResonanceTheme.frame(g,left+box.x,top+box.y,box.w,box.h,0xFF536E81);
                }
                label(g,columns>0 ? tr("dimensions_short",columns,rows) : tr("table_minimum"),
                        TABLE_MENU.x+7,TABLE_MENU.y+119,TABLE_MENU.w-14,MUTED);
            }
            default -> {}
        }
        g.pose().popMatrix();
    }

    private static Box headingOption(int index) {return new Box(28,100+index*19,136,17);}
    private static Box sizeOption(int index) {return new Box(52+index%4*35,101+index/4*23,31,20);}
    private static Box tableCell(int column,int row) {return new Box(230+column*17,117+row*15,15,13);}
    private static Box tableTool(int index) {return new Box(24+index*80,247,76,18);}

    private void popup(GuiGraphicsExtractor g,Box bounds) {
        fill(g,bounds,0xFF152432);
        EquipmentResonanceTheme.frame(g,left+bounds.x,top+bounds.y,bounds.w,bounds.h,theme.accent());
    }

    private void label(GuiGraphicsExtractor g,Component value,int x,int y,int max,int color) {
        g.text(font,font.plainSubstrByWidth(value.getString(),max),left+x,top+y,color,false);
    }
    private void centered(GuiGraphicsExtractor g,Component value,int x,int y,int color) {g.centeredText(font,value,left+x,top+y,color);}
    private void glyph(GuiGraphicsExtractor g,Box b,Component value,int color) {centered(g,value,b.x+b.w/2,b.y+5,color);}
    private void button(GuiGraphicsExtractor g,Box b,Component label,boolean selected,boolean enabled,int x,int y) {
        theme.button(g,left+b.x,top+b.y,b.w,b.h,enabled && selected,enabled && b.at(x,y),time);
        centered(g,Component.literal(font.plainSubstrByWidth(label.getString(),b.w-6)),
                b.x+b.w/2,b.y+(b.h-8)/2,enabled ? INK : MUTED);
    }
    private void fill(GuiGraphicsExtractor g,Box b,int color) {g.fill(left+b.x,top+b.y,left+b.x+b.w,top+b.y+b.h,color);}
    private void panel(GuiGraphicsExtractor g,Box b) {theme.panel(g,left+b.x,top+b.y,b.w,b.h);}

    private void tab(boolean hints) {
        help=hints;
        text.visible=!hints;
        if (hints) setFocused(null);
    }

    private boolean press(double x,double y) {
        if (CLOSE.at(x,y)) {onClose(); return true;}
        if (DATA.at(x,y) || HELP.at(x,y)) {tab(HELP.at(x,y)); return true;}
        if (SAVE.at(x,y)) {save(); return true;}
        if (help) {
            if (x>=540 && x<553 && y>=121 && y<261) {draggingHints=true; scrollHints(y); return true;}
            for(int row=0;row<HINT_ROWS && hintRow+row<HINTS.length;row++) {
                if (!hintButton(row).at(x,y) || !snapshot.editable()) continue;
                tab(false);
                text.insert(HINTS[hintRow+row].token);
                setFocused(text);
                return true;
            }
            return false;
        }
        if(PREVIEW_MODE.at(x,y)) {
            wallPreview=!wallPreview;previewLayout=null;previewScroll=0;
            return true;
        }
        if (!snapshot.editable()) return false;
        if(text.inTable()) {
            for(int i=0;i<TABLE_TOOLS.length;i++) {
                if(!tableTool(i).at(x,y))continue;
                text.editTable(i);
                setFocused(text);
                return true;
            }
        }
        for(Tool tool:Tool.values()) {
            if(!tool.box.at(x,y)) continue;
            setFocused(text);
            switch(tool) {
                case HEADING -> menu=Menu.HEADING;
                case SIZE -> menu=Menu.SIZE;
                case BOLD,ITALIC,UNDERLINE,STRIKE -> text.toggleFlag(1<<(tool.ordinal()-Tool.BOLD.ordinal()));
                case COLOR,FILL -> {
                    selectingFill=tool==Tool.FILL;
                    int selected=selectingFill ? text.backgroundColor() : text.textColor();
                    palette.open(selected<0 ? 0xF5E3A4 : selected,selectingFill);
                }
                case LEFT,CENTER,RIGHT -> text.alignment(tool.ordinal()-Tool.LEFT.ordinal());
                case BULLETS,NUMBERS -> text.list(tool.ordinal()-Tool.BULLETS.ordinal()+1);
                case TABLE -> menu=Menu.TABLE;
                case CLEAR -> text.clearFormatting();
            }
            return true;
        }
        return false;
    }

    private void chooseMenu(double x,double y) {
        switch(menu) {
            case HEADING -> {
                for (int i=0;i<4;i++) if (headingOption(i).at(x,y)) text.heading(i);
            }
            case SIZE -> {
                for (int i=0;i<SIZES.length;i++) if (sizeOption(i).at(x,y)) text.fontSize(SIZES[i]);
            }
            case TABLE -> {
                for (int row=0;row<6;row++) for (int column=0;column<6;column++)
                    if (tableCell(column,row).at(x,y)) text.insertTable(column+1,row+1);
            }
            default -> {}
        }
        menu=Menu.NONE;
    }

    private void scrollHints(double y) {
        hintRow=(int)Math.round(Math.clamp((y-135)/112,0,1)*(HINTS.length-HINT_ROWS));
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble) {
        double mx = mdkMouse.x(), my = mdkMouse.y(); int button = mdkMouse.button();
        double x=mx/scale,y=my/scale;
        if (palette.isOpen()) {palette.click(x,y,button); return true;}
        if (menu!=Menu.NONE) {if (button==0) chooseMenu(x-left,y-top); return true;}
        if (button==0 && press(x-left,y-top)) return true;
        return super.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y, mdkMouse.buttonInfo()), mdkDouble);
    }

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy) {
        double mx = mdkMouse.x(), my = mdkMouse.y(); int button = mdkMouse.button();
        if (palette.isOpen() || menu!=Menu.NONE) return true;
        if (draggingHints) {scrollHints(my/scale-top); return true;}
        return super.mouseDragged(new net.minecraft.client.input.MouseButtonEvent(mx/scale, my/scale, mdkMouse.buttonInfo()), dx/scale, dy/scale);
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent mdkMouse) {
        double mx = mdkMouse.x(), my = mdkMouse.y(); int button = mdkMouse.button();
        if (palette.isOpen() || menu!=Menu.NONE) return true;
        if (draggingHints) {draggingHints=false; return true;}
        return super.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(mx/scale, my/scale, mdkMouse.buttonInfo()));
    }

    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy) {
        if (palette.isOpen() || menu!=Menu.NONE) return true;
        if (help && dy!=0) {
            hintRow=Math.clamp(hintRow+(dy<0 ? 1 : -1),0,HINTS.length-HINT_ROWS);
            return true;
        }
        if(!help && !wallPreview && PREVIEW_VIEW.at(mx/scale-left,my/scale-top) && dy!=0) {
            previewScroll=Math.clamp(previewScroll-(float)dy*28,0,previewMaximum);
            return true;
        }
        return super.mouseScrolled(mx/scale,my/scale,dx,dy);
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent mdkKey) {
        int key = mdkKey.key(), scanCode = mdkKey.keycode(), modifiers = mdkKey.modifiers();
        if (palette.isOpen()) {palette.keyPressed(key,scanCode,modifiers); return true;}
        if (menu!=Menu.NONE) {if (key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) menu=Menu.NONE; return true;}
        if (key==com.mojang.blaze3d.platform.InputConstants.KEY_S && mdkKey.hasControlDown()) {save(); return true;}
        return super.keyPressed(mdkKey);
    }

    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent mdkCharacter) {
        char character = (char) mdkCharacter.codepoint(); int modifiers = 0;
        if (palette.isOpen()) {palette.charTyped(character,modifiers); return true;}
        return menu!=Menu.NONE || super.charTyped(mdkCharacter);
    }

    @Override public boolean isPauseScreen() {return false;}
}

