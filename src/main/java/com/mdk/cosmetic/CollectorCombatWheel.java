package com.mdk.cosmetic;

import java.util.Arrays;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;

public final class CollectorCombatWheel {
    public static final int SLOTS = 8;
    public static final int CAST = 9, ASSIGN = 10;
    private static final String KEY = "CombatWheelSlots";

    public enum Choice {
        EMPTY(0, null, null),
        PUSH_MAIN(2, PedestalSkills.Skill.PUSH, EquipmentSlot.MAINHAND),
        STORM_MAIN(3, PedestalSkills.Skill.STORM, EquipmentSlot.MAINHAND),
        PUSH_OFF(2, PedestalSkills.Skill.PUSH, EquipmentSlot.OFFHAND),
        STORM_OFF(3, PedestalSkills.Skill.STORM, EquipmentSlot.OFFHAND),
        TAUNT(4, PedestalSkills.Skill.TAUNT, EquipmentSlot.CHEST),
        LUNGE_MAIN(5 + PedestalSkills.Skill.LUNGE.ordinal(), PedestalSkills.Skill.LUNGE, EquipmentSlot.MAINHAND),
        LUNGE_OFF(5 + PedestalSkills.Skill.LUNGE.ordinal(), PedestalSkills.Skill.LUNGE, EquipmentSlot.OFFHAND),
        FROST_CUT_MAIN(5 + PedestalSkills.Skill.FROST_CUT.ordinal(), PedestalSkills.Skill.FROST_CUT, EquipmentSlot.MAINHAND),
        FROST_CUT_OFF(5 + PedestalSkills.Skill.FROST_CUT.ordinal(), PedestalSkills.Skill.FROST_CUT, EquipmentSlot.OFFHAND),
        SIPHON_MAIN(5 + PedestalSkills.Skill.SIPHON.ordinal(), PedestalSkills.Skill.SIPHON, EquipmentSlot.MAINHAND),
        SIPHON_OFF(5 + PedestalSkills.Skill.SIPHON.ordinal(), PedestalSkills.Skill.SIPHON, EquipmentSlot.OFFHAND),
        PARRY_MAIN(5 + PedestalSkills.Skill.PARRY.ordinal(), PedestalSkills.Skill.PARRY, EquipmentSlot.MAINHAND),
        PARRY_OFF(5 + PedestalSkills.Skill.PARRY.ordinal(), PedestalSkills.Skill.PARRY, EquipmentSlot.OFFHAND),
        RIFT_STEP_MAIN(5 + PedestalSkills.Skill.RIFT_STEP.ordinal(), PedestalSkills.Skill.RIFT_STEP, EquipmentSlot.MAINHAND),
        RIFT_STEP_OFF(5 + PedestalSkills.Skill.RIFT_STEP.ordinal(), PedestalSkills.Skill.RIFT_STEP, EquipmentSlot.OFFHAND),
        GRAVITY_MAIN(5 + PedestalSkills.Skill.GRAVITY.ordinal(), PedestalSkills.Skill.GRAVITY, EquipmentSlot.MAINHAND),
        GRAVITY_OFF(5 + PedestalSkills.Skill.GRAVITY.ordinal(), PedestalSkills.Skill.GRAVITY, EquipmentSlot.OFFHAND),
        EXECUTION_MAIN(5 + PedestalSkills.Skill.EXECUTION.ordinal(), PedestalSkills.Skill.EXECUTION, EquipmentSlot.MAINHAND),
        EXECUTION_OFF(5 + PedestalSkills.Skill.EXECUTION.ordinal(), PedestalSkills.Skill.EXECUTION, EquipmentSlot.OFFHAND),
        ARMOR_LIGHTNING(5 + PedestalSkills.Skill.ARMOR_LIGHTNING.ordinal(), PedestalSkills.Skill.ARMOR_LIGHTNING, EquipmentSlot.HEAD),
        INFERNO(5 + PedestalSkills.Skill.INFERNO.ordinal(), PedestalSkills.Skill.INFERNO, EquipmentSlot.CHEST),
        AEGIS(5 + PedestalSkills.Skill.AEGIS.ordinal(), PedestalSkills.Skill.AEGIS, EquipmentSlot.CHEST),
        REPRIEVE(5 + PedestalSkills.Skill.REPRIEVE.ordinal(), PedestalSkills.Skill.REPRIEVE, EquipmentSlot.HEAD),
        STONE_STANCE(5 + PedestalSkills.Skill.STONE_STANCE.ordinal(), PedestalSkills.Skill.STONE_STANCE, EquipmentSlot.LEGS),
        SECOND_WIND(5 + PedestalSkills.Skill.SECOND_WIND.ordinal(), PedestalSkills.Skill.SECOND_WIND, EquipmentSlot.LEGS),
        WIND_STEP(5 + PedestalSkills.Skill.WIND_STEP.ordinal(), PedestalSkills.Skill.WIND_STEP, EquipmentSlot.FEET),
        AFTERIMAGE(5 + PedestalSkills.Skill.AFTERIMAGE.ordinal(), PedestalSkills.Skill.AFTERIMAGE, EquipmentSlot.FEET);

        public final int ability;
        public final PedestalSkills.Skill skill;
        public final EquipmentSlot source;

        Choice(int ability, PedestalSkills.Skill skill, EquipmentSlot source) {
            this.ability = ability;
            this.skill = skill;
            this.source = source;
        }
        public int rank(Player p) {
            return this == EMPTY || p == null ? 0 : PedestalSkills.level(p.getItemBySlot(source), skill);
        }
        public Component title() {
            return this == EMPTY ? label("empty") : Component.translatable("screen.mdkcosmetic.combat.choice", skill.title(), label(source.getName()));
        }
        void cast(ServerPlayer player) {
            if (rank(player) == 0) return;
            if (this == TAUNT) CollectorArmorFear.taunt(player);
            else if (ability >= 5) PedestalCombatPowers.cast(player, skill, source);
            else CollectorSwordAbilities.activate(player, ability, source == EquipmentSlot.MAINHAND ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        }
    }
    private static final Choice[] CHOICES = Choice.values();
    private static final int[] DEFAULTS = {1, 2, 3, 4, 5, 0, 0, 0};
    public static Component label(String suffix, Object... args) {
        return Component.translatable("screen.mdkcosmetic.combat." + suffix, args);
    }
    private static int[] slots(CompoundTag style) {
        int[] saved = style.getIntArray(KEY).orElse(new int[0]);
        return saved.length == SLOTS ? saved : DEFAULTS;
    }
    public static Choice choice(CompoundTag style, int slot) {
        if (slot < 0 || slot >= SLOTS) return Choice.EMPTY;
        int code = slots(style)[slot];
        return code >= 0 && code < CHOICES.length ? CHOICES[code] : Choice.EMPTY;
    }
    public static int encode(int slot, Choice choice) {
        return slot * 64 + choice.ordinal();
    }
    static boolean assign(ServerPlayer player, CompoundTag style, int packed) {
        if (packed < 0 || packed >= SLOTS * 64) return false;
        int slot = packed / 64, code = packed % 64;
        if (code >= CHOICES.length || (code != 0 && CHOICES[code].rank(player) == 0)) return false;
        int[] slots = Arrays.copyOf(slots(style), SLOTS);
        for (int i = 0; i < SLOTS; i++) if (slots[i] == code) slots[i] = 0;
        slots[slot] = code;
        style.putIntArray(KEY, slots);
        return true;
    }
    private CollectorCombatWheel() {}
}
