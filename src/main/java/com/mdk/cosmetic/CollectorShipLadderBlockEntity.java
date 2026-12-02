package com.mdk.cosmetic;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;




/** The rope is length/state data. Deployment never installs hundreds of fake blocks in either dimension. */

public final class CollectorShipLadderBlockEntity extends BlockEntity implements CollectorShipMechanism {

    private static final AtomicLong CREATION_CLOCK=new AtomicLong();

    private static final float RELEASE_SPEED=.22F, RETRACT_SPEED=.3F;

    private UUID identity=UUID.randomUUID(),owner;

    private long createdOrder;

    private int slot,direction;

    private float extension;

    private String state="rolled";

    private float visualFrom,visualTarget;

    private long visualAt=-1;

    private long lastScan=Long.MIN_VALUE;

    private Vec3 lastAnchor,lastDown;

    private Limit limit;



    private record Limit(float length,boolean ground,boolean blocked){}



    public CollectorShipLadderBlockEntity(BlockPos at,BlockState state){super(CollectorShipLadder.ENTITY.get(),at,state);}

    public UUID identity(){return identity;}

    public long createdOrder(){return createdOrder;}

    public int slot(){return slot;}

    public float extension(){return extension;}

    public int direction(){return direction;}

    public String stateKey(){return CollectorShipMechanismDamage.disabled(this)?CollectorShipMechanismDamage.repairing(this)?"repairing":"disabled":state;}

    public Direction facing(){return getBlockState().hasProperty(CollectorShipLadder.FACING) ? getBlockState().getValue(CollectorShipLadder.FACING) : Direction.NORTH;}

    public void assignSlot(int value){value=Math.clamp(value,0,9);if(value!=slot){slot=value;changed(true);}}

    public void setOwner(UUID player){ensureCreatedOrder();if(!java.util.Objects.equals(owner,player)){owner=player;changed(true);}}

