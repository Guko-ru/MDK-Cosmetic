package com.mdk.cosmetic.client;

import net.minecraft.client.renderer.rendertype.RenderTypes;

import com.mdk.cosmetic.CollectorShipSeat;
import com.mdk.cosmetic.MDKCosmetic;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;




/** Real-size hands share the helm's world projection, including when the pilot looks away. */

@EventBusSubscriber(modid=MDKCosmetic.MOD_ID,value=Dist.CLIENT)

public final class CollectorShipPilotHands {

    private record Forearms(ModelPart left,ModelPart right,ModelPart leftSleeve,ModelPart rightSleeve) {}

    private static final Forearms STANDARD=build(false),SLIM=build(true);

    private CollectorShipPilotHands() {}



    /** The upper arm sits beside the first-person camera; drawing it would fill the view on a side glance. */

    private static Forearms build(boolean slim){

        var mesh=new MeshDefinition();var root=mesh.getRoot();float width=slim ? 3 : 4;

        float rightX=slim ? -2 : -3;

        root.addOrReplaceChild("left",CubeListBuilder.create().texOffs(32,54).addBox(-1,4,-2,width,6,4),PartPose.ZERO);

        root.addOrReplaceChild("right",CubeListBuilder.create().texOffs(40,22).addBox(rightX,4,-2,width,6,4),PartPose.ZERO);

        root.addOrReplaceChild("left_sleeve",CubeListBuilder.create().texOffs(48,54).addBox(-1,4,-2,width,6,4,new CubeDeformation(.25F)),PartPose.ZERO);

        root.addOrReplaceChild("right_sleeve",CubeListBuilder.create().texOffs(40,38).addBox(rightX,4,-2,width,6,4,new CubeDeformation(.25F)),PartPose.ZERO);

        var baked=LayerDefinition.create(mesh,64,64).bakeRoot();

        return new Forearms(baked.getChild("left"),baked.getChild("right"),baked.getChild("left_sleeve"),baked.getChild("right_sleeve"));

    }



    @SubscribeEvent

    public static void render(RenderLevelStageEvent.AfterOpaqueFeatures event){

        if((!(event instanceof RenderLevelStageEvent.AfterOpaqueFeatures)))return;

        var game=Minecraft.getInstance();var player=game.player;

        if(player==null || game.level==null || game.gui.hud.isHidden() || !game.options.getCameraType().isFirstPerson()

                || game.getCameraEntity()!=player || player.isInvisible() || !(player.getVehicle() instanceof CollectorShipSeat seat))return;

        float partial=net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);

        var frame=CollectorShipRenderer.renderPose(seat.ship());

        if(frame==null)return;

        var at=frame.toWorld(seat.local()).subtract(net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position());

        @SuppressWarnings("unchecked")
        var renderer = (net.minecraft.client.renderer.entity.player.AvatarRenderer<net.minecraft.client.player.AbstractClientPlayer>) (Object)
                game.getEntityRenderDispatcher().getRenderer(player);

        var model=renderer.getModel();

        var state = renderer.createRenderState(player, partial);

        state.walkAnimationPos = state.walkAnimationSpeed = 0;

        state.xRot = state.yRot = 0;

        model.setupAnim(state);

        var hands=player.getSkin().model()==net.minecraft.world.entity.player.PlayerModelType.SLIM ? SLIM : STANDARD;

        hands.left.loadPose(model.leftArm.storePose());hands.right.loadPose(model.rightArm.storePose());

        hands.leftSleeve.loadPose(model.leftArm.storePose());hands.rightSleeve.loadPose(model.rightArm.storePose());

        var pose=com.mdk.cosmetic.client.RenderStagePoses.poses(event);pose.pushPose();

        pose.translate(at.x,at.y,at.z);

        pose.rotate(frame.rotation());
        pose.rotate(Axis.YP.rotationDegrees(180-seat.localYaw()));

        pose.scale(-1,-1,1);pose.translate(0,-1.501,0);

        var skin=player.getSkin().body().texturePath();

        var buffers = new com.mdk.cosmetic.client.DeferredGeometry(com.mdk.cosmetic.client.DeferredGeometry.worldQueue());

        int light=game.getEntityRenderDispatcher().getPackedLightCoords(player,partial);

        var arms=buffers.getBuffer(RenderTypes.entitySolid(skin));

        hands.left.render(pose,arms,light,OverlayTexture.NO_OVERLAY);

        hands.right.render(pose,arms,light,OverlayTexture.NO_OVERLAY);

        var sleeves=buffers.getBuffer(RenderTypes.entityTranslucent(skin));

        if(player.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.LEFT_SLEEVE))hands.leftSleeve.render(pose,sleeves,light,OverlayTexture.NO_OVERLAY);

        if(player.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.RIGHT_SLEEVE))hands.rightSleeve.render(pose,sleeves,light,OverlayTexture.NO_OVERLAY);

        buffers.close();
        pose.popPose();

    }

}

