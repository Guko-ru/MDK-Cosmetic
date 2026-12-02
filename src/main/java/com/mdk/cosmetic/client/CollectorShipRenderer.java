package com.mdk.cosmetic.client;
import java.util.Comparator;
import com.mdk.cosmetic.CollectorShip;
import com.mdk.cosmetic.CollectorShipCrew;
import com.mdk.cosmetic.CollectorShipFootsteps;
import com.mdk.cosmetic.CollectorShipTransfer;
import com.mdk.cosmetic.CollectorShipPose;
import com.mdk.cosmetic.CollectorShipDeck;
import com.mdk.cosmetic.CollectorShipSeat;
import com.mdk.cosmetic.CollectorShipTimeline;
import com.mdk.cosmetic.CollectorShipRiderSync;
import com.mdk.cosmetic.CollectorShipLadder;
import com.mdk.cosmetic.CollectorShipLadderBlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.buffers.GpuBuffer;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mdk.cosmetic.mixin.client.ShipRenderTypeAccess;
import com.mdk.cosmetic.mixin.client.ShipRenderStateAccess;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import org.joml.Vector4f;
import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.model.data.ModelData;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.slf4j.LoggerFactory;
/** Renders the in-flight copy of a ship without changing any client world blocks. */
public final class CollectorShipRenderer {
    private static final org.slf4j.Logger LOGGER = LoggerFactory.getLogger(CollectorShipRenderer.class);
    private static final Vec3 HALF_BLOCK = new Vec3(.5, .5, .5);
    private static final Map<UUID, Ship> SHIPS = new LinkedHashMap<>();
    private static final Int2ObjectOpenHashMap<CrewMember> CREW = new Int2ObjectOpenHashMap<>();
    private static ClientLevel currentLevel;
    private record Transfer(UUID batch,long started,ArrayList<byte[]> pages){}
    private static final Map<UUID,Transfer> TRANSFERS=new LinkedHashMap<>();
    private static final Map<UUID,Long> RESYNC=new LinkedHashMap<>();
    private static long renderFrameMillis=-1;
    private static float renderPartial=1;
    private static Rider rider;
    private static long nextEpoch,nextInput;
    private static final Map<UUID,double[]> IMPACTS=new LinkedHashMap<>();
    public static void impact(UUID ship,float strength){if(strength>0)IMPACTS.put(ship,new double[]{Util.getMillis(),Math.min(strength,2)});}
    public static Vec3 impactOffset(Entity actor){
        if(actor==null || actor!=Minecraft.getInstance().player)return Vec3.ZERO;
        UUID id=actor.getVehicle() instanceof CollectorShipSeat seat ? seat.ship() : rider==null ? null : rider.ship;
        var impact=id==null ? null : IMPACTS.get(id);if(impact==null)return Vec3.ZERO;
        double elapsed=Util.getMillis()-impact[0];if(elapsed>550){IMPACTS.remove(id);return Vec3.ZERO;}
        double size=.055*impact[1]*(1-elapsed/550);
        return new Vec3(Math.sin(elapsed*.071)*size,Math.cos(elapsed*.097)*size*.6,Math.sin(elapsed*.083)*size);
    }
    private record Prediction(long input,Vec3 local){}
    private record CrewMember(Ship ship, CollectorShipFootsteps feet) {
        Vec3 movement(long now) { return feet.movement(ship.crewTick,now); }
    }
    private static final java.lang.reflect.Method CULLING_TIMEOUT = findCullingTimeout();
    private static java.lang.reflect.Method findCullingTimeout() {
        try { return Class.forName("dev.tr7zw.entityculling.access.Cullable").getMethod("setTimeout"); }
        catch (ClassNotFoundException | NoSuchMethodException | LinkageError unavailable) { return null; }
    }
    private static void keepCrewVisible(Entity actor) {
        // EntityCulling's deferred terrain test lacks ship geometry and uses a cached world position.
        if (CULLING_TIMEOUT == null || !CULLING_TIMEOUT.getDeclaringClass().isInstance(actor)) return;
        try { CULLING_TIMEOUT.invoke(actor); }
        catch (ReflectiveOperationException unavailable) { LOGGER.debug("Cannot update crew visibility", unavailable); }
    }
    private static final class Rider {
        final UUID ship;
        final long epoch=++nextEpoch;
        final java.util.ArrayDeque<Prediction> predictions=new java.util.ArrayDeque<>();
        Vec3 previous,local,world;
        boolean airborne;
        Rider(UUID ship,Vec3 local,Vec3 world){this.ship=ship;this.previous=this.local=local;this.world=world;}
    }
    public record DeckHit(UUID id, BlockPos relative, Vec3 hit, Direction face, Vec3 localHit) {}
    public record Stamp(UUID id,long sequence){}
    public record VisualStats(UUID id,int parts,int layers,int vertices,int meshBuilds,long frames,
            double lastBakeMs,double meanDrawMs,double maxDrawMs){}
    private static Ship rendering;
    private CollectorShipRenderer() {}
    private static ClientLevel level() {
        var actual = Minecraft.getInstance().level;
        if (actual != currentLevel) {
            SHIPS.values().forEach(Ship::close);
            SHIPS.clear();CREW.clear();TRANSFERS.clear();RESYNC.clear();
            rider=null;
            currentLevel = actual;
        }
        return actual;
    }
    public static void receivePage(CollectorShipTransfer.Page page){
        var level=level();if(level==null)return;
        var id=page.ship();
        var pending=TRANSFERS.get(id);
        if(page.index()==0){
            pending=new Transfer(page.batch(),level.getGameTime(),new ArrayList<>());
            TRANSFERS.put(id,pending);
        }
        if(pending==null || !pending.batch().equals(page.batch()) || pending.pages().size()!=page.index()){
            TRANSFERS.remove(id);requestFull(id);return;
        }
        pending.pages().add(page.bytes());
        if(!page.last())return;
        TRANSFERS.remove(id);
        try{
            var parts=CollectorShipTransfer.decode(pending.pages());
            if(page.full()){
                receiveHull(new CollectorShip.Airframe(id,parts,page.pose(),page.sequence(),page.tick()));
                RESYNC.remove(id);
            }else if(SHIPS.containsKey(id))receiveParts(new CollectorShip.AirParts(id,parts));
            else requestFull(id);
        }catch(io.netty.handler.codec.DecoderException | IndexOutOfBoundsException damaged){
            LOGGER.warn("Incomplete ship visual transfer {}",id,damaged);
            requestFull(id);
        }
    }
    private static void requestFull(UUID id){
        long now=currentLevel.getGameTime();
        if(now<RESYNC.getOrDefault(id,Long.MIN_VALUE))return;
        RESYNC.put(id,now+40);net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorShipTransfer.Request(id));
    }
    public static void receiveHull(CollectorShip.Airframe packet) {
        var level = level();
        if (level == null || packet.parts().isEmpty()) return;
        var previous=SHIPS.put(packet.id(),new Ship(level,packet));
        if(previous!=null){discardCrew(previous);previous.close();}
    }
    public static void receiveMotion(CollectorShip.AirPose packet) {
        level();
        var ship = SHIPS.get(packet.id());
        if(ship==null){if(currentLevel!=null&&!TRANSFERS.containsKey(packet.id()))requestFull(packet.id());return;}
        ship.receive(packet.pose(),packet.sequence(),packet.serverTick());
    }
    public static void receiveCrew(CollectorShipCrew packet) {
        if (level() == null) return;
        var ship = SHIPS.get(packet.ship());
        if (ship == null) return;
        long now = Util.getMillis();
        var next = new LinkedHashMap<Integer,CollectorShipFootsteps>();
        for (var passenger : packet.passengers()) {
            int id = passenger.entityId();
            var feet = ship.crew.get(id);
            if (feet == null) feet = new CollectorShipFootsteps();
            Vec3 current = passenger.feet();
            if (passenger.intermediate() != null)
                feet.accept(packet.serverTick()-1,now,passenger.intermediate(),false);
            feet.accept(packet.serverTick(),now,current,deckSupportsFeet(ship,current));
            next.put(id, feet);
            CREW.put(id, new CrewMember(ship, feet));
        }
        for (int id : ship.crew.keySet()) if (!next.containsKey(id)) discardCrew(ship, id);
        ship.crew = next;
    }
    private static boolean deckSupportsFeet(Ship ship, Vec3 feet) {
        var world = ship.physics.toWorld(feet);
        var stance = new AABB(world.x - .3, world.y + .001, world.z - .3, world.x + .3, world.y + 1.65, world.z + .3);
        return ship.deck.support(world, stance, .10) != null;
    }
    private static void discardCrew(Ship ship, int id) {
        var member = CREW.get(id);
        if (member != null && member.ship() == ship) CREW.remove(id);
    }
    private static void discardCrew(Ship ship) {
        for (int id : ship.crew.keySet()) discardCrew(ship, id);
    }
    /** Visual state deltas never reset the pose interpolation or the passenger's movement frame. */
    public static void receiveParts(CollectorShip.AirParts packet){
        level();
        var ship=SHIPS.get(packet.id());
        if(ship!=null)ship.updateParts(packet.parts());
    }
    /** CPU submission timings for the in-game regression probe, gathered without per-frame allocations. */
    public static List<VisualStats> visualStats(){
        level();
        var result=new ArrayList<VisualStats>();
        for(var entry:SHIPS.entrySet()){
            var ship=entry.getValue();
            int vertices=0;
            for(var mesh:ship.meshes.values())vertices+=mesh.vertexCount;
            result.add(new VisualStats(entry.getKey(),ship.parts.size(),ship.meshes.size(),vertices,ship.meshBuilds,
                    ship.drawFrames,ship.lastBakeNanos/1_000_000D,
                    ship.drawFrames==0?0:ship.drawNanos/(ship.drawFrames*1_000_000D),ship.maxDrawNanos/1_000_000D));
        }
        return result;
    }
    public static void resetVisualStats(){
        for(var ship:SHIPS.values())ship.drawFrames=ship.drawNanos=ship.maxDrawNanos=0;
    }
    public static CollectorShipPose renderPose(UUID id) {
        level();
        var ship = SHIPS.get(id);
        return ship == null ? null : ship.interpolated(frameMillis());
    }
    /** Read-only hull envelope in the same core-centred coordinates as CollectorShipPose. */
    public static AABB localBounds(UUID id){
        level();var ship=SHIPS.get(id);return ship==null?null:ship.localBounds.move(-.5,-.5,-.5);
    }
    public static void beginRenderFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event){
        // Secondary camera passes (for example shader shadows) share the display frame.
        renderFrameMillis=Util.getMillis();
        renderPartial=net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }
    private static long frameMillis(){return renderFrameMillis<0 ? Util.getMillis() : renderFrameMillis;}
    public static CollectorShipPose authoritativePose(UUID id){
        level();var ship=SHIPS.get(id);return ship==null ? null : ship.latest;
    }
    public static CollectorShipPose physicsPose(UUID id){
        level();var ship=SHIPS.get(id);return ship==null ? null : ship.physics;
    }
    public static com.mdk.cosmetic.CollectorShipCannonBlockEntity cannon(UUID shipId,UUID identity){
        level();var ship=SHIPS.get(shipId);if(ship==null)return null;
        for(var part:ship.parts.values())if(part.entity instanceof com.mdk.cosmetic.CollectorShipCannonBlockEntity cannon&&cannon.identity().equals(identity))return cannon;
        return null;
    }
    /** The active lens is addressed by its hull cell on every frame; only F5 needs the sorted list. */
    public static com.mdk.cosmetic.CollectorShipViewBlockEntity observer(UUID id,BlockPos relative){
        level();
        var ship=SHIPS.get(id);
        var part=ship==null?null:ship.parts.get(relative);
        return part!=null && part.entity instanceof com.mdk.cosmetic.CollectorShipViewBlockEntity view?view:null;
    }
    public static List<com.mdk.cosmetic.CollectorShipView.CameraPoint> viewPoints(UUID id){
        level();var ship=SHIPS.get(id);if(ship==null)return List.of();var pose=ship.interpolated(frameMillis());
        return ship.parts.values().stream().filter(part->part.entity instanceof com.mdk.cosmetic.CollectorShipViewBlockEntity)
                .sorted(Comparator.comparingLong((Part part)->((com.mdk.cosmetic.CollectorShipViewBlockEntity)part.entity).createdOrder())
                        .thenComparing(part->((com.mdk.cosmetic.CollectorShipViewBlockEntity)part.entity).identity().toString()))
                .map(part->{var view=(com.mdk.cosmetic.CollectorShipViewBlockEntity)part.entity;
                    return new com.mdk.cosmetic.CollectorShipView.CameraPoint(view.identity(),part.relative,pose.toWorld(view.cameraLocal(part.relative)),view.facing().toYRot()+pose.yaw(),view.active());}).toList();
    }
    public static void correctPassenger(CollectorShip.PassengerCorrection packet){
        var player=Minecraft.getInstance().player;
        if(player==null || rider==null || player.isPassenger() || !rider.ship.equals(packet.id()) || rider.epoch!=packet.epoch())return;
        var ship=SHIPS.get(packet.id());
        if(ship==null)return;
        Prediction acknowledged=null;
        for(var prediction:rider.predictions)if(prediction.input()==packet.input()){acknowledged=prediction;break;}
        if(acknowledged==null)return;
        Vec3 error=packet.localFeet().subtract(acknowledged.local());
        var destination=ship.physics.toWorld(rider.local.add(error));
        var shift=destination.subtract(player.position());
        player.setPos(destination);
        player.xOld+=shift.x;player.yOld+=shift.y;player.zOld+=shift.z;
        player.xo+=shift.x;player.yo+=shift.y;player.zo+=shift.z;
        rider.local=rider.local.add(error);rider.previous=rider.previous.add(error);rider.world=destination;
        while(!rider.predictions.isEmpty() && rider.predictions.getFirst().input()<=packet.input())rider.predictions.removeFirst();
    }
    public static void teleportPassenger(CollectorShip.PassengerTeleport packet){
        var player=Minecraft.getInstance().player;
        level();var ship=SHIPS.get(packet.id());
        if(player==null || ship==null || player.isPassenger())return;
        var position=ship.physics.toWorld(packet.localFeet());
        player.setPos(position);
        player.xo=player.xOld=position.x;player.yo=player.yOld=position.y;player.zo=player.zOld=position.z;
        player.setDeltaMovement(Vec3.ZERO);player.resetFallDistance();
        rider=new Rider(packet.id(),packet.localFeet(),position);
        ship.carrying=true;
    }
    public static BlockEntity renderedEntity(BlockPos position){
        if(rendering==null)return null;
        var part=rendering.parts.get(position);
        return part==null ? null : part.entity;
    }
    static void nearbyMysteryAnchors(UUID id,BlockPos center,int range,java.util.function.BiConsumer<BlockPos,com.mdk.cosmetic.MysteryBlocks.Skin> visitor){
        var ship=SHIPS.get(id);
        if(ship==null)return;
        int side=2*range+1;
        if(ship.parts.size()>side*side*side) {
            for(var cursor:BlockPos.betweenClosed(center.offset(-range,-range,-range),center.offset(range,range,range))) {
                var part=ship.parts.get(cursor);
                if(part!=null && part.entity instanceof com.mdk.cosmetic.MysteryBlocks.Skin skin)visitor.accept(part.relative,skin);
            }
            return;
        }
        for(var part:ship.parts.values()){
            if(MysteryAttachmentPreview.nearby(part.relative,center,range) && part.entity instanceof com.mdk.cosmetic.MysteryBlocks.Skin skin)
                visitor.accept(part.relative,skin);
        }
    }
    public static boolean renderingShip(){return rendering!=null;}
    public static void faceHelm(UUID id,BlockPos relative){
        var player=Minecraft.getInstance().player;
        var ship=SHIPS.get(id);
        if(player==null || ship==null)return;
        var part=ship.parts.get(relative);
        if(part==null || !part.state.hasProperty(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING))return;
        float yaw=part.state.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING).getOpposite().toYRot()+ship.physics.yaw();
        player.setYRot(yaw);player.yRotO=yaw;player.setXRot(25);player.xRotO=25;
    }
    /** Native gait animation must measure footsteps against the deck, rather than the carrier's travel. */
    /** Actual feet on the collision clock. Jump height is a displacement, independent of packet spacing. */
    public static double crewLocalHeight(Entity actor) {
        if (actor == null || level() == null || actor.isPassenger()) return Double.NaN;
        if (actor instanceof RemotePlayer) {
            var member = CREW.get(actor.getId());
            return member == null ? Double.NaN : member.feet().at(member.ship().crewTick).y;
        }
        if (actor == Minecraft.getInstance().player && rider != null) {
            var ship = SHIPS.get(rider.ship);
            return ship == null ? Double.NaN : ship.physics.toLocal(actor.position()).y;
        }
        return Double.NaN;
    }
    public static Vec3 relativeMovement(Entity actor){
        return relativeMovement(actor, false);
    }
    public static Vec3 relativeMovementInWorld(Entity actor){
        return relativeMovement(actor, true);
    }
    public static boolean groundedForAnimation(Entity actor) {
        if (actor instanceof RemotePlayer && actor.level() == currentLevel) {
            var member = CREW.get(actor.getId());
            if (member != null) return member.feet().grounded(member.ship().crewTick);
        }
        return actor.onGround();
    }
    private static Vec3 relativeMovement(Entity actor, boolean worldHeading){
        if(actor==null || level()==null)return null;
        if(actor.getVehicle() instanceof CollectorShipSeat)return Vec3.ZERO;
        if(actor==Minecraft.getInstance().player && rider!=null){
            var ship=SHIPS.get(rider.ship);
            return ship==null ? null : alignedMovement(ship, ship.physics.toLocal(actor.position()).subtract(rider.previous), worldHeading);
        }
        if (actor instanceof RemotePlayer) {
            var member = CREW.get(actor.getId());
            return member == null ? null : alignedMovement(member.ship(), member.movement(Util.getMillis()), worldHeading);
        }
        for(var ship:SHIPS.values())if(nearLadder(ship,actor.getBoundingBox(),.12) || ship.worldBounds.inflate(.4,1,.4).intersects(actor.getBoundingBox())
                && ship.deck.support(actor.position(),actor.getBoundingBox(),2.75)!=null)
            return alignedMovement(ship, ship.physics.toLocal(actor.position())
                    .subtract(ship.previousPhysics.toLocal(new Vec3(actor.xo,actor.yo,actor.zo))), worldHeading);
        return null;
    }
    private static Vec3 alignedMovement(Ship ship, Vec3 movement, boolean worldHeading) {
        if (!worldHeading) return movement;
        var world = ship.physics.toWorld(movement).subtract(ship.physics.center());
        return new Vec3(world.x, movement.y, world.z);
    }
    public static BlockState blockState(BlockPos position,Level fallback){
        return rendering==null ? fallback.getBlockState(position) : rendering.view.getBlockState(position);
    }
    public static BlockEntity blockEntity(BlockPos position,Level fallback){
        return rendering==null ? fallback.getBlockEntity(position) : rendering.view.getBlockEntity(position);
    }
    public static Vec3 worldPosition(BlockPos position){
        return rendering==null ? Vec3.atCenterOf(position) : rendering.view.frame.world(Vec3.atCenterOf(position));
    }
    public static Stamp stamp(Entity actor){
        if(actor==null || actor!=Minecraft.getInstance().player || actor.isPassenger() || actor.isSpectator() || rider==null)return null;
        level();
        var ship=SHIPS.get(rider.ship);
        return ship==null ? null : new Stamp(rider.ship,ship.sequence);
    }
    public static Vec3 cameraOffset(Entity actor,float partial){
        if(actor==null)return null;
        var interpolated=actor.getPosition(partial);
        if(actor.getVehicle() instanceof com.mdk.cosmetic.CollectorCannonOperatorSeat seat && seat.ship()!=null){
            var pose=renderPose(seat.ship());return pose==null?null:pose.toWorld(seat.local(partial)).subtract(interpolated);
        }
        if(actor.getVehicle() instanceof CollectorShipSeat seat && seat.ship()!=null){
            var pose=renderPose(seat.ship());
            return pose==null ? null : pose.toWorld(seat.local()).subtract(interpolated);
        }
        if (actor instanceof RemotePlayer) {
            var member = CREW.get(actor.getId());
            if (member == null) return null;
            long frame = frameMillis();
            return member.ship().interpolated(frame).toWorld(member.feet().at(member.ship().renderCrewTick())).subtract(interpolated);
        }
        if(actor!=Minecraft.getInstance().player || rider==null)return null;
        var ship=SHIPS.get(rider.ship);
        if(ship==null)return null;
        var render=ship.interpolated(frameMillis());
        return render.toWorld(rider.previous.lerp(rider.local,partial)).subtract(interpolated);
    }
    /** Advance the collision frame once before native player movement, never on packet arrival. */
    public static void beginPlayerTick() {
        var player = Minecraft.getInstance().player;
        if(level()==null)return;
        if(player==null || !player.isAlive() || player.isPassenger() || player.isSpectator())rider=null;
        if(rider!=null && player.position().distanceToSqr(rider.world)>1E-5)rider=null;
        if(rider==null && player!=null && player.isAlive() && !player.isPassenger() && !player.isSpectator())acquire(player);
        if(rider!=null)rider.previous=rider.local;
        long now=Util.getMillis();
        for(var ship:SHIPS.values()){
            ship.previousPhysics=ship.physics;
            ship.physics=ship.timeline.sample(now);
            ship.previousCrewTick=ship.crewTick;
            ship.crewTick=ship.timeline.sampledServerTick();
            if(ship.physics.equals(ship.previousPhysics))continue;
            ship.authoritativeFrame=new Frame(ship.physics);
            ship.worldBounds=ship.authoritativeFrame.bounds(ship.localBounds);
            ship.deck=new CollectorShipDeck.Frame(ship.physics,ship.obstacles);
        }
        if(rider!=null){
            var ship=SHIPS.get(rider.ship);
            if(ship==null){rider=null;return;}
            var target=ship.physics.toWorld(rider.local);
            player.setPos(target);
            rider.world=target;
        }
    }
    private static void acquire(net.minecraft.client.player.LocalPlayer player){
        for(var entry:SHIPS.entrySet()){
            var ship=entry.getValue();
            if(nearLadder(ship,player.getBoundingBox(),.12) || ship.worldBounds.inflate(.4,.6,.4).intersects(player.getBoundingBox())
                    && ship.deck.support(player.position(),player.getBoundingBox(),.3)!=null){
                rider=new Rider(entry.getKey(),ship.physics.toLocal(player.position()),player.position());
                rider.previous=ship.previousPhysics.toLocal(new Vec3(player.xo,player.yo,player.zo));
                ship.carrying=true;
                return;
            }
        }
    }
    public static void endPlayerTick(){
        var player=Minecraft.getInstance().player;
        if(player==null || player.isPassenger() || player.isSpectator() || !player.isAlive()){rider=null;return;}
        if(rider!=null){
            var ship=SHIPS.get(rider.ship);
            if(ship==null || ship.deck.support(player.position(),player.getBoundingBox(),2.75)==null && !nearLadder(ship,player.getBoundingBox(),.12)){
                if(ship!=null)ship.carrying=false;
                rider=null;
            }else{
                rider.local=ship.physics.toLocal(player.position());
                rider.world=player.position();
                rider.airborne=!player.onGround();
            }
        }
        if(rider==null)acquire(player);
    }
    /** Called after native sendPosition has updated its own sprint and last-sent bookkeeping. */
    public static void sendPlayerMovement(){
        endPlayerTick();
        var player=Minecraft.getInstance().player;
        if(rider==null || player==null)return;
        var ship=SHIPS.get(rider.ship);
        long input=++nextInput;
        rider.predictions.addLast(new Prediction(input,rider.local));
        while(rider.predictions.size()>100)rider.predictions.removeFirst();
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorShipRiderSync(rider.ship,rider.epoch,input,ship.sequence,
                rider.local.x,rider.local.y,rider.local.z,player.getYRot(),player.getXRot(),player.onGround()));
    }
    public static void remove(UUID id) {
        level();
        TRANSFERS.remove(id);RESYNC.remove(id);
        var ship=SHIPS.remove(id);
        if(ship!=null){discardCrew(ship);ship.close();}
        if(rider!=null && rider.ship.equals(id))rider=null;
    }
    public static void clear() {
        SHIPS.values().forEach(Ship::close);
        SHIPS.clear();CREW.clear();TRANSFERS.clear();RESYNC.clear();
        currentLevel = null;
        rider=null;
    }
    public static void tick(){
        if(level()==null)return;
        long now = Util.getMillis();
        for (var entry : CREW.int2ObjectEntrySet()) {
            if (currentLevel.getEntity(entry.getIntKey()) instanceof RemotePlayer player) {
                var member = entry.getValue();
                if (!player.isPassenger()) player.setPos(member.ship().physics.toWorld(member.feet().at(member.ship().crewTick)));
                // Remote players can skip the vanilla walk calculation. Project the crew's
                // server-synchronized footsteps into their animation after native entity ticks.
                var movement=player.isPassenger() ? Vec3.ZERO : member.movement(now);
                player.walkAnimation.update(CollectorShipPlayerAnimation.walkTarget(movement,false),.4F,1F);
                keepCrewVisible(player);
            }
        }
        TRANSFERS.entrySet().removeIf(entry->{
            if(currentLevel.getGameTime()-entry.getValue().started()<200)return false;
            requestFull(entry.getKey());return true;
        });
        for(var ship:SHIPS.values())for(var part:ship.tickingParts.values()){
            if(part.entity instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest)
                net.minecraft.world.level.block.entity.ChestBlockEntity.lidAnimateTick(currentLevel,chest.getBlockPos(),part.state,chest);
            else if(part.entity instanceof com.mdk.cosmetic.CollectorLinkBlockEntity link)
                com.mdk.cosmetic.CollectorLinkBlockEntity.clientTick(link);
            else if(part.entity instanceof com.mdk.cosmetic.CollectorShipStationBlockEntity station)station.clientTick();
            else if(part.entity instanceof com.mdk.cosmetic.CollectorSpawnerBlockEntity spawner)spawner.tickVisual();
            else if(part.entity instanceof CollectorShipLadderBlockEntity ladder)ladder.clientTick();
        }
    }
    public static void render(RenderLevelStageEvent.AfterOpaqueFeatures event) {
        if (level() == null || SHIPS.isEmpty()) return;
        var mc = Minecraft.getInstance();
        var camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().position();
        var poses = event.getPoseStack();
        if (poses == null) return;
        var buffers = mc.renderBuffers().bufferSource();
        long now = frameMillis();
        float partial = net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        boolean drawn = false;
        for (var ship : SHIPS.values()) {
            var pose = ship.interpolated(now);
            var frame = new Frame(pose);
            var visibleBounds=frame.bounds(ship.localBounds);
            for(var entry:ship.ladders.entrySet()){
                var segment=entry.getValue().segment(null,pose,entry.getKey(),partial);
                if(segment!=null)visibleBounds=visibleBounds.minmax(segment.bounds());
            }
            if (event.getLevelRenderState().cameraRenderState.cullFrustum != null && !event.getLevelRenderState().cameraRenderState.cullFrustum.isVisible(visibleBounds)) continue;
            ship.view.beginFrame(frame);
            ship.render(mc, poses, camera, net.minecraft.client.Minecraft.getInstance().gameRenderer.getSubmitNodeStorage(), event.getLevelRenderState().cameraRenderState, pose, partial,
                    new Matrix4f(event.getModelViewMatrix()), event.getLevelRenderState().cameraRenderState.projectionMatrix);
            drawn = true;
        }
        if (drawn) buffers.endBatch();
    }
    /** Vanilla movement expects world-axis boxes. Every rotated component contributes its closest containing box. */
    public static Iterable<VoxelShape> collision(AABB bounds) {
        if (level() == null || SHIPS.isEmpty()) return List.of();
        var result = new ArrayList<VoxelShape>();
        for (var ship : SHIPS.values()) {
            if (!ship.worldBounds.intersects(bounds)) continue;
            result.addAll(ship.deck.collisions(bounds));
        }
        return result;
    }
    public static List<CollectorShipDeck.Frame> collisionFrames(AABB bounds){
        if(level()==null)return List.of();
        var result=new ArrayList<CollectorShipDeck.Frame>();
        for(var ship:SHIPS.values())if(ship.worldBounds.intersects(bounds))result.add(ship.deck);
        return result;
    }
    private static boolean nearLadder(Ship ship,AABB area,double padding){
        for(var segment:ship.ropeSegments())if(CollectorShipLadder.near(segment,area,padding))return true;
        return false;
    }
    public static List<CollectorShipLadder.Segment> ladderSegments(AABB area){
        if(level()==null)return List.of();
        var result=new ArrayList<CollectorShipLadder.Segment>();
        for(var ship:SHIPS.values())for(var segment:ship.ropeSegments())if(segment.bounds().inflate(1).intersects(area))result.add(segment);
        return result;
    }
    /** Clip against true rotated outlines by converting the ray into the unrotated hull grid. */
    public static DeckHit pick(Vec3 from, Vec3 to) {
        return pick(from,to,null,false);
    }
    static DeckHit pickVisible(Vec3 from, Vec3 to) {
        return pick(from,to,null,true);
    }
    /** Camera clips may ignore their carrier while still respecting every other ship. */
    public static DeckHit pick(Vec3 from,Vec3 to,UUID ignoredShip){
        return pick(from,to,ignoredShip,true);
    }
    /** Clip a small camera volume against the rendered hull, using the already compacted collision boxes. */
    public static double cameraClip(Vec3 from, Vec3 to, double radius) {
        if (level() == null || SHIPS.isEmpty()) return 1;
        double lengthSqr = from.distanceToSqr(to);
        if (lengthSqr < 1.0e-10) return 1;
        double closest = 1;
        double padding = radius + 1.0e-5;
        var worldSegment = new AABB(from, to).inflate(padding);
        long now = frameMillis();
        for (var ship : SHIPS.values()) {
            var frame = new Frame(ship.interpolated(now));
            if (!frame.bounds(ship.localBounds).intersects(worldSegment)) continue;
            Vec3 start = frame.grid(from).subtract(HALF_BLOCK);
            Vec3 end = frame.grid(to).subtract(HALF_BLOCK);
            var segment = new AABB(start, end).inflate(padding);
            for (var obstacle : ship.obstacles) {
                if (!obstacle.intersects(segment) || obstacle.contains(start)) continue;
                var padded = obstacle.inflate(radius);
                // If the eye is already close to a face, allow the camera to move away from it.
                var hit = (padded.contains(start) ? obstacle : padded).clip(start, end);
                if (hit.isPresent()) closest = Math.min(closest, Math.sqrt(start.distanceToSqr(hit.get()) / lengthSqr));
            }
        }
        return closest;
    }
    private static DeckHit pick(Vec3 from,Vec3 to,UUID ignoredShip,boolean rendered){
        if (level() == null || SHIPS.isEmpty()) return null;
        var worldSegment = new AABB(from, to).inflate(1.0e-5);
        double closest = from.distanceToSqr(to);
        DeckHit result = null;
        for (var entry : SHIPS.entrySet()) {
            if(entry.getKey().equals(ignoredShip))continue;
            var ship = entry.getValue();
            var frame = rendered ? new Frame(ship.interpolated(frameMillis())) : ship.authoritativeFrame;
            var bounds = rendered ? frame.bounds(ship.localBounds) : ship.worldBounds;
            if (!bounds.intersects(worldSegment)) continue;
            Vec3 start = frame.grid(from), end = frame.grid(to);
            var localSegment = new AABB(start, end).inflate(1.0e-5);
            for (var part : ship.parts.values()) {
                if (part.selection.isEmpty() || !part.cellBounds.intersects(localSegment)) continue;
                var clip = part.selection.clip(start, end, part.relative);
                if (clip == null) continue;
                var hit = frame.world(clip.getLocation());
                double distance = from.distanceToSqr(hit);
                if (distance < closest) {
                    closest = distance;
                    result = new DeckHit(entry.getKey(), part.relative, hit, clip.getDirection(),clip.getLocation().subtract(Vec3.atLowerCornerOf(part.relative)));
                }
            }
        }
        return result;
    }
    private static final class Ship {
        private final Map<BlockPos, Part> parts = new LinkedHashMap<>();
        // Most hull cells (including skinned mystery blocks) have neither an animation tick nor a BER.
        private final Map<BlockPos,Part> tickingParts=new LinkedHashMap<>(), entityDraws=new LinkedHashMap<>();
        private Map<Integer,CollectorShipFootsteps> crew = Map.of();
        private double previousCrewTick, crewTick;
        private final Map<BlockPos,CollectorShipLadderBlockEntity> ladders=new LinkedHashMap<>();
        private final UUID id;
        private List<CollectorShipLadder.Segment> cachedRopes=List.of();
        private long ropeTick=Long.MIN_VALUE;
        private CollectorShipPose ropePose;
        private final ShipView view;
        private final AABB localBounds;
        private CollectorShipPose previousPhysics,physics, latest;
        private final CollectorShipTimeline timeline=new CollectorShipTimeline();
        private Frame authoritativeFrame;
        private CollectorShipDeck.Frame deck;
        private List<AABB> obstacles;
        private long sequence;
        private boolean carrying;
        private AABB worldBounds;
        private final RandomSource random = RandomSource.create();
        private final Map<RenderType,CachedLayer> meshes=new LinkedHashMap<>();
        private Object modelGeneration;
        private boolean meshDirty=true;
        private long lightChecked,lastLightBake;
        private int shadeSignature;
        private final List<BlockPos> lightPositions;
        private final int[] bakedLight;
        private int lightCursor;
        private int meshBuilds;
        private long drawFrames,drawNanos,maxDrawNanos,lastBakeNanos;
        Ship(ClientLevel level, CollectorShip.Airframe snapshot) {
            id=snapshot.id();
            previousPhysics = physics = latest = snapshot.pose();sequence=snapshot.sequence();
            timeline.push(latest,sequence,snapshot.serverTick(),Util.getMillis());
            previousCrewTick=crewTick=snapshot.serverTick();
            authoritativeFrame = new Frame(latest);
            view = new ShipView(level, parts, authoritativeFrame);
            BlockPos origin = BlockPos.ZERO;
            for (var packetPart : snapshot.parts()) {
                var part = new Part(level, origin, packetPart);
                parts.put(part.relative, part);
                indexVisual(part);
                if(part.entity instanceof CollectorShipLadderBlockEntity ladder)ladders.put(part.relative,ladder);
            }
            lightPositions=List.copyOf(parts.keySet());
            bakedLight=new int[lightPositions.size()];
            AABB bounds = null;
            for (var part : parts.values()) {
                part.buildShapes(view);
                bounds = bounds == null ? part.cellBounds : bounds.minmax(part.cellBounds);
            }
            localBounds = bounds == null ? new AABB(0, 0, 0, 1, 1, 1) : bounds;
            worldBounds = authoritativeFrame.bounds(localBounds);
            obstacles=deckShapes();
            deck=new CollectorShipDeck.Frame(latest,obstacles);
        }
        private void indexVisual(Part part){
            var be=part.entity;
            if(be instanceof net.minecraft.world.level.block.entity.ChestBlockEntity || be instanceof com.mdk.cosmetic.CollectorLinkBlockEntity
                    || be instanceof com.mdk.cosmetic.CollectorShipStationBlockEntity || be instanceof com.mdk.cosmetic.CollectorSpawnerBlockEntity
                    || be instanceof CollectorShipLadderBlockEntity)tickingParts.put(part.relative,part);
            else tickingParts.remove(part.relative);
            if(be!=null && Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(be)!=null)entityDraws.put(part.relative,part);
            else entityDraws.remove(part.relative);
        }
        private List<CollectorShipLadder.Segment> ropeSegments(){
            long tick=view.level.getGameTime();
            if(ropeTick!=tick || ropePose!=physics){
                ropeTick=tick;ropePose=physics;
                var segments=new ArrayList<CollectorShipLadder.Segment>(ladders.size());
                for(var entry:ladders.entrySet()){var segment=entry.getValue().segment(id,physics,entry.getKey(),0);
                    if(segment!=null && segment.length()>.02)segments.add(segment);}
                cachedRopes=List.copyOf(segments);
            }
            return cachedRopes;
        }
        void updateParts(List<CollectorShip.ShipPart> updates){
            ropeTick=Long.MIN_VALUE;
            boolean shapesChanged=false;
            for(var packet:updates){
                var part=parts.get(packet.relative());
                if(part==null)continue;
                if(!part.state.equals(packet.state())){
                    var replacement=new Part(view.level,BlockPos.ZERO,packet);
                    replacement.buildShapes(view);
                    parts.put(packet.relative(),replacement);
                    indexVisual(replacement);
                    ladders.remove(packet.relative());
                    if(replacement.entity instanceof CollectorShipLadderBlockEntity ladder)ladders.put(packet.relative(),ladder);
                    meshDirty=true;
                    shapesChanged=true;
                }else if(part.entity!=null && packet.data()!=null && !packet.data().equals(part.visual)){
                    var before=part.entity.getModelData();
                    if(part.entity instanceof com.mdk.cosmetic.MysteryBlocks.Skin skin)skin.readShipVisual(packet.data());
                    else part.entity.handleUpdateTag(com.mdk.cosmetic.platform.LegacyValues.input(packet.data(),view.level.registryAccess()));
                    // Inventories, fuel and animation updates belong to BERs; they do not change the hull mesh.
                    if(!sameModelData(before,part.entity.getModelData()))meshDirty=true;
                    part.visual=packet.data().copy();
                    if(part.entity instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest)
                        chest.triggerEvent(1,packet.data().getIntOr("ShipOpen", 0));
                }
            }
            if(shapesChanged){
                obstacles=deckShapes();
                deck=new CollectorShipDeck.Frame(physics,obstacles);
            }
        }
        private List<AABB> deckShapes() {
            return CollectorShipDeck.compact(parts.values().stream().flatMap(part->part.collisionBounds.stream())
                    .map(box->box.move(-.5,-.5,-.5)).toList());
        }
        private static boolean sameModelData(ModelData first,ModelData second){
            if(first==second)return true;
            if(!first.getProperties().equals(second.getProperties()))return false;
            for(var property:first.getProperties())
                if(!java.util.Objects.equals(first.get(property),second.get(property)))return false;
            return true;
        }
        void receive(CollectorShipPose pose,long sequence,long tick) {
            if(timeline.push(pose,sequence,tick,Util.getMillis())){
                latest=pose;
                this.sequence=sequence;
            }
        }
        private double renderCrewTick() {
            return !Minecraft.getInstance().isPaused() ? timeline.sampledServerTick()
                    : previousCrewTick+(crewTick-previousCrewTick)*renderPartial;
        }
        CollectorShipPose interpolated(long now) {
            // Cameras, hull and remote passengers all use the same frame timestamp, also when
            // the spectator stands on land. Collision remains sampled before the player's tick.
            if(!Minecraft.getInstance().isPaused())return timeline.sample(now);
            return previousPhysics.interpolate(physics,renderPartial);
        }
        boolean supports(Vec3 relativeFeet) {
            var below = BlockPos.containing(relativeFeet.add(.5, .28, .5));
            for (int y = 0; y >= -1; y--) {
                var part = parts.get(below.offset(0, y, 0));
                if (part != null && Math.abs(relativeFeet.y - part.surface) < .27) return true;
            }
            return false;
        }
        void render(Minecraft mc, PoseStack poses, Vec3 camera, net.minecraft.client.renderer.SubmitNodeCollector submissions,
                net.minecraft.client.renderer.state.level.CameraRenderState cameraState, CollectorShipPose pose,
                float partial, Matrix4f modelView, Matrix4f projection) {
            long started=System.nanoTime();
            rendering=this;
            poses.pushPose();
            try {
                Vec3 origin = pose.center().subtract(camera);
                poses.translate(origin.x, origin.y, origin.z);
                poses.mulPose(pose.rotation());
                refreshGeometry(mc);
                var transform=new Matrix4f(modelView).mul(poses.last().pose());
                Vec3 localCamera=view.frame.grid(camera).subtract(HALF_BLOCK);
                for(var mesh:meshes.values())mesh.draw(transform,projection,localCamera);
                for (var part : entityDraws.values()) {
                    if (part.skipEntity) continue;
                    poses.pushPose();
                    try {
                        BlockPos at = part.relative;
                        poses.translate(at.getX() - .5, at.getY() - .5, at.getZ() - .5);
                        drawBlockEntity(mc, part, partial, poses, submissions, cameraState);
                    } finally {
                        poses.popPose();
                    }
                }
            } finally {
                poses.popPose();
                rendering=null;
                long elapsed=System.nanoTime()-started;
                drawFrames++;drawNanos+=elapsed;maxDrawNanos=Math.max(maxDrawNanos,elapsed);
            }
        }
        private void refreshGeometry(Minecraft mc){
            Object generation=mc.getModelManager().getBlockStateModelSet().missingModel();
            if(modelGeneration!=generation){
                meshDirty=true;modelGeneration=generation;
                for(var part:parts.values()){part.skipEntity=false;indexVisual(part);}
            }
            long now=view.level.getGameTime();
            if(now!=lightChecked){
                lightChecked=now;
                int signature=1;
                for(var face:Direction.values())signature=31*signature+Float.floatToIntBits(view.getShade(face,true));
                if(signature!=shadeSignature && (meshDirty || now-lastLightBake>=20)){shadeSignature=signature;meshDirty=true;}
                // Probe successive cells so a broad hull does not perform thousands of light lookups in one tick.
                if(!meshDirty && now-lastLightBake>=20){
                    for(int i=0;i<Math.min(128,lightPositions.size());i++){
                        int index=lightCursor++;
                        if(lightCursor==lightPositions.size())lightCursor=0;
                        if(view.light(lightPositions.get(index))!=bakedLight[index]){meshDirty=true;break;}
                    }
                }
            }
            if(!meshDirty)return;
            long started=System.nanoTime();
            net.minecraft.util.profiling.Profiler.get().push("collector_ship_bake");
            var next=new LinkedHashMap<RenderType,CachedLayer>();
            view.bakeLights=new Long2IntOpenHashMap();
            try {
                var models = mc.getModelManager().getBlockStateModelSet();
                var modelRenderer = new net.minecraft.client.renderer.block.ModelBlockRenderer(true, true, mc.getBlockColors());
                var fluidRenderer = new net.minecraft.client.renderer.block.FluidRenderer(mc.getModelManager().getFluidStateModelSet());
                var layers = new java.util.EnumMap<ChunkSectionLayer, LayerBuilder>(ChunkSectionLayer.class);
                try {
                    net.minecraft.client.renderer.block.BlockQuadOutput output = (x, y, z, quad, parameters) -> {
                        var layer = layers.computeIfAbsent(quad.materialInfo().layer(), LayerBuilder::new);
                        layer.vertices.putBlockBakedQuad(x, y, z, quad, parameters);
                    };
                    for (var part : parts.values()) {
                        var at = part.relative;
                        var fluid = part.state.getFluidState();
                        if (!fluid.isEmpty()) {
                            var translated = new java.util.EnumMap<ChunkSectionLayer, com.mojang.blaze3d.vertex.VertexConsumer>(ChunkSectionLayer.class);
                            fluidRenderer.tesselate(view, at, type -> translated.computeIfAbsent(type, key -> {
                                var layer = layers.computeIfAbsent(key, LayerBuilder::new);
                                return new net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper(layer.vertices) {
                                    @Override public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x, float y, float z) {
                                        parent.addVertex(x + (at.getX() & ~15) - .5F, y + (at.getY() & ~15) - .5F,
                                                z + (at.getZ() & ~15) - .5F);
                                        return this;
                                    }
                                };
                            }), part.state, fluid);
                        }
                        if (part.state.getRenderShape() != RenderShape.MODEL) continue;
                        var model = models.get(part.state);
                        modelRenderer.tesselateBlock(output, at.getX() - .5F, at.getY() - .5F, at.getZ() - .5F,
                                view, at, part.state, model, part.state.getSeed(at));
                    }
                    for (var layer : layers.values()) {
                        var mesh = layer.vertices.build();
                        if (mesh != null) next.put(layer.type, new CachedLayer(layer.type, mesh));
                    }
                } finally {
                    layers.values().forEach(LayerBuilder::close);
                }
                for(int i=0;i<lightPositions.size();i++)bakedLight[i]=view.light(lightPositions.get(i));
                lastLightBake=now;
                meshes.values().forEach(CachedLayer::close);
                meshes.clear();meshes.putAll(next);
                meshDirty=false;meshBuilds++;
            }catch(RuntimeException failure){
                next.values().forEach(CachedLayer::close);
                throw failure;
            }finally{
                view.bakeLights=null;
                lastBakeNanos=System.nanoTime()-started;
                net.minecraft.util.profiling.Profiler.get().pop();
            }
        }

        void close(){
            var disposal=new ArrayList<>(meshes.values());
            meshes.clear();
            if(RenderSystem.isOnRenderThread())disposal.forEach(CachedLayer::close);
            else Minecraft.getInstance().execute(()->disposal.forEach(CachedLayer::close));
        }
        private static final class LayerBuilder implements AutoCloseable {
            final RenderType type;
            final ByteBufferBuilder storage;
            final BufferBuilder vertices;
            LayerBuilder(ChunkSectionLayer layer) {
                type = switch (layer) {
                    case SOLID -> RenderTypes.solidMovingBlock();
                    case CUTOUT -> RenderTypes.cutoutMovingBlock();
                    case TRANSLUCENT -> RenderTypes.translucentMovingBlock();
                };
                storage = new ByteBufferBuilder(Math.max(4096, type.bufferSize()));
                vertices = new BufferBuilder(storage, type.mode(), type.format());
            }
            @Override public void close() { storage.close(); }
        }
        private void drawBlockEntity(Minecraft mc, Part part, float partial, PoseStack poses,
                net.minecraft.client.renderer.SubmitNodeCollector submissions,
                net.minecraft.client.renderer.state.level.CameraRenderState camera) {
            var renderer = mc.getBlockEntityRenderDispatcher().getRenderer(part.entity);
            if (renderer == null) return;
            // Detached copies cannot participate in the chunk BE dispatcher: their transforms and light follow the vessel.
            var pose = new PoseStack();
            pose.last().pose().set(poses.last().pose());
            pose.last().normal().set(poses.last().normal());
            try {
                var state = renderer.createRenderState();
                renderer.extractRenderState(part.entity, state, partial, camera.pos, null);
                state.lightCoords = view.light(part.relative);
                renderer.submit(state, pose, submissions, camera);
            } catch (RuntimeException incompatible) {
                part.skipEntity = true;
                LOGGER.debug("Block entity renderer requires a placed block: {}", part.entity.getType(), incompatible);
            }
        }
    }
    /** Static vertices stay on the GPU. Transparent layers only replace their sorted index buffer. */
    private static final class CachedLayer implements AutoCloseable {
        private final RenderType type;
        private final GpuBuffer vertexBuffer;
        private final GpuBuffer sortedIndices;
        private final ByteBufferBuilder sorting;
        private final MeshData.SortState order;
        private final VertexFormat.IndexType indexType;
        private final int indexCount;
        private final int vertexCount;
        private Vec3 sortedFrom;
        CachedLayer(RenderType type, MeshData mesh) {
            this.type = type;
            var info = mesh.drawState();
            vertexCount = info.vertexCount();
            indexCount = info.indexCount();
            indexType = info.indexType();
            sorting = type.sortOnUpload() ? new ByteBufferBuilder(Math.max(4096, indexCount * 4)) : null;
            var gpu = RenderSystem.getDevice();
            GpuBuffer vertices = null;
            GpuBuffer indices = null;
            try (mesh) {
                order = sorting == null ? null : mesh.sortQuads(sorting, VertexSorting.DISTANCE_TO_ORIGIN);
                vertices = gpu.createBuffer(() -> "MDK ship vertices", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
                if (order != null && mesh.indexBuffer() != null) {
                    indices = gpu.createBuffer(() -> "MDK sorted ship indices", GpuBuffer.USAGE_INDEX | GpuBuffer.USAGE_COPY_DST, mesh.indexBuffer());
                }
                vertexBuffer = vertices;
                sortedIndices = indices;
            } catch (RuntimeException failure) {
                if (vertices != null) vertices.close();
                if (indices != null) indices.close();
                if (sorting != null) sorting.close();
                throw failure;
            }
        }
        void draw(Matrix4f transform, Matrix4f projection, Vec3 camera) {
            var encoder = RenderSystem.getDevice().createCommandEncoder();
            var indices = sortedIndices;
            var format = indexType;
            if (indices == null) {
                var sequential = RenderSystem.getSequentialBuffer(type.mode());
                indices = sequential.getBuffer(indexCount);
                format = sequential.type();
            } else if (sortedFrom == null || sortedFrom.distanceToSqr(camera) > .25) {
                sorting.clear();
                try (var localOrder = order.buildSortedIndexBuffer(sorting,
                        VertexSorting.byDistance((float) camera.x, (float) camera.y, (float) camera.z))) {
                    if (localOrder != null) encoder.writeToBuffer(indices.slice(), localOrder.byteBuffer());
                }
                sortedFrom = camera;
            }
            var renderSetup = ((ShipRenderTypeAccess)(Object)type).mdk$state();
            var state = (ShipRenderStateAccess)(Object)renderSetup;
            var target = state.mdk$output().getRenderTarget();
            var color = RenderSystem.outputColorTextureOverride == null
                    ? target.getColorTextureView() : RenderSystem.outputColorTextureOverride;
            var depth = !target.useDepth ? null : RenderSystem.outputDepthTextureOverride == null
                    ? target.getDepthTextureView() : RenderSystem.outputDepthTextureOverride;
            var modelView = new org.joml.Matrix4fStack(2);
            modelView.set(transform);
            state.mdk$layering().getModifier().accept(modelView);
            var uniforms = RenderSystem.getDynamicUniforms().writeTransform(modelView, new Vector4f(1, 1, 1, 1),
                    new org.joml.Vector3f(), state.mdk$texture().getMatrix());
            try (var pass = encoder.createRenderPass(() -> "MDK ship", color, OptionalInt.empty(), depth, OptionalDouble.empty())) {
                pass.setPipeline(type.pipeline());
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", uniforms);
                renderSetup.getTextures().forEach((name, entry) ->
                        pass.bindTexture(name, entry.textureView(), entry.sampler()));
                pass.setVertexBuffer(0, vertexBuffer);
                pass.setIndexBuffer(indices, format);
                pass.drawIndexed(0, 0, indexCount, 1);
            }
        }
        @Override public void close() {
            vertexBuffer.close();
            if (sortedIndices != null) sortedIndices.close();
            if (sorting != null) sorting.close();
        }
    }
    private static final class Part {
        private final BlockPos relative;
        private final BlockState state;
        private final BlockEntity entity;
        private AABB cellBounds;
        private List<AABB> collisionBounds = List.of();
        private VoxelShape selection = Shapes.empty();
        private double surface = Double.NaN;
        private boolean skipEntity;
        private net.minecraft.nbt.CompoundTag visual;
        Part(ClientLevel level, BlockPos origin, CollectorShip.ShipPart data) {
            relative = data.relative().immutable();
            state = data.state();
            cellBounds = new AABB(relative);
            entity = renderEntity(level, origin.offset(relative), data);
            visual=data.data()==null ? null : data.data().copy();
        }
        void buildShapes(ShipView view) {
            var body = state.getCollisionShape(view, relative);
            if (!body.isEmpty()) {
                var box = body.bounds();
                if (box.getYsize() > .0625)
                    surface = Math.round((box.maxY + relative.getY() - .5) * 16) / 16D;
                collisionBounds = body.toAabbs().stream().map(shape -> shape.move(relative)).toList();
            }
            selection = state.getShape(view, relative);
            if (!selection.isEmpty()) cellBounds = cellBounds.minmax(selection.bounds().move(relative));
            for (var component : collisionBounds) cellBounds = cellBounds.minmax(component);
        }
        private static BlockEntity renderEntity(ClientLevel level, BlockPos location, CollectorShip.ShipPart part) {
            if (!(part.state().getBlock() instanceof EntityBlock block)) return null;
            try {
                var copy = block.newBlockEntity(location, part.state());
                if (copy == null) return null;
                copy.setLevel(level);
                if(part.data()!=null){
                    if(copy instanceof com.mdk.cosmetic.MysteryBlocks.Skin skin)skin.readShipVisual(part.data());
                    else copy.handleUpdateTag(com.mdk.cosmetic.platform.LegacyValues.input(part.data().copy(),level.registryAccess()));
                }
                if(copy instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest && part.data()!=null)
                    chest.triggerEvent(1,part.data().getIntOr("ShipOpen", 0));
                return copy;
            } catch (RuntimeException incompatible) {
                LOGGER.debug("Unable to prepare detached block entity for {}", part.state(), incompatible);
                return null;
            }
        }
    }
    private static final class ShipView implements BlockAndTintGetter {
        private final ClientLevel level;
        private final Map<BlockPos, Part> parts;
        private Long2IntOpenHashMap bakeLights;
        private Frame frame;
        private final float[] shade = new float[Direction.values().length];
        
        private net.minecraft.world.level.CardinalLighting lighting;
        ShipView(ClientLevel level, Map<BlockPos, Part> parts, Frame frame) {
            this.level = level;
            this.parts = parts;
            beginFrame(frame);
        }
        void beginFrame(Frame frame) {
            this.frame = frame;
            for (var face : Direction.values()) {
                Vec3 normal = frame.rotate(face.getUnitVec3());
                shade[face.ordinal()] = level.cardinalLighting().byFace(Direction.getApproximateNearest(normal.x, normal.y, normal.z));
            }
            lighting = new net.minecraft.world.level.CardinalLighting(shade[0], shade[1], shade[2], shade[3], shade[4], shade[5]);

        }
        @Override public BlockEntity getBlockEntity(BlockPos pos) {
            var part = parts.get(pos);
            return part == null ? null : part.entity;
        }
        @Override public BlockState getBlockState(BlockPos pos) {
            var part = parts.get(pos);
            return part == null ? Blocks.AIR.defaultBlockState() : part.state;
        }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public int getHeight() { return level.getHeight(); }
        @Override public int getMinY() { return level.getMinY(); }
        @Override public LevelLightEngine getLightEngine() { return level.getLightEngine(); }

        @Override public net.minecraft.world.level.CardinalLighting cardinalLighting() { return lighting; }
        float getShade(Direction face, boolean shaded) { return shaded ? lighting.byFace(face) : 1f; }
        @Override public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return level.getBlockTint(worldPos(pos), resolver);
        }
        @Override public int getBrightness(LightLayer layer, BlockPos pos) {
            int packed = light(pos);
            return layer == LightLayer.BLOCK ? LightCoordsUtil.block(packed) : LightCoordsUtil.sky(packed);
        }
        @Override public int getRawBrightness(BlockPos pos, int ambientDarkness) {
            int packed = light(pos);
            return Math.max(LightCoordsUtil.block(packed), LightCoordsUtil.sky(packed) - ambientDarkness);
        }
        @Override public boolean canSeeSky(BlockPos pos) { return level.canSeeSky(worldPos(pos)); }
        private BlockPos worldPos(BlockPos local) {
            return BlockPos.containing(frame.world(Vec3.atCenterOf(local)));
        }
        int light(BlockPos pos) {
            long key = pos.asLong();
            int value = bakeLights==null ? -1 : bakeLights.getOrDefault(key, -1);
            if (value >= 0) return value;
            BlockPos sample = worldPos(pos);
            int block = level.getBrightness(LightLayer.BLOCK, sample);
            int sky = level.getBrightness(LightLayer.SKY, sample);
            int packed = LightCoordsUtil.pack(Math.max(block, getBlockState(pos).getLightEmission(this, pos)), sky);
            if(bakeLights!=null)bakeLights.put(key, packed);
            return packed;
        }
    }
    /** Convert grid coordinates (origin at the corner) to and from the shared ship pivot at the core's center. */
    private static final class Frame {
        private final Vec3 center;
        private final Matrix3f rotation;
        Frame(CollectorShipPose pose) {
            center = pose.center();
            rotation = new Matrix3f().rotation(pose.rotation());
        }
        Vec3 rotate(Vec3 vector) {
            return new Vec3(rotation.m00() * vector.x + rotation.m10() * vector.y + rotation.m20() * vector.z,
                    rotation.m01() * vector.x + rotation.m11() * vector.y + rotation.m21() * vector.z,
                    rotation.m02() * vector.x + rotation.m12() * vector.y + rotation.m22() * vector.z);
        }
        Vec3 world(Vec3 grid) { return center.add(rotate(grid.subtract(HALF_BLOCK))); }
        Vec3 grid(Vec3 world) {
            var local = world.subtract(center);
            return HALF_BLOCK.add(rotation.m00() * local.x + rotation.m01() * local.y + rotation.m02() * local.z,
                    rotation.m10() * local.x + rotation.m11() * local.y + rotation.m12() * local.z,
                    rotation.m20() * local.x + rotation.m21() * local.y + rotation.m22() * local.z);
        }
        AABB bounds(AABB box) {
            var at = world(box.getCenter());
            double x = box.getXsize() * .5, y = box.getYsize() * .5, z = box.getZsize() * .5;
            return around(at, Math.abs(rotation.m00()) * x + Math.abs(rotation.m10()) * y + Math.abs(rotation.m20()) * z,
                    Math.abs(rotation.m01()) * x + Math.abs(rotation.m11()) * y + Math.abs(rotation.m21()) * z,
                    Math.abs(rotation.m02()) * x + Math.abs(rotation.m12()) * y + Math.abs(rotation.m22()) * z);
        }
        AABB inverseBounds(AABB box) {
            var at = grid(box.getCenter());
            double x = box.getXsize() * .5, y = box.getYsize() * .5, z = box.getZsize() * .5;
            return around(at, Math.abs(rotation.m00()) * x + Math.abs(rotation.m01()) * y + Math.abs(rotation.m02()) * z,
                    Math.abs(rotation.m10()) * x + Math.abs(rotation.m11()) * y + Math.abs(rotation.m12()) * z,
                    Math.abs(rotation.m20()) * x + Math.abs(rotation.m21()) * y + Math.abs(rotation.m22()) * z);
        }
        private static AABB around(Vec3 at, double x, double y, double z) {
            return new AABB(at.x - x, at.y - y, at.z - z, at.x + x, at.y + y, at.z + z);
        }
    }
}
