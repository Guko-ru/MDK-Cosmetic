package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorMonitorDocument;
import com.mdk.cosmetic.client.CollectorMonitorEditorDocument.Inline;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.util.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractTextAreaWidget;
import net.minecraft.client.gui.components.MultilineTextField;
import net.minecraft.client.gui.components.Whence;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.StringUtil;


final class CollectorMonitorTextBox extends AbstractTextAreaWidget {
    private static final int MIN_ROW_HEIGHT=12, CELL_PADDING=3;
    private static final int INK=0xFFF2F1F8, MARKER=0xFFA8B8CD, GRID=0xFF33485B;
    private final Font font;
    private final TextModel field;
    private final Component placeholder;
    private final float displayScale;
    private final int limit;
    private final CollectorMonitorEditorDocument document=new CollectorMonitorEditorDocument();
    private final HashMap<Integer,Float> glyphWidths=new HashMap<>();
    private List<Row> rows;
    private float layoutHeight;
    private int pageColor=0xE1EFF7, pageSize=10;
    private boolean readOnly, synchronizing;
    private long focusTime;
    private Inline typing;
    private Runnable change=()->{};

    private record Range(int start,int end) {
        boolean empty() { return start==end; }
    }

    private record Glyph(int start,int end,Inline style,int size,float width,boolean gap) {}
    private record Run(int start,int end,Inline style,int size,float x,float width) {}

    private record Piece(int start,int end,float x,float[] positions,List<Run> runs,float height,boolean spacer,
                         String marker,float markerX) {
        Piece mark(String label,float at) {return new Piece(start,end,x,positions,runs,height,spacer,label,at);}
        float at(int offset) { return x+positions[Math.clamp(offset,start,end)-start]; }
        int offset(float point) {
            float local=point-x;
            for(int index=0;index+1<positions.length;index++) {
                if(positions[index+1]>positions[index] && local<(positions[index]+positions[index+1])*.5F) {
                    while(index>0 && positions[index-1]==positions[index])index--;
                    return start+index;
                }
            }
            return end;
        }

        Piece blankBelow() { return new Piece(end,end,at(end),new float[]{0},List.of(),MIN_ROW_HEIGHT,true,"",0); }
    }

    private record Row(float top,float height,List<Piece> cells,String marker,int columns,boolean firstTableLine) {}
    private record Caret(int row,Piece piece) {}

    private final class TextModel extends MultilineTextField {
        TextModel(Font font,int width) { super(font,width); }
        Range selection() {
            var selection=getSelected();
            return new Range(selection.beginIndex(),selection.endIndex());
        }
        @Override public void insertText(String value) { replaceSelection(value); }
        void update(String source) { super.setValue(source); }
    }

    CollectorMonitorTextBox(Font font,int x,int y,int width,int height,int limit,float displayScale,Component label) {
        super(x,y,width,height,label,defaultSettings(4));
        this.font=font;
        this.placeholder=label;
        this.displayScale=displayScale;
        this.limit=limit;
        field=new TextModel(font,width-totalInnerPadding());
        field.setCharacterLimit(limit);
        field.setCursorListener(()->{
            if(!synchronizing)typing=null;
            showCaret();
        });
    }

    void load(CompoundTag page) {
        var normalized=CollectorMonitorDocument.normalize(page);
        document.load(normalized,limit);
        pageColor=normalized.getIntOr("Color", 0);
        pageSize=Math.clamp(normalized.getIntOr("Size", 0),8,24);
        typing=null;
        synchronize(document.text().length());
    }

    CompoundTag document() { return document.save(); }
    void onChange(Runnable listener) { change=listener; }
    void readOnly(boolean value) { readOnly=value; }

    void defaults(int color,int size) {
        int chosen=color&0xFFFFFF, points=Math.clamp(size,8,24);
        if(chosen==pageColor && points==pageSize)return;
        pageColor=chosen;
        pageSize=points;
        rows=null;
        showCaret();
    }

