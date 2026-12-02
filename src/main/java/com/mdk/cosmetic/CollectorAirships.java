package com.mdk.cosmetic;

import com.mdk.cosmetic.CollectorAirshipData.Assembly;
import com.mdk.cosmetic.CollectorShipWorld.Snapshot;
import com.mdk.cosmetic.platform.ForgePayloads;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;




final class CollectorAirships {

    private static final double VIEW_RANGE = 96;

    private static final Map<MinecraftServer, Map<UUID, Flight>> SERVERS = new IdentityHashMap<>();



    private CollectorAirships() {}



    private static final class Flight {

        Assembly ship;

        final ServerLevel level;

        final CollectorShipWorkshop workshop;

        CollectorShipMotion.State motion;

        final List<AABB> obstacles = new ArrayList<>();

        List<AABB> deckShapes;

        final List<PartCollision> projectileShapes=new ArrayList<>();

        final Map<BlockPos,net.minecraft.world.level.block.state.BlockState> shapeStates=new HashMap<>();

        final List<CollectorShipStationBlockEntity> stations=new ArrayList<>();

        final List<CollectorShipLadderBlockEntity> ladders=new ArrayList<>();

        final List<CollectorShipCannonBlockEntity> cannons=new ArrayList<>();

        final List<CollectorLinkBlockEntity> links=new ArrayList<>();

        final List<CollectorShipViewBlockEntity> views=new ArrayList<>();

        List<CollectorShip.Installation> installations=List.of();

        List<CollectorShipLadder.Segment> ropeSegments=List.of();

        long ropeTick=Long.MIN_VALUE;

        CollectorShipPose ropePose;

        final Set<ServerPlayer> watchers = new HashSet<>();

        boolean hadCrew;

        final Map<UUID,Long> resyncAt=new HashMap<>();

        final Set<UUID> deckRiders=new HashSet<>();



        List<byte[]> snapshotPages;

        final ArrayDeque<PoseStamp> history=new ArrayDeque<>();

        final Map<UUID,PassengerBudget> passengers=new HashMap<>();

        CollectorShipDeck.Frame deck, measuredDeck;

        long measuredSequence=-1;

        final CollectorShipWorld.CollisionHull collisionHull;

        long sequence;

        List<CollectorShip.ShipPart> changedParts=List.of();

        final double radius;

        AABB bounds;

        CollectorShipSeat seat;

        Vec3 seatLocal;

        float pilotYaw;

        ServerPlayer pilot;

        int keys, gear;

        boolean powered, atCeiling;

        double descendTo = Double.NaN;

        long chargeAt, inputUntil, reportAt;

        long mechanismUntil;

        boolean mechanismControlled;

        boolean wrecked,falling;

        boolean reportedWrecked;

        int reportedStress=-1;

        long impactAt=-600;

        double fallVelocity;

        Vec3 tetherVelocity=Vec3.ZERO;



        Flight(ServerLevel level, Assembly ship) {

            this(level,ship,CollectorShipWorkshop.open(level.getServer(),ship));

        }

        Flight(ServerLevel level, Assembly ship, CollectorShipWorkshop workshop) {

            this.ship = ship;

            this.level = level;

            this.workshop=workshop;

            if(workshop==null)throw new IllegalStateException("Could not open the ship workshop "+ship.id());

            workshop.bind(level,()->this.ship.pose());

            var pose = ship.pose();

            motion = new CollectorShipMotion.State(pose.center().x, pose.center().y, pose.center().z,

                    0, 0, 0, Mth.wrapDegrees(pose.heading()+pose.yaw()), pose.pitch(), pose.roll(), 0);

            ship.parts().forEach((position, snapshot) -> {

                var relative = position.subtract(ship.sourceCore());

                shapeStates.put(relative,snapshot.state());

                var tile=workshop.level().getBlockEntity(workshop.pos(relative));

                if(tile instanceof CollectorShipStationBlockEntity station)stations.add(station);

                else if(tile instanceof CollectorShipLadderBlockEntity ladder)ladders.add(ladder);

                else if(tile instanceof CollectorShipCannonBlockEntity cannon)cannons.add(cannon);

                else if(tile instanceof CollectorLinkBlockEntity link)links.add(link);

                else if(tile instanceof CollectorShipViewBlockEntity view)views.add(view);

                var collision = shape(snapshot,position);

                if (!collision.isEmpty()) {

                    for(var component:collision.toAabbs()){

                        var box=component.move(relative.getX()-.5,relative.getY()-.5,relative.getZ()-.5);

                        obstacles.add(box);projectileShapes.add(new PartCollision(relative,box));

                    }

                }

            });

            var mechanisms=new ArrayList<CollectorShipMechanism>();mechanisms.addAll(ladders);mechanisms.addAll(cannons);mechanisms.addAll(views);CollectorShip.assignSlots(mechanisms);

            var memory=workshop.memory();

            if(memory!=null){wrecked=com.mdk.cosmetic.platform.ForgeBlockData.of(memory).getBooleanOr("ShipWrecked", false);falling=com.mdk.cosmetic.platform.ForgeBlockData.of(memory).getBooleanOr("ShipFalling", false);}

            var console=workshop.console();

            if(console!=null){wrecked=console.wrecked();falling=console.falling();}

            installations=installations(this);

            workshop.pollVisualChanges();

            radius = Math.sqrt(ship.parts().keySet().stream().mapToDouble(ship.sourceCore()::distSqr).max().orElse(0))+1;

            collisionHull=CollectorShipWorld.collisionHull(ship.parts(),ship.air(),ship.sourceCore());

            bounds = CollectorShipWorld.bounds(collisionHull,pose);

            deckShapes=CollectorShipDeck.compact(obstacles);

            deck=new CollectorShipDeck.Frame(pose,deckShapes);

            history.add(new PoseStamp(0,pose));

        }

    }



    private static Map<UUID, Flight> flights(MinecraftServer server) {

        return SERVERS.computeIfAbsent(server, key -> {

            var result = new LinkedHashMap<UUID, Flight>();

            for (var ship : CollectorAirshipData.get(server).all()) {

                var level = server.getLevel(ship.dimension());

                if (level != null) result.put(ship.id(), new Flight(level,ship));

            }

            return result;

        });

    }



    static void stopServer(MinecraftServer server) { SERVERS.remove(server);CollectorShipAccess.clear(server); }



    static CollectorMemoryCoreBlockEntity linkedMemory(MinecraftServer server,UUID id){

        var flight=flights(server).get(id);

        if(flight!=null){

            var core=flight.workshop.memory();

            return core!=null && core.identity().equals(id) && core.automationReady() ? core : null;

        }

        var docked=CollectorShipData.get(server).ship(id);

        if(docked==null)return null;

        var level=server.getLevel(docked.dimension());

        if(level==null)return null;

        level.getChunkAt(docked.core());

        for(int x:new int[]{-2,2})for(int z:new int[]{-2,2})level.getChunkAt(docked.core().offset(x,0,z));

        return level.getBlockEntity(docked.core()) instanceof CollectorMemoryCoreBlockEntity core

                && core.identity().equals(id) && core.automationReady() ? core : null;

    }

    private static List<CollectorShip.Installation> installations(Flight flight){

        var all=new ArrayList<CollectorShipMechanism>();all.addAll(flight.ladders);all.addAll(flight.cannons);all.addAll(flight.views);

        return all.stream().filter(m->m.slot()>0).sorted(Comparator.comparingInt(CollectorShipMechanism::slot))

                .map(m->CollectorShip.installation(m,((net.minecraft.world.level.block.entity.BlockEntity)m).getBlockPos().subtract(flight.workshop.core()))).toList();

    }

    static net.minecraft.nbt.CompoundTag monitorData(Level level,BlockPos at){

        if(!(level instanceof ServerLevel server))return null;

        var workshop=CollectorShipWorkshop.at(level,at);

        if(workshop==null)return null;

        for(var flight:flights(server.getServer()).values())if(flight.workshop==workshop){

            var data=new net.minecraft.nbt.CompoundTag();data.putBoolean("Engine",flight.powered);data.putInt("Gear",flight.gear);

            data.putLong("Fuel",fuel(flight));data.putInt("FuelCost",CollectorShip.cost(flight.ship.cargo()));data.putInt("FuelInterval",CollectorGameSettings.shipFuelSeconds(flight.level));

            data.putInt("FuelRemaining",flight.powered ? (int)Math.max(0,(flight.chargeAt-flight.level.getGameTime()+19)/20) : 0);

            data.putInt("Stress",stress(flight));data.putBoolean("Wrecked",flight.wrecked);

            data.put("Mechanisms",CollectorShip.installationTags(installations(flight)));return data;

        }

        return null;

    }



    static boolean launch(ServerPlayer player, CollectorMemoryCoreBlockEntity core, CollectorShipWorld.Hull hull) {

        return core.access().permits(player,CollectorMemoryAccess.ENGINE)

                && launch(player,core.identity(),core.resonance().owner(),hull);

    }



