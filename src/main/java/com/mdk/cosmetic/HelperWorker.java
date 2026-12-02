package com.mdk.cosmetic;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import com.mdk.cosmetic.platform.ForgePayloads;
import com.mdk.cosmetic.platform.ForgePayloads.Registration;

public final class HelperWorker {
    public static final int LOGGING = 0, MINING = 1;
    public static final int REQUEST = 0, TOGGLE = 1, SMALLER = 2, LARGER = 3, MARK = 4, NEARBY = 5, SILK = 6;
    public static final int FILTER = 10;
    public static final int MIN_RADIUS = 4, MAX_RADIUS = 16;
    private static final int AREA_SIDE = 24, OWNER_DISTANCE = 32, SCAN_BUDGET = 256;
    private static final int MINERAL_FIRST = 60, MINERAL_SILK_FIRST = 66;
    private static final int LOG_FIRST = 80;
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    static boolean busy(ServerPlayer player){var session=SESSIONS.get(player.getUUID());return session!=null&&session.job!=null;}
    private static final AtomicInteger NEXT_CRACK = new AtomicInteger(-1);

    private HelperWorker() {}

    public record Control(int mode, int action) implements CustomPacketPayload {
        static final Type<Control> TYPE = new Type<>(CollectorHelpers.id("worker_control"));
        static final StreamCodec<RegistryFriendlyByteBuf, Control> CODEC = StreamCodec.of(
                (b, p) -> { b.writeVarInt(p.mode); b.writeVarInt(p.action); },
                b -> new Control(b.readVarInt(), b.readVarInt()));
        @Override public Type<Control> type() { return TYPE; }
    }

    public record Status(int mode, boolean running, int radius, boolean silk, int materials, boolean area,
            BlockPos first, BlockPos second, boolean working, BlockPos target, int harvested, String reason)
            implements CustomPacketPayload {
        public static final Status EMPTY = new Status(LOGGING, false, 8, true, 1, false,
                BlockPos.ZERO, BlockPos.ZERO, false, BlockPos.ZERO, 0, "ready");
        static final Type<Status> TYPE = new Type<>(CollectorHelpers.id("worker_status"));
        static final StreamCodec<RegistryFriendlyByteBuf, Status> CODEC = StreamCodec.of(
                (b, p) -> {
                    b.writeByte(p.mode); b.writeBoolean(p.running); b.writeByte(p.radius); b.writeBoolean(p.silk);
                    b.writeByte(p.materials); b.writeBoolean(p.area); b.writeBlockPos(p.first); b.writeBlockPos(p.second);
                    b.writeBoolean(p.working); b.writeBlockPos(p.target); b.writeVarInt(p.harvested); b.writeUtf(p.reason, 32);
                },
                b -> new Status(b.readUnsignedByte(), b.readBoolean(), b.readUnsignedByte(), b.readBoolean(),
                        b.readUnsignedByte(), b.readBoolean(), b.readBlockPos(), b.readBlockPos(), b.readBoolean(),
                        b.readBlockPos(), b.readVarInt(), b.readUtf(32)));
        @Override public Type<Status> type() { return TYPE; }
    }

