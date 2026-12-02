package com.mdk.cosmetic.client;

import com.mdk.cosmetic.*;
import net.neoforged.neoforge.network.PacketDistributor;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;




@net.neoforged.fml.common.EventBusSubscriber(modid = MDKCosmetic.MOD_ID, value = net.neoforged.api.distmarker.Dist.CLIENT)

public final class CollectorStyleClient {

    private record BladeData(CustomData source, int preview, int tier) {}

    private static final Map<ItemStack, BladeData> BLADE_DATA = new java.util.WeakHashMap<>();

    private static final Map<UUID, CollectorStyleNetwork.Visual> VISUALS = new HashMap<>();

    private static final java.util.ArrayDeque<net.minecraft.client.particle.Particle> OWN_PARTICLES = new java.util.ArrayDeque<>();

    private static CompoundTag data = new CompoundTag();

    private static long received;

    static long fundsError;

    private CollectorStyleClient() {}



    public static void receive(CollectorStyleNetwork.State packet) {

        if (packet.data().getBooleanOr("FundsError", false)) { fundsError = net.minecraft.util.Util.getMillis(); return; }

        if (packet.data().getBooleanOr("WheelOnly", false)) data.merge(packet.data());

        else data = packet.data();

        received = net.minecraft.util.Util.getMillis();

    }

    public static void receive(CollectorStyleNetwork.Visual packet) {

        // A local connection may bypass serialization. Never apply a render-only

        // component to the authoritative server inventory, even for a single frame.

        ItemStack main = packet.main().copy(), off = packet.off().copy();

        preview(main, packet.skin());

        preview(off, packet.offSkin());

        VISUALS.put(packet.player(), new CollectorStyleNetwork.Visual(packet.player(), packet.skin(), packet.offSkin(),

                packet.carry(), packet.effect(), main, off));

    }