    public boolean mayUse(ServerPlayer player){return owner==null || owner.equals(player.getUUID()) || player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);}



    public void command(int value){

        value=Integer.compare(value,0);

        if(value!=0 && CollectorShipMechanismDamage.disabled(this))return;

        if(level!=null && level.isClientSide() || value==direction)return;

        direction=value;

        state=direction<0 && extension>.025F ? "retracting" : direction>0 ? "releasing" : extension>.025F ? "lowered" : "rolled";

        changed(true);

    }



    /** Smoothly draw each received authoritative update; never extrapolate through an obstruction. */

    public float extension(float partial){

        if(level==null || !level.isClientSide() || visualAt<0)return extension;

        float progress=(float)Math.clamp((level.getGameTime()+partial-visualAt)/4D,0,1);

        return net.minecraft.util.Mth.lerp(progress,visualFrom,visualTarget);

    }

    public void clientTick(){}



    public static Vec3 anchor(BlockPos grid,Direction facing){return Vec3.atCenterOf(grid).add(facing.getStepX()*CollectorShipLadder.ANCHOR_OUT,0,facing.getStepZ()*CollectorShipLadder.ANCHOR_OUT);}

    public CollectorShipLadder.Segment segment(UUID ship,CollectorShipPose pose,BlockPos relative,float partial){

        var local=anchor(relative,facing()).subtract(.5,.5,.5);

        var start=pose.toWorld(local);

        var end=pose.toWorld(local.add(0,CollectorShipMechanismDamage.disabled(this)?0:-extension(partial),0));

        var right=facing().getClockWise();

        var across=pose.toWorld(local.add(right.getStepX(),0,right.getStepZ())).subtract(start).normalize();

        return new CollectorShipLadder.Segment(ship,identity,start,end,across);

    }

    public CollectorShipLadder.Segment stationarySegment(){

        var start=anchor(worldPosition,facing());

        var right=facing().getClockWise();

        return new CollectorShipLadder.Segment(null,identity,start,start.add(0,CollectorShipMechanismDamage.disabled(this)?0:-extension(0),0),new Vec3(right.getStepX(),0,right.getStepZ()));

    }



    public void serverTick(){

        if(!(level instanceof ServerLevel backing))return;

        CollectorShipMechanismDamage.tick(this);

        if(CollectorShipMechanismDamage.disabled(this)){command(0);return;}

        var ship=CollectorShipWorkshop.at(backing,worldPosition);

        if(CollectorShipWorkshop.DIMENSION.equals(backing.dimension()) && (ship==null || ship.world()==null))return;

        var world=ship==null ? backing : ship.world();

        var origin=anchor(worldPosition,facing());

        var start=ship==null ? origin : ship.worldPosition(origin);

        var down=ship==null ? new Vec3(0,-1,0) : ship.worldPosition(origin.add(0,-1,0)).subtract(start).normalize();

        var right=facing().getClockWise();

        var across=ship==null ? new Vec3(right.getStepX(),0,right.getStepZ())

                : ship.worldPosition(origin.add(right.getStepX(),0,right.getStepZ())).subtract(start).normalize();

        if(extension<=.025F && direction<=0){

            if(extension!=0 || direction<0 || !state.equals("rolled")){extension=0;direction=0;state="rolled";changed(true);}

            return;

        }

        long now=world.getGameTime();

        if(limit==null || now-lastScan>=4 || lastAnchor==null || lastAnchor.distanceToSqr(start)>.015625

                || lastDown.distanceToSqr(down)>.00001){

            limit=clearance(world,start,down,across);

            lastScan=now;lastAnchor=start;lastDown=down;

        }

        float previous=extension;

        String previousState=state;

        float target=direction<0 ? Math.max(0,extension-RETRACT_SPEED)

                : direction>0 ? extension+RELEASE_SPEED : extension;

        extension=Math.max(0,Math.min(target,limit.length));

        if(extension<=.0001F){

            extension=0;

            if(direction<0){direction=0;state="rolled";}

            else state=direction>0 && limit.length<.025F ? (limit.ground ? "grounded" : "blocked") : "rolled";

        }else if(direction<0)state="retracting";

        else if(extension>=limit.length-.025F)state=limit.ground ? "grounded" : limit.blocked ? "blocked" : "lowered";

        else state=direction>0 ? "releasing" : "lowered";

        if(extension!=previous || !state.equals(previousState))changed(!state.equals(previousState) || now%4==0);

    }



    private static Limit clearance(ServerLevel world,Vec3 start,Vec3 down,Vec3 across){

        if(down.y>=-.01)return new Limit(0,false,true);

        double maximum=Math.max(0,(start.y-world.getMinY()-.025)/-down.y);

        Limit result=new Limit((float)maximum,false,false);

        for(double side:new double[]{-CollectorShipLadder.HALF_WIDTH,0,CollectorShipLadder.HALF_WIDTH}){

            var first=start.add(across.scale(side));

            var last=first.add(down.scale(maximum));

            var next=BlockGetter.traverseBlocks(first,last,world,(level,at)->{

                if(!level.hasChunkAt(at)){

                    double distance=Math.max(0,Vec3.atCenterOf(at).subtract(first).dot(down)-.9);

                    return new Limit((float)distance,false,true);

                }

                var shape=level.getBlockState(at).getCollisionShape(level,at);

                BlockHitResult hit=shape.isEmpty() ? null : shape.clip(first,last,at);

                if(hit==null)return null;

                double distance=Math.max(0,hit.getLocation().subtract(first).dot(down)-.045);

                return new Limit((float)distance,hit.getDirection()==Direction.UP,hit.getDirection()!=Direction.UP);

            },unused->new Limit((float)maximum,false,false));

            if(next.length<result.length)result=next;

        }

        // Terrain's ray query cannot see detached vessels. Sweep tiny rail probes against their exact rotated voxels.

        var area=new AABB(start,start.add(down.scale(result.length))).inflate(.4);

        for(var frame:CollectorShip.collisionFrames(world,area))for(double side:new double[]{-CollectorShipLadder.HALF_WIDTH,0,CollectorShipLadder.HALF_WIDTH}){

            var rail=start.add(across.scale(side));

            var probe=new AABB(rail,rail).inflate(.015);

            if(frame.clearPath(probe,down.scale(result.length)))continue;

            double low=0,high=result.length;

            for(int round=0;round<17;round++){

                double middle=(low+high)*.5;

                if(frame.clearPath(probe,down.scale(middle)))low=middle;else high=middle;

            }

            var point=rail.add(down.scale(low));

            boolean ground=frame.support(point,new AABB(point,point).inflate(.02),.08)!=null;

            result=new Limit((float)Math.max(0,low-.045),ground,!ground);

        }

        return result;

    }



    private void changed(boolean synchronize){

        setChanged();

        if(synchronize && level instanceof ServerLevel server)

            server.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);

    }

    private void ensureCreatedOrder(){

        if(level!=null && !level.isClientSide() && createdOrder==0){

            createdOrder=CREATION_CLOCK.updateAndGet(previous->Math.max(previous+1,System.currentTimeMillis()));

            setChanged();

        }

    }

    @Override public void onLoad(){

        super.onLoad();

        ensureCreatedOrder();

        CollectorShipLadder.loaded(this);

    }

    @Override public void setRemoved(){CollectorShipLadder.unloaded(this);super.setRemoved();}



    private void writeState(CompoundTag tag){

        tag.store("Identity", net.minecraft.core.UUIDUtil.CODEC,identity);if(owner!=null)tag.store("Owner", net.minecraft.core.UUIDUtil.CODEC,owner);

        tag.putLong("CreatedOrder",createdOrder);tag.putInt("Slot",slot);tag.putFloat("Extension",extension);

        tag.putInt("Direction",direction);tag.putString("LadderState",state);

        CollectorShipMechanismDamage.writeUpdate(tag,this);

    }

    private void readState(CompoundTag tag){

        CollectorShipMechanismDamage.readUpdate(tag,this);

        if(tag.read("Identity", net.minecraft.core.UUIDUtil.CODEC).isPresent())identity=tag.read("Identity", net.minecraft.core.UUIDUtil.CODEC).orElse(null);

        owner=tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).isPresent() ? tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null) : null;

        createdOrder=Math.max(0,tag.getLongOr("CreatedOrder", 0L));slot=Math.clamp(tag.getIntOr("Slot", 0),0,9);

        float received=tag.getFloatOr("Extension", 0F);

        received=Float.isFinite(received) ? Math.max(0,received) : 0;

        if(level!=null && level.isClientSide()){

            visualFrom=visualAt<0 ? received : extension(0);visualTarget=received;visualAt=level.getGameTime();

        }

        extension=received;direction=Integer.compare(tag.getIntOr("Direction", 0),0);

        String receivedState=tag.getStringOr("LadderState", "");

        state=switch(receivedState){case "releasing","lowered","retracting","grounded","blocked"->receivedState;default->"rolled";};

        lastScan=Long.MIN_VALUE;limit=null;

    }

    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider access = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();
super.saveAdditional(output);writeState(tag);
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }

    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider access = input.lookup();
super.loadAdditional(input);readState(tag);}

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider access){var tag=new CompoundTag();writeState(tag);return tag;}

    @Override public void handleUpdateTag(net.minecraft.world.level.storage.ValueInput input,HolderLookup.Provider access){
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);readState(tag);}

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}

    @Override public void onDataPacket(net.minecraft.network.Connection connection,net.minecraft.world.level.storage.ValueInput input,HolderLookup.Provider access){handleUpdateTag(input,access);}

}

