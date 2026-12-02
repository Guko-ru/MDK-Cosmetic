package com.mdk.cosmetic.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** Lays out the document in pixels for both the wall and its editor preview. */
final class CollectorMonitorTextLayout {
    private static final int DEFAULT_COLOR = 0xEBEAF6;
    private static final int DEFAULT_SIZE = 10;
    private static final int TABLE_BORDER = 0x6D5D83;
    private static final int ITEM_PIXELS = 16;
    private static final int MAX_DRAWN_LINES = 96;
    private static final java.util.regex.Pattern TRANSLATED=java.util.regex.Pattern.compile("\uE100([a-z0-9_:]{1,64})\uE101");

    record Page(List<Part> parts, List<Surface> surfaces) {}
    record Part(FormattedCharSequence text, ItemStack icon, float x, float y, float scale, int color) {}
    record Surface(float left, float top, float right, float bottom, int color) {}

    private CollectorMonitorTextLayout() {}

    private static String localized(String input){
        var matcher=TRANSLATED.matcher(input);var output=new StringBuffer();
        while(matcher.find()){
            String code=matcher.group(1),key=code.startsWith("m:") ? "mechanism_"+code.substring(2)
                    : code.startsWith("k:") ? "mechanism_kind_"+code.substring(2)
                    : code.startsWith("e:") ? "engine_"+code.substring(2) : "";
            String value=key.isEmpty() ? "—" : Component.translatable("screen.mdkcosmetic.ship."+key).getString();
            matcher.appendReplacement(output,java.util.regex.Matcher.quoteReplacement(value));
        }
        matcher.appendTail(output);return output.toString();
    }

    static Page layout(Font font, CompoundTag frame, int left, int top, int width, int height, float scale) {
        Canvas canvas = new Canvas(font, left, top, width, top + height, scale, MAX_DRAWN_LINES);
        var lines = frame.getListOrEmpty("Lines");
        int tableColumns = 0;
        for (int index = 0; index < lines.size(); index++) {
            var line = lines.getCompoundOrEmpty(index);
            var cells = line.getListOrEmpty("Cells");
            if (cells.size() >= 1 && cells.size() <= 6) {
                if (tableColumns != 0 && tableColumns != cells.size()) canvas.y += 3 * scale;
                if (!canvas.appendTableRow(cells, tableColumns != cells.size())) break;
                tableColumns = cells.size();
            } else {
                if (tableColumns != 0) canvas.y += 3 * scale;
                if (!canvas.appendLine(line)) break;
                tableColumns = 0;
            }
        }
        return new Page(List.copyOf(canvas.parts), List.copyOf(canvas.surfaces));
    }

