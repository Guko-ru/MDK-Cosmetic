package com.mdk.cosmetic.client;

import com.mdk.cosmetic.*;
import net.minecraft.client.model.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.client.extensions.common.*;
import java.util.*;

public final class CinderClient {
    private static final Map<UUID,Long> EQUIP=new HashMap<>();private static final Map<UUID,Integer> MASK=new HashMap<>();private static Object previousLevel;
    public static void register(BusGroup bus){net.minecraftforge.client.event.RegisterClientReloadListenersEvent.BUS.addListener((RegisterClientReloadListenersEvent e)->e.registerReloadListener(CinderArmorGeometry.INSTANCE));com.mdk.cosmetic.client.ForgeArmorRegistration.getBus(bus).addListener(CinderClient::extensions);net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(CinderClient::tick);net.minecraftforge.client.event.ViewportEvent.RenderFog.BUS.addListener((java.util.function.Predicate<net.minecraftforge.client.event.ViewportEvent.RenderFog>)CinderVision::fog);net.minecraftforge.client.event.ViewportEvent.ComputeFogColor.BUS.addListener(CinderVision::color);net.minecraftforge.client.event.RenderBlockScreenEffectEvent.FireOverlayEvent.BUS.addListener((java.util.function.Predicate<net.minecraftforge.client.event.RenderBlockScreenEffectEvent.FireOverlayEvent>)CinderVision::overlay);}
    private static void tick(ClientTickEvent.Post event){
        CinderVision.tick();
        var level=net.minecraft.client.Minecraft.getInstance().level;if(previousLevel!=level){EQUIP.clear();MASK.clear();previousLevel=level;}if(level==null)return;Set<UUID> present=new HashSet<>();
        for(var e:level.entitiesForRendering())if(e instanceof LivingEntity living){
            int mask=0;int bit=1;for(var slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}){if(CollectorArmorTiers.tier(living,slot)==4)mask|=bit;bit<<=1;}
            if(mask>0){var id=e.getUUID();present.add(id);int old=MASK.getOrDefault(id,0);if((mask&~old)!=0)EQUIP.put(id,level.getGameTime());MASK.put(id,mask);}
        }EQUIP.keySet().retainAll(present);MASK.keySet().retainAll(present);
    }
    private static void extensions(ForgeArmorRegistration e){
        var itemRenderer=new CinderArmorItemRenderer();
        CollectorItemModels.equipment(net.minecraft.resources.Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cinder_helmet"), itemRenderer);
        CollectorItemModels.equipment(net.minecraft.resources.Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cinder_chestplate"), itemRenderer);
        CollectorItemModels.equipment(net.minecraft.resources.Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cinder_leggings"), itemRenderer);
        CollectorItemModels.equipment(net.minecraft.resources.Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cinder_boots"), itemRenderer);
        var model=new CinderArmorModel();
        e.registerItem(new ForgeArmorExtensions.Appearance(){
            @Override public Model getGenericArmorModel(LivingEntity entity,ItemStack stack,EquipmentSlot slot,HumanoidModel<?> original){model.bind(original,slot);return model;}
            @Override public void setupModelAnimations(LivingEntity entity,ItemStack stack,EquipmentSlot slot,Model target,float limb,float amount,float partial,float age,float yaw,float pitch){
                long now=entity.level().getGameTime();float elapsed=(now-EQUIP.getOrDefault(entity.getUUID(),now-80)+partial)/20f;int clip=elapsed<2.8f?1:entity.isSprinting()?2:0;model.animate(clip,clip==1?elapsed:(now+partial)/20f);
            }
        },CinderRegistry.HELMET.get(),CinderRegistry.CHEST.get(),CinderRegistry.LEGS.get(),CinderRegistry.BOOTS.get());
    }
}
