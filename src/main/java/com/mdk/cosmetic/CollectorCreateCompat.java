package com.mdk.cosmetic;

import com.simibubi.create.api.packager.InventoryIdentifier;
import com.simibubi.create.api.packager.unpacking.UnpackingHandler;
import com.simibubi.create.api.registry.CreateBuiltInRegistries;
import com.simibubi.create.content.kinetics.mechanicalArm.*;
import net.createmod.catnip.math.BlockFace;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import com.mdk.cosmetic.platform.ForgeInventory.Capabilities;
import com.mdk.cosmetic.platform.ForgeInventory.RegisterCapabilitiesEvent;
import net.minecraftforge.items.IItemHandler;
import com.mdk.cosmetic.platform.RegistryBatch;
import java.util.UUID;

/** Loaded only when Create 6 is installed; no Create classes are bundled or required otherwise. */
public final class CollectorCreateCompat {
    private CollectorCreateCompat(){}
    public static void register(BusGroup bus){
        var points=RegistryBatch.create(CreateBuiltInRegistries.ARM_INTERACTION_POINT_TYPE.key(),MDKCosmetic.MOD_ID);
        points.register("collector_memory",()->new ArmInteractionPointType(){
            @Override public boolean canCreatePoint(Level l,BlockPos p,BlockState s){return s.is(MDKCosmetic.COLLECTOR_MEMORY_CORE.get())||s.is(MDKCosmetic.COLLECTOR_MEMORY_CASING.get())||s.is(CollectorAutomationRegistry.RECYCLER.get());}
            @Override public ArmInteractionPoint createPoint(Level l,BlockPos p,BlockState s){return new Point(this,l,p,s);}
        });points.register(bus);
        net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent.getBus(bus).addListener((FMLCommonSetupEvent e)->e.enqueueWork(()->{
            InventoryIdentifier.Finder finder=(l,s,face)->{var p=face.getPos();var c=l.getBlockEntity(p) instanceof CollectorMemoryCoreBlockEntity core?core:CollectorMemoryAutomation.casingCore(l,p,false);return c==null?null:new MemoryIdentity(l.dimension(),c.getBlockPos(),c.identity());};
            InventoryIdentifier.REGISTRY.register(MDKCosmetic.COLLECTOR_MEMORY_CORE.get(),finder);
            InventoryIdentifier.REGISTRY.register(MDKCosmetic.COLLECTOR_MEMORY_CASING.get(),finder);
            InventoryIdentifier.REGISTRY.register(CollectorAutomationRegistry.RECYCLER.get(),(l,s,f)->new InventoryIdentifier.Single(f.getPos()));
            UnpackingHandler unpack=(l,p,s,side,items,order,simulate)->{
                var core=l.getBlockEntity(p) instanceof CollectorMemoryCoreBlockEntity c?c:CollectorMemoryAutomation.casingCore(l,p,false);
                if(core==null||!core.automationReady())return false;
                var added=new java.util.HashMap<CollectorItemKey,Long>();
                for(var stack:items){if(stack.isEmpty())continue;var key=CollectorItemKey.of(stack);long n=added.getOrDefault(key,0L)+stack.getCount();if(n>Long.MAX_VALUE/8-CollectorMemoryAutomation.count(core,stack))return false;added.put(key,n);}
                return simulate||core.depositBatch(items);
            };
            UnpackingHandler.REGISTRY.register(MDKCosmetic.COLLECTOR_MEMORY_CORE.get(),unpack);
            UnpackingHandler.REGISTRY.register(MDKCosmetic.COLLECTOR_MEMORY_CASING.get(),unpack);
        }));
    }
    public record MemoryIdentity(ResourceKey<Level> dimension,BlockPos pos,UUID identity) implements InventoryIdentifier {
        @Override public boolean contains(BlockFace face){var p=face.getPos();var center=pos.above(2);int x=p.getX()-center.getX(),y=p.getY()-center.getY(),z=p.getZ()-center.getZ();return p.equals(pos)||Math.abs(x)<=2&&Math.abs(y)<=2&&Math.abs(z)<=2&&CollectorMemoryStructure.isCasing(x,y,z);}
    }
    private static final class Point extends ArmInteractionPoint {
        Point(ArmInteractionPointType t,Level l,BlockPos p,BlockState s){super(t,l,p,s);}
        @Override protected Vec3 getInteractionPositionVector(){return Vec3.atBottomCenterOf(pos).add(0,1,0);}
        @Override public void cycleMode(){super.cycleMode();cachedHandler=null;}
        @Override public void setLevel(Level l){super.setLevel(l);cachedHandler=null;}
        @Override protected IItemHandler getHandler(ArmBlockEntity arm){
            if(!(level instanceof ServerLevel server))return null;
            if(cachedHandler==null){Direction side=cachedState.is(CollectorAutomationRegistry.RECYCLER.get())&&mode==Mode.TAKE?Direction.DOWN:Direction.UP;
                cachedHandler=BlockCapabilityCache.create(Capabilities.ItemHandler.BLOCK,server,pos,side,()->!arm.isRemoved(),()->{});
            }return cachedHandler.getCapability();
        }
    }
}
