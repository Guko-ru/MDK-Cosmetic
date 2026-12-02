package com.mdk.cosmetic.client;

import com.google.gson.JsonObject;
import com.mdk.cosmetic.CollectorHelpers;
import com.mdk.cosmetic.HelperSkills;
import com.mdk.cosmetic.MDKCosmetic;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** Read-only view of the same skill graph used by the equipment screen. */
final class CollectorWikiSkillView {
    private static final String PREFIX = "screen.mdkcosmetic.helpers.";
    private static final int GOLD = 0xFFFFCC73;
    private static final int LIGHT = 0xFFF5ECFF;
    private static final int SECONDARY = 0xFFB4ABCA;
    private static final int PANEL = 0xFF171522;
    private static final int BORDER = 0xFF41374F;
    private static final double MAX_ZOOM = 1.8;

    private record Skill(HelperSkills.Node node, double x, double y) {}
    private record Tree(List<Skill> skills, Map<Integer, Skill> byId, double minX, double maxX, double minY, double maxY) {}
    private record Area(int x, int y, int width, int height) {
        boolean has(double px, double py) {
            return px >= x && py >= y && px < x + width && py < y + height;
        }
    }
    private record Jump(Area bounds, int id) {}
    private record ItemJump(Area bounds, String id) {}

    private final List<Tree> trees = new ArrayList<>(4);
    private final List<Jump> jumps = new ArrayList<>();
    private final List<ItemJump> itemJumps = new ArrayList<>();
    private final Consumer<String> openItem;
    private Area bounds = new Area(0, 0, 0, 0);
    private Area map = bounds;
    private Area detail = bounds;
    private int branch;
    private int selected;
    private int pressed = -1;
    private int textScroll;
    private int maxTextScroll;
    private double scale;
    private double minScale;
    private double panX;
    private double panY;
    private double distance;
    private boolean dragging;

    CollectorWikiSkillView(JsonObject helpers) {
        this(helpers, null);
    }

    CollectorWikiSkillView(JsonObject helpers, Consumer<String> openItem) {
        this.openItem = openItem;
        var exported = helpers.getAsJsonArray("trees");
        for (int index = 0; index < exported.size(); index++) {
            int branch = index;
            var coordinates = exported.get(index).getAsJsonObject().getAsJsonArray("nodes");
            List<Skill> nodes = new ArrayList<>(coordinates.size());
            for (var element : coordinates) {
                var entry = element.getAsJsonObject();
                var actual = HelperSkills.node(branch, entry.get("id").getAsInt());
                if (actual != null) nodes.add(new Skill(actual, entry.get("x").getAsDouble(), entry.get("y").getAsDouble()));
            }
            var byId = nodes.stream().collect(Collectors.toUnmodifiableMap(skill -> skill.node.id(), Function.identity()));
            double minX = nodes.stream().mapToDouble(Skill::x).min().orElse(0) - 27;
            double maxX = nodes.stream().mapToDouble(Skill::x).max().orElse(0) + 27;
            double minY = nodes.stream().mapToDouble(Skill::y).min().orElse(0) - 27;
            double maxY = nodes.stream().mapToDouble(Skill::y).max().orElse(0) + 27;
            trees.add(new Tree(List.copyOf(nodes), byId, minX, maxX, minY, maxY));
        }
    }

