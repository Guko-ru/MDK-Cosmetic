package com.mdk.cosmetic.progression;

import com.mdk.cosmetic.CollectorEchoEntity;
import com.mdk.cosmetic.CollectorVoidPortalController;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.RunicProgression;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;




@EventBusSubscriber(modid="mdkcosmetic")

public final class ArenaMatches extends SavedData implements com.mdk.cosmetic.platform.LegacySavedData {

    private static final String CLOCK="MDKArenaNext";

    public static final int PREPARE=300, COOLDOWN=36000;

    private record Bout(UUID player,long ready,ArenaMode mode,Set<UUID> opponents) {}

    private final Map<BlockPos,Bout> bouts=new HashMap<>();

    private final Map<BlockPos,ServerBossEvent> bars=new HashMap<>();

    private void updateBar(ServerLevel w,BlockPos c,Bout b){

        if(b.mode==ArenaMode.MASK)return;

        var bar=bars.computeIfAbsent(c,k->new ServerBossEvent(java.util.UUID.randomUUID(), label("mode."+b.mode.key),

                net.minecraft.world.BossEvent.BossBarColor.RED,net.minecraft.world.BossEvent.BossBarOverlay.NOTCHED_10));

        if(b.mode==ArenaMode.HERALD && w.getEntity(b.opponents.iterator().next()) instanceof LivingEntity h){

            bar.setName(label("herald_health",(int)Math.ceil(h.getHealth()),(int)h.getMaxHealth()));bar.setProgress(h.getHealth()/h.getMaxHealth());

        }else{

            bar.setName(label("contestants",label("mode."+b.mode.key),b.opponents.size(),b.mode.opponents));

            bar.setProgress((float)b.opponents.size()/b.mode.opponents);

        }

        for(var p:w.players())if(p.distanceToSqr(c.getX()+.5,c.getY()+1,c.getZ()+.5)<10000)bar.addPlayer(p);else bar.removePlayer(p);

    }

    private void clearBar(BlockPos c){var bar=bars.remove(c);if(bar!=null)bar.removeAllPlayers();}

    private static final net.minecraft.world.level.saveddata.SavedDataType<ArenaMatches> FACTORY = com.mdk.cosmetic.platform.SavedDataTypes.create("mdk_arena_bouts", ArenaMatches::new, ArenaMatches::load);

    private static ArenaMatches data(ServerLevel w){return w.getDataStorage().computeIfAbsent(FACTORY);}

    private static ArenaMatches load(CompoundTag root,HolderLookup.Provider registries){

        var ledger=new ArenaMatches();

        for(var raw:root.getListOrEmpty("Bouts")){

            var t=(CompoundTag)raw;if(!t.read("Player", net.minecraft.core.UUIDUtil.CODEC).isPresent())continue;

            Set<UUID> rivals=new LinkedHashSet<>();

            if(t.read("Opponent", net.minecraft.core.UUIDUtil.CODEC).isPresent())rivals.add(t.read("Opponent", net.minecraft.core.UUIDUtil.CODEC).orElse(null)); // 1.20.40 mask match

            for(var u:t.getListOrEmpty("Roster"))rivals.add(net.minecraft.core.UUIDUtil.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,u).result().orElseThrow());

            ledger.bouts.put(BlockPos.of(t.getLongOr("Arena", 0L)),new Bout(t.read("Player", net.minecraft.core.UUIDUtil.CODEC).orElse(null),t.getLongOr("Ready", 0L),ArenaMode.fromSave(t.getStringOr("Mode", "")),rivals));

        }

