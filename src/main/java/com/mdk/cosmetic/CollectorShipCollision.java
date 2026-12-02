package com.mdk.cosmetic;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Integrates exact moving-voxel collision with vanilla terrain collision. */
public final class CollectorShipCollision {
    private static final ThreadLocal<Integer> VANILLA_DEPTH=ThreadLocal.withInitial(()->0);

    private CollectorShipCollision() {}

    public static void beginVanilla(){VANILLA_DEPTH.set(VANILLA_DEPTH.get()+1);}
    public static void endVanilla(){
        int depth=VANILLA_DEPTH.get()-1;
        if(depth<=0)VANILLA_DEPTH.remove();else VANILLA_DEPTH.set(depth);
    }
    public static boolean skipShapes(){return VANILLA_DEPTH.get()>0;}

    /** Native movement sees ordinary terrain; the second phase handles real rotated voxel faces. */
    public static Vec3 collide(Entity entity,Vec3 requested,Vec3 vanillaResolved){
        if(entity instanceof CollectorShipSeat || entity.noPhysics)return vanillaResolved;
        var body=entity.getBoundingBox();
        double step=entity.maxUpStep();
        var frames=CollectorShip.collisionFrames(entity.level(),body.expandTowards(requested).inflate(step+.4));
        if(frames.isEmpty())return vanillaResolved;
        Vec3 resolved=vanillaResolved;
        // A second pass handles corners between two vessels and the world after a slope/step correction.
        for(int pass=0;pass<2;pass++){
            for(var frame:frames)resolved=frame.resolve(body,resolved,step);
            var shipResolved=resolved;
            beginVanilla();
            try{
                var entities=entity.level().getEntityCollisions(entity,body.expandTowards(resolved));
                resolved=Entity.collideBoundingBox(entity,resolved,body,entity.level(),entities);
            }finally{endVanilla();}
            // A step is an up/across/down trajectory. Re-sweeping its endpoint as a straight diagonal hits its riser.
            if(resolved.distanceToSqr(shipResolved)<1.0e-14)break;
        }
        return resolved;
    }
}
