package com.mdk.cosmetic.eyes;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import com.mdk.cosmetic.platform.FabricLifecycle;
import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.Events.PlayerEvent;
import com.mdk.cosmetic.platform.Events.PlayerTickEvent;
import com.mdk.cosmetic.platform.Networking;
import com.mdk.cosmetic.platform.Networking.RegisterPayloadHandlersEvent;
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
    public static EyeProfile profile(ServerPlayer p){return EyeProfile.load(com.mdk.cosmetic.platform.PersistentData.of(p).getCompoundOrEmpty(KEY));}
    private static Sync packet(ServerPlayer p){return new Sync(p.getUUID(),profile(p),p.containerMenu!=p.inventoryMenu);}
    private static void broadcast(ServerPlayer p){Networking.sendToPlayersTrackingEntityAndSelf(p,packet(p));}
    public static void register(FabricLifecycle bus){
        BodyNetwork.register(bus);
        OrbitFacing.register(bus);
        com.mdk.cosmetic.combat.DualCombat.register(bus);
        com.mdk.cosmetic.CollectorInteractionMotion.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent event)->{
            var r=event.registrar("1");r.playToServer(Update.TYPE,Update.CODEC,(msg,ctx)->{
                if(!(ctx.player() instanceof ServerPlayer p))return;int previous=LAST.getOrDefault(p.getUUID(),-1000);
                if(p.tickCount-previous>=5||p.tickCount<previous){LAST.put(p.getUUID(),p.tickCount);com.mdk.cosmetic.platform.PersistentData.of(p).put(KEY,msg.profile.save());}
                broadcast(p);
            });
            r.playToClient(Sync.TYPE,Sync.CODEC,(msg,ctx)->com.mdk.cosmetic.client.eyes.EyeClient.receive(msg));
        });
        Events.BUS.addListener((PlayerEvent.PlayerLoggedInEvent e)->{if(e.getEntity() instanceof ServerPlayer p){for(var other:p.level().getServer().getPlayerList().getPlayers())Networking.sendToPlayer(p,packet(other));broadcast(p);}});
        Events.BUS.addListener((PlayerEvent.StartTracking e)->{if(e.getEntity() instanceof ServerPlayer p&&e.getTarget() instanceof ServerPlayer owner)Networking.sendToPlayer(p,packet(owner));});
        Events.BUS.addListener((PlayerEvent.Clone e)->{var old=com.mdk.cosmetic.platform.PersistentData.of(e.getOriginal());if(old.contains(KEY))com.mdk.cosmetic.platform.PersistentData.of(e.getEntity()).put(KEY,old.getCompoundOrEmpty(KEY).copy());});
        Events.BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e)->{BUSY.remove(e.getEntity().getUUID());LAST.remove(e.getEntity().getUUID());});
        Events.BUS.addListener((PlayerTickEvent.Post e)->{if(e.getEntity() instanceof ServerPlayer p&&p.tickCount%5==0){boolean busy=p.containerMenu!=p.inventoryMenu;Boolean old=BUSY.put(p.getUUID(),busy);if(old!=null&&old!=busy)broadcast(p);}});
    }
}
