package com.mdk.cosmetic.client.eyes;

import com.mdk.cosmetic.mixin.ForgeClientInputAccess;
import com.mdk.cosmetic.CollectorInteractionMotion.Action;
import com.mdk.cosmetic.CollectorInteractionMotion.Motion;
import com.mdk.cosmetic.CollectorInteractionMotion;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.CollectorShipRenderer;
import com.mdk.cosmetic.eyes.BodyNetwork.Feature;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;




/** Projected hand contacts and a short, cancellable approach using normal client movement. */

@EventBusSubscriber(modid = MDKCosmetic.MOD_ID, value = Dist.CLIENT)

public final class BodyInteractions {

    public record Contact(Motion motion, float progress, Vec3 target, InteractionHand hand, float blend) {}

    private record Move(Action action, long start, int duration, ItemStack prop) {}

    private record Active(Move current, Move outgoing, long receivedAt) {

        float mix(long now, float partialTick) {

            return outgoing == null ? 1 : BodyMotionState.ease(((now - receivedAt) + partialTick) / 5);

        }

    }

    private record Approach(BlockHitResult hit, Block block, Vec3 point, Vec3 origin, float yaw, float pitch, long endTick) {}



    private static final Map<UUID, Active> ACTIVE = new HashMap<>();

    private static Approach approach;



    private BodyInteractions() {}



    public static void receive(Action action) {

        var world = Minecraft.getInstance().level;

        if (world == null || !world.dimension().identifier().equals(action.dimension())) return;

        long now = world.getGameTime();

        var active = ACTIVE.get(action.actor());

        var previous = active == null ? null : active.current();

        if (previous != null && (previous.action().start() > action.start()

                || previous.action().start() == action.start() && previous.action().revision() >= action.revision())) return;

        var clip = BodyMotionLibrary.get(BodyMotionLibrary.Group.CONTACT, action.motion().name().toLowerCase(Locale.ROOT));

        var next = new Move(action, Math.clamp(action.start(), now - 4, now), clip.duration(),

                action.prop() == null ? ItemStack.EMPTY : new ItemStack(action.prop()));

        var outgoing = active != null && active.mix(now, 0) < .5f ? active.outgoing() : previous;

        if (outgoing != null && now - outgoing.start() >= outgoing.duration()) outgoing = null;

        ACTIVE.put(action.actor(), new Active(next, outgoing, now));

    }



    public static Contact pose(AbstractClientPlayer player, float partialTick) {

        var active = ACTIVE.get(player.getUUID());

        if (active == null || !allowsBlockActions(player) || !player.isAlive() || player.isSleeping()

                || player.isPassenger() || player.isSwimming() || player.isFallFlying()) return null;

        return contact(player, partialTick, active.current(), active.mix(player.level().getGameTime(), partialTick));

    }



    static Contact outgoingPose(AbstractClientPlayer player, float partialTick) {

        // The current contact already checked that the player can act.

        var active = ACTIVE.get(player.getUUID());

        if (active == null || active.outgoing() == null) return null;

        float blend = 1 - active.mix(player.level().getGameTime(), partialTick);

        return blend > .001f ? contact(player, partialTick, active.outgoing(), blend) : null;

    }



    private static Contact contact(AbstractClientPlayer player, float partialTick, Move move, float blend) {

        var action = move.action();

        if (!player.level().dimension().identifier().equals(action.dimension())) return null;

        float age = (player.level().getGameTime() - move.start()) + Math.clamp(partialTick, 0, 1);

        if (age >= move.duration()) return null;

        Vec3 target = action.anchor();

        if (action.ship() != null) {

            var shipPose = CollectorShipRenderer.renderPose(action.ship());

            if (shipPose == null) return null;

            target = shipPose.toWorld(target);

        }

        if (player.getEyePosition(partialTick).distanceToSqr(target) > 10.25) return null;

        return new Contact(action.motion(), Math.clamp(age / move.duration(), 0, 1), target, action.hand(), blend);

    }



    public static ItemStack handItem(LivingEntity actor, ItemStack held, InteractionHand hand, float partialTick) {

        if (!(actor instanceof AbstractClientPlayer player)) return held;

        var active = ACTIVE.get(player.getUUID());

        if (active == null || active.current().prop().isEmpty() || active.current().action().hand() != hand) return held;

        var contact = pose(player, partialTick);

        if (contact == null) return held;

        boolean visible = contact.motion() == Motion.FURNACE_TAKE ? contact.progress() >= .52f

                : contact.progress() >= .10f && contact.progress() <= .59f;

        return visible ? active.current().prop() : held;

    }



    @SubscribeEvent

    public static void leave(ClientPlayerNetworkEvent.LoggingOut event) {

        ACTIVE.clear();

        approach = null;

    }



    @SubscribeEvent(priority = Priority.LOWEST)

