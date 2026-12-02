package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/** Shared definition of the stored document and of its public display frame. */
public final class CollectorMonitorDocument {
    public static final int MAX_TEXT = 4096, MAX_LINES = 64, MAX_SPANS = 512;
    public static final int MIN_SIZE = 8, MAX_SIZE = 24, DEFAULT_SIZE = 10, DEFAULT_COLOR = 0xE1EFF7;
    public static final int BOLD = 1, ITALIC = 2, UNDERLINE = 4, STRIKE = 8;
    public static final char SOFT_BREAK='\u2028', CELL_ITEM='\u2029', CELL_BODY='\u0085';
    public static boolean lineBreak(char ch) {return ch==SOFT_BREAK || ch==CELL_ITEM || ch==CELL_BODY;}
    public static int cellList(int paragraph,int column) {return paragraph >>> (10+column*2) & 3;}
    private static final int MAX_API_TOKENS = 128, MAX_API_VALUE = 512, MAX_TOTAL_API_TEXT = 16_384;
    private static final int INHERIT = -1;
    private static final Pattern INLINE = Pattern.compile("\\{([^{}\\r\\n\\t]{1,128})}");
    private static final Pattern LEGACY_COLOR = Pattern.compile("color:#?[0-9A-Fa-f]{6}");
    private static final Pattern LEGACY_SIZE = Pattern.compile("size:[0-9]{1,2}");
    private static final Set<String> SOURCES = Set.of("memory", "exchange", "recycler", "import", "export", "transfer", "ship");
    private static final Style INHERITED_STYLE = new Style(0, INHERIT, INHERIT, INHERIT);

    private CollectorMonitorDocument() {}

    private record Style(int flags, int color, int background, int size) {
        Style over(Style base) {
            return new Style(flags | base.flags, color == INHERIT ? base.color : color, background,
                    size == INHERIT ? base.size : size);
        }

        CompoundTag toSegment() {
            var segment = new CompoundTag();
            segment.putInt("Color", color);
            segment.putInt("Size", size);
            if (flags != 0) segment.putInt("Flags", flags);
            if (background != INHERIT) segment.putInt("Background", background);
            return segment;
        }
    }

    private record Span(int start, int end, Style style) {
        CompoundTag toTag() {
            var tag = new CompoundTag();
            tag.putInt("Start", start);
            tag.putInt("End", end);
            if (style.flags != 0) tag.putInt("Flags", style.flags);
            if (style.color != INHERIT) tag.putInt("Color", style.color);
            if (style.background != INHERIT) tag.putInt("Background", style.background);
            if (style.size != INHERIT) tag.putInt("Size", style.size);
            return tag;
        }
    }

    /** Accepts only editor fields. Source links remain server-owned. */
    public static CompoundTag normalize(CompoundTag input) {
        if (!input.getBooleanOr("Rich", false)) return migrate(input);
        String text = documentText(input.getStringOr("Text", ""));
        int lineCount = (int) Math.min(MAX_LINES, text.chars().filter(c -> c == '\n').count() + 1);
        int[] paragraphs = new int[lineCount];
        int[] supplied = input.getIntArray("Paragraphs").orElse(new int[0]);
        for (int i = 0; i < Math.min(supplied.length, lineCount); i++) paragraphs[i] = cleanParagraph(supplied[i]);

        var spans = new ArrayList<Span>();
        var entries = input.getListOrEmpty("Spans");
        for (int i = 0; i < Math.min(entries.size(), MAX_SPANS); i++) {
            var entry = entries.getCompoundOrEmpty(i);
            Span span = readSpan(entry, text);
            if (span.start < span.end && !span.style.equals(INHERITED_STYLE)) spans.add(span);
        }
        spans.sort(Comparator.comparingInt(Span::start));
        var canonical = new ListTag();
        int end = 0;
        for (var span : spans) {
            if (span.end <= end) continue;
            canonical.add(new Span(Math.max(end, span.start), span.end, span.style).toTag());
            end = span.end;
        }
        return document(input, text, canonical, paragraphs);
    }

    private static int cleanParagraph(int value) {
        int align = value & 3, heading = value >>> 2 & 3, list = value >>> 4 & 3, cols = value >>> 6 & 15;
        if (align == 3) align = 0;
        if (cols < 1 || cols > 6) cols = 0;
        if (list == 3 || cols != 0) list = 0;
        int result=align | heading << 2 | list << 4 | cols << 6;
        for(int col=0;col<cols;col++) {
            int mode=cellList(value,col);
            if(mode<=2)result|=mode<<(10+col*2);
        }
        return result;
    }