    void insert(String text) { replaceSelection(text); }
    int formattingFlags() { return usedStyle().flags(); }
    int textColor() { int color=usedStyle().color(); return color<0 ? pageColor : color; }
    int backgroundColor() { return usedStyle().background(); }
    int size() { int size=usedStyle().size(); return size==0 ? pageSize : size; }
    int heading() { return paragraphField(CollectorMonitorEditorDocument.HEADING_SHIFT); }
    int alignment() { return paragraphField(CollectorMonitorEditorDocument.ALIGN_SHIFT); }
    boolean inTable() {return tableColumnsAt(field.cursor())>0;}

    int list() {
        if(!inTable())return paragraphField(CollectorMonitorEditorDocument.LIST_SHIFT);
        int cursor=field.cursor(), start=document.cellStart(cursor);
        if(document.text().lastIndexOf(CollectorMonitorDocument.CELL_BODY,cursor-1)>=start)return 0;
        return CollectorMonitorDocument.cellList(document.paragraph(document.paragraphAt(cursor)),document.column(cursor));
    }

    void editTable(int action) {
        if(readOnly)return;
        int after=document.tableEdit(field.cursor(),action,limit);
        if(after>=0) {
            synchronize(after);
            change.run();
        }
    }

    void toggleFlag(int flag) {
        var selection=field.selection();
        boolean setting=(usedStyle().flags()&flag)==0;
        apply(style->style.flags(setting ? style.flags()|flag : style.flags()&~flag),selection);
    }

    void color(int color) { apply(style->style.color(color&0xFFFFFF),field.selection()); }
    void highlight(int color) { apply(style->style.background(color<0 ? -1 : color&0xFFFFFF),field.selection()); }
    void fontSize(int size) { apply(style->style.size(Math.clamp(size,8,24)),field.selection()); }

    void heading(int target) {
        setParagraph(CollectorMonitorEditorDocument.HEADING_SHIFT,heading()==target ? 0 : Math.clamp(target,0,3));
    }

    void alignment(int target) { setParagraph(CollectorMonitorEditorDocument.ALIGN_SHIFT,Math.clamp(target,0,2)); }

    void list(int target) {
        int mode=list()==target ? 0 : Math.clamp(target,0,2);
        if(inTable()) {
            int point=field.cursor(), row=document.paragraphAt(point);
            if(document.paragraphStyle(row,row,10+2*document.column(point),3,mode))changed();
        } else setParagraph(CollectorMonitorEditorDocument.LIST_SHIFT,mode);
    }

    void clearFormatting() {
        if(readOnly)return;
        var selection=field.selection();
        if(selection.empty()) typing=Inline.PLAIN;
        boolean changed=!selection.empty() && document.apply(selection.start,selection.end,style->Inline.PLAIN);
        changed |= document.paragraphStyle(document.paragraphAt(selection.start),lastSelectedParagraph(selection),0,63,0);
        if(changed)changed();
    }

    boolean insertTable(int columns,int count) {
        if(readOnly || columns<1 || columns>6 || count<1 || count>CollectorMonitorEditorDocument.MAX_LINES)return false;
        var selection=field.selection();
        int start=selection.start, end=selection.end;
        if(tableColumnsAt(start)>0 && selection.empty()) {
            do {
                start=document.end(start);
                if(start==document.text().length())break;
                start++;
            } while(tableColumnsAt(start)>0);
            end=start;
        }
        int prefix=start>document.start(start) ? 1 : 0;
        String inserted=(prefix==1 ? "\n" : "")+("\t".repeat(columns-1)+"\n").repeat(count);
        int firstRow=document.paragraphAt(start)+prefix;
        int availableRows=CollectorMonitorEditorDocument.MAX_LINES-document.lineCount()+document.paragraphAt(end)-document.paragraphAt(start);
        if(document.text().length()-end+start+inserted.length()>limit || count+prefix>availableRows)return false;
        if(document.replace(start,end,inserted,Inline.PLAIN,limit)<0)return false;
        document.paragraphStyle(firstRow,firstRow+count-1,0,1023,columns<<CollectorMonitorEditorDocument.TABLE_SHIFT);
        int last=firstRow+count;
        document.paragraphStyle(last,last,CollectorMonitorEditorDocument.TABLE_SHIFT,15,0);
        typing=null;
        synchronize(start+prefix);
        change.run();
        return true;
    }