    private static ItemStack icon(CompoundTag part) {
        String name = part.getStringOr("Item", "");
        if (name.isEmpty()) return ItemStack.EMPTY;
        var id = ResourceLocation.tryParse(name);
        return id == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(id)
                .map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    private static int number(CompoundTag tag, String key, int fallback) {
        return (tag.get(key) instanceof net.minecraft.nbt.NumericTag) ? tag.getIntOr(key, 0) : fallback;
    }

    private record Ink(Style style, int color, int background) {
        private static final Ink DEFAULT = new Ink(Style.EMPTY, DEFAULT_COLOR, -1);

        private Ink apply(CompoundTag tag) {
            int flags = number(tag, "Flags", -1);
            Style next = flags < 0 ? style : Style.EMPTY.withBold((flags & 1) != 0)
                    .withItalic((flags & 2) != 0).withUnderlined((flags & 4) != 0).withStrikethrough((flags & 8) != 0);
            int fill = (tag.get("Background") instanceof net.minecraft.nbt.NumericTag) ? tag.getIntOr("Background", 0) & 0xFFFFFF : background;
            return new Ink(next, number(tag, "Color", color) & 0xFFFFFF, fill);
        }
    }

    private record Run(String text, ItemStack icon, float x, float scale, Ink ink) {
        private FormattedText formatted() { return FormattedText.of(text, ink.style()); }
        private float width(Font font) {
            return (icon.isEmpty() ? font.getSplitter().stringWidth(formatted()) : ITEM_PIXELS) * scale;
        }
        private float height(Font font) { return (icon.isEmpty() ? font.lineHeight : ITEM_PIXELS) * scale; }
    }

    private static final class Canvas {
        final List<Part> parts = new ArrayList<>();
        final List<Surface> surfaces = new ArrayList<>();
        final List<Run> pending = new ArrayList<>();
        final Font font;
        final float left;
        final float width;
        final float bottom;
        final float scale;
        final int rowLimit;
        float x;
        float y;
        float contentBottom;
        float hangingIndent;
        int alignment;
        int rows;
        boolean continuation;
        boolean markerOnly;

        Canvas(Font font, float left, float top, float width, float bottom, float scale, int rowLimit) {
            this.font = font;
            this.left = left;
            this.width = width;
            this.bottom = bottom;
            this.scale = scale;
            this.rowLimit = rowLimit;
            y = top;
            contentBottom = top;
        }

        boolean appendLine(CompoundTag line) {
            alignment = line.getIntOr("Align", 0);
            int size = Math.clamp(number(line, "Size", DEFAULT_SIZE), 6, 24);
            Ink ink = Ink.DEFAULT.apply(line);
            continuation = false;
            hangingIndent = 0;
            String prefix = line.getStringOr("Prefix", "");
            if (!prefix.isBlank() && line.getIntOr("List", 0) != 0) {
                var marker = new Run(prefix, ItemStack.EMPTY, 0, size * scale / 9F,
                        new Ink(Style.EMPTY, ink.color(), -1));
                float indent = marker.width(font);
                if (indent <= width * .5F) {
                    pending.add(marker);
                    x = indent;
                    hangingIndent = indent;
                    markerOnly = true;
                }
            }
            var segments = line.getListOrEmpty("Segments");
            if (segments.isEmpty()) {
                if (!append(line, size, ink)) return false;
            } else {
                for (int index = 0; index < segments.size(); index++) {
                    var segment = segments.getCompoundOrEmpty(index);
                    int segmentSize = Math.clamp(number(segment, "Size", size), 6, 24);
                    if (!append(segment, segmentSize, ink.apply(segment))) return false;
                }
            }
            return commit(font.lineHeight * size * scale / 9F, 3 * scale);
        }

        boolean appendTableRow(ListTag cells, boolean first) {
            float cellWidth = width / cells.size();
            float padding = Math.min(4 * scale, cellWidth / 8F);
            float border = Math.min(scale, padding);
            float rowTop = y;
            float contentTop = rowTop + padding;
            float rowBottom = contentTop;
            int lines = 1;
            if (rows >= rowLimit || contentTop + font.lineHeight * .6F * scale > bottom - padding) return false;
            for (int column = 0; column < cells.size(); column++) {
                var cell = new Canvas(font, left + column * cellWidth + padding, contentTop,
                        cellWidth - 2 * padding, bottom - padding, scale, rowLimit - rows);
                var data=cells.getCompoundOrEmpty(column);
                var cellLines=data.getListOrEmpty("CellLines");
                if(cellLines.isEmpty())cell.appendLine(data);
                else for(var line:cellLines)if(!cell.appendLine((CompoundTag)line))break;
                parts.addAll(cell.parts);
                surfaces.addAll(cell.surfaces);
                rowBottom = Math.max(rowBottom, cell.contentBottom);
                lines = Math.max(lines, cell.rows);
            }
            rowBottom = Math.min(bottom, Math.max(rowBottom, contentTop + font.lineHeight * scale) + padding);
            if (first) surfaces.add(new Surface(left, rowTop, left + width, rowTop + border, TABLE_BORDER));
            surfaces.add(new Surface(left, rowBottom - border, left + width, rowBottom, TABLE_BORDER));
            surfaces.add(new Surface(left, rowTop, left + border, rowBottom, TABLE_BORDER));
            surfaces.add(new Surface(left + width - border, rowTop, left + width, rowBottom, TABLE_BORDER));
            for (int column = 1; column < cells.size(); column++) {
                float center = left + column * cellWidth;
                surfaces.add(new Surface(center - border * .5F, rowTop, center + border * .5F, rowBottom, TABLE_BORDER));
            }
            y = rowBottom;
            contentBottom = rowBottom;
            rows += lines;
            return true;
        }

        private boolean append(CompoundTag segment, int size, Ink ink) {
            float pixels = size * scale;
            float textScale = pixels / 9F;
            float textHeight = font.lineHeight * textScale;
            var item = icon(segment);
            if (!item.isEmpty()) {
                float iconWidth = Math.min(pixels, width - hangingIndent);
                if (x + iconWidth > width && !wrap(textHeight)) return false;
                add(new Run("", item, x, iconWidth / ITEM_PIXELS, ink));
                x += 3 * scale;
            }

            String remaining = localized(segment.getStringOr("Text", ""));
            while (!remaining.isEmpty()) {
                int room = Math.max(0, (int) ((width - x) / textScale + 0.001F));
                String fit = font.getSplitter().plainHeadByWidth(remaining, room, ink.style());
                boolean more = fit.length() < remaining.length();
                if (more && !Character.isWhitespace(remaining.charAt(fit.length()))) {
                    int space = lastWhitespace(fit);
                    if (space > 0) fit = fit.substring(0, space);
                    else if (!pending.isEmpty() && !markerOnly) {
                        if (!wrap(textHeight)) return false;
                        remaining = remaining.stripLeading();
                        continue;
                    }
                }
                float actualScale = textScale;
                if (fit.isEmpty()) {
                    fit = remaining.substring(0, Character.charCount(remaining.codePointAt(0)));
                    float glyphWidth = font.getSplitter().stringWidth(FormattedText.of(fit, ink.style()));
                    if (glyphWidth > 0) actualScale = Math.min(textScale, Math.max(0, width - x) / glyphWidth);
                }
                if (actualScale > 0) add(new Run(fit, ItemStack.EMPTY, x, actualScale, ink));
                remaining = remaining.substring(fit.length());
                if (!remaining.isEmpty()) {
                    if (!wrap(textHeight)) return false;
                    remaining = remaining.stripLeading();
                }
            }
            return true;
        }

        private void add(Run run) {
            pending.add(run);
            x += run.width(font);
            markerOnly = false;
        }

        private boolean wrap(float lineHeight) {
            if (!commit(lineHeight, 2 * scale)) return false;
            x = hangingIndent;
            continuation = true;
            return true;
        }

        private boolean commit(float emptyHeight, float gap) {
            trimTrailingWhitespace();
            Run last = pending.isEmpty() ? null : pending.getLast();
            float rowStart = continuation ? hangingIndent : 0;
            float usedWidth = last == null ? 0 : last.x() + last.width(font) - rowStart;
            float rowHeight = last == null ? emptyHeight : 0;
            for (Run run : pending) rowHeight = Math.max(rowHeight, run.height(font));
            if (rows >= rowLimit || y + rowHeight > bottom) return false;

            float slack = Math.max(0, width - rowStart - usedWidth);
            float offset = switch (alignment) {
                case 1 -> slack * .5F;
                case 2 -> slack;
                default -> 0;
            };
            for (Run run : pending) {
                float partLeft = left + offset + run.x();
                float partHeight = run.height(font);
                float partTop = y + (rowHeight - partHeight) * .5F;
                float partWidth = run.width(font);
                if (run.ink().background() >= 0 && partWidth > 0) {
                    surfaces.add(new Surface(partLeft, partTop, Math.min(left + width, partLeft + partWidth),
                            partTop + partHeight, run.ink().background()));
                }
                var text = run.icon().isEmpty() ? Language.getInstance().getVisualOrder(run.formatted())
                        : FormattedCharSequence.EMPTY;
                parts.add(new Part(text, run.icon(), partLeft, partTop, run.scale(), run.ink().color()));
            }
            pending.clear();
            markerOnly = false;
            x = 0;
            contentBottom = y + rowHeight;
            y = contentBottom + gap;
            rows++;
            return true;
        }

        private void trimTrailingWhitespace() {
            while (!pending.isEmpty()) {
                Run last = pending.getLast();
                if (!last.icon().isEmpty()) return;
                String visible = last.text().stripTrailing();
                if (!visible.isEmpty()) {
                    if (!visible.equals(last.text()))
                        pending.set(pending.size() - 1, new Run(visible, last.icon(), last.x(), last.scale(), last.ink()));
                    return;
                }
                pending.removeLast();
            }
        }

        private static int lastWhitespace(String text) {
            for (int index = text.length() - 1; index >= 0; index--)
                if (Character.isWhitespace(text.charAt(index))) return index;
            return -1;
        }
    }
}
