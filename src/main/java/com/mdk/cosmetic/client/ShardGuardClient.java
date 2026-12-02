package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;

import com.mdk.cosmetic.client.ForgeArmorRegistration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ShardGuardClient {
    private static final Map<UUID,Long> EQUIPPED_AT=new HashMap<>();
    private static final Map<HumanoidModel<?>,boolean[]> COVERED_HEADS=new java.util.IdentityHashMap<>();
    private static Object previousLevel;
    private ShardGuardClient(){}
    public static void register(BusGroup bus){
        net.minecraftforge.client.event.RegisterClientReloadListenersEvent.getBus(bus).addListener((RegisterClientReloadListenersEvent event)->event.registerReloadListener(ShardGuardHelmetGeometry.INSTANCE));
        com.mdk.cosmetic.client.ForgeArmorRegistration.getBus(bus).addListener(ShardGuardClient::extensions);
        net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(ShardGuardClient::tick);
        net.minecraftforge.client.event.MovementInputUpdateEvent.BUS.addListener((net.minecraftforge.client.event.MovementInputUpdateEvent e)->{
            if(e.getEntity().hasEffect(MDKCosmetic.SHARD_FROZEN)){var input=e.getInput();((com.mdk.cosmetic.mixin.ForgeClientInputAccess)input).mdk$setMoveVector(net.minecraft.world.phys.Vec2.ZERO);input.keyPresses=net.minecraft.world.entity.player.Input.EMPTY;}
        });
        net.minecraftforge.client.event.RenderLivingEvent.Pre.BUS.addListener(ShardGuardClient::beforeLivingRender);
        net.minecraftforge.client.event.RenderLivingEvent.Post.BUS.addListener(ShardGuardClient::afterLivingRender);
    }
    private static void restoreHead(HumanoidModel<?> model){
        var old=COVERED_HEADS.remove(model);if(old!=null){model.head.visible=old[0];model.hat.visible=old[1];}
    }
    private static void beforeLivingRender(net.minecraftforge.client.event.RenderLivingEvent.Pre<?,?,?> event){
        if(!(event.getRenderer().getModel() instanceof HumanoidModel<?> model))return;
        // Fully enclosed faceted helmets cover the skin rather than allowing cubic skin corners through.
        // Restore a stale entry first as well: another mod may have cancelled the previous render.
        restoreHead(model);
        var actor = EquipmentRenderData.actor(event.getState());
        if (actor == null) return;
        if(actor.getItemBySlot(EquipmentSlot.HEAD).is(com.mdk.cosmetic.CinderRegistry.HELMET.get())||actor.getItemBySlot(EquipmentSlot.HEAD).is(MDKCosmetic.SHARD_GUARD_HELMET.get())||actor.getItemBySlot(EquipmentSlot.HEAD).is(MDKCosmetic.ARCHON_HELMET.get())){
            COVERED_HEADS.put(model,new boolean[]{model.head.visible,model.hat.visible});
            model.head.visible=false;model.hat.visible=false;
        }
    }
    private static void afterLivingRender(net.minecraftforge.client.event.RenderLivingEvent.Post<?,?,?> event){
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
    private static void extensions(ForgeArmorRegistration event){
        var itemRenderer=new ShardGuardHelmetItemRenderer();
        CollectorItemModels.equipment(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"shard_guard_helmet"), itemRenderer);
        var model=new ShardGuardHelmetModel();
        event.registerItem(new ForgeArmorExtensions.Appearance(){
            @Override public Model getGenericArmorModel(LivingEntity entity,ItemStack stack,EquipmentSlot slot,HumanoidModel<?> original){model.copyHead(original);return model;}
            @Override public void setupModelAnimations(LivingEntity entity,ItemStack stack,EquipmentSlot slot,Model target,
                    float limbSwing,float amount,float partial,float age,float yaw,float pitch){
                long now=entity.level().getGameTime();float since=(now-EQUIPPED_AT.getOrDefault(entity.getUUID(),now-80)+partial)/20f;
                int clip=since<3.2f?1:entity.isSprinting()?2:0;
                model.animate(clip,clip==1?since:(now+partial)/20f);
            }
        },MDKCosmetic.SHARD_GUARD_HELMET.get());
    }
}
