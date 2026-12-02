package com.mdk.cosmetic.client;



import com.mdk.cosmetic.PedestalSkills;

import net.minecraft.client.gui.GuiGraphics;

import net.minecraft.resources.ResourceLocation;



public final class PedestalGlyphs {

    private static final ResourceLocation ATLAS = ResourceLocation.fromNamespaceAndPath("mdkcosmetic","textures/gui/pedestal/runes.png");

    private static final ResourceLocation COMBAT = ResourceLocation.fromNamespaceAndPath("mdkcosmetic","textures/gui/pedestal/combat_runes.png");

    private static final ResourceLocation WAVE_REACH = ResourceLocation.fromNamespaceAndPath("mdkcosmetic","textures/gui/pedestal/wave_reach.png");

    private PedestalGlyphs() {}

    public static void draw(GuiGraphics graphics, PedestalSkills.Skill skill, int x, int y, int size) {

        if(skill==PedestalSkills.Skill.WAVE_REACH) {

            graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, WAVE_REACH, x, y, 0, 0, size, size, 32, 32, 32, 32);return;

        }

        int cell=skill.ordinal()-PedestalSkills.Skill.LUNGE.ordinal();

        if(cell<0)draw(graphics,skill.ordinal(),x,y,size);

        else graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, COMBAT, x, y, (cell%4)*32, (cell/4)*32, size, size, 32, 32, 128, 128);

    }

    static void draw(GuiGraphics graphics, int cell, int x, int y, int size) {

        graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, ATLAS, x, y, (cell%4)*32, (cell/4)*32, size, size, 32, 32, 128, 160);

    }

}