    void render(GuiGraphicsExtractor g, Font font, int x, int y, int width, int height, int mouseX, int mouseY) {
        if (trees.isEmpty() || width < 150 || height < 100) return;
        Area next = new Area(x, y, width, height);
        if (!bounds.equals(next)) {
            bounds = next;
            int side = Math.max(80, width * 35 / 100);
            map = new Area(x, y + 39, width - side - 5, height - 39);
            detail = new Area(x + map.width + 5, map.y, side, map.height);
            fit();
        }
        int color = 0xFF000000 | CollectorHelpers.COLORS[branch];
        for (int index = 0; index < trees.size(); index++) {
            Area area = tab(index);
            drawButton(g, area, index == branch ? color : BORDER, area.has(mouseX, mouseY));
            var label = font.plainSubstrByWidth(Component.translatable(PREFIX + CollectorHelpers.BRANCHES[index]).getString(), area.width - 8);
            g.centeredText(font, label, area.x + area.width / 2, area.y + 5, LIGHT);
        }
        String[] labels = {"−", "+", "Обзор"};
        for (int i = 0; i < labels.length; i++) {
            Area area = zoomButton(i);
            drawButton(g, area, BORDER, area.has(mouseX, mouseY));
            g.centeredText(font, labels[i], area.x + area.width / 2, area.y + 4, LIGHT);
        }
        renderMap(g, color, mouseX, mouseY);
        renderDetail(g, font, color);
    }

    private void renderMap(GuiGraphicsExtractor g, int color, int mouseX, int mouseY) {
        g.fill(map.x, map.y, map.x + map.width, map.y + map.height, 0xFF100E18);
        g.enableScissor(map.x, map.y, map.x + map.width, map.y + map.height);
        int grid = Math.max(10, (int) Math.round(32 * scale));
        for (int gx = map.x + Math.floorMod((int) panX, grid); gx < map.x + map.width; gx += grid) {
            g.fill(gx, map.y, gx + 1, map.y + map.height, 0xFF1D182A);
        }
        for (int gy = map.y + Math.floorMod((int) panY, grid); gy < map.y + map.height; gy += grid) {
            g.fill(map.x, gy, map.x + map.width, gy + 1, 0xFF1D182A);
        }
        Tree tree = tree();
        Set<Integer> path = new HashSet<>();
        for (Skill current = tree.byId.get(selected); current != null; current = tree.byId.get(current.node.parent())) {
            path.add(current.node.id());
        }
        int hover = hit(mouseX, mouseY);
        for (Skill skill : tree.skills) {
            Skill parent = tree.byId.get(skill.node.parent());
            if (parent == null) continue;
            int fromX = sx(parent), fromY = sy(parent), toX = sx(skill), toY = sy(skill);
            if (Math.max(fromX, toX) < map.x || Math.min(fromX, toX) > map.x + map.width
                    || Math.max(fromY, toY) < map.y || Math.min(fromY, toY) > map.y + map.height) continue;
            int length = (int) Math.round(Math.hypot(toX - fromX, toY - fromY));
            if (length < 1) continue;
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(fromX, fromY);
            pose.rotate((float) Math.atan2(toY - fromY, toX - fromX));
            g.fill(0, 0, length, scale > .7 ? 2 : 1, path.contains(skill.node.id()) ? GOLD : muted(color));
            pose.popMatrix();
        }
        for (Skill skill : tree.skills) {
            int size = size(skill);
            int x = sx(skill) - size / 2, y = sy(skill) - size / 2;
            if (x + size < map.x || x >= map.x + map.width || y + size < map.y || y >= map.y + map.height) continue;
            int outline = skill.node.id() == selected || skill.node.id() == hover ? LIGHT
                    : path.contains(skill.node.id()) ? GOLD : color;
            g.fill(x - 1, y - 1, x + size + 1, y + size + 1, outline);
            HelperSkillIcons.draw(g, branch, skill.node.id(), x, y, size);
        }
        g.disableScissor();
        g.outline(map.x, map.y, map.width, map.height, BORDER);
    }

