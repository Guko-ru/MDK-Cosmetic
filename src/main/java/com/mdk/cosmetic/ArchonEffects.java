package com.mdk.cosmetic;



import net.minecraft.core.BlockPos;

import net.minecraft.core.component.DataComponents;

import net.minecraft.core.registries.Registries;

import net.minecraft.resources.ResourceKey;

import net.minecraft.resources.Identifier;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.world.effect.*;

import net.minecraft.world.entity.*;

import net.minecraft.world.entity.ai.attributes.*;

import net.minecraft.world.entity.monster.Enemy;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.level.Level;

import com.mdk.cosmetic.platform.Networking;



/** T3/T4 server abilities. Each piece requires the charge of its own tier. */

public final class ArchonEffects {

    private static final Identifier JUMP=Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"archon_jump_height");

    private static final double[] JUMPS=java.util.stream.IntStream.rangeClosed(1,8).mapToDouble(ArchonEffects::calculateJumpVelocity).toArray();

    private ArchonEffects(){}

    public static boolean wears(LivingEntity p,EquipmentSlot slot){return CollectorArmorTiers.tier(p,slot)>=3;}

    public static int maxSpeed(net.minecraft.world.entity.player.Player p,EquipmentSlot slot){return CollectorArmorTiers.tier(p,slot)==4?40:20;}

    public static String setting(net.minecraft.world.entity.player.Player p,String key){

        EquipmentSlot slot=switch(key){case "NightVision","WaterBreathing","AutoFeed"->EquipmentSlot.HEAD;case "Flight","FlightSpeed","IceSpikes"->EquipmentSlot.CHEST;case "Speed","IgnoreSlow"->EquipmentSlot.LEGS;case "NoFall","Jump"->EquipmentSlot.FEET;default->null;};

        boolean fourth=slot==null?CollectorArmorTiers.fullSet(p,4):CollectorArmorTiers.tier(p,slot)==4;return (fourth?"T4":"T3")+key;

    }

    public static boolean enabled(net.minecraft.world.entity.player.Player p,String key){return CollectorEquipmentData.flag(p,setting(p,key));}

    public static int value(net.minecraft.world.entity.player.Player p,String key,int max){return Math.clamp(CollectorEquipmentData.get(p,setting(p,key)),0,max);}

    public static int jumpBlocks(net.minecraft.world.entity.player.Player p){return Math.clamp(CollectorEquipmentData.get(p,setting(p,"Jump")),1,8);}

    public static int radius(net.minecraft.world.entity.player.Player p){return CollectorEquipmentData.tag(p).contains(setting(p,"Radius"))?Math.clamp(CollectorEquipmentData.get(p,setting(p,"Radius")),1,20):10;}

    public static double jumpVelocity(int blocks){

        return JUMPS[Math.clamp(blocks,1,8)-1];

    }

    private static double calculateJumpVelocity(int blocks){

        double low=0,high=2;

        for(int n=0;n<40;n++){

            double v=(low+high)/2,height=0,speed=v;

            while(speed>0){height+=speed;speed=(speed-.08)*.98;}

            if(height<blocks)low=v;else high=v;

        }

        return (low+high)/2;

    }

    public static void bindMemory(net.minecraft.world.entity.player.Player p,CollectorMemoryCoreBlockEntity core){

        if(p.level().isClientSide()||core.getLevel()==null)return;

        var data=new net.minecraft.nbt.CompoundTag();data.putString("Dimension",core.getLevel().dimension().identifier().toString());data.putLong("Pos",core.getBlockPos().asLong());data.store("Identity",net.minecraft.core.UUIDUtil.CODEC,core.identity());

        com.mdk.cosmetic.platform.PersistentData.of(p).put("MDKArchonMemory",data);

    }

    public static CollectorMemoryCoreBlockEntity foodMemory(ServerPlayer p){

        var bag=CollectorEquipmentData.backpack(p);

        if(CollectorBackpackData.linked(bag))return CollectorBackpackData.accessibleCore(bag, p);

        var data=com.mdk.cosmetic.platform.PersistentData.of(p).getCompoundOrEmpty("MDKArchonMemory");

        if(data.read("Identity",net.minecraft.core.UUIDUtil.CODEC).isPresent()){

            var moving=CollectorAirships.linkedMemory(p.level().getServer(),data.read("Identity",net.minecraft.core.UUIDUtil.CODEC).orElseThrow());

            if(moving!=null)return moving.access().permits(p,CollectorMemoryAccess.STORAGE) ? moving : null;

        }

        var dimension=Identifier.tryParse(data.getStringOr("Dimension",""));if(dimension==null||!data.read("Identity",net.minecraft.core.UUIDUtil.CODEC).isPresent())return null;

        var level=com.mdk.cosmetic.platform.ServerAccess.get(p).getLevel(ResourceKey.create(Registries.DIMENSION,dimension));if(level==null)return null;

        BlockPos pos=BlockPos.of(data.getLongOr("Pos",0L));level.getChunkAt(pos);

        if(!(level.getBlockEntity(pos) instanceof CollectorMemoryCoreBlockEntity core)||!core.identity().equals(data.read("Identity",net.minecraft.core.UUIDUtil.CODEC).orElseThrow()))return null;

        for(int x:new int[]{-2,2})for(int z:new int[]{-2,2})level.getChunkAt(pos.offset(x,0,z));

        return core.access().permits(p,CollectorMemoryAccess.STORAGE) && CollectorMemoryStructure.ready(level,pos.above(2))?core:null;

    }

    public static boolean feedFromMemory(ServerPlayer p){

        if(!p.getFoodData().needsFood())return false;

        var core=foodMemory(p);if(core==null)return false;

        int selected=-1,best=0;

        for(int i=0;i<core.types();i++){

            var stack=core.view(i);var food=stack.get(DataComponents.FOOD);

            var consumable=stack.get(DataComponents.CONSUMABLE);

            if(food==null||food.nutrition()<=0||food.canAlwaysEat()||consumable != null && consumable.onConsumeEffects().stream().anyMatch(e ->

                    e instanceof net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect statuses

                            && statuses.effects().stream().anyMatch(status -> !status.getEffect().value().isBeneficial())))continue;

            if(food.nutrition()>best){selected=i;best=food.nutrition();}

        }

        if(selected<0)return false;

        ItemStack meal=core.withdraw(selected,1);

        if(meal.isEmpty())return false;

        ItemStack remainder=meal.finishUsingItem(p.level(),p);

        if(!remainder.isEmpty()){

            int accepted=core.deposit(remainder);remainder.shrink(accepted);

            if(!remainder.isEmpty()&&!p.getInventory().add(remainder))p.drop(remainder, false, net.minecraft.util.Prediction.SERVER_ONLY);

        }

        p.inventoryMenu.broadcastChanges();return true;

    }

    public static void update(ServerPlayer p){

        boolean slow=wears(p,EquipmentSlot.LEGS)&&CollectorArmorFuel.powered(p,EquipmentSlot.LEGS)&&enabled(p,"IgnoreSlow");

        if(slow){

            p.removeEffect(MobEffects.SLOWNESS);p.removeEffect(MDKCosmetic.SHARD_FROZEN.holder());

            if(!p.hasEffect(MDKCosmetic.ARCHON_UNHINDERED.holder())||p.getEffect(MDKCosmetic.ARCHON_UNHINDERED.holder()).getDuration()<30)

                p.addEffect(new MobEffectInstance(MDKCosmetic.ARCHON_UNHINDERED.holder(),80,0,false,false,false));

        }else p.removeEffect(MDKCosmetic.ARCHON_UNHINDERED.holder());

        var jump=p.getAttribute(Attributes.JUMP_STRENGTH);

        if(jump!=null){

            boolean boots=wears(p,EquipmentSlot.FEET)&&CollectorArmorFuel.powered(p,EquipmentSlot.FEET);double amount=jumpVelocity(jumpBlocks(p))-.42;

            var old=jump.getModifier(JUMP);

            if(old!=null&&(!boots||Math.abs(old.amount()-amount)>1e-8))jump.removeModifier(JUMP);

            if(boots&&!jump.hasModifier(JUMP))jump.addTransientModifier(new AttributeModifier(JUMP,amount,AttributeModifier.Operation.ADD_VALUE));

        }

        boolean helmet=wears(p,EquipmentSlot.HEAD)&&CollectorArmorFuel.powered(p,EquipmentSlot.HEAD);

        if(helmet&&enabled(p,"WaterBreathing"))p.setAirSupply(p.getMaxAirSupply());

        if(helmet&&p.tickCount%40==0&&enabled(p,"AutoFeed"))feedFromMemory(p);

    }

    public static int strike(ServerPlayer p) {

        return PedestalCombatPowers.cast(p,PedestalSkills.Skill.ARMOR_LIGHTNING,EquipmentSlot.HEAD)?1:0;

    }

    public static float rayDamage(ServerPlayer p, LivingEntity target) {

        int rank=PedestalSkills.level(p.getItemBySlot(EquipmentSlot.HEAD),PedestalSkills.Skill.ARMOR_LIGHTNING);

        if(rank==0 || !CollectorSwordAbilities.canHit(p,target) || CollectorHelperEntities.isDecoy(target)

                || target instanceof CollectorHelperEntities.Guard || target instanceof CollectorHelperEntities.Phantom)return 0;

        if(target instanceof ServerPlayer other)return enabled(p,"RayPlayers") && p.level().getServer().overworld().getGameRules().get(net.minecraft.world.level.gamerules.GameRules.PVP) && !other.isCreative()?PedestalCombatPowers.scaled(rank,8,48)*.5f:0;

        return target instanceof Enemy || target instanceof Mob m && m.getTarget()==p ? PedestalCombatPowers.scaled(rank,8,48):0;

    }

    public static final class Unhindered extends MobEffect {

        public Unhindered(){super(MobEffectCategory.BENEFICIAL,0xFFD27A);}

    }

}