    private int tableColumnsAt(int position) {
        return CollectorMonitorEditorDocument.columns(document.paragraph(document.paragraphAt(position)));
    }

    private int paragraphField(int shift) { return document.paragraph(document.paragraphAt(field.cursor()))>>>shift&3; }

    private int lastSelectedParagraph(Range selection) {
        return document.paragraphAt(selection.empty() ? selection.end : selection.end-1);
    }

    private void setParagraph(int shift,int target) {
        if(readOnly)return;
        var selection=field.selection();
        int first=document.paragraphAt(selection.start), last=lastSelectedParagraph(selection);
        if(shift!=CollectorMonitorEditorDocument.LIST_SHIFT) {
            if(document.paragraphStyle(first,last,shift,3,target))changed();
            return;
        }
        boolean updated=false;
        for(int line=first;line<=last;line++) {
            if(CollectorMonitorEditorDocument.columns(document.paragraph(line))==0)
                updated |= document.paragraphStyle(line,line,shift,3,target);
        }
        if(updated)changed();
    }

    private void apply(UnaryOperator<Inline> format,Range selection) {
        if(readOnly)return;
        if(selection.empty()) {
            typing=format.apply(usedStyle());
        } else if(document.apply(selection.start,selection.end,format)) {
            changed();
        }
    }

    private Inline usedStyle() {
        var selection=field.selection();
        if(selection.empty()) return typing!=null ? typing : document.caretStyle(field.cursor());
        Inline first=null;
        for(int i=selection.start;i<selection.end;i++) {
            char character=document.text().charAt(i);
            if(character=='\n' || character=='\t')continue;
            Inline next=document.at(i);
            first=first==null ? next : new Inline(first.flags()&next.flags(),
                    first.color()==next.color() ? first.color() : -1,
                    first.background()==next.background() ? first.background() : -1,
                    first.size()==next.size() ? first.size() : 0);
        }
        return first==null ? Inline.PLAIN : first;
    }

    private void replaceSelection(String value) {
        if(readOnly)return;
        var selection=field.selection();
        String clean=StringUtil.filterText(value,true);
        boolean table=tableColumnsAt(selection.start)>0;
        if(table) clean=clean.replace('\n',' ').replace('\t',' ');
        Inline style=selection.empty() ? usedStyle() : document.at(selection.start);
        int cursor=document.replace(selection.start,selection.end,clean,style,limit);
        if(cursor<0)return;
        synchronize(cursor);
        change.run();
    }

    private void synchronize(int cursor) {
        rows=null;
        synchronizing=true;
        field.setSelecting(false);
        field.update(document.text());
        field.seekCursor(Whence.ABSOLUTE,cursor);
        synchronizing=false;
        showCaret();
    }

    private void changed() {
        rows=null;
        showCaret();
        change.run();
    }

    private void point(double x,double y,boolean selecting) {
        float py=(float)(y-getY()-innerPadding()+scrollAmount());
        var visual=layout();
        int row=0;
        while(row+1<visual.size() && py>=visual.get(row).top+visual.get(row).height)row++;
        seek(offset(visual.get(row),(float)(x-getX()-innerPadding())),selecting);
    }

    private int offset(Row row,float x) {
        if(row.columns==0)return row.cells.getFirst().offset(x);
        int col=Math.clamp((int)(x/contentWidth()*row.columns),0,row.columns-1);
        var selected=row.cells.get(col);
        return selected.offset(x);
    }

