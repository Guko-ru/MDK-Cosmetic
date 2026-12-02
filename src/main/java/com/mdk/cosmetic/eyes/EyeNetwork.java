package com.mdk.cosmetic.eyes;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import com.mdk.cosmetic.platform.ForgePayloads;
import com.mdk.cosmetic.platform.ForgePayloads.Registration;
import java.util.*;

/** Profiles are owned by the authenticated sender; only cosmetic fields are relayed. */
public final class EyeNetwork {
    private static final String KEY="MDKExpressionEyes";
    private static final Map<UUID,Boolean> BUSY=new HashMap<>();
    private static final Map<UUID,Integer> LAST=new HashMap<>();
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name){return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,name));}
    public record Update(EyeProfile profile) implements CustomPacketPayload {
        public static final Type<Update> TYPE=EyeNetwork.type("eyes_update");
        public static final StreamCodec<RegistryFriendlyByteBuf,Update> CODEC=StreamCodec.of((b,p)->b.writeUtf(p.profile.json(),4096),b->new Update(EyeProfile.parse(b.readUtf(4096))));
        @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Sync(UUID owner,EyeProfile profile,boolean busy) implements CustomPacketPayload {
        public static final Type<Sync> TYPE=EyeNetwork.type("eyes_sync");
        public static final StreamCodec<RegistryFriendlyByteBuf,Sync> CODEC=StreamCodec.of((b,p)->{b.writeUUID(p.owner);b.writeUtf(p.profile.json(),4096);b.writeBoolean(p.busy);},b->new Sync(b.readUUID(),EyeProfile.parse(b.readUtf(4096)),b.readBoolean()));
        @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public static EyeProfile profile(ServerPlayer p){return EyeProfile.load(p.getPersistentData().getCompoundOrEmpty(KEY));}
    private static Sync packet(ServerPlayer p){return new Sync(p.getUUID(),profile(p),p.containerMenu!=p.inventoryMenu);}
    private static void broadcast(ServerPlayer p){ForgePayloads.sendToPlayersTrackingEntityAndSelf(p,packet(p));}
    public static void register(BusGroup bus){
        BodyNetwork.register(bus);
        OrbitFacing.register(bus);
        com.mdk.cosmetic.combat.DualCombat.register(bus);
        com.mdk.cosmetic.CollectorInteractionMotion.register(bus);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(bus).addListener((Registration event)->{
            var r=event.registrar("1");r.playToServer(Update.TYPE,Update.CODEC,(msg,ctx)->{
                if(!(ctx.player() instanceof ServerPlayer p))return;int previous=LAST.getOrDefault(p.getUUID(),-1000);
                if(p.tickCount-previous>=5||p.tickCount<previous){LAST.put(p.getUUID(),p.tickCount);p.getPersistentData().put(KEY,msg.profile.save());}
                broadcast(p);
            });
            r.playToClient(Sync.TYPE,Sync.CODEC,(msg,ctx)->com.mdk.cosmetic.client.eyes.EyeClient.receive(msg));
        });
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.BUS.addListener((PlayerEvent.PlayerLoggedInEvent e)->{if(e.getEntity() instanceof ServerPlayer p){for(var other:p.level().getServer().getPlayerList().getPlayers())ForgePayloads.sendToPlayer(p,packet(other));broadcast(p);}});
        net.minecraftforge.event.entity.player.PlayerEvent.StartTracking.BUS.addListener((PlayerEvent.StartTracking e)->{if(e.getEntity() instanceof ServerPlayer p&&e.getTarget() instanceof ServerPlayer owner)ForgePayloads.sendToPlayer(p,packet(owner));});
        net.minecraftforge.event.entity.player.PlayerEvent.Clone.BUS.addListener((PlayerEvent.Clone e)->{var old=e.getOriginal().getPersistentData();if(old.contains(KEY))e.getEntity().getPersistentData().put(KEY,old.getCompoundOrEmpty(KEY).copy());});
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e)->{BUSY.remove(e.getEntity().getUUID());LAST.remove(e.getEntity().getUUID());});
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener((PlayerTickEvent.Post e)->{if(e.player() instanceof ServerPlayer p&&p.tickCount%5==0){boolean busy=p.containerMenu!=p.inventoryMenu;Boolean old=BUSY.put(p.getUUID(),busy);if(old!=null&&old!=busy)broadcast(p);}});
    }
}
