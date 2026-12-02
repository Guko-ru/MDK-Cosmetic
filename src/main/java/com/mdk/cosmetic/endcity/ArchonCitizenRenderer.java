package com.mdk.cosmetic.endcity;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.HumanoidActorState;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;




@EventBusSubscriber(modid=MDKCosmetic.MOD_ID,value=Dist.CLIENT)

public final class ArchonCitizenRenderer extends HumanoidMobRenderer<ArchonCitizen,HumanoidActorState<ArchonCitizen>,ArchonCitizenRenderer.Body> {

    private static final ResourceLocation SKIN = EndCityRegistry.id("textures/entity/archon_citizen.png");



    @SubscribeEvent

    public static void register(EntityRenderersEvent.RegisterRenderers event) {

        event.registerEntityRenderer(EndCityRegistry.CITIZEN.get(), ArchonCitizenRenderer::new);

    }



    private ArchonCitizenRenderer(EntityRendererProvider.Context context) {

        super(context, new Body(context.bakeLayer(ModelLayers.PLAYER)), .48f);

        addLayer(new HumanoidArmorLayer<>(this,

                net.minecraft.client.renderer.entity.ArmorModelSet.bake(net.minecraft.client.model.geom.ModelLayers.PLAYER_ARMOR, context.getModelSet(), net.minecraft.client.model.HumanoidModel::new), context.getEquipmentRenderer()));

        addLayer(new ItemInHandLayer<>(this));

    }



    @Override public HumanoidActorState<ArchonCitizen> createRenderState() { return new HumanoidActorState<>(); }



    @Override public void extractRenderState(ArchonCitizen citizen, HumanoidActorState<ArchonCitizen> state, float partialTick) {

        super.extractRenderState(citizen, state, partialTick);

        state.capture(citizen, partialTick);

    }



    @Override public ResourceLocation getTextureLocation(HumanoidActorState<ArchonCitizen> state) { return SKIN; }



    static final class Body extends HumanoidModel<HumanoidActorState<ArchonCitizen>> {

        Body(ModelPart root) { super(root); }



        @Override public void setupAnim(HumanoidActorState<ArchonCitizen> state) {

            super.setupAnim(state);

            ArchonCitizen citizen = state.entity();

            float attackTime = state.attackTime;

            if (citizen.role().worker() && attackTime > 0) {

                float contact = Mth.sin(attackTime*Mth.PI);

                body.xRot += contact*.31f;

                head.xRot += contact*.13f;

                rightArm.xRot -= contact*.47f;

                leftArm.xRot += contact*.26f;

                rightLeg.xRot -= contact*.12f;

                leftLeg.xRot -= contact*.12f;

            }

            hat.loadPose(head.storePose());

        }

    }

}