    private void seek(int position,boolean selecting) {
        field.setSelecting(selecting);
        field.seekCursor(Whence.ABSOLUTE,position);
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();
        if(!visible || !active)return false;
        if(button==0 && withinEditor(x,y)) {
            point(x,y,mdkMouse.hasShiftDown());
            return true;
        }
        return super.mouseClicked(mdkMouse, mdkDouble);
    }

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();
        if(!visible || !active)return false;
        if(super.mouseDragged(mdkMouse, dx, dy))return true;
        if(!isFocused() || button!=0 || !withinEditor(x,y))return false;
        point(x,y,true);
        return true;
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent mdkKey) {
        int key = mdkKey.key(), scanCode = mdkKey.keycode(), modifiers = mdkKey.modifiers();
        if(!visible || !active || !isFocused())return false;
        if(readOnly)return (mdkKey.isCopy() || mdkKey.isSelectAll()) && field.keyPressed(mdkKey);
        boolean control=mdkKey.hasControlDown() || (modifiers&com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL)!=0;
        boolean shift=mdkKey.hasShiftDown() || (modifiers&com.mojang.blaze3d.platform.InputConstants.MOD_SHIFT)!=0;
        if(control) {
            switch(key) {
                case com.mojang.blaze3d.platform.InputConstants.KEY_B -> {toggleFlag(1); return true;}
                case com.mojang.blaze3d.platform.InputConstants.KEY_I -> {toggleFlag(2); return true;}
                case com.mojang.blaze3d.platform.InputConstants.KEY_U -> {toggleFlag(4); return true;}
                case com.mojang.blaze3d.platform.InputConstants.KEY_A -> {
                    int caret=field.cursor();
                    seek(inTable() ? document.cellStart(caret) : 0,false);
                    seek(tableColumnsAt(caret)>0 ? document.cellEnd(caret) : document.text().length(),true);
                    return true;
                }
                default -> {}
            }
        }
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_UP || key==com.mojang.blaze3d.platform.InputConstants.KEY_DOWN) {
            var caret=caret();
            int index=Math.clamp(caret.row+(key==com.mojang.blaze3d.platform.InputConstants.KEY_UP ? -1 : 1),0,layout().size()-1);
            seek(offset(layout().get(index),caret.piece.at(field.cursor())),shift);
            return true;
        }
        if(!control && (key==com.mojang.blaze3d.platform.InputConstants.KEY_HOME || key==com.mojang.blaze3d.platform.InputConstants.KEY_END)) {
            var piece=caret().piece;
            seek(key==com.mojang.blaze3d.platform.InputConstants.KEY_HOME ? piece.start : piece.end,shift);
            return true;
        }
        if(!control && (key==com.mojang.blaze3d.platform.InputConstants.KEY_LEFT || key==com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT)) {
            var selection=field.selection();
            int step=key==com.mojang.blaze3d.platform.InputConstants.KEY_LEFT ? -1 : 1;
            int point=!shift && !selection.empty() ? (step<0 ? selection.start : selection.end) : adjacent(field.cursor(),step);
            seek(point,shift);
            return true;
        }
        int cursor=field.cursor();
        boolean table=tableColumnsAt(cursor)>0;
        boolean enter=key==com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || key==com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER;
        if(enter && shift) { softBreak(); return true; }
        if(enter && list()!=0) {
            int start=table ? document.cellStart(cursor) : document.start(cursor);
            int end=table ? document.cellEnd(cursor) : document.end(cursor);
            int item=Math.max(start,document.text().lastIndexOf(CollectorMonitorDocument.CELL_ITEM,cursor-1)+1);
            if(document.text().substring(item,end).isBlank()) {
                if(table) insertBreak(CollectorMonitorDocument.CELL_BODY);
                else list(list());
                return true;
            }
            if(table) {insertBreak(CollectorMonitorDocument.CELL_ITEM); return true;}
        }
        if(table && (key==com.mojang.blaze3d.platform.InputConstants.KEY_TAB || enter)) return navigateTable(shift,enter);
        if(!control && (key==com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE || key==com.mojang.blaze3d.platform.InputConstants.KEY_DELETE)) {
            var selection=field.selection();
            if(selection.empty()) {
                int other=adjacent(cursor,key==com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE ? -1 : 1);
                if(other==cursor)return true;
                int remove=Math.min(cursor,other);
                char value=document.text().charAt(remove);
                if(value=='\n' && (table || tableColumnsAt(other)>0))return true;
                if(table && value=='\t') {seek(other,false);return true;}
                seek(other,true);
            }
            replaceSelection("");
            return true;
        }
        return field.keyPressed(mdkKey);
    }

    private void softBreak() {
        int cursor=field.cursor();
        if(field.selection().empty() && cursor>0 && list()!=0
                && document.text().charAt(cursor-1)==CollectorMonitorDocument.SOFT_BREAK) {
            boolean table=inTable();
            seek(cursor-1,true);
            insertBreak(table ? CollectorMonitorDocument.CELL_BODY : '\n');
            if(!table && list()!=0)list(list());
        } else insertBreak(CollectorMonitorDocument.SOFT_BREAK);
    }

    private void insertBreak(char value) {
        var selection=field.selection();
        int cursor=document.replace(selection.start,selection.end,String.valueOf(value),Inline.PLAIN,limit);
        if(cursor<0)return;
        synchronize(cursor);
        change.run();
    }

    private boolean navigateTable(boolean backwards,boolean sameColumn) {
        String source=document.text();
        int cursor=field.cursor(), start=document.start(cursor), end=document.end(cursor);
        int cellStart=start, col=0;
        for(int i=start;i<cursor;i++)if(source.charAt(i)=='\t') {cellStart=i+1;col++;}
        int next;
        int followingSeparator=source.indexOf('\t',cursor);
        if(!sameColumn && !backwards && followingSeparator>=0 && followingSeparator<end) {
            next=followingSeparator+1;
        } else if(!sameColumn && backwards && cellStart>start) {
            int separator=source.lastIndexOf('\t',cellStart-2);
            next=separator>=start ? separator+1 : start;
        } else if(backwards && start>0) {
            int previousStart=document.start(start-1);
            next=sameColumn ? cellColumn(previousStart,col) : lastCell(previousStart);
        } else if(!backwards && end<source.length()) {
            next=sameColumn ? cellColumn(end+1,col) : end+1;
        } else {
            next=backwards ? start : end;
        }
        seek(next,false);
        return true;
    }

    private int cellColumn(int start,int col) {
        int end=document.end(start);
        String source=document.text();
        for(int i=start;i<end && col>0;i++) {
            if(source.charAt(i)=='\t') {start=i+1;col--;}
        }
        return start;
    }

    private int lastCell(int start) {
        int separator=document.text().lastIndexOf('\t',document.end(start)-1);
        return separator<start ? start : separator+1;
    }

    private int adjacent(int cursor,int step) {
        String source=document.text();
        if(cursor==0 && step<0 || cursor==source.length() && step>0)return cursor;
        return source.offsetByCodePoints(cursor,step);
    }

    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent mdkCharacter) {
        char value = (char) mdkCharacter.codepoint(); int modifiers = 0;
        if(!visible || !active || !isFocused() || readOnly || !StringUtil.isAllowedChatCharacter(value))return false;
        replaceSelection(Character.toString(value));
        return true;
    }

    @Override public void setFocused(boolean focused) {
        super.setFocused(focused);
        if(focused)focusTime=Util.getMillis();
    }

    private void showCaret() {
        var caret=caret();
        var row=layout().get(caret.row);
        int viewport=getHeight()-totalInnerPadding();
        if(row.top<scrollAmount())setScrollAmount(row.top);
        else if(row.top+row.height>scrollAmount()+viewport)setScrollAmount(row.top+row.height-viewport);
    }

    private Caret caret() {
        var visual=layout();
        int point=field.cursor();
        Caret previous=new Caret(0,visual.getFirst().cells.getFirst());
        for(int index=0;index<visual.size();index++) {
            var row=visual.get(index);
            for(var current:row.cells) {
                if(current.spacer)continue;
                if(point==current.start && current.start!=current.end)return new Caret(index,current);
                if(point>=current.start && point<=current.end)previous=new Caret(index,current);
                if(point>current.start && point<current.end)return previous;
            }
        }
        return previous;
    }

    @Override protected void extractBackground(GuiGraphicsExtractor g) {
        g.fill(getX(),getY(),getX()+getWidth(),getY()+getHeight(),0xEF0D121D);
        g.outline(getX(),getY(),getWidth(),getHeight(),isFocused() ? 0xFF829EAC : 0xFF344957);
    }

    @Override public void extractWidgetRenderState(GuiGraphicsExtractor g,int mx,int my,float partial) {
        extractBackground(g);
        g.enableScissor(Math.round((getX()+1)*displayScale),Math.round((getY()+1)*displayScale),
                Math.round((getX()+getWidth()-1)*displayScale),Math.round((getY()+getHeight()-1)*displayScale));
        g.pose().pushMatrix();
        g.pose().translate(getX()+innerPadding(), (float)(getY()+innerPadding()-scrollAmount()));
        extractContents(g,mx,my,partial);
        g.pose().popMatrix();
        g.disableScissor();
        extractDecorations(g);
    }

    @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial) {
        String source=document.text();
        if(source.isEmpty() && !isFocused()) {
            g.text(font,font.plainSubstrByWidth(placeholder.getString(),contentWidth()),0,0,MARKER,false);
            return;
        }
        var selection=field.selection();
        var caret=caret();
        boolean blink=isFocused() && !readOnly && (Util.getMillis()-focusTime)/460%2==0;
        var visual=layout();
        for(int i=0;i<visual.size();i++) {
            var row=visual.get(i);
            if(row.top+row.height<scrollAmount())continue;
            if(row.top>scrollAmount()+getHeight())break;
            int top=Math.round(row.top), bottom=Math.round(row.top+row.height);
            if(row.columns>0) {
                boolean lastTableLine=i+1==visual.size() || visual.get(i+1).columns!=row.columns;
                drawTable(g,row.columns,top,bottom,row.firstTableLine,lastTableLine);
            }
            if(!row.marker.isEmpty())g.text(font,row.marker,0,top+2,MARKER,false);
            for(var cell:row.cells) {
                if(!cell.marker.isEmpty())g.text(font,cell.marker,Math.round(cell.markerX),top+2,MARKER,false);
                for(var run:cell.runs) {
                    if(run.style.background()>=0) {
                        int x=Math.round(cell.x+run.x);
                        g.fill(x,top+1,Math.round(cell.x+run.x+run.width),bottom-1,0xFF000000|run.style.background());
                    }
                }
                if(selection.start<cell.end && selection.end>cell.start) {
                    int x=Math.round(cell.at(selection.start)), end=Math.round(cell.at(selection.end));
                    g.fill(x,top+1,Math.max(x+1,end),bottom-1,0xD0466D97);
                }
                for(var run:cell.runs) {
                    int color=run.style.color()<0 ? pageColor : run.style.color();
                    String label=source.substring(run.start,run.end).replace('\t',' ');
                    var styled=Component.literal(label).setStyle(fontStyle(run.style.flags()).withColor(color));
                    g.pose().pushMatrix();
                    g.pose().translate(cell.x+run.x, row.top+(row.height-run.size)*.5F);
                    g.pose().scale(run.size/9F,run.size/9F);
                    g.text(font,styled,0,0,0xFF000000|color,false);
                    g.pose().popMatrix();
                }
                if(blink && caret.row==i && caret.piece==cell) {
                    int x=Math.round(cell.at(field.cursor()));
                    g.fill(x,top+1,x+1,bottom-1,INK);
                }
            }
        }
    }

    private void drawTable(GuiGraphicsExtractor g,int columns,int top,int bottom,boolean topBorder,boolean bottomBorder) {
        int width=contentWidth();
        g.fill(0,top,width+1,bottom,0x342D5069);
        if(topBorder)g.fill(0,top,width+1,top+1,GRID);
        if(bottomBorder)g.fill(0,bottom-1,width+1,bottom,GRID);
        for(int col=0;col<=columns;col++) {
            int x=col*width/columns;
            g.fill(x,top,x+1,bottom,GRID);
        }
    }

    private List<Row> layout() {
        if(rows!=null)return rows;
        var result=new ArrayList<Row>();
        String source=document.text();
        float y=0;
        int start=0, numbered=0;
        for(int index=0;index<document.lineCount();index++) {
            int end=document.end(start), paragraph=document.paragraph(index);
            int heading=paragraph>>>CollectorMonitorEditorDocument.HEADING_SHIFT&3;
            int align=paragraph&3, list=paragraph>>>CollectorMonitorEditorDocument.LIST_SHIFT&3;
            int columns=CollectorMonitorEditorDocument.columns(paragraph);
            if(columns>=1 && columns<=6) {
                int cellStart=start;
                float width=contentWidth()/(float)columns;
                List<List<Piece>> table=new ArrayList<>(columns);
                for(int col=0;col<columns;col++) {
                    int separator=source.indexOf('\t',cellStart);
                    int cellEnd=col==columns-1 || separator<0 || separator>=end ? end : separator;
                    table.add(pieces(cellStart,cellEnd,width-2*CELL_PADDING,col*width+CELL_PADDING,align,heading,
                            CollectorMonitorDocument.cellList(paragraph,col)));
                    cellStart=Math.min(end,cellEnd+1);
                }
                int height=table.stream().mapToInt(List::size).max().orElse(1);
                for(int line=0;line<height;line++) {
                    var cells=new ArrayList<Piece>(columns);
                    for(var column:table)cells.add(line<column.size() ? column.get(line) : column.getLast().blankBelow());
                    float rowHeight=cells.stream().map(Piece::height).max(Float::compare).orElse((float)MIN_ROW_HEIGHT);
                    result.add(new Row(y,rowHeight,cells,"",columns,line==0));
                    y+=rowHeight;
                }
                numbered=0;
            } else {
                numbered=list==2 ? numbered+1 : 0;
                String marker=list==1 ? "•" : list==2 ? numbered+"." : "";
                int pad=marker.isEmpty() ? 0 : font.width(marker)+6;
                for(var piece:pieces(start,end,contentWidth()-pad,pad,align,heading,0)) {
                    result.add(new Row(y,piece.height,List.of(piece),marker,0,false));
                    y+=piece.height;
                    marker="";
                }
            }
            start=end+1;
        }
        rows=result;
        layoutHeight=y;
        return rows;
    }

    private List<Piece> pieces(int start,int end,float available,float offset,int align,int heading,int list) {
        var result=new ArrayList<Piece>();
        String source=document.text();
        int number=1;
        boolean showMarker=true;
        for(int current=start;current<=end;current++) {
            if(current<end && !CollectorMonitorDocument.lineBreak(source.charAt(current)))continue;
            String label=list==0 ? "" : list==1 ? "•" : number+".";
            int pad=label.isEmpty() ? 0 : Math.min(font.width(label)+6,(int)(available*.45F));
            var line=piecesLine(start,current,available-pad,offset+pad,align,heading);
            if(!label.isEmpty() && showMarker)line.set(0,line.getFirst().mark(label,offset));
            result.addAll(line);
            if(current==end)break;
            char separator=source.charAt(current);
            showMarker=separator==CollectorMonitorDocument.CELL_ITEM;
            if(showMarker)number++;
            if(separator==CollectorMonitorDocument.CELL_BODY)list=0;
            start=current+1;
        }
        return result;
    }

    private List<Piece> piecesLine(int start,int end,float available,float offset,int align,int heading) {
        var result=new ArrayList<Piece>();
        if(start==end) {
            result.add(new Piece(start,end,offset+alignedOffset(align,available,0),new float[]{0},List.of(),
                    Math.max(MIN_ROW_HEIGHT,points(Inline.PLAIN,heading)+3),false,"",0));
            return result;
        }
        String source=document.text();
        var glyphs=new ArrayList<Glyph>();
        for(int index=start;index<end;) {
            int code=source.codePointAt(index);
            int next=index+Character.charCount(code);
            Inline style=document.at(index);
            if(heading!=0)style=style.flags(style.flags()|CollectorMonitorDocument.BOLD);
            int size=points(style,heading);
            float width=glyphWidth(code,style.flags())*size/9F;
            glyphs.add(new Glyph(index,next,style,size,width,Character.isWhitespace(code)));
            index=next;
        }
        for(int begin=0;begin<glyphs.size();) {
            int fit=begin, gap=-1;
            float width=0;
            while(fit<glyphs.size()) {
                var glyph=glyphs.get(fit);
                if(fit>begin && width+glyph.width>available)break;
                width+=glyph.width;
                fit++;
                if(glyph.gap)gap=fit;
            }
            if(fit<glyphs.size() && gap>begin)fit=gap;
            result.add(piece(glyphs,begin,fit,available,offset,align));
            begin=fit;
        }
        return result;
    }

    private Piece piece(List<Glyph> glyphs,int begin,int fit,float available,float offset,int align) {
        int start=glyphs.get(begin).start, end=glyphs.get(fit-1).end;
        float[] edges=new float[end-start+1];
        var runs=new ArrayList<Run>();
        float x=0, height=MIN_ROW_HEIGHT;
        int spanStart=begin;
        for(int index=begin;index<fit;index++) {
            var glyph=glyphs.get(index);
            for(int pos=glyph.start;pos<glyph.end;pos++)edges[pos-start]=x;
            x+=glyph.width;
            edges[glyph.end-start]=x;
            height=Math.max(height,glyph.size+3);
            Glyph next=index+1<fit ? glyphs.get(index+1) : null;
            if(next==null || !next.style.equals(glyph.style) || next.size!=glyph.size) {
                int runStart=glyphs.get(spanStart).start;
                float runX=edges[runStart-start];
                runs.add(new Run(runStart,glyph.end,glyph.style,glyph.size,runX,x-runX));
                spanStart=index+1;
            }
        }
        return new Piece(start,end,offset+alignedOffset(align,available,x),edges,runs,height,false,"",0);
    }

    private int points(Inline inline,int heading) {
        int extra=switch(heading) {case 1 -> 6;case 2 -> 3;case 3 -> 1;default -> 0;};
        return inline.size()==0 ? Math.min(24,pageSize+extra) : inline.size();
    }

    private float glyphWidth(int code,int flags) {
        int normalized=code=='\t' ? ' ' : code;
        boolean bold=(flags&1)!=0;
        return glyphWidths.computeIfAbsent(normalized*2+(bold ? 1 : 0),ignored->
                font.getSplitter().stringWidth(FormattedText.of(Character.toString(normalized),Style.EMPTY.withBold(bold))));
    }

    private static float alignedOffset(int alignment,float available,float content) {
        return Math.max(0,available-content)*(alignment==1 ? .5F : alignment==2 ? 1F : 0F);
    }

    private static Style fontStyle(int flags) {
        return Style.EMPTY.withBold((flags&1)!=0).withItalic((flags&2)!=0)
                .withUnderlined((flags&4)!=0).withStrikethrough((flags&8)!=0);
    }

    private int contentWidth() { return getWidth()-totalInnerPadding()-SCROLLBAR_WIDTH; }

    private boolean withinEditor(double x, double y) {
        return x >= getX() && x < getX() + getWidth() && y >= getY() && y < getY() + getHeight();
    }

    @Override protected int getInnerHeight() { layout(); return Math.round(layoutHeight); }
    @Override protected double scrollRate() { return MIN_ROW_HEIGHT; }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
}