    private void renderDetail(GuiGraphicsExtractor g, Font font, int color) {
        jumps.clear();
        itemJumps.clear();
        g.fill(detail.x, detail.y, detail.x + detail.width, detail.y + detail.height, PANEL);
        g.outline(detail.x, detail.y, detail.width, detail.height, BORDER);
        Skill skill = tree().byId.get(selected);
        if (skill == null) return;
        int x = detail.x + 7, y = detail.y + 7 - textScroll, width = detail.width - 14;
        int textEnd = detail.y + detail.height - 2;
        g.enableScissor(detail.x + 1, detail.y + 1, detail.x + detail.width - 1, textEnd);
        HelperSkillIcons.draw(g, branch, selected, x, y, 23);
        int endTitle = drawText(g, font, name(skill), x + 28, y + 2, Math.max(30, width - 28), LIGHT);
        y = Math.max(y + 29, endTitle + 4);
        y = drawText(g, font, Component.translatable(PREFIX + skill.node.detail()), x, y, width, SECONDARY) + 4;
        y = drawCost(g, font, x, y, width, new ItemStack(MDKCosmetic.POWER_ESSENCE.get()), skill.node.shards());
        if (skill.node.item() != null) y = drawCost(g, font, x, y, width, new ItemStack(skill.node.item()), skill.node.quantity());
        if (skill.node.mob() != null) {
            y = drawText(g, font, Component.literal("Победы · ").append(skill.node.mob().getDescription())
                    .append(" × " + skill.node.kills()), x, y, width, SECONDARY) + 4;
        }
        if (skill.node.level() > 0) {
            y = drawText(g, font, Component.translatable(PREFIX + "level_gate", skill.node.level()), x, y, width, GOLD) + 4;
        }
        Skill parent = tree().byId.get(skill.node.parent());
        if (parent != null) y = drawJump(g, font, parent, "← ", x, y, width, color);
        for (Skill child : tree().skills) {
            if (child.node.parent() == selected) y = drawJump(g, font, child, "→ ", x, y, width, color);
        }
        g.disableScissor();
        maxTextScroll = Math.max(0, y + textScroll - textEnd);
        textScroll = Math.min(textScroll, maxTextScroll);
        if (maxTextScroll > 0) {
            int pixels = detail.height - 12;
            int thumb = Math.max(9, pixels * pixels / (pixels + maxTextScroll));
            int top = detail.y + 6 + (pixels - thumb) * textScroll / maxTextScroll;
            g.fill(detail.x + detail.width - 4, top, detail.x + detail.width - 2, top + thumb, color);
        }
    }

    private int drawJump(GuiGraphicsExtractor g, Font font, Skill skill, String prefix, int x, int y, int width, int color) {
        Component caption = Component.literal(prefix).append(name(skill));
        int end = drawText(g, font, caption, x, y + 2, width, color) + 3;
        jumps.add(new Jump(new Area(x, y, width, end - y), skill.node.id()));
        return end;
    }

    private int drawCost(GuiGraphicsExtractor g, Font font, int x, int y, int width, ItemStack item, int count) {
        g.item(item, x, y);
        var text = Component.literal(count + " × ").append(item.getHoverName());
        int end = Math.max(y + 19, drawText(g, font, text, x + 19, y + 3, width - 19, openItem == null ? LIGHT : GOLD) + 3);
        if (openItem != null) itemJumps.add(new ItemJump(new Area(x, y, width, end - y),
                BuiltInRegistries.ITEM.getKey(item.getItem()).toString()));
        return end;
    }

    private static int drawText(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int width, int color) {
        for (FormattedCharSequence line : font.split(text, Math.max(15, width))) {
            g.text(font, line, x, y, color, false);
            y += font.lineHeight + 2;
        }
        return y;
    }

    private void select(int id, boolean center) {
        Skill skill = tree().byId.get(id);
        if (skill == null) return;
        selected = id;
        textScroll = 0;
        if (center) {
            scale = Math.max(scale, .75);
            panX = -skill.x * scale;
            panY = -skill.y * scale;
        }
    }

