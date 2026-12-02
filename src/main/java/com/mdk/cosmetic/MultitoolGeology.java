package com.mdk.cosmetic;



import io.netty.buffer.ByteBuf;

import java.util.ArrayDeque;

import java.util.ArrayList;

import java.util.HashSet;

import java.util.List;

import java.util.Map;

import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;

import net.minecraft.core.Direction;

import net.minecraft.network.chat.Component;

import net.minecraft.network.codec.ByteBufCodecs;

import net.minecraft.network.codec.StreamCodec;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import net.minecraft.resources.ResourceLocation;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.world.level.chunk.status.ChunkStatus;

import com.mdk.cosmetic.platform.Networking;

import com.mdk.cosmetic.platform.Networking.RegisterPayloadHandlersEvent;



public final class MultitoolGeology {

    private static final Map<ServerPlayer, Long> LAST_SCAN = new WeakHashMap<>();

    private MultitoolGeology() {}



    public static Component label(String key, Object... args) {

        return Component.translatable("multitool.mdkcosmetic." + key, args);

    }



    public record Action(int slot, int size) implements CustomPacketPayload {

        public static final Type<Action> TYPE = new Type<>(id("multitool_settings"));

        static final StreamCodec<ByteBuf, Action> CODEC = StreamCodec.composite(

                ByteBufCodecs.VAR_INT, Action::slot, ByteBufCodecs.VAR_INT, Action::size, Action::new);

        @Override public Type<Action> type() { return TYPE; }

    }



    public record Survey(ResourceLocation dimension, List<BlockPos> cells) implements CustomPacketPayload {

        static final Type<Survey> TYPE = new Type<>(id("geological_survey"));

        static final StreamCodec<ByteBuf, Survey> CODEC = StreamCodec.composite(

                ResourceLocation.STREAM_CODEC, Survey::dimension,

                BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(24)), Survey::cells, Survey::new);

        @Override public Type<Survey> type() { return TYPE; }

    }



    private static ResourceLocation id(String value) {

        return ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, value);

    }



    public static void register(RegisterPayloadHandlersEvent event) {

        var registrar = event.registrar("1");

        registrar.playToServer(Action.TYPE, Action.CODEC, (payload, context) -> {

            if (!(context.player() instanceof ServerPlayer player) || player.isSpectator()

                    || payload.slot != player.getInventory().getSelectedSlot()) return;

            var stack = player.getMainHandItem();

            if (!(stack.getItem() instanceof CollectorMultitoolItem)) return;

            if (payload.size >= MultitoolTuning.SCAN) {

                if (MultitoolTuning.set(stack,payload.size)) player.getInventory().setChanged();

            } else if (payload.size == 0) {

                int mode=MultitoolTuning.mode(stack,MultitoolTuning.SCAN);

                scan(player, PedestalSkills.level(stack, PedestalSkills.Skill.GEO_SCAN),mode==0?100:MultitoolTuning.period(mode),false);

            }

            else if (MultitoolExcavation.select(stack, payload.size)) {

                player.getInventory().setChanged();

                player.displayClientMessage(label("selected", payload.size, payload.size), true);

            }

        });

        registrar.playToClient(Survey.TYPE, Survey.CODEC, (payload, context) ->

                com.mdk.cosmetic.client.MultitoolControl.receive(payload));

    }



    public static int radius(int level) { return level <= 0 ? 0 : 4 + Math.min(100, level) * 8 / 100; }



    static void scan(ServerPlayer player, int level, int period, boolean automatic) {

        if (level <= 0) return;

        long now = player.level().getServer().overworld().getGameTime();

        long elapsed = now - LAST_SCAN.getOrDefault(player, now - period);

        if (elapsed >= 0 && elapsed < period) {

            if (!automatic) player.displayClientMessage(label("cooldown", (period - elapsed + 19) / 20), true);

            return;

        }

        LAST_SCAN.put(player, now);

        var world = player.level();

        var center = player.blockPosition();

        int radius = radius(level);

        var closest = nearest(world, center, radius);

        List<BlockPos> cells = closest == null ? List.of() :

                level >= 50 ? vein(world, closest, center, radius) : List.of(closest);

        Networking.sendToPlayer(player, new Survey(world.dimension().location(), cells));

        if (automatic) return;

        if (closest == null) player.displayClientMessage(label("no_ore", radius), true);

        else player.displayClientMessage(label("found", world.getBlockState(closest).getBlock().getName(),

                closest.getX(), closest.getY(), closest.getZ()), true);

    }



    private static BlockPos nearest(ServerLevel world, BlockPos center, int radius) {

        int x = center.getX(), y = center.getY(), z = center.getZ();

        int minY = Math.max(world.getMinY(), y - radius);

        int maxY = Math.min(world.getMaxY() - 1, y + radius);

        double best = radius * radius + 1;

        BlockPos result = null;

        for (int cx = (x - radius) >> 4; cx <= (x + radius) >> 4; cx++) {

            for (int cz = (z - radius) >> 4; cz <= (z + radius) >> 4; cz++) {

                var chunk = world.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);

                if (chunk == null) continue;

                for (int sy = minY >> 4; sy <= maxY >> 4; sy++) {

                    var section = chunk.getSection(world.getSectionIndexFromSectionY(sy));

                    if (!section.maybeHas(state -> state.is(MultitoolExcavation.ORES))) continue;

                    var min = new BlockPos(Math.max(x - radius, cx << 4), Math.max(minY, sy << 4), Math.max(z - radius, cz << 4));

                    var max = new BlockPos(Math.min(x + radius, (cx << 4) + 15), Math.min(maxY, (sy << 4) + 15),

                            Math.min(z + radius, (cz << 4) + 15));

                    for (var at : BlockPos.betweenClosed(min, max)) {

                        double distance = at.distSqr(center);

                        if (distance < best && world.getWorldBorder().isWithinBounds(at)

                                && section.getBlockState(at.getX() & 15, at.getY() & 15, at.getZ() & 15).is(MultitoolExcavation.ORES)) {

                            best = distance;

                            result = at.immutable();

                        }

                    }

                }

            }

        }

        return result;

    }



    private static List<BlockPos> vein(ServerLevel world, BlockPos start, BlockPos center, int radius) {

        var ore = world.getBlockState(start).getBlock();

        var pending = new ArrayDeque<BlockPos>();

        var visited = new HashSet<BlockPos>();

        var cells = new ArrayList<BlockPos>();

        pending.add(start);

        visited.add(start);

        while (!pending.isEmpty() && cells.size() < 24) {

            var pos = pending.remove();

            cells.add(pos);

            for (var direction : Direction.values()) {

                var at = pos.relative(direction);

                if (visited.add(at) && at.distSqr(center) <= radius * radius && !world.isOutsideBuildHeight(at)

                        && world.hasChunkAt(at) && world.getWorldBorder().isWithinBounds(at)

                        && world.getBlockState(at).is(ore)) pending.add(at);

            }

        }

        return cells;

    }

}

