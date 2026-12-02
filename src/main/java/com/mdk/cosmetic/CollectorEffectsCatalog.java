package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;




public final class CollectorEffectsCatalog {

    public record Effect(String id, ParticleOptions particle, int color, int currency, int price, String advancement) {

        public Item payment() {

            return switch (currency) {

                case 1 -> MDKCosmetic.POWER_ESSENCE.get();

                case 2 -> MDKCosmetic.CHARGED_POWER_ESSENCE.get();

                case 3 -> MDKCosmetic.PURIFIED_COLLECTOR_COIN.get();

                default -> throw new IllegalStateException(id);

            };

        }

        public boolean earned(ServerPlayer player) {

            if (advancement == null) return false;

            var entry = player.level().getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, advancement));

            return entry != null && player.getAdvancements().getOrStartProgress(entry).isDone();

        }

    }



    // Each group uses the same look in the preview and only changes its scale, motion or lifecycle.

    private static final Map<String,String> VISUAL_ALIASES = aliases();

    private static final Map<String,String> AWARDS = Map.ofEntries(

            Map.entry("sakura", "helpers/master"),

            Map.entry("enchant", "challenge/ultimate_collection"),

            Map.entry("crystal", "void/collector_legacy"),

            Map.entry("vanilla_sculk_charge", "challenge/fearless_warden"),

            Map.entry("vanilla_damage_indicator", "milestone/kills_all_10000"),

            Map.entry("vanilla_explosion", "heart/defeat_heart"),

            Map.entry("vanilla_flash", "weapon/tier_4"),

            Map.entry("vanilla_gust", "void/beyond_the_horizon"),

            Map.entry("vanilla_raid_omen", "challenge/one_vs_uno"),

            Map.entry("vanilla_sculk_charge_pop", "challenge/soul_and_warden"),

            Map.entry("vanilla_sculk_soul", "kills/warden"),

            Map.entry("vanilla_crit", "milestone/kills_monsters_25"),

            Map.entry("vanilla_enchanted_hit", "challenge/complete_armor"),

            Map.entry("vanilla_elder_guardian", "kills/elder_guardian"),

            Map.entry("vanilla_falling_obsidian_tear", "void/meteor_27"),

            Map.entry("vanilla_falling_spore_blossom", "void/return_visit"),

            Map.entry("vanilla_glow", "ocean/under_pressure"),

            Map.entry("vanilla_glow_squid_ink", "ocean/first_contact"),

            Map.entry("vanilla_happy_villager", "milestone/trades_5"),

            Map.entry("vanilla_item_cobweb", "kills/spider"),

            Map.entry("vanilla_item_slime", "kills/slime"),

            Map.entry("vanilla_lava", "kills/blaze"),

            Map.entry("vanilla_nautilus", "ocean/memory_trophy"),

            Map.entry("vanilla_ominous_spawning", "void/final_shell"),

            Map.entry("vanilla_sweep_attack", "weapon/tier_1"),

            Map.entry("vanilla_totem_of_undying", "backpack/install_totem"),

            Map.entry("vanilla_trial_spawner_detection", "kills/breeze"),

            Map.entry("vanilla_trial_spawner_detection_ominous", "milestone/kills_monsters_500"),

            Map.entry("vanilla_vault_connection", "backpack/linked"),

            Map.entry("vanilla_dolphin", "ocean/storm_survivor"),

            Map.entry("vanilla_wax_on", "milestone/trades_25"),

            Map.entry("vanilla_witch", "kills/witch"),

            Map.entry("vanilla_warped_spore", "travel/the_nether"));



    public static final List<Effect> EFFECTS = build();

    private static final Map<String,Effect> BY_ID = index();

    private CollectorEffectsCatalog() {}



    private static Map<String,String> aliases() {

        var aliases = new LinkedHashMap<String,String>();

        merge(aliases,"bubble_pop","bubble","bubble_column_up","current_down");

        merge(aliases,"dolphin","underwater");

        merge(aliases,"falling_honey","dripping_honey","landing_honey","falling_nectar");

        merge(aliases,"falling_obsidian_tear","dripping_obsidian_tear","landing_obsidian_tear");

        merge(aliases,"falling_lava","dripping_lava","landing_lava","dripping_dripstone_lava","falling_dripstone_lava");

        merge(aliases,"falling_water","dripping_water","dripping_dripstone_water","falling_dripstone_water");

        merge(aliases,"falling_spore_blossom","spore_blossom_air");

        merge(aliases,"splash","rain","fishing");

        merge(aliases,"cloud","poof","spit");

        merge(aliases,"smoke","large_smoke");

        merge(aliases,"campfire_cosy_smoke","campfire_signal_smoke");

        merge(aliases,"flame","small_flame");

        merge(aliases,"reverse_portal","portal");

        merge(aliases,"entity_effect","ambient_entity_effect","effect");

        merge(aliases,"happy_villager","composter","egg_crack");

        merge(aliases,"electric_spark","wax_off");

        merge(aliases,"explosion","explosion_emitter");

        merge(aliases,"gust","small_gust","gust_emitter_large","gust_emitter_small");

        return Map.copyOf(aliases);

    }



    private static void merge(Map<String,String> aliases,String canonical,String... duplicates) {

        for (String duplicate : duplicates) aliases.put(duplicate,canonical);

    }



    private static Map<String,Effect> index() {

        var byId = new LinkedHashMap<String,Effect>();

        var byType = new LinkedHashMap<String,Effect>();

        for (var effect : EFFECTS) {

            byId.put(effect.id(),effect);

            byType.put(BuiltInRegistries.PARTICLE_TYPE.getKey(effect.particle().getType()).getPath(),effect);

        }

        VISUAL_ALIASES.forEach((alias,canonical) -> byId.put("vanilla_"+alias,byType.get(canonical)));

        return Map.copyOf(byId);

    }



    public static Effect effect(String id) { return BY_ID.get(id); }



    private static List<Effect> build() {

        var effects = new ArrayList<Effect>(List.of(

                new Effect("cloud", ParticleTypes.CLOUD, 0xCCD9EB, 0, 0, null),

                new Effect("hearts", ParticleTypes.HEART, 0xFF5D88, 0, 0, null),

                new Effect("bubbles", ParticleTypes.BUBBLE_POP, 0x91DBFF, 0, 0, null),

                new Effect("notes", ParticleTypes.NOTE, 0xAFEFA9, 1, 12, null),

                new Effect("snow", ParticleTypes.SNOWFLAKE, 0xC4EDFF, 1, 16, null),

                new Effect("sakura", ParticleTypes.CHERRY_LEAVES, 0xFFBBD8, 0, 0, null),

                new Effect("honey", ParticleTypes.FALLING_HONEY, 0xF7C563, 1, 32, null),

                new Effect("flame", ParticleTypes.SOUL_FIRE_FLAME, 0x79ECFF, 2, 2, null),

                new Effect("enchant", ParticleTypes.ENCHANT, 0xCCA8FF, 2, 3, null),

                new Effect("electric", ParticleTypes.ELECTRIC_SPARK, 0xEAFBFF, 2, 5, null),

                new Effect("firework", ParticleTypes.FIREWORK, 0xFFEBAF, 3, 1, null),

                new Effect("dragon", net.minecraft.core.particles.PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F), 0xEE8BFB, 3, 3, null),

                new Effect("void", ParticleTypes.REVERSE_PORTAL, 0xB78DFE, 3, 6, null),

                new Effect("soul", ParticleTypes.SOUL, 0x73E8F7, 0, 0, "challenge/assemble_3"),

                new Effect("memory", ParticleTypes.END_ROD, 0xE8DEFF, 0, 0, "challenge/assemble_5"),

                new Effect("omen", ParticleTypes.TRIAL_OMEN, 0x7BC4BB, 0, 0, "challenge/end_uno"),

                new Effect("resonance", ParticleTypes.SONIC_BOOM, 0x60D2DE, 0, 0, "void/final_shell")));

        effects.add(new Effect("aurora", new net.minecraft.core.particles.DustColorTransitionOptions(net.minecraft.util.ARGB.colorFromFloat(1, .25F, .8F, 1), net.minecraft.util.ARGB.colorFromFloat(1, .82F, .32F, 1), .9F),

                0x8FF6FC, 3, 4, null));

        effects.add(new Effect("gold_dust", new net.minecraft.core.particles.DustParticleOptions(net.minecraft.util.ARGB.colorFromFloat(1, 1, .75F, .25F), .85F), 0xFFDA70, 2, 4, null));

        effects.add(new Effect("crystal", new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM,

                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.AMETHYST_SHARD)),

                0xD29BFF, 1, 24, null));

        effects.add(new Effect("shale", new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,

                net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState()), 0x8F80A8, 1, 16, null));

        effects.add(new Effect("vanilla_block_marker", new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK_MARKER,

                net.minecraft.world.level.block.Blocks.AMETHYST_BLOCK.defaultBlockState()), 0x9E7FC9, 2, 2, null));

        effects.add(new Effect("vanilla_falling_dust", new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.FALLING_DUST,

                net.minecraft.world.level.block.Blocks.PINK_CONCRETE_POWDER.defaultBlockState()), 0xEAB0CD, 1, 12, null));

        effects.add(new Effect("vanilla_dust_pillar", new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.DUST_PILLAR,

                net.minecraft.world.level.block.Blocks.SOUL_SAND.defaultBlockState()), 0xA68980, 2, 2, null));

        effects.add(new Effect("vanilla_entity_effect", net.minecraft.core.particles.ColorParticleOption.create(

                ParticleTypes.ENTITY_EFFECT, .55F, .25F, .9F), 0xA475F1, 2, 1, null));

        effects.add(new Effect("vanilla_sculk_charge", new net.minecraft.core.particles.SculkChargeParticleOptions(.35F),

                0x41BDAC, 2, 3, null));

        effects.add(new Effect("vanilla_shriek", new net.minecraft.core.particles.ShriekParticleOption(0),

                0x70D2C4, 0, 0, "challenge/fearless_warden"));

        effects.add(new Effect("vanilla_vibration", new net.minecraft.core.particles.VibrationParticleOption(

                new net.minecraft.world.level.gameevent.BlockPositionSource(net.minecraft.core.BlockPos.ZERO), 16),

                0x97F4DA, 2, 2, null));

        // Keep one representative per visual and retain the original IDs for saved choices.

        var included = new java.util.HashSet<net.minecraft.core.particles.ParticleType<?>>();

        for (Effect effect : effects) included.add(effect.particle().getType());

        for (var key : BuiltInRegistries.PARTICLE_TYPE.keySet().stream().sorted().toList()) {

            if (!key.getNamespace().equals("minecraft")) continue;

            if (VISUAL_ALIASES.containsKey(key.getPath())) continue;

            if (!(BuiltInRegistries.PARTICLE_TYPE.getValue(key) instanceof net.minecraft.core.particles.SimpleParticleType particle)

                    || !included.add(particle)) continue;

            var path = key.getPath();

            int currency = path.contains("explosion") || path.contains("flash") ? 3

                    : path.contains("portal") || path.contains("flame") || path.contains("glow") ? 2 : 1;

            int price = currency == 3 ? 2 : currency == 2 ? 3 : 8;

            effects.add(new Effect("vanilla_" + path, particle, 0xAF9BE4, currency, price, null));

        }

        return effects.stream().map(effect -> {

            var advancement = AWARDS.get(effect.id());

            return advancement == null ? effect

                    : new Effect(effect.id(),effect.particle(),effect.color(),0,0,advancement);

        }).toList();

    }

}

