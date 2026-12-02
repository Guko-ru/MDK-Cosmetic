package com.mdk.cosmetic.client;

import com.google.gson.JsonParser;
import com.mdk.cosmetic.CollectorEffectsCatalog;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;




final class CollectorParticlePreview {

    private static final Map<ResourceLocation, List<ResourceLocation>> SPRITES = new HashMap<>();

    private CollectorParticlePreview() {}



    static void draw(GuiGraphics g, CollectorEffectsCatalog.Effect effect, int x, int y, double time) {

        var type = BuiltInRegistries.PARTICLE_TYPE.getKey(effect.particle().getType());

        var sprites = SPRITES.computeIfAbsent(type, CollectorParticlePreview::load);

        var sample = itemSample(effect);

        int tint = tint(effect,time);

        g.pose().pushMatrix();

        g.nextStratum(); g.pose().translate(0, 0);



        for (int i = 0; i < 12; i++) {

            double angle = time * (1.1 + i * .02) + i * 2.399;

            int px = x + (int) (Math.cos(angle) * (37 + i % 3 * 12));

            int py = y + 70 - (int) ((time * 32 + i * 13) % 150) + (int) (Math.sin(angle) * 10);

            if (sprites.isEmpty() && !sample.isEmpty()) {

                g.pose().pushMatrix();

                g.pose().translate(px-4, py-4);

                g.pose().scale(.55F, .55F);

                g.renderFakeItem(sample,0,0);

                g.pose().popMatrix();

            } else if (sprites.isEmpty()) {

                int color = effect.color() | 0xFF000000;

                g.fill(px - 2, py, px + 3, py + 1, color);

                g.fill(px, py - 2, px + 1, py + 3, color);

            } else {

                var sprite = sprites.get(Math.floorMod((int) (time * 12) + i, sprites.size()));

                g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, sprite, px - 6, py - 6, 0, 0, 12, 12, 12, 12, 0xff000000 | tint);

            }

        }



        g.pose().popMatrix();

    }



    private static ItemStack itemSample(CollectorEffectsCatalog.Effect effect) {

        if (effect.particle() instanceof net.minecraft.core.particles.ItemParticleOption option) return option.getItem();

        if (effect.particle() instanceof net.minecraft.core.particles.BlockParticleOption option)

            return new ItemStack(option.getState().getBlock());

        return switch (effect.id()) {

            case "vanilla_elder_guardian" -> new ItemStack(Items.ELDER_GUARDIAN_SPAWN_EGG);

            case "vanilla_item_cobweb" -> new ItemStack(Items.COBWEB);

            case "vanilla_item_slime" -> new ItemStack(Items.SLIME_BALL);

            case "vanilla_item_snowball" -> new ItemStack(Items.SNOWBALL);

            default -> ItemStack.EMPTY;

        };

    }



    private static int tint(CollectorEffectsCatalog.Effect effect,double time) {

        return switch (effect.id()) {

            case "aurora" -> EquipmentResonanceTheme.mix(0xFF60DFFF,0xFFD586FF,(1+Math.sin(time*3))*.5);

            case "gold_dust", "honey", "vanilla_falling_dust", "vanilla_entity_effect" -> effect.color();

            case "snow" -> 0xB9E7FF;

            case "void" -> 0xB185DE;

            case "vanilla_smoke", "vanilla_ash" -> 0x65646B;

            case "vanilla_sneeze" -> 0xDF629C;

            case "vanilla_white_smoke" -> 0xC8BBCF;

            case "vanilla_squid_ink" -> 0x2F2434;

            case "vanilla_falling_lava" -> 0xFF670A;

            case "vanilla_falling_water", "vanilla_splash" -> 0x598BFF;

            case "vanilla_falling_spore_blossom", "vanilla_warped_spore" -> 0x60C69C;

            case "vanilla_crimson_spore" -> 0xE85E57;

            case "vanilla_mycelium", "vanilla_dust_plume" -> 0xAA8D7C;

            case "vanilla_falling_obsidian_tear" -> 0xA45AFF;

            case "vanilla_glow_squid_ink" -> 0x66DFD2;

            case "vanilla_glow" -> 0x78ACC9;

            case "vanilla_scrape" -> 0x79C9A2;

            case "vanilla_wax_on" -> 0xEC982A;

            case "vanilla_dolphin" -> 0x7DDBFA;

            case "vanilla_witch" -> 0xBA87EE;

            default -> 0xFFFFFF;

        };

    }



    private static List<ResourceLocation> load(ResourceLocation particle) {

        try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(particle.withPath(p -> "particles/" + p + ".json"))) {

            var textures = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("textures");

            if (textures == null) return List.of();

            return textures.asList().stream().map(value -> ResourceLocation.parse(value.getAsString())

                    .withPath(p -> "textures/particle/" + p + ".png")).toList();

        } catch (IOException | RuntimeException missing) {

            return List.of();

        }

    }

}

