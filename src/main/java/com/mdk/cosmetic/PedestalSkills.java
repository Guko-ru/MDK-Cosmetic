package com.mdk.cosmetic;



import java.util.List;

import java.util.Locale;

import net.minecraft.core.component.DataComponents;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.network.chat.Component;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.world.entity.EquipmentSlot;

import net.minecraft.world.entity.player.Player;

import net.minecraft.core.component.DataComponents;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.component.CustomData;



/** Progress belongs to the individual piece, including when its owner changes. */

public final class PedestalSkills {

    private static final String ROOT = "PedestalSkills";

    private static final String CALIBRATION = "PedestalToolTier";

    public static final int FIRST_BUTTON = 16;

    public static final int CALIBRATE_BUTTON = 96;

    private enum Kind {SWORD, HELMET, CHEST, LEGS, FEET, TOOL, OTHER}

    public enum Skill {

        ECHO(Kind.SWORD, 1, "ghost_jade"), PUSH(Kind.SWORD, 2, "windglass"),

        STORM(Kind.SWORD, 3, "spark_resin"), WAVE_RADIUS(Kind.SWORD, 1, "tidepearl"),

        WAVE_COUNT(Kind.SWORD, 1, "windglass"), FEAR(Kind.HELMET, 1, "ghost_jade"),

        TAUNT(Kind.CHEST, 1, "sunamber"), GEO_SCAN(Kind.TOOL, 1, "lapidary"),

        EXCAVATION(Kind.TOOL, 1, "flint_glass"),

        LUNGE(Kind.SWORD, 1, "windglass"),

        FROST_CUT(Kind.SWORD, 2, "frostglass"),

        SIPHON(Kind.SWORD, 2, "hemalite"),

        PARRY(Kind.SWORD, 1, "tidepearl"),

        RIFT_STEP(Kind.SWORD, 3, "ghost_jade"),

        GRAVITY(Kind.SWORD, 3, "lapidary"),

        EXECUTION(Kind.SWORD, 4, "diamond_matrix"),

        ARMOR_LIGHTNING(Kind.HELMET, 3, "spark_resin"),

        INFERNO(Kind.CHEST, 4, "dusk_cinder"),

        AEGIS(Kind.CHEST, 2, "aurorite"),

        REPRIEVE(Kind.HELMET, 2, "moon_resin"),

        STONE_STANCE(Kind.LEGS, 1, "flint_glass"),

        SECOND_WIND(Kind.LEGS, 3, "zephyrite"),

        WIND_STEP(Kind.FEET, 1, "windglass"),

        AFTERIMAGE(Kind.FEET, 4, "ghost_jade"), DRILL_SPEED(Kind.TOOL, 1, "lapidary"),

        WAVE_REACH(Kind.SWORD, 1, "zephyrite");



        private final Kind kind;

        private final int minTier;

        private final String element;

        private final String key = name().toLowerCase(Locale.ROOT);

        Skill(Kind kind, int minTier, String element) {

            this.kind = kind;

            this.minTier = minTier;

            this.element = element;

        }

        public int minTier() { return minTier; }

        public String key() { return key; }

        public Component title() { return Component.translatable("skill.mdkcosmetic." + key); }

        public boolean applies(ItemStack stack) { return kind(stack) == kind; }

    }

    private static final List<Skill> SWORDS = List.of(Skill.ECHO, Skill.PUSH, Skill.STORM, Skill.WAVE_RADIUS, Skill.WAVE_COUNT, Skill.WAVE_REACH, Skill.LUNGE, Skill.FROST_CUT, Skill.SIPHON, Skill.PARRY, Skill.RIFT_STEP, Skill.GRAVITY, Skill.EXECUTION);

    private static final List<Skill> TOOLS = List.of(Skill.GEO_SCAN, Skill.EXCAVATION, Skill.DRILL_SPEED);

    private static final List<Skill> HELMETS = List.of(Skill.FEAR, Skill.ARMOR_LIGHTNING, Skill.REPRIEVE);