    private static Span readSpan(CompoundTag tag, String text) {
        int start = Math.clamp(tag.getIntOr("Start", 0), 0, text.length());
        int end = Math.clamp(tag.getIntOr("End", 0), 0, text.length());
        if (start < end) {
            if (splitsCharacter(text, start)) start--;
            if (splitsCharacter(text, end)) end++;
        }
        return new Span(start, end, new Style(tag.getIntOr("Flags", 0) & 15, optionalColor(tag, "Color"),
                optionalColor(tag, "Background"), (tag.get("Size") instanceof net.minecraft.nbt.NumericTag)
                        ? Math.clamp(tag.getIntOr("Size", 0), MIN_SIZE, MAX_SIZE) : INHERIT));
    }

    private static boolean splitsCharacter(String text, int offset) {
        return offset > 0 && offset < text.length() && Character.isLowSurrogate(text.charAt(offset))
                && Character.isHighSurrogate(text.charAt(offset - 1));
    }

    private static int optionalColor(CompoundTag tag, String key) {
        return (tag.get(key) instanceof net.minecraft.nbt.NumericTag) ? tag.getIntOr(key, 0) & 0xFFFFFF : INHERIT;
    }

    private static CompoundTag document(CompoundTag input, String text, ListTag spans, int[] paragraphs) {
        var result = new CompoundTag();
        result.putBoolean("Rich", true);
        result.putString("Text", text);
        int color = optionalColor(input, "Color");
        result.putInt("Color", color == INHERIT ? DEFAULT_COLOR : color);
        result.putInt("Size", (input.get("Size") instanceof net.minecraft.nbt.NumericTag)
                ? Math.clamp(input.getIntOr("Size", 0), MIN_SIZE, MAX_SIZE) : DEFAULT_SIZE);
        result.put("Spans", spans);
        result.putIntArray("Paragraphs", paragraphs);
        return result;
    }

    private static String documentText(String input) {
        int length = Math.min(input.length(), MAX_TEXT);
        if (splitsCharacter(input, length)) length--;
        var result = new StringBuilder(input.substring(0, length));
        for (int i = 0; i < result.length(); i++) {
            char c = result.charAt(i);
            if (Character.isHighSurrogate(c) && i + 1 < result.length() && Character.isLowSurrogate(result.charAt(i + 1))) {
                i++;
            } else if (Character.isSurrogate(c)) {
                result.setCharAt(i, '\uFFFD');
            } else if (c == '\r') {
                result.setCharAt(i, i + 1 < result.length() && result.charAt(i + 1) == '\n' ? ' ' : '\n');
            } else if (c < ' ' && c != '\n' && c != '\t') {
                result.setCharAt(i, ' ');
            }
        }
        return result.toString();
    }

    private static CompoundTag migrate(CompoundTag input) {
        String source = documentText(input.getStringOr("Text", "").replace("\r\n", "\n"));
        String[] rows = source.split("\n", -1);
        int[] paragraphs = new int[Math.min(MAX_LINES, rows.length)];
        var text = new StringBuilder(source.length());
        var spans = new ListTag();
        for (int row = 0; row < rows.length; row++) {
            if (row > 0) text.append('\n');
            String raw = rows[row];
            int heading = raw.startsWith("# ") ? 1 : raw.startsWith("## ") ? 2 : raw.startsWith("### ") ? 3 : 0;
            int copied = heading == 0 ? 0 : heading + 1;
            int align = 0, color = INHERIT, size = INHERIT;
            var tokens = INLINE.matcher(raw).region(copied, raw.length());
            while (tokens.find()) {
                String token = tokens.group(1);
                boolean changesColor = LEGACY_COLOR.matcher(token).matches();
                boolean changesSize = LEGACY_SIZE.matcher(token).matches();
                if (!changesColor && !changesSize && !isLegacyAlignment(token)) continue;
                appendLegacy(text, spans, raw.substring(copied, tokens.start()), color, size);
                copied = tokens.end();
                if (changesColor) color = Integer.parseInt(token.substring(token.length() - 6), 16);
                else if (changesSize) size = Math.clamp(Integer.parseInt(token.substring(5)), MIN_SIZE, MAX_SIZE);
                else if (token.equals("align:center")) align = 1;
                else if (token.equals("align:right")) align = 2;
                else align = 0;
            }
            appendLegacy(text, spans, raw.substring(copied), color, size);
            if (row < paragraphs.length) paragraphs[row] = align | heading << 2;
        }
        return document(input, text.toString(), spans, paragraphs);
    }

