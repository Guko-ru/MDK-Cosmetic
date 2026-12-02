package com.mdk.cosmetic.client;

import com.mdk.cosmetic.progression.VoidIslands;
import com.mdk.cosmetic.progression.VoidTrader;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;




@EventBusSubscriber(modid = "mdkcosmetic", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)

public final class VoidTraderRenderer extends HumanoidMobRenderer<VoidTrader, HumanoidActorState<VoidTrader>, VoidTraderRenderer.Body> {

    private static final ResourceLocation SKIN =

            ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "textures/entity/void_trader.png");



    @SubscribeEvent

    public static void register(EntityRenderersEvent.RegisterRenderers event) {

        event.registerEntityRenderer(VoidIslands.SHARD.get(), ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, .6f, true));

        event.registerEntityRenderer(VoidIslands.TRADER.get(), VoidTraderRenderer::new);

    }



    private VoidTraderRenderer(EntityRendererProvider.Context context) {

        super(context, new Body(context.bakeLayer(ModelLayers.PLAYER)), .28f);

        addLayer(new HumanoidArmorLayer<>(this,

                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),

                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getEquipmentRenderer()));

    }



    @Override public HumanoidActorState<VoidTrader> createRenderState() { return new HumanoidActorState<>(); }



    @Override public void extractRenderState(VoidTrader entity, HumanoidActorState<VoidTrader> state, float partialTick) {

        super.extractRenderState(entity, state, partialTick);

        state.capture(entity, partialTick);

    }



    @Override public ResourceLocation getTextureLocation(HumanoidActorState<VoidTrader> state) {

        return SKIN;

    }



    static final class Body extends HumanoidModel<HumanoidActorState<VoidTrader>> {

        Body(ModelPart root) {

            super(root);

        }



        @Override public void setupAnim(HumanoidActorState<VoidTrader> state) {

            float walkSpeed = state.walkAnimationSpeed;

            state.walkAnimationSpeed = 0;

            try {

                super.setupAnim(state);

            } finally {

                state.walkAnimationSpeed = walkSpeed;

            }

            VoidTrader entity = state.entity();

            float age = state.ageInTicks;

            float drift = Mth.sin(age * .065f);

            rightLeg.xRot = .15f + drift * .10f;

            leftLeg.xRot = .23f - drift * .08f;

            body.xRot = -.04f;

            rightArm.zRot = .17f + drift * .033f;

            leftArm.zRot = -.17f - drift * .033f;

            if (entity.combatStance() != 0) {

                float speed = entity.combatStance()==2 ? .81f : .30f;

                body.xRot = speed;

                rightLeg.xRot = .34f + drift*.12f;

                leftLeg.xRot = .66f - drift*.12f;

                rightArm.xRot = entity.combatStance()==3 ? -1.58f : -.86f;

                leftArm.xRot = entity.combatStance()==2 ? -1.31f : -.58f;

                rightArm.zRot = .42f;

                leftArm.zRot = -.56f;

            }

            hat.copyFrom(head);

        }

    }

}

