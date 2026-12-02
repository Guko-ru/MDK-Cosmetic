package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import org.joml.Vector3f;




@EventBusSubscriber(modid = MDKCosmetic.MOD_ID, value = Dist.CLIENT)

public final class CollectorBladeEffects {

    private static final DustParticleOptions AQUA = dust(.19f, .89f, 1f);

    private static final DustParticleOptions RUNE = dust(.72f, .27f, 1f);

    private static final DustParticleOptions SUN = dust(1f, .82f, .33f);

    private static final DustParticleOptions EMBER = dust(1f, .23f, .06f);



    private CollectorBladeEffects() {}



    private static DustParticleOptions dust(float r, float g, float b) {

        return new DustParticleOptions(net.minecraft.util.ARGB.colorFromFloat(1, r, g, b), .54f);

    }



    @SubscribeEvent

    public static void swing(PlayerTickEvent.Post event) {

        if (!(event.player() instanceof AbstractClientPlayer player) || !player.isSwinging() || com.mdk.cosmetic.platform.NativeSwing.elapsed(player) != 1) return;

        var viewer = Minecraft.getInstance().player;

        if (viewer == null || player.isSpectator() || player.isInvisibleTo(viewer) || player.distanceToSqr(viewer) > 32 * 32) return;

        var hand = com.mdk.cosmetic.platform.NativeSwing.hand(player);

        if (hand == null) return;

        var stack = player.getItemInHand(hand);

        if (!stack.is(MDKCosmetic.COLLECTOR_SWORD.get())) return;

        int tier = CollectorStyleClient.model(stack, player);

        var forward = player.getLookAngle();

        var right = Vec3.directionFromRotation(0, player.getYRot() + 90);

        var up = right.cross(forward);

        int side = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT) ? 1 : -1;

        var origin = player.getEyePosition().add(forward.scale(1.1)).add(right.scale(side * .38)).add(0, -.32, 0);

        for (int i = 0; i < 5; i++) {

            double t = i / 4.0;

            Vec3 offset;

            DustParticleOptions mote;

            switch (tier) {

                case 1 -> {

                    mote = AQUA;

                    offset = forward.scale(t * .43);

                }

                case 2 -> {

                    mote = RUNE;

                    offset = right.scale(side * (t - .5) * .26).add(up.scale(.21 * (1 - Math.abs(4*t - 2))));

                }

                case 3 -> {

                    mote = SUN;

                    double a = i * 2 * Math.PI / 5;

                    offset = right.scale(Math.cos(a) * .18).add(up.scale(Math.sin(a) * .18));

                }

                default -> {

                    mote = EMBER;

                    offset = right.scale(side * (t - .5) * .55).add(up.scale(.18 * t + (i % 2) * .11));

                }

            }

            var at = origin.add(offset);

            player.level().addParticle(mote, at.x, at.y, at.z, 0, 0, 0);

        }

    }

}