        return ledger;

    }

    @Override public CompoundTag save(CompoundTag root,HolderLookup.Provider registries){

        var list=new ListTag();

        bouts.forEach((c,b)->{

            var t=new CompoundTag();t.putLong("Arena",c.asLong());t.store("Player", net.minecraft.core.UUIDUtil.CODEC,b.player);t.putLong("Ready",b.ready);t.putString("Mode",b.mode.key);

            var roster=new ListTag();for(UUID u:b.opponents)roster.add(new net.minecraft.nbt.IntArrayTag(net.minecraft.core.UUIDUtil.uuidToIntArray(u)));t.put("Roster",roster);list.add(t);

        });

        root.put("Bouts",list);return root;

    }

    private static CompoundTag persisted(ServerPlayer p){

        var root=p.getPersistentData();if(!root.contains(ServerPlayer.PERSISTED_NBT_TAG))root.put(ServerPlayer.PERSISTED_NBT_TAG,new CompoundTag());

        return root.getCompoundOrEmpty(ServerPlayer.PERSISTED_NBT_TAG);

    }

    private static String clockKey(ArenaMode mode){return mode==ArenaMode.MASK?CLOCK:CLOCK+"_"+mode.key;}

    public static long remaining(ServerPlayer p){return remaining(p,ArenaMode.MASK);}

    public static long remaining(ServerPlayer p,ArenaMode mode){return Math.clamp(persisted(p).getLongOr(clockKey(mode),0L)-p.level().getServer().overworld().getGameTime(),0,mode.ticks());}

    static boolean active(ServerLevel w,BlockPos c,UUID opponent){

        var b=data(w).bouts.get(c);return b!=null && b.opponents.contains(opponent);

    }

    static boolean active(ServerLevel w,ArenaMimic m){return active(w,m.center(),m.getUUID());}

    static boolean heraldInRing(ServerLevel w,BlockPos center){

        var b=data(w).bouts.get(center);return b!=null && b.mode==ArenaMode.HERALD && !b.opponents.isEmpty();

    }

    static ServerPlayer participant(ServerLevel w,BlockPos c){

        var b=data(w).bouts.get(c);return b!=null && w.getPlayerByUUID(b.player) instanceof ServerPlayer p?p:null;

    }

    static boolean allows(ServerLevel w,BlockPos c,UUID target,Entity source){

        var b=data(w).bouts.get(c);

        if(b==null || !b.opponents.contains(target) || source==null)return false;

        if(source instanceof ServerPlayer p)return p.getUUID().equals(b.player) && !p.isSpectator() && p.isAlive();

        if(source instanceof CollectorEchoEntity e)return e.owner().filter(b.player::equals).isPresent();

        if(source instanceof OwnableEntity pet)return pet.getOwnerReference() != null && b.player.equals(pet.getOwnerReference().getUUID());

        return b.mode==ArenaMode.MELEE && !target.equals(source.getUUID()) && b.opponents.contains(source.getUUID());

    }

    static LivingEntity target(ServerLevel w,BlockPos c,LivingEntity self){

        var b=data(w).bouts.get(c);if(b==null)return null;

        var player=participant(w,c);

        LivingEntity nearest=player!=null && player.isAlive() && !player.isSpectator()?player:null;

        if(b.mode!=ArenaMode.MELEE)return nearest;

        double distance=nearest==null?Double.MAX_VALUE:self.distanceToSqr(nearest);

        for(var id:b.opponents){

            if(id.equals(self.getUUID()) || !(w.getEntity(id) instanceof LivingEntity other) || !other.isAlive())continue;

            double d=self.distanceToSqr(other);if(d<distance){nearest=other;distance=d;}

        }

        return nearest;

    }

    public record Prompt(int registrar,UUID uuid,List<Integer> seconds,boolean busy) implements CustomPacketPayload {

        static final Type<Prompt> TYPE=new Type<>(id("arena_offer"));

        static final StreamCodec<RegistryFriendlyByteBuf,Prompt> CODEC=StreamCodec.of(

            (b,p)->{b.writeVarInt(p.registrar);b.writeUUID(p.uuid);for(var n:p.seconds)b.writeVarInt(n);b.writeBoolean(p.busy);},

            b->{int registrar=b.readVarInt();var uuid=b.readUUID();var times=new ArrayList<Integer>();

                for(var mode:ArenaMode.values())times.add(b.readVarInt());return new Prompt(registrar,uuid,List.copyOf(times),b.readBoolean());});

        public Type<Prompt> type(){return TYPE;}

    }

    public record Enroll(int registrar,UUID uuid,ArenaMode mode) implements CustomPacketPayload{

        static final Type<Enroll> TYPE=new Type<>(id("arena_enroll"));

        static final StreamCodec<RegistryFriendlyByteBuf,Enroll> CODEC=StreamCodec.of(

                (b,p)->{b.writeVarInt(p.registrar);b.writeUUID(p.uuid);b.writeEnum(p.mode);},

                b->new Enroll(b.readVarInt(),b.readUUID(),b.readEnum(ArenaMode.class)));

        public Type<Enroll> type(){return TYPE;}

    }

    private static Identifier id(String path){return Identifier.fromNamespaceAndPath("mdkcosmetic",path);}

    public static Component label(String key,Object... args){return Component.translatable("arena.mdkcosmetic."+key,args);}

    static void register(RegisterPayloadHandlersEvent e){

        var r=e.registrar("2");

        r.playToClient(Prompt.TYPE,Prompt.CODEC,(p,c)->com.mdk.cosmetic.client.ArenaEntryScreen.open(p));

        r.playToServer(Enroll.TYPE,Enroll.CODEC,(p,c)->{

            if(c.player() instanceof ServerPlayer player && player.level().getEntity(p.registrar) instanceof ArenaResident npc

                    && npc.getUUID().equals(p.uuid))enroll(player,npc,p.mode);

        });

    }

    static void prompt(ServerPlayer p,ArenaResident npc){

        var times=Arrays.stream(ArenaMode.values()).map(mode->(int)((remaining(p,mode)+19)/20)).toList();

        PacketDistributor.sendToPlayer(p,new Prompt(npc.getId(),npc.getUUID(),times,data(p.level()).bouts.containsKey(npc.center())));

    }

    public static boolean enroll(ServerPlayer p,ArenaResident npc){return enroll(p,npc,ArenaMode.MASK);}

    public static boolean enroll(ServerPlayer p,ArenaResident npc,ArenaMode mode){

        var w=p.level();var c=npc.center();

        if(c==null || w.dimension()!=CollectorVoidPortalController.VOID || !npc.registrar() || npc.level()!=w || !npc.isAlive()

                || !p.isAlive() || p.isSpectator() || p.distanceToSqr(npc)>36 || !p.hasLineOfSight(npc))return false;

        var ledger=data(w);

        if(ledger.bouts.containsKey(c) || ledger.bouts.values().stream().anyMatch(b->b.player.equals(p.getUUID()))){p.sendOverlayMessage(label("busy"));return false;}

        long left=remaining(p,mode);if(left>0){p.sendOverlayMessage(label("cooldown",(left+1199)/1200));return false;}

        var feet=c.above();if(!w.hasChunkAt(feet) || !w.getBlockState(c).isFaceSturdy(w,c,net.minecraft.core.Direction.UP)

                || !w.noCollision(p,p.getBoundingBox().move(Vec3.atBottomCenterOf(feet).subtract(p.position())))){

            p.sendOverlayMessage(label("obstructed"));return false;

        }

        ledger.bouts.put(c,new Bout(p.getUUID(),w.getGameTime()+PREPARE,mode,new LinkedHashSet<>()));ledger.setDirty();

        persisted(p).putLong(clockKey(mode),p.level().getServer().overworld().getGameTime()+mode.ticks());

        returnToRing(w,c,p);p.sendOverlayMessage(label("countdown",15));return true;

    }

    private static boolean outside(BlockPos c,Entity e){

        double dx=Math.abs(e.getX()-(c.getX()+.5)),dz=Math.abs(e.getZ()-(c.getZ()+.5));

        return e.getY()<c.getY()-1 || e.getY()>c.getY()+25 || Math.max(Math.max(dx,dz),.71*(dx+dz))>21;

    }

    private static void returnToRing(ServerLevel w,BlockPos c,Entity e){

        e.stopRiding();double x=c.getX()+.5,y=c.getY()+1,z=c.getZ()+.5;

        if(e instanceof ServerPlayer p)p.teleportTo(w,x,y,z,java.util.Set.of(),p.getYRot(),p.getXRot(),false);else e.teleportTo(x,y,z);

        e.setDeltaMovement(Vec3.ZERO);e.fallDistance=0;

    }

    @SubscribeEvent public static void handleDimension(EntityTravelToDimensionEvent e) {
        if (dimension(e)) e.setCanceled(true);
    }

    public static boolean dimension(EntityTravelToDimensionEvent e) {
        boolean canceled = false;
        listener: {
            if(e.getEntity() instanceof ServerPlayer p && p.level().dimension()==CollectorVoidPortalController.VOID
    
                    && data(p.level()).bouts.values().stream().anyMatch(b->b.player.equals(p.getUUID())) && p.isAlive())canceled = true;
    
        
        }
        return canceled;
    }

    @SubscribeEvent public static void handleDamage(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (damage(event)) event.setCanceled(true);
    }

    public static boolean damage(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        boolean canceled = false;
        listener: {
            if(!(event.getEntity() instanceof ServerPlayer p) || p.level().dimension()!=CollectorVoidPortalController.VOID)break listener;
    
            var attacker=event.getSource().getEntity();if(attacker==null || attacker==p)break listener;
    
            for(var b:data(p.level()).bouts.values())if(b.player.equals(p.getUUID()) && !b.opponents.contains(attacker.getUUID())){
    
                canceled = true;break listener;
    
            }
    
        
        }
        return canceled;
    }

    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST) public static void death(net.neoforged.neoforge.event.entity.living.LivingDropsEvent event){

        if(event.getEntity() instanceof ArenaOpponent)event.getDrops().clear();

    }

    @SubscribeEvent public static void tick(LevelTickEvent.Post event){

        if(!(event.getLevel() instanceof ServerLevel w) || w.dimension()!=CollectorVoidPortalController.VOID)return;

        var ledger=data(w);

        for(var it=ledger.bouts.entrySet().iterator();it.hasNext();){

            var entry=it.next();var c=entry.getKey();var b=entry.getValue();var p=w.getServer().getPlayerList().getPlayer(b.player);

            if(p==null || !p.isAlive() || p.isSpectator()){

                clearOpponents(w,b);ledger.clearBar(c);it.remove();ledger.setDirty();continue;

            }

            if(p.level()!=w || outside(c,p)){returnToRing(w,c,p);p.sendOverlayMessage(label("boundary"));}

            if(!b.opponents.isEmpty()){

                if(w.getGameTime()%10==0 && w.isPositionEntityTicking(c)){

                    ledger.updateBar(w,c,b);

                    boolean missing=false;

                    for(UUID id:b.opponents){

                        var mob=w.getEntity(id);if(mob==null){missing=true;break;}

                        if(outside(c,mob))returnToRing(w,c,mob);

                    }

                    if(missing){clearOpponents(w,b);ledger.clearBar(c);it.remove();ledger.setDirty();persisted(p).remove(clockKey(b.mode));p.sendSystemMessage(label("interrupted"));}

                }

                continue;

            }

            long left=b.ready-w.getGameTime();

            if(left>0){if(left%20==0){

                p.sendOverlayMessage(label("countdown",left/20));

                w.sendParticles(ParticleTypes.REVERSE_PORTAL,c.getX()+.5,c.getY()+2,c.getZ()-6.5,left<80?28:8,.6,.8,.6,.05);

            }continue;}

            boolean complete=true;

            for(int i=0;i<b.mode.opponents;i++){

                Mob mob=create(w,c,b.mode,p,i);if(mob==null || !w.addFreshEntity(mob)){complete=false;break;}

                b.opponents.add(mob.getUUID());

            }

            if(!complete){clearOpponents(w,b);ledger.clearBar(c);it.remove();ledger.setDirty();persisted(p).remove(clockKey(b.mode));p.sendSystemMessage(label("obstructed"));continue;}

            ledger.setDirty();w.playSound(null,c,ActorSounds.RALLY.get(),SoundSource.HOSTILE,2,.55f);p.sendOverlayMessage(label("begin"));

        }

    }

    private static Mob create(ServerLevel w,BlockPos c,ArenaMode mode,ServerPlayer player,int i){

        Mob mob;double dx=0,dz=-6.5,y=1;

        if(mode==ArenaMode.MASK){var m=VoidIslands.ARENA_MIMIC.get().create(w, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);if(m==null)return null;m.prepare(player,c);mob=m;y=4;}

        else if(mode==ArenaMode.HERALD){var h=VoidIslands.ARENA_HERALD.get().create(w, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);if(h==null)return null;h.prepare(c);mob=h;}

        else{

            var g=VoidIslands.ARENA_GLADIATOR.get().create(w, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);if(g==null)return null;g.prepare(c,i);mob=g;

            int start=mode==ArenaMode.COMPANY?0:i<8?0:i<24?8:24;

            int size=mode==ArenaMode.COMPANY?10:i<8?8:i<24?16:26;

            double radius=mode==ArenaMode.COMPANY?11:i<8?7:i<24?12:17;

            double angle=(i-start+.5)*Math.TAU/size;dx=radius*Math.cos(angle);dz=radius*Math.sin(angle);

        }

        mob.snapTo(c.getX()+.5+dx,c.getY()+y,c.getZ()+.5+dz,(float)Math.toDegrees(Math.atan2(dx,-dz)),0);

        if(!w.noCollision(mob))return null;

        w.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,mob.getX(),mob.getY()+1,mob.getZ(),mode.opponents>1?5:64,.4,.7,.4,.08);

        return mob;

    }

    private static void clearOpponents(ServerLevel w,Bout b){for(UUID id:b.opponents){var e=w.getEntity(id);if(e!=null)e.discard();}}

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){

        if(!(e.getEntity() instanceof ServerPlayer p) || p.level().dimension()!=CollectorVoidPortalController.VOID)return;

        var ledger=data(p.level());ledger.bouts.entrySet().removeIf(entry->{

            if(!entry.getValue().player.equals(p.getUUID()))return false;clearOpponents(p.level(),entry.getValue());ledger.clearBar(entry.getKey());ledger.setDirty();return true;

        });

    }

    static void victory(ServerLevel w,ServerPlayer p,ArenaMimic m){if(p.getUUID().equals(m.challenger()))defeated(w,m.center(),m.getUUID());}

    static void defeated(ServerLevel w,BlockPos c,UUID id){

        var ledger=data(w);var b=ledger.bouts.get(c);

        if(b==null || !b.opponents.remove(id))return;

        ledger.setDirty();var p=participant(w,c);

        if(!b.opponents.isEmpty()){

            if(p!=null)p.sendOverlayMessage(label("remaining",b.opponents.size()));

            return;

        }

        ledger.bouts.remove(c);ledger.clearBar(c);if(p==null || !p.isAlive() || p.isSpectator())return;

        var prize=b.mode==ArenaMode.HERALD?new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),5):new ItemStack(RunicProgression.rune(4));

        if(!p.getInventory().add(prize))p.drop(prize,false);

        ProgressionMilestones.award(p,b.mode.advancement);p.sendSystemMessage(label("won."+b.mode.key));

    }

}