    private static void preview(ItemStack stack, int appearance) {

        if (appearance > 0 && stack.is(MDKCosmetic.COLLECTOR_SWORD.get()))

            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt("StylePreview", appearance));

    }

    static void clear() { VISUALS.clear(); BLADE_DATA.clear(); OWN_PARTICLES.clear(); data = new CompoundTag(); fundsError = 0; }

    static int skin(boolean off) { return data.getIntOr(off && data.contains("OffSwordSkin") ? "OffSwordSkin" : "SwordSkin", 0); }

    public static CollectorCombatWheel.Choice favorite(int slot) { return CollectorCombatWheel.choice(data, slot); }

    static int carry() { return data.getIntOr("Carry", 0); }

    static int unlocked() { return data.getIntOr("SwordUnlocked", 0); }

    static String effect() { return data.getStringOr("Effect", ""); }

    static boolean owned(String id) { return data.getCompoundOrEmpty("Owned").getBooleanOr(id, false); }

    static boolean earned(String id) { return data.getCompoundOrEmpty("Earned").getBooleanOr(id, false); }

    public static int cooldown(int ability) {

        return Math.max(0, data.getIntOr("Cooldown" + ability, 0) - (int) ((net.minecraft.util.Util.getMillis() - received) / 50));

    }

    static void send(int action, int value) { net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorStyleNetwork.Action(action, value)); }



    public static int model(ItemStack sword, net.minecraft.world.entity.LivingEntity holder) {

        // CustomData components are immutable; Minecraft replaces the component on

        // update. Reuse those two numbers across the model override, wrist solver and

        // particle passes instead of copying an enchanted item's NBT per draw.

        CustomData source = sword.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);

        BladeData blade = BLADE_DATA.get(sword);

        if (blade == null || blade.source() != source) {

            var tag = source.copyTag();

            blade = new BladeData(source, tag.getIntOr("StylePreview", 0), CollectorSwordProgress.tier(sword));

            BLADE_DATA.put(sword, blade);

        }

        if (blade.preview() > 0) return Math.clamp(blade.preview(), 1, 4);

        if (holder != null) {

            var visual = VISUALS.get(holder.getUUID());

            if (visual != null) {

                int selected = sword == holder.getOffhandItem() ? visual.offSkin() : visual.skin();

                if (selected > 0) return selected;

            }

        }

        return blade.tier();

    }



    @net.neoforged.bus.api.SubscribeEvent

    public static void cosmeticParticles(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {

        if (!(event.getEntity() instanceof AbstractClientPlayer player) || player.isInvisible() || player.isSpectator() || !player.isAlive()) return;

        var mc = Minecraft.getInstance();

        if (mc.player == player) {

            OWN_PARTICLES.removeIf(particle -> !particle.isAlive());

            if (mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == player) {

                OWN_PARTICLES.forEach(net.minecraft.client.particle.Particle::remove);

                OWN_PARTICLES.clear();

                return;

            }

        }

        if (mc.player == null || player.distanceToSqr(mc.player) > 32 * 32) return;

        var visual = VISUALS.get(player.getUUID());

        if (visual != null && !visual.effect().isEmpty()) {

            var effect = CollectorEffectsCatalog.effect(visual.effect());

            if (effect != null) {

                var particle = effect.particle();

                boolean large = particle == net.minecraft.core.particles.ParticleTypes.SONIC_BOOM || effect.id().contains("explosion")

                        || effect.id().contains("flash") || effect.id().endsWith("shriek");

                if (player.tickCount % (large ? 60 : 8) == 0) {

                    if (particle instanceof net.minecraft.core.particles.VibrationParticleOption)

                        particle = new net.minecraft.core.particles.VibrationParticleOption(

                                new net.minecraft.world.level.gameevent.BlockPositionSource(player.blockPosition().above(2)), 16);

                    var random = player.getRandom();

                    for (int i = 0; i < (large ? 1 : 3); i++)

                        emit(player, particle, player.getX() + random.nextGaussian() * .37,

                                player.getY() + .7 + random.nextGaussian() * .32, player.getZ() + random.nextGaussian() * .37,

                                random.nextGaussian() * .025, random.nextGaussian() * .025, random.nextGaussian() * .025);

                }

            }

        }

        if (player.tickCount % 5 != 0) return;

        var chest = net.minecraft.world.entity.EquipmentSlot.CHEST;

        boolean cinder = CollectorArmorTiers.tier(player, chest) == 4 && !com.mdk.cosmetic.client.eyes.BodyClient.hidesArmor(player, chest);

        boolean blade = player.getMainHandItem().is(MDKCosmetic.COLLECTOR_SWORD.get()) && model(player.getMainHandItem(), player) == 4

                || player.getOffhandItem().is(MDKCosmetic.COLLECTOR_SWORD.get()) && model(player.getOffhandItem(), player) == 4;

        if (!cinder && !blade) return;

        double yaw = player.yBodyRot * Math.PI / 180;

        double side = (player.getRandom().nextBoolean() ? .26 : -.26);

        emit(player, net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,

                player.getX() + Math.cos(yaw) * side + Math.sin(yaw) * .16,

                player.getY() + player.getBbHeight() * .63,

                player.getZ() + Math.sin(yaw) * side - Math.cos(yaw) * .16, 0, .012, 0);

    }



    private static void emit(AbstractClientPlayer owner, net.minecraft.core.particles.ParticleOptions options,

                             double x, double y, double z, double vx, double vy, double vz) {

        var mc = Minecraft.getInstance();

        if (owner != mc.player) {

            owner.level().addParticle(options, x, y, z, vx, vy, vz);

            return;

        }

        if (mc.options.particles().get() == net.minecraft.server.level.ParticleStatus.MINIMAL) return;

        var particle = mc.particleEngine.createParticle(options, x, y, z, vx, vy, vz);

        if (particle != null) OWN_PARTICLES.add(particle);

    }



    static final class CarriedSword extends RenderLayer<net.minecraft.client.renderer.entity.state.AvatarRenderState, PlayerModel> {

        CarriedSword(AvatarRenderer<?> renderer) { super(renderer); }



        @Override public void submit(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector queue, int light, net.minecraft.client.renderer.entity.state.AvatarRenderState state, float yaw, float pitch) {
            try (var buffers = new DeferredGeometry(queue)) {

            if (!(EquipmentRenderData.actor(state) instanceof AbstractClientPlayer player)) return;

            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);

            var visual = VISUALS.get(player.getUUID());

            if (visual == null || visual.carry() == 0 || player.isInvisible() || player.isSpectator()

                    || com.mdk.cosmetic.client.eyes.FirstPersonBody.drawing(player)) return;

            int sign = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;

            renderWeapon(pose, buffers, light, player, visual.main(), visual.carry(), sign, false);

            renderWeapon(pose, buffers, light, player, visual.off(), visual.carry(), -sign, !visual.main().isEmpty());

        
            }
        }



        private void renderWeapon(com.mojang.blaze3d.vertex.PoseStack pose, com.mdk.cosmetic.client.DeferredGeometry buffers,

                int light, AbstractClientPlayer player, ItemStack sword, int placement, int side, boolean outer) {

            if (sword.isEmpty()) return;

            int appearance = sword.is(MDKCosmetic.COLLECTOR_SWORD.get()) ? model(sword, null) : 0;

            pose.pushPose();

            getParentModel().body.translateAndRotate(pose);

            var chest = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);

            boolean chestVisible = !chest.isEmpty() && !com.mdk.cosmetic.client.eyes.BodyClient.hidesArmor(player, net.minecraft.world.entity.EquipmentSlot.CHEST);

            if (placement == 1) {

                float size = appearance == 1 ? 1.24F : appearance == 4 ? .94F : 1.01F;

                pose.translate(-.46 * side, -.08, (chestVisible ? .35 : .24) + (outer ? .075 : 0));

                pose.rotate(Axis.ZP.rotationDegrees(-49 * side));
                pose.rotate(Axis.YP.rotationDegrees(90 * side));

                pose.scale(size, size, size);

            } else {

                boolean armored = chestVisible || !player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS).isEmpty();

                pose.translate((armored ? .35 : .29) * side, .58, -.19);

                pose.rotate(Axis.XP.rotationDegrees(43));
                pose.rotate(Axis.ZP.rotationDegrees(-8 * side));
                pose.rotate(Axis.YP.rotationDegrees(24 * side));

                float size = appearance == 4 ? .61F : .70F;

                pose.scale(size, size, size);

            }

            if (appearance == 0) {

                // The standard generated sword sprite rises diagonally across its tile.

                // Centre its hilt on the shoulder/hip, then let its blade hang below it.

                pose.rotate(Axis.YP.rotationDegrees(90 * side));
                pose.rotate(Axis.ZP.rotationDegrees(45 * side));

                pose.translate(.18 * side, .40, 0);

            }

            ModelSubmission.render(sword, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY,

                    pose, buffers, player.level(), player.getId());

            pose.popPose();

        }

    }

}

