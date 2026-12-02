package com.mdk.cosmetic.platform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;

public final class FabricHooks {
    private FabricHooks() {}

    public interface AddedBlockEntity {
        void mdk$blockEntityLoaded();
    }

    public interface AddedToLevel {
        void mdk$addedToLevel();
    }

    public interface LoadedEntity {
        boolean mdk$wasLoadedFromDisk();
    }

    private record DropCapture(LivingEntity owner, DamageSource source, List<ItemEntity> drops) {}
    private static final ThreadLocal<ArrayDeque<DropCapture>> DROP_CAPTURES = new ThreadLocal<>();

    public static void beginDrops(LivingEntity owner, DamageSource source) {
        var scopes = DROP_CAPTURES.get();
        if (scopes == null) {
            scopes = new ArrayDeque<>();
            DROP_CAPTURES.set(scopes);
        }
        scopes.push(new DropCapture(owner, source, new ArrayList<>()));
    }

    /**
     * Buffer entities until the event is finalized so removed rewards never reach
     * clients or interact with hoppers before a listener has redirected them.
     */
    public static boolean captureDrop(Entity entity) {
        var scopes = DROP_CAPTURES.get();
        if (scopes == null || scopes.isEmpty() || !(entity instanceof ItemEntity item)) return false;
        scopes.peek().drops().add(item);
        return true;
    }

    public static void endDrops(LivingEntity entity) {
        var scopes = DROP_CAPTURES.get();
        if (scopes == null || scopes.isEmpty() || scopes.peek().owner() != entity) {
            throw new IllegalStateException("Unbalanced death loot capture");
        }
        var scope = scopes.pop();
        if (scopes.isEmpty()) DROP_CAPTURES.remove();

        var event = Events.dispatch(new Events.LivingDropsEvent(entity, scope.source(), scope.drops()));
        if (!event.isCanceled()) {
            for (var item : scope.drops()) entity.level().addFreshEntity(item);
        }
    }

    public static void applyDamage(LivingEntity entity, DamageSource source, float amount,
                                   java.util.function.DoubleConsumer operation) {
        if (entity.level().isClientSide()) {
            operation.accept(amount);
            return;
        }
        var event = Events.dispatch(new Events.LivingDamageEvent.Pre(entity, source, amount));
        float before = entity.getHealth();
        operation.accept(event.getNewDamage());
        float damage = before - entity.getHealth();
        if (damage > 0) Events.dispatch(new Events.LivingDamageEvent.Post(entity, source, damage));
    }

    private static volatile MinecraftServer currentServer;

    public static MinecraftServer currentServer() { return currentServer; }

    public static void initialize() {
        FabricEntitySerializers.register();
        FabricChunkTickets.register();
        com.mdk.cosmetic.CollectorShipWorkshop.registerPreloadTicket();
        EventsMod.initialize();
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
                Events.dispatch(new Events.RegisterCommandsEvent(dispatcher)));
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof AddedBlockEntity participant) participant.mdk$blockEntityLoaded();
        });
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
            Events.dispatch(new Events.ChunkEvent.Load(level, chunk, chunk.getInhabitedTime() == 0 && chunk.isUnsaved()));
            FabricChunkTickets.verifyLoaded(level, chunk);
        });
        ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> Events.dispatch(new Events.ChunkEvent.Unload(level, chunk)));
        ServerWorldEvents.LOAD.register((server, level) -> FabricChunkTickets.restore(level));
        ServerWorldEvents.UNLOAD.register((server, level) -> Events.dispatch(new Events.LevelEvent.Unload(level)));
        ServerLifecycleEvents.SERVER_STARTING.register(server -> currentServer = server);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> Events.dispatch(new Events.ServerStoppingEvent(server)));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            Events.dispatch(new Events.ServerStoppedEvent(server));
            if (currentServer == server) currentServer = null;
        });
        ServerTickEvents.END_WORLD_TICK.register(level -> Events.dispatch(new Events.LevelTickEvent.Post(level)));
        ServerTickEvents.END_SERVER_TICK.register(server -> Events.dispatch(new Events.ServerTickEvent.Post(server)));

        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            boolean fromDisk = entity instanceof LoadedEntity loadState && loadState.mdk$wasLoadedFromDisk();
            if (Events.dispatch(new Events.EntityJoinLevelEvent(entity, fromDisk)).isCanceled()) {
                entity.discard();
            } else if (entity instanceof AddedToLevel actor) {
                actor.mdk$addedToLevel();
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> Events.dispatch(new Events.EntityLeaveLevelEvent(entity)));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) ->
                Events.dispatch(new Events.PlayerEvent.PlayerChangedDimensionEvent(player)));
        EntityTrackingEvents.START_TRACKING.register((entity, player) ->
                Events.dispatch(new Events.PlayerEvent.StartTracking(player, entity)));
        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) ->
                Events.dispatch(new Events.AttackEntityEvent(player, target)).isCanceled()
                        ? InteractionResult.FAIL : InteractionResult.PASS);
        UseEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
            var event = Events.dispatch(new Events.PlayerInteractEvent.EntityInteract(player, target, hand));
            return event.isCanceled() ? event.getCancellationResult() : InteractionResult.PASS;
        });

        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) ->
                !Events.dispatch(new Events.LivingDeathEvent(entity, source)).isCanceled());
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) ->
                !Events.dispatch(new Events.BlockEvent.BreakEvent(level, pos, state, player)).isCanceled());
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            var original = PersistentData.of(oldPlayer);
            if (original.getCompound(PersistentData.PLAYER_PERSISTED).isPresent()) {
                PersistentData.of(newPlayer).put(PersistentData.PLAYER_PERSISTED,
                        original.getCompoundOrEmpty(PersistentData.PLAYER_PERSISTED).copy());
            }
            Events.dispatch(new Events.PlayerEvent.Clone(newPlayer, oldPlayer));
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
                Events.dispatch(new Events.PlayerEvent.PlayerRespawnEvent(newPlayer)));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                Events.dispatch(new Events.PlayerEvent.PlayerLoggedInEvent(handler.player)));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                Events.dispatch(new Events.PlayerEvent.PlayerLoggedOutEvent(handler.player)));
    }
}
