package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorShipSeat;
import com.mdk.cosmetic.CollectorShipPose;
import com.mdk.cosmetic.CollectorShipView;
import com.mdk.cosmetic.CollectorShipViewBlockEntity;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;

/** Local presentation only. Native perspective cycling is unchanged whenever the helm is not in use. */
public final class CollectorShipViewClient {
    public record Frame(Vec3 position,float yaw,float pitch){}
    private static UUID selected,ship;
    private static net.minecraft.core.BlockPos lensCell;
    private static float originYaw,originPitch;
    private static final double DISTANCE=8;
    private CollectorShipViewClient(){}

    public static void register(BusGroup bus){
        net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers.BUS.addListener((EntityRenderersEvent.RegisterRenderers event)->event.registerBlockEntityRenderer(CollectorShipView.ENTITY.get(),CollectorShipViewRenderer::new));
        CollectorShipViewRenderer.registerModels(bus);
        net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener((ClientTickEvent.Post event)->tick());
        net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut.BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event)->clear(false));
    }

    private static UUID pilotedShip(){
        var player=Minecraft.getInstance().player;
        return CollectorShipScreen.steering() && player!=null && player.getVehicle() instanceof CollectorShipSeat seat ? seat.ship() : null;
    }
    private static List<CollectorShipView.CameraPoint> active(UUID id){
        return id==null?List.of():CollectorShipRenderer.viewPoints(id).stream().filter(CollectorShipView.CameraPoint::active).toList();
    }

    /** Called once for the actual perspective key press, before native key mappings queue a second cycle. */
    public static boolean cycle(){
        var game=Minecraft.getInstance();var id=pilotedShip();
        if(id==null || game.gui.screen()!=null)return false;
        var points=active(id);
        if(selected!=null){
            int index=-1;for(int i=0;i<points.size();i++)if(points.get(i).identity().equals(selected)){index=i;break;}
            if(index<0 || index+1>=points.size()){clear(true);return true;}
            select(id,points.get(index+1));return true;
        }
        switch(game.options.getCameraType()){
            case FIRST_PERSON->game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case THIRD_PERSON_BACK->game.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case THIRD_PERSON_FRONT->{if(points.isEmpty())game.options.setCameraType(CameraType.FIRST_PERSON);else select(id,points.getFirst());}
        }
        game.levelRenderer.invalidateCompiledGeometry(game.level, game.options, game.gameRenderer.mainCamera(), game.getBlockColors());
        return true;
    }

    private static void select(UUID id,CollectorShipView.CameraPoint point){
        var game=Minecraft.getInstance();ship=id;selected=point.identity();lensCell=point.relative();
        originYaw=game.player.getYRot();originPitch=game.player.getXRot();
        game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        game.levelRenderer.invalidateCompiledGeometry(game.level, game.options, game.gameRenderer.mainCamera(), game.getBlockColors());
    }
    private static void clear(boolean firstPerson){
        boolean changed=selected!=null;selected=ship=null;lensCell=null;
        var game=Minecraft.getInstance();
        if(firstPerson && game.player!=null){game.options.setCameraType(CameraType.FIRST_PERSON);if(game.level!=null)game.levelRenderer.invalidateCompiledGeometry(game.level, game.options, game.gameRenderer.mainCamera(), game.getBlockColors());}
        else if(changed && game.level!=null)game.levelRenderer.invalidateCompiledGeometry(game.level, game.options, game.gameRenderer.mainCamera(), game.getBlockColors());
    }
    private static void tick(){
        if(selected==null)return;
        var game=Minecraft.getInstance();var id=pilotedShip();
        if(id==null || !id.equals(ship)){clear(true);return;}
        var view=CollectorShipRenderer.observer(id,lensCell);
        if(view==null || !selected.equals(view.identity()) || !view.active()){
            clear(true);if(game.player!=null)game.player.sendOverlayMessage(Component.translatable("screen.mdkcosmetic.ship.view_unavailable"));
        }
    }

    /** The same interpolated hull frame is used for both the observer's lens and its external camera. */
    public static Frame frame(float partial){
        var game=Minecraft.getInstance();
        if(selected==null || game.player==null || game.level==null)return null;
        var id=pilotedShip();
        if(id==null || !id.equals(ship)){clear(true);return null;}
        var view=CollectorShipRenderer.observer(id,lensCell);
        if(view==null || !selected.equals(view.identity()) || !view.active()){clear(true);return null;}
        // Orbit in the lens's local frame. Pitch, roll and translation then move the whole rig together.
        float yaw=view.facing().toYRot()+180+Mth.wrapDegrees(game.player.getYRot()-originYaw);
        float pitch=Math.clamp(15+game.player.getXRot()-originPitch,-75,75);
        var pose=CollectorShipRenderer.renderPose(id);var bounds=CollectorShipRenderer.localBounds(id);
        if(pose==null||bounds==null)return null;
        var localStart=view.cameraLocal(lensCell);
        var localDirection=Vec3.directionFromRotation(pitch,yaw).reverse();
        var start=pose.toWorld(localStart);
        var wanted=pose.toWorld(localStart.add(localDirection.scale(DISTANCE)));
        // A lens on a deck or behind a rail is an observation anchor, not a collision pivot.
        // Keep the camera beyond its own hull; only terrain and other vessels can shorten the external arm.
        var envelope=bounds.inflate(.45);
        var worldBounds=pose.bounds(envelope);
        for(int attempt=0;attempt<9;attempt++){
            var raised=attempt==0?wanted:new Vec3(wanted.x,Math.max(wanted.y,worldBounds.maxY+.6)+(attempt-1)*2,wanted.z);
            var ray=raised.subtract(start);double length=ray.length();if(length<1E-6)continue;ray=ray.scale(1/length);
            var localRay=attempt==0?localDirection:pose.toLocal(start.add(ray)).subtract(localStart);
            double outside=exitDistance(envelope,localStart,localRay);
            length=Math.max(length,outside+.8);
            var end=start.add(ray.scale(length));
            var clipStart=start.add(ray.scale(outside+.03));
            var right=new Vec3(ray.z,0,-ray.x).normalize();
            double distance=length;
            for(double side:new double[]{-.16,.16})for(double vertical:new double[]{-.16,.16}){
                var offset=right.scale(side).add(0,vertical,0);
                var from=clipStart.add(offset);var to=end.add(offset);
                var terrain=game.level.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,game.player));
                if(terrain.getType()!=HitResult.Type.MISS)distance=Math.min(distance,outside+.03+from.distanceTo(terrain.getLocation())-.25);
                var vessel=CollectorShipRenderer.pick(from,to,id);
                if(vessel!=null)distance=Math.min(distance,outside+.03+from.distanceTo(vessel.hit())-.25);
            }
            if(distance<outside+.22)continue;
            var camera=start.add(ray.scale(distance));
            // The game injects current-tick hull collisions into this vanilla query. The camera
            // has already checked hulls in render space; checking the carrier again at its future
            // physics position alternates the normal orbit and a raised fallback at speed.
            com.mdk.cosmetic.CollectorShipCollision.beginVanilla();
            boolean inTerrain;
            try{inTerrain=game.level.getBlockCollisions(null,new AABB(camera,camera).inflate(.18)).iterator().hasNext();}
            finally{com.mdk.cosmetic.CollectorShipCollision.endVanilla();}
            if(inTerrain)continue;
            var look=start.subtract(camera).normalize();
            return new Frame(camera,(float)Math.toDegrees(Math.atan2(-look.x,look.z)),(float)-Math.toDegrees(Math.asin(Math.clamp(look.y,-1,1))));
        }
        // A solid terrain enclosure has no usable exterior view. Return to the safe native pilot camera.
        clear(true);return null;
    }
    /** Last intersection along a unit ray, or zero when the carrier envelope is not crossed. */
    private static double exitDistance(AABB box,Vec3 origin,Vec3 direction){
        double enter=0,exit=Double.POSITIVE_INFINITY;
        double[] at={origin.x,origin.y,origin.z},delta={direction.x,direction.y,direction.z};
        double[] low={box.minX,box.minY,box.minZ},high={box.maxX,box.maxY,box.maxZ};
        for(int axis=0;axis<3;axis++){
            if(Math.abs(delta[axis])<1E-8){if(at[axis]<low[axis]||at[axis]>high[axis])return 0;continue;}
            double a=(low[axis]-at[axis])/delta[axis],b=(high[axis]-at[axis])/delta[axis];
            enter=Math.max(enter,Math.min(a,b));exit=Math.min(exit,Math.max(a,b));
            if(exit<enter)return 0;
        }
        return Double.isFinite(exit)?Math.max(0,exit):0;
    }
    public static boolean custom(){return selected!=null;}
    static UUID selectedView(){return selected;}
}