    private record Selection(int mode, ServerLevel level, long expires, BlockPos first) {}
    private record Area(BlockPos min, BlockPos max) {
        static Area between(BlockPos a, BlockPos b) {
            return new Area(
                    new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ())),
                    new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ())));
        }

        boolean allowed() {
            return max.getX() - min.getX() < AREA_SIDE && max.getY() - min.getY() < AREA_SIDE && max.getZ() - min.getZ() < AREA_SIDE;
        }

        boolean contains(BlockPos pos) {
            return pos.getX() >= min.getX() && pos.getX() <= max.getX() && pos.getY() >= min.getY()
                    && pos.getY() <= max.getY() && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
        }
    }

    private static final class Session {
        final int[] harvested = new int[2];
        Job job;
        Selection selection;
    }

    private static final class Job {
        final int mode;
        final ServerLevel level;
        final int crackId = NEXT_CRACK.getAndDecrement();
        final Map<BlockPos, Long> denied = new HashMap<>();
        int harvested;
        long nextSearch;
        long workAt;
        long workStart;
        int crackStage = -1;
        BlockPos center;
        BlockPos target;
        Iterator<BlockPos> scan;
        String reason = "searching";

        Job(int mode, ServerLevel level) {
            this.mode = mode;
            this.level = level;
        }

        void refresh() {
            center = null;
            scan = null;
            clearTarget();
            nextSearch = 0;
            denied.clear();
            reason = "searching";
        }

        void clearTarget() {
            if (target != null) level.destroyBlockProgress(crackId, target, -1);
            target = null;
            crackStage = -1;
        }

        void showProgress(long now) {
            int stage = Math.clamp((int) ((now - workStart) * 10 / (workAt - workStart)), 0, 9);
            if (crackStage == stage) return;
            crackStage = stage;
            level.destroyBlockProgress(crackId, target, stage);
        }
    }

    public static void register(BusGroup bus) {
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(bus).addListener((Registration event) -> {
            var registrar = event.registrar("1");
            registrar.playToServer(Control.TYPE, Control.CODEC, (packet, context) -> {
                if (context.player() instanceof ServerPlayer player) control(player, packet);
            });
            registrar.playToClient(Status.TYPE, Status.CODEC,
                    (packet, context) -> com.mdk.cosmetic.client.HelperWorkerPanel.receive(packet));
        });
        net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock.BUS.addListener((java.util.function.Predicate<net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock>)HelperWorker::mark);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(HelperWorker::tick);
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            var session = SESSIONS.remove(event.getEntity().getUUID());
            if (session != null && session.job != null) session.job.clearTarget();
        });
    }

    public static boolean unlocked(CompoundTag tag, int mode, int material) {
        if (mode == MINING) return material >= 0 && material < 6 && HelperSkills.has(tag, 0, MINERAL_FIRST + material);
        return mode == LOGGING && material >= 0 && material < 3 && HelperSkills.has(tag, 0, LOG_FIRST + material);
    }

    public static boolean silkUnlocked(CompoundTag tag, int mode, int material) {
        return mode == MINING ? material >= 0 && material < 6 && HelperSkills.has(tag, 0, MINERAL_SILK_FIRST + material)
                : mode == LOGGING && material > 0 && unlocked(tag, mode, material);
    }

    public static int efficiency(CompoundTag tag, int mode) { return rank(tag, mode == MINING ? 75 : 86, 5); }
    public static int fortune(CompoundTag tag, int mode) { return rank(tag, mode == MINING ? 72 : 83, 3); }

    private static int rank(CompoundTag tag, int first, int length) {
        int rank = 0;
        while (rank < length && HelperSkills.has(tag, 0, first + rank)) rank++;
        return rank;
    }

    private static CompoundTag config(CompoundTag tag, int mode) {
        String key = mode == MINING ? "WorkerMining" : "WorkerLogging";
        var config = tag.getCompoundOrEmpty(key);
        tag.put(key, config);
        return config;
    }

    private static int radius(CompoundTag config) {
        return config.contains("Radius") ? Math.clamp(config.getIntOr("Radius", 0), MIN_RADIUS, MAX_RADIUS) : 8;
    }

    private static int filters(CompoundTag config, int mode) {
        return config.contains("Materials") ? config.getIntOr("Materials", 0) : mode == MINING ? 63 : 1;
    }

    private static boolean silk(CompoundTag config) { return !config.contains("Silk") || config.getBooleanOr("Silk", false); }
    private static boolean canConfigure(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && p.containerMenu instanceof CollectorEquipmentMenu && p.containerMenu.stillValid(p);
    }

    private static void control(ServerPlayer player, Control packet) {
        int mode = packet.mode;
        int action = packet.action;
        if ((mode != LOGGING && mode != MINING) || !canConfigure(player)) return;
        var data = CollectorHelpers.data(player);
        if (!unlocked(data, mode, 0)) return;
        var s = SESSIONS.computeIfAbsent(player.getUUID(), unused -> new Session());
        var config = config(data, mode);
        var job = s.job;
        switch (action) {
            case REQUEST -> {}
            case TOGGLE -> {
                if (job != null && job.mode == mode) {
                    stop(player, s, "paused");
                    return;
                }
                if (CollectorBuildJobs.running(player)) {
                    send(player, s, mode, "building");
                    return;
                }
                if (!CollectorHelpers.enabled(player, 0)) {
                    send(player, s, mode, "hidden");
                    return;
                }
                if (config.contains("Dimension") && area(player.level(), config) == null) {
                    send(player, s, mode, "wrong_dimension");
                    return;
                }
                if (job != null) stop(player, s, "paused");
                s.harvested[mode] = 0;
                s.job = new Job(mode, player.level());
            }
            case SMALLER, LARGER -> config.putInt("Radius",
                    Math.clamp(radius(config) + (action == SMALLER ? -2 : 2), MIN_RADIUS, MAX_RADIUS));
            case MARK -> {
                if (job != null && job.mode == mode) stop(player, s, "paused");
                s.selection = new Selection(mode, player.level(), player.level().getGameTime() + 1200, null);
                tell(player, "mark_first");
                return;
            }
            case NEARBY -> {
                s.selection = null;
                config.remove("Dimension");
                config.remove("First");
                config.remove("Second");
            }
            case SILK -> config.putBoolean("Silk", !silk(config));
            default -> {
                int material = action - FILTER;
                if (!unlocked(data, mode, material)) return;
                config.putInt("Materials", filters(config, mode) ^ (1 << material));
            }
        }
        if (job != null && job == s.job && job.mode == mode && action != REQUEST) job.refresh();
        send(player, s, mode, null);
    }

    private static boolean mark(PlayerInteractEvent.RightClickBlock event) {
        boolean canceled = false;
        listener: {
            if (!(event.getEntity() instanceof ServerPlayer player)) break listener;
            var s = SESSIONS.get(player.getUUID());
            if (s == null || s.selection == null || event.getHand() != InteractionHand.MAIN_HAND || player.isSpectator()) break listener;
            var selection = s.selection;
            var level = player.level();
            var pos = event.getPos();
            if (level != selection.level || level.getGameTime() >= selection.expires) {
                s.selection = null;
                break listener;
            }
            if (!player.isWithinBlockInteractionRange(pos, 1) || !level.hasChunkAt(pos)
                    || !level.getWorldBorder().isWithinBounds(pos) || !player.mayInteract(level, pos)) break listener;
            canceled = true;
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (selection.first == null) {
                s.selection = new Selection(selection.mode, level, selection.expires, pos.immutable());
                tell(player, "mark_second");
                break listener;
            }
            if (!Area.between(selection.first, pos).allowed()) {
                tell(player, "mark_too_large", AREA_SIDE);
                break listener;
            }
            var config = config(CollectorHelpers.data(player), selection.mode);
            config.putString("Dimension", level.dimension().identifier().toString());
            config.putLong("First", selection.first.asLong());
            config.putLong("Second", pos.asLong());
            s.selection = null;
            if (s.job != null && s.job.mode == selection.mode) s.job.refresh();
            tell(player, "mark_saved");
            send(player, s, selection.mode, null);
        
        }
        return canceled;
    }

    private static Area area(ServerLevel level, CompoundTag config) {
        if (!config.contains("First") || !config.contains("Second")
                || !config.getStringOr("Dimension", "").equals(level.dimension().identifier().toString())) return null;
        var area = Area.between(BlockPos.of(config.getLongOr("First", 0L)), BlockPos.of(config.getLongOr("Second", 0L)));
        return area.allowed() ? area : null;
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.player() instanceof ServerPlayer p)) return;
        var s = SESSIONS.get(p.getUUID());
        if (s == null) return;
        var level = p.level();
        if (s.selection != null && (level != s.selection.level || level.getGameTime() >= s.selection.expires
                || p.isSpectator() || !p.isAlive())) {
            s.selection = null;
            tell(p, "mark_expired");
        }
        var job = s.job;
        if (job == null) return;
        if (job.level != level || !p.isAlive() || p.isSpectator() || !CollectorHelpers.enabled(p, 0)) {
            stop(p, s, "paused");
            return;
        }
        if (CollectorBuildJobs.running(p)) {
            stop(p, s, "building");
            return;
        }
        var data = CollectorHelpers.data(p);
        var config = config(data, job.mode);
        long now = level.getGameTime();
        if (job.target != null) {
            if (now < job.workAt) {
                job.showProgress(now);
                return;
            }
            harvest(p, job, data, config);
            send(p, s, job.mode, null);
            return;
        }
        if (now < job.nextSearch) return;
        var area = area(level, config);
        BlockPos center = p.blockPosition();
        if (job.scan == null || area == null && center.distSqr(job.center) > 9) {
            int radius = radius(config);
            job.center = center;
            job.scan = area == null ? com.google.common.collect.Iterators.filter(
                    BlockPos.withinManhattan(center, radius * 3).iterator(), pos ->
                            Math.abs(pos.getX() - center.getX()) <= radius
                            && Math.abs(pos.getY() - center.getY()) <= radius
                            && Math.abs(pos.getZ() - center.getZ()) <= radius)
                    : BlockPos.betweenClosed(area.min, area.max).iterator();
        }
        for (int n = 0; n < SCAN_BUDGET && job.scan.hasNext(); n++) {
            var pos = job.scan.next();
            if (job.denied.getOrDefault(pos, 0L) > now) continue;
            if (!bounded(p, config, area, pos)) continue;
            var block = level.getBlockState(pos);
            int material = material(job.mode, block);
            if (!eligible(data, config, job.mode, material) || !exposed(level, pos) || block.getDestroySpeed(level, pos) < 0) continue;
            job.target = pos.immutable();
            job.workStart = now;
            job.workAt = now + (job.mode == MINING ? 30 : 22) - efficiency(data, job.mode) * 3L;
            job.reason = "working";
            send(p, s, job.mode, null);
            return;
        }
        if (!job.scan.hasNext()) {
            job.scan = null;
            job.nextSearch = now + 20;
            job.denied.values().removeIf(until -> until <= now);
            if (!job.reason.equals("empty")) {
                job.reason = "empty";
                send(p, s, job.mode, null);
            }
        }
    }

    private static boolean bounded(ServerPlayer player, CompoundTag config, Area area, BlockPos pos) {
        var level = player.level();
        var owner = player.blockPosition();
        int radius = radius(config);
        if (area != null ? !area.contains(pos) : owner.distSqr(pos) > (double) radius * radius) return false;
        return !level.isOutsideBuildHeight(pos) && level.hasChunkAt(pos)
                && level.getWorldBorder().isWithinBounds(pos) && player.mayInteract(level, pos)
                && !pos.equals(owner.below()) && player.distanceToSqr(Vec3.atCenterOf(pos)) <= OWNER_DISTANCE * OWNER_DISTANCE;
    }

    private static boolean exposed(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            var next = pos.relative(side);
            if (level.hasChunkAt(next) && level.getBlockState(next).getCollisionShape(level, next).isEmpty()) return true;
        }
        return false;
    }

    private static boolean eligible(CompoundTag data, CompoundTag config, int mode, int material) {
        return unlocked(data, mode, material) && (filters(config, mode) & (1 << material)) != 0
                && (mode != LOGGING || material != 2 || silk(config));
    }

    static int material(int mode, BlockState state) {
        if (mode == LOGGING) {
            if (state.is(BlockTags.LOGS)) return 0;
            if (state.is(BlockTags.LEAVES)) return 1;
            if (state.is(Blocks.BEE_NEST) || state.is(Blocks.BEEHIVE)) return 2;
            return -1;
        }
        if (state.is(Blocks.STONE) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.DEEPSLATE) || state.is(Blocks.COBBLED_DEEPSLATE)) return 0;
        if (state.is(BlockTags.IRON_ORES)) return 1;
        if (state.is(BlockTags.GOLD_ORES)) return 2;
        if ((state.is(net.minecraft.world.level.block.Blocks.LAPIS_ORE) || state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE_LAPIS_ORE))) return 3;
        if ((state.is(net.minecraft.world.level.block.Blocks.REDSTONE_ORE) || state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE_REDSTONE_ORE))) return 4;
        if ((state.is(net.minecraft.world.level.block.Blocks.DIAMOND_ORE) || state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE_DIAMOND_ORE))) return 5;
        return -1;
    }

    private static void harvest(ServerPlayer p, Job job, CompoundTag data, CompoundTag config) {
        var level = p.level();
        var pos = job.target;
        job.clearTarget();
        job.reason = "searching";
        if (!bounded(p, config, area(level, config), pos) || !exposed(level, pos)
                || !level.hasChunksAt(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) return;
        var original = level.getBlockState(pos);
        int material = material(job.mode, original);
        if (!eligible(data, config, job.mode, material) || original.getDestroySpeed(level, pos) < 0) return;

        var tool = tool(p, data, config, job.mode, material);
        var inventory = p.getInventory();
        int slot = inventory.getSelectedSlot();
        var old = inventory.getItem(slot);
        boolean destroyed;
        inventory.setItem(slot, tool);
        try {
            // Run the owner's normal harvest path so protection hooks, loot context and XP all see the real player.
            destroyed = p.gameMode.destroyBlock(pos) && level.getBlockState(pos) != original;
        } finally {
            inventory.setItem(slot, old);
        }
        if (!destroyed) {
            if (job.denied.size() >= 128) job.denied.clear();
            job.denied.put(pos, level.getGameTime() + 200);
            job.reason = "protected";
            return;
        }
        job.harvested++;
        // The ordinary break path sends this effect to observers. The owner did not click
        // this block, so there is no locally predicted effect to show for them.
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundLevelEventPacket(
                2001, pos, net.minecraft.world.level.block.Block.getId(original), false));
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL, pos.getX() + .5,
                pos.getY() + .5, pos.getZ() + .5, 7, .22, .22, .22, .02);
    }

    private static ItemStack tool(ServerPlayer p, CompoundTag data, CompoundTag config, int mode, int material) {
        var tool = new ItemStack(mode == MINING ? Items.NETHERITE_PICKAXE : material == 1 ? Items.NETHERITE_HOE : Items.NETHERITE_AXE);
        var registry = p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        boolean findSilk = silk(config) && silkUnlocked(data, mode, material);
        int rank = fortune(data, mode);
        if (findSilk) registry.get(Enchantments.SILK_TOUCH).ifPresent(enchantment -> tool.enchant(enchantment, 1));
        else if (rank > 0) registry.get(Enchantments.FORTUNE).ifPresent(enchantment -> tool.enchant(enchantment, rank));
        int speed = efficiency(data, mode);
        if (speed > 0) registry.get(Enchantments.EFFICIENCY).ifPresent(enchantment -> tool.enchant(enchantment, speed));
        return tool;
    }

    private static void stop(ServerPlayer p, Session s, String reason) {
        var job = s.job;
        s.job = null;
        job.clearTarget();
        s.harvested[job.mode] = job.harvested;
        send(p, s, job.mode, reason);
    }

    private static void send(ServerPlayer p, Session s, int mode, String message) {
        var config = config(CollectorHelpers.data(p), mode);
        var job = s.job != null && s.job.mode == mode ? s.job : null;
        var target = job == null ? null : job.target;
        boolean marked = config.contains("First") && config.contains("Second");
        ForgePayloads.sendToPlayer(p, new Status(mode, job != null, radius(config), silk(config), filters(config, mode),
                marked, marked ? BlockPos.of(config.getLongOr("First", 0L)) : BlockPos.ZERO,
                marked ? BlockPos.of(config.getLongOr("Second", 0L)) : BlockPos.ZERO, target != null,
                target == null ? BlockPos.ZERO : target, job != null ? job.harvested : s.harvested[mode],
                message != null ? message : job == null ? "ready" : job.reason));
    }

    private static void tell(ServerPlayer p, String key, Object... arguments) {
        p.sendOverlayMessage(Component.translatable("screen.mdkcosmetic.worker." + key, arguments));
    }
}

