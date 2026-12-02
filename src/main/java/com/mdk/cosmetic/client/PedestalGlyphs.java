package com.mdk.cosmetic.client;



import com.mdk.cosmetic.PedestalSkills;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.minecraft.resources.Identifier;



public final class PedestalGlyphs {

    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("mdkcosmetic","textures/gui/pedestal/runes.png");

    private static final Identifier COMBAT = Identifier.fromNamespaceAndPath("mdkcosmetic","textures/gui/pedestal/combat_runes.png");

    private static final Identifier WAVE_REACH = Identifier.fromNamespaceAndPath("mdkcosmetic","textures/gui/pedestal/wave_reach.png");

    private PedestalGlyphs() {}

    public static void draw(GuiGraphicsExtractor graphics, PedestalSkills.Skill skill, int x, int y, int size) {

        if(skill==PedestalSkills.Skill.WAVE_REACH) {

            graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, WAVE_REACH, x, y, 0, 0, size, size, 32, 32, 32, 32);return;

        }

        int cell=skill.ordinal()-PedestalSkills.Skill.LUNGE.ordinal();

        if(cell<0)draw(graphics,skill.ordinal(),x,y,size);

        else graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, COMBAT, x, y, (cell%4)*32, (cell/4)*32, size, size, 32, 32, 128, 128);

    }

    static void draw(GuiGraphicsExtractor graphics, int cell, int x, int y, int size) {

        graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, ATLAS, x, y, (cell%4)*32, (cell/4)*32, size, size, 32, 32, 128, 160);

    }

}

