package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorMonitorDocument;
import java.util.Arrays;
import java.util.function.UnaryOperator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

final class CollectorMonitorEditorDocument {
    static final int ALIGN_SHIFT=0, HEADING_SHIFT=2, LIST_SHIFT=4, TABLE_SHIFT=6;
    static final int MAX_LINES=CollectorMonitorDocument.MAX_LINES;
    private static final int MAX_SPANS=CollectorMonitorDocument.MAX_SPANS;

    record Inline(int flags,int color,int background,int size) {
        static final Inline PLAIN=new Inline(0,-1,-1,0);
        Inline flags(int value) { return new Inline(value,color,background,size); }
        Inline color(int value) { return new Inline(flags,value,background,size); }
        Inline background(int value) { return new Inline(flags,color,value,size); }
        Inline size(int value) { return new Inline(flags,color,background,value); }
    }

    private String text="";
    private Inline[] styles=new Inline[0];
    private int[] paragraphs={0};

    String text() { return text; }
    Inline at(int position) { return position<0 || position>=styles.length ? Inline.PLAIN : styles[position]; }
    int paragraph(int index) { return paragraphs[index]; }
    int lineCount() { return paragraphs.length; }
    static int columns(int paragraph) { return paragraph>>>TABLE_SHIFT&15; }

    int lineStart(int line) {
        int position=0;
        for(int i=0;i<line;i++)position=end(position)+1;
        return Math.min(position,text.length());
    }

    int column(int position) {
        int column=0;
        for(int i=start(position);i<position;i++)if(text.charAt(i)=='\t')column++;
        return Math.min(column,5);
    }

    int cellStart(int position) {return Math.max(start(position),text.lastIndexOf('\t',position-1)+1);}

    int cellEnd(int position) {
        int separator=text.indexOf('\t',position);
        return separator<0 ? end(position) : Math.min(end(position),separator);
    }

    int tableEdit(int position,int action,int limit) {
        var formerText=text;
        var formerStyles=styles;
        var formerParagraphs=paragraphs.clone();
        int next=editTable(position,action,limit);
        if(next<0) {text=formerText;styles=formerStyles;paragraphs=formerParagraphs;}
        return next;
    }

    private int editTable(int position,int action,int limit) {
        int line=paragraphAt(position), cols=columns(paragraphs[line]);
        if(cols<1)return -1;
        int first=line,last=line,column=Math.min(cols-1,column(position));
        while(first>0 && columns(paragraphs[first-1])==cols)first--;
        while(last+1<paragraphs.length && columns(paragraphs[last+1])==cols)last++;
        if(action==0) {
            if(paragraphs.length>=MAX_LINES || text.length()+cols>limit)return -1;
            int at=end(position);
            if(replace(at,at,"\n"+"\t".repeat(cols-1),Inline.PLAIN,limit)<0)return -1;
            paragraphs[line+1]=cols<<TABLE_SHIFT;
            return at+1;
        }
        if(action==1) {
            int at=lineStart(line), after=end(at);
            if(after<text.length())after++;
            if(replace(at,after,"",Inline.PLAIN,limit)<0)return -1;
            return at;
        }
        if(action==2 && (cols==6 || text.length()+last-first+1>limit) || action==3 && cols==1)return -1;
        for(int row=last;row>=first;row--) {
            int at=lineStart(row);
            for(int i=0;i<column;i++)at=cellEnd(at)+1;
            int right=cellEnd(at);
            int result=action==2 ? replace(right,right,"\t",Inline.PLAIN,limit)
                    : right<end(at) ? replace(at,right+1,"",Inline.PLAIN,limit) : replace(at-1,right,"",Inline.PLAIN,limit);
            if(result<0)return -1;
            int old=paragraphs[row], value=(old&63)|((cols+(action==2 ? 1 : -1))<<TABLE_SHIFT);
            for(int c=0;c<cols;c++) {
                if(action==3 && c==column)continue;
                int index=action==2 ? c+(c>column ? 1:0) : c-(c>column ? 1:0);
                value|=CollectorMonitorDocument.cellList(old,c)<<(10+index*2);
            }
            paragraphs[row]=value;
        }
        int caret=lineStart(line);
        for(int i=0;i<Math.min(column,columns(paragraphs[line])-1);i++)caret=cellEnd(caret)+1;
        return caret;
    }

    void load(CompoundTag document,int limit) {
        String incoming=document.getStringOr("Text", "");
        int end=Math.min(limit,incoming.length());
        end=safeEnd(incoming,end);
        text=incoming.substring(0,end);
        styles=new Inline[text.length()];
        Arrays.fill(styles,Inline.PLAIN);
        var spans=document.getListOrEmpty("Spans");
        for(var value:spans) {
            var span=(CompoundTag)value;
            int start=Math.clamp(span.getIntOr("Start", 0),0,text.length());
            int stop=Math.clamp(span.getIntOr("End", 0),start,text.length());
            var inline=new Inline(span.getIntOr("Flags", 0)&15,
                    (span.get("Color") instanceof net.minecraft.nbt.NumericTag) ? span.getIntOr("Color", 0)&0xFFFFFF : -1,
                    (span.get("Background") instanceof net.minecraft.nbt.NumericTag) ? span.getIntOr("Background", 0)&0xFFFFFF : -1,
                    (span.get("Size") instanceof net.minecraft.nbt.NumericTag) ? Math.clamp(span.getIntOr("Size", 0),8,24) : 0);
            Arrays.fill(styles,start,stop,inline);
        }
        var saved=document.getIntArray("Paragraphs").orElse(new int[0]);
        paragraphs=Arrays.copyOf(saved,breaks(text,0,text.length())+1);
        if(columns(paragraphs[paragraphs.length-1])>0 && text.length()<limit && paragraphs.length<MAX_LINES)
            replace(text.length(),text.length(),"\n",Inline.PLAIN,limit);
    }