    public static void interact(InputEvent.InteractionKeyMappingTriggered event) {

        if ((event instanceof net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered.Attack)) { approach = null; return; }

        if (!(event instanceof net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered.UseItem) || event.getHand() != InteractionHand.MAIN_HAND) return;

        var game = Minecraft.getInstance();

        var player = game.player;

        if (player == null || game.level == null || game.gameMode == null || game.getConnection() == null

                || !com.mdk.cosmetic.platform.ForgePayloads.available(game.getConnection().getConnection(), Action.TYPE) || game.gui.screen() != null) return;

        if (!(game.hitResult instanceof BlockHitResult hit) || !canApproach(player)) return;

        if (approach != null && approach.hit().getBlockPos().equals(hit.getBlockPos())) {

            suppress(event);

            return;

        }

        approach = null;

        var state = game.level.getBlockState(hit.getBlockPos());

        var motion = CollectorInteractionMotion.motion(state);

        if (motion == null || switch (motion) {

            case CHEST_OPEN, ENDER_CHEST_OPEN, BARREL_OPEN, SHULKER_OPEN, FURNACE_OPEN -> false;

            default -> true;

        }) return;

        var face = CollectorInteractionMotion.operatingFace(state, hit);

        if (face.getAxis() == Direction.Axis.Y) return;

        Vec3 center = Vec3.atBottomCenterOf(hit.getBlockPos());

        Vec3 normal = face.getUnitVec3();

        if (player.position().subtract(center).dot(normal) < .7 || Math.abs(player.getY() - center.y) > .23) return;

        Vec3 target = center.add(normal.scale(.93));

        Vec3 delta = target.subtract(player.position()).multiply(1, 0, 1);

        double length = delta.horizontalDistance();

        if (length <= .34 || length > 1.4) return;

        int checks = (int) Math.ceil(length / .22);

        for (int index = 1; index <= checks; index++) {

            if (!stepIsClear(player, delta.scale(index / (double) checks))) return;

        }

        approach = new Approach(hit, state.getBlock(), target, player.position(), player.getYRot(), player.getXRot(),

                game.level.getGameTime() + 26);

        suppress(event);

    }



    private static boolean suppress(InputEvent.InteractionKeyMappingTriggered event) {
        boolean canceled = false;
        listener: {
            event.setSwingHand(false);
    
            canceled = true;
    
        
        }
        return canceled;
    }



    private static boolean canApproach(LocalPlayer player) {

        return allowsBlockActions(player) && BodyClient.cinematic(player) && player.onGround()

                && !player.getAbilities().flying && !player.isInWater() && !player.onClimbable()

                && !player.isShiftKeyDown() && !player.isUsingItem() && CollectorShipRenderer.stamp(player) == null

                && player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty();

    }



    private static boolean aimed(LocalPlayer player, Approach approach) {

        return canApproach(player) && Math.abs(Mth.wrapDegrees(player.getYRot() - approach.yaw())) < 10

                && Math.abs(player.getXRot() - approach.pitch()) < 10;

    }



    private static boolean allowsBlockActions(AbstractClientPlayer player) {

        int flags = BodyClient.flags(player);

        return Feature.BODY.in(flags) && Feature.BLOCK_ACTIONS.in(flags);

    }



    private static boolean stepIsClear(LocalPlayer player, Vec3 delta) {

        var bounds = player.getBoundingBox().move(delta);

        return player.level().noCollision(player, bounds) && !player.level().noCollision(player, bounds.move(0, -.14, 0));

    }



    @SubscribeEvent(priority = Priority.LOWEST)

    public static void movement(MovementInputUpdateEvent event) {

        var pending = approach;

        if (pending == null || !(event.getEntity() instanceof LocalPlayer player)) return;

        var input = event.getInput();

        if (!aimed(player, pending) || manual(input)) { approach = null; return; }

        Vec3 delta = pending.point().subtract(player.position()).multiply(1, 0, 1);

        if (delta.horizontalDistanceSqr() <= .0169) return;

        Vec3 step = delta.normalize().scale(Math.min(.18, delta.horizontalDistance()));

        if (!stepIsClear(player, step)) { approach = null; return; }

        double yaw = Math.toRadians(player.getYRot());

        double forward = -Math.sin(yaw) * step.x + Math.cos(yaw) * step.z;

        double left = Math.cos(yaw) * step.x + Math.sin(yaw) * step.z;

        ((ForgeClientInputAccess) input).mdk$setMoveVector(new net.minecraft.world.phys.Vec2((float) (left * 3.9), (float) (forward * 3.9)));

    }



    private static boolean manual(ClientInput input) {

        var keys = input.keyPresses;

        return keys.forward() || keys.backward() || keys.left() || keys.right() || keys.jump() || keys.shift();

    }



    @SubscribeEvent

    public static void tick(ClientTickEvent.Post event) {

        var game = Minecraft.getInstance();

        var level = game.level;

        if (level == null) { ACTIVE.clear(); approach = null; return; }

        long now = level.getGameTime();

        if (!ACTIVE.isEmpty())

            ACTIVE.values().removeIf(active -> now - active.current().start() >= active.current().duration());

        var pending = approach;

        var player = game.player;

        if (pending == null || player == null || game.gameMode == null) return;

        if (game.gui.screen() != null || !aimed(player, pending) || now >= pending.endTick()

                || level.getBlockState(pending.hit().getBlockPos()).getBlock() != pending.block()

                || player.position().distanceToSqr(pending.origin()) > 2.7) { approach = null; return; }

        if (pending.point().subtract(player.position()).horizontalDistanceSqr() > .0169) return;

        approach = null;

        if (player.getEyePosition().distanceToSqr(pending.hit().getLocation()) <= 8.5)

            game.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, pending.hit());

    }

}

