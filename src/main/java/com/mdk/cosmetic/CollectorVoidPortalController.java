package com.mdk.cosmetic;
import net.neoforged.bus.api.IEventBus;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.world.phys.AABB;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.level.SleepFinishedTimeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
/** Server-only gateway lifecycle, activation and returning home. */
@EventBusSubscriber(modid = MDKCosmetic.MOD_ID)
public final class CollectorVoidPortalController {
    public static final ResourceKey<Level> VOID = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "void"));
    private static final net.neoforged.neoforge.registries.DeferredRegister<net.neoforged.neoforge.attachment.AttachmentType<?>> CHUNK_DATA =
            net.neoforged.neoforge.registries.DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.ATTACHMENT_TYPES,
                    MDKCosmetic.MOD_ID);
    private static final java.util.function.Supplier<net.neoforged.neoforge.attachment.AttachmentType<Boolean>> VOID_SKY =
            CHUNK_DATA.register("void_sky", () -> net.neoforged.neoforge.attachment.AttachmentType.builder(() -> false)
                    .serialize(com.mojang.serialization.Codec.BOOL.optionalFieldOf("value",false)).build());
    static void register(net.neoforged.bus.api.IEventBus bus) {
        CHUNK_DATA.register(bus);
    }
    private static final boolean TRACE_RETURN = "true".equalsIgnoreCase(System.getenv("MDK_DEBUG_VOID_PORTALS"));
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("mdkcosmetic-void");
    private static final java.util.Map<ServerPlayer, Long> LAST_MOVEMENT_TRACE = new java.util.WeakHashMap<>();
    private static final java.util.Map<ServerPlayer, ResourceKey<Level>> PENDING_ENTRANCES = new java.util.WeakHashMap<>();
    private CollectorVoidPortalController() {}
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void finishSleep(SleepFinishedTimeEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(VOID)) return;
        // DerivedLevelData reads the shared clock but ignores attempts to write into it.
        ServerLevel overworld = level.getServer().overworld();
        overworld.setDayTime(event.getNewTime());
        if (overworld.getGameRules().get(GameRules.ADVANCE_WEATHER) && overworld.isRaining()) {
            overworld.resetWeatherCycle();
        }
    }
    @SubscribeEvent
    public static void relightOldChunks(ChunkDataEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension().equals(VOID)
                && level.dimensionType().hasSkyLight() && !event.getChunk().getData(VOID_SKY)) {
            // Previously this dimension had no sky light. Ask the native light worker to rebuild it.
            event.getChunk().setLightCorrect(false);
            // The native light-correct flag is persisted separately and still triggers a retry if
            // the worker has not finished before the next save.
            event.getChunk().setData(VOID_SKY, true);
            event.getChunk().markUnsaved();
        }
    }
    private static Direction connectorFace(ServerLevel level, BlockPos soulPos) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockState state = level.getBlockState(soulPos.relative(side));
            if (state.is(MDKCosmetic.COLLECTOR_LINK.get())
                    && state.getValue(CollectorLinkBlock.FACING) == side) return side;
        }
        return null;
    }
    /** A complete side shell, leaving the front face and top open. */
    public static boolean hasFinalShell(ServerLevel level, BlockPos soulPos) {
        if (!CollectorMemoryStructure.ready(level, soulPos)) return false;
        Direction face = connectorFace(level, soulPos);
        if (face == null) return false;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (side == face) continue;
            for (int y = -1; y <= 1; y++) for (int lateral = -1; lateral <= 1; lateral++) {
                int x = side.getStepX() * 2 + side.getStepZ() * lateral;
                int z = side.getStepZ() * 2 + side.getStepX() * lateral;
                // Four vertical corner pillars belong to the existing casing frame.
                if (Math.abs(x) == 2 && Math.abs(z) == 2) continue;
                BlockPos p = soulPos.offset(x, y, z);
                if (!level.hasChunkAt(p) || !level.getBlockState(p).is(MDKCosmetic.COLLECTOR_METEOR_BLOCK.get()))
                    return false;
            }
        }
        return true;
    }
    /** Invoked by the Memory core ticker every 16 server ticks, no chunk loading. */
    public static void tickCore(ServerLevel level, BlockPos corePos, CollectorMemoryCoreBlockEntity memory) {
        BlockPos soul = CollectorMemoryStructure.soulCenter(corePos);
        BlockPos portalCenter = soul.above(2);
        boolean active = hasFinalShell(level, soul);
        if (active) {
            // Award only players actually near the completed structure.
            for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class,
                    new AABB(soul).inflate(15.0D))) {
                CollectorVoidAchievements.onShellReady(player);
            }
        }
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            BlockPos p = portalCenter.offset(dx, 0, dz);
            if (!level.hasChunkAt(p)) continue;
            BlockState state = level.getBlockState(p);
            if (active && state.isAir())
                level.setBlock(p, MDKCosmetic.COLLECTOR_VOID_PORTAL.get().defaultBlockState(), 3);
            else if (!active && state.is(MDKCosmetic.COLLECTOR_VOID_PORTAL.get()))
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        }
    }
    private static CollectorMemoryCoreBlockEntity memoryBelowPortal(ServerLevel level, BlockPos portal) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            BlockPos corePos = portal.offset(x, -4, z);
            if (!(level.getBlockEntity(corePos) instanceof CollectorMemoryCoreBlockEntity memory)) continue;
            if (hasFinalShell(level, CollectorMemoryStructure.soulCenter(corePos))) return memory;
        }
        return null;
    }
    static void queueEntrance(ServerPlayer player) {
        var dimension = player.level().dimension();
        if (!dimension.equals(VOID)) PENDING_ENTRANCES.put(player,dimension);
    }
    private static void enter(ServerPlayer player, ServerLevel origin, BlockPos portalPos) {
        CollectorMemoryCoreBlockEntity memory = memoryBelowPortal(origin, portalPos);
        if (memory == null) return;
        if (!memory.access().permits(player, CollectorMemoryAccess.PORTAL)) { CollectorMemoryAccess.denied(player); return; }
        ServerLevel destination = origin.getServer().getLevel(VOID);
        if (destination == null) {
            player.displayClientMessage(Component.translatable("message.mdkcosmetic.void_unavailable"), true);
            return;
        }
        UUID id = memory.identity();
        CollectorVoidInstances state = CollectorVoidInstances.get(destination);
        BlockPos center = CollectorVoidInstances.center(state.reserve(id));
        // Load only the relevant landing chunk; do not generate neighboring realms.
        destination.getChunkAt(center);
        ensurePlatform(destination, center);
        boolean first = state.markWelcomed(id);
        Vec3 landing = new Vec3(center.getX() + 0.5, center.getY() + 1.0, center.getZ() + 0.5);
        if (TRACE_RETURN) LOG.info("MDK_VOID_ENTRY CONTACT {} portal={} accepted={} destination={}",
                player.getScoreboardName(),portalPos,player.position(),landing);
        origin.playSound(null, portalPos, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 0.7f, 1.4f);
        player.teleport(new TeleportTransition(destination, landing, Vec3.ZERO,
                player.getYRot(), player.getXRot(), TeleportTransition.PLAY_PORTAL_SOUND));
        CollectorVoidAchievements.onEnter(player);
        if (first) {
            // Vanilla subtitles use a medium-size font, unlike the huge main title.
            player.connection.send(new ClientboundSetTitlesAnimationPacket(15, 90, 25));
            player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(" ")));
            player.connection.send(new ClientboundSetSubtitleTextPacket(
                    Component.translatable("message.mdkcosmetic.void_welcome")
                            .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD)));
            player.sendSystemMessage(Component.translatable("message.mdkcosmetic.void_creator_thanks"));
        }
    }
    private static void ensurePlatform(ServerLevel level, BlockPos center) {
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            BlockPos p = center.offset(dx, 0, dz);
            if (level.getBlockState(p).isAir()) level.setBlock(p, Blocks.BEDROCK.defaultBlockState(), 3);
        }
        // Floating return gateway on the east edge, styled as a vertical End-like beam.
        for (int dy = 1; dy <= 3; dy++) {
            BlockPos p = center.offset(3, dy, 0);
            if (level.getBlockState(p).isAir())
                level.setBlock(p, MDKCosmetic.COLLECTOR_VOID_RETURN.get().defaultBlockState(), 3);
        }
    }
    @SubscribeEvent
    public static void travelAfterMovement(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var queuedEntrance = PENDING_ENTRANCES.remove(player);
        if (!player.isAlive() || player.isSpectator()) return;
        var level = player.level();
        var dimension = level.dimension();
        // Use the accepted server position. A dimension change from entityInside can re-enter
        // movement packet processing while the packet still describes the old dimension.
        if (!dimension.equals(VOID)) {
            if (dimension.equals(queuedEntrance)) {
                var entrance = touchingBlock(level, player.getBoundingBox(), MDKCosmetic.COLLECTOR_VOID_PORTAL.get());
                if (entrance != null) enter(player,level,entrance);
            }
            return;
        }
        BlockPos beam = touchingBlock(level, player.getBoundingBox(), MDKCosmetic.COLLECTOR_VOID_RETURN.get());
        if (beam == null) return;
        if (TRACE_RETURN) LOG.info("MDK_VOID_RETURN CONTACT {} beam={} pos={} onGround={} vanillaCooldown={}",
                player.getScoreboardName(), beam, player.position(), player.onGround(), player.isOnPortalCooldown());
        leave(player);
    }
    static BlockPos touchingBlock(ServerLevel level, AABB bounds, Block block) {
        var interior = bounds.deflate(1.0E-7);
        var first = BlockPos.containing(interior.minX, interior.minY, interior.minZ);
        var last = BlockPos.containing(interior.maxX, interior.maxY, interior.maxZ);
        for (BlockPos candidate : BlockPos.betweenClosed(first,last)) {
            if (level.hasChunkAt(candidate) && level.getBlockState(candidate).is(block))
                return candidate.immutable();
        }
        return null;
    }
    static void traceMovementContact(ServerPlayer player, BlockPos beam) {
        if (!TRACE_RETURN || !player.level().dimension().equals(VOID)) return;
        long tick = player.level().getGameTime();
        var previous = LAST_MOVEMENT_TRACE.put(player,tick);
        if (previous == null || previous != tick)
            LOG.info("MDK_VOID_RETURN MOVE_CONTACT {} beam={} pos={}", player.getScoreboardName(), beam, player.position());
    }
    private static void leave(ServerPlayer player) {
        var transition = CollectorShip.boundReturn(player);
        if (transition == null) {
            // The ordinary exit resolves the Overworld bed or spawn. A VOID bed remains a respawn point.
            ServerLevel overworld = com.mdk.cosmetic.platform.ServerAccess.get(player).overworld();
            if ((player.getRespawnConfig() == null || player.getRespawnConfig().respawnData().dimension().equals(Level.OVERWORLD))) {
                transition = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.PLAY_PORTAL_SOUND);
            } else {
                BlockPos spawn = overworld.getRespawnData().pos();
                transition = new TeleportTransition(overworld, Vec3.atBottomCenterOf(spawn).add(0,1,0), Vec3.ZERO,
                        player.getYRot(), player.getXRot(), TeleportTransition.PLAY_PORTAL_SOUND);
            }
        }
        player.teleport(transition);
        if (TRACE_RETURN) LOG.info("MDK_VOID_RETURN RESULT {} requested={} actual={} pos={}",
                player.getScoreboardName(), transition.newLevel().dimension().identifier(),
                player.level().dimension().identifier(), player.position());
        if (!player.level().dimension().equals(VOID)) CollectorVoidAchievements.onReturn(player);
    }
}