    CompoundTag save() {
        var document=new CompoundTag();
        document.putBoolean("Rich",true);
        document.putString("Text",text);
        document.putIntArray("Paragraphs",Arrays.copyOf(paragraphs,Math.min(MAX_LINES,paragraphs.length)));
        var spans=new ListTag();
        for(int start=0;start<styles.length;) {
            Inline inline=styles[start];
            int end=start+1;
            while(end<styles.length && inline.equals(styles[end]))end++;
            if(!inline.equals(Inline.PLAIN)) {
                var span=new CompoundTag();
                span.putInt("Start",start);
                span.putInt("End",end);
                if(inline.flags!=0)span.putInt("Flags",inline.flags);
                if(inline.color>=0)span.putInt("Color",inline.color);
                if(inline.background>=0)span.putInt("Background",inline.background);
                if(inline.size!=0)span.putInt("Size",inline.size);
                spans.add(span);
            }
            start=end;
        }
        document.put("Spans",spans);
        return document;
    }

    int paragraphAt(int index) { return breaks(text,0,index); }
    int start(int position) { return text.lastIndexOf('\n',position-1)+1; }
    int end(int position) {
        int next=text.indexOf('\n',position);
        return next<0 ? text.length() : next;
    }

    Inline caretStyle(int cursor) {
        return cursor>0 && text.charAt(cursor-1)!='\n' && text.charAt(cursor-1)!='\t' ? at(cursor-1) : at(cursor);
    }

    boolean apply(int start,int end,UnaryOperator<Inline> format) {
        var next=styles.clone();
        for(int index=start;index<end;index++) {
            char character=text.charAt(index);
            if(character!='\n' && character!='\t' && !CollectorMonitorDocument.lineBreak(character))next[index]=format.apply(styles[index]);
        }
        if(!fitsSpans(next) || Arrays.equals(styles,next))return false;
        styles=next;
        return true;
    }

    boolean paragraphStyle(int start,int end,int shift,int mask,int value) {
        boolean changed=false;
        for(int line=start;line<=Math.min(end,MAX_LINES-1);line++) {
            int next=(paragraphs[line]&~(mask<<shift))|(value<<shift);
            changed |= paragraphs[line]!=next;
            paragraphs[line]=next;
        }
        return changed;
    }

    int replace(int start,int end,String inserted,Inline style,int limit) {
        int first=paragraphAt(start);
        int last=paragraphAt(end);
        int room=Math.max(0,MAX_LINES-paragraphs.length+last-first);
        int length=Math.min(inserted.length(),limit-(text.length()-end+start));
        int added=0;
        for(int index=0;index<length;index++) {
            if(inserted.charAt(index)=='\n' && added==room) { length=index; break; }
            if(inserted.charAt(index)=='\n')added++;
        }
        length=safeEnd(inserted,length);
        if(length==0 && start==end) return -1;
        String addedText=inserted.substring(0,length);
        var nextStyles=new Inline[text.length()-end+start+length];
        System.arraycopy(styles,0,nextStyles,0,start);
        for(int i=0;i<length;i++)nextStyles[start+i]=addedText.charAt(i)=='\n' || addedText.charAt(i)=='\t' ? Inline.PLAIN : style;
        System.arraycopy(styles,end,nextStyles,start+length,styles.length-end);
        if(!fitsSpans(nextStyles)) {
            Arrays.fill(nextStyles,start,start+length,caretStyle(start));
            if(!fitsSpans(nextStyles))return -1;
        }
        int[] nextParagraphs=new int[paragraphs.length-(last-first)+added];
        System.arraycopy(paragraphs,0,nextParagraphs,0,first+1);
        if(start==this.start(start) && last>first && end==this.start(end)) nextParagraphs[first]=paragraphs[last];
        int continued=nextParagraphs[first]&63&~(3<<HEADING_SHIFT);
        Arrays.fill(nextParagraphs,first+1,first+1+added,continued);
        System.arraycopy(paragraphs,last+1,nextParagraphs,first+1+added,paragraphs.length-last-1);
        text=text.substring(0,start)+addedText+text.substring(end);
        styles=nextStyles;
        paragraphs=nextParagraphs;
        return start+length;
    }

    private static int breaks(String value,int start,int end) {
        int found=0;
        for(int index=start;index<end;index++)if(value.charAt(index)=='\n')found++;
        return found;
    }

    private static int safeEnd(String value,int end) {
        return end>0 && end<value.length() && Character.isHighSurrogate(value.charAt(end-1))
                && Character.isLowSurrogate(value.charAt(end)) ? end-1 : end;
    }

    private static boolean fitsSpans(Inline[] styles) {
        Inline previous=Inline.PLAIN;
        int count=0;
        for(Inline style:styles) {
            if(!style.equals(previous) && !style.equals(Inline.PLAIN) && ++count>MAX_SPANS)return false;
            previous=style;
        }
        return true;
    }
}
