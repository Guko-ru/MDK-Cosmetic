package com.mdk.cosmetic;



import java.util.*;

import net.minecraft.core.BlockPos;

import net.minecraft.core.Direction;

import net.minecraft.network.RegistryFriendlyByteBuf;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.network.chat.Component;

import net.minecraft.network.codec.StreamCodec;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import net.minecraft.resources.ResourceLocation;

import net.minecraft.server.MinecraftServer;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.world.InteractionResult;

import net.minecraft.world.InteractionHand;

import net.minecraft.world.InteractionResult;

import net.minecraft.world.entity.LivingEntity;

import net.minecraft.world.entity.player.Player;

import net.minecraft.world.item.BlockItem;

import net.minecraft.world.item.Item;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.level.Level;

import net.minecraft.world.level.block.*;

import net.minecraft.world.level.block.state.BlockBehaviour;

import net.minecraft.world.level.block.state.BlockState;

import net.minecraft.world.phys.AABB;

import net.minecraft.world.level.portal.TeleportTransition;

import net.minecraft.world.phys.BlockHitResult;

import net.minecraft.world.phys.Vec3;

import com.mdk.cosmetic.platform.Events;

import com.mdk.cosmetic.platform.Events.PlayerRespawnPositionEvent;

import com.mdk.cosmetic.platform.Events.ServerStoppedEvent;

import com.mdk.cosmetic.platform.Events.ServerTickEvent;

import com.mdk.cosmetic.platform.Networking;

import com.mdk.cosmetic.platform.Networking.RegisterPayloadHandlersEvent;

import com.mdk.cosmetic.platform.RegistryEntry;

import com.mdk.cosmetic.platform.RegistryBatch;



public final class CollectorShip {

    private static RegistryEntry<Block,Block> control,helm;

    public static RegistryEntry<Item,BlockItem> CONTROL_ITEM,HELM_ITEM;

    private static final Map<MinecraftServer,Map<UUID,PendingLaunch>> LAUNCHING=new IdentityHashMap<>();

    private CollectorShip(){}



    public static boolean moving(){return CollectorShipWorld.moving();}



    static void register(RegistryBatch<Block> blocks,RegistryBatch<Item> items,RegistryBatch<net.minecraft.world.level.block.entity.BlockEntityType<?>> blockEntities) {

        control=blocks.register("collector_ship_control",()->new Station(false));

        helm=blocks.register("collector_ship_helm",()->new Station(true));

        CONTROL_ITEM=items.register("collector_ship_control",()->new BlockItem(control.get(),new Item.Properties()));

        HELM_ITEM=items.register("collector_ship_helm",()->new BlockItem(helm.get(),new Item.Properties()));

        CollectorShipStationBlockEntity.register(blockEntities,helm,control);

        CollectorShipLadder.register(blocks,items,blockEntities);

        CollectorShipCannon.register(blocks,items,blockEntities);

        CollectorShipHarpoon.register(blocks,items,blockEntities);

        CollectorShipView.register(blocks,items,blockEntities);

        CollectorShipSeat.register();

        Events.BUS.addListener((ServerTickEvent.Post e)->{

            CollectorAirships.tick(e.getServer());

            tickLaunches(e.getServer());

        });

        Events.BUS.addListener(CollectorShip::respawn);

        Events.BUS.addListener((ServerStoppedEvent e) -> CollectorAirships.stopServer(e.getServer()));

        Events.BUS.addListener((com.mdk.cosmetic.platform.Events.ServerStoppingEvent e)->{

            var pending=LAUNCHING.remove(e.getServer());

            if(pending!=null)pending.values().forEach(attempt->attempt.preparation().close());

            CollectorAirships.snapshot(e.getServer());

        });

    }



    private static final class Station extends HorizontalDirectionalBlock implements EntityBlock, com.mdk.cosmetic.platform.LegacyBlockRemoval {

        private final boolean wheel;