    static boolean launch(ServerPlayer player,UUID id,UUID owner,CollectorShipWorld.Hull hull) {

        var level = player.level();

        var registry = flights(player.level().getServer());

        if (registry.containsKey(id)) return false;

        var parts = CollectorShipWorld.capture(level, hull, player);

        if (parts == null) return false;

        var pose = new CollectorShipPose(Vec3.atCenterOf(hull.core()), 0, 0, 0, hull.front().toYRot());

        var ship = new Assembly(id, owner, level.dimension(), hull.core(), hull.front(), parts, hull.air(), hull.cargo(), pose);

        Flight flight;

        CollectorShipWorkshop staged=null;

        FuelDebit debit;

        try {

            staged=CollectorShipWorkshop.prepare(level.getServer(),ship);

            if(staged==null)return false;

            flight=new Flight(level,ship,staged);

            flight.snapshotPages=CollectorShipTransfer.encode(staged.visuals());

            debit=charge(flight);

            if(debit==null){staged.clearAndClose();CollectorShip.say(player,"fuel");return false;}

        } catch(RuntimeException failure){

            org.slf4j.LoggerFactory.getLogger(CollectorAirships.class).error("Cannot prepare ship {} at {}; leaving source intact",id,hull.core(),failure);

            if(staged!=null)staged.clearAndClose();

            return false;

        }

        try {

            if(!CollectorShipWorld.commitDetach(level,hull,parts)){debit.refund();staged.clearAndClose();return false;}

        } catch(RuntimeException rollback){

            // Keep the complete backed copy accessible even if a third-party block refused restoration.

            registry.put(id,flight);

            store(flight);

            org.slf4j.LoggerFactory.getLogger(CollectorAirships.class).error("Source restoration failed for {}; retaining assembled ship at {}",id,hull.core(),rollback);

            return false;

        }

        flight.powered = true;

        flight.chargeAt = level.getGameTime()+20L*CollectorGameSettings.shipFuelSeconds(level);

        refreshParts(flight);

        registry.put(id, flight);

        store(flight);

        synchronize(flight, false);

        return true;

    }



    private static VoxelShape shape(Snapshot snapshot,BlockPos position) {

        try { return snapshot.state().getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,position); }