    private static boolean isLegacyAlignment(String token) {
        return token.equals("align:left") || token.equals("align:center") || token.equals("align:right");
    }

    private static void appendLegacy(StringBuilder text, ListTag spans, String addition, int color, int size) {
        int start = text.length();
        text.append(addition);
        if (spans.size() < MAX_SPANS && text.length() > start && (color != INHERIT || size != INHERIT)) {
            spans.add(new Span(start, text.length(), new Style(0, color, INHERIT, size)).toTag());
        }
    }

    /** Shapes the latest data values or an unsaved client draft into identical display frames. */
    public static CompoundTag frame(CompoundTag input, Function<String, String> resolver) {
        var doc = normalize(input);
        var render = new Frame(doc, resolver);
        return render.build();
    }

    private static final class Frame {
        final String text;
        final List<Span> spans = new ArrayList<>();
        final int color, size;
        final int[] paragraphs;
        final CompoundTag values = new CompoundTag();
        final Function<String, String> resolver;
        int tokensLeft = MAX_API_TOKENS, valueChars = MAX_TOTAL_API_TEXT;

        Frame(CompoundTag doc, Function<String, String> resolver) {
            text = doc.getStringOr("Text", "");
            color = doc.getIntOr("Color", 0);
            size = doc.getIntOr("Size", 0);
            paragraphs = doc.getIntArray("Paragraphs").orElse(new int[0]);
            this.resolver = resolver;
            for (var entry : doc.getListOrEmpty("Spans")) spans.add(readSpan((CompoundTag) entry, text));
        }

        CompoundTag build() {
            var lines = new ListTag();
            int start = 0, nextNumber = 1;
            for (int i = 0; i < paragraphs.length; i++) {
                int end = text.indexOf('\n', start);
                if (end < 0) end = text.length();
                int data = paragraphs[i], align = data & 3, heading = data >>> 2 & 3, list = data >>> 4 & 3, cols = data >>> 6 & 15;
                int headingSize = switch (heading) {
                    case 1 -> 6;
                    case 2 -> 3;
                    case 3 -> 1;
                    default -> 0;
                };
                var base = new Style(heading == 0 ? 0 : BOLD, color, INHERIT, Math.min(MAX_SIZE, size + headingSize));
                if(cols==0) {
                    for(var entry:sections(start,end,align,base,list,nextNumber)) {
                        var row=(CompoundTag)entry;
                        if(heading!=0)row.putInt("Heading",heading);
                        lines.add(row);
                    }
                } else lines.add(tableRow(start,end,align,base,cols,data));
                nextNumber=list==2 ? nextNumber+1 : 1;
                start = end + 1;
            }
            var frame = new CompoundTag();
            frame.put("Lines", lines);
            frame.put("Values", values);
            return frame;
        }

        ListTag sections(int from,int end,int align,Style base,int mode,int number) {
            var group=new ListTag();
            boolean marker=true;
            for(int i=from;i<=end && group.size()<96;i++) {
                if(i<end && !lineBreak(text.charAt(i))) continue;
                var row=section(from,i,align,base);
                if(marker && mode!=0) {
                    row.putString("Prefix",mode==1 ? "• " : number++ + ". ");
                    row.putInt("List",mode);
                }
                group.add(row);
                if(i==end)break;
                char separator=text.charAt(i);
                if(separator==CELL_BODY)mode=0;
                marker=separator==CELL_ITEM;
                from=i+1;
            }
            return group;
        }