        Station(boolean wheel) {

            super(BlockBehaviour.Properties.of().strength(3F,8F).noOcclusion());

            this.wheel=wheel;

            registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));

        }

        @Override protected com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec() {

            return com.mojang.serialization.MapCodec.unit(this);

        }

        @Override protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block,BlockState> builder) {builder.add(FACING);}

        @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {

            return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());

        }

        @Override protected BlockState rotate(BlockState state,Rotation rotation) {return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));}

        @Override protected BlockState mirror(BlockState state,Mirror mirror) {return state.rotate(mirror.getRotation(state.getValue(FACING)));}

        @Override public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos,BlockState state){

            return new CollectorShipStationBlockEntity(pos,state);

        }

        @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity actor,ItemStack item) {

            if(!wheel && actor instanceof ServerPlayer player && level.getBlockEntity(pos) instanceof CollectorShipStationBlockEntity station)

                station.claim(player.getUUID());

        }

        @Override public void mdk$onBlockRemoved(BlockState state,Level level,BlockPos pos,BlockState next,boolean moved) {

            if(!wheel && !state.is(next.getBlock()) && !CollectorShipWorld.moving() && level instanceof ServerLevel server

                    && level.getBlockEntity(pos) instanceof CollectorShipStationBlockEntity station)station.dropFuel(server);

        }

        @Override protected InteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,

                Player actor,InteractionHand hand,BlockHitResult hit) {

            if(!wheel && stabilizer(actor,stack)) {

                if(actor instanceof ServerPlayer player && !player.isSpectator()

                        && level.getBlockEntity(pos) instanceof CollectorShipStationBlockEntity station) {

                    if(!station.mayControl(player))say(player,"owner");

                    else if(!station.wrecked() && station.currentStress()>0) {

                        station.reduceStress(stack.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get()) ? 100 : 1);

                        if(!player.getAbilities().instabuild)stack.shrink(1);

                        say(player,"stabilized");

                    }

                }

                return (level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);

            }

            if(!wheel && stack.is(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get())) {

                if(actor instanceof ServerPlayer player && !player.isSpectator()

                        && level.getBlockEntity(pos) instanceof CollectorShipStationBlockEntity station) {

                    var source=CollectorSacrificialFrame.selectedMemory(stack);

                    var core=source.followingShip(player.level().getServer());

                    if(station.owner()!=null && !station.owner().equals(player.getUUID()))say(player,"owner");

                    else if(!source.linked())say(player,"select_memory");

                    else if(core==null || !core.access().permits(player,CollectorMemoryAccess.ENGINE))say(player,"memory_unavailable");

                    else {

                        station.claim(player.getUUID());

                        station.bind(core,player.getUUID());

                        say(player,"memory_linked");

                    }

                }

                return (level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);

            }

            return InteractionResult.TRY_WITH_EMPTY_HAND;

        }

        @Override public <T extends net.minecraft.world.level.block.entity.BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(Level level,BlockState state,net.minecraft.world.level.block.entity.BlockEntityType<T> type){

            return type==CollectorShipStationBlockEntity.TYPE.get() ? (l,p,s,be)->{

                if(be instanceof CollectorShipStationBlockEntity station){if(l.isClientSide())station.clientTick();else station.serverTick();}

            } : null;

        }

        @Override protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state,

                net.minecraft.world.level.BlockGetter level,BlockPos pos,net.minecraft.world.phys.shapes.CollisionContext context) {

            if(!wheel)return Block.box(1,0,1,15,14,15);

            var base=Block.box(1,0,1,15,5,15);

            var stem=Block.box(6,5,6,10,15,10);

            var rim=switch(state.getValue(FACING)){

                case SOUTH -> Block.box(-2,5,8,18,24.5,13);

                case WEST -> Block.box(3,5,-2,8,24.5,18);

                case EAST -> Block.box(8,5,-2,13,24.5,18);

                default -> Block.box(-2,5,3,18,24.5,8);

            };

            return net.minecraft.world.phys.shapes.Shapes.or(base,stem,rim);

        }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {

            if(player instanceof ServerPlayer server && !server.isSpectator()) {

                if(wheel) say(server,"off"); else inspect(server,pos);

            }

            return (level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);

        }

    }



    static boolean stabilizer(Player player,ItemStack stack) {

        return player.isShiftKeyDown() && (stack.is(MDKCosmetic.POWER_ESSENCE.get()) || stack.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get()));

    }



    static CollectorSoulStorageBlockEntity stressSource(CollectorMemoryCoreBlockEntity memory) {

        if(memory==null || memory.getLevel()==null)return null;

        var pos=memory.getBlockPos().above(2);

        return memory.getLevel().getBlockEntity(pos) instanceof CollectorSoulStorageBlockEntity soul ? soul : null;

    }



    private record Connection(CollectorShipStationBlockEntity station,CollectorMemoryCoreBlockEntity core,

                              CollectorShipWorld.Hull hull,String error) {

        UUID identity(){return core==null ? station.identity() : core.identity();}

        UUID owner(){return core==null ? station.owner() : core.resonance().owner();}

        CollectorMemoryCoreBlockEntity fuelMemory(){return core==null ? station.remoteMemory() : core;}

        long availableFuel(){

            long stored=fuel(fuelMemory());

            return core!=null ? stored : stored+Math.min(Long.MAX_VALUE-stored,station.fuel());

        }

    }



    private static Connection connection(ServerPlayer player,BlockPos station) {

        var level=player.level();

        if(!(level.getBlockEntity(station) instanceof CollectorShipStationBlockEntity console))

            return new Connection(null,null,null,"station");

        var legacy=legacyHull(level,station);

        if(legacy!=null && level.getBlockEntity(legacy.core()) instanceof CollectorMemoryCoreBlockEntity memory)

            return new Connection(console,memory,legacy,memory.access().permits(player,CollectorMemoryAccess.ENGINE) ? "" : "owner");

        var remote=console.remoteMemory();

        var owner=console.owner()==null ? player.getUUID() : console.owner();

        var hull=CollectorShipWorld.readAttached(level,station,id->id.equals(owner) || id.equals(player.getUUID())

                || remote!=null && remote.access().permitsId(id));

        if(!hull.ready())return new Connection(console,null,hull,hull.error());

        var memory=level.getBlockEntity(hull.core()) instanceof CollectorMemoryCoreBlockEntity core ? core : null;

        boolean accessible=memory==null ? console.mayControl(player) : memory.access().permits(player,CollectorMemoryAccess.ENGINE);

        return new Connection(console,memory,hull,accessible ? "" : "owner");

    }



    private static CollectorShipWorld.Hull legacyHull(ServerLevel level,BlockPos station) {

        var candidates=new ArrayList<BlockPos>();

        for(var pos:BlockPos.betweenClosed(station.offset(-8,-8,-8),station.offset(8,4,8)))

            if(level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof CollectorMemoryCoreBlockEntity)

                candidates.add(pos.immutable());

        candidates.sort(Comparator.comparingDouble(station::distSqr));

        for(var pos:candidates) {

            var hull=CollectorShipWorld.read(level,pos);

            if(hull.ready() && hull.blocks().contains(station)

                    && hull.blocks().stream().anyMatch(at->level.getBlockState(at).is(helm.get())))return hull;

        }

        return null;

    }



    static CollectorShipWorld.Hull displayHull(ServerLevel level,CollectorShipStationBlockEntity console) {

        var pos=console.getBlockPos();

        var legacy=legacyHull(level,pos);

        if(legacy!=null)return legacy;

        var memory=console.remoteMemory();

        return CollectorShipWorld.readAttached(level,pos,id->id.equals(console.owner()) || memory!=null && memory.access().permitsId(id));

    }



    private static boolean near(ServerPlayer player,BlockPos pos,Block block) {

        var level=player.level();

        return !player.isSpectator() && player.distanceToSqr(Vec3.atCenterOf(pos))<64 && level.hasChunkAt(pos)

                && level.getBlockState(pos).is(block) && player.mayInteract(level,pos);

    }



    private static void inspect(ServerPlayer player,BlockPos pos) {

        if(!near(player,pos,control.get()))return;

        var linked=connection(player,pos);

        var data=CollectorShipData.get(player.level().getServer());

        int cargo=linked.hull==null ? 0 : linked.hull.cargo();

        boolean permitted=linked.error.isEmpty();

        var installations=permitted ? installations(player.level(),linked.hull) : List.<Installation>of();

        Networking.sendToPlayer(player,new Panel(pos,cargo,permitted ? linked.availableFuel() : 0,linked.error,

                false,permitted && linked.identity().equals(data.binding(player.getUUID())),false,0,null,

                linked.hull==null ? 0 : linked.hull.blocks().size(),installations));

        CollectorInteractionMotion.confirmedPanel(player, CollectorInteractionMotion.Motion.COLLECTOR_CONTROL);

    }



    private static void command(ServerPlayer player,Command packet) {

        if(!near(player,packet.pos,control.get()))return;

        if(packet.action==2) {CollectorShipData.get(player.level().getServer()).clear(player.getUUID());inspect(player,packet.pos);return;}

        var linked=connection(player,packet.pos);

        if(!linked.error.isEmpty()){say(player,linked.error);inspect(player,packet.pos);return;}

        var hull=linked.hull;

        linked.station.claim(player.getUUID());

        var db=CollectorShipData.get(player.level().getServer());

        UUID id=linked.identity();

        db.remember(id,new CollectorShipData.Ship(player.level().dimension(),hull.core(),hull.front(),linked.owner()));

        if(packet.action==1) {

            db.bind(player.getUUID(),id);

            say(player,"bound");

        } else if(packet.action==0) {

            if(linked.availableFuel()<cost(hull.cargo()))say(player,"fuel");

            else if(launchAt(player,packet.pos,linked))return;

            else say(player,"blocked");

        } else if(packet.action==4) refuel(player,linked.fuelMemory(),linked.core==null ? linked.station : null);

        inspect(player,packet.pos);

    }



    private record PendingLaunch(ServerPlayer player,ServerLevel source,BlockPos console,Connection original,

                                 CollectorShipWorkshop.Preload preparation) {}



    private static boolean launchAt(ServerPlayer player,BlockPos console,Connection linked) {

        var server=player.level().getServer();

        var id=linked.identity();

        var active=LAUNCHING.get(server);

        if(active!=null && active.containsKey(id)){

            say(player,"preparing");

            return true;

        }

        var preparation=CollectorShipWorkshop.preload(server,id,linked.hull());

        if(preparation==null)return false;

        if(preparation.ready().isDone())try(preparation){

            return Boolean.TRUE.equals(preparation.ready().getNow(false)) && activate(player,console,linked);

        }

        var pending=new PendingLaunch(player,player.level(),console.immutable(),linked,preparation);

        LAUNCHING.computeIfAbsent(server,unused->new LinkedHashMap<>()).put(id,pending);

        say(player,"preparing");

        return true;

    }



    private static void tickLaunches(MinecraftServer server) {

        var active=LAUNCHING.get(server);

        if(active==null)return;

        var attempts=active.entrySet().iterator();

        while(attempts.hasNext()){

            var entry=attempts.next();

            var id=entry.getKey();

            var pending=entry.getValue();

            var player=pending.player();

            boolean available=player.level()==pending.source() && player.isAlive() && !player.hasDisconnected()

                    && near(player,pending.console(),control.get());

            var result=pending.preparation().ready();

            if(available && !result.isDone())continue;

            attempts.remove();

            if(available){

                // Keep multiple large atomic transfers out of one simulation tick.

                completeLaunch(id,pending,result.getNow(false));

                break;

            }

            pending.preparation().close();

        }

        if(active.isEmpty())LAUNCHING.remove(server);

    }



    private static void completeLaunch(UUID id,PendingLaunch pending,boolean ready) {

        try(var ignored=pending.preparation()){

            var player=pending.player();

            var console=pending.console();

            var current=connection(player,console);

            if(!current.error().isEmpty())say(player,current.error());

            else if(!ready)say(player,"workshop_unavailable");

            else if(!id.equals(current.identity()) || !current.hull().blocks().equals(pending.original().hull().blocks())

                    || !current.hull().core().equals(pending.original().hull().core()))say(player,"layout_changed");

            else if(current.availableFuel()<cost(current.hull().cargo()))say(player,"fuel");

            else if(activate(player,console,current)){

                say(player,"on");

                return;

            }

            else say(player,"blocked");

            inspect(player,console);

        }

    }



    private static boolean activate(ServerPlayer player,BlockPos console,Connection linked) {

        var id=linked.identity();

        if(!CollectorAirships.launch(player,id,linked.owner(),linked.hull()))return false;

        CollectorAirships.use(player,new AirUse(id,console.subtract(linked.hull().core())));

        return true;

    }



    public static int cost(int cargo) {return 1+(Math.max(0,cargo-100)+9)/10;}

    public static int weight(int blocks) {return blocks>CollectorGameSettings.DEFAULT_MEDIUM_BLOCKS ? 2 : blocks>CollectorGameSettings.DEFAULT_LIGHT_BLOCKS ? 1 : 0;}

    public static int weight(Level level,int blocks){return blocks>CollectorGameSettings.shipMedium(level) ? 2 : blocks>CollectorGameSettings.shipLight(level) ? 1 : 0;}

    public static int maxGear(Level level,int blocks){return CollectorGameSettings.shipGears(level,weight(level,blocks));}

    static long fuel(CollectorMemoryCoreBlockEntity memory) {

        if(memory==null)return 0;

        long n=0;

        for(int i=0;i<memory.types();i++)if(memory.view(i).is(MDKCosmetic.POWER_ESSENCE.get()))

            n+=Math.min(memory.countAt(i),Long.MAX_VALUE-n);

        return n;

    }

    static boolean refuel(ServerPlayer player,CollectorMemoryCoreBlockEntity memory,CollectorShipStationBlockEntity console) {

        if(memory==null && console==null)return false;

        int remaining=64;

        for(var stack:player.getInventory().getNonEquipmentItems()) {

            if(remaining==0)break;

            if(!stack.is(MDKCosmetic.POWER_ESSENCE.get()))continue;

            var moved=stack.copyWithCount(Math.min(remaining,stack.getCount()));

            int amount=memory!=null ? memory.deposit(moved) : console.deposit(moved);

            if(amount<=0)continue;

            stack.shrink(amount);

            remaining-=amount;

        }

        if(remaining==64)return false;

        player.getInventory().setChanged();

        return true;

    }

    static List<Installation> installations(ServerLevel level,CollectorShipWorld.Hull hull){

        var mechanisms=new ArrayList<CollectorShipMechanism>();

        for(var at:hull.blocks())if(level.getBlockEntity(at) instanceof CollectorShipMechanism mechanism)mechanisms.add(mechanism);

        assignSlots(mechanisms);

        return mechanisms.stream().filter(m->m.slot()>0).sorted(Comparator.comparingInt(CollectorShipMechanism::slot))

                .map(m->installation(m,((net.minecraft.world.level.block.entity.BlockEntity)m).getBlockPos().subtract(hull.core()))).toList();

    }

    static void assignSlots(List<? extends CollectorShipMechanism> ladders){

        ladders.sort(Comparator.comparingLong(CollectorShipMechanism::createdOrder).thenComparing(ladder->ladder.identity().toString()));

        var used=new HashSet<Integer>();

        for(var ladder:ladders)if(ladder.slot()<1 || ladder.slot()>9 || !used.add(ladder.slot()))ladder.assignSlot(0);

        for(var ladder:ladders)if(ladder.slot()==0)for(int slot=1;slot<=9;slot++)if(used.add(slot)){ladder.assignSlot(slot);break;}

    }

    static Installation installation(CollectorShipMechanism mechanism,BlockPos relative){

        if(mechanism instanceof CollectorShipLadderBlockEntity ladder)return new Installation(ladder.slot(),ladder.identity(),relative,"ladder",ladder.stateKey(),ladder.extension());

        if(mechanism instanceof CollectorShipViewBlockEntity view)return new Installation(view.slot(),view.identity(),relative,"view",view.stateKey(),0);

        var cannon=(CollectorShipCannonBlockEntity)mechanism;

        return new Installation(cannon.slot(),cannon.identity(),relative,cannon.kind(),cannon.stateKey(),cannon.cooldownRemaining()/20D);

    }

    public static boolean fireCannon(Level level,BlockPos at,boolean manual,ServerPlayer actor){return CollectorAirships.fireCannon(level,at,manual,actor);}

    public static boolean fireHarpoon(Level level,BlockPos at,boolean manual,ServerPlayer actor){return CollectorAirships.fireCannon(level,at,manual,actor);}

    public static UUID shipAt(Level level,BlockPos at){var workshop=CollectorShipWorkshop.at(level,at);return workshop==null?null:workshop.identity();}

    public static CollectorShipPose shipPose(Level level,UUID id){return level instanceof ServerLevel server?CollectorAirships.shipPose(server,id):com.mdk.cosmetic.client.CollectorShipRenderer.physicsPose(id);}

    public static boolean shipActive(Level level,UUID id){return level instanceof ServerLevel server && CollectorAirships.shipActive(server,id);}

    public record HookHit(UUID ship,Vec3 localPoint,Vec3 worldPoint){}

    public static HookHit harpoonHit(ServerLevel level,Vec3 from,Vec3 to,UUID ignore){return CollectorAirships.harpoonHit(level,from,to,ignore);}

    public static Vec3 projectileHit(ServerLevel level,Vec3 from,Vec3 to,UUID ignore,UUID attacker){return CollectorAirships.projectileHit(level,from,to,ignore,attacker);}

    public static boolean soulFailure(CollectorSoulStorageBlockEntity soul){return CollectorAirships.soulFailure(soul);}

    public record MaintenanceTarget(net.minecraft.world.level.block.entity.BlockEntity entity,Vec3 point){}

    public static List<MaintenanceTarget> maintenanceTargets(ServerPlayer player,double radius){return CollectorAirships.maintenanceTargets(player,radius);}

    public static CompoundTag monitorData(Level level,BlockPos pos){

        var moving=CollectorAirships.monitorData(level,pos);

        if(moving!=null)return moving;

        var data=new CompoundTag();data.putBoolean("Engine",false);data.putInt("FuelInterval",600);data.putInt("Gear",0);

        if(!(level instanceof ServerLevel server))return data;

        if(!(level.getBlockEntity(pos) instanceof CollectorShipStationBlockEntity console) || !console.control())return data;

        var memory=console.remoteMemory();

        var hull=console.displayHull(server);

        var installed=level.getBlockEntity(hull.core()) instanceof CollectorMemoryCoreBlockEntity core ? core : null;

        long stored=fuel(installed==null ? memory : installed);

        data.putLong("Fuel",stored+(installed==null ? Math.min(Long.MAX_VALUE-stored,console.fuel()) : 0));

        data.putInt("FuelCost",cost(hull.cargo()));data.putInt("FuelInterval",CollectorGameSettings.shipFuelSeconds(level));

        var soul=stressSource(installed);

        data.putInt("Stress",installed==null ? console.currentStress() : soul==null ? 0 : soul.getStress());

        data.put("Mechanisms",installationTags(installations(server,hull)));

        return data;

    }

    static net.minecraft.nbt.ListTag installationTags(List<Installation> installations){

        var list=new net.minecraft.nbt.ListTag();

        for(var entry:installations){var tag=new CompoundTag();tag.putInt("Slot",entry.slot());tag.store("Id",net.minecraft.core.UUIDUtil.CODEC,entry.identity());

            tag.putString("Kind",entry.kind());tag.putString("State",entry.state());tag.putDouble("Extension",entry.extension());list.add(tag);}

        return list;

    }

    private static void respawn(PlayerRespawnPositionEvent event) {

        if(!(event.getEntity() instanceof ServerPlayer player))return;

        var transition=boundReturn(player);

        if(transition!=null)event.setDimensionTransition(transition);

    }

    /** Resolves the moving home at the moment of return, including End and VOID exits. */

    public static TeleportTransition boundReturn(ServerPlayer player) {

        var data=CollectorShipData.get(player.level().getServer());

        var id=data.binding(player.getUUID());

        if(id==null)return null;

        var flying=CollectorAirships.respawn(player,id);

        if(flying!=null)return flying;

        var ship=data.ship(id);

        if(ship==null)return null;

        var level=player.level().getServer().getLevel(ship.dimension());

        if(level==null)return null;

        level.getChunkAt(ship.core());

        var pivot=level.getBlockEntity(ship.core());

        boolean independent=pivot instanceof CollectorShipStationBlockEntity console && console.control()

                && console.identity().equals(id) && console.mayControl(player);

        boolean builtIn=pivot instanceof CollectorMemoryCoreBlockEntity core

                && core.identity().equals(id) && core.access().permits(player,CollectorMemoryAccess.ENGINE);

        if(!independent && !builtIn)return null;

        for(var at:independent ? consoleSpawnPoints(ship.core(),ship.front()) : spawnPoints(ship.core(),ship.front())) {

            var floor=level.getBlockState(at.below());

            if(!independent && !(MysteryBlocks.isMystery(floor.getBlock()) || floor.is(MDKCosmetic.COLLECTOR_MEMORY_CASING.get()))

                    || !floor.isFaceSturdy(level,at.below(),Direction.UP))continue;

            var feet=Vec3.atBottomCenterOf(at);

            if(!level.noCollision(new AABB(feet.x-.3,feet.y,feet.z-.3,feet.x+.3,feet.y+1.8,feet.z+.3)))continue;

            return new TeleportTransition(level,feet,Vec3.ZERO,

                    ship.front().getOpposite().toYRot(),0,TeleportTransition.DO_NOTHING);

        }

        say(player,"no_spawn");

        return null;

    }



    static List<BlockPos> spawnPoints(BlockPos core,Direction front) {

        var candidates=new ArrayList<BlockPos>();

        var at=core.relative(front,2).above();

        candidates.add(at);

        for(int distance=3;distance<=5;distance++)candidates.add(core.relative(front,distance));

        for(var side:List.of(front.getClockWise(),front.getCounterClockWise()))

            for(int distance=1;distance<=2;distance++)candidates.add(at.relative(side,distance));

        return candidates;

    }

    static List<BlockPos> consoleSpawnPoints(BlockPos console,Direction front) {

        var candidates=new ArrayList<BlockPos>();

        for(int distance=1;distance<=4;distance++)for(var facing:new Direction[]{front,front.getClockWise(),front.getCounterClockWise(),front.getOpposite()})

            candidates.add(console.relative(facing,distance));

        return candidates;

    }



    static void say(ServerPlayer player,String key) {

        if(player!=null)player.displayClientMessage(Component.translatable("screen.mdkcosmetic.ship."+key),true);

    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String key) {

        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"ship_"+key));

    }

    public record Installation(int slot,UUID identity,BlockPos relative,String kind,String state,double extension){}

    private static void writeInstallations(RegistryFriendlyByteBuf buffer,List<Installation> entries){

        buffer.writeVarInt(entries.size());

        for(var entry:entries){buffer.writeByte(entry.slot());buffer.writeUUID(entry.identity());buffer.writeBlockPos(entry.relative());

            buffer.writeUtf(entry.kind(),32);buffer.writeUtf(entry.state(),32);buffer.writeDouble(entry.extension());}

    }

    private static List<Installation> readInstallations(RegistryFriendlyByteBuf buffer){

        int count=buffer.readVarInt();if(count<0 || count>9)throw new io.netty.handler.codec.DecoderException("Invalid ship channels");

        var entries=new ArrayList<Installation>(count);

        for(int i=0;i<count;i++)entries.add(new Installation(buffer.readUnsignedByte(),buffer.readUUID(),buffer.readBlockPos(),buffer.readUtf(32),buffer.readUtf(32),buffer.readDouble()));

        return List.copyOf(entries);

    }

    public record Panel(BlockPos pos,int cargo,long fuel,String error,boolean active,boolean bound,boolean steering,int gear,UUID ship,int blocks,List<Installation> installations) implements CustomPacketPayload {

        public Panel(BlockPos pos,int cargo,long fuel,String error,boolean active,boolean bound,boolean steering,int gear,UUID ship,int blocks){

            this(pos,cargo,fuel,error,active,bound,steering,gear,ship,blocks,List.of());

        }

        public Panel(BlockPos pos,int cargo,long fuel,String error,boolean active,boolean bound,boolean steering,int gear,UUID ship){

            this(pos,cargo,fuel,error,active,bound,steering,gear,ship,cargo);

        }

        static final Type<Panel> TYPE=CollectorShip.type("panel");

        static final StreamCodec<RegistryFriendlyByteBuf,Panel> CODEC=StreamCodec.of((b,p)->{

            b.writeBlockPos(p.pos);b.writeVarInt(p.cargo);b.writeVarLong(p.fuel);b.writeUtf(p.error,32);

            b.writeBoolean(p.active);b.writeBoolean(p.bound);b.writeBoolean(p.steering);b.writeByte(p.gear);

            b.writeBoolean(p.ship!=null);if(p.ship!=null)b.writeUUID(p.ship);

            b.writeVarInt(p.blocks);

            writeInstallations(b,p.installations);

        },b->new Panel(b.readBlockPos(),b.readVarInt(),b.readVarLong(),b.readUtf(32),b.readBoolean(),b.readBoolean(),b.readBoolean(),b.readByte(),b.readBoolean()?b.readUUID():null,b.readVarInt(),readInstallations(b)));

        @Override public Type<Panel> type(){return TYPE;}

    }

    public record MechanismInput(int slot,int direction) implements CustomPacketPayload {

        static final Type<MechanismInput> TYPE=CollectorShip.type("mechanism_input");

        static final StreamCodec<RegistryFriendlyByteBuf,MechanismInput> CODEC=StreamCodec.of((b,p)->{b.writeByte(p.slot);b.writeByte(p.direction);},b->new MechanismInput(b.readUnsignedByte(),b.readByte()));

        @Override public Type<MechanismInput> type(){return TYPE;}

    }

    public record Salvo(int channels) implements CustomPacketPayload {

        static final Type<Salvo> TYPE=CollectorShip.type("salvo");

        static final StreamCodec<RegistryFriendlyByteBuf,Salvo> CODEC=StreamCodec.of((b,p)->b.writeVarInt(p.channels),b->new Salvo(b.readVarInt()));

        @Override public Type<Salvo> type(){return TYPE;}

    }

    public record CombatState(UUID ship,int stress,boolean wrecked,float shake) implements CustomPacketPayload {

        static final Type<CombatState> TYPE=CollectorShip.type("combat_state");

        static final StreamCodec<RegistryFriendlyByteBuf,CombatState> CODEC=StreamCodec.of((b,p)->{b.writeUUID(p.ship);b.writeByte(p.stress);b.writeBoolean(p.wrecked);b.writeFloat(p.shake);},

                b->new CombatState(b.readUUID(),b.readUnsignedByte(),b.readBoolean(),b.readFloat()));

        @Override public Type<CombatState> type(){return TYPE;}

    }

    public record MechanismState(UUID ship,List<Installation> installations) implements CustomPacketPayload {

        static final Type<MechanismState> TYPE=CollectorShip.type("mechanism_state");

        static final StreamCodec<RegistryFriendlyByteBuf,MechanismState> CODEC=StreamCodec.of((b,p)->{b.writeUUID(p.ship);writeInstallations(b,p.installations);},b->new MechanismState(b.readUUID(),readInstallations(b)));

        @Override public Type<MechanismState> type(){return TYPE;}

    }

    public record Input(int keys,int gear,boolean close) implements CustomPacketPayload {

        static final Type<Input> TYPE=CollectorShip.type("input");

        static final StreamCodec<RegistryFriendlyByteBuf,Input> CODEC=StreamCodec.of(

                (b,p)->{b.writeByte(p.keys);b.writeByte(p.gear);b.writeBoolean(p.close);},b->new Input(b.readUnsignedByte(),b.readByte(),b.readBoolean()));

        @Override public Type<Input> type(){return TYPE;}

    }

    public record Command(BlockPos pos,int action) implements CustomPacketPayload {

        static final Type<Command> TYPE=CollectorShip.type("command");

        static final StreamCodec<RegistryFriendlyByteBuf,Command> CODEC=StreamCodec.of(

                (b,p)->{b.writeBlockPos(p.pos);b.writeByte(p.action);},b->new Command(b.readBlockPos(),b.readUnsignedByte()));

        @Override public Type<Command> type(){return TYPE;}

    }

    public record ShipPart(BlockPos relative,BlockState state,CompoundTag data) {}



    static void writePose(RegistryFriendlyByteBuf buffer, CollectorShipPose pose) {

        buffer.writeDouble(pose.center().x);buffer.writeDouble(pose.center().y);buffer.writeDouble(pose.center().z);

        buffer.writeFloat(pose.yaw());buffer.writeFloat(pose.pitch());buffer.writeFloat(pose.roll());buffer.writeFloat(pose.heading());

    }

    static CollectorShipPose readPose(RegistryFriendlyByteBuf buffer) {

        var center=new Vec3(buffer.readDouble(),buffer.readDouble(),buffer.readDouble());

        return new CollectorShipPose(center,buffer.readFloat(),buffer.readFloat(),buffer.readFloat(),buffer.readFloat());

    }

    public record Airframe(UUID id,List<ShipPart> parts,CollectorShipPose pose,long sequence,long serverTick) {}

    public record AirPose(UUID id,CollectorShipPose pose,long sequence,long serverTick) implements CustomPacketPayload {

        static final Type<AirPose> TYPE=CollectorShip.type("air_pose");

        static final StreamCodec<RegistryFriendlyByteBuf,AirPose> CODEC=StreamCodec.of((b,p)->{

            b.writeUUID(p.id);writePose(b,p.pose);b.writeVarLong(p.sequence);b.writeVarLong(p.serverTick);

        },b->new AirPose(b.readUUID(),readPose(b),b.readVarLong(),b.readVarLong()));

        @Override public Type<AirPose> type(){return TYPE;}

    }

    public record AirParts(UUID id,List<ShipPart> parts) {}

    public record PassengerCorrection(UUID id,long epoch,long input,Vec3 localFeet) implements CustomPacketPayload {

        static final Type<PassengerCorrection> TYPE=CollectorShip.type("passenger_correction");

        static final StreamCodec<RegistryFriendlyByteBuf,PassengerCorrection> CODEC=StreamCodec.of((b,p)->{

            b.writeUUID(p.id);b.writeVarLong(p.epoch);b.writeVarLong(p.input);b.writeDouble(p.localFeet.x);b.writeDouble(p.localFeet.y);b.writeDouble(p.localFeet.z);

        },b->new PassengerCorrection(b.readUUID(),b.readVarLong(),b.readVarLong(),new Vec3(b.readDouble(),b.readDouble(),b.readDouble())));

        @Override public Type<PassengerCorrection> type(){return TYPE;}

    }

    public record PassengerTeleport(UUID id,Vec3 localFeet) implements CustomPacketPayload {

        static final Type<PassengerTeleport> TYPE=CollectorShip.type("passenger_teleport");

        static final StreamCodec<RegistryFriendlyByteBuf,PassengerTeleport> CODEC=StreamCodec.of((b,p)->{

            b.writeUUID(p.id);b.writeDouble(p.localFeet.x);b.writeDouble(p.localFeet.y);b.writeDouble(p.localFeet.z);

        },b->new PassengerTeleport(b.readUUID(),new Vec3(b.readDouble(),b.readDouble(),b.readDouble())));

        @Override public Type<PassengerTeleport> type(){return TYPE;}

    }

    public record AirRemove(UUID id) implements CustomPacketPayload {

        static final Type<AirRemove> TYPE=CollectorShip.type("air_remove");

        static final StreamCodec<RegistryFriendlyByteBuf,AirRemove> CODEC=StreamCodec.of((b,p)->b.writeUUID(p.id),b->new AirRemove(b.readUUID()));

        @Override public Type<AirRemove> type(){return TYPE;}

    }

    public record AirExit() implements CustomPacketPayload {

        static final Type<AirExit> TYPE=CollectorShip.type("air_exit");

        static final StreamCodec<RegistryFriendlyByteBuf,AirExit> CODEC=StreamCodec.unit(new AirExit());

        @Override public Type<AirExit> type(){return TYPE;}

    }

    public record AirUse(UUID id,BlockPos relative,InteractionHand hand,Direction face,Vec3 hit) implements CustomPacketPayload {

        public AirUse(UUID id,BlockPos relative){this(id,relative,InteractionHand.MAIN_HAND,Direction.UP,new Vec3(.5,.5,.5));}

        static final Type<AirUse> TYPE=CollectorShip.type("air_use");

        static final StreamCodec<RegistryFriendlyByteBuf,AirUse> CODEC=StreamCodec.of((b,p)->{

            b.writeUUID(p.id);b.writeBlockPos(p.relative);b.writeEnum(p.hand);b.writeEnum(p.face);

            b.writeDouble(p.hit.x);b.writeDouble(p.hit.y);b.writeDouble(p.hit.z);

        },b->new AirUse(b.readUUID(),b.readBlockPos(),b.readEnum(InteractionHand.class),b.readEnum(Direction.class),new Vec3(b.readDouble(),b.readDouble(),b.readDouble())));

        @Override public Type<AirUse> type(){return TYPE;}

    }

    public record AirCommand(UUID id,BlockPos relative,int action) implements CustomPacketPayload {

        static final Type<AirCommand> TYPE=CollectorShip.type("air_command");

        static final StreamCodec<RegistryFriendlyByteBuf,AirCommand> CODEC=StreamCodec.of((b,p)->{

            b.writeUUID(p.id);b.writeBlockPos(p.relative);b.writeByte(p.action);

        },b->new AirCommand(b.readUUID(),b.readBlockPos(),b.readUnsignedByte()));

        @Override public Type<AirCommand> type(){return TYPE;}

    }

    public static Iterable<net.minecraft.world.phys.shapes.VoxelShape> collision(Level level,AABB area) {

        if(level instanceof ServerLevel server)return CollectorAirships.collision(server,area);

        return com.mdk.cosmetic.client.CollectorShipRenderer.collision(area);

    }

    public static List<CollectorShipDeck.Frame> collisionFrames(Level level,AABB area){

        if(level instanceof ServerLevel server)return CollectorAirships.collisionFrames(server,area);

        return com.mdk.cosmetic.client.CollectorShipRenderer.collisionFrames(area);

    }

    public static boolean supported(net.minecraft.world.entity.Entity actor){return CollectorAirships.supported(actor);}

    public static List<CollectorShipLadder.Segment> ladderSegments(Level level,AABB area){

        return level instanceof ServerLevel server ? CollectorAirships.ladderSegments(server,area) : com.mdk.cosmetic.client.CollectorShipRenderer.ladderSegments(area);

    }

    public static void worldMovement(ServerPlayer player){CollectorAirships.worldMovement(player);}

    public static void teleported(ServerPlayer player){CollectorAirships.teleported(player);}

    public static Boolean validContainer(net.minecraft.world.level.block.entity.BlockEntity container,Player player){

        return CollectorShipAccess.valid(container,player);

    }

    static void registerNetwork(RegisterPayloadHandlersEvent event) {

        var net=event.registrar("1");

        net.playToClient(Panel.TYPE,Panel.CODEC,(msg,ctx)->com.mdk.cosmetic.client.CollectorShipScreen.open(msg));

        net.playToClient(MechanismState.TYPE,MechanismState.CODEC,(msg,ctx)->com.mdk.cosmetic.client.CollectorShipScreen.mechanisms(msg));

        net.playToClient(CombatState.TYPE,CombatState.CODEC,(msg,ctx)->com.mdk.cosmetic.client.CollectorShipScreen.combat(msg));

        CollectorShipTransfer.register(net);

        CollectorShipCrew.register(net);

        net.playToClient(AirPose.TYPE,AirPose.CODEC,(msg,ctx)->com.mdk.cosmetic.client.CollectorShipRenderer.receiveMotion(msg));



        net.playToClient(PassengerCorrection.TYPE,PassengerCorrection.CODEC,(msg,ctx)->

                com.mdk.cosmetic.client.CollectorShipRenderer.correctPassenger(msg));

        net.playToClient(PassengerTeleport.TYPE,PassengerTeleport.CODEC,(msg,ctx)->

                com.mdk.cosmetic.client.CollectorShipRenderer.teleportPassenger(msg));

        net.playToClient(AirRemove.TYPE,AirRemove.CODEC,(msg,ctx)->com.mdk.cosmetic.client.CollectorShipRenderer.remove(msg.id()));

        net.playToClient(AirExit.TYPE,AirExit.CODEC,(msg,ctx)->com.mdk.cosmetic.client.CollectorShipScreen.exitFlight());

        net.playToServer(Input.TYPE,Input.CODEC,(msg,ctx)->{if(ctx.player() instanceof ServerPlayer p)CollectorAirships.input(p,msg);});

        net.playToServer(MechanismInput.TYPE,MechanismInput.CODEC,(msg,ctx)->{if(ctx.player() instanceof ServerPlayer p)CollectorAirships.mechanismInput(p,msg);});

        net.playToServer(Salvo.TYPE,Salvo.CODEC,(msg,ctx)->{if(ctx.player() instanceof ServerPlayer p)CollectorAirships.salvo(p,msg.channels()&511);});

        CollectorShipCannon.registerNetwork(event);

        net.playToServer(Command.TYPE,Command.CODEC,(msg,ctx)->{if(ctx.player() instanceof ServerPlayer p && msg.action<=2)command(p,msg);});

        net.playToServer(AirUse.TYPE,AirUse.CODEC,(msg,ctx)->{if(ctx.player() instanceof ServerPlayer p)CollectorAirships.use(p,msg);});

        net.playToServer(AirCommand.TYPE,AirCommand.CODEC,(msg,ctx)->{if(ctx.player() instanceof ServerPlayer p)CollectorAirships.command(p,msg);});

        CollectorShipRiderSync.register(event);

    }

}