    private static final List<Skill> CHESTS = List.of(Skill.TAUNT, Skill.INFERNO, Skill.AEGIS);

    private static final List<Skill> LEGGINGS=List.of(Skill.STONE_STANCE,Skill.SECOND_WIND);

    private static final List<Skill> BOOTS=List.of(Skill.WIND_STEP,Skill.AFTERIMAGE);

    private PedestalSkills() {}



    public static boolean isTool(ItemStack stack) { return stack.is(MDKCosmetic.COLLECTOR_PICKAXE.get()); }

    private static EquipmentSlot armorSlot(ItemStack stack) {

        var equipped = stack.get(DataComponents.EQUIPPABLE);

        return equipped == null ? null : equipped.slot();

    }

    private static Kind kind(ItemStack stack) {

        if (stack.is(MDKCosmetic.COLLECTOR_SWORD.get())) return Kind.SWORD;

        if (isTool(stack)) return Kind.TOOL;

        var slot = armorSlot(stack);

        if (slot == EquipmentSlot.HEAD && CollectorArmorTiers.matches(stack, slot)) return Kind.HELMET;

        if (slot == EquipmentSlot.CHEST && CollectorArmorTiers.matches(stack, slot)) return Kind.CHEST;

        if (slot == EquipmentSlot.LEGS && CollectorArmorTiers.matches(stack, slot)) return Kind.LEGS;

        if (slot == EquipmentSlot.FEET && CollectorArmorTiers.matches(stack, slot)) return Kind.FEET;

        return Kind.OTHER;

    }

    public static List<Skill> branches(ItemStack stack) {

        return switch (kind(stack)) {

            case SWORD -> SWORDS; case TOOL -> TOOLS; case HELMET -> HELMETS;

            case CHEST -> CHESTS; case LEGS -> LEGGINGS; case FEET -> BOOTS; default -> List.of();

        };

    }

    public static boolean accepts(ItemStack stack) { return !branches(stack).isEmpty(); }

    private static CompoundTag tag(ItemStack stack) {

        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe();

    }

    public static int tier(ItemStack stack) {

        if (isTool(stack)) return Math.clamp(tag(stack).getIntOr(CALIBRATION, 0), 1, 4);

        if (stack.is(MDKCosmetic.COLLECTOR_SWORD.get())) return CollectorSwordProgress.tier(stack);

        var slot = armorSlot(stack);

        return slot == null || slot == EquipmentSlot.BODY ? 0 : CollectorArmorTiers.tier(stack, slot);

    }

    public static int cap(int tier) {

        return switch (tier) { case 1 -> 25; case 2 -> 50; case 3 -> 100; case 4 -> Integer.MAX_VALUE; default -> 0; };

    }

    private static int legacy(ItemStack stack, Skill skill) {

        var old = tag(stack);

        if (!(old.contains("CollectorSwordTier") || old.contains("PedestalUpgrades") || stack.isEnchanted())) return 0;

        int tier = CollectorSwordProgress.tier(stack);

        return switch (skill) {

            case ECHO -> tier == 1 || tier == 4 ? 1 : 0;

            case PUSH -> tier == 2 || tier == 4 ? 1 : 0;

            case STORM -> tier >= 3 ? 1 : 0;

            default -> 0;

        };

    }

