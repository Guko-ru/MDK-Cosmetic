package com.mdk.cosmetic.client;

import net.minecraft.client.renderer.rendertype.RenderTypes;

import com.mdk.cosmetic.CollectorShipGlueRegion;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.MysteryBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;


/** A local construction aid. All queries use loaded chunks or a client hull snapshot. */

@EventBusSubscriber(modid=MDKCosmetic.MOD_ID,value=Dist.CLIENT)

public final class MysteryAttachmentPreview {

    private static final int RANGE=14, MAX_OUTLINES=32;

    static boolean enabled=true;

    private static Preview preview;

    private record Zone(BlockPos pos,int radius,boolean relay) {

        AABB bounds(Set<BlockPos> stops,Map<BlockPos,Integer> active){

            return (relay ? CollectorShipGlueRegion.relay(pos,radius,at->active.getOrDefault(at,0))

                    : CollectorShipGlueRegion.around(pos,radius,stops::contains)).bounds();

        }

    }

    private record Outline(Zone zone,AABB bounds){}

    private record Preview(ClientLevel level,UUID ship,Outline proposed,List<Outline> neighbors){}

    private static final class Nearest {

        private final BlockPos center;

        private final PriorityQueue<Zone> zones;

        private final Set<BlockPos> stops=new HashSet<>();

        private final Map<BlockPos,Integer> active=new HashMap<>();

        Nearest(BlockPos center) {

            this.center=center;

            zones=new PriorityQueue<>(MAX_OUTLINES,Comparator.comparingDouble((Zone z)->z.pos.distSqr(center)).reversed());

        }

        void accept(BlockPos pos,MysteryBlocks.Skin skin) {

            if(nearby(pos,center,RANGE+5)) {

                if(skin.isStatic())stops.add(pos.immutable());

                else active.put(pos.immutable(),skin.radius());

            }

            if(!nearby(pos,center,RANGE))return;

            if(zones.size()==MAX_OUTLINES) {

                if(zones.element().pos.distSqr(center)<=pos.distSqr(center))return;

                zones.remove();

            }

            zones.add(new Zone(pos,skin.radius(),skin.isStatic()));

        }

    }

    private MysteryAttachmentPreview(){}



    static boolean nearby(BlockPos a,BlockPos b,int range) {

        return Math.abs(a.getX()-b.getX())<=range && Math.abs(a.getY()-b.getY())<=range && Math.abs(a.getZ()-b.getZ())<=range;

    }

