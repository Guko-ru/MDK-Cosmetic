package com.mdk.cosmetic;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
/** Server-controlled manual sessions use the same cannon as helm salvos, never a copied inventory or gun. */
public final class CollectorShipCannon {
    public static final EnumProperty<Direction> FACING=HorizontalDirectionalBlock.FACING;
    public static DeferredHolder<Block,Block> BLOCK;
    public static DeferredHolder<Item,BlockItem> ITEM;
    public static DeferredHolder<BlockEntityType<?>,BlockEntityType<CollectorShipCannonBlockEntity>> ENTITY;
    public static DeferredHolder<EntityType<?>,EntityType<CollectorCannonball>> PROJECTILE;
    private record Session(UUID token,CollectorShipCannonBlockEntity cannon,CollectorCannonOperatorSeat seat,long updated){}
    private static final Map<ServerPlayer,Session> SESSIONS=new WeakHashMap<>();
    private CollectorShipCannon(){}
    public static void register(DeferredRegister<Block> blocks,DeferredRegister<Item> items,DeferredRegister<BlockEntityType<?>> entities){
        CollectorShipMechanismDamage.register();
        BLOCK=blocks.register("collector_ship_cannon",CannonBlock::new);
        ITEM=items.register("collector_ship_cannon",()->new BlockItem(BLOCK.get(),new Item.Properties()));
        ENTITY=entities.register("collector_ship_cannon",()->new BlockEntityType<>(CollectorShipCannonBlockEntity::new,BLOCK.get()));
        CollectorCannonOperatorSeat.register();
        PROJECTILE=MDKCosmetic.ENTITY_TYPES.register("collector_cannonball",()->EntityType.Builder.<CollectorCannonball>of(CollectorCannonball::new,MobCategory.MISC)
                .sized(.25F,.25F).clientTrackingRange(12).updateInterval(1).build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:collector_cannonball"))));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event)->{
            var closed=new java.util.ArrayList<ServerPlayer>();
            for(var entry:SESSIONS.entrySet()){
                var actor=entry.getKey();var session=entry.getValue();if(actor.level().getServer()!=event.getServer())continue;
                if(actor.hasDisconnected() || !reachable(actor,session.cannon) || session.seat.isRemoved() || actor.getVehicle()!=session.seat
                        || CollectorShipMechanismDamage.disabled(session.cannon) || event.getServer().getTickCount()-session.updated>100){closed.add(actor);continue;}
                if(event.getServer().getTickCount()%4==0){sendState(actor,session);pose(actor,session.cannon,true);}
            }
            for(var actor:closed)close(actor);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event)->SESSIONS.keySet().removeIf(actor->actor.level().getServer()==event.getServer()));
    }
    public static boolean spawnShot(ServerLevel world,UUID ship,UUID owner,Vec3 muzzle,Vec3 direction){
        var projectile=PROJECTILE.get().create(world, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);if(projectile==null)return false;
        projectile.launch(ship,owner,muzzle,direction);if(!world.addFreshEntity(projectile))return false;
        world.playSound(null,muzzle.x,muzzle.y,muzzle.z,net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE,net.minecraft.sounds.SoundSource.BLOCKS,1.5F,.75F);
        world.sendParticles(net.minecraft.core.particles.ColorParticleOption.create(net.minecraft.core.particles.ParticleTypes.FLASH, 0xFFFFFFFF),muzzle.x,muzzle.y,muzzle.z,1,0,0,0,0);
        world.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,muzzle.x,muzzle.y,muzzle.z,14,.16,.16,.16,.055);
        return true;
    }
    private static boolean reachable(ServerPlayer actor,CollectorShipCannonBlockEntity gun){
        return CollectorShipInteraction.outside(()->{
            if(actor.isSpectator() || !actor.isAlive() || gun.isRemoved() || !gun.mayUse(actor) || gun.getLevel()==null)return false;
            var ship=CollectorShipWorkshop.at(gun.getLevel(),gun.getBlockPos());
            if(ship!=null)return ship.canReach(actor,gun.getBlockPos(),6);
            return actor.level()==gun.getLevel() && actor.distanceToSqr(Vec3.atCenterOf(gun.getBlockPos()))<36
                    && actor.mayInteract(actor.level(),gun.getBlockPos());
        });
    }
    public static void open(ServerPlayer actor,CollectorShipCannonBlockEntity gun){
        CollectorShipInteraction.outside(()->{openActual(actor,gun);return null;});
    }
    private static void openActual(ServerPlayer actor,CollectorShipCannonBlockEntity gun){
        if(!reachable(actor,gun))return;
        if(CollectorShipMechanismDamage.useRepair(actor,gun))return;
        for(var entry:SESSIONS.entrySet())if(entry.getValue().cannon==gun && entry.getKey()!=actor){
            actor.displayClientMessage(Component.translatable("screen.mdkcosmetic.cannon.busy"),true);return;
        }
        close(actor);var seat=CollectorCannonOperatorSeat.mount(actor,gun);
        if(seat==null)return;
        var session=new Session(UUID.randomUUID(),gun,seat,actor.level().getServer().getTickCount());SESSIONS.put(actor,session);
        sendState(actor,session);pose(actor,gun,true);
    }
    public static void close(ServerPlayer actor){
        CollectorShipInteraction.outside(()->{closeActual(actor);return null;});
    }
    private static void closeActual(ServerPlayer actor){
        var previous=SESSIONS.remove(actor);if(previous!=null){
            if(actor.getVehicle()==previous.seat && actor.isAlive() && !actor.hasDisconnected() && actor.level()==previous.seat.level())previous.seat.release(actor);
            else{if(actor.getVehicle()==previous.seat)actor.stopRiding();previous.seat.discard();}
            pose(actor,previous.cannon,false);if(!actor.hasDisconnected())PacketDistributor.sendToPlayer(actor,new ManualEnd(previous.token));
        }
    }
    public static void closeAllOnHelm(ServerPlayer actor){close(actor);if(actor.getVehicle() instanceof CollectorCannonOperatorSeat seat)seat.release(actor);}
    public static void closeFor(BlockEntity mechanism){var actors=new java.util.ArrayList<ServerPlayer>();for(var entry:SESSIONS.entrySet())if(entry.getValue().cannon==mechanism)actors.add(entry.getKey());for(var actor:actors)close(actor);}
    public static boolean isBusy(BlockEntity mechanism){return busyOwner(mechanism)!=null;}
    public static UUID busyOwner(BlockEntity mechanism){for(var entry:SESSIONS.entrySet())if(entry.getValue().cannon==mechanism && !entry.getKey().hasDisconnected()
            && entry.getKey().isAlive() && !entry.getValue().seat.isRemoved() && entry.getKey().getVehicle()==entry.getValue().seat)return entry.getKey().getUUID();return null;}
    private static void sendState(ServerPlayer actor,Session session){
        var gun=session.cannon;
        var workshop=CollectorShipWorkshop.at(gun.getLevel(),gun.getBlockPos());
        PacketDistributor.sendToPlayer(actor,new ManualState(session.token,gun.identity(),gun.getBlockPos(),gun.yaw(),gun.pitch(),gun.cooldownRemaining(),gun.connected(),CollectorGameSettings.cannonCost(gun.getLevel(),true),gun.kind(),
                workshop==null?null:workshop.identity(),workshop==null?gun.getBlockPos():gun.getBlockPos().subtract(workshop.core()),gun.facing()));
    }
    private static void pose(ServerPlayer actor,CollectorShipCannonBlockEntity gun,boolean active){
        CollectorShipInteraction.outside(()->{
            Vec3 forward=gun.localDirection();
            var ship=gun.getLevel()==null?null:CollectorShipWorkshop.at(gun.getLevel(),gun.getBlockPos());
            if(ship!=null){var origin=Vec3.atCenterOf(gun.getBlockPos());forward=ship.worldPosition(origin.add(forward)).subtract(ship.worldPosition(origin));}
            float heading=(float)Math.toDegrees(Math.atan2(-forward.x,forward.z));
            var message=new OperatorPose(actor.getUUID(),active,heading,gun.pitch(),gun.yaw());
            for(var viewer:actor.level().players())if(viewer.distanceToSqr(actor)<96*96)PacketDistributor.sendToPlayer(viewer,message);
            return true;
        });
    }
    private static void handle(ServerPlayer actor,ManualInput packet){
        var session=SESSIONS.get(actor);if(session==null || !session.token.equals(packet.session))return;
        if(packet.close || !reachable(actor,session.cannon) || actor.getVehicle()!=session.seat || CollectorShipMechanismDamage.disabled(session.cannon)){close(actor);return;}
        if(!Float.isFinite(packet.yaw)||!Float.isFinite(packet.pitch))return;
        SESSIONS.put(actor,new Session(session.token,session.cannon,session.seat,actor.level().getServer().getTickCount()));
        session.cannon.aim(packet.yaw,packet.pitch);
        if(packet.fire && !session.cannon.tryFire(true,actor))
            actor.displayClientMessage(Component.translatable(session.cannon.connected()?"screen.mdkcosmetic.cannon.reloading":"screen.mdkcosmetic.cannon.disconnected"),true);
        sendState(actor,session);
    }
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String key){return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cannon_"+key));}
    public record ManualInput(UUID session,float yaw,float pitch,boolean fire,boolean close) implements CustomPacketPayload {
        static final Type<ManualInput> TYPE=CollectorShipCannon.type("input");
        static final StreamCodec<RegistryFriendlyByteBuf,ManualInput> CODEC=StreamCodec.of((b,p)->{b.writeUUID(p.session);b.writeFloat(p.yaw);b.writeFloat(p.pitch);b.writeBoolean(p.fire);b.writeBoolean(p.close);},b->new ManualInput(b.readUUID(),b.readFloat(),b.readFloat(),b.readBoolean(),b.readBoolean()));
        @Override public Type<ManualInput> type(){return TYPE;}
    }
    public record ManualState(UUID session,UUID cannon,BlockPos pos,float yaw,float pitch,int cooldown,boolean connected,int cost,String kind,UUID ship,BlockPos anchor,net.minecraft.core.Direction facing) implements CustomPacketPayload {
        public ManualState(UUID session,UUID cannon,BlockPos pos,float yaw,float pitch,int cooldown,boolean connected,int cost,String kind){
            this(session,cannon,pos,yaw,pitch,cooldown,connected,cost,kind,null,pos,net.minecraft.core.Direction.NORTH);
        }
        static final Type<ManualState> TYPE=CollectorShipCannon.type("state");
        static final StreamCodec<RegistryFriendlyByteBuf,ManualState> CODEC=StreamCodec.of((b,p)->{b.writeUUID(p.session);b.writeUUID(p.cannon);b.writeBlockPos(p.pos);b.writeFloat(p.yaw);b.writeFloat(p.pitch);b.writeVarInt(p.cooldown);b.writeBoolean(p.connected);b.writeVarInt(p.cost);b.writeUtf(p.kind,24);
            b.writeBoolean(p.ship!=null);if(p.ship!=null)b.writeUUID(p.ship);b.writeBlockPos(p.anchor);b.writeByte(p.facing.get2DDataValue());},
            b->new ManualState(b.readUUID(),b.readUUID(),b.readBlockPos(),b.readFloat(),b.readFloat(),b.readVarInt(),b.readBoolean(),b.readVarInt(),b.readUtf(24),b.readBoolean()?b.readUUID():null,b.readBlockPos(),net.minecraft.core.Direction.from2DDataValue(b.readUnsignedByte())));
        @Override public Type<ManualState> type(){return TYPE;}
    }
    public record OperatorPose(UUID actor,boolean active,float yaw,float pitch,float turn) implements CustomPacketPayload {
        static final Type<OperatorPose> TYPE=CollectorShipCannon.type("operator");
        static final StreamCodec<RegistryFriendlyByteBuf,OperatorPose> CODEC=StreamCodec.of((b,p)->{b.writeUUID(p.actor);b.writeBoolean(p.active);b.writeFloat(p.yaw);b.writeFloat(p.pitch);b.writeFloat(p.turn);},b->new OperatorPose(b.readUUID(),b.readBoolean(),b.readFloat(),b.readFloat(),b.readFloat()));
        @Override public Type<OperatorPose> type(){return TYPE;}
    }
    public record ManualEnd(UUID session) implements CustomPacketPayload {
        static final Type<ManualEnd> TYPE=CollectorShipCannon.type("end");
        static final StreamCodec<RegistryFriendlyByteBuf,ManualEnd> CODEC=StreamCodec.of((b,p)->b.writeUUID(p.session),b->new ManualEnd(b.readUUID()));
        @Override public Type<ManualEnd> type(){return TYPE;}
    }
    public static void registerNetwork(RegisterPayloadHandlersEvent event){
        var network=event.registrar("1");
        network.playToServer(ManualInput.TYPE,ManualInput.CODEC,(packet,context)->{if(context.player() instanceof ServerPlayer actor)handle(actor,packet);});
        network.playToClient(ManualState.TYPE,ManualState.CODEC,(packet,context)->com.mdk.cosmetic.client.CollectorCannonScreen.receive(packet));
        network.playToClient(OperatorPose.TYPE,OperatorPose.CODEC,(packet,context)->com.mdk.cosmetic.client.CollectorCannonPlayerAnimation.receive(packet));
        network.playToClient(ManualEnd.TYPE,ManualEnd.CODEC,(packet,context)->com.mdk.cosmetic.client.CollectorCannonScreen.end(packet.session));
    }
    private static final class CannonBlock extends HorizontalDirectionalBlock implements EntityBlock {
        CannonBlock(){super(BlockBehaviour.Properties.of().strength(4F,10F).noOcclusion());registerDefaultState(stateDefinition.any().setValue(FACING,net.minecraft.core.Direction.NORTH));}
        @Override protected com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec(){return com.mojang.serialization.MapCodec.unit(this);}
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(FACING);}
        @Override public BlockState getStateForPlacement(BlockPlaceContext context){return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());}
        @Override protected BlockState rotate(BlockState state,Rotation rotation){return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));}
        @Override protected BlockState mirror(BlockState state,Mirror mirror){return state.rotate(mirror.getRotation(state.getValue(FACING)));}
        @Override protected VoxelShape getShape(BlockState state,net.minecraft.world.level.BlockGetter level,BlockPos pos,CollisionContext context){return Block.box(-3,0,-3,19,14,19);}
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new CollectorShipCannonBlockEntity(pos,state);}
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){return type==ENTITY.get()?(l,p,s,be)->{if(be instanceof CollectorShipCannonBlockEntity gun){if(l.isClientSide())gun.clientTick();else gun.serverTick();}}:null;}
        @Override public void setPlacedBy(Level world,BlockPos pos,BlockState state,LivingEntity actor,ItemStack stack){if(actor instanceof Player player && world.getBlockEntity(pos) instanceof CollectorShipCannonBlockEntity gun)gun.setOwner(player.getUUID());}
        @Override protected InteractionResult useWithoutItem(BlockState state,Level world,BlockPos pos,Player actor,BlockHitResult hit){if(actor instanceof ServerPlayer player && world.getBlockEntity(pos) instanceof CollectorShipCannonBlockEntity gun)open(player,gun);return (world.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);}
    }
}