        catch (RuntimeException unavailable) { return Shapes.block(); }

    }



    private static void store(Flight flight) { CollectorAirshipData.get(flight.level.getServer()).put(flight.ship); }



    static void snapshot(MinecraftServer server){

        var flights=SERVERS.get(server);

        if(flights==null)return;

        for(var flight:flights.values()){refreshParts(flight,true);store(flight);}

    }



    private static void refreshParts(Flight flight){

        refreshParts(flight,false);

    }



    private static void refreshParts(Flight flight,boolean fresh){

        var ship=flight.ship;

        flight.ship=new Assembly(ship.id(),ship.owner(),ship.dimension(),ship.sourceCore(),ship.front(),

                fresh ? flight.workshop.captureFresh() : flight.workshop.capture(),ship.air(),ship.cargo(),ship.pose());

    }



    static void use(ServerPlayer player, CollectorShip.AirUse request) {

        var flight = flights(player.level().getServer()).get(request.id());

        if (!aboard(flight, player) || !inReach(flight, player, request.relative())) return;

        var snapshot = part(flight, request.relative());

        if (snapshot == null) return;

        var offset = request.hit();

        if (!Double.isFinite(offset.x) || !Double.isFinite(offset.y) || !Double.isFinite(offset.z)

                || offset.x < -.6 || offset.x > 1.6 || offset.y < -.6 || offset.y > 2.6

                || offset.z < -.6 || offset.z > 1.6) return;

        var at = flight.workshop.pos(request.relative());

        var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atLowerCornerOf(at).add(offset), request.face(), at, false);

        boolean linking=player.getItemInHand(request.hand()).is(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get());

        if (!linking && snapshot.state().is(CollectorShip.HELM_ITEM.get().getBlock())) {

            if(owns(flight,player))steer(flight, player, request.relative());

        } else if (!linking && !CollectorShip.stabilizer(player,player.getItemInHand(request.hand()))

                && snapshot.state().is(CollectorShip.CONTROL_ITEM.get().getBlock())) {

            if (owns(flight, player)) {

                panel(flight, player, request.relative());

                CollectorInteractionMotion.confirmedShipControl(player, flight.workshop, hit, request.hand());

            }

        } else {

            java.util.function.BooleanSupplier reachable =

                    () -> flights(player.level().getServer()).get(request.id()) == flight && aboard(flight,player)

                            && inReach(flight,player,request.relative());

            var actingLevel = flight.workshop.level();

            if (!CollectorShipAccess.use(player,actingLevel,at,request.hand(),hit,reachable)

                    && request.hand() == net.minecraft.world.InteractionHand.MAIN_HAND && !player.getOffhandItem().isEmpty()) {

                CollectorShipAccess.use(player,actingLevel,at,net.minecraft.world.InteractionHand.OFF_HAND,hit,reachable);

            }

        }

    }



    private static boolean owns(Flight flight, ServerPlayer player) {

        return aboard(flight,player) && mayControl(flight,player);

    }



    private static boolean mayControl(Flight flight, ServerPlayer player) {

        var core = flight.workshop.memory();

        if(core!=null)return core.access().permits(player,CollectorMemoryAccess.ENGINE);

        var console=flight.workshop.console();

        return console!=null && console.identity().equals(flight.ship.id()) && console.mayControl(player);

    }



    private static boolean aboard(Flight flight,ServerPlayer player){

        return flight!=null && player.isAlive() && player.level()==flight.level && !player.isSpectator();

    }



    private static Snapshot part(Flight flight, BlockPos relative) {

        return flight.ship.parts().get(flight.ship.sourceCore().offset(relative));

    }



    private static boolean inReach(Flight flight, ServerPlayer player, BlockPos relative) {

        var target = flight.ship.pose().toWorld(Vec3.atLowerCornerOf(relative));

        return target.distanceToSqr(player.getEyePosition()) < 36

                && player.mayInteract(flight.level, BlockPos.containing(target));

    }



    private static void panel(Flight flight, ServerPlayer player, BlockPos station) {

        boolean bound = flight.ship.id().equals(CollectorShipData.get(player.level().getServer()).binding(player.getUUID()));

        ForgePayloads.sendToPlayer(player, new CollectorShip.Panel(station, flight.ship.cargo(), fuel(flight),

                "", flight.powered, bound, false, 0, flight.ship.id(),flight.ship.parts().size(),installations(flight)));

    }



    private static void steer(Flight flight, ServerPlayer player, BlockPos helm) {

        CollectorShipCannon.closeAllOnHelm(player);

        if (!flight.powered) { CollectorShip.say(player,"off"); return; }

        if (flight.pilot != null) { CollectorShip.say(player,"busy"); return; }

        var seat = CollectorShipSeat.TYPE.get().create(flight.level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);

        if (seat == null) return;

        Vec3 local = flight.ship.pose().toLocal(player.position());

        if (Math.abs(local.x-helm.getX()) > 1.45 || Math.abs(local.z-helm.getZ()) > 1.45

                || local.y < helm.getY()-1.4 || local.y > helm.getY()+1.7) {

            CollectorShip.say(player,"stand_at_helm");

            return;

        }

        var state=flight.workshop.level().getBlockState(flight.workshop.pos(helm));

        var facing=state.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);

        var standing=new Vec3(helm.getX()+facing.getStepX()*.8,helm.getY()-.5,helm.getZ()+facing.getStepZ()*.8);

        var feet=flight.ship.pose().toWorld(standing);

        var body=player.getBoundingBox().move(feet.subtract(player.position()));

        var support=flight.deck.support(feet.add(0,.35,0),body.move(0,.35,0),.6);

        if(support==null || !flight.level.noCollision(player,body.inflate(-.01))) {

            CollectorShip.say(player,"stand_at_helm");return;

        }

        local=flight.ship.pose().toLocal(new Vec3(feet.x,support.surfaceY()+.003,feet.z));

        flight.pilotYaw=facing.getOpposite().toYRot();

        seat.pilotPose(flight.pilotYaw,0);

        seat.attach(flight.ship.id(),local);

        seat.setPos(flight.ship.pose().toWorld(local));

        if (!flight.level.addFreshEntity(seat)) return;

        if (!player.startRiding(seat, true, true)) { seat.discard(); return; }

        flight.seat = seat;

        flight.seatLocal = local;

        flight.pilot = player;

        flight.inputUntil = flight.level.getGameTime()+30;

        ForgePayloads.sendToPlayer(player, new CollectorShip.Panel(helm, flight.ship.cargo(), fuel(flight),

                "", true, false, true, flight.gear, flight.ship.id(),flight.ship.parts().size(),installations(flight)));

    }



    static void command(ServerPlayer player, CollectorShip.AirCommand request) {

        var flight = flights(player.level().getServer()).get(request.id());

        if (!owns(flight, player) || !inReach(flight, player, request.relative())) return;

        var snapshot = part(flight, request.relative());

        if (snapshot == null || !snapshot.state().is(CollectorShip.CONTROL_ITEM.get().getBlock())) return;

        var db = CollectorShipData.get(player.level().getServer());

        switch (request.action()) {

            case 0 -> {

                if(flight.wrecked){CollectorShip.say(player,"wrecked");break;}

                if (flight.powered) stop(flight);

                else if (pay(flight)) {

                    flight.powered = true;

                    flight.chargeAt = flight.level.getGameTime()+20L*CollectorGameSettings.shipFuelSeconds(flight.level);

                    store(flight);

                } else CollectorShip.say(player,"fuel");

            }

            case 1 -> { db.bind(player.getUUID(),flight.ship.id()); CollectorShip.say(player,"bound"); }

            case 2 -> db.clear(player.getUUID());

            case 3 -> { if (dock(flight,player)) return; }

            case 4 -> refuel(flight,player);

            default -> { return; }

        }

        panel(flight, player, request.relative());

    }



    static void input(ServerPlayer player, CollectorShip.Input request) {

        for (var flight : flights(player.level().getServer()).values()) if (flight.pilot == player) {

            if (request.close() || !mayControl(flight,player)) { release(flight); return; }

            flight.keys = request.keys() & 60;

            flight.gear = Math.clamp(flight.gear + Math.clamp(request.gear(),-1,1), -3, CollectorShip.maxGear(flight.level,flight.ship.parts().size()));

            flight.inputUntil = flight.level.getGameTime()+30;

            return;

        }

    }

    static void mechanismInput(ServerPlayer player,CollectorShip.MechanismInput request){

        if(request.slot()<1 || request.slot()>9 || Math.abs(request.direction())>1)return;

        for(var flight:flights(player.level().getServer()).values())if(flight.pilot==player && flight.powered

                && player.getVehicle()==flight.seat && owns(flight,player)){

            flight.mechanismUntil=flight.level.getGameTime()+6;

            flight.mechanismControlled=true;

            for(var ladder:flight.ladders){

                if(ladder.slot()==request.slot()&&request.direction()!=0&&CollectorShipMechanismDamage.disabled(ladder))CollectorShip.say(player,"ladder_damaged");

                ladder.command(ladder.slot()==request.slot() ? request.direction() : 0);

            }

            for(var cannon:flight.cannons)if(cannon instanceof CollectorShipHarpoonBlockEntity harpoon)harpoon.command(harpoon.slot()==request.slot()?request.direction():0);

            return;

        }

    }



    private static void release(Flight flight) {

        if (flight.pilot == null) return;

        var player=flight.pilot;

        Vec3 feet=flight.ship.pose().toWorld(flight.seatLocal);

        var body=player.getBoundingBox().move(feet.subtract(player.position()));

        var support=flight.deck.support(feet.add(0,.75,0),body.move(0,.75,0),1.5);

        if(support!=null)feet=new Vec3(feet.x,support.surfaceY()+.003,feet.z);

        ForgePayloads.sendToPlayer(player,new CollectorShip.AirExit());

        if (flight.seat != null) flight.seat.discard();

        player.stopRiding();

        player.setDeltaMovement(Vec3.ZERO);

        player.resetFallDistance();

        player.connection.teleport(feet.x,feet.y,feet.z,player.getYRot(),player.getXRot());

        flight.seat = null;

        flight.pilot = null;

        flight.keys = 0;

        for(var ladder:flight.ladders)ladder.command(0);

    }



    private static void stop(Flight flight) {

        flight.powered = false;

        flight.gear = 0;

        flight.motion = CollectorShipMotion.halt(flight.motion);

        flight.descendTo = Double.NaN;

        release(flight);

    }



    static void tick(MinecraftServer server) {

        pullHarpoons(server);

        for (var flight : flights(server).values()) {

            if(flight.level.getGameTime()%20==0){

                syncRemoteStress(flight);

                reportStress(flight,0);

            }

            boolean changed = flight.falling ? fall(flight) : (flight.powered||flight.tetherVelocity.lengthSqr()>1E-8) && step(flight);

            if(!flight.powered || flight.mechanismControlled && (flight.pilot==null || flight.level.getGameTime()>flight.mechanismUntil)){

                for(var ladder:flight.ladders)ladder.command(0);

                for(var cannon:flight.cannons)if(cannon instanceof CollectorShipHarpoonBlockEntity harpoon)harpoon.command(0);

                flight.mechanismControlled=false;

            }

            flight.workshop.tickContacts();

            var memory=fuelMemory(flight);

            double phase=flight.level.getGameTime()*.002;

            var owner=memory==null && flight.ship.owner()!=null ? server.getPlayerList().getPlayer(flight.ship.owner()) : null;

            int primary=memory!=null ? memory.resonance().palette(phase) : owner==null ? 0xAF61F5

                    : CollectorResonanceData.nameColor(owner.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST));

            int secondary=memory!=null ? memory.resonance().palette(phase+.18) : owner==null ? 0xDCA0FF

                    : CollectorResonanceData.nameColor(owner.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD));

            float steering=flight.powered ? axis(flight.keys,8,4) : 0;

            for(var station:flight.stations)station.setVisual(flight.powered,steering,primary,secondary);

            for(var cannon:flight.cannons)if(!cannon.isRemoved())cannon.setVisual(flight.powered && !flight.wrecked,primary,secondary);

            for(var view:flight.views)if(!view.isRemoved())view.setVisual(flight.powered && !flight.wrecked,primary,secondary);

            if(flight.seat!=null)flight.seat.pilotPose(flight.pilotYaw,steering);

            if(server.getTickCount()%4==0){

                flight.changedParts=flight.workshop.pollVisualChanges();

                if(!flight.changedParts.isEmpty()){

                    boolean shapesChanged=flight.changedParts.stream().anyMatch(part->{

                        return !part.state().equals(flight.shapeStates.get(part.relative()));

                    });

                    flight.snapshotPages=null;

                    if(shapesChanged){

                        refreshParts(flight);

                        flight.obstacles.clear();

                        flight.projectileShapes.clear();

                        for(var part:flight.changedParts)flight.shapeStates.put(part.relative(),part.state());

                        flight.ship.parts().forEach((position,snapshot)->{

                            var relative=position.subtract(flight.ship.sourceCore());

                            for(var component:shape(snapshot,position).toAabbs()){

                                var box=component.move(relative.getX()-.5,relative.getY()-.5,relative.getZ()-.5);

                                flight.obstacles.add(box);flight.projectileShapes.add(new PartCollision(relative,box));

                            }

                        });

                        flight.deckShapes=CollectorShipDeck.compact(flight.obstacles);

                        flight.deck=new CollectorShipDeck.Frame(flight.ship.pose(),flight.deckShapes);

                        flight.measuredSequence=-1;

                    }

                }

            }

            if(server.getTickCount()%20==0){refreshParts(flight);store(flight);}

            synchronize(flight,changed);

        }

    }



    static void requestSnapshot(ServerPlayer player,UUID id){

        var flight=flights(player.level().getServer()).get(id);

        if(flight==null || !flight.watchers.contains(player) || player.level()!=flight.level)return;

        long now=flight.level.getGameTime();

        if(now<flight.resyncAt.getOrDefault(player.getUUID(),Long.MIN_VALUE))return;

        flight.resyncAt.put(player.getUUID(),now+40);

        flight.watchers.remove(player);

    }

    private static void synchronize(Flight flight, boolean changed) {

        CollectorShipCrew crew = null;

        if (flight.level.getGameTime() % 2 == 0) {

            var passengers = new ArrayList<CollectorShipCrew.Passenger>();

            for (var player : flight.level.players()) {

                if (!aboard(flight, player)) continue;

                var budget = flight.passengers.get(player.getUUID());

                if (player == flight.pilot || budget != null && budget.active && flight.level.getGameTime() - budget.received < 30

                        || flight.bounds.inflate(.3,.5,.3).intersects(player.getBoundingBox())

                            && flight.deck.support(player.position(),player.getBoundingBox(),.3) != null) {

                    var feet = budget != null && budget.active ? budget.local : flight.ship.pose().toLocal(player.position());

                    var apex = budget == null ? null : budget.highestFeet;

                    // A short jump can arrive entirely between two server snapshots when the client catches up.

                    // Preserve its validated turning point before broadcasting the final (often grounded) feet.

                    boolean curved = apex != null && budget.previousFeet != null

                            && apex.y > Math.max(budget.previousFeet.y, feet.y) + .08;

                    passengers.add(new CollectorShipCrew.Passenger(player.getId(), feet, curved ? apex : null));

                    if (budget != null) {

                        budget.highestFeet = null;

                        budget.previousFeet = feet;

                    }

                }

            }

            if (flight.hadCrew || !passengers.isEmpty()) crew = new CollectorShipCrew(flight.ship.id(),flight.level.getGameTime(),passengers);

            flight.hadCrew = !passengers.isEmpty();

        }

        List<byte[]> changes=null;

        boolean mechanismsChanged=false;

        if(flight.level.getGameTime()%4==0){

            var next=installations(flight);mechanismsChanged=!flight.installations.equals(next);flight.installations=next;

        }

        var before = new HashSet<>(flight.watchers);

        for (var player : flight.level.players()) {

            if (flight.bounds.distanceToSqr(player.position()) > VIEW_RANGE*VIEW_RANGE && !ladderVisible(flight,player.position())) continue;

            if (flight.watchers.add(player)){

                if(flight.snapshotPages==null)flight.snapshotPages=CollectorShipTransfer.encode(flight.workshop.visuals());

                CollectorShipTransfer.send(player,flight.ship.id(),true,flight.snapshotPages,flight.ship.pose(),flight.sequence,flight.level.getGameTime());

                ForgePayloads.sendToPlayer(player,new CollectorShip.MechanismState(flight.ship.id(),flight.installations));

                ForgePayloads.sendToPlayer(player,new CollectorShip.CombatState(flight.ship.id(),stress(flight),flight.wrecked,0));

            }

            else {

                ForgePayloads.sendToPlayer(player, new CollectorShip.AirPose(flight.ship.id(),flight.ship.pose(),flight.sequence,flight.level.getGameTime()));

                if(!flight.changedParts.isEmpty()){

                    if(changes==null)changes=CollectorShipTransfer.encode(flight.changedParts);

                    CollectorShipTransfer.send(player,flight.ship.id(),false,changes,flight.ship.pose(),flight.sequence,flight.level.getGameTime());

                }

                if(mechanismsChanged)ForgePayloads.sendToPlayer(player,new CollectorShip.MechanismState(flight.ship.id(),flight.installations));

            }

            if (crew != null) ForgePayloads.sendToPlayer(player,crew);

            before.remove(player);

        }

        for (var player : before) {

            flight.watchers.remove(player);

            flight.resyncAt.remove(player.getUUID());

            if (!player.hasDisconnected() && player.level()==flight.level)

                ForgePayloads.sendToPlayer(player,new CollectorShip.AirRemove(flight.ship.id()));

        }

        flight.changedParts=List.of();

    }



    private static boolean step(Flight flight) {

        long now = flight.level.getGameTime();

        if (flight.pilot != null && (!flight.pilot.isAlive() || flight.pilot.level()!=flight.level

                || !mayControl(flight,flight.pilot) || flight.pilot.getVehicle()!=flight.seat || now>flight.inputUntil)) release(flight);

        if (flight.powered && now >= flight.chargeAt) {

            if (!pay(flight)) { CollectorShip.say(flight.pilot,"fuel"); stop(flight); return false; }

            flight.chargeAt = now+20L*CollectorGameSettings.shipFuelSeconds(flight.level);

            store(flight);

        }

        var previous = flight.motion;

        int keys = flight.keys;

        int lift = axis(keys,16,32);

        if (lift <= 0) flight.atCeiling = false;

        if (!Double.isNaN(flight.descendTo)) lift = -1;

        else if (lift > 0 && flight.atCeiling) lift = 0;

        var next = CollectorShipMotion.step(previous,new CollectorShipMotion.Control(flight.gear,

                axis(keys,8,4), lift,false),new CollectorShipMotion.Limits(CollectorShip.weight(flight.level,flight.ship.parts().size()),Double.NEGATIVE_INFINITY,Double.POSITIVE_INFINITY,CollectorShip.maxGear(flight.level,flight.ship.parts().size())));

        if(flight.tetherVelocity.lengthSqr()>1E-8)next=new CollectorShipMotion.State(next.x()+flight.tetherVelocity.x,next.y()+flight.tetherVelocity.y,next.z()+flight.tetherVelocity.z,

                next.vx(),next.vy(),next.vz(),next.yaw(),next.pitch(),next.roll(),next.yawVelocity());

        next = boundAngularTravel(previous,next,flight.radius);

        if (next.equals(previous)) return false;

        var pose = pose(flight,next);

        if (flight.atCeiling && Double.isNaN(flight.descendTo) && pose.center().y > previous.y()) {

            next = next.withY(previous.y(),0);

            pose = pose(flight,next);

        }

        var bounds = CollectorShipWorld.bounds(flight.collisionHull,pose);

        // The flight ceiling applies to the core. The hull may extend above it within the world.

        if (pose.center().y > previous.y()

                && (pose.center().y > CollectorShipWorld.MAX_CORE_HEIGHT || bounds.maxY > flight.level.getMaxY())) {

            if (lift > 0 && !flight.atCeiling) {

                flight.atCeiling = true;

                flight.descendTo = previous.y()-2;

                CollectorShip.say(flight.pilot,"ceiling");

            }

            next = next.withY(previous.y(),0);

            pose = pose(flight,next);

            bounds = CollectorShipWorld.bounds(flight.collisionHull,pose);

        }

        var oldPose=flight.ship.pose();

        if (!canTravel(flight,oldPose,pose)) {

            impact(flight,Math.max(Math.sqrt(next.vx()*next.vx()+next.vy()*next.vy()+next.vz()*next.vz()),

                    Math.abs(Mth.wrapDegrees(pose.yaw()-oldPose.yaw()))*Mth.DEG_TO_RAD*flight.radius),pose);

            flight.motion = CollectorShipMotion.halt(previous);

            flight.descendTo = Double.NaN;

            if (now >= flight.reportAt) { CollectorShip.say(flight.pilot,"blocked"); flight.reportAt=now+40; }

            return false;

        }

        if (!Double.isNaN(flight.descendTo) && next.y()<=flight.descendTo) {

            flight.descendTo = Double.NaN;

            next = next.withY(next.y(),0);

        }

        var riders = riders(flight);

        flight.motion = next;

        flight.ship = flight.ship.withPose(pose);

        flight.bounds = bounds;

        flight.deck=new CollectorShipDeck.Frame(pose,flight.deckShapes);

        if (flight.seat != null) {

            flight.seat.setPos(pose.toWorld(flight.seatLocal));

            if(flight.pilot!=null){

                flight.seat.positionRider(flight.pilot);

                flight.level.getChunkSource().move(flight.pilot);

                flight.pilot.connection.resetPosition();

            }

        }

        carry(flight,riders,oldPose,pose,false);

        flight.history.addLast(new PoseStamp(++flight.sequence,pose));

        while(flight.history.size()>100)flight.history.removeFirst();

        store(flight);

        return true;

    }



    private static int axis(int keys, int positive, int negative) {

        return ((keys&positive)==0 ? 0 : 1)-((keys&negative)==0 ? 0 : 1);

    }



    private static CollectorShipPose pose(Flight flight, CollectorShipMotion.State next) {

        float heading = flight.ship.pose().heading();

        return new CollectorShipPose(new Vec3(next.x(),next.y(),next.z()),Mth.wrapDegrees(next.yaw()-heading),

                next.pitch(),next.roll(),heading);

    }



    private static CollectorShipMotion.State boundAngularTravel(CollectorShipMotion.State before,CollectorShipMotion.State next,double radius) {

        float yaw=Mth.wrapDegrees(next.yaw()-before.yaw()), pitch=next.pitch()-before.pitch(), roll=next.roll()-before.roll();

        double distance=(Math.abs(yaw)+Math.abs(pitch)+Math.abs(roll))*Mth.DEG_TO_RAD*radius;

        if(distance<=2)return next;

        float fraction=(float)(2/distance);

        return new CollectorShipMotion.State(next.x(),next.y(),next.z(),next.vx(),next.vy(),next.vz(),

                Mth.wrapDegrees(before.yaw()+yaw*fraction), before.pitch()+pitch*fraction,

                before.roll()+roll*fraction,next.yawVelocity()*fraction);

    }



    private static boolean canTravel(Flight flight,CollectorShipPose start,CollectorShipPose end) {

        double angle=Math.abs(Mth.wrapDegrees(end.yaw()-start.yaw()))+Math.abs(end.pitch()-start.pitch())

                +Math.abs(end.roll()-start.roll());

        double sweep=start.center().distanceTo(end.center())+angle*Mth.DEG_TO_RAD*flight.radius;

        int steps=Math.max(1,Mth.ceil(sweep/.45));

        var registry=SERVERS.get(flight.level.getServer());

        for(int i=1;i<=steps;i++){

            var sample=i==steps ? end : start.interpolate(end,(float)i/steps);

            if(!CollectorShipWorld.canOccupy(flight.level,flight.collisionHull,sample))

                return false;

            AABB sampleBounds=null;

            if(registry!=null)for(var other:registry.values()){

                if(other==flight || other.level!=flight.level)continue;

                if(sampleBounds==null)sampleBounds=CollectorShipWorld.bounds(flight.collisionHull,sample);

                if(!sampleBounds.intersects(other.bounds))continue;

                for(var box:flight.obstacles)if(other.deck.overlaps(sample.bounds(box)))return false;

            }

        }

        return true;

    }

    private static int stress(Flight flight){

        if(flight.wrecked)return 100;

        var console=flight.workshop.console();

        if(console!=null)return console.currentStress();

        var target=CollectorShip.stressSource(flight.workshop.memory());

        return target==null ? 0 : target.getStress();

    }

    private static void reportStress(Flight flight,float shake) {

        int current=stress(flight);

        if(shake<=0 && flight.reportedStress==current && flight.reportedWrecked==flight.wrecked)return;

        flight.reportedStress=current;

        flight.reportedWrecked=flight.wrecked;

        for(var watcher:flight.watchers)ForgePayloads.sendToPlayer(watcher,new CollectorShip.CombatState(flight.ship.id(),current,flight.wrecked,shake));

    }

    private static void syncRemoteStress(Flight flight) {

        var console=flight.workshop.console();

        if(flight.wrecked || console==null || console.stress()==0 || !console.linked())return;

        var target=CollectorShip.stressSource(console.remoteMemory());

        if(target==null)return;

        int amount=console.stress();

        console.stress(0);

        applyRemoteStress(flight,target,amount);

    }

    private static void applyRemoteStress(Flight flight,CollectorSoulStorageBlockEntity target,int amount){

        boolean overloaded=target.getStress()+amount>=100;

        target.addStress(amount);

        if(overloaded)fail(flight);

    }

    private static void damage(Flight flight,int amount){

        if(flight.wrecked || amount<=0)return;

        var installed=CollectorShip.stressSource(flight.workshop.memory());

        var console=flight.workshop.console();

        if(installed!=null) {

            installed.addShipStress(amount);

            if(installed.getStress()>=100)fail(flight);

        } else if(console!=null) {

            var remote=CollectorShip.stressSource(console.remoteMemory());

            if(remote!=null) {

                int pending=console.stress();

                console.stress(0);

                applyRemoteStress(flight,remote,pending+amount);

            } else {

                console.stress(console.stress()+amount);

                if(console.stress()>=100)fail(flight);

            }

        }

        reportStress(flight,1);

    }

    private static void impact(Flight flight,double speed,CollectorShipPose attempted){

        int weight=CollectorShip.weight(flight.level,flight.ship.parts().size());

        double threshold=Math.max(.04,CollectorShipMotion.cruiseSpeed(weight,CollectorShip.maxGear(flight.level,flight.ship.parts().size()))*.5);

        long now=flight.level.getGameTime();if(speed<threshold || now-flight.impactAt<600 || flight.wrecked)return;

        flight.impactAt=now;damage(flight,CollectorGameSettings.collisionStress(flight.level));

        var registry=SERVERS.get(flight.level.getServer());

        if(registry!=null)for(var other:registry.values())if(other!=flight && other.level==flight.level

                && other.bounds.inflate(.45).intersects(flight.bounds) && now-other.impactAt>=600){

            if(flight.obstacles.stream().noneMatch(box->other.deck.overlaps(attempted.bounds(box))))continue;

            other.impactAt=now;damage(other,CollectorGameSettings.collisionStress(other.level));

            other.motion=CollectorShipMotion.halt(other.motion);

        }

    }

    static boolean fireCannon(Level level,BlockPos at,boolean manual,ServerPlayer actor){

        if(!(level instanceof ServerLevel backing) || actor==null)return false;

        var workshop=CollectorShipWorkshop.at(level,at);if(workshop==null)return false;

        for(var flight:flights(backing.getServer()).values())if(flight.workshop==workshop){

            if(!flight.powered || flight.wrecked || !owns(flight,actor))return false;

            if(manual && !workshop.canReach(actor,at,6) || !manual && flight.pilot!=actor)return false;

            if(!(backing.getBlockEntity(at) instanceof CollectorShipCannonBlockEntity cannon) || !cannon.ready()

                    || CollectorShipMechanismDamage.disabled(cannon) || !manual && CollectorShipCannon.isBusy(cannon))return false;

            var pose=flight.ship.pose();var relative=at.subtract(workshop.core());

            var muzzle=pose.toWorld(cannon.localMuzzle(relative));

            var direction=pose.toWorld(cannon.localDirection()).subtract(pose.center()).normalize();

            boolean shot=cannon instanceof CollectorShipHarpoonBlockEntity harpoon

                    ? CollectorShipHarpoon.spawnShot(flight.level,flight.ship.id(),actor.getUUID(),muzzle,direction,harpoon)

                    : CollectorShipCannon.spawnShot(flight.level,flight.ship.id(),actor.getUUID(),muzzle,direction);

            if(!shot)return false;

            cannon.markFired();damage(flight,CollectorGameSettings.cannonCost(flight.level,manual));return true;

        }

        return false;

    }

    private record PartCollision(BlockPos relative,AABB box){}

    private record HullHit(Flight flight,BlockPos relative,Vec3 world,double distance){}

    private static HullHit hullHit(ServerLevel level,Vec3 from,Vec3 to,UUID ignore){

        var registry=SERVERS.get(level.getServer());if(registry==null)return null;

        double closest=from.distanceToSqr(to)+1E-8;HullHit result=null;

        var terrain=level.clip(new net.minecraft.world.level.ClipContext(from,to,net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,net.minecraft.world.phys.shapes.CollisionContext.empty()));

        if(terrain.getType()!=net.minecraft.world.phys.HitResult.Type.MISS)closest=from.distanceToSqr(terrain.getLocation());

        var sweep=new AABB(from,to).inflate(.01);

        for(var flight:registry.values())if(flight.level==level && !flight.ship.id().equals(ignore) && flight.bounds.intersects(sweep)){

            var pose=flight.ship.pose();var a=pose.toLocal(from);var b=pose.toLocal(to);

            for(var part:flight.projectileShapes){var hit=part.box().clip(a,b);if(hit.isEmpty())continue;

                var world=pose.toWorld(hit.get());double distance=from.distanceToSqr(world);

                if(distance<closest){closest=distance;result=new HullHit(flight,part.relative(),world,distance);}}

        }

        return result;

    }

    static Vec3 projectileHit(ServerLevel level,Vec3 from,Vec3 to,UUID ignore,UUID attacker){

        var hit=hullHit(level,from,to,ignore);

        var terrain=level.clip(new net.minecraft.world.level.ClipContext(from,to,net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,net.minecraft.world.phys.shapes.CollisionContext.empty()));

        double nearest=hit==null?from.distanceToSqr(to)+1E-8:hit.distance();

        if(terrain.getType()!=net.minecraft.world.phys.HitResult.Type.MISS)nearest=Math.min(nearest,from.distanceToSqr(terrain.getLocation()));

        var hook=CollectorShipHarpoon.hitAnchor(level,from,to,attacker,nearest);

        if(hook!=null)return hook;

        if(hit==null)return null;

        var target=hit.flight();

        var tile=target.workshop.level().getBlockEntity(target.workshop.pos(hit.relative()));

        if(tile instanceof CollectorShipMechanism)CollectorShipMechanismDamage.disable(tile);

        damage(target,CollectorGameSettings.cannonDamage(level,CollectorShip.weight(level,target.ship.parts().size())));

        return hit.world();

    }

    static CollectorShip.HookHit harpoonHit(ServerLevel level,Vec3 from,Vec3 to,UUID ignore){

        var hit=hullHit(level,from,to,ignore);return hit==null?null:new CollectorShip.HookHit(hit.flight().ship.id(),hit.flight().ship.pose().toLocal(hit.world()),hit.world());

    }

    static CollectorShipPose shipPose(ServerLevel level,UUID id){var flight=flights(level.getServer()).get(id);return flight==null||flight.level!=level?null:flight.ship.pose();}

    static boolean shipActive(ServerLevel level,UUID id){var flight=flights(level.getServer()).get(id);return flight!=null&&flight.level==level&&!flight.wrecked;}

    static CollectorMemoryCoreBlockEntity loadedMemory(MinecraftServer server, UUID id) {

        var registry = SERVERS.get(server);

        var flight = registry == null ? null : registry.get(id);

        return flight == null ? null : flight.workshop.memory();

    }

    static List<CollectorShip.MaintenanceTarget> maintenanceTargets(ServerPlayer player,double radius){

        var result=new ArrayList<CollectorShip.MaintenanceTarget>();var level=player.level();double distance=radius*radius;

        for(var flight:flights(player.level().getServer()).values())if(flight.level==level&&owns(flight,player)&&flight.bounds.inflate(radius).contains(player.position())){

            var parts=new ArrayList<net.minecraft.world.level.block.entity.BlockEntity>();parts.addAll(flight.ladders);parts.addAll(flight.cannons);parts.addAll(flight.views);

            parts.addAll(flight.links);

            var console=flight.workshop.console();

            if(console!=null && player.getUUID().equals(console.owner()))parts.add(console);

            for(var part:parts)if(!part.isRemoved()){

                var point=flight.ship.pose().toWorld(Vec3.atLowerCornerOf(part.getBlockPos().subtract(flight.workshop.core())));

                if(point.distanceToSqr(player.position())<=distance)result.add(new CollectorShip.MaintenanceTarget(part,point));

            }

        }

        var nearby=new ArrayList<net.minecraft.world.level.block.entity.BlockEntity>();var center=player.blockPosition();

        for(int x=(center.getX()-(int)radius)>>4;x<=((center.getX()+(int)radius)>>4);x++)for(int z=(center.getZ()-(int)radius)>>4;z<=((center.getZ()+(int)radius)>>4);z++){

            var chunk=level.getChunkSource().getChunkNow(x,z);if(chunk!=null)nearby.addAll(chunk.getBlockEntities().values());

        }

        var owned=nearby.stream().filter(tile->tile instanceof CollectorMemoryCoreBlockEntity memory

                && player.getUUID().equals(memory.resonance().owner())

                || tile instanceof CollectorShipStationBlockEntity console && console.control() && player.getUUID().equals(console.owner())).toList();

        for(var tile:nearby)if(!tile.isRemoved() && (tile instanceof CollectorShipMechanism || tile instanceof CollectorLinkBlockEntity

                || tile instanceof CollectorShipStationBlockEntity console && console.control())){

            var point=Vec3.atCenterOf(tile.getBlockPos());if(point.distanceToSqr(player.position())>distance)continue;

            boolean own=tile instanceof CollectorLinkBlockEntity link?link.memoryCore()!=null&&player.getUUID().equals(link.memoryCore().resonance().owner())

                    :tile instanceof CollectorShipStationBlockEntity ? owned.contains(tile)

                    :owned.stream().anyMatch(memory->memory.getBlockPos().distSqr(tile.getBlockPos())<=16*16);

            if(own)result.add(new CollectorShip.MaintenanceTarget(tile,point));

        }

        return result;

    }

    /** One shared force pass; the native movement/collision/carry step applies the result once per tick. */

    private static void pullHarpoons(MinecraftServer server){

        var registry=flights(server);var forces=new HashMap<Flight,Vec3>();

        for(var source:registry.values())if(source.powered&&!source.wrecked)for(var cannon:source.cannons)

            if(cannon instanceof CollectorShipHarpoonBlockEntity gun && gun.attached()&&!CollectorShipMechanismDamage.disabled(gun)){

                var target=registry.get(gun.linkedShip());if(target==null||target==source||target.level!=source.level||target.wrecked)continue;

                var start=source.ship.pose().toWorld(gun.localMuzzle(gun.getBlockPos().subtract(source.workshop.core())));

                var end=target.ship.pose().toWorld(gun.anchorLocal());var delta=end.subtract(start);double distance=delta.length();

                if(distance<=gun.ropeLength()+.025||distance<.1)continue;

                var pull=delta.scale(Math.min(.13,(distance-gun.ropeLength())*.08)/distance);

                int a=CollectorShip.weight(source.level,source.ship.parts().size()),b=CollectorShip.weight(target.level,target.ship.parts().size());

                if(a<=b)forces.merge(source,pull.scale(a==b?.5:1),Vec3::add);

                if(b<=a)forces.merge(target,pull.scale(a==b?-.5:-1),Vec3::add);

            }

        for(var flight:registry.values()){

            var goal=forces.getOrDefault(flight,Vec3.ZERO);if(goal.lengthSqr()>.18*.18)goal=goal.normalize().scale(.18);

            flight.tetherVelocity=!flight.wrecked?flight.tetherVelocity.lerp(goal,.22):Vec3.ZERO;

            if(flight.tetherVelocity.lengthSqr()<1E-8)flight.tetherVelocity=Vec3.ZERO;

        }

    }

    static void salvo(ServerPlayer actor,int mask){

        for(var flight:flights(actor.level().getServer()).values())if(flight.pilot==actor && flight.powered && !flight.wrecked){

            for(var cannon:new ArrayList<>(flight.cannons))if((mask&(1<<(cannon.slot()-1)))!=0 && cannon.slot()>0)

                cannon.tryFire(false,actor);

            return;

        }

    }

    private static void fail(Flight flight){

        if(flight.wrecked)return;

        flight.wrecked=true;flight.falling=true;stop(flight);

        var memory=flight.workshop.memory();

        if(memory!=null){com.mdk.cosmetic.platform.ForgeBlockData.of(memory).putBoolean("ShipWrecked",true);com.mdk.cosmetic.platform.ForgeBlockData.of(memory).putBoolean("ShipFalling",true);memory.setChanged();}

        var console=flight.workshop.console();

        if(console!=null)console.wreck(true,true);

        var center=flight.ship.pose().toWorld(new Vec3(0,memory==null ? 0 : 2,0));

        if(memory!=null) {

            var backing=flight.workshop.level();var soulPos=flight.workshop.core().above(2);

            for(var pos:BlockPos.betweenClosed(soulPos.offset(-1,-1,-1),soulPos.offset(1,1,1))){

                var state=backing.getBlockState(pos);

                if(state.is(MDKCosmetic.COLLECTOR_SOUL_STORAGE.get()) || state.is(MDKCosmetic.COLLECTOR_CASING.get()) || state.is(MDKCosmetic.COLLECTOR_LINK.get()))backing.removeBlock(pos,false);

            }

            var soul=MDKCosmetic.COLLECTOR_SOUL_ENTITY.get().create(flight.level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);

            if(soul!=null){soul.snapTo(center.x,center.y+.5,center.z,0,0);flight.level.addFreshEntity(soul);}

        }

        flight.level.explode(null,center.x,center.y,center.z,3,Level.ExplosionInteraction.NONE);

        refreshParts(flight,true);store(flight);

    }

    static boolean soulFailure(CollectorSoulStorageBlockEntity soul){

        if(!(soul.getLevel() instanceof ServerLevel level))return false;

        var workshop=CollectorShipWorkshop.at(level,soul.getBlockPos());var registry=SERVERS.get(level.getServer());

        if(workshop==null || registry==null)return false;

        for(var flight:registry.values())if(flight.workshop==workshop){fail(flight);return true;}

        return false;

    }

    private static boolean fall(Flight flight){

        var before=flight.ship.pose();

        flight.fallVelocity=Math.max(-.7,flight.fallVelocity-.035);

        var next=new CollectorShipPose(before.center().add(0,flight.fallVelocity,0),before.yaw(),before.pitch(),before.roll(),before.heading());

        if(!canTravel(flight,before,next) || CollectorShipWorld.bounds(flight.collisionHull,next).minY<flight.level.getMinY()){

            flight.falling=false;flight.fallVelocity=0;var memory=flight.workshop.memory();

            if(memory!=null){com.mdk.cosmetic.platform.ForgeBlockData.of(memory).putBoolean("ShipFalling",false);memory.setChanged();}

            var console=flight.workshop.console();

            if(console!=null)console.wreck(true,false);

            return false;

        }

        var passengers=riders(flight);flight.ship=flight.ship.withPose(next);flight.bounds=CollectorShipWorld.bounds(flight.collisionHull,next);

        flight.deck=new CollectorShipDeck.Frame(next,flight.deckShapes);carry(flight,passengers,before,next,false);flight.sequence++;

        if(flight.level.getGameTime()%5==0){var keys=flight.ship.parts().keySet().stream().toList();

            if(!keys.isEmpty()){var at=keys.get(flight.level.getRandom().nextInt(keys.size())).subtract(flight.ship.sourceCore());var p=next.toWorld(Vec3.atLowerCornerOf(at));

                flight.level.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION,p.x,p.y,p.z,2,.8,.8,.8,.02);}}

        store(flight);return true;

    }



    // The physical hull and the rendered hull share local coordinates. Riders are supported by the deck.

    private record DeckRider(Entity entity,CollectorShipDeck.Contact contact){}

    private record PoseStamp(long sequence,CollectorShipPose pose){}



    private static List<DeckRider> riders(Flight flight) {

        var frame=flight.deck;

        var result=new ArrayList<DeckRider>();

        for(var entity:flight.level.getEntities((Entity)null,flight.bounds.inflate(.35,2,.35),

                entity -> entity != flight.seat && entity != flight.pilot && !entity.isPassenger() && !entity.isSpectator()

                        && entity.isAlive())){

            var budget=flight.passengers.get(entity.getUUID());

            if(entity instanceof ServerPlayer && (budget==null || !budget.active))continue;

            var contact=frame.support(entity.position(),entity.getBoundingBox(),

                    flight.deckRiders.contains(entity.getUUID()) ? 2.75 : .24);

            if(contact!=null || budget!=null && budget.active)

                result.add(new DeckRider(entity,contact));

        }

        for(var budget:flight.passengers.values())if(budget.active && budget.player!=null

                && budget.player.level()==flight.level && budget.player.isAlive() && !budget.player.isPassenger()

                && flight.level.getGameTime()-budget.received<30

                && nearLadder(flight,budget.player.getBoundingBox(),.12)

                && result.stream().noneMatch(rider->rider.entity()==budget.player))result.add(new DeckRider(budget.player,null));

        flight.deckRiders.clear();

        for(var rider:result)flight.deckRiders.add(rider.entity().getUUID());

        return result;

    }



    private static void carry(Flight flight,List<DeckRider> riders, CollectorShipPose before, CollectorShipPose after, boolean docking) {

        var frame=new CollectorShipDeck.Frame(before,List.of());

        for (var deck : riders) {

            var rider=deck.entity();

            var budget=flight.passengers.get(rider.getUUID());

            var target = budget!=null && budget.active && budget.local!=null ? after.toWorld(budget.local)

                    : frame.carry(deck.contact(),rider.position(),after);

            if (docking && rider instanceof ServerPlayer player)

                player.connection.teleport(target.x,target.y,target.z,player.getYRot(),player.getXRot());

            else {

                rider.setPos(target);

                if(rider instanceof ServerPlayer player){

                    flight.level.getChunkSource().move(player);

                    player.connection.resetPosition();

                }

            }

            rider.resetFallDistance();

        }

    }



    static Iterable<VoxelShape> collision(ServerLevel level, AABB query) {

        var result = new ArrayList<VoxelShape>();

        var registry = SERVERS.get(level.getServer());

        if (registry == null) return result;

        var poseQuery = query;

        for (var flight : registry.values()) {

            if (flight.level != level || !flight.bounds.intersects(poseQuery)) continue;

            result.addAll(flight.deck.collisions(poseQuery));

        }

        return result;

    }



    static List<CollectorShipDeck.Frame> collisionFrames(ServerLevel level,AABB query){

        var registry=SERVERS.get(level.getServer());

        if(registry==null)return List.of();

        var result=new ArrayList<CollectorShipDeck.Frame>();

        for(var flight:registry.values())if(flight.level==level && flight.bounds.intersects(query))result.add(flight.deck);

        return result;

    }



    static boolean supported(Entity actor){

        if(!(actor.level() instanceof ServerLevel level))return false;

        var flights=SERVERS.get(level.getServer());

        if(flights==null)return false;

        for(var flight:flights.values())if(flight.level==level){

            if(nearLadder(flight,actor.getBoundingBox(),.12) || flight.bounds.inflate(.4,2,.4).intersects(actor.getBoundingBox())

                    && flight.deck.support(actor.position(),actor.getBoundingBox())!=null)return true;

        }

        return false;

    }

    private static boolean nearLadder(Flight flight,AABB area,double padding){

        for(var segment:ropeSegments(flight))if(CollectorShipLadder.near(segment,area,padding))return true;

        return false;

    }

    private static List<CollectorShipLadder.Segment> ropeSegments(Flight flight){

        long tick=flight.level.getGameTime();var pose=flight.ship.pose();

        if(flight.ropeTick!=tick || flight.ropePose!=pose){

            flight.ropeTick=tick;flight.ropePose=pose;

            var segments=new ArrayList<CollectorShipLadder.Segment>(flight.ladders.size());

            for(var ladder:flight.ladders){var segment=ladder.segment(flight.ship.id(),pose,ladder.getBlockPos().subtract(flight.workshop.core()),0);

                if(segment!=null && segment.length()>.02)segments.add(segment);}

            flight.ropeSegments=List.copyOf(segments);

        }

        return flight.ropeSegments;

    }

    private static boolean ladderVisible(Flight flight,Vec3 eye){

        for(var segment:ropeSegments(flight))if(segment.bounds().distanceToSqr(eye)<=VIEW_RANGE*VIEW_RANGE)return true;

        return false;

    }

    static List<CollectorShipLadder.Segment> ladderSegments(ServerLevel level,AABB area){

        var registry=SERVERS.get(level.getServer());if(registry==null)return List.of();

        var segments=new ArrayList<CollectorShipLadder.Segment>();

        for(var flight:registry.values())if(flight.level==level)for(var segment:ropeSegments(flight))

            if(segment.bounds().inflate(1).intersects(area))segments.add(segment);

        return segments;

    }



    private static final class PassengerBudget {

        long tick=-1,corrected=-100;

        long epoch=-1,input=-1,received=-100;

        ServerPlayer player;

        Vec3 local, previousFeet, highestFeet;

        boolean active;

        double travelled,allowance,packetAllowance;

        int accepted,corrections,teleports;

    }



    static void worldMovement(ServerPlayer player){

        if(!player.level().getServer().isSameThread())return;

        var registry=SERVERS.get(player.level().getServer());

        if(registry==null)return;

        for(var flight:registry.values()){

            var budget=flight.passengers.get(player.getUUID());

            if(budget!=null)budget.active=false;

            flight.deckRiders.remove(player.getUUID());

        }

    }



    /** Intentional teleports replace the tracking anchor, including when an old acknowledgement is still in flight. */

    static void teleported(ServerPlayer player){

        if(!player.level().getServer().isSameThread())return;

        worldMovement(player);

        var registry=SERVERS.get(player.level().getServer());

        if(registry==null || player.isPassenger())return;

        for(var flight:registry.values()){

            var budget=flight.passengers.get(player.getUUID());

            if(budget!=null)budget.teleports++;

        }

        for(var flight:registry.values())if(flight.level==player.level()

                && (nearLadder(flight,player.getBoundingBox(),.12) || flight.bounds.inflate(.3,2,.3).intersects(player.getBoundingBox())

                && flight.deck.support(player.position(),player.getBoundingBox(),2.75)!=null)){

            ForgePayloads.sendToPlayer(player,new CollectorShip.PassengerTeleport(flight.ship.id(),

                    flight.ship.pose().toLocal(player.position())));

            return;

        }

    }



    static void movePassenger(ServerPlayer player,CollectorShipRiderSync packet){

        var flight=flights(player.level().getServer()).get(packet.ship());

        if(!aboard(flight,player) || player.isPassenger())return;

        var connection=(CollectorShipMovementAccess)player.connection;

        if(connection.collectorShipWaitingForTeleport())return;

        var existing=flight.passengers.get(player.getUUID());

        if((existing==null || !existing.active) && !flight.bounds.inflate(5,5,5).intersects(player.getBoundingBox())

                && !nearLadder(flight,player.getBoundingBox(),.12))return;

        if(Float.isFinite(packet.yaw()) && Float.isFinite(packet.pitch())){

            player.setYRot(Mth.wrapDegrees(packet.yaw()));

            player.setXRot(Math.clamp(packet.pitch(),-90,90));

            player.setYHeadRot(player.getYRot());

        }

        player.resetLastActionTime();

        var incoming=new Vec3(packet.x(),packet.y(),packet.z());

        if(!Double.isFinite(incoming.x) || !Double.isFinite(incoming.y) || !Double.isFinite(incoming.z))return;

        var budget=flight.passengers.computeIfAbsent(player.getUUID(),key->new PassengerBudget());

        if(budget.player!=player){budget.player=player;budget.active=false;budget.epoch=-1;budget.input=-1;budget.local=null;}

        if(packet.epoch()<budget.epoch || packet.input()<=budget.input)return;

        long tick=flight.level.getGameTime();

        var pose=flight.ship.pose();

        Vec3 target=pose.toWorld(incoming);

        Vec3 locomotion=target.subtract(player.position());

        var candidate=player.getBoundingBox().move(locomotion).deflate(.0001);

        var contact=flight.deck.support(target,candidate,budget.active ? 2.75 : .45);

        boolean climbing=nearLadder(flight,candidate,.12);

        boolean entering=!budget.active || packet.epoch()!=budget.epoch;

        if(entering && (contact==null && !climbing || locomotion.lengthSqr()>16))return;

        if(budget.tick!=tick){

            long elapsed=budget.tick<0 ? 1 : Math.clamp(tick-budget.tick,1,10);

            double perTick=Math.max(1.25,player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)*6);

            // A late batch can use unused room from the preceding normal tick, without rolling older credit over again.

            double credit=entering || elapsed!=1 ? 0 : Math.max(0,Math.min(perTick,budget.packetAllowance)-budget.travelled);

            budget.travelled=0;

            budget.packetAllowance=perTick*elapsed;

            budget.allowance=budget.packetAllowance+credit;

            budget.tick=tick;

        }

        double walked=entering ? 0 : incoming.distanceTo(budget.local);

        if(walked>budget.packetAllowance || budget.travelled+walked>budget.allowance || !flight.level.getWorldBorder().isWithinBounds(candidate)

                || !flight.level.hasChunkAt(BlockPos.containing(target))

                || !entering && !passengerPath(flight,player,locomotion,candidate)){

            correctPassenger(flight,player,budget,tick,packet.input());return;

        }

        budget.travelled+=walked;

        if (entering) {

            budget.highestFeet = null;

            budget.previousFeet = null;

        }

        if (budget.highestFeet == null || incoming.y > budget.highestFeet.y) budget.highestFeet = incoming;

        budget.local=incoming;budget.active=true;budget.epoch=packet.epoch();budget.input=packet.input();budget.received=tick;

        budget.accepted++;

        boolean grounded=packet.ground() && flight.deck.support(target,candidate,.3)!=null;

        player.setPos(target);

        player.setOnGroundWithMovement(grounded,player.horizontalCollision,locomotion);

        flight.level.getChunkSource().move(player);

        player.checkMovementStatistics(locomotion.x,locomotion.y,locomotion.z);

        player.setKnownMovement(locomotion);

        if(grounded || climbing)player.resetFallDistance();

        else player.doCheckFallDamage(locomotion.x,locomotion.y,locomotion.z,false);

        if(contact!=null || grounded || climbing)connection.collectorShipSupported();

        player.connection.resetPosition();

    }



    private static boolean passengerPath(Flight flight,ServerPlayer player,Vec3 move,AABB candidate){

        var before=player.getBoundingBox().deflate(.002);

        var resolved=flight.deck.resolve(before,move,player.maxUpStep());

        if(resolved.distanceToSqr(move)>.0064){

            var lift=new Vec3(0,move.y,0);

            var across=new Vec3(move.x,0,move.z);

            boolean stepping=move.y>0 && move.y<=player.maxUpStep()+.02

                    && flight.deck.support(player.position(),before,.08)!=null

                    && !flight.deck.overlaps(candidate)

                    && flight.deck.clearPath(before,lift) && flight.deck.clearPath(before.move(lift),across);

            if(!stepping)return false;

            return terrainPath(flight,player,before,lift) && terrainPath(flight,player,before.move(lift),across);

        }

        return terrainPath(flight,player,before,move);

    }



    private static boolean terrainPath(Flight flight,ServerPlayer player,AABB before,Vec3 move){

        var candidate=before.move(move);

        var sweep=before.minmax(candidate);

        CollectorShipCollision.beginVanilla();

        try{for(var shape:flight.level.getBlockCollisions(player,sweep)){

            for(var obstacle:shape.toAabbs()){

                if(obstacle.intersects(candidate) && !obstacle.intersects(before))return false;

                if(obstacle.maxY<=Math.max(before.minY,candidate.minY)+.002 || obstacle.intersects(before))continue;

                var expanded=new AABB(obstacle.minX-before.getXsize()/2,obstacle.minY-before.getYsize(),

                        obstacle.minZ-before.getZsize()/2,obstacle.maxX+before.getXsize()/2,obstacle.maxY,

                        obstacle.maxZ+before.getZsize()/2).deflate(.002);

                var feet=new Vec3(before.getCenter().x,before.minY,before.getCenter().z);

                if(expanded.clip(feet,feet.add(move)).isPresent())return false;

            }

        }}finally{CollectorShipCollision.endVanilla();}

        return true;

    }



    private static void correctPassenger(Flight flight,ServerPlayer player,PassengerBudget budget,long tick,long input){

        if(tick-budget.corrected<5)return;

        budget.corrected=tick;

        budget.corrections++;

        ForgePayloads.sendToPlayer(player,new CollectorShip.PassengerCorrection(flight.ship.id(),budget.epoch,input,

                flight.ship.pose().toLocal(player.position())));

    }



    private static boolean dock(Flight flight, ServerPlayer player) {

        if (flight.powered) { CollectorShip.say(player,"stop_first"); return false; }

        var old = flight.ship.pose();

        refreshParts(flight,true);

        var rotation = Rotation.values()[Math.floorMod(Math.round(old.yaw()/90),4)];

        var position = BlockPos.containing(old.center());

        if (!CollectorShipWorld.restore(flight.level, flight.ship.parts(),flight.ship.air(),flight.ship.sourceCore(),position,rotation,player)) {

            CollectorShip.say(player,"dock_blocked");

            return false;

        }

        var riders = new ArrayList<>(riders(flight));

        if(riders.stream().noneMatch(rider->rider.entity()==player)){

            var frame=new CollectorShipDeck.Frame(old,flight.deckShapes);

            var contact=frame.support(player.position(),player.getBoundingBox());

            if(contact!=null)riders.add(new DeckRider(player,contact));

        }

        var snapped = new CollectorShipPose(Vec3.atCenterOf(position),Math.round(old.yaw()/90)*90,0,0,old.heading());

        var dim = flight.level.dimension();

        var front = rotation.rotate(flight.ship.front());

        CollectorShipData.get(player.level().getServer()).remember(flight.ship.id(),new CollectorShipData.Ship(dim,position,front,flight.ship.owner()));

        if(!flight.workshop.clearAndClose()){

            var installed=flight.ship.parts().keySet().stream().map(at->CollectorShipWorld.transform(at,flight.ship.sourceCore(),

                    position.subtract(flight.ship.sourceCore()),rotation)).toList();

            CollectorShipWorld.removeAssembly(flight.level,installed);

            CollectorShip.say(player,"dock_blocked");

            return false;

        }

        if(flight.level.getBlockEntity(position) instanceof CollectorMemoryCoreBlockEntity restored){

            com.mdk.cosmetic.platform.ForgeBlockData.of(restored).remove("ShipWrecked");com.mdk.cosmetic.platform.ForgeBlockData.of(restored).remove("ShipFalling");restored.setChanged();

        }

        if(flight.wrecked && flight.level.getBlockEntity(position) instanceof CollectorShipStationBlockEntity console) {

            console.wreck(false,false);

            console.stress(0);

        }

        flights(player.level().getServer()).remove(flight.ship.id());

        CollectorAirshipData.get(player.level().getServer()).remove(flight.ship.id());

        for (var watcher : flight.watchers) ForgePayloads.sendToPlayer(watcher,new CollectorShip.AirRemove(flight.ship.id()));

        carry(flight,riders,old,snapped,true);

        ForgePayloads.sendToPlayer(player,new CollectorShip.AirExit());

        CollectorShip.say(player,"docked");

        return true;

    }



    static TeleportTransition respawn(ServerPlayer player, UUID id) {

        var flight = flights(player.level().getServer()).get(id);

        if (flight == null || !mayControl(flight,player)) return null;

        var pose = flight.ship.pose();

        flight.level.getChunkAt(BlockPos.containing(pose.center()));

        var frame=new CollectorShipDeck.Frame(pose,flight.deckShapes);

        if(flight.workshop.console()!=null) {

            for(var point:CollectorShip.consoleSpawnPoints(BlockPos.ZERO,flight.ship.front())) {

                var feet=pose.toWorld(Vec3.atLowerCornerOf(point).add(0,-.5,0));

                var body=new AABB(feet.x-.3,feet.y,feet.z-.3,feet.x+.3,feet.y+1.8,feet.z+.3);

                var support=frame.support(feet,body,.35);

                if(support==null)continue;

                var at=new Vec3(feet.x,support.surfaceY()+.025,feet.z);

                if(!flight.level.noCollision(body.move(at.subtract(feet)).deflate(.005)))continue;

                return new TeleportTransition(flight.level,at,Vec3.ZERO,Mth.wrapDegrees(pose.heading()+pose.yaw()+180),0,

                        TeleportTransition.DO_NOTHING);

            }

        }

        var forward=flight.ship.front().getUnitVec3();

        var side=flight.ship.front().getClockWise().getUnitVec3();

        for(double height:new double[]{.5,-.5})for(double distance=2;distance<=5;distance+=.5)

            for(int index=0;index<=12;index++){

                double across=(index+1)/2*.5*(index%2==0 ? 1 : -1);

                var feet=pose.toWorld(forward.scale(distance).add(side.scale(across)).add(0,height,0));

                var body=new AABB(feet.x-.3,feet.y,feet.z-.3,feet.x+.3,feet.y+1.8,feet.z+.3);

                var support=frame.support(feet,body,.35);

                if(support==null)continue;

                var at=new Vec3(feet.x,support.surfaceY()+.025,feet.z);

                body=body.move(at.subtract(feet)).deflate(.005);

                if(!flight.level.noCollision(body))continue;

                return new TeleportTransition(flight.level,at,Vec3.ZERO,

                        Mth.wrapDegrees(pose.heading()+pose.yaw()+180),0,TeleportTransition.DO_NOTHING);

            }

        return null;

    }



    private static long fuel(Flight flight) {

        long stored=CollectorShip.fuel(fuelMemory(flight));

        var console=flight.workshop.console();

        return stored+(console==null ? 0 : Math.min(Long.MAX_VALUE-stored,console.fuel()));

    }



    private static CollectorMemoryCoreBlockEntity fuelMemory(Flight flight) {

        var memory=flight.workshop.memory();

        var console=flight.workshop.console();

        return memory!=null ? memory : console==null ? null : console.remoteMemory();

    }



    private record FuelDebit(CollectorMemoryCoreBlockEntity external,int amount) {

        void refund(){

            if(external!=null && amount>0)external.deposit(new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),amount));

        }

    }



    private static boolean pay(Flight flight) { return charge(flight)!=null; }



    private static FuelDebit charge(Flight flight) {

        int cost = CollectorShip.cost(flight.ship.cargo());

        var console=flight.workshop.console();

        int local=console==null ? 0 : (int)Math.min(cost,console.fuel());

        cost-=local;

        var memory=fuelMemory(flight);

        if(cost>0 && memory==null)return null;

        var debit=new LinkedHashMap<Integer,Integer>();

        int stored=cost;

        for(int slot=0;cost>0 && slot<memory.types();slot++)if(memory.view(slot).is(MDKCosmetic.POWER_ESSENCE.get())){

            int amount=(int)Math.min(memory.countAt(slot),cost);

            if(amount>0){debit.put(slot,amount);cost-=amount;}

        }

        if(cost!=0 || stored>0 && !memory.craftStored(debit,List.of()))return null;

        if(console!=null)console.charge(local);

        return new FuelDebit(console==null ? null : memory,stored);

    }



    private static void refuel(Flight flight, ServerPlayer player) {

        if(CollectorShip.refuel(player,fuelMemory(flight),flight.workshop.console())) {

            refreshParts(flight);

            store(flight);

        }

    }



}

