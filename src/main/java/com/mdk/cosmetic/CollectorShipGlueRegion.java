package com.mdk.cosmetic;

import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/** Inclusive block coordinates. A static block on a cardinal ray caps the whole corresponding face. */
public record CollectorShipGlueRegion(int minX,int minY,int minZ,int maxX,int maxY,int maxZ) {
    public static CollectorShipGlueRegion around(BlockPos center,int radius,Predicate<BlockPos> stop) {
        int west=reach(center,radius,Direction.WEST,stop),east=reach(center,radius,Direction.EAST,stop);
        int below=reach(center,radius,Direction.DOWN,stop),above=reach(center,radius,Direction.UP,stop);
        int north=reach(center,radius,Direction.NORTH,stop),south=reach(center,radius,Direction.SOUTH,stop);
        return new CollectorShipGlueRegion(center.getX()-west,center.getY()-below,center.getZ()-north,
                center.getX()+east,center.getY()+above,center.getZ()+south);
    }

    /** A relay that caps a glue face can still join anchors toward the interior. */
    public static CollectorShipGlueRegion relay(BlockPos center,int radius,ToIntFunction<BlockPos> activeRadius) {
        int west=relayReach(center,radius,Direction.WEST,activeRadius);
        int east=relayReach(center,radius,Direction.EAST,activeRadius);
        int below=relayReach(center,radius,Direction.DOWN,activeRadius);
        int above=relayReach(center,radius,Direction.UP,activeRadius);
        int north=relayReach(center,radius,Direction.NORTH,activeRadius);
        int south=relayReach(center,radius,Direction.SOUTH,activeRadius);
        return new CollectorShipGlueRegion(center.getX()-west,center.getY()-below,center.getZ()-north,
                center.getX()+east,center.getY()+above,center.getZ()+south);
    }

    private static int reach(BlockPos center,int radius,Direction direction,Predicate<BlockPos> stop) {
        for(int distance=1;distance<radius;distance++)if(stop.test(center.relative(direction,distance)))return distance;
        return radius;
    }
    private static int relayReach(BlockPos center,int radius,Direction outward,ToIntFunction<BlockPos> activeRadius) {
        var inward=outward.getOpposite();
        for(int distance=1;distance<5;distance++)if(activeRadius.applyAsInt(center.relative(inward,distance))>distance)return 0;
        return radius;
    }

    public AABB bounds() { return new AABB(minX,minY,minZ,maxX+1,maxY+1,maxZ+1); }

    boolean contains(BlockPos at) {
        int x=at.getX(),y=at.getY(),z=at.getZ();
        return x>=minX && x<=maxX && y>=minY && y<=maxY && z>=minZ && z<=maxZ;
    }

    boolean intersects(CollectorShipGlueRegion other) {
        return minX<=other.maxX && maxX>=other.minX && minY<=other.maxY && maxY>=other.minY
                && minZ<=other.maxZ && maxZ>=other.minZ;
    }

    public boolean caps(BlockPos at,int radius,BlockPos other) {
        return minX>at.getX()-radius && other.getX()<minX || maxX<at.getX()+radius && other.getX()>maxX
                || minY>at.getY()-radius && other.getY()<minY || maxY<at.getY()+radius && other.getY()>maxY
                || minZ>at.getZ()-radius && other.getZ()<minZ || maxZ<at.getZ()+radius && other.getZ()>maxZ;
    }
}
