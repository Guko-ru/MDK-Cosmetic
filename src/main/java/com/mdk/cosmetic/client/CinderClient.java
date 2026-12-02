package com.mdk.cosmetic.client;

import com.mdk.cosmetic.*;
import net.minecraft.client.model.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.extensions.common.*;
import java.util.*;

public final class CinderClient {
    private static final Map<UUID,Long> EQUIP=new HashMap<>();private static final Map<UUID,Integer> MASK=new HashMap<>();private static Object previousLevel;
    public static void register(IEventBus bus){bus.addListener((AddClientReloadListenersEvent e)->e.addListener(net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:cinder_geometry"),CinderArmorGeometry.INSTANCE));bus.addListener(CinderClient::extensions);NeoForge.EVENT_BUS.addListener(CinderClient::tick);NeoForge.EVENT_BUS.addListener(CinderVision::fog);NeoForge.EVENT_BUS.addListener(CinderVision::color);NeoForge.EVENT_BUS.addListener(CinderVision::overlay);}
    private static void tick(ClientTickEvent.Post event){
        CinderVision.tick();
        var level=net.minecraft.client.Minecraft.getInstance().level;if(previousLevel!=level){EQUIP.clear();MASK.clear();previousLevel=level;}if(level==null)return;Set<UUID> present=new HashSet<>();
        for(var e:level.entitiesForRendering())if(e instanceof LivingEntity living){
            int mask=0;int bit=1;for(var slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}){if(CollectorArmorTiers.tier(living,slot)==4)mask|=bit;bit<<=1;}
            if(mask>0){var id=e.getUUID();present.add(id);int old=MASK.getOrDefault(id,0);if((mask&~old)!=0)EQUIP.put(id,level.getGameTime());MASK.put(id,mask);}
        }EQUIP.keySet().retainAll(present);MASK.keySet().retainAll(present);
    }
    private static void extensions(RegisterClientExtensionsEvent e){
        var itemRenderer=new CinderArmorItemRenderer();
        CollectorItemModels.equipment(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cinder_helmet"), itemRenderer);
        CollectorItemModels.equipment(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cinder_chestplate"), itemRenderer);
        CollectorItemModels.equipment(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cinder_leggings"), itemRenderer);
        CollectorItemModels.equipment(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cinder_boots"), itemRenderer);
        var model=new CinderArmorModel();
        e.registerItem(new IClientItemExtensions(){
            @Override public Model getGenericArmorModel(ItemStack stack,net.minecraft.client.resources.model.EquipmentClientInfo.LayerType layer,Model defaultModel){
                if (!(defaultModel instanceof HumanoidModel<?> original)) return defaultModel;
                var slot = ArmorRendering.slot(stack);
                model.bind(original,slot);
                LivingEntity entity = ArmorRendering.actor();
                if (entity != null) setupModelAnimations(entity,stack,slot,model,0,0,ArmorRendering.partialTick(),0,0,0);
                return model;
            }
            @Override public void setupModelAnimations(LivingEntity entity,ItemStack stack,EquipmentSlot slot,Model target,float limb,float amount,float partial,float age,float yaw,float pitch){
                long now=entity.level().getGameTime();float elapsed=(now-EQUIP.getOrDefault(entity.getUUID(),now-80)+partial)/20f;int clip=elapsed<2.8f?1:entity.isSprinting()?2:0;model.animate(clip,clip==1?elapsed:(now+partial)/20f);
            }
        },CinderRegistry.HELMET.get(),CinderRegistry.CHEST.get(),CinderRegistry.LEGS.get(),CinderRegistry.BOOTS.get());
    }
}
