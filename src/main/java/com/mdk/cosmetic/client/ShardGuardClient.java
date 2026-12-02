package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ShardGuardClient {
    private static final Map<UUID,Long> EQUIPPED_AT=new HashMap<>();
    private static final Map<HumanoidModel<?>,boolean[]> COVERED_HEADS=new java.util.IdentityHashMap<>();
    private static Object previousLevel;
    private ShardGuardClient(){}
    public static void register(IEventBus bus){
        bus.addListener((AddClientReloadListenersEvent event)->event.addListener(net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:shardguard_geometry"),ShardGuardHelmetGeometry.INSTANCE));
        bus.addListener(ShardGuardClient::extensions);
        NeoForge.EVENT_BUS.addListener(ShardGuardClient::tick);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.MovementInputUpdateEvent e)->{
            if(e.getEntity().hasEffect(MDKCosmetic.SHARD_FROZEN)){var input=e.getInput();((com.mdk.cosmetic.mixin.ClientInputAccess)(Object)input).mdk$setMoveVector(net.minecraft.world.phys.Vec2.ZERO);input.keyPresses=new net.minecraft.world.entity.player.Input(false,false,false,false,false,input.keyPresses.shift(),input.keyPresses.sprint());}
        });
        NeoForge.EVENT_BUS.addListener(ShardGuardClient::beforeLivingRender);
        NeoForge.EVENT_BUS.addListener(ShardGuardClient::afterLivingRender);
    }
    private static void restoreHead(HumanoidModel<?> model){
        var old=COVERED_HEADS.remove(model);if(old!=null){model.head.visible=old[0];model.hat.visible=old[1];}
    }
    private static void beforeLivingRender(net.neoforged.neoforge.client.event.RenderLivingEvent.Pre<?,?,?> event){
        if(!(event.getRenderer().getModel() instanceof HumanoidModel<?> model))return;
        // Fully enclosed faceted helmets cover the skin rather than allowing cubic skin corners through.
        // Restore a stale entry first as well: another mod may have cancelled the previous render.
        restoreHead(model);
        var actor=EquipmentRenderData.actor(event.getRenderState());
        if(actor == null) return;
        if(actor.getItemBySlot(EquipmentSlot.HEAD).is(com.mdk.cosmetic.CinderRegistry.HELMET.get())||actor.getItemBySlot(EquipmentSlot.HEAD).is(MDKCosmetic.SHARD_GUARD_HELMET.get())||actor.getItemBySlot(EquipmentSlot.HEAD).is(MDKCosmetic.ARCHON_HELMET.get())){
            COVERED_HEADS.put(model,new boolean[]{model.head.visible,model.hat.visible});
            model.head.visible=false;model.hat.visible=false;
        }
    }
    private static void afterLivingRender(net.neoforged.neoforge.client.event.RenderLivingEvent.Post<?,?,?> event){
        if(event.getRenderer().getModel() instanceof HumanoidModel<?> model)restoreHead(model);
    }
    private static void tick(ClientTickEvent.Post event){
        var level=Minecraft.getInstance().level;
        if(previousLevel!=level){EQUIPPED_AT.clear();previousLevel=level;}
        if(level==null)return;
        var wearing=new java.util.HashSet<UUID>();
        for(var entity:level.entitiesForRendering())if(entity instanceof LivingEntity living && living.getItemBySlot(EquipmentSlot.HEAD).is(MDKCosmetic.SHARD_GUARD_HELMET.get())){
            wearing.add(living.getUUID());EQUIPPED_AT.putIfAbsent(living.getUUID(),level.getGameTime());
        }
        EQUIPPED_AT.keySet().retainAll(wearing);
    }
    private static void extensions(RegisterClientExtensionsEvent event){
        var itemRenderer=new ShardGuardHelmetItemRenderer();
        CollectorItemModels.equipment(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"shard_guard_helmet"), itemRenderer);
        var model=new ShardGuardHelmetModel();
        event.registerItem(new IClientItemExtensions(){
            @Override public Model getGenericArmorModel(ItemStack stack,net.minecraft.client.resources.model.EquipmentClientInfo.LayerType layer,Model defaultModel){
                if (!(defaultModel instanceof HumanoidModel<?> original)) return defaultModel;
                var slot = ArmorRendering.slot(stack);
                model.copyHead(original);
                LivingEntity entity = ArmorRendering.actor();
                if (entity != null) setupModelAnimations(entity,stack,slot,model,0,0,ArmorRendering.partialTick(),0,0,0);
                return model;
            }
            @Override public void setupModelAnimations(LivingEntity entity,ItemStack stack,EquipmentSlot slot,Model target,
                    float limbSwing,float amount,float partial,float age,float yaw,float pitch){
                long now=entity.level().getGameTime();float since=(now-EQUIPPED_AT.getOrDefault(entity.getUUID(),now-80)+partial)/20f;
                int clip=since<3.2f?1:entity.isSprinting()?2:0;
                model.animate(clip,clip==1?since:(now+partial)/20f);
            }
            
        },MDKCosmetic.SHARD_GUARD_HELMET.get());
    }
}