    boolean click(double x, double y, int button) {
        if (button != 0 || !bounds.has(x, y) || trees.isEmpty()) return false;
        for (int i = 0; i < trees.size(); i++) {
            if (tab(i).has(x, y)) {
                branch = i;
                select(0, false);
                fit();
                return true;
            }
        }
        if (zoomButton(0).has(x, y)) zoom(1 / 1.22, centerX(), centerY());
        else if (zoomButton(1).has(x, y)) zoom(1.22, centerX(), centerY());
        else if (zoomButton(2).has(x, y)) fit();
        else if (detail.has(x, y)) {
            for (ItemJump jump : itemJumps) {
                if (jump.bounds.has(x, y)) {
                    openItem.accept(jump.id);
                    return true;
                }
            }
            for (Jump jump : jumps) {
                if (jump.bounds.has(x, y)) {
                    select(jump.id, true);
                    break;
                }
            }
        } else if (map.has(x, y)) {
            dragging = true;
            pressed = hit(x, y);
            distance = 0;
        }
        return true;
    }

    boolean drag(double x, double y, int button, double dragX, double dragY) {
        if (!dragging || button != 0) return false;
        distance += Math.hypot(dragX, dragY);
        if (distance >= 3) {
            panX += dragX;
            panY += dragY;
        }
        return true;
    }

    boolean release() {
        if (!dragging) return false;
        dragging = false;
        if (distance < 3 && pressed >= 0) select(pressed, false);
        pressed = -1;
        return true;
    }

    boolean scroll(double x, double y, double dy) {
        if (!bounds.has(x, y) || trees.isEmpty()) return false;
        if (map.has(x, y)) zoom(Math.pow(1.20, dy), x, y);
        else if (detail.has(x, y)) textScroll = Math.clamp(textScroll - (int) (dy * 20), 0, maxTextScroll);
        return true;
    }

    private void fit() {
        Tree tree = tree();
        scale = Math.min(1.0, Math.min((map.width - 8) / (tree.maxX - tree.minX), (map.height - 8) / (tree.maxY - tree.minY)));
        scale = Math.max(.025, scale);
        minScale = scale * .8;
        panX = -(tree.minX + tree.maxX) * scale / 2;
        panY = -(tree.minY + tree.maxY) * scale / 2;
    }

    private void zoom(double by, double x, double y) {
        double factor = Math.clamp(scale * by, minScale, MAX_ZOOM);
        double fx = x - centerX(), fy = y - centerY();
        panX = fx - (fx - panX) * factor / scale;
        panY = fy - (fy - panY) * factor / scale;
        scale = factor;
    }

    private int hit(double x, double y) {
        if (!map.has(x, y)) return -1;
        Skill best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (Skill skill : tree().skills) {
            double px = sx(skill) - x, py = sy(skill) - y, squared = px * px + py * py;
            int radius = size(skill) / 2 + 2;
            if (Math.abs(px) <= radius && Math.abs(py) <= radius && squared < distance) {
                best = skill;
                distance = squared;
            }
        }
        return best == null ? -1 : best.node.id();
    }

    private Tree tree() { return trees.get(branch); }
    private double centerX() { return map.x + map.width / 2.0; }
    private double centerY() { return map.y + map.height / 2.0; }
    private int sx(Skill skill) { return (int) Math.round(centerX() + panX + skill.x * scale); }
    private int sy(Skill skill) { return (int) Math.round(centerY() + panY + skill.y * scale); }
    private int size(Skill skill) { return Math.max(3, (int) Math.round((skill.node.active() ? 46 : 34) * scale)); }
    private static Component name(Skill skill) { return Component.translatable(PREFIX + skill.node.name()); }
    private static int muted(int color) { return EquipmentResonanceTheme.mix(0xFF1C1828, color, .35); }

    private Area tab(int index) {
        int width = bounds.width / trees.size();
        return new Area(bounds.x + width * index, bounds.y, width - 3, 18);
    }

    private Area zoomButton(int index) {
        int[] widths = {17, 17, 47};
        return new Area(bounds.x + index * 20, bounds.y + 20, widths[index], 16);
    }

    private static void drawButton(GuiGraphicsExtractor g, Area area, int color, boolean hovered) {
        int x = area.x, y = area.y;
        g.fill(x, y, x + area.width, y + area.height, hovered ? 0xFF2C253C : PANEL);
        g.outline(x, y, area.width, area.height, color);
    }
}
