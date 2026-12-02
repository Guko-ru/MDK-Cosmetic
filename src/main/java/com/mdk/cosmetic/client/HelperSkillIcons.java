package com.mdk.cosmetic.client;



import com.mdk.cosmetic.HelperSkills;

import com.mdk.cosmetic.MDKCosmetic;

import net.minecraft.client.Minecraft;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.minecraft.resources.Identifier;



/** Uses the supplied illustrations and pixel art for skills outside those sheets. */

final class HelperSkillIcons {

    private static final int TILE_SIZE = 64;

    private static final int COLUMNS = 5;

    private static final int SOURCE_ROWS = 4;

    private static final int SOURCE_TILES = COLUMNS * SOURCE_ROWS;

    private static final String[] NUMERALS = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII"};



    private static final Identifier[] SHEETS = {

        sheet("builder"), sheet("mimic"), sheet("guardian"), sheet("phantom")

    };

    private static final Identifier[] SPECIALTIES = {

        sheet("builder_specialties"), sheet("mimic_specialties"), sheet("guardian_specialties"), sheet("phantom_specialties")

    };

    private static final int[] SPECIALTY_ROWS = {4, 4, 6, 2};

    private static final int[] MIMIC_QUESTS = {200, 205, 210, 215, 220, 225, 230, 235, 245, 250, 255, 270, 300, 305, 310, 315, 320, 325, 330};

    private static final int[] MIMIC_PORTRAITS = {

        5, 6, 7, 8, 9, specialty(0), specialty(1), specialty(2), specialty(3), specialty(4), specialty(5), 10, specialty(6), specialty(7), specialty(8), specialty(9), specialty(10), specialty(11), specialty(12)

    };

    private static final int[] MIMIC_GLYPHS = {

        0b010_111_010, 0b010_101_010, 0b001_010_100, 0b111_101_111

    };



    private HelperSkillIcons() {}



    static void draw(GuiGraphicsExtractor graphics, int branch, int node, int x, int y, int size) {

        HelperSkills.Node skill = HelperSkills.node(branch, node);

        int quest = branch == 1 ? mimicQuest(node) : -1;

        int tile = switch (branch) {

            case 0 -> workerTile(node);

            case 1 -> mimicTile(node, quest);

            case 2 -> guardianTile(node);

            default -> phantomTile(node);

        };

        if (tile < 0) tile = skill == null ? 0 : skill.icon();

        boolean custom = tile >= SOURCE_TILES;

        int index = custom ? tile - SOURCE_TILES : tile;

        int u = (index % COLUMNS) * TILE_SIZE;

        int v = (index / COLUMNS) * TILE_SIZE;

        int rows = custom ? SPECIALTY_ROWS[branch] : SOURCE_ROWS;

        graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, (custom ? SPECIALTIES : SHEETS)[branch], x, y, u, v, size, size, TILE_SIZE, TILE_SIZE, COLUMNS * TILE_SIZE, rows * TILE_SIZE);



        if (quest >= 0 && size >= 14) drawQuestStage(graphics, node - MIMIC_QUESTS[quest], x + size - 6, y + 1);

        int rank = skill == null ? 0 : skill.roman();

        if (branch == 2 && rank == 0) {

            if (repeatedGuardianRank(node, 63, 81)) rank = (node - 61) / 2;

            if (repeatedGuardianRank(node, 83, 101)) rank = (node - 81) / 2;

        }

        if (rank > 0 && size >= 9) drawRank(graphics, rank, x, y, size);

    }



    private static int workerTile(int node) {

        if (node >= 60 && node <= 71) return specialty(node - 60);

        if (node >= 72 && node <= 74) return specialty(15);

        if (node >= 75 && node <= 79) return specialty(16);

        if (node >= 80 && node <= 82) return specialty(12 + node - 80);

        if (node >= 83 && node <= 85) return specialty(17);

        if (node >= 86 && node <= 90) return specialty(18);

        return -1;

    }



    private static int mimicQuest(int node) {

        for (int i = 0; i < MIMIC_QUESTS.length; i++) {

            int start = MIMIC_QUESTS[i];

            if (node >= start && node < start + 4) return i;

        }

        return -1;

    }



    private static int mimicTile(int node, int quest) {

        if (quest >= 0) return MIMIC_PORTRAITS[quest];

        int form = HelperSkills.formAt(node);

        if (form >= 0) return MIMIC_PORTRAITS[form == 5 ? 11 : form > 5 ? form - 1 : form];

        return switch (node) {

            case 16 -> specialty(6);  // wall crawling

            case 18 -> specialty(7);  // blink

            case 20 -> specialty(8);  // attack damage

            case 22 -> specialty(9);  // attack speed

            case 149 -> specialty(10); // fire resistance

            case 159 -> specialty(11); // damage reduction

            case 169 -> specialty(12); // antidote

            case 24 -> specialty(13); // slow falling

            case 25 -> specialty(14); // movement speed

            case 27 -> specialty(15); // night vision

            default -> -1;

        };

    }



    private static boolean repeatedGuardianRank(int node, int first, int last) {

        return node >= first && node <= last && (node - first) % 2 == 0;

    }



    private static int guardianTile(int node) {

        if (node == 0) return 19;

        if (node >= 62 && node <= 81) return specialty(node % 2 == 0 ? 5 + (node - 62) / 2 : 15);

        if (node >= 82 && node <= 101) return specialty(node % 2 == 0 ? 16 + (node - 82) / 2 : 26);

        return switch (node) {

            case 60 -> specialty(0);

            case 102 -> specialty(1);

            case 103 -> specialty(2);

            case 104 -> specialty(3);

            case 105 -> specialty(4);

            default -> -1;

        };

    }



    private static int phantomTile(int node) {

        if (node == 4) return specialty(0);

        if (node >= 60 && node <= 68) return specialty(1 + node - 60);

        return -1;

    }



    private static int specialty(int index) {

        return SOURCE_TILES + index;

    }



    private static void drawQuestStage(GuiGraphicsExtractor graphics, int stage, int x, int y) {

        graphics.fill(x, y, x + 5, y + 5, 0xe508192b);

        int glyph = MIMIC_GLYPHS[stage];

        for (int i = 0; i < 9; i++) {

            if ((glyph & 1 << i) == 0) continue;

            int px = x + 1 + i % 3;

            int py = y + 1 + i / 3;

            graphics.fill(px, py, px + 1, py + 1, 0xffb1eeff);

        }

    }



    private static void drawRank(GuiGraphicsExtractor graphics, int rank, int x, int y, int size) {

        var font = Minecraft.getInstance().font;

        String label = rank < NUMERALS.length ? NUMERALS[rank] : Integer.toString(rank);

        int textWidth = font.width(label);

        float scale = Math.min(size >= 27 ? .85f : .64f, (size - 2f) / Math.max(1, textWidth + 2));

        int badgeWidth = (int) Math.ceil(textWidth * scale) + 2;

        int badgeHeight = (int) Math.ceil(font.lineHeight * scale);

        int bottom = y + size;

        graphics.fill(x, bottom - badgeHeight, x + badgeWidth, bottom, 0xe516101e);

        var pose = graphics.pose();

        pose.pushMatrix();

        pose.translate(x + 1, bottom - badgeHeight);

        pose.scale(scale, scale);

        graphics.text(font, label, 0, 0, 0xffffdf9d, false);

        pose.popMatrix();

    }



    private static Identifier sheet(String name) {

        return Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "textures/gui/helpers/" + name + ".png");

    }

}