    private static boolean tool(ItemStack stack) {

        return stack.getItem() instanceof BlockItem item && MysteryBlocks.isMystery(item.getBlock());

    }



    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {

        var mc=Minecraft.getInstance();

        if(!enabled || mc.level==null || mc.player==null || mc.gui.screen()!=null){preview=null;return;}

        var held=mc.player.getMainHandItem();

        if(!tool(held))held=mc.player.getOffhandItem();

        if(!tool(held)){preview=null;return;}

        if(preview!=null && preview.level==mc.level && mc.player.tickCount%4!=0)return;

        var eye=mc.player.getEyePosition();

        var end=eye.add(mc.player.getLookAngle().scale(mc.player.blockInteractionRange()));

        var ground=mc.level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,mc.player));

        var deck=CollectorShipRenderer.pick(eye,end);

        var settings=MysteryBlocks.attachment(held);

        UUID ship=null;

        Zone proposed=null;

        if(deck!=null && (ground.getType()==HitResult.Type.MISS ||

                eye.distanceToSqr(deck.hit())<eye.distanceToSqr(ground.getLocation()))) {

            ship=deck.id();

            proposed=new Zone(deck.relative().relative(deck.face()),settings.radius(),settings.isStatic());

        } else if(ground.getType()==HitResult.Type.BLOCK) {

            var hand=held==mc.player.getMainHandItem() ? net.minecraft.world.InteractionHand.MAIN_HAND : net.minecraft.world.InteractionHand.OFF_HAND;

            var context=new net.minecraft.world.item.context.BlockPlaceContext(mc.player,hand,held,ground);

            proposed=new Zone(context.getClickedPos(),settings.radius(),settings.isStatic());

        }

        BlockPos center=proposed==null ? mc.player.blockPosition() : proposed.pos;

        var nearest=new Nearest(center);

        if(ship!=null) {

            CollectorShipRenderer.nearbyMysteryAnchors(ship,center,RANGE+5,nearest::accept);

        } else {

            for(int cx=(center.getX()-RANGE-5)>>4;cx<=(center.getX()+RANGE+5)>>4;cx++)

                for(int cz=(center.getZ()-RANGE-5)>>4;cz<=(center.getZ()+RANGE+5)>>4;cz++) {

                    var chunk=mc.level.getChunkSource().getChunk(cx,cz,ChunkStatus.FULL,false);

                    if(chunk==null)continue;

                    for(var be:chunk.getBlockEntities().values()) {

                        if(be instanceof MysteryBlocks.Skin skin)nearest.accept(be.getBlockPos(),skin);

                    }

                }

        }

        if(proposed!=null) {

            if(proposed.relay())nearest.stops.add(proposed.pos());

            else nearest.active.put(proposed.pos(),proposed.radius());

        }

        var focus=proposed==null ? null : new Outline(proposed,proposed.bounds(nearest.stops,nearest.active));

        var neighbors=nearest.zones.stream().map(zone->new Outline(zone,zone.bounds(nearest.stops,nearest.active))).toList();

        preview=new Preview(mc.level,ship,focus,neighbors);

    }



    @SubscribeEvent public static void render(net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterOpaqueFeatures event) {

        if((!(event instanceof RenderLevelStageEvent.AfterOpaqueFeatures)) || preview==null || !enabled)return;

        var mc=Minecraft.getInstance();

        if(mc.level!=preview.level || mc.gui.screen()!=null || mc.gui.hud.isHidden())return;

        var poses=com.mdk.cosmetic.client.RenderStagePoses.poses(event);

        var camera=net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position();

        poses.pushPose();

        poses.translate(-camera.x,-camera.y,-camera.z);

        if(preview.ship!=null){

            var shipPose=CollectorShipRenderer.renderPose(preview.ship);

            if(shipPose==null){poses.popPose();return;}

            var origin=shipPose.center();

            poses.translate(origin.x,origin.y,origin.z);

            poses.mulPose(shipPose.rotation());

            poses.translate(-.5,-.5,-.5);

        }

        var buffers = new com.mdk.cosmetic.client.DeferredGeometry(com.mdk.cosmetic.client.DeferredGeometry.worldQueue());

        var lines=buffers.getBuffer(RenderTypes.lines());

        var focus=preview.proposed==null ? null : preview.proposed.bounds();

        for(var outline:preview.neighbors) {

            var zone=outline.zone();

            var bounds=outline.bounds();

            if(focus==null)box(poses,lines,bounds,.46F,.72F,1,.5F);

            else if(focus.intersects(bounds)) {

                box(poses,lines,bounds,.24F,.86F,.52F,.72F);

                box(poses,lines,focus.intersect(bounds).deflate(.035),.52F,1,.64F,.78F);

            } else box(poses,lines,bounds,.96F,.48F,.4F,.48F);

            drawStops(poses,lines,zone,bounds);

            if(zone.relay)box(poses,lines,new AABB(zone.pos).inflate(.018),.8F,.49F,1,.95F);

        }

        if(focus!=null) {

            box(poses,lines,focus.inflate(.014),1,.8F,.27F,.98F);

            drawStops(poses,lines,preview.proposed.zone(),focus);

            box(poses,lines,new AABB(preview.proposed.zone().pos()).inflate(.008),1,.8F,.27F,.95F);

        }

        buffers.flush(RenderTypes.lines());

        poses.popPose();

    }



    private static void drawStops(PoseStack pose,VertexConsumer lines,Zone zone,AABB bounds) {

        var original=new AABB(zone.pos).inflate(zone.radius());

        for(var direction:net.minecraft.core.Direction.values()) {

            boolean positive=direction.getAxisDirection()==net.minecraft.core.Direction.AxisDirection.POSITIVE;

            var axis=direction.getAxis();

            double cut=positive ? bounds.max(axis) : bounds.min(axis);

            double before=positive ? original.max(axis) : original.min(axis);

            if(cut==before)continue;

            AABB face=switch(axis) {

                case X -> new AABB(cut-.015,bounds.minY,bounds.minZ,cut+.015,bounds.maxY,bounds.maxZ);

                case Y -> new AABB(bounds.minX,cut-.015,bounds.minZ,bounds.maxX,cut+.015,bounds.maxZ);

                case Z -> new AABB(bounds.minX,bounds.minY,cut-.015,bounds.maxX,bounds.maxY,cut+.015);

            };

            box(pose,lines,face,.91F,.47F,1,.92F);

        }

    }



    private static void box(PoseStack pose,VertexConsumer lines,AABB bounds,float r,float g,float b,float a) {

        com.mdk.cosmetic.client.SurveyLines.drawBox(pose.last(),lines,bounds,r,g,b,a);

    }

}

