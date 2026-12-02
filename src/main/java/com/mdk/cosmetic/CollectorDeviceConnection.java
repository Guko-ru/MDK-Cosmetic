package com.mdk.cosmetic;
import net.minecraft.core.*;
import net.minecraft.world.level.Level;
/** Only face contact with a casing belonging to a currently assembled memory supplies a device. */
public final class CollectorDeviceConnection {
    private CollectorDeviceConnection(){}
    public static CollectorMemoryCoreBlockEntity find(Level level,BlockPos device){
        for(var side:Direction.values()){
            var casing=device.relative(side);if(!level.hasChunkAt(casing)||!level.getBlockState(casing).is(MDKCosmetic.COLLECTOR_MEMORY_CASING.get()))continue;
            for(int y=0;y>=-4;y--)for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
                var at=casing.offset(x,y,z);if(!level.hasChunkAt(at)||!(level.getBlockEntity(at) instanceof CollectorMemoryCoreBlockEntity memory))continue;
                var center=at.above(2);if(!CollectorMemoryStructure.isCasing(casing.getX()-center.getX(),casing.getY()-center.getY(),casing.getZ()-center.getZ()))continue;
                if(CollectorMemoryStructure.ready(level,center))return memory;
            }
        }return null;
    }
}
