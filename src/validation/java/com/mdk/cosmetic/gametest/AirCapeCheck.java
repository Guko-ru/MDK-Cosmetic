package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyMotionLibrary;
import com.mdk.cosmetic.client.eyes.BodyRig;
import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;

final class AirCapeCheck {
    private AirCapeCheck() {}

    static void run(Minecraft client) {
        var skin = client.player.getSkin();
        var capeSkin = new PlayerSkin(skin.texture(), skin.textureUrl(), skin.texture(), null, skin.model(), false);
        var actor = new RemotePlayer(client.level, new GameProfile(UUID.randomUUID(), "CapePose")) {
            { getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, (byte)127); }
            @Override public PlayerSkin getSkin() { return capeSkin; }
        };
        var renderer=(PlayerRenderer)client.getEntityRenderDispatcher().getRenderer(actor);
        var model=renderer.getModel();
        var cape=new CapeLayer(renderer);
        var clip=BodyMotionLibrary.all().get("contact/furnace_open");
        try {
            var preview=BodyClient.class.getDeclaredMethod("preview",LivingEntity.class,int.class,BodyMotionLibrary.Clip.class,float.class);
            preview.setAccessible(true);
            preview.invoke(null,actor,BodyNetwork.ALL,clip,.42f);
            model.setupAnim(actor,0,0,20,0,0);
            var posed=new Positions();
            cape.render(new PoseStack(), type->posed,15728880,actor,0,0,.5f,20,0,0);
            var clear=BodyRig.class.getDeclaredMethod("clearCape",HumanoidModel.class);
            clear.setAccessible(true);
            clear.invoke(null,model);
            var rigid=new Positions();
            cape.render(new PoseStack(),type->rigid,15728880,actor,0,0,.5f,20,0,0);
            float displacement = posed.center().distance(rigid.center());
            if(posed.count!=24 || rigid.count!=24 || displacement<.04f || displacement>.9f)
                throw new AssertionError("Cape layer displacement="+displacement+" vertices="+posed.count);
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_AIR_CAPE_OK vertices={} torsoDisplacement={}",posed.count,displacement);
        } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
        finally {
            try {var clear=BodyClient.class.getDeclaredMethod("clearPreview");clear.setAccessible(true);clear.invoke(null);}
            catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
        }
    }

    private static final class Positions implements VertexConsumer {
        int count;
        final Vector3f sum=new Vector3f();
        Vector3f center(){return count==0 ? new Vector3f() : new Vector3f(sum).div(count);}
        public VertexConsumer addVertex(float x,float y,float z){count++;sum.add(x,y,z);return this;}
        public VertexConsumer setColor(int r,int g,int b,int a){return this;}
        public VertexConsumer setUv(float u,float v){return this;}
        public VertexConsumer setUv1(int u,int v){return this;}
        public VertexConsumer setUv2(int u,int v){return this;}
        public VertexConsumer setNormal(float x,float y,float z){return this;}
    }
}
