package com.mdk.cosmetic;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;




/** Server-side armor abilities and persistence, including death-safe backpack handling. */

public final class CollectorEquipmentEffects {

    private CollectorEquipmentEffects() {}

    private static final ResourceLocation SPEED_ID = ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"collector_leg_speed");



    public static void onTick(PlayerTickEvent.Post event) {

        if (!(event.player() instanceof ServerPlayer player)) return;

        int skin=CollectorBackpackSkins.resolve(player,CollectorBackpackSkins.selected(player));

        if(player.tickCount%10==0&&skin!=CollectorEquipmentData.get(player,"LastBackpackSkin")){CollectorEquipmentData.set(player,"LastBackpackSkin",skin);CollectorEquipmentData.syncVisual(player);}

        if (player.tickCount % 60 == 0) CollectorEquipmentData.syncVisual(player);

        CollectorArmorFuel.tick(player);

        ShardGuardEffects.update(player);

        ArchonEffects.update(player);

        CinderEffects.update(player);

        boolean nightVision = CollectorArmorTiers.equipped(player,EquipmentSlot.HEAD)

                && CollectorArmorFuel.powered(player,EquipmentSlot.HEAD)

                && CollectorEquipmentData.flag(player,ArchonEffects.wears(player,EquipmentSlot.HEAD)

                        ? ArchonEffects.setting(player,"NightVision") : "NightVision");

        if (nightVision) {

            var current = player.getEffect(MobEffects.NIGHT_VISION);

            if (current == null || current.getDuration() < 220 && armorPotion(current)

                    && player.tickCount % 20 == 0) {

                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,240,0,false,false,false));

                CollectorEquipmentData.flag(player,"NVApplied",true);

            }

        } else if (CollectorEquipmentData.flag(player,"NVApplied")) {

            var current = player.getEffect(MobEffects.NIGHT_VISION);

            if (armorPotion(current)) player.removeEffect(MobEffects.NIGHT_VISION);

            CollectorEquipmentData.flag(player,"NVApplied",false);

        }

        var movement = player.getAttribute(Attributes.MOVEMENT_SPEED);

        if (movement != null) {

            int tier = CollectorArmorTiers.tier(player,EquipmentSlot.LEGS);

            double speed = CollectorArmorFuel.powered(player,tier) ? switch (tier) {

                case 1 -> CollectorEquipmentData.t1Speed(player) / 50.0;

                case 2 -> Math.clamp(CollectorEquipmentData.get(player,"Speed"),0,10) / 10.0;

                default -> ArchonEffects.value(player,"Speed",ArchonEffects.maxSpeed(player,EquipmentSlot.LEGS)) / 10.0;

            } : 0;

            var old = movement.getModifier(SPEED_ID);

            if (old != null && old.amount() != speed) movement.removeModifier(SPEED_ID);

            if (speed > 0 && !movement.hasModifier(SPEED_ID)) movement.addTransientModifier(

                    new AttributeModifier(SPEED_ID,speed,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

        }

        boolean advanced = ArchonEffects.wears(player,EquipmentSlot.CHEST);

        boolean powered = CollectorArmorFuel.powered(player,EquipmentSlot.CHEST);

        float flyingSpeed = .05F*(advanced && powered

                ? 1+ArchonEffects.value(player,"FlightSpeed",ArchonEffects.maxSpeed(player,EquipmentSlot.CHEST))/10F : 1);

        var abilities = player.getAbilities();

        boolean changed = Math.abs(abilities.getFlyingSpeed()-flyingSpeed)>1e-6;

        if (changed) abilities.setFlyingSpeed(flyingSpeed);

        if (!player.isCreative() && !player.isSpectator()) {

            boolean allowed = powered && CollectorArmorTiers.equipped(player,EquipmentSlot.CHEST)

                    && CollectorEquipmentData.flag(player,advanced?ArchonEffects.setting(player,"Flight"):"Flight");

            if (abilities.mayfly != allowed) {

                abilities.mayfly = allowed;

                if (!allowed) abilities.flying = false;

                changed = true;

            }

        }

        if (changed) player.onUpdateAbilities();

    }



    static boolean armorPotion(MobEffectInstance effect) {

        return effect != null && !effect.isInfiniteDuration() && effect.getDuration() <= 240

                && effect.getAmplifier() == 0 && !effect.isVisible() && !effect.showIcon();

    }



    public static boolean onFall(LivingFallEvent event) {
        boolean canceled = false;
        listener: {
            if (event.getEntity() instanceof ServerPlayer player
    
                    && CollectorArmorTiers.equipped(player,EquipmentSlot.FEET)
    
                    && CollectorArmorFuel.powered(player,EquipmentSlot.FEET)
    
                    && CollectorEquipmentData.flag(player,ArchonEffects.wears(player,EquipmentSlot.FEET)?ArchonEffects.setting(player,"NoFall"):"NoFall")) canceled = true;
    
        
        }
        return canceled;
    }



    /** Equipment is dropped with other drops, so existing death-insurance can transfer all at once. */

    public static void onDrops(LivingDropsEvent event) {

        if (!(event.getEntity() instanceof ServerPlayer player) || false) return;

        if (player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;

        ItemStack backpack = CollectorEquipmentData.backpack(player);

        if (backpack.isEmpty()) return;

        event.getDrops().add(new ItemEntity(player.level(), player.getX(),player.getY()+0.4D,player.getZ(),backpack.copy()));

        CollectorEquipmentData.setBackpack(player,ItemStack.EMPTY);

    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {

        if (event.getEntity() instanceof ServerPlayer player) CollectorEquipmentData.syncVisual(player);

    }

    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {

        if (event.getEntity() instanceof ServerPlayer player) CollectorEquipmentData.syncVisual(player);

    }

    public static void onClone(PlayerEvent.Clone event) {

        CollectorEquipmentData.copyTo(event.getOriginal(), event.getEntity());

    }

}

