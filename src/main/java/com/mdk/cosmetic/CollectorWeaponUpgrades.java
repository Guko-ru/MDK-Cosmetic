package com.mdk.cosmetic;

import java.util.Locale;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import com.mdk.cosmetic.platform.ForgeGameplayEvents.ItemAttributeModifierEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;

public final class CollectorWeaponUpgrades {
    private static final String ROOT = "PedestalUpgrades";

    private CollectorWeaponUpgrades() {}

    public enum Branch {
        STRENGTH, SPEED, HEALTH, ARMOR, WITHER, POISON, SLOWNESS;

        private final String id = name().toLowerCase(Locale.ROOT);
        private final ResourceLocation main = CollectorHelpers.id("pedestal/" + id + "/main");
        private final ResourceLocation off = CollectorHelpers.id("pedestal/" + id + "/off");

        public String id() { return id; }
        public String key() { return "upgrade.mdkcosmetic.pedestal." + id; }
        public boolean effect() { return this == WITHER || this == POISON || this == SLOWNESS; }
    }

    public static boolean accepts(ItemStack stack) {
        return stack.is(MDKCosmetic.COLLECTOR_SWORD.get());
    }

    public static int level(ItemStack stack, Branch branch) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : Math.max(0, data.getUnsafe().getCompoundOrEmpty(ROOT).getIntOr(branch.id(), 0));
    }

    public static void setLevel(ItemStack stack, Branch branch, int value) {
        if (!accepts(stack) || value < 0) throw new IllegalArgumentException("Invalid weapon upgrade");
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            var levels = tag.getCompoundOrEmpty(ROOT);
            if (value == 0) levels.remove(branch.id());
            else levels.putInt(branch.id(), value);
            if (levels.isEmpty()) tag.remove(ROOT);
            else tag.put(ROOT, levels);
        });
    }

    public static ItemStack price(ItemStack weapon, Branch branch) {
        if (!branch.effect()) return new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), 64);
        int owned = level(weapon, branch);
        if (owned <= 16) return new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(), 32 + 2 * owned);
        return new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(), 2 * Math.min(32, owned - 16));
    }

    public static java.util.List<ItemStack> costs(ItemStack weapon,Branch branch) {
        int next=(int)Math.min(Integer.MAX_VALUE,1L+level(weapon,branch));
        return java.util.List.of(price(weapon,branch),RunicProgression.payment(next));
    }
    public static boolean purchase(Player player, ItemStack weapon, Branch branch) {
        if (!(player instanceof ServerPlayer) || !accepts(weapon)) return false;
        int current = level(weapon, branch);
        if (current >= PedestalSkills.cap(PedestalSkills.tier(weapon))) return false;
        if (!RunicProgression.pay(player, costs(weapon,branch))) return false;
        setLevel(weapon, branch, current + 1);
        return true;
    }

    static void onModifiers(ItemAttributeModifierEvent event) {
        var sword = event.getItemStack();
        if (!accepts(sword) || !sword.has(DataComponents.CUSTOM_DATA)) return;
        add(event, Branch.STRENGTH, Attributes.ATTACK_DAMAGE);
        add(event, Branch.SPEED, Attributes.ATTACK_SPEED);
        add(event, Branch.HEALTH, Attributes.MAX_HEALTH);
        add(event, Branch.ARMOR, Attributes.ARMOR);
    }

    private static void add(ItemAttributeModifierEvent event, Branch branch, Holder<Attribute> attribute) {
        int lvl = level(event.getItemStack(), branch);
        if (lvl == 0) return;
        event.addModifier(attribute, new AttributeModifier(branch.main, lvl, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        event.addModifier(attribute, new AttributeModifier(branch.off, lvl, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.OFFHAND);
    }

    static void onDamage(LivingDamageEvent event) {
        if (event.getAmount() <= 0 || !event.getSource().is(DamageTypes.PLAYER_ATTACK)
                || !(event.getSource().getDirectEntity() instanceof ServerPlayer attacker)) return;
        // DualCombat exposes the actual attacking weapon as the main stack for the duration of an offhand strike.
        var sword = attacker.getMainHandItem();
        if (!accepts(sword)) return;
        applyEffect(event, attacker, sword, Branch.WITHER, MobEffects.WITHER);
        applyEffect(event, attacker, sword, Branch.POISON, MobEffects.POISON);
        applyEffect(event, attacker, sword, Branch.SLOWNESS, MobEffects.SLOWNESS);
    }

    private static void applyEffect(LivingDamageEvent event, ServerPlayer attacker, ItemStack sword,
                                    Branch branch, Holder<MobEffect> effect) {
        int lvl = level(sword, branch);
        if (lvl > 0 && attacker.getRandom().nextInt(100) < lvl) {
            int duration = (int)Math.min(Integer.MAX_VALUE, 2L * lvl);
            event.getEntity().addEffect(new MobEffectInstance(effect, duration), attacker);
        }
    }
}