    public static void initializeSword(ItemStack stack) {

        if (tag(stack).contains(ROOT)) return;

        var learned = new CompoundTag();

        for (Skill skill : SWORDS) if (legacy(stack, skill) > 0) learned.putInt(skill.key(), 1);

        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.put(ROOT, learned));

    }

    static void markNewSword(CompoundTag data) { data.put(ROOT, new CompoundTag()); }



    public static int level(ItemStack stack, Skill skill) {

        if (!skill.applies(stack)) return 0;

        int tier = tier(stack);

        if (tier < skill.minTier()) return 0;

        var data = tag(stack);

        if (!data.contains(ROOT) && skill.kind == Kind.SWORD) return legacy(stack, skill);

        return Math.clamp(data.getCompoundOrEmpty(ROOT).getIntOr(skill.key(), 0), 0, cap(tier));

    }

    public static void setLevel(ItemStack stack, Skill skill, int value) {

        if (!skill.applies(stack) || value < 0 || value > cap(tier(stack))

                || value > 0 && tier(stack) < skill.minTier()) throw new IllegalArgumentException("Invalid skill level for this piece");

        if (skill.kind == Kind.SWORD) initializeSword(stack);

        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {

            var learned = data.getCompoundOrEmpty(ROOT);

            if (value == 0) learned.remove(skill.key()); else learned.putInt(skill.key(), value);

            data.put(ROOT, learned);

        });

    }

    public static int requiredTier(int next, Skill skill) {

        return Math.max(skill.minTier(), RunicProgression.required(next));

    }

    public static List<ItemStack> price(ItemStack stack, Skill skill) {

        int next = (int)Math.min(Integer.MAX_VALUE, 1L + level(stack, skill));

        var rune = RunicProgression.payment(next);

        if (next <= 10) return List.of(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(), 3 + next),rune);

        boolean purified = next > 60;

        return List.of(new ItemStack(purified ? MDKCosmetic.PURIFIED_COLLECTOR_COIN.get() : MDKCosmetic.CHARGED_POWER_ESSENCE.get(),

                purified ? Math.min(64,1 + (next - 61) / 5) : 8 + next / 2),

                new ItemStack(CollectorEssenceIndustry.element(skill.element), Math.min(64,1 + (next - 11) / 20)),rune);

    }

    public static List<ItemStack> calibrationPrice(ItemStack stack) {

        int tier = tier(stack);

        if (!isTool(stack) || tier >= 4) return List.of();

        return List.of(new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(), 8 << (tier - 1)),

                new ItemStack(CollectorEssenceIndustry.element(switch (tier) {

                    case 1 -> "flint_glass"; case 2 -> "lapidary"; default -> "diamond_matrix";

                }), tier * 2));

    }

    public static boolean purchase(Player player, ItemStack stack, Skill skill) {

        if (!(player instanceof ServerPlayer serverPlayer) || !skill.applies(stack)) return false;

        int tier = tier(stack), current = level(stack, skill);

        if (tier < skill.minTier() || current >= cap(tier) || !RunicProgression.pay(player, price(stack, skill))) return false;

        setLevel(stack, skill, current + 1);

        if (skill==Skill.WAVE_REACH && current+1==100) CollectorAdvancementEvents.award(serverPlayer,"weapon/far_slash");

        return true;

    }

    static void setCalibration(ItemStack stack, int tier) {

        if (!isTool(stack) || tier<1 || tier>4) throw new IllegalArgumentException("Invalid calibration");

        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.putInt(CALIBRATION, tier));

    }

    public static boolean calibrate(Player player, ItemStack stack) {

        if (!(player instanceof ServerPlayer) || !isTool(stack)) return false;

        int current = tier(stack);

        if (current >= 4 || !RunicProgression.pay(player, calibrationPrice(stack))) return false;

        setCalibration(stack,current+1);

        return true;

    }

    /** Derive the actual output from the armor piece consumed on the three panels. */

    static ItemStack crafted(ItemStack template, List<ItemStack> inputs) {

        ItemStack output = template.copy();

        var slot = armorSlot(output);

        if (slot == null || slot == EquipmentSlot.BODY) return output;

        int next = tier(output);

        if (next < 2) return output;

        for (var input : inputs) if (armorSlot(input) == slot && tier(input) == next - 1 && tag(input).contains(ROOT)) {

            var saved = tag(input).getCompoundOrEmpty(ROOT).copy();

            CustomData.update(DataComponents.CUSTOM_DATA, output, data -> data.put(ROOT, saved));

            break;

        }

        return output;

    }

}