        CompoundTag tableRow(int from, int end, int align, Style base, int columns,int paragraph) {
            var cells = new ListTag();
            var text = new StringBuilder();
            int size = base.size;
            for (int col = 0; col < columns; col++) {
                int tab = col == columns - 1 ? -1 : this.text.indexOf('\t', from);
                if (tab < 0 || tab > end) tab = end;
                var parts=sections(from,tab,align,base,cellList(paragraph,col),1);
                var cell=parts.getCompoundOrEmpty(0).copy();
                if(parts.size()>1)cell.put("CellLines",parts);
                if (col > 0) text.append('\t');
                text.append(cell.getStringOr("Text", ""));
                cells.add(cell);
                size = Math.max(size, cell.getIntOr("Size", 0));
                from = Math.min(tab + 1, end);
            }
            var row = base.toSegment();
            row.putInt("Align", align);
            row.putInt("Size", size);
            row.putString("Text", text.toString());
            row.put("Cells", cells);
            return row;
        }

        CompoundTag section(int from, int end, int align, Style base) {
            var segments = new ListTag();
            var full = new StringBuilder();
            String firstIcon = "";
            var macros = INLINE.matcher(text).region(from, end);
            int cursor = from;
            while (tokensLeft > 0 && macros.find()) {
                String expression = macros.group(1);
                String icon = icon(expression);
                boolean live = icon == null && sourceExpression(expression);
                if (icon == null && !live) continue;
                tokensLeft--;
                addRange(segments, full, base, cursor, macros.start());
                cursor = macros.end();
                var appearance = styleAt(base, macros.start()).toSegment();
                if (icon != null) {
                    appearance.putString("Item", icon);
                    segments.add(appearance);
                    if (firstIcon.isEmpty()) firstIcon = icon;
                } else {
                    String resolved = resolved(expression);
                    appearance.putString("Text", resolved);
                    segments.add(appearance);
                    full.append(resolved);
                }
            }
            addRange(segments, full, base, cursor, end);
            var row = base.toSegment();
            row.putInt("Align", align);
            int highest = base.size;
            for (int i = 0; i < segments.size(); i++) highest = Math.max(highest, segments.getCompoundOrEmpty(i).getIntOr("Size", 0));
            row.putInt("Size", highest);
            row.putString("Text", full.toString());
            if (!firstIcon.isEmpty()) row.putString("Item", firstIcon);
            row.put("Segments", segments);
            return row;
        }

        String resolved(String expression) {
            String value = (values.get(expression) instanceof net.minecraft.nbt.StringTag) ? values.getStringOr(expression, "") : resolver.apply(expression);
            if (value == null) value = "—";
            int length = Math.min(value.length(), Math.min(MAX_API_VALUE, Math.max(0, valueChars)));
            if (length < value.length() && length > 0 && Character.isHighSurrogate(value.charAt(length - 1))) length--;
            value = length == 0 ? "—" : value.substring(0, length);
            if (!values.contains(expression)) values.putString(expression, value);
            valueChars -= value.length();
            return value;
        }

        void addRange(ListTag segments, StringBuilder full, Style base, int start, int end) {
            if (start >= end) return;
            int cursor = start;
            for (int i = spanAfter(start); i < spans.size(); i++) {
                var span = spans.get(i);
                if (span.start >= end) break;
                if (cursor < span.start) add(segments, full, base, cursor, span.start);
                cursor = Math.min(end, span.end);
                add(segments, full, span.style.over(base), Math.max(start, span.start), cursor);
            }
            if (cursor < end) add(segments, full, base, cursor, end);
        }

        void add(ListTag segments, StringBuilder full, Style style, int start, int end) {
            if (start >= end) return;
            String part = text.substring(start, end).replace('\t', ' ');
            var segment = style.toSegment();
            segment.putString("Text", part);
            segments.add(segment);
            full.append(part);
        }

        Style styleAt(Style base, int offset) {
            int index = spanAfter(offset);
            if (index >= spans.size() || spans.get(index).start > offset) return base;
            return spans.get(index).style.over(base);
        }

        int spanAfter(int offset) {
            int low = 0, high = spans.size();
            while (low < high) {
                int mid = (low + high) >>> 1;
                if (spans.get(mid).end <= offset) low = mid + 1;
                else high = mid;
            }
            return low;
        }
    }

    private static String icon(String expression) {
        if (!expression.startsWith("icon:")) return null;
        var key = ResourceLocation.tryParse(expression.substring(5));
        return key != null && BuiltInRegistries.ITEM.containsKey(key) ? key.toString() : null;
    }

    private static boolean sourceExpression(String expression) {
        int dot = expression.indexOf('.');
        return dot > 0 && SOURCES.contains(expression.substring(0, dot));
    }
}